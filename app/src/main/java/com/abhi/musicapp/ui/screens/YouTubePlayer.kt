package com.abhi.musicapp.ui.screens

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/*
 * YouTube's own embedded player. The user asked (2026-12-24) for the picture to fill the card with no YouTube controls and
 * the app's two buttons on top. That goes further than YouTube's embedding rules like (they want nothing over the player):
 * see before publishing in a store. Ads are left alone, the player is never smaller than 200x200, and it pauses when it
 * can no longer be seen: the app is left, or the screen goes off.
 */

/** The buttons and the time of the YouTube player, for the app's own controls beside it. */
class VideoControl : com.abhi.musicapp.playback.Session.VideoButtons {
    var playing by mutableStateOf(false)
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    /** The song's picture covers the whole card (see [playerPage]); false during ads, loading and messages. */
    var filled by mutableStateOf(false)
    /** YouTube shows something of its own (an ad, a message): the app gets out of its way. */
    var bare by mutableStateOf(false)
    internal var run: (String) -> Unit = {}
    /** Loaded but not started: shown as the cover with the app's own play button. */
    var waiting by mutableStateOf(false)
    override val isPlaying get() = playing
    override val positionMs get() = position
    override fun pause() { if (playing) { run("player.pauseVideo()"); playing = false } }
    override fun resume() { waiting = false; if (!playing) { run("player.playVideo()"); playing = true } }
    fun toggle() = if (playing) pause() else resume()
    fun seek(ms: Long) { position = ms; run("jump(${ms / 1000.0})") }
    override fun again() { seek(0); run("player.playVideo()") }
}

