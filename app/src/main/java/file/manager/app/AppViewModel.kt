package file.manager.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.os.FileObserver
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import file.manager.app.fs.AccessDenied
import file.manager.app.fs.ArchiveFs
import file.manager.app.fs.FsProvider
import file.manager.app.fs.FtpFs
import file.manager.app.fs.LocalFs
import file.manager.app.fs.RootFs
import file.manager.app.fs.RootShell
import file.manager.app.fs.SftpFs
import file.manager.app.fs.SmbFs
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

const val MAX_TEXT_BYTES = 1_048_576L

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val settingsRepo = SettingsRepo(app)
    val connRepo = ConnectionRepo(app)
    val assocRepo = AssocRepo(app)

    private val local = LocalFs()
    private val localRo = LocalFs(readOnly = true)
    private val rootFs by lazy { RootFs() }
    private val remote = HashMap<String, FsProvider>()

    var places by mutableStateOf(listOf<Place>())
        private set
    var shortcuts by mutableStateOf(listOf<String>())
        private set
    var place by mutableStateOf<Place?>(null)
        private set
    var path by mutableStateOf("")
        private set
    var items by mutableStateOf(listOf<FileItem>())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var errorDenied by mutableStateOf(false)
        private set
    var selection by mutableStateOf(setOf<String>())
        private set
    var query by mutableStateOf("")
    var clipboard by mutableStateOf<Clipboard?>(null)
        private set
    var op by mutableStateOf<OpState?>(null)
        private set
    var props by mutableStateOf<PropsState?>(null)
        private set
    var screen by mutableStateOf(Screen.BROWSER)
    var editor by mutableStateOf<EditorState?>(null)
        private set
    var connDialog by mutableStateOf<ConnDialogState?>(null)
        private set
    var lan by mutableStateOf(LanState())
        private set
    var passwordPrompt by mutableStateOf<PasswordPrompt?>(null)
        private set
    var archiveChoice by mutableStateOf<FileItem?>(null)
        private set
    var createRequest by mutableStateOf<CreateArchiveRequest?>(null)
        private set
    var media by mutableStateOf<MediaState?>(null)
        private set

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var loadJob: Job? = null
    private var loadSeq = 0
    private var progress: OpProgress? = null
    private var propsJob: Job? = null
    private val propsCancel = AtomicBoolean(false)
    private var scanJob: Job? = null
    private var pendingArchive: Pair<FileItem, Boolean>? = null
    private var pendingBrowseItem: FileItem? = null
    private val archiveReturn = ArrayList<Pair<Place, String>>()
    private var observer: FileObserver? = null
    private val silentScheduled = AtomicBoolean(false)
    private var silentJob: Job? = null

    val canGoUp: Boolean
        get() {
            val p = place ?: return false
            if (p.kind == PlaceKind.ARCHIVE) return true
            return path.isNotEmpty() && path.trimEnd('/') != p.root.trimEnd('/')
        }

    init {
        FileOps.tempDir = app.cacheDir
        viewModelScope.launch(Dispatchers.IO) { File(app.cacheDir, "open").deleteRecursively() }
        refreshPlaces()
        places.firstOrNull()?.let { load(it, null) }
        startPolling()
    }

    /** Safety net for live updates: re-reads the open folder every few seconds (local 5 s, remote 15 s). */
    private fun startPolling() {
        viewModelScope.launch {
            var elapsed = 0L
            while (true) {
                delay(1000)
                elapsed += 1000
                val p = place ?: continue
                val interval = when (p.kind) {
                    PlaceKind.REMOTE -> 15_000L
                    PlaceKind.ARCHIVE -> Long.MAX_VALUE
                    else -> 5_000L
                }
                if (elapsed < interval) continue
                elapsed = 0
                if (settingsRepo.state.value.autoRefresh && screen == Screen.BROWSER && !loading && op == null) silentRefresh()
            }
        }
    }

    private fun silentRefresh() {
        val p = place ?: return
        if (loading || op != null) return
        val dir = path
        silentJob?.cancel()
        silentJob = viewModelScope.launch {
            try {
                val fs = providerFor(p)
                val list = withContext(Dispatchers.IO) { fs.list(dir) }
                if (place?.key == p.key && path == dir && !loading && list.toSet() != items.toSet()) {
                    items = list
                    val existing = list.map { it.path }.toSet()
                    selection = selection.filter { it in existing }.toSet()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // silent: the next explicit load will report problems
            }
        }
    }

    private fun scheduleSilentRefresh() {
        if (!silentScheduled.compareAndSet(false, true)) return
        viewModelScope.launch {
            delay(400)
            silentScheduled.set(false)
            silentRefresh()
        }
    }

    private fun stopWatching() {
        observer?.stopWatching()
        observer = null
    }

    private fun watch(p: Place, dir: String) {
        stopWatching()
        if (!settingsRepo.state.value.autoRefresh) return
        if (p.kind != PlaceKind.INTERNAL && p.kind != PlaceKind.REMOVABLE) return
        val mask = FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM or
            FileObserver.MOVED_TO or FileObserver.CLOSE_WRITE or FileObserver.DELETE_SELF or FileObserver.MOVE_SELF
        val obs = object : FileObserver(dir, mask) {
            override fun onEvent(event: Int, path: String?) {
                scheduleSilentRefresh()
            }
        }
        obs.startWatching()
        observer = obs
    }

    // ---------- messages ----------
    fun say(@StringRes res: Int, vararg args: Any) {
        _events.trySend(UiEvent.Msg(res, args.toList()))
    }

    private fun sayText(text: String) {
        _events.trySend(UiEvent.Text(text))
    }

    // ---------- places ----------
    fun refreshPlaces() {
        val ctx = getApplication<Application>()
        val internal = Environment.getExternalStorageDirectory().absolutePath
        val list = ArrayList<Place>()
        list.add(Place("internal", PlaceKind.INTERNAL, "", internal))
        val dirs = ContextCompat.getExternalFilesDirs(ctx, null)
        for (d in dirs.drop(1)) {
            if (d == null) continue
            val root = d.absolutePath.substringBefore("/Android/data")
            if (root != internal && File(root).exists() && list.none { it.root == root }) {
                list.add(Place("vol:$root", PlaceKind.REMOVABLE, File(root).name, root))
            }
        }
        if (settingsRepo.state.value.rootMode != RootMode.DISABLED) {
            list.add(Place("system", PlaceKind.SYSTEM, "", "/"))
        }
        places = list
        shortcuts = listOf("Download", "DCIM", "Pictures", "Music", "Movies", "Documents")
            .filter { File(internal, it).isDirectory }
    }

    private fun providerFor(p: Place): FsProvider = when (p.kind) {
        PlaceKind.INTERNAL, PlaceKind.REMOVABLE -> local
        PlaceKind.SYSTEM -> if (settingsRepo.state.value.rootEnabled) rootFs else localRo
        PlaceKind.ARCHIVE -> synchronized(remote) {
            remote.getOrPut(p.key) { ArchiveFs(p.archive!!, p.archivePassword) }
        }
        PlaceKind.REMOTE -> {
            val c = p.conn!!
            synchronized(remote) {
                remote.getOrPut(c.id) {
                    when (c.protocol) {
                        Protocol.SFTP -> SftpFs(c)
                        Protocol.FTP -> FtpFs(c)
                        Protocol.SMB -> SmbFs(c)
                    }
                }
            }
        }
    }

    private fun currentFs(): FsProvider? = place?.let { providerFor(it) }

    private fun dropProvider(id: String) {
        val fs = synchronized(remote) { remote.remove(id) } ?: return
        viewModelScope.launch(Dispatchers.IO) { runCatching { fs.close() } }
    }

    // ---------- navigation ----------
    private fun load(target: Place, targetPath: String?, keepSelection: Boolean = false) {
        loadJob?.cancel()
        val seq = ++loadSeq
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            errorDenied = false
            try {
                val fs = providerFor(target)
                val result = withContext(Dispatchers.IO) {
                    val p = targetPath ?: if (target.kind == PlaceKind.REMOTE) {
                        target.conn!!.path.ifBlank { fs.home() }
                    } else {
                        target.root
                    }
                    p to fs.list(p)
                }
                place = target
                path = result.first
                items = result.second
                watch(target, result.first)
                selection = if (keepSelection) {
                    val existing = result.second.map { it.path }.toSet()
                    selection.filter { it in existing }.toSet()
                } else {
                    emptySet()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val msg = e.message ?: e.javaClass.simpleName
                if (e is PasswordRequired && target.kind == PlaceKind.ARCHIVE) {
                    archiveReturn.removeLastOrNull()
                    pendingBrowseItem?.let { passwordPrompt = PasswordPrompt(it, false, e.wrong, target.archive) }
                } else if (place?.key == target.key && targetPath != null) {
                    if (e is AccessDenied) say(R.string.err_no_access, e.path) else sayText(msg)
                } else {
                    stopWatching()
                    place = target
                    path = targetPath ?: target.root
                    items = emptyList()
                    selection = emptySet()
                    error = msg
                    errorDenied = e is AccessDenied
                }
            } finally {
                if (seq == loadSeq) loading = false
            }
        }
    }

    fun openPlace(p: Place) {
        archiveReturn.clear()
        screen = Screen.BROWSER
        query = ""
        load(p, null)
    }

    fun openShortcut(folder: String) {
        val p = places.firstOrNull { it.kind == PlaceKind.INTERNAL } ?: return
        archiveReturn.clear()
        screen = Screen.BROWSER
        query = ""
        load(p, File(p.root, folder).path)
    }

    fun navigate(target: String) {
        val p = place ?: return
        query = ""
        load(p, target)
    }

    fun navigateUp() {
        val p = place ?: return
        if (p.kind == PlaceKind.ARCHIVE && path.trimEnd('/').isEmpty()) {
            leaveArchive()
            return
        }
        if (!canGoUp) return
        navigate(Paths.parent(path))
    }

    private fun leaveArchive() {
        val current = place
        val back = archiveReturn.removeLastOrNull()
        if (current != null) {
            val inUse = synchronized(remote) { remote[current.key] }
            if (clipboard?.fs !== inUse) dropProvider(current.key) // keep it open while its files are on the clipboard
        }
        if (back != null) load(back.first, back.second) else places.firstOrNull()?.let { openPlace(it) }
    }

    fun refresh() {
        val p = place ?: return
        load(p, path.ifEmpty { null }, keepSelection = true)
    }

    // ---------- selection ----------
    fun toggleSelect(item: FileItem) {
        selection = if (item.path in selection) selection - item.path else selection + item.path
    }

    fun selectAll(list: List<FileItem>) {
        selection = list.map { it.path }.toSet()
    }

    fun clearSelection() {
        selection = emptySet()
    }

    // ---------- background operations ----------
    private fun runOp(
        @StringRes title: Int,
        reload: Boolean = true,
        onSuccess: (() -> Unit)? = null,
        block: (OpProgress) -> Unit,
    ) {
        if (op != null) return
        val p = OpProgress()
        progress = p
        op = OpState(title, "", 0L)
        viewModelScope.launch {
            val ticker = launch {
                while (true) {
                    op = OpState(title, p.current, p.bytes)
                    delay(250)
                }
            }
            try {
                withContext(Dispatchers.IO) { block(p) }
                onSuccess?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (e: UserCancelled) {
                say(R.string.cancelled)
            } catch (e: PasswordRequired) {
                pendingArchive?.let { passwordPrompt = PasswordPrompt(it.first, it.second, e.wrong) }
            } catch (e: AppError) {
                say(e.res, *e.args.toTypedArray())
            } catch (e: Throwable) {
                sayText(e.message ?: e.javaClass.simpleName)
            } finally {
                ticker.cancel()
                op = null
                progress = null
                if (reload) refresh()
            }
        }
    }

    fun cancelOp() {
        progress?.cancelled?.set(true)
    }

    private fun mutate(
        @StringRes title: Int,
        onSuccess: (() -> Unit)? = null,
        block: (fs: FsProvider, dir: String, p: OpProgress) -> Unit,
    ) {
        val fs = currentFs() ?: return
        if (fs.readOnly) {
            say(R.string.read_only_hint)
            return
        }
        val dir = path
        val remount = place?.kind == PlaceKind.SYSTEM && settingsRepo.state.value.rootMode == RootMode.SUPERUSER_RW
        runOp(title, onSuccess = onSuccess) { p ->
            if (remount) runCatching { RootShell.exec("mount -o remount,rw / ; mount -o remount,rw /system") }
            block(fs, dir, p)
        }
    }

    fun newFolder(name: String) = mutate(R.string.creating) { fs, dir, _ ->
        val target = Paths.join(dir, name)
        if (fs.exists(target)) throw AppError(R.string.already_exists)
        fs.mkdir(target)
    }

    fun newFile(name: String) = mutate(R.string.creating) { fs, dir, _ ->
        val target = Paths.join(dir, name)
        if (fs.exists(target)) throw AppError(R.string.already_exists)
        fs.createFile(target)
    }

    fun rename(item: FileItem, newName: String) = mutate(R.string.renaming) { fs, _, _ ->
        val dst = Paths.join(Paths.parent(item.path), newName)
        if (dst == item.path) return@mutate
        if (fs.exists(dst)) throw AppError(R.string.already_exists)
        fs.move(item, dst)
    }

    fun delete(list: List<FileItem>) = mutate(R.string.deleting) { fs, _, p ->
        for (f in list) {
            if (p.cancelled.get()) throw UserCancelled()
            p.current = f.name
            fs.delete(f)
        }
    }

    fun copyItems(list: List<FileItem>, cut: Boolean) {
        val fs = currentFs() ?: return
        if (cut && fs.readOnly) {
            say(R.string.read_only_hint)
            return
        }
        clipboard = Clipboard(fs, list, cut)
        selection = emptySet()
        say(if (cut) R.string.cut_n else R.string.copied_n, list.size)
    }

    fun cancelClipboard() {
        clipboard = null
    }

    fun paste() {
        val cb = clipboard ?: return
        mutate(if (cb.cut) R.string.moving else R.string.copying, onSuccess = { if (cb.cut) clipboard = null }) { fs, dir, p ->
            for (f in cb.items) {
                if (cb.cut) FileOps.move(cb.fs, f, fs, dir, p) else FileOps.copy(cb.fs, f, fs, dir, p)
            }
        }
    }

    // ---------- opening files ----------
    fun openItem(item: FileItem) {
        if (item.isDir) {
            navigate(item.path)
            return
        }
        val assoc = assocRepo.get(Paths.ext(item.name))
        val cat = FileTypes.category(item)
        val useBuiltin = settingsRepo.state.value.builtinMedia
        when {
            assoc == AssocRepo.INTERNAL -> openBuiltin(item)
            assoc != null -> openExternal(item, OpenMode.VIEW, assoc)
            Archives.isArchive(item.name) -> archiveChoice = item
            useBuiltin && cat == Cat.IMAGE -> openMedia(item, isImage = true)
            useBuiltin && (cat == Cat.VIDEO || cat == Cat.AUDIO) -> openMedia(item, isImage = false)
            FileTypes.isText(item.name) && item.size <= MAX_TEXT_BYTES -> openEditor(item)
            else -> openExternal(item, OpenMode.VIEW, null)
        }
    }

    /** Built-in viewer / player / editor, chosen by file type. */
    fun openBuiltin(item: FileItem) {
        when (FileTypes.category(item)) {
            Cat.IMAGE -> openMedia(item, isImage = true)
            Cat.VIDEO, Cat.AUDIO -> openMedia(item, isImage = false)
            else -> openEditor(item)
        }
    }

    private fun openMedia(item: FileItem, isImage: Boolean) {
        val fs = currentFs() ?: return
        if (fs is LocalFs) {
            val wanted: (FileItem) -> Boolean = { f ->
                val c = FileTypes.category(f)
                if (isImage) c == Cat.IMAGE else (c == Cat.VIDEO || c == Cat.AUDIO)
            }
            val list = visibleItems(items, settingsRepo.state.value, "").filter { !it.isDir && wanted(it) }
            val idx = list.indexOfFirst { it.path == item.path }
            if (idx < 0) {
                media = MediaState(listOf(File(item.path)), 0, isImage)
            } else {
                media = MediaState(list.map { File(it.path) }, idx, isImage)
            }
            screen = if (isImage) Screen.IMAGE else Screen.PLAYER
            return
        }
        // remote / root files are downloaded to the cache first
        runOp(R.string.downloading, reload = false) { p ->
            val f = FileOps.toCache(fs, item, p)
            viewModelScope.launch {
                media = MediaState(listOf(f), 0, isImage)
                screen = if (isImage) Screen.IMAGE else Screen.PLAYER
            }
        }
    }

    fun closeMedia() {
        media = null
        screen = Screen.BROWSER
    }

    fun openFileExternally(file: File, mode: OpenMode) {
        _events.trySend(UiEvent.OpenFile(file, FileTypes.mime(file.name), mode, null))
    }

    fun openAsText(item: FileItem) = openEditor(item)

    /** Always shows the system "open with" chooser. */
    fun openWith(item: FileItem) {
        if (item.isDir) return
        openExternal(item, OpenMode.CHOOSER, null)
    }

    fun share(item: FileItem) {
        if (item.isDir) say(R.string.cannot_share_folder) else openExternal(item, OpenMode.SHARE, null)
    }

    private fun openExternal(item: FileItem, mode: OpenMode, pkg: String?) {
        val fs = currentFs() ?: return
        val mime = FileTypes.mime(item.name)
        if (fs is LocalFs) {
            _events.trySend(UiEvent.OpenFile(File(item.path), mime, mode, pkg))
            return
        }
        runOp(R.string.downloading, reload = false) { p ->
            val f = FileOps.toCache(fs, item, p)
            _events.trySend(UiEvent.OpenFile(f, mime, mode, pkg))
        }
    }

    // ---------- archives ----------
    fun dismissArchiveChoice() {
        archiveChoice = null
    }

    fun dismissPassword() {
        passwordPrompt = null
    }

    fun submitPassword(prompt: PasswordPrompt, password: String) {
        passwordPrompt = null
        val file = prompt.browseFile
        if (file != null) startBrowse(file, prompt.item, password) else extractArchive(prompt.item, prompt.toFolder, password)
    }

    /** Opens an archive as a read-only folder (ZIP, 7z, TAR*). */
    fun browseArchive(item: FileItem, password: String? = null) {
        archiveChoice = null
        passwordPrompt = null
        val fs = currentFs() ?: return
        if (!Archives.canBrowse(item.name)) {
            say(R.string.archive_no_browse)
            return
        }
        if (fs is LocalFs) {
            startBrowse(File(item.path), item, password)
            return
        }
        runOp(R.string.downloading, reload = false) { p ->
            val f = FileOps.toCache(fs, item, p)
            viewModelScope.launch { startBrowse(f, item, password) }
        }
    }

    private fun startBrowse(file: File, item: FileItem, password: String?) {
        val cur = place
        if (cur != null) archiveReturn.add(cur to path)
        pendingBrowseItem = item
        val target = Place("arc:${file.absolutePath}", PlaceKind.ARCHIVE, item.name, "/", archive = file, archivePassword = password)
        dropProvider(target.key)
        query = ""
        load(target, "/")
    }

    fun extractArchive(item: FileItem, toFolder: Boolean, password: String? = null) {
        archiveChoice = null
        passwordPrompt = null
        val fs = currentFs() ?: return
        if (fs.readOnly) {
            say(R.string.read_only_hint)
            return
        }
        val dir = path
        pendingArchive = item to toFolder
        runOp(R.string.extracting) { p ->
            val src = if (fs is LocalFs) File(item.path) else FileOps.toCache(fs, item, p)
            val folderName = if (toFolder) Archives.baseName(item.name) else null
            if (fs is LocalFs) {
                val target = if (folderName != null) {
                    File(dir, FileOps.uniqueName(fs, dir, folderName))
                } else {
                    File(dir)
                }
                try {
                    Archives.extract(src, target, password, p)
                } catch (e: PasswordRequired) {
                    if (folderName != null) target.deleteRecursively()
                    throw e
                }
            } else {
                val tmp = File(FileOps.tempDir, "x/${System.nanoTime()}")
                try {
                    Archives.extract(src, tmp, password, p)
                    val children = tmp.listFiles() ?: emptyArray()
                    val dstDir = if (folderName != null) {
                        val d = Paths.join(dir, FileOps.uniqueName(fs, dir, folderName))
                        fs.mkdir(d)
                        d
                    } else {
                        dir
                    }
                    for (c in children) {
                        FileOps.copy(localFs(), FileItem(c.name, c.absolutePath, c.isDirectory), fs, dstDir, p)
                    }
                } finally {
                    tmp.deleteRecursively()
                    src.parentFile?.deleteRecursively()
                }
            }
        }
    }

    private fun localFs(): FsProvider = local

    fun requestCreateArchive(items: List<FileItem>) {
        val fs = currentFs() ?: return
        if (fs !is LocalFs || fs.readOnly) {
            say(R.string.archive_local_only)
            return
        }
        createRequest = CreateArchiveRequest(items)
    }

    fun dismissCreateArchive() {
        createRequest = null
    }

    fun createArchive(items: List<FileItem>, name: String, opt: ArchiveOptions) {
        createRequest = null
        val dir = path
        val ext = opt.format.ext
        val fileName = if (name.lowercase().endsWith(".$ext")) name else "$name.$ext"
        mutate(R.string.archiving, onSuccess = { selection = emptySet() }) { fs, _, p ->
            val out = File(dir, FileOps.uniqueName(fs, dir, fileName))
            val files = items.map { File(it.path) }
            try {
                Archives.create(files, out, opt, p)
            } catch (e: Exception) {
                out.delete()
                throw e
            }
            if (opt.deleteSource) {
                for (f in items) fs.delete(f)
            }
        }
    }

    private fun openEditor(item: FileItem) {
        val fs = currentFs() ?: return
        if (item.size > MAX_TEXT_BYTES) {
            say(R.string.too_large)
            return
        }
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { fs.input(item.path).use { it.readBytes() } }
                if (bytes.size > MAX_TEXT_BYTES || bytes.any { it == 0.toByte() }) {
                    say(R.string.not_text)
                    return@launch
                }
                editor = EditorState(fs, item, String(bytes, Charsets.UTF_8), fs.readOnly)
                screen = Screen.EDITOR
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                sayText(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun saveEditor(text: String) {
        val st = editor ?: return
        if (st.readOnly) {
            say(R.string.read_only_hint)
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    st.fs.output(st.item.path).use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                editor = st.copy(text = text)
                say(R.string.saved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                sayText(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun closeEditor() {
        editor = null
        screen = Screen.BROWSER
        refresh()
    }

    // ---------- properties ----------
    fun showProps(item: FileItem) {
        val fs = currentFs() ?: return
        propsCancel.set(false)
        props = PropsState(item)
        propsJob?.cancel()
        propsJob = viewModelScope.launch {
            val r = try {
                withContext(Dispatchers.IO) { FileOps.sizeOf(fs, item, propsCancel) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                null
            }
            if (props?.item?.path == item.path) props = PropsState(item, r?.first, r?.second, done = true)
        }
    }

    fun closeProps() {
        propsCancel.set(true)
        propsJob?.cancel()
        props = null
    }

    // ---------- servers ----------
    fun newConnection(prefill: Connection? = null, allowed: List<Protocol> = Protocol.entries) {
        val first = allowed.first()
        val base = prefill ?: Connection(UUID.randomUUID().toString(), "", first, "", first.defaultPort)
        connDialog = ConnDialogState(base, isEdit = false, allowed = allowed)
    }

    fun editConnection(c: Connection) {
        val allowed = if (c.protocol == Protocol.SMB) listOf(Protocol.SMB) else listOf(Protocol.FTP, Protocol.SFTP)
        connDialog = ConnDialogState(c, isEdit = true, allowed = allowed)
    }

    fun dismissConnDialog() {
        connDialog = null
    }

    fun submitConnection(c: Connection, save: Boolean) {
        connDialog = null
        dropProvider(c.id)
        if (save) connRepo.upsert(c)
        connect(c)
    }

    fun deleteConnection(c: Connection) {
        connDialog = null
        connRepo.remove(c.id)
        dropProvider(c.id)
        if (place?.conn?.id == c.id) places.firstOrNull()?.let { openPlace(it) }
    }

    fun connect(c: Connection) {
        screen = Screen.BROWSER
        query = ""
        load(Place("conn:${c.id}", PlaceKind.REMOTE, c.name.ifBlank { c.host }, "/", c), null)
    }

    fun testConnection(c: Connection) {
        viewModelScope.launch {
            val fs: FsProvider = when (c.protocol) {
                Protocol.SFTP -> SftpFs(c)
                Protocol.FTP -> FtpFs(c)
                Protocol.SMB -> SmbFs(c)
            }
            val problem = withContext(Dispatchers.IO) {
                try {
                    fs.list(c.path.ifBlank { fs.home() })
                    null
                } catch (e: Throwable) {
                    e.message ?: e.javaClass.simpleName
                } finally {
                    runCatching { fs.close() }
                }
            }
            if (problem == null) say(R.string.test_ok) else sayText(problem)
        }
    }

    /** Opens a device found in the LAN: straight in if it was saved before, otherwise asks for the login once. */
    fun openHost(h: Host) {
        val saved = connRepo.list.value.firstOrNull { it.host == h.ip }
        if (saved != null) {
            connect(saved)
            return
        }
        val protocols = buildList {
            if (h.smb) add(Protocol.SMB)
            if (h.sftp) add(Protocol.SFTP)
            if (h.ftp) add(Protocol.FTP)
        }
        val best = protocols.firstOrNull() ?: Protocol.SMB
        newConnection(
            Connection(UUID.randomUUID().toString(), h.name ?: h.ip, best, h.ip, best.defaultPort),
            protocols.ifEmpty { listOf(Protocol.SMB) },
        )
    }

    // ---------- LAN ----------
    fun startScan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val sub = NetScan.subnet(getApplication<Application>())
            if (sub == null) {
                lan = LanState(done = true, error = R.string.no_network)
                return@launch
            }
            lan = LanState(scanning = true)
            try {
                NetScan.scan(sub).collect { e ->
                    when (e) {
                        is ScanEvent.Progress -> lan = lan.copy(progress = e.fraction)
                        is ScanEvent.Found -> lan = lan.copy(hosts = (lan.hosts + e.host).sortedBy { it.sortKey })
                    }
                }
            } finally {
                lan = lan.copy(scanning = false, done = true)
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
    }

    // ---------- root / settings helpers ----------
    fun setRootMode(mode: RootMode) {
        if (mode == RootMode.DISABLED || mode == RootMode.NORMAL) {
            settingsRepo.update { it.copy(rootMode = mode) }
            refreshPlaces()
            if (place?.kind == PlaceKind.SYSTEM) {
                if (mode == RootMode.DISABLED) places.firstOrNull()?.let { openPlace(it) } else refresh()
            }
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { RootShell.isAvailable() }
            if (ok) {
                settingsRepo.update { it.copy(rootMode = mode) }
                refreshPlaces()
                say(R.string.root_granted)
                if (place?.kind == PlaceKind.SYSTEM) refresh()
            } else {
                say(R.string.root_denied)
            }
        }
    }

    fun remountRw() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { RootShell.exec("mount -o remount,rw / ; mount -o remount,rw /system") }
            }
            say(R.string.remount_done)
        }
    }

    fun importBackground(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2560) sample *= 2
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bmp = app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                        ?: throw IOException("decode failed")
                    File(app.filesDir, BACKGROUND_FILE).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    bmp.recycle()
                    true
                } catch (e: Exception) {
                    false
                }
            }
            if (ok) {
                settingsRepo.update { it.copy(bgMode = BgMode.IMAGE, bgImageVersion = it.bgImageVersion + 1) }
            } else {
                say(R.string.image_failed)
            }
        }
    }

    fun removeBackgroundImage() {
        File(getApplication<Application>().filesDir, BACKGROUND_FILE).delete()
        settingsRepo.update { it.copy(bgMode = BgMode.NONE, bgImageVersion = it.bgImageVersion + 1) }
    }

    fun hasBackgroundImage(): Boolean = File(getApplication<Application>().filesDir, BACKGROUND_FILE).exists()

    override fun onCleared() {
        super.onCleared()
        val all = synchronized(remote) { remote.values.toList().also { remote.clear() } }
        Thread { all.forEach { runCatching { it.close() } } }.start()
    }

    companion object {
        const val BACKGROUND_FILE = "background.jpg"
    }
}
