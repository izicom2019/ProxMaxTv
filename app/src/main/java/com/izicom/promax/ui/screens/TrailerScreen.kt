package com.izicom.promax.ui.screens

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.izicom.promax.ui.AppState

/**
 * Bande-annonce YouTube lue DANS l'application (lecteur YouTube intégré),
 * sans navigateur ni app externe. Retour = fermer.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerScreen(state: AppState, youtubeId: String) {
  BackHandler { state.back() }
  val context = LocalContext.current
  val web = remember {
    WebView(context).apply {
      layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
      setBackgroundColor(AColor.BLACK)
      settings.javaScriptEnabled = true
      settings.domStorageEnabled = true
      settings.mediaPlaybackRequiresUserGesture = false
      webChromeClient = WebChromeClient()
      // Retour géré ici une seule fois (sinon la vue web le relaie aussi à l'activité)
      setOnKeyListener { _, keyCode, event ->
        if (keyCode == android.view.KeyEvent.KEYCODE_BACK) {
          if (event.action == android.view.KeyEvent.ACTION_UP) state.back()
          true
        } else false
      }
      // Tous les liens restent dans la vue : jamais de navigateur externe
      webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest) = false
      }
      val html = """
        <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}iframe{border:0;width:100%;height:100%}</style></head>
        <body><iframe src="https://www.youtube-nocookie.com/embed/$youtubeId?autoplay=1&rel=0&modestbranding=1&playsinline=1&controls=1&hl=fr&cc_lang_pref=fr"
        allow="autoplay; encrypted-media; fullscreen" allowfullscreen></iframe></body></html>
      """.trimIndent()
      // Une origine https est exigée par YouTube pour les lecteurs intégrés
      loadDataWithBaseURL("https://www.youtube-nocookie.com", html, "text/html", "utf-8", null)
    }
  }
  DisposableEffect(Unit) { onDispose { web.stopLoading(); web.loadUrl("about:blank"); web.destroy() } }
  Box(Modifier.fillMaxSize().background(Color.Black)) {
    AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
  }
}
