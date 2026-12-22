package com.example.llmstock.ui.viewmodel

import android.content.res.Resources
import androidx.annotation.StringRes

/** A message chosen by a view model but translated by the screen, so it follows the app language. */
data class UiMessage(@StringRes val res: Int, val args: List<Any> = emptyList()) {
    fun text(resources: Resources): String = resources.getString(res, *args.toTypedArray())
}
