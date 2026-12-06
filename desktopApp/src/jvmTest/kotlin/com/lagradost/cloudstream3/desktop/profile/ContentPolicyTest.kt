package com.lagradost.cloudstream3.desktop.profile

import com.lagradost.cloudstream3.TvType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContentPolicyTest {

    @Test
    fun ratingStringsNormalise() {
        assertEquals(0, RatingScale.levelOf("G"))
        assertEquals(0, RatingScale.levelOf(" tv-y "))
        assertEquals(1, RatingScale.levelOf("PG"))
        assertEquals(1, RatingScale.levelOf("US: TV-PG"))
        assertEquals(2, RatingScale.levelOf("PG-13"))
        assertEquals(2, RatingScale.levelOf("13+"))
        assertEquals(RatingScale.ADULT, RatingScale.levelOf("Rated R"))
        assertEquals(RatingScale.ADULT, RatingScale.levelOf("TV-MA"))
        assertEquals(RatingScale.ADULT, RatingScale.levelOf("18+"))
        assertEquals(RatingScale.ADULT, RatingScale.levelOf("UK: 15"))
        assertNull(RatingScale.levelOf(null))
        assertNull(RatingScale.levelOf("NR"))
    }

    @Test
    fun ratingCeilingIsCumulative() {
        val kids7 = ContentRestrictions(ratingCeiling = RatingCeiling.KIDS_7)
        assertTrue(kids7.allowsRating("G"))
        assertTrue(kids7.allowsRating("PG"))
        assertFalse(kids7.allowsRating("PG-13"))
        assertFalse(kids7.allowsRating("R"))

        val teens = ContentRestrictions(ratingCeiling = RatingCeiling.TEENS_13)
        assertTrue(teens.allowsRating("TV-14"))
        assertFalse(teens.allowsRating("TV-MA"))
    }

    @Test
    fun unratedFollowsToggle() {
        assertFalse(ContentRestrictions(allowUnrated = false).allowsRating(null))
        assertFalse(ContentRestrictions(allowUnrated = false).allowsRating("Unknown"))
        assertTrue(ContentRestrictions(allowUnrated = true).allowsRating(null))
    }

    @Test
    fun typesAndProviders() {
        val r = ContentRestrictions(allowedProviders = setOf("KidsFlix"))
        assertTrue(r.allowsType(TvType.Cartoon))
        assertFalse(r.allowsType(TvType.NSFW))
        assertFalse(r.allowsType(TvType.Live))
        assertTrue(r.allowsType(null))
        assertTrue(r.allowsProvider("KidsFlix"))
        assertFalse(r.allowsProvider("Other"))
        assertFalse(ContentRestrictions().allowsProvider("KidsFlix"), "empty allowlist approves nothing")
    }
}
