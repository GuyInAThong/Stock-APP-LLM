package com.example.llmstock.data

data class AppSettings(
    val language: String = "en", // "en" or "pt"
    val b2KeyId: String = "",
    val b2ApplicationKey: String = "",
    val b2BucketId: String = "",
    val lastSyncTimestamp: Long = 0L,
    val lastSyncStatus: String = "",
    /** Days before expiry when an item starts showing "use soon". */
    val expiryLeadDays: Int = DEFAULT_EXPIRY_LEAD_DAYS,
    /** Daily phone notification about expired and expiring stock. Off until the user allows it. */
    val expiryNotifications: Boolean = false
) {
    companion object {
        const val DEFAULT_EXPIRY_LEAD_DAYS = 3
        const val MAX_EXPIRY_LEAD_DAYS = 30
    }

    val hasB2Credentials: Boolean
        get() = b2KeyId.isNotBlank() && b2ApplicationKey.isNotBlank() && b2BucketId.isNotBlank()
}

