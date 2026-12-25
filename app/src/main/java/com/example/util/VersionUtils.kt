package com.example.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.BuildConfig

enum class SemVerBump {
    PATCH,
    MINOR,
    MAJOR,
}

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
) {
    fun format(): String = "V $major.$minor.$patch"

    fun bump(type: SemVerBump): SemVer = when (type) {
        SemVerBump.PATCH -> copy(patch = patch + 1)
        SemVerBump.MINOR -> SemVer(major = major, minor = minor + 1, patch = 0)
        SemVerBump.MAJOR -> SemVer(major = major + 1, minor = 0, patch = 0)
    }

    companion object {
        private val semVerRegex = Regex("""V?\s*(\d+)\.(\d+)\.(\d+)""")

        fun parse(raw: String?): SemVer? {
            if (raw.isNullOrBlank()) return null
            val match = semVerRegex.find(raw.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            return SemVer(major = major, minor = minor, patch = patch)
        }
    }
}

data class AppVersionInfo(
    val versionName: String,
    val versionCode: Long,
)

object VersionUtils {
    fun getAppVersionInfo(context: Context): AppVersionInfo {
        return try {
            val packageManager = context.packageManager
            val packageName = context.packageName
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }
            val rawName = packageInfo.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
            val formattedName = SemVer.parse(rawName)?.format() ?: rawName
            AppVersionInfo(versionName = formattedName, versionCode = code)
        } catch (_: Exception) {
            AppVersionInfo(
                versionName = SemVer.parse(BuildConfig.VERSION_NAME)?.format() ?: BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE.toLong(),
            )
        }
    }
}
