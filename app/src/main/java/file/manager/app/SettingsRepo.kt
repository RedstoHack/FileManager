package file.manager.app

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }
enum class BgMode { NONE, COLOR, GRADIENT, IMAGE }
enum class SortBy { NAME, SIZE, DATE, TYPE }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val accent: Int = 0xFF2F6BFF.toInt(),
    val folderColor: Int = 0,
    val bgMode: BgMode = BgMode.NONE,
    val bgColor1: Int = 0xFF1B2A41.toInt(),
    val bgColor2: Int = 0xFF324A5F.toInt(),
    val bgDim: Float = 0.45f,
    val bgImageVersion: Int = 0,
    val showHidden: Boolean = false,
    val gridView: Boolean = false,
    val gridSize: Int = 112,
    val sortBy: SortBy = SortBy.NAME,
    val sortAsc: Boolean = true,
    val foldersFirst: Boolean = true,
    val confirmDelete: Boolean = true,
    val menuOnSelect: Boolean = true,
    val builtinMedia: Boolean = true,
    val animations: Boolean = true,
    val animSpeed: Float = 1f,
    val language: String = "auto",
    val iconColor: String = "blue",
    val rootMode: RootMode = RootMode.NORMAL,
    val thumbnails: Boolean = false,
    val folderIcons: Boolean = true,
    val autoRefresh: Boolean = true,
    val showFab: Boolean = false,
    val deleteColor: Int = 0xFFE53935.toInt(),
    val navScale: Float = 1f,
    val navCompact: Float = 0f,
) {
    val rootEnabled: Boolean get() = rootMode == RootMode.SUPERUSER || rootMode == RootMode.SUPERUSER_RW
}

private inline fun <reified T : Enum<T>> enumOf(v: String?, d: T): T =
    runCatching { enumValueOf<T>(v ?: "") }.getOrDefault(d)

class SettingsRepo(ctx: Context) {
    private val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            themeMode = enumOf(sp.getString("themeMode", null), d.themeMode),
            dynamicColor = sp.getBoolean("dynamicColor", d.dynamicColor),
            accent = sp.getInt("accent", d.accent),
            folderColor = sp.getInt("folderColor", d.folderColor),
            bgMode = enumOf(sp.getString("bgMode", null), d.bgMode),
            bgColor1 = sp.getInt("bgColor1", d.bgColor1),
            bgColor2 = sp.getInt("bgColor2", d.bgColor2),
            bgDim = sp.getFloat("bgDim", d.bgDim),
            bgImageVersion = sp.getInt("bgImageVersion", d.bgImageVersion),
            showHidden = sp.getBoolean("showHidden", d.showHidden),
            gridView = sp.getBoolean("gridView", d.gridView),
            gridSize = sp.getInt("gridSize", d.gridSize),
            sortBy = enumOf(sp.getString("sortBy", null), d.sortBy),
            sortAsc = sp.getBoolean("sortAsc", d.sortAsc),
            foldersFirst = sp.getBoolean("foldersFirst", d.foldersFirst),
            confirmDelete = sp.getBoolean("confirmDelete", d.confirmDelete),
            menuOnSelect = sp.getBoolean("menuOnSelect", d.menuOnSelect),
            builtinMedia = sp.getBoolean("builtinMedia", d.builtinMedia),
            animations = sp.getBoolean("animations", d.animations),
            animSpeed = sp.getFloat("animSpeed", d.animSpeed),
            language = sp.getString("language", d.language) ?: d.language,
            iconColor = sp.getString("iconColor", d.iconColor) ?: d.iconColor,
            rootMode = enumOf(
                sp.getString("rootMode", null),
                if (sp.getBoolean("rootEnabled", false)) RootMode.SUPERUSER else d.rootMode,
            ),
            thumbnails = sp.getBoolean("thumbnails", d.thumbnails),
            folderIcons = sp.getBoolean("folderIcons", d.folderIcons),
            autoRefresh = sp.getBoolean("autoRefresh", d.autoRefresh),
            showFab = sp.getBoolean("showFab", d.showFab),
            deleteColor = sp.getInt("deleteColor", d.deleteColor),
            navScale = sp.getFloat("navScale", d.navScale),
            navCompact = sp.getFloat("navCompact", d.navCompact),
        )
    }

    fun update(block: (AppSettings) -> AppSettings) {
        val n = block(_state.value)
        _state.value = n
        sp.edit()
            .putString("themeMode", n.themeMode.name)
            .putBoolean("dynamicColor", n.dynamicColor)
            .putInt("accent", n.accent)
            .putInt("folderColor", n.folderColor)
            .putString("bgMode", n.bgMode.name)
            .putInt("bgColor1", n.bgColor1)
            .putInt("bgColor2", n.bgColor2)
            .putFloat("bgDim", n.bgDim)
            .putInt("bgImageVersion", n.bgImageVersion)
            .putBoolean("showHidden", n.showHidden)
            .putBoolean("gridView", n.gridView)
            .putInt("gridSize", n.gridSize)
            .putString("sortBy", n.sortBy.name)
            .putBoolean("sortAsc", n.sortAsc)
            .putBoolean("foldersFirst", n.foldersFirst)
            .putBoolean("confirmDelete", n.confirmDelete)
            .putBoolean("menuOnSelect", n.menuOnSelect)
            .putBoolean("builtinMedia", n.builtinMedia)
            .putBoolean("animations", n.animations)
            .putFloat("animSpeed", n.animSpeed)
            .putString("language", n.language)
            .putString("iconColor", n.iconColor)
            .putString("rootMode", n.rootMode.name)
            .putBoolean("thumbnails", n.thumbnails)
            .putBoolean("folderIcons", n.folderIcons)
            .putBoolean("autoRefresh", n.autoRefresh)
            .putBoolean("showFab", n.showFab)
            .putInt("deleteColor", n.deleteColor)
            .putFloat("navScale", n.navScale)
            .putFloat("navCompact", n.navCompact)
            .apply()
    }

    companion object {
        const val PREFS = "settings"
    }
}

/** Per-extension choice of the app that opens a file: a package name, or "internal" for the built-in editor. */
class AssocRepo(ctx: Context) {
    private val sp = ctx.getSharedPreferences("associations", Context.MODE_PRIVATE)
    private val _map = MutableStateFlow(load())
    val map: StateFlow<Map<String, String>> = _map

    private fun load(): Map<String, String> =
        sp.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap().toSortedMap()

    fun get(ext: String): String? = _map.value[ext]

    fun set(ext: String, target: String) {
        sp.edit().putString(ext, target).apply()
        _map.value = load()
    }

    fun remove(ext: String) {
        sp.edit().remove(ext).apply()
        _map.value = load()
    }

    companion object {
        const val INTERNAL = "internal"
    }
}
