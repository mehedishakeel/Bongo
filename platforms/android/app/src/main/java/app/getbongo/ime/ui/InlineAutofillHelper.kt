package app.getbongo.ime.ui

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Size
import android.view.View
import android.view.inputmethod.InlineSuggestionsRequest
import android.view.inputmethod.InlineSuggestionsResponse
import android.widget.inline.InlinePresentationSpec
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Handles Android 11+ (API 30+) Inline Autofill chip requests and View inflation
 * so password managers and OTP suggestions render directly in Bongo's strip.
 */
object InlineAutofillHelper {

    @RequiresApi(Build.VERSION_CODES.R)
    fun createRequest(
        minWidthPx: Int,
        minHeightPx: Int,
        maxWidthPx: Int,
        maxHeightPx: Int
    ): InlineSuggestionsRequest {
        val style = Bundle().apply {
            putStringArrayList(
                "androidx.autofill.inline.ui.version:key",
                arrayListOf("androidx.autofill.inline.ui.version:v1")
            )
        }
        val spec = InlinePresentationSpec.Builder(
            Size(minWidthPx, minHeightPx),
            Size(maxWidthPx, maxHeightPx)
        ).setStyle(style).build()
        return InlineSuggestionsRequest.Builder(listOf(spec))
            .setMaxSuggestionCount(4)
            .build()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun handleResponse(
        context: Context,
        response: InlineSuggestionsResponse,
        maxWidthPx: Int,
        maxHeightPx: Int,
        canShowInline: () -> Boolean,
        onEmpty: () -> Unit,
        onReady: (List<View>) -> Unit
    ): Boolean {
        val suggestions = response.inlineSuggestions
        if (suggestions.isEmpty()) {
            onEmpty()
            return true
        }
        val inflated = mutableListOf<View>()
        var remaining = suggestions.size
        val mainExec = ContextCompat.getMainExecutor(context)
        for (item in suggestions) {
            val max = item.info.inlinePresentationSpec.maxSize
            val size = Size(
                max.width.coerceAtMost(maxWidthPx),
                max.height.coerceAtMost(maxHeightPx)
            )
            try {
                item.inflate(context, size, mainExec) { view ->
                    if (view != null) inflated.add(view)
                    remaining--
                    if (remaining <= 0 && inflated.isNotEmpty() && canShowInline()) {
                        onReady(inflated)
                    }
                }
            } catch (_: Exception) {
                remaining--
            }
        }
        return true
    }
}
