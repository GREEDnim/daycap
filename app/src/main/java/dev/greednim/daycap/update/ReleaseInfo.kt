package dev.greednim.daycap.update

/** A GitHub release that carries a downloadable APK, enough to offer an update. */
data class ReleaseInfo(
    val versionName: String,
    val tagName: String,
    val apkUrl: String,
    val apkFileName: String,
    val sizeBytes: Long,
    val changelog: String?,
    val pageUrl: String,
)
