package com.example.llmstock

import com.example.llmstock.data.model.FreshPeriod
import com.example.llmstock.data.model.FreshUnit
import com.example.llmstock.data.model.FreshnessDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FreshPeriodTests {

    @Test
    fun months_convertToDays() {
        assertEquals(30, FreshPeriod.toDays("1", FreshUnit.MONTHS))
        assertEquals(183, FreshPeriod.toDays("6", FreshUnit.MONTHS))
        assertEquals(365, FreshPeriod.toDays("12", FreshUnit.MONTHS))
    }

    @Test
    fun everyMonthCount_survivesSavingAsDays() {
        (1..FreshPeriod.MAX_MONTHS).forEach {
            assertEquals(it, FreshPeriod.daysToMonths(FreshPeriod.monthsToDays(it)))
        }
    }

    @Test
    fun daysThatAreNotWholeMonths_stayDays() {
        assertNull(FreshPeriod.daysToMonths(5))
        assertNull(FreshPeriod.daysToMonths(45))
    }

    @Test
    fun input_isCleanedAndCapped() {
        assertEquals("120", FreshPeriod.cleanInput("999", FreshUnit.MONTHS))
        assertEquals("3650", FreshPeriod.cleanInput("9999", FreshUnit.DAYS))
        assertEquals("", FreshPeriod.cleanInput("abc", FreshUnit.DAYS))
        assertEquals(FreshnessDefaults.MAX_DAYS, FreshPeriod.monthsToDays(FreshPeriod.MAX_MONTHS))
    }

    @Test
    fun blankOrZero_clearsThePeriod() {
        assertNull(FreshPeriod.toDays("", FreshUnit.MONTHS))
        assertNull(FreshPeriod.toDays("0", FreshUnit.DAYS))
    }
}
