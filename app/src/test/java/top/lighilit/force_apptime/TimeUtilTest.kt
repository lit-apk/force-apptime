package top.lighilit.force_apptime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeUtilTest {

    @Test
    fun formatsHoursMinutesSeconds() {
        assertEquals("1h 30m 45s", TimeUtil.formatSeconds(5445))
        assertEquals("30m", TimeUtil.formatSeconds(1800))
        assertEquals("45s", TimeUtil.formatSeconds(45))
        assertEquals("1h 5s", TimeUtil.formatSeconds(3605))
        assertEquals("0s", TimeUtil.formatSeconds(0))
    }

    @Test
    fun parsesSingleUnits() {
        assertEquals(3600, TimeUtil.parseDurationSeconds("1h"))
        assertEquals(1800, TimeUtil.parseDurationSeconds("30m"))
        assertEquals(45, TimeUtil.parseDurationSeconds("45s"))
    }

    @Test
    fun parsesCombinedUnits() {
        assertEquals(5445, TimeUtil.parseDurationSeconds("1h 30m 45s"))
        assertEquals(5445, TimeUtil.parseDurationSeconds("1h30m45s"))
    }

    @Test
    fun parsesDecimalsAndBareNumbers() {
        assertEquals(5400, TimeUtil.parseDurationSeconds("1.5h"))
        assertEquals(5400, TimeUtil.parseDurationSeconds("1,5h"))
        assertEquals(5400, TimeUtil.parseDurationSeconds("90"))
    }

    @Test
    fun rejectsInvalidInput() {
        assertNull(TimeUtil.parseDurationSeconds(""))
        assertNull(TimeUtil.parseDurationSeconds("abc"))
        assertNull(TimeUtil.parseDurationSeconds("0s"))
        assertNull(TimeUtil.parseDurationSeconds("-5m"))
        assertNull(TimeUtil.parseDurationSeconds("0.5s"))
    }

    @Test
    fun roundTripsFormattedOutput() {
        for (sec in listOf(45, 1800, 5445, 3605)) {
            assertEquals(sec, TimeUtil.parseDurationSeconds(TimeUtil.formatSeconds(sec)))
        }
    }
}
