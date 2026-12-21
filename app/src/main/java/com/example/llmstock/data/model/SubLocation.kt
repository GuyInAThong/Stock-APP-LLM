package com.example.llmstock.data.model

import androidx.annotation.StringRes
import com.example.llmstock.R

/**
 * Exact spot inside a [Location]. The stored value is [key]; labels are presentation-only.
 *
 * Shelves and drawers that sit one above the other are named by position (top, second from the top,
 * middle, second from the bottom, bottom) rather than by number, because that is how the user reads them.
 * An item with no sub-location is still valid: `Item.subLocation` is nullable and old rows stay null.
 */
enum class SubLocation(
    val key: String,
    val location: Location,
    @StringRes val labelRes: Int
) {
    // Pantry: 6 shelves on one wall, one above the other, plus the floor.
    PANTRY_SHELF_1(("pantry_shelf_1"), Location.PANTRY, R.string.sub_shelf_top),
    PANTRY_SHELF_2("pantry_shelf_2", Location.PANTRY, R.string.sub_shelf_second_top),
    PANTRY_SHELF_3("pantry_shelf_3", Location.PANTRY, R.string.sub_shelf_third_top),
    PANTRY_SHELF_4("pantry_shelf_4", Location.PANTRY, R.string.sub_shelf_third_bottom),
    PANTRY_SHELF_5("pantry_shelf_5", Location.PANTRY, R.string.sub_shelf_second_bottom),
    PANTRY_SHELF_6("pantry_shelf_6", Location.PANTRY, R.string.sub_shelf_bottom),
    PANTRY_FLOOR("pantry_floor", Location.PANTRY, R.string.sub_floor),

    // Fridge: 3 shelves one above the other, then 2 drawers side by side.
    FRIDGE_SHELF_1("fridge_shelf_1", Location.FRIDGE, R.string.sub_shelf_top),
    FRIDGE_SHELF_2("fridge_shelf_2", Location.FRIDGE, R.string.sub_shelf_middle),
    FRIDGE_SHELF_3("fridge_shelf_3", Location.FRIDGE, R.string.sub_shelf_bottom),
    FRIDGE_DRAWER_LEFT("fridge_drawer_left", Location.FRIDGE, R.string.sub_drawer_left),
    FRIDGE_DRAWER_RIGHT("fridge_drawer_right", Location.FRIDGE, R.string.sub_drawer_right),

    // Freezer: two columns of 3 drawers, left and right.
    FREEZER_LEFT_1("freezer_left_1", Location.FREEZER, R.string.sub_drawer_left_top),
    FREEZER_LEFT_2("freezer_left_2", Location.FREEZER, R.string.sub_drawer_left_middle),
    FREEZER_LEFT_3("freezer_left_3", Location.FREEZER, R.string.sub_drawer_left_bottom),
    FREEZER_RIGHT_1("freezer_right_1", Location.FREEZER, R.string.sub_drawer_right_top),
    FREEZER_RIGHT_2("freezer_right_2", Location.FREEZER, R.string.sub_drawer_right_middle),
    FREEZER_RIGHT_3("freezer_right_3", Location.FREEZER, R.string.sub_drawer_right_bottom),

    // Office: 2 boxes, one above the other.
    OFFICE_BOX_1("office_box_1", Location.OFFICE, R.string.sub_box_top),
    OFFICE_BOX_2("office_box_2", Location.OFFICE, R.string.sub_box_bottom);

    companion object {
        /** The spots inside [location], in the order they are physically arranged (top to bottom). */
        fun forLocation(location: Location): List<SubLocation> = entries.filter { it.location == location }

        /** Looks up a stored key. Returns null for null, blank, and unknown values. */
        fun fromKey(key: String?): SubLocation? {
            val raw = key?.trim().orEmpty()
            if (raw.isBlank()) return null
            return entries.firstOrNull { it.key.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
        }

        /** Keeps a sub-location only when it belongs to [location]; otherwise null (for example after a move). */
        fun validFor(location: Location, subLocation: SubLocation?): SubLocation? =
            subLocation?.takeIf { it.location == location }
    }
}
