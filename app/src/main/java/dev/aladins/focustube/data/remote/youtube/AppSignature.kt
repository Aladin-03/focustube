package dev.aladins.focustube.data.remote.youtube

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * Who is calling YouTube, for a key restricted to Android apps in Google Cloud: the running app's
 * package name and the SHA-1 of the certificate it is signed with (upper-case hex, no colons).
 * Read from the app itself, never hard-coded, so debug, staging and release each send their own.
 * Neither is secret: the certificate is public in every APK.
 */
data class AppSignature(val packageName: String, val certSha1: String?) {
    companion object {
        /** Reads the running app's signature (once per process: callers keep it). */
        fun of(context: Context): AppSignature =
            AppSignature(context.packageName, signingCert(context)?.let { sha1Hex(it) })

        /** SHA-1 of [bytes] as upper-case hex without separators, as Google expects it. */
        fun sha1Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02X".format(it) }

        @Suppress("DEPRECATION")
        private fun signingCert(context: Context): ByteArray? {
            val pm = context.packageManager
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                    .signatures?.firstOrNull()?.toByteArray()
            }
        }
    }
}
