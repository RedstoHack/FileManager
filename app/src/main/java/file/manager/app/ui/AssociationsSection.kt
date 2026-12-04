package file.manager.app.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import file.manager.app.AppViewModel
import file.manager.app.AssocRepo
import file.manager.app.FileTypes
import file.manager.app.R

private class AppChoice(val pkg: String, val label: String)

private fun labelFor(ctx: Context, pkg: String): String = try {
    val pm = ctx.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
} catch (e: Exception) {
    pkg
}

/** Apps that can open files of the given extension. */
private fun appsFor(ctx: Context, ext: String): List<AppChoice> {
    val mime = FileTypes.mime("file.$ext")
    val intent = Intent(Intent.ACTION_VIEW).setType(mime)
    val pm = ctx.packageManager
    return pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        .map { it.activityInfo.packageName }
        .filter { it != ctx.packageName }
        .distinct()
        .map { AppChoice(it, labelFor(ctx, it)) }
        .sortedBy { it.label.lowercase() }
}

@Composable
fun AssociationsSection(vm: AppViewModel) {
    val ctx = LocalContext.current
    val map by vm.assocRepo.map.collectAsState()
    var adding by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.assoc_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        map.forEach { (ext, target) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(".$ext", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (target == AssocRepo.INTERNAL) stringResource(R.string.assoc_builtin) else labelFor(ctx, target),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { vm.assocRepo.remove(ext) }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.delete))
                }
            }
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            OutlinedButton(onClick = { adding = true }) { Text(stringResource(R.string.assoc_add)) }
        }
    }

    if (adding) {
        var ext by remember { mutableStateOf("") }
        val clean = ext.trim().trimStart('.').lowercase()
        val apps = remember(clean) { if (clean.isEmpty()) emptyList() else appsFor(ctx, clean) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.assoc_add)) },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = ext,
                        onValueChange = { v -> ext = v.filter { it.isLetterOrDigit() || it == '.' }.take(12) },
                        label = { Text(stringResource(R.string.assoc_ext)) },
                        placeholder = { Text("txt") },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Done),
                    )
                    if (clean.isNotEmpty()) {
                        ChoiceRow(stringResource(R.string.assoc_builtin)) {
                            vm.assocRepo.set(clean, AssocRepo.INTERNAL)
                            adding = false
                        }
                        apps.forEach { a ->
                            ChoiceRow(a.label) {
                                vm.assocRepo.set(clean, a.pkg)
                                adding = false
                            }
                        }
                        if (apps.isEmpty()) {
                            Text(
                                stringResource(R.string.assoc_no_apps),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ChoiceRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvFocus(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = false, onClick = null)
        Text(label, modifier = Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
