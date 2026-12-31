package com.jaanify.shared.social

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoupleDraftTest {
    @Test fun importantDateRequiresARealCalendarDate() {
        assertTrue(validCoupleDraft(CoupleFeature.Dates, CoupleDraft("Anniversary", "", "2028-02-29")))
        assertFalse(validCoupleDraft(CoupleFeature.Dates, CoupleDraft("Anniversary", "", "2027-02-29")))
        assertFalse(validCoupleDraft(CoupleFeature.Dates, CoupleDraft("Anniversary", "", "2027-04-31")))
        assertFalse(validCoupleDraft(CoupleFeature.Dates, CoupleDraft("Anniversary", "", "")))
        assertFalse(validCoupleDraft(CoupleFeature.Dates, CoupleDraft("Anniversary", "", "2027-1-01")))
    }

    @Test fun optionalDateAndTitleValidation() {
        assertTrue(validCoupleDraft(CoupleFeature.Memories, CoupleDraft("Our trip", "A nice day")))
        assertTrue(validCoupleDraft(CoupleFeature.Goals, CoupleDraft("Travel", "", "2027-01-12")))
        assertFalse(validCoupleDraft(CoupleFeature.Notes, CoupleDraft("Note", "", "2027-01-12")))
        assertFalse(validCoupleDraft(CoupleFeature.Notes, CoupleDraft("   ", "Hello")))
        assertFalse(validCoupleDraft(CoupleFeature.Wishlist, CoupleDraft("a".repeat(121), "")))
        assertFalse(validCoupleDraft(CoupleFeature.Notes, CoupleDraft("Note", "a".repeat(1501))))
    }
}
