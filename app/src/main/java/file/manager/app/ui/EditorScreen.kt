package file.manager.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import file.manager.app.AppViewModel
import file.manager.app.R
import file.manager.app.Screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(vm: AppViewModel) {
    val st = vm.editor
    if (st == null) {
        LaunchedEffect(Unit) { vm.screen = Screen.BROWSER }
        return
    }
    var text by remember(st.item.path) { mutableStateOf(st.text) }
    val dirty = text != st.text
    var confirmExit by remember { mutableStateOf(false) }

    BackHandler { if (dirty) confirmExit = true else vm.closeEditor() }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(st.item.name + if (dirty) " •" else "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = { if (dirty) confirmExit = true else vm.closeEditor() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                IconButton(enabled = dirty && !st.readOnly, onClick = { vm.saveEditor(text) }) {
                    Icon(Icons.Filled.Save, contentDescription = stringResource(R.string.save))
                }
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = panelColor(), scrolledContainerColor = panelColor()),
        )
        TextField(
            value = text,
            onValueChange = { text = it },
            readOnly = st.readOnly,
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = panelColor(),
                unfocusedContainerColor = panelColor(),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
    }

    if (confirmExit) {
        ConfirmDialog(
            title = stringResource(R.string.discard_title),
            text = stringResource(R.string.discard_text),
            confirm = stringResource(R.string.discard),
            onDismiss = { confirmExit = false },
            onConfirm = {
                confirmExit = false
                vm.closeEditor()
            },
        )
    }
}