internal fun openWeb(ctx: android.content.Context, url: String) {
    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * The page the player lives in: YouTube's IFrame Player API and nothing else, asked for without its control bar.
 *
 * "fill": the picture is made large enough to cover the whole card and its sides fall outside. Only while the song's own
 * video is moving, though. Before it starts, and whenever its clock stands still while "playing", YouTube is showing an ad
 * or a message; then the whole player is shown, so an ad can be seen, skipped or opened like anywhere else.
 */
internal fun playerPage(origin: String) = """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body{margin:0;height:100%;background:transparent;overflow:hidden}
#p,iframe{position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);border:0;width:min(100vw,177.78vh);height:min(100vh,max(56.25vw,200px));transition:width .45s ease,height .45s ease}
.fill #p,.fill iframe{width:max(100vw,177.78vh);height:max(100vh,56.25vw)}.still #p,.still iframe{transition:none}</style></head><body><div id="p"></div>
<script>var player,broken=false,ready=false,want=null,filled=false,clock=0,moved=0,from=0,auto=true,since=0,asked=0,bare=false;
function play(v,s,go){want=v;from=s||0;auto=go!==false;clock=0;moved=0;since=0;asked=Date.now();fill(false);show(false);if(broken)app.failed(-1);else if(ready)start()}
function start(){if(auto)player.loadVideoById(want,from);else player.cueVideoById(want,from)}
function load(){var s=document.createElement('script');s.src='https://www.youtube.com/iframe_api';s.onerror=function(){broken=true;if(want)app.failed(-1)};document.body.appendChild(s)}
function hold(){if(broken){broken=false;load()}want=null;clock=0;fill(false);show(false);if(ready)player.stopVideo()} // between two songs
function show(on){if(on===bare)return;bare=on;app.bare(on)} // an ad or a message: the app takes its cover away
function fill(on){if(on===filled)return;filled=on;document.body.className=on?'fill':'';app.filled(on);if(on)setTimeout(function(){if(filled)document.body.className='fill still'},500)}
function jump(s){if(filled)moved=Date.now()+6000;player.seekTo(s,true)} // loading after a jump is not an ad: stay filled
function plain(){try{player.unloadModule('captions')}catch(x){}} // no subtitles over the picture: the app has its own lyrics
function onYouTubeIframeAPIReady(){make()}
function make(){player=new YT.Player('p',{width:'100%',height:'100%',playerVars:{playsinline:1,controls:0,disablekb:1,iv_load_policy:3,rel:0,fs:0,origin:'$origin'},
events:{onReady:function(){ready=true;if(want)start()},onApiChange:plain,onStateChange:function(e){if(!want)return;app.state(e.data);if(e.data===1){if(!since)since=Date.now();plain()}if(e.data===0){fill(false);app.ended()}},onError:function(e){fill(false);app.failed(e.data)}}});
setInterval(function(){if(!ready||!want)return;var s=player.getPlayerState(),t=player.getCurrentTime(),now=Date.now();
if(s===1){if(t>0.2&&t!==clock)moved=Math.max(moved,now);clock=t;app.at(t*1000,player.getDuration()*1000);var run=now-moved<1700;fill(run);show(!run&&now-Math.max(moved,since)>1500)}
else if(s===2||s===3){fill(filled&&t>0.2);if(s===2)show(false)}else fill(false);
if(auto&&s!==1&&s!==2&&s!==0&&!filled&&now-asked>12000)show(true)},300)} // still nothing: let YouTube say why
load()</script></body></html>"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun YouTubePlayer(video: String?, startMs: Long, autoplay: Boolean, control: VideoControl, onEnded: () -> Unit, onError: (Int) -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val ended by androidx.compose.runtime.rememberUpdatedState(onEnded)
    val failed by androidx.compose.runtime.rememberUpdatedState(onError)
    val origin = remember { "https://" + ctx.packageName.lowercase() } // how YouTube asks Android apps to say who they are
    var loaded by remember { mutableStateOf(false) }
    val web = remember {
        WebView(ctx).apply {
            // Without this Android measures the page as "as tall as its content", 100% of which is nothing: sound but no picture.
            layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false; settings.allowContentAccess = false
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            keepScreenOn = true
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                // Links inside the player (the title, "Watch on YouTube") open outside; the page itself never navigates away.
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    if (!r.isForMainFrame) return false
                    if (r.hasGesture() && r.url.scheme == "https") openWeb(ctx, r.url.toString())
                    return true
                }
                override fun onPageFinished(v: WebView, url: String?) { loaded = true }
            }
            addJavascriptInterface(object {
                @JavascriptInterface fun ended() { post { ended() } }
                @JavascriptInterface fun at(ms: Double, of: Double) { post { control.position = ms.toLong(); control.duration = of.toLong() } }
                @JavascriptInterface fun filled(on: Boolean) { post { control.filled = on } }
                @JavascriptInterface fun bare(on: Boolean) { post { control.bare = on } }
                // 1 playing, 2 paused, 3 waiting for data (still "playing" for the button), 0 ended.
                @JavascriptInterface fun state(s: Int) { post { control.playing = s == 1 || s == 3 } }
                @JavascriptInterface fun failed(code: Int) { post { failed(code) } }
            }, "app")
            loadDataWithBaseURL(origin, playerPage(origin), "text/html", "utf-8", null)
        }
    }
    LaunchedEffect(video, loaded) {
        if (video == null) { control.playing = false; if (loaded) web.evaluateJavascript("hold()", null); return@LaunchedEffect } // the page is ready before the song is known
        control.position = startMs; control.waiting = !autoplay; if (loaded) web.evaluateJavascript("play(" + org.json.JSONObject.quote(video) + ",${startMs / 1000.0},$autoplay)", null) }
    DisposableEffect(web) { control.run = { js -> web.evaluateJavascript("if(ready){$js}", null) }; onDispose { control.run = {}; control.playing = false; control.filled = false; control.bare = false } }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) { web.evaluateJavascript("if(ready)player.pauseVideo()", null); web.onPause() } else if (e == Lifecycle.Event.ON_START) web.onResume()
        }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o); web.removeJavascriptInterface("app"); web.loadUrl("about:blank"); web.destroy() }
    }
    AndroidView({ web }, modifier)
}
