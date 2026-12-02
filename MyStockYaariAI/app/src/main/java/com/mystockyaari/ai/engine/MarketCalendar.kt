package com.mystockyaari.ai.engine

import java.text.SimpleDateFormat
import java.util.*

object MarketCalendar {
    // Major fixed/known NSE holiday dates (MM-dd); user can verify live exchange circular
    private val nseHolidaysMmDd = setOf("01-26", "05-01", "08-15", "10-02", "12-25")

    fun isTradingDay(cal: Calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"))): Boolean {
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return false
        val mmDd = SimpleDateFormat("MM-dd", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }.format(cal.time)
        return mmDd !in nseHolidaysMmDd
    }

    fun nextWeeklyExpiryLabel(): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"))
        while (cal.get(Calendar.DAY_OF_WEEK) != Calendar.THURSDAY || !isTradingDay(cal)) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }
        return fmt.format(cal.time)
    }
}
