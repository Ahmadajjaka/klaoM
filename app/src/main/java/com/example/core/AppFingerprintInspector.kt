package com.example.core

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import java.security.MessageDigest

data class AppFingerprintReport(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val buildType: String,
    val isDebug: Boolean,
    val sha1: String,
    val sha1PlainLower: String,
    val sha256: String,
    val firebaseProjectId: String,
    val firebaseAppId: String,
    val firestoreDatabaseId: String,
    val appCheckDebugToken: String,
    val deviceSummary: String,
) {
    fun formatForClipboard(): String = buildString {
        appendLine("=== مُعلِّم PRO — بصمات التطبيق والجهاز لـ Firebase ===")
        appendLine("Package Name (applicationId): $packageName")
        appendLine("Build Type: $buildType (v$versionName / code $versionCode)")
        appendLine("SHA-1: $sha1")
        appendLine("SHA-1 (hex): $sha1PlainLower")
        appendLine("SHA-256: $sha256")
        appendLine("Firebase Project ID: $firebaseProjectId")
        appendLine("Firebase App ID: $firebaseAppId")
        appendLine("Firestore DB ID: $firestoreDatabaseId")
        if (isDebug) {
            appendLine(
                "App Check Debug Token: ${
                    appCheckDebugToken.ifBlank { "لم يتولّد بعد — اضغط تحديث بعد ثوانٍ أو راجع Logcat" }
                }"
            )
        }
        appendLine("Device: $deviceSummary")
    }.trim()
}

object AppFingerprintInspector {

    private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
    private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

    fun inspect(context: Context): AppFingerprintReport {
        val pkgName = context.packageName
        val pkgInfo = getPackageInfoWithSignatures(context, pkgName)
        val versionName = pkgInfo?.versionName ?: BuildConfig.VERSION_NAME
        val versionCode = if (pkgInfo != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
            else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
        } else {
            BuildConfig.VERSION_CODE.toLong()
        }

        val signatures = extractSignatures(pkgInfo)
        val firstCertBytes = signatures.firstOrNull()?.toByteArray()

        val sha1Bytes = firstCertBytes?.let { digest("SHA-1", it) }
        val sha256Bytes = firstCertBytes?.let { digest("SHA-256", it) }

        val sha1Colon = sha1Bytes?.toColonHex() ?: "غير متاح"
        val sha1Plain = sha1Bytes?.joinToString("") { "%02x".format(it) } ?: ""
        val sha256Colon = sha256Bytes?.toColonHex() ?: "غير متاح"

        val firebaseOpts = runCatching { FirebaseApp.getInstance().options }.getOrNull()
        val projectId = firebaseOpts?.projectId ?: "غير معرّف"
        val firebaseAppId = firebaseOpts?.applicationId ?: "غير معرّف"
        val firestoreDbId = runCatching {
            context.getString(R.string.firestore_database_id)
        }.getOrDefault("")

        val appCheckDebugToken = if (BuildConfig.DEBUG) {
            runCatching {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE,
                )
                prefs.getString(DEBUG_SECRET_KEY, "").orEmpty()
            }.getOrDefault("")
        } else {
            ""
        }

        val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        val deviceSummary = "$manufacturer $model • Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"

        return AppFingerprintReport(
            packageName = pkgName,
            versionName = versionName,
            versionCode = versionCode,
            buildType = BuildConfig.BUILD_TYPE.uppercase(),
            isDebug = BuildConfig.DEBUG,
            sha1 = sha1Colon,
            sha1PlainLower = sha1Plain,
            sha256 = sha256Colon,
            firebaseProjectId = projectId,
            firebaseAppId = firebaseAppId,
            firestoreDatabaseId = firestoreDbId,
            appCheckDebugToken = appCheckDebugToken,
            deviceSummary = deviceSummary,
        )
    }

    private fun getPackageInfoWithSignatures(context: Context, packageName: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES,
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNATURES,
                )
            }
        }.getOrNull()
    }

    private fun extractSignatures(pkgInfo: PackageInfo?): List<Signature> {
        if (pkgInfo == null) return emptyList()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pkgInfo.signingInfo ?: return emptyList()
            val arr = if (info.hasMultipleSigners()) {
                info.apkContentsSigners
            } else {
                info.signingCertificateHistory
            }
            arr?.toList().orEmpty()
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.toList().orEmpty()
        }
    }

    private fun digest(algorithm: String, input: ByteArray): ByteArray =
        MessageDigest.getInstance(algorithm).digest(input)

    private fun ByteArray.toColonHex(): String =
        joinToString(":") { "%02X".format(it) }
}
