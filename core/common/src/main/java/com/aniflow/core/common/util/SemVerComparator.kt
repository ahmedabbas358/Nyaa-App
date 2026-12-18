package com.aniflow.core.common.util

/**
 * Pure Kotlin semantic version parser & comparator for GitHub Releases update checks.
 */
object SemVerComparator {

    data class SemVer(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val preRelease: String? = null
    ) : Comparable<SemVer> {
        override fun compareTo(other: SemVer): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            if (patch != other.patch) return patch.compareTo(other.patch)

            return when {
                preRelease == null && other.preRelease == null -> 0
                preRelease == null -> 1
                other.preRelease == null -> -1
                else -> preRelease.compareTo(other.preRelease, ignoreCase = true)
            }
        }
    }

    private val semVerRegex = Regex(
        """^\s*[vV]?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?\s*$"""
    )

    fun parse(raw: String): SemVer? {
        val match = semVerRegex.matchEntire(raw) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: 0
        val patch = match.groupValues[3].toIntOrNull() ?: 0
        val pre = match.groupValues[4].trim().takeIf { it.isNotEmpty() }
        return SemVer(major, minor, patch, pre)
    }

    fun isNewer(candidateTag: String, currentVersion: String): Boolean {
        val candidate = parse(candidateTag) ?: return false
        val current = parse(currentVersion) ?: return false
        return candidate > current
    }
}
