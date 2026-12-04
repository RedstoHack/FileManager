package file.manager.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** Launcher icon recolouring through <activity-alias> entries declared in the manifest. */
object IconManager {
    val options: List<Pair<String, Int>> = listOf(
        "blue" to 0xFF2F6BFF.toInt(),
        "green" to 0xFF2E9E5B.toInt(),
        "orange" to 0xFFF57C00.toInt(),
        "red" to 0xFFD32F2F.toInt(),
        "purple" to 0xFF7B3FE4.toInt(),
        "teal" to 0xFF00897B.toInt(),
        "pink" to 0xFFE91E63.toInt(),
        "graphite" to 0xFF37474F.toInt(),
    )

    private fun component(ctx: Context, key: String) =
        ComponentName(ctx.packageName, "file.manager.app.Icon" + key.replaceFirstChar { it.uppercase() })

    fun apply(ctx: Context, key: String) {
        val pm = ctx.packageManager
        // enable the chosen alias first so the app never has zero launcher entries
        pm.setComponentEnabledSetting(
            component(ctx, key),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        for ((k, _) in options) {
            if (k == key) continue
            pm.setComponentEnabledSetting(
                component(ctx, k),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
