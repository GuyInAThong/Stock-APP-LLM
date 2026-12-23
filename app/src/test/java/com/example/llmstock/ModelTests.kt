package com.example.llmstock

import com.example.llmstock.data.AppSettings
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.Category
import com.example.llmstock.data.model.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTests {

    @Test
    fun item_isOutOfStock_whenQuantityAtOrBelowMinimum() {
        val out = Item(name = "Coffee", barcode = null, quantity = 1, minQuantity = 1, location = "PANTRY", imageUrl = null)
        val zero = out.copy(quantity = 0)
        val ok = out.copy(quantity = 2)

        assertTrue(out.isOutOfStock)
        assertTrue(zero.isOutOfStock)
        assertFalse(ok.isOutOfStock)
    }

    @Test
    fun item_autoRestockFalse_neverCountsAsOutOfStock() {
        // Even below minimum, a sporadic item is not "out of stock" and should not appear on the grocery list.
        val sporadic = Item(
            name = "Truffles", barcode = null,
            quantity = 0, minQuantity = 1,
            location = "PANTRY", imageUrl = null,
            autoRestock = false
        )
        assertFalse(sporadic.isOutOfStock)

        // Flipping the flag back makes it out-of-stock again.
        assertTrue(sporadic.copy(autoRestock = true).isOutOfStock)
    }

    @Test
    fun item_autoRestockTrue_isDefaultAndWorksNormally() {
        val item = Item(name = "Milk", barcode = null, quantity = 0, minQuantity = 1, location = "FRIDGE", imageUrl = null)
        // Default is true — existing items are unaffected.
        assertTrue(item.autoRestock)
        assertTrue(item.isOutOfStock)
    }

    @Test
    fun item_withQuantityDelta_addsAndSubtractsButNeverGoesNegative() {
        val item = Item(name = "Milk", barcode = "123", quantity = 1, minQuantity = 0, location = "FRIDGE", imageUrl = null)

        assertEquals(2, item.withQuantityDelta(1).quantity)
        assertEquals(0, item.withQuantityDelta(-1).quantity)
        assertEquals(0, item.withQuantityDelta(-5).quantity)
    }

    @Test
    fun appSettings_hasB2Credentials_checksAllThreeFields() {
        assertFalse(AppSettings().hasB2Credentials)
        assertFalse(AppSettings(b2KeyId = "k", b2ApplicationKey = "a", b2BucketId = "").hasB2Credentials)
        assertTrue(AppSettings(b2KeyId = "k", b2ApplicationKey = "a", b2BucketId = "b").hasB2Credentials)
    }

    @Test
    fun medicationCategoryAndPharmacyStore_haveStableKeysAndLocalizedNames() {
        val medication = Category.byKey("medication")
        assertEquals("Medication", medication?.localizedName("en"))
        assertEquals("Medicamentos", medication?.localizedName("pt-PT"))
        assertEquals("other", Category.keyForStoredValue(null))
        assertEquals("snacks", Category.keyForStoredValue("Snacks"))
        assertEquals("other", Category.keyForStoredValue("Baby care"))
        assertEquals("pantry", Category.keyForStoredValue("Pantry staples"))
        assertEquals("cooking", Category.keyForStoredValue("Cooking & baking"))
        assertEquals("cleaning", Category.keyForStoredValue("Kitchen cleaning"))
        assertEquals("medication", Category.keyForStoredValue("First aid"))
        assertEquals("other", Category.keyForStoredValue("Office & school"))
        assertEquals(Store.PHARMACY, Store.fromKey("pharmacy"))
        assertEquals("Farmácia", Store.PHARMACY.localizedName("pt"))
    }
}
