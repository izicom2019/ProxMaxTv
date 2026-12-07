package com.izicom.promax.ui.screens

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Text
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.theme.Pm

/**
 * Bande-annonce YouTube lue DANS l'application, sans navigateur externe.
 * Reçoit une liste de vidéos (VF d'abord, puis serveur, puis VO) : si YouTube refuse
 * une vidéo hors de son site (erreurs 101/150/153…), on passe automatiquement à la suivante.
 * Retour = fermer.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerScreen(state: AppState, ids: List<String>, title: String, year: String?) {
  BackHandler { state.back() }
  // Une bande-annonce démarre : la musique se met en pause
  LaunchedEffect(Unit) { state.audio.pause() }
  val context = LocalContext.current
  var failed by remember { mutableStateOf(false) }
  var askedMore by remember { mutableStateOf(false) }
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  val tried = remember { ids.toMutableSet() }
  lateinit var webRef: WebView
  val web = remember {
    WebView(context).apply {
      layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
      setBackgroundColor(AColor.BLACK)
      settings.javaScriptEnabled = true
      settings.domStorageEnabled = true
      settings.mediaPlaybackRequiresUserGesture = false
      webChromeClient = WebChromeClient()
      webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest) = false
      }
      addJavascriptInterface(object {
        @JavascriptInterface fun fail() { post { failed = true } }
        // Toutes les vidéos ont été refusées : une recherche de secours, puis on injecte les résultats
        @JavascriptInterface fun more() {
          post {
            if (askedMore) { failed = true; return@post }
            askedMore = true
            scope.launch {
              val extra = com.izicom.promax.data.remote.Trailer.more(title, year, tried)
              tried += extra
              if (extra.isEmpty()) failed = true
              else webRef.evaluateJavascript("addIds([" + extra.joinToString(",") { "'" + it + "'" } + "])", null)
            }
          }
        }
      }, "Android")
      // Retour géré ici une seule fois (sinon la vue web le relaie aussi à l'activité)
      setOnKeyListener { _, keyCode, event ->
        if (keyCode == android.view.KeyEvent.KEYCODE_BACK) {
          if (event.action == android.view.KeyEvent.ACTION_UP) state.back()
          true
        } else false
      }
      val list = ids.joinToString(",") { "'$it'" }
      val html = """
        <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#w{position:absolute;left:0;top:0;transform-origin:0 0}</style></head>
        <body><div id="w"><div id="p"></div></div>
        <script>
          // Lecteur dimensionné pour 1280×720 pixels réels (YouTube choisit alors le 720p : rapide et net),
          // puis agrandi pour remplir l'écran
          var dpr=window.devicePixelRatio||1, W=1280/dpr, H=720/dpr;
          function fit(){ var s=Math.min(innerWidth/W, innerHeight/H), w=document.getElementById('w');
            w.style.width=W+'px'; w.style.height=H+'px';
            w.style.transform='translate('+((innerWidth-W*s)/2)+'px,'+((innerHeight-H*s)/2)+'px) scale('+s+')'; }
          fit(); window.addEventListener('resize', fit);
        </script>
        <script>
          var ids=[$list], i=0, player;
          function next(){ i++; if(i<ids.length){ player.loadVideoById(ids[i]); } else { Android.more(); } }
          function addIds(a){ ids=ids.concat(a); if(i<ids.length){ player.loadVideoById(ids[i]); } }
          function onYouTubeIframeAPIReady(){
            player=new YT.Player('p',{width:W,height:H,videoId:ids[0],host:'https://www.youtube-nocookie.com',
              playerVars:{autoplay:1,rel:0,modestbranding:1,playsinline:1,controls:1,hl:'fr',vq:'hd720'},
              events:{onReady:function(e){e.target.playVideo();}, onError:function(){ next(); }}});
          }
        </script>
        <script src="https://www.youtube.com/iframe_api"></script>
        </body></html>
      """.trimIndent()
      // Une origine https est exigée par YouTube pour les lecteurs intégrés
      loadDataWithBaseURL("https://www.youtube-nocookie.com", html, "text/html", "utf-8", null)
    }.also { webRef = it }
  }
  DisposableEffect(Unit) { onDispose { web.stopLoading(); web.loadUrl("about:blank"); web.destroy() } }
  Box(Modifier.fillMaxSize().background(Color.Black)) {
    AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
    if (failed) Text("Bande-annonce indisponible", color = Pm.Soft, modifier = Modifier.align(Alignment.Center))
  }
}
