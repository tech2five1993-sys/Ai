package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.AvatarState
import com.example.core.HomeCharacterStyle

private class YasminAvatarBridge(
    private val onReady: () -> Unit,
    private val onTapped: () -> Unit
) {
    @JavascriptInterface
    fun onAvatarReady() = onReady()

    @JavascriptInterface
    fun onStateChanged(state: String) = Unit

    @JavascriptInterface
    fun onAvatarTapped() = onTapped()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Yasmin3DAvatarView(
    avatarState: AvatarState,
    lipSyncLevel: Float,
    characterStyle: HomeCharacterStyle,
    compactMode: Boolean = true,
    lightingPreset: String = "cyber",
    resetCameraTrigger: Int = 0,
    onReadyChanged: (Boolean) -> Unit = {},
    onAvatarTapped: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }

    val latestReady by rememberUpdatedState(onReadyChanged)
    val latestTapped by rememberUpdatedState(onAvatarTapped)

    LaunchedEffect(avatarState, pageLoaded) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.setAvatarState('${avatarState.jsKey}');", null)
        }
    }

    LaunchedEffect(lipSyncLevel, pageLoaded) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.setLipSync(${"%.3f".format(lipSyncLevel)});", null)
        }
    }

    LaunchedEffect(characterStyle, pageLoaded) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.setCharacterStyle('${characterStyle.jsKey}');", null)
        }
    }

    LaunchedEffect(compactMode, pageLoaded) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.setCompactMode($compactMode);", null)
        }
    }

    LaunchedEffect(lightingPreset, pageLoaded) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.setLightingPreset('$lightingPreset');", null)
        }
    }

    LaunchedEffect(resetCameraTrigger, pageLoaded) {
        if (pageLoaded && resetCameraTrigger > 0) {
            webViewRef?.evaluateJavascript("window.resetCamera();", null)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("ForgeBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(Color.TRANSPARENT)
                this.settings.javaScriptEnabled = true
                this.settings.domStorageEnabled = true
                this.settings.allowFileAccess = true
                this.settings.cacheMode = WebSettings.LOAD_DEFAULT
                this.settings.mediaPlaybackRequiresUserGesture = false
                webChromeClient = WebChromeClient()
                addJavascriptInterface(
                    YasminAvatarBridge(
                        onReady = { post { latestReady(true) } },
                        onTapped = { post { latestTapped() } }
                    ),
                    "ForgeBridge"
                )
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        pageLoaded = true
                        view?.evaluateJavascript("window.setCompactMode($compactMode);", null)
                        view?.evaluateJavascript("window.setCharacterStyle('${characterStyle.jsKey}');", null)
                        view?.evaluateJavascript("window.setAvatarState('${avatarState.jsKey}');", null)
                        view?.evaluateJavascript("window.setLightingPreset('$lightingPreset');", null)
                    }
                }
                loadUrl("file:///android_asset/forge/forge.html")
                webViewRef = this
            }
        }
    )
}
