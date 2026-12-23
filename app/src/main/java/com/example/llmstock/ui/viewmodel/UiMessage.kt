package com.example.llmstock.ui.viewmodel

import com.example.llmstock.R
import com.example.llmstock.data.sync.SyncResult
import android.content.res.Resources
import androidx.annotation.StringRes

/** A message chosen by a view model but translated by the screen, so it follows the app language. */
data class UiMessage(@StringRes val res: Int, val args: List<Any> = emptyList()) {
    fun text(resources: Resources): String = resources.getString(res, *args.toTypedArray())
}

fun SyncResult.toUiMessage(): UiMessage = when (this) {
    is SyncResult.Success -> UiMessage(
        if (clockSkewed) R.string.sync_done_check_clock else R.string.sync_done,
        listOf(syncedCount)
    )
    SyncResult.MissingCredentials -> UiMessage(R.string.sync_missing_credentials)
    SyncResult.Busy -> UiMessage(R.string.sync_busy)
    SyncResult.UpdateRequired -> UiMessage(R.string.sync_update_required)
    is SyncResult.Error -> UiMessage(R.string.sync_failed, listOf(message))
}
