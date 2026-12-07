package jp.otacon.alarmapp

import jp.otacon.alarmapp.data.Alarm
import jp.otacon.alarmapp.scheduling.NextAlarmCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class NextAlarmCalculatorTest {

    private fun at(dayOfWeek: Int, hour: Int, minute: Int): Calendar =
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, dayOfWeek)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    @Test
    fun `one-shot later today`() {
        val now = at(Calendar.MONDAY, 6, 0)
        val alarm = Alarm(id = 1, hour = 7, minute = 30)
        val next = NextAlarmCalculator.nextTriggerMillis(alarm, now)!!
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(Calendar.MONDAY, cal.get(Calendar.DAY_OF_WEEK))
        assertEquals(7, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, cal.get(Calendar.MINUTE))
    }

    @Test
    fun `one-shot already passed goes tomorrow`() {
        val now = at(Calendar.MONDAY, 8, 0)
        val alarm = Alarm(id = 1, hour = 7, minute = 30)
        val next = NextAlarmCalculator.nextTriggerMillis(alarm, now)!!
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(Calendar.TUESDAY, cal.get(Calendar.DAY_OF_WEEK))
    }

    @Test
    fun `repeating picks next matching weekday`() {
        val now = at(Calendar.MONDAY, 6, 0)
        val alarm = Alarm(
            id = 1, hour = 7, minute = 0,
            daysOfWeek = setOf(Calendar.WEDNESDAY, Calendar.FRIDAY)
        )
        val next = NextAlarmCalculator.nextTriggerMillis(alarm, now)!!
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(Calendar.WEDNESDAY, cal.get(Calendar.DAY_OF_WEEK))
    }

    @Test
    fun `repeating same day but passed goes next week`() {
        val now = at(Calendar.MONDAY, 8, 0)
        val alarm = Alarm(id = 1, hour = 7, minute = 0, daysOfWeek = setOf(Calendar.MONDAY))
        val next = NextAlarmCalculator.nextTriggerMillis(alarm, now)!!
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(Calendar.MONDAY, cal.get(Calendar.DAY_OF_WEEK))
        // 7日後であること
        assertEquals(7L * 24 * 60, (next - now.timeInMillis) / 60_000 + 60)
    }

    @Test
    fun `disabled returns null`() {
        val alarm = Alarm(id = 1, hour = 7, minute = 0, enabled = false)
        assertNull(NextAlarmCalculator.nextTriggerMillis(alarm, at(Calendar.MONDAY, 6, 0)))
    }
}
