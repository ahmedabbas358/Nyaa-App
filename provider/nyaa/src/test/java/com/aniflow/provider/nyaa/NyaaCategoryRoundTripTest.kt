package com.aniflow.provider.nyaa

import com.aniflow.provider.core.model.ProviderCategory
import com.aniflow.provider.core.model.ProviderSearchRequest
import com.aniflow.provider.nyaa.client.NyaaUrlBuilder
import com.aniflow.provider.nyaa.model.NyaaCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NyaaCategoryRoundTripTest {

    @Test
    fun all24NyaaCategories_roundTripLosslesslyThroughProviderCategoryAndUrlBuilder() {
        val urlBuilder = NyaaUrlBuilder()
        val entries = NyaaCategory.entries

        // 0_0 + 23 categories/subcategories (5 anime + 3 audio + 4 lit + 5 live action + 3 pictures + 3 software)
        assertEquals(24, entries.size)

        val seenCodes = mutableSetOf<String>()
        for (cat in entries) {
            assertTrue("Duplicate code ${cat.code}", seenCodes.add(cat.code))
            val providerCat = ProviderCategory.fromCode(cat.code)
            val backToNyaa = NyaaCategory.fromProviderCategory(providerCat)
            assertEquals("Round-trip failed for ${cat.code} ($providerCat)", cat, backToNyaa)
            assertEquals("fromCode failed for ${cat.code}", cat, NyaaCategory.fromCode(cat.code))

            val searchUrl = urlBuilder.buildSearchUrl(
                ProviderSearchRequest(query = "Test", category = providerCat)
            )
            assertTrue(
                "Expected c=${cat.code} in $searchUrl",
                searchUrl.contains("c=${cat.code}")
            )
        }
    }

    @Test
    fun unknownCategoryCode_preservesCustomAndMapsToAllInNyaa() {
        assertEquals(ProviderCategory.All, ProviderCategory.fromCode(null))
        assertEquals(ProviderCategory.All, ProviderCategory.fromCode(""))
        assertEquals(ProviderCategory.All, ProviderCategory.fromCode("0_0"))
        assertEquals(ProviderCategory.Custom("9_9", "9_9"), ProviderCategory.fromCode("9_9"))
        assertEquals(NyaaCategory.All, NyaaCategory.fromCode("9_9"))
        assertEquals(NyaaCategory.All, NyaaCategory.fromProviderCategory(ProviderCategory.fromCode("9_9")))
        assertEquals(NyaaCategory.All, NyaaCategory.fromProviderCategory(null))
    }
}
