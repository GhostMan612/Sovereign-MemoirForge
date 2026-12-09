// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.Keep
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.sovereign.memoirforge.editor.CheckboxToggle
import com.sovereign.memoirforge.editor.MarkdownPreviewConfig
import com.sovereign.memoirforge.editor.MarkdownPreviewConverter

/**
 * Renders exported Markdown for review before share (REA P3-6, Markor
 * preview half + flexmark-java 0.64.8, BSD-2-Clause).
 *
 * The Markdown string is converted once per input/theme change by
 * [MarkdownPreviewConverter] and shown in a local-only `WebView`
 * (`loadDataWithBaseURL(null, …)` — no remote content, no file access).
 * Checkboxes in task lists report toggles through the `Android` JS
 * bridge as [CheckboxToggle]s with their Markdown source indices; the
 * host decides what a toggle means (preview is read-only by default —
 * the callback is optional and nothing is written back into the export
 * unless the host wires it).
 *
 * WebView hardening for a local preview: JavaScript on (the checkbox
 * bridge needs it — nothing else runs JS), file/content access off,
 * universal file-URL access off, DOM storage off, and all link
 * navigation blocked in [WebViewClient] (export links are informational;
 * following one would leave the preview).
 *
 * UNWIRED by design (precedent: PR #52's `WhisperVadChunker`): no
 * export-review host exists — `ManuscriptScreen`'s export section goes
 * straight from options to the SAF file picker
 * (`MemoirViewModel.export` → staged cache → `ExportWriter`). Wiring
 * this composable into that flow (preview → confirm → pick file) is a
 * follow-up, not part of this PR. D8 / Tier D #46 stay Glenn's call.
 *
 * This file is the only one that knows about `WebView`; the converter
 * and its tests are pure JVM. Device check owed: render fidelity and
 * the checkbox bridge on the Moto G once a host exists.
 */
@Composable
fun MarkdownPreview(
    markdown: String,
    modifier: Modifier = Modifier,
    darkMode: Boolean = isSystemInDarkTheme(),
    onCheckboxToggled: ((CheckboxToggle) -> Unit)? = null,
) {
    val preview = remember(markdown, darkMode) {
        MarkdownPreviewConverter.convert(markdown, MarkdownPreviewConfig(lightMode = !darkMode))
    }
    val callbackState = rememberUpdatedState(onCheckboxToggled)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                @SuppressLint("SetJavaScriptEnabled")
                settings.javaScriptEnabled = true // checkbox bridge only; no other JS runs
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.allowUniversalAccessFromFileURLs = false
                settings.domStorageEnabled = false
                webViewClient = PreviewWebViewClient()
                addJavascriptInterface(CheckboxBridge(callbackState), "Android")
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL(null, preview.fullHtml, "text/html", "UTF-8", null)
        },
    )
}

/** Links in exported Markdown are informational: never leave the preview. */
private class PreviewWebViewClient : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
}

/**
 * The `Android` JS interface the converter's checkbox script calls.
 * Payloads are `markdown-checkbox|<index>|<true|false>`; malformed
 * payloads are dropped. Callbacks run on the main thread.
 */
@Keep
private class CheckboxBridge(
    private val onToggle: State<((CheckboxToggle) -> Unit)?>,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun webViewJavascriptCallback(payload: String) {
        val toggle = MarkdownPreviewConverter.parseCheckboxToggle(payload) ?: return
        mainHandler.post { onToggle.value?.invoke(toggle) }
    }
}
