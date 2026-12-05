package com.example.verbolandia

import com.example.verbolandia.util.AttemptRecord
import com.example.verbolandia.util.ProgressCalculator
import com.example.verbolandia.util.VerbStatsRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressCalculatorTest {

    @Test
    fun testEmptyProgressReturnsZeros() {
        val clock = TestClock(1700000000000L)
        val calculator = ProgressCalculator(clock)

        val summary = calculator.calculate(emptyList(), emptyList(), emptyMap())

        assertEquals(0, summary.globalRetention30DaysPct)
        assertEquals(0, summary.masteredVerbsCount)
        assertEquals(0, summary.criticalZoneCount)
        assertEquals(0, summary.todayCompletedCount)
    }

    @Test
    fun testRetentionAndCriticalZoneCalculation() {
        val nowMs = 1700000000000L
        val clock = TestClock(nowMs)
        val calculator = ProgressCalculator(clock)

        val attempts = listOf(
            AttemptRecord("break", true, "quiz", nowMs - 1000),
            AttemptRecord("break", true, "quiz", nowMs - 2000),
            AttemptRecord("go", false, "quiz", nowMs - 3000),
            AttemptRecord("go", false, "quiz", nowMs - 4000),
            AttemptRecord("go", false, "quiz", nowMs - 5000)
        )

        val stats = listOf(
            VerbStatsRecord("break", views = 5, attempts = 5, correctCount = 5, mastery = 100),
            VerbStatsRecord("go", views = 5, attempts = 3, correctCount = 0, mastery = 0)
        )

        val summary = calculator.calculate(attempts, stats, emptyMap())

        assertEquals(1, summary.masteredVerbsCount)
        assertEquals(1, summary.criticalZoneCount)
        assertEquals(2, summary.todayCompletedCount)
    }

    @Test
    fun testTodayCompletedOnlyCountsCorrectAttempts() {
        val nowMs = 1700000000000L
        val clock = TestClock(nowMs)
        val calculator = ProgressCalculator(clock)

        val attempts = listOf(
            AttemptRecord("choose", true, "crossword", nowMs - 1000),
            AttemptRecord("speak", false, "word_search", nowMs - 2000),
            AttemptRecord("freeze", true, "memory", nowMs - 3000),
            AttemptRecord("write", false, "triad", nowMs - 4000)
        )

        val summary = calculator.calculate(attempts, emptyList(), emptyMap())
        assertEquals(2, summary.todayCompletedCount)
    }

    @Test
    fun testStreakDaysAndWeeklyActivity() {
        // Use a Wednesday noon timestamp so Mon, Tue, Wed are in the same calendar week
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 25, 12, 0, 0) // Wednesday Nov 25, 2026
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val wednesdayNoon = cal.timeInMillis
        val msInDay = 24L * 60 * 60 * 1000
        val clock = TestClock(wednesdayNoon)
        val calculator = ProgressCalculator(clock)

        val attempts = listOf(
            AttemptRecord("go", true, "triad", wednesdayNoon - 1000),              // Wed (today)
            AttemptRecord("be", true, "triad", wednesdayNoon - msInDay),           // Tue (yesterday)
            AttemptRecord("see", false, "triad", wednesdayNoon - 2 * msInDay),     // Mon (2 days ago)
            AttemptRecord("do", true, "triad", wednesdayNoon - 4 * msInDay)        // Sat (gap on Sun)
        )

        val summary = calculator.calculate(attempts, emptyList(), emptyMap())

        assertEquals(3, summary.currentStreakDays)
        assertEquals(listOf(true, true, true, false, false, false, false), summary.weeklyActivityDays)
    }
}
