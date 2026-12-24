package com.abhi.justmusic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import com.abhi.justmusic.res.Res
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIViewController

/** What the iPhone app's small Swift part talks to. */
object JustMusic {
    private val scope = MainScope()
    private val session by lazy { Session(IosDeck(), scope) }
    private var visit by mutableIntStateOf(0)

    fun screen(): UIViewController {
        val phone = Phone(session, UIAccessibilityIsReduceMotionEnabled(), ::today, { songs() }) { IosSongs.measure(it) }
        return ComposeUIViewController { App(phone, visit) }
    }
    /** The app is in front again: songs may have been added in Files. */
    fun back() { visit++ }

    private suspend fun songs() = IosSongs.own() + Tunes.all { Res.getUri(it) }
    private fun today(): String {
        val f = NSDateFormatter().apply { locale = NSLocale("en_US"); dateFormat = "EEEE" }; val now = NSDate()
        return partOfDay(f.stringFromDate(now), NSCalendar.currentCalendar.component(NSCalendarUnitHour, now).toInt())
    }

    /** For the check on GitHub: start the first tune, then say how it is going. */
    fun check() { scope.launch { session.play(Tunes.all { Res.getUri(it) }) } }
    /** The same with the user's own files: plays, stands still for three seconds, goes on, and jumps to 0:25. */
    fun checkOwn() { scope.launch { session.play(IosSongs.own()); delay(8_000); session.pause(); delay(3_000); session.resume(); delay(3_000); session.seek(25_000) } }
    fun report(): String = session.state.value.let { "${it.index} ${it.song?.title} ${if (it.on) "playing" else "quiet"} ${it.positionMs} ${it.durationMs}" }
}
