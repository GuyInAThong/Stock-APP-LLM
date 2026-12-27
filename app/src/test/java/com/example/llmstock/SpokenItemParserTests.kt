package com.example.llmstock

import com.example.llmstock.data.model.DateType
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.voice.SpokenItem
import com.example.llmstock.data.voice.SpokenItemParser
import com.example.llmstock.data.voice.itemToStore
import com.example.llmstock.data.voice.previewSpokenItem
import com.example.llmstock.ui.viewmodel.voiceRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpokenItemParserTests {

    private val today = "2026-12-26" // a Saturday

    private fun en(text: String) = SpokenItemParser(today, "en").parse(text)
    private fun pt(text: String) = SpokenItemParser(today, "pt").parse(text)

    @Test
    fun englishSentence_withSeveralItems() {
        assertEquals(
            listOf(
                SpokenItem("Bananas", 2, "2026-12-31", estimated = true),
                SpokenItem("Milk", 1, "2027-01-01"),
                SpokenItem("Eggs", 12, "2027-01-15")
            ),
            en("I bought two bananas good for five days and a carton of milk that expires on Friday, " +
                "a dozen eggs best before the 15th of January")
        )
    }

    @Test
    fun portugueseSentence_withSeveralItems() {
        assertEquals(
            listOf(
                SpokenItem("Bananas", 3, "2027-01-02", estimated = true),
                SpokenItem("Leite", 1, "2027-01-05"),
                SpokenItem("Iogurtes", 25, "2026-12-28")
            ),
            pt("comprei três bananas boas por uma semana e um pacote de leite que expira no dia 5 de janeiro " +
                "e vinte e cinco iogurtes validade depois de amanhã")
        )
    }

    @Test
    fun expiryAfterAPause_belongsToThePreviousItem() {
        assertEquals(listOf(SpokenItem("Ham", 1, "2026-12-27")), en("ham, expires tomorrow"))
    }

    @Test
    fun itemsWithoutADate_stayUndated() {
        assertEquals(listOf(SpokenItem("Rice", 2), SpokenItem("Olive oil", 1)), en("two rice and olive oil"))
    }

    @Test
    fun measuresStayInTheName() {
        assertEquals(listOf(SpokenItem("2 litres of milk")), en("2 litres of milk"))
    }

    @Test
    fun unclearDate_isLeftBlankAndNotReadAsAnItem() {
        assertEquals(listOf(SpokenItem("Cheese"), SpokenItem("Bread")), en("cheese expires sometime soonish and bread"))
    }

    @Test
    fun numericAndMonthFirstDates() {
        assertEquals("2027-02-03", en("butter use by 3/2").single().expiryDate)
        assertEquals("2027-03-10", en("butter use by March 10th 2027").single().expiryDate)
        assertNull(en("butter use by 31/2/2027").single().expiryDate)
    }

    @Test
    fun knownItem_getsTheUnits_andItsOwnPeriod() {
        val banana = Item(
            id = "b", name = "Banana", barcode = null, quantity = 0, minQuantity = 0,
            location = "", imageUrl = null, freshDays = 4
        )
        val spoken = SpokenItem("bananas", 3)

        val preview = previewSpokenItem(spoken, listOf(banana), today)
        val stored = itemToStore(spoken, preview, today)!!

        assertEquals("b", stored.id)
        assertEquals(3, stored.quantity)
        assertEquals("2026-12-30", stored.batchList.single().expiryDate)
        assertEquals(DateType.ESTIMATED, stored.batchList.single().dateType)
    }

    @Test
    fun correctingTheName_changesWhichItemGetsTheUnits() {
        val banana = Item(
            id = "b", name = "Banana", barcode = null, quantity = 1, minQuantity = 0,
            location = "", imageUrl = null, freshDays = 4
        )
        val row = voiceRow(SpokenItem("Bananas"), listOf(banana), today)
        val renamed = voiceRow(row.spoken.copy(name = "Mango"), listOf(banana), today)

        assertEquals("b", row.existing?.id)
        assertNull(renamed.existing)
        assertNull(renamed.expiryDate)
    }

    @Test
    fun newItemWithoutADate_cannotBeStored() {
        val spoken = SpokenItem("Kiwi")

        assertNull(itemToStore(spoken, previewSpokenItem(spoken, emptyList(), today), today))
    }
}
