package file.manager.app

import android.Manifest
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import file.manager.app.ui.AppRoot
import file.manager.app.ui.LocalIsTv
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private var hasAccess by mutableStateOf(false)

    private val legacyPermission =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { updateAccess() }

    /** Applies the language chosen in settings ("auto" = follow the device; English is the fallback). */
    override fun attachBaseContext(newBase: Context) {
        val lang = newBase.getSharedPreferences(SettingsRepo.PREFS, Context.MODE_PRIVATE).getString("language", "auto")
        if (lang == null || lang == "auto") {
            super.attachBaseContext(newBase)
        } else {
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(Locale(lang))
            super.attachBaseContext(newBase.createConfigurationContext(config))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        hasAccess = checkAccess()
        val tv = isTvDevice(this)
        setContent {
            val isTv = remember { tv }
            CompositionLocalProvider(LocalIsTv provides isTv) {
                AppRoot(
                    vm = vm,
                    hasAccess = hasAccess,
                    requestAccess = { requestAccess() },
                    onLanguageChanged = { recreate() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateAccess()
    }

    /** All-files access (Android 11+), or the classic storage permission (older Android, Android TV). */
    private fun checkAccess(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) return true
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun updateAccess() {
        val now = checkAccess()
        val gained = now && !hasAccess
        hasAccess = now
        if (gained) {
            vm.refreshPlaces()
            vm.refresh()
        }
    }

    private fun requestAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // phones: the "all files access" screen; Android TV usually has none -> fall back to the normal permission dialog
            val opened = try {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")),
                )
                true
            } catch (e: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    true
                } catch (e2: Exception) {
                    false
                }
            }
            if (opened) return
        }
        legacyPermission.launch(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
        )
    }

    private fun isTvDevice(ctx: Context): Boolean {
        val ui = ctx.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        val pm = ctx.packageManager
        return ui.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    }
}
