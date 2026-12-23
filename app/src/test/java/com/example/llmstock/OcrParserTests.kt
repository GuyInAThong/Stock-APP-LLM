package com.example.llmstock

import com.example.llmstock.util.ExpiryOcrParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OcrParserTests {

    private fun date(text: String) = ExpiryOcrParser.parseExpiryDate(text)
    private fun fresh(text: String) = ExpiryOcrParser.parseFreshnessDays(text)

    @Test fun dmy_slashSeparated() { assertEquals("2027-06-15", date("15/06/2027")) }
    @Test fun dmy_dotSeparated()   { assertEquals("2027-06-15", date("15.06.2027")) }
    @Test fun dmy_dashSeparated()  { assertEquals("2027-06-15", date("15-06-2027")) }
    @Test fun ymd_iso()            { assertEquals("2027-06-15", date("2027-06-15")) }
    @Test fun ymd_slashIso()       { assertEquals("2027-06-15", date("2027/06/15")) }
    @Test fun monthYear_my()       { assertEquals("2027-06-01", date("06/2027")) }
    @Test fun textMonth_en()       { assertEquals("2027-06-01", date("Jun 2027")) }
    @Test fun textMonth_enFull()   { assertEquals("2027-06-15", date("15 Jun 2027")) }
    @Test fun textMonth_pt()       { assertEquals("2027-06-01", date("jun 2027")) }
    @Test fun textMonth_pt2()      { assertEquals("2027-12-31", date("31 Dez 2027")) }
    @Test fun expiryKeywordPrioritised() { assertEquals("2027-06-15", date("Best before\n15/06/2027")) }
    @Test fun expiryOnSameLineAsKeyword() { assertEquals("2027-06-15", date("Use by 15/06/2027")) }
    @Test fun invalidYear_ignored() { assertNull(date("15/06/1999")) }
    @Test fun invalidMonth_ignored() { assertNull(date("15/13/2027")) }
    @Test fun noDateInText()       { assertNull(date("No date here")) }

    @Test fun freshnessDays()      { assertEquals(7, fresh("good for 7 days")) }
    @Test fun freshnessMonths()    { assertEquals(90, fresh("best before 3 months")) }
    @Test fun freshnessPortuguese() { assertEquals(5, fresh("consumir dentro de 5 dias")) }
    @Test fun noFreshnessText()    { assertNull(fresh("No freshness hint")) }
}
