package com.aniflow.core.common.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerComparatorTest {

    @Test
    fun `parse handles v prefix two-part and prerelease versions`() {
        assertEquals(SemVerComparator.SemVer(2, 3, 0, null), SemVerComparator.parse("v2.3.0"))
        assertEquals(SemVerComparator.SemVer(2, 4, 0, null), SemVerComparator.parse("2.4"))
        assertEquals(SemVerComparator.SemVer(2, 3, 1, "rc1"), SemVerComparator.parse("V2.3.1-rc1"))
        assertNull(SemVerComparator.parse("invalid-version"))
    }

    @Test
    fun `isNewer compares semantic versions accurately`() {
        assertTrue(SemVerComparator.isNewer("v2.3.1", "2.3.0"))
        assertTrue(SemVerComparator.isNewer("v3.0.0", "2.9.9"))
        assertTrue(SemVerComparator.isNewer("v2.3.0", "2.3.0-beta.1"))
        assertFalse(SemVerComparator.isNewer("v2.3.0", "2.3.0"))
        assertFalse(SemVerComparator.isNewer("v2.2.0", "2.3.0"))
        assertFalse(SemVerComparator.isNewer("v2.3.0-rc1", "2.3.0"))
    }
}
