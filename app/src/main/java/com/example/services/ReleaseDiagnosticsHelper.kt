package com.example.services

import android.content.Context
import android.content.pm.PackageManager
import com.example.BuildConfig
import com.example.R
import com.example.security.SecureKeyVault

data class ReleaseDiagnosticReport(
    val versionLabel: String,
    val buildModeLabel: String,
    val appNameLengthOk: Boolean,
    val storagePermissionFree: Boolean,
    val accessibilityDeclared: Boolean,
    val quickTileDeclared: Boolean,
    val firestoreConfigPresent: Boolean,
    val storedKeyCount: Int
) {
    val allPassed: Boolean
        get() = appNameLengthOk && storagePermissionFree && accessibilityDeclared && quickTileDeclared && firestoreConfigPresent
}

object ReleaseDiagnosticsHelper {
    fun runAudit(context: Context): ReleaseDiagnosticReport {
        val appName = runCatching { context.getString(R.string.app_name) }.getOrDefault("")
        val hasDbId = runCatching { context.getString(R.string.firestore_database_id).isNotBlank() }.getOrDefault(false)

        val pkgInfo = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES
            )
        }.getOrNull()

        val permissions = pkgInfo?.requestedPermissions?.toSet().orEmpty()
        val hasBroadStorage = permissions.any {
            it == "android.permission.READ_EXTERNAL_STORAGE" ||
                it == "android.permission.WRITE_EXTERNAL_STORAGE" ||
                it == "android.permission.READ_MEDIA_IMAGES" ||
                it == "android.permission.READ_MEDIA_VIDEO"
        }

        val services = pkgInfo?.services?.map { it.name }.orEmpty()
        val hasAccessibility = services.any { it.endsWith("IronmanAccessibilityService") }
        val hasQuickTile = services.any { it.endsWith("IronmanQuickTileService") }

        return ReleaseDiagnosticReport(
            versionLabel = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            buildModeLabel = if (BuildConfig.DEBUG) "Debug" else "Release",
            appNameLengthOk = appName.isNotBlank() && appName.length <= 30,
            storagePermissionFree = !hasBroadStorage,
            accessibilityDeclared = hasAccessibility,
            quickTileDeclared = hasQuickTile,
            firestoreConfigPresent = hasDbId,
            storedKeyCount = SecureKeyVault.countStoredSecrets(context)
        )
    }
}
