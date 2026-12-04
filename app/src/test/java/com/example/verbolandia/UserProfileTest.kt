package com.example.verbolandia

import com.example.verbolandia.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserProfileTest {

    @Test
    fun testUserProfileDefaultsAndFavorites() {
        val profile = UserProfile(
            uid = "user_123",
            name = "Gael Rodriguez",
            city = "CDMX",
            country = "Mexico",
            phone = "5555555555",
            email = "gael@example.com"
        )

        assertEquals("user_123", profile.uid)
        assertEquals("Gael Rodriguez", profile.name)
        assertEquals(0, profile.masteredCount)
        assertEquals(0, profile.totalPracticed)
        assertTrue(profile.favorites.isEmpty())

        val updated = profile.copy(
            masteredCount = 12,
            totalPracticed = 45,
            favorites = listOf("go", "see", "take")
        )

        assertEquals(12, updated.masteredCount)
        assertEquals(45, updated.totalPracticed)
        assertEquals(3, updated.favorites.size)
        assertTrue(updated.favorites.contains("see"))
    }
}
