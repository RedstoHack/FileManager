package file.manager.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import file.manager.app.ArchiveFormat
import file.manager.app.ArchiveOptions
import file.manager.app.SevenMethod
import file.manager.app.ZipEnc
import file.manager.app.ZipLevel
import file.manager.app.Connection
import file.manager.app.DateFmt
import file.manager.app.OpState
import file.manager.app.Paths
import file.manager.app.PropsState
import file.manager.app.Protocol
import file.manager.app.R
import file.manager.app.formatSize

fun isValidName(s: String): Boolean {
    val t = s.trim()
    return t.isNotEmpty() && !t.contains('/') && t != "." && t != ".." && !t.contains('\u0000')
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initial: String,
    confirm: String,
    selectBaseName: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val dot = initial.lastIndexOf('.')
    val selEnd = if (selectBaseName && dot > 0) dot else initial.length
    var tf by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, selEnd))) }
    val focus = remember { FocusRequester() }
    val valid = isValidName(tf.text)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = tf,
                onValueChange = { tf = it },
                label = { Text(label) },
                singleLine = true,
                isError = tf.text.isNotEmpty() && !valid,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (valid) onConfirm(tf.text.trim()) }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(tf.text.trim()) }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmColor: Color? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirm, color = confirmColor ?: Color.Unspecified) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun OperationDialog(state: OpState, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(state.title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if (state.current.isNotEmpty()) {
                    Text(state.current, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (state.bytes > 0) {
                    Text(
                        formatSize(state.bytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun PropsDialog(state: PropsState, onClose: () -> Unit) {
    val item = state.item
    @Composable
    fun row(label: String, value: String) {
        Column(Modifier.padding(vertical = 4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.properties), maxLines = 1) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                row(stringResource(R.string.prop_name), item.name)
                row(stringResource(R.string.prop_path), item.path)
                row(
                    stringResource(R.string.prop_type),
                    if (item.isDir) stringResource(R.string.type_folder) else {
                        val e = Paths.ext(item.name)
                        if (e.isEmpty()) stringResource(R.string.type_file) else e.uppercase()
                    },
                )
                val sizeText = when {
                    !state.done && item.isDir -> stringResource(R.string.calculating)
                    state.bytes != null -> formatSize(state.bytes)
                    item.isDir -> "?"
                    else -> formatSize(item.size)
                }
                row(stringResource(R.string.prop_size), sizeText)
                if (item.isDir && state.count != null) {
                    row(stringResource(R.string.prop_contents), stringResource(R.string.files_count, state.count))
                }
                val date = DateFmt.format(item.modified)
                if (date.isNotEmpty()) row(stringResource(R.string.prop_modified), date)
                item.perms?.let { row(stringResource(R.string.prop_perms), it) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

class MenuAction(val icon: ImageVector, val label: String, val color: Color? = null, val onClick: () -> Unit)

@Composable
fun ItemMenuDialog(title: String, actions: List<MenuAction>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                actions.forEach { a ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .tvFocus(RoundedCornerShape(12.dp))
                            .clickable {
                                onDismiss()
                                a.onClick()
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(a.icon, contentDescription = null, tint = a.color ?: MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(16.dp))
                        Text(a.label, color = a.color ?: Color.Unspecified)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
fun ConnectionDialog(
    initial: Connection,
    isEdit: Boolean,
    protocols: List<Protocol>,
    onDismiss: () -> Unit,
    onSubmit: (Connection, Boolean) -> Unit,
    onDelete: (() -> Unit)?,
    onTest: (Connection) -> Unit,
) {
    var protocol by remember { mutableStateOf(initial.protocol) }
    var name by remember { mutableStateOf(initial.name) }
    var host by remember { mutableStateOf(initial.host) }
    var port by remember { mutableStateOf(initial.port.toString()) }
    var user by remember { mutableStateOf(initial.user) }
    var pass by remember { mutableStateOf(initial.password) }
    var domain by remember { mutableStateOf(initial.domain) }
    var path by remember { mutableStateOf(initial.path) }
    var save by remember { mutableStateOf(true) }
    val portInt = port.toIntOrNull()
    val valid = host.isNotBlank() && portInt != null && portInt in 1..65535

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isEdit) R.string.edit_server else R.string.add_server)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (protocols.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    protocols.forEach { p ->
                        FilterChip(
                            selected = protocol == p,
                            onClick = {
                                if (protocol != p) {
                                    if (port == protocol.defaultPort.toString()) port = p.defaultPort.toString()
                                    protocol = p
                                }
                            },
                            label = { Text(p.label) },
                            modifier = Modifier.tvFocus(RoundedCornerShape(8.dp)),
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.conn_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it.trim() },
                    label = { Text(stringResource(R.string.conn_host)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text(stringResource(R.string.conn_port)) },
                    singleLine = true,
                    isError = portInt == null || portInt !in 1..65535,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text(stringResource(R.string.conn_user)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text(stringResource(R.string.conn_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                )
                if (protocol == Protocol.SMB) {
                    OutlinedTextField(
                        value = domain,
                        onValueChange = { domain = it },
                        label = { Text(stringResource(R.string.conn_domain)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    )
                }
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = {
                        Text(stringResource(if (protocol == Protocol.SMB) R.string.conn_share else R.string.conn_path))
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                )
                Text(
                    stringResource(if (protocol == Protocol.FTP) R.string.hint_ftp else if (protocol == Protocol.SMB) R.string.hint_smb else R.string.hint_sftp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .tvFocus(RoundedCornerShape(8.dp))
                        .clickable { save = !save },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = save, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.save_server))
                }
                TextButton(
                    enabled = valid,
                    onClick = {
                        val p = path.trim()
                        onTest(
                            Connection(
                                id = initial.id,
                                name = name.trim().ifEmpty { host },
                                protocol = protocol,
                                host = host,
                                port = portInt ?: protocol.defaultPort,
                                user = user.trim(),
                                password = pass,
                                domain = domain.trim(),
                                path = if (p.isEmpty() || p.startsWith("/")) p else "/$p",
                            ),
                        )
                    },
                ) { Text(stringResource(R.string.test_connection)) }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.delete_server), color = LocalDeleteColor.current)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    val p = path.trim()
                    onSubmit(
                        Connection(
                            id = initial.id,
                            name = name.trim().ifEmpty { host },
                            protocol = protocol,
                            host = host,
                            port = portInt ?: protocol.defaultPort,
                            user = user.trim(),
                            password = pass,
                            domain = domain.trim(),
                            path = if (p.isEmpty() || p.startsWith("/")) p else "/$p",
                        ),
                        save,
                    )
                },
            ) { Text(stringResource(R.string.connect)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun PasswordDialog(name: String, wrong: Boolean, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var pass by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (wrong) {
                    Text(
                        stringResource(R.string.password_wrong),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text(stringResource(R.string.conn_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (pass.isNotEmpty()) onSubmit(pass) }),
                    modifier = Modifier.focusRequester(focus),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = pass.isNotEmpty(), onClick = { onSubmit(pass) }) {
                Text(stringResource(R.string.extract))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateArchiveDialog(
    defaultName: String,
    onDismiss: () -> Unit,
    onCreate: (String, ArchiveOptions) -> Unit,
) {
    var name by remember { mutableStateOf(defaultName) }
    var format by remember { mutableStateOf(ArchiveFormat.ZIP) }
    var level by remember { mutableStateOf(ZipLevel.NORMAL) }
    var enc by remember { mutableStateOf(ZipEnc.NONE) }
    var method by remember { mutableStateOf(SevenMethod.LZMA2) }
    var pass by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var deleteSource by remember { mutableStateOf(false) }
    val nameOk = isValidName(name)
    val encrypted = format == ArchiveFormat.ZIP && enc != ZipEnc.NONE
    val passOk = !encrypted || (pass.isNotEmpty() && pass == pass2)

    @Composable
    fun label(res: Int) {
        Text(stringResource(res), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_to_archive)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.archive_name)) },
                    singleLine = true,
                    isError = name.isNotEmpty() && !nameOk,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                label(R.string.archive_format)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArchiveFormat.entries.forEach { f ->
                        FilterChip(
                            selected = format == f,
                            onClick = { format = f },
                            label = { Text(f.label) },
                            modifier = Modifier.tvFocus(RoundedCornerShape(8.dp)),
                        )
                    }
                }
                when (format) {
                    ArchiveFormat.ZIP -> {
                        label(R.string.archive_level)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ZipLevel.STORE to R.string.level_store,
                                ZipLevel.FAST to R.string.level_fast,
                                ZipLevel.NORMAL to R.string.level_normal,
                                ZipLevel.MAXIMUM to R.string.level_maximum,
                                ZipLevel.ULTRA to R.string.level_ultra,
                            ).forEach { (v, res) ->
                                FilterChip(
                                    selected = level == v,
                                    onClick = { level = v },
                                    label = { Text(stringResource(res)) },
                                    modifier = Modifier.tvFocus(RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                        label(R.string.archive_encryption)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ZipEnc.NONE to stringResource(R.string.enc_none),
                                ZipEnc.ZIPCRYPTO to "ZipCrypto",
                                ZipEnc.AES128 to "AES-128",
                                ZipEnc.AES192 to "AES-192",
                                ZipEnc.AES256 to "AES-256",
                            ).forEach { (v, text) ->
                                FilterChip(
                                    selected = enc == v,
                                    onClick = { enc = v },
                                    label = { Text(text) },
                                    modifier = Modifier.tvFocus(RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                        if (enc == ZipEnc.ZIPCRYPTO) {
                            Text(
                                stringResource(R.string.enc_zipcrypto_warn),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (encrypted) {
                            OutlinedTextField(
                                value = pass,
                                onValueChange = { pass = it },
                                label = { Text(stringResource(R.string.conn_password)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                            )
                            OutlinedTextField(
                                value = pass2,
                                onValueChange = { pass2 = it },
                                label = { Text(stringResource(R.string.archive_pass_repeat)) },
                                singleLine = true,
                                isError = pass2.isNotEmpty() && pass != pass2,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            )
                        }
                    }
                    ArchiveFormat.SEVEN_Z -> {
                        label(R.string.archive_method)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                SevenMethod.LZMA2 to "LZMA2",
                                SevenMethod.BZIP2 to "BZip2",
                                SevenMethod.DEFLATE to "Deflate",
                                SevenMethod.COPY to stringResource(R.string.level_store),
                            ).forEach { (v, text) ->
                                FilterChip(
                                    selected = method == v,
                                    onClick = { method = v },
                                    label = { Text(text) },
                                    modifier = Modifier.tvFocus(RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                        Text(
                            stringResource(R.string.archive_7z_nopass),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> Text(
                        stringResource(R.string.archive_tar_nopass),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .tvFocus(RoundedCornerShape(8.dp))
                        .clickable { deleteSource = !deleteSource },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = deleteSource, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.archive_delete_source))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = nameOk && passOk,
                onClick = {
                    onCreate(
                        name.trim(),
                        ArchiveOptions(
                            format = format,
                            level = level,
                            enc = if (format == ArchiveFormat.ZIP) enc else ZipEnc.NONE,
                            password = if (encrypted) pass else null,
                            sevenMethod = method,
                            deleteSource = deleteSource,
                        ),
                    )
                },
            ) { Text(stringResource(R.string.create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
