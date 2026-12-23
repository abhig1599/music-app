package com.abhi.musicapp.playback

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter2
import android.os.Build
import android.provider.Settings

/** Where media audio is actually routed right now. UNKNOWN is shown as a neutral icon, never a guess. */
enum class OutputKind { SPEAKER, PHONE, WIRED_HEADPHONES, BLUETOOTH, USB, UNKNOWN }

internal fun classifyOutput(type: Int): OutputKind = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> OutputKind.SPEAKER
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> OutputKind.PHONE
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> OutputKind.WIRED_HEADPHONES
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLE_BROADCAST, AudioDeviceInfo.TYPE_HEARING_AID -> OutputKind.BLUETOOTH
    AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY -> OutputKind.USB
    else -> OutputKind.UNKNOWN
}

@kotlin.OptIn(androidx.media3.common.util.UnstableApi::class)
object AudioOutput {
    private val mediaAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

    /** Routed device for media (API 33+ only). Below 33 there is no exact routed-device query, so UNKNOWN. */
    fun current(context: Context): OutputKind {
        if (Build.VERSION.SDK_INT < 33) return OutputKind.UNKNOWN
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val d = am.getAudioDevicesForAttributes(mediaAttrs)
        return if (d.isEmpty()) OutputKind.UNKNOWN else classifyOutput(d.first().type)
    }

    fun register(context: Context, onChange: () -> Unit): () -> Unit {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = onChange()
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = onChange()
        }
        am.registerAudioDeviceCallback(cb, null)
        return { am.unregisterAudioDeviceCallback(cb) }
    }

    /** System output picker on API 34+; otherwise (or if it refuses) the phone's sound settings. Returns the label to show. */
    fun openPicker(context: Context): String {
        if (Build.VERSION.SDK_INT >= 34) {
            val shown = try { MediaRouter2.getInstance(context).showSystemOutputSwitcher() } catch (e: Exception) { false }
            if (shown) return "Choose output"
        }
        return try {
            context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opened sound settings (this phone has no in-app output picker)"
        } catch (e: Exception) { "Could not open output settings" }
    }

    /** Last output the user asked for in the app: true = phone speaker, false = system default (headphones when connected). */
    @Volatile var speakerPreferred = false
        private set
    /** The speaker device we asked for (null = system default), kept so a crossfade's second player uses the same preference. */
    @Volatile var preferredDevice: AudioDeviceInfo? = null
        private set

    /**
     * Asks Media3/AudioTrack to prefer the built-in speaker (or the system default). This is a PREFERENCE: Android may ignore it,
     * so what is actually routed is read back with [current] (Android 13+ only), never assumed. Returns false if no player or no speaker found.
     */
    fun setPreferSpeaker(context: Context, prefer: Boolean): Boolean {
        speakerPreferred = prefer
        val p = PlaybackService.exo ?: return false
        if (!prefer) { preferredDevice = null; p.setPreferredAudioDevice(null); return true }
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val spk = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } ?: return false
        preferredDevice = spk
        p.setPreferredAudioDevice(spk)
        return true
    }

    /** One output the user can pick: a real connected device, grouped by kind. */
    data class Option(val id: Int, val kind: OutputKind, val label: String, internal val device: AudioDeviceInfo?)

    /** Device id the user picked in the app, or null for the system's own choice. */
    @Volatile var selectedId: Int? = null
        private set

    /**
     * Outputs media can be sent to right now, like a phone call's speaker/earpiece switch: the phone speaker always,
     * plus each connected wired, USB and Bluetooth device. The earpiece is left out: Android does not route music there.
     */
    fun options(context: Context): List<Option> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val seen = HashSet<String>()
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapNotNull { d ->
            val kind = classifyOutput(d.type)
            if (kind == OutputKind.UNKNOWN || kind == OutputKind.PHONE) return@mapNotNull null
            if (d.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE || d.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) return@mapNotNull null
            val label = outputLabel(kind, d.productName?.toString())
            if (!seen.add("$kind|$label")) return@mapNotNull null
            Option(d.id, kind, label, d)
        }.sortedBy { it.kind.ordinal }
    }

    /** Send playback to [option] (null = let Android choose). Applies to the playing deck and any deck a crossfade starts. */
    fun select(option: Option?): Boolean {
        selectedId = option?.id
        preferredDevice = option?.device
        speakerPreferred = option?.kind == OutputKind.SPEAKER
        PlaybackService.context()?.let { HeadphoneSound.refresh(it) }
        val p = PlaybackService.exo ?: return false
        p.setPreferredAudioDevice(option?.device)
        return true
    }

    /**
     * The output to show on the closed button: the user's pick while that device is still connected, otherwise what
     * Android reports as routed (Android 13+), otherwise unknown.
     */
    fun active(context: Context, opts: List<Option> = options(context)): OutputKind {
        val sel = selectedId
        if (sel != null) {
            val o = opts.firstOrNull { it.id == sel }
            if (o != null) return o.kind
            selectedId = null; preferredDevice = null // picked device went away: back to the system's choice
        }
        return current(context)
    }

    fun isMuted(): Boolean = PlaybackService.crossfader?.muted ?: false

    /** In-app mute: player volume 0 (the phone's media volume is untouched). */
    fun setMuted(mute: Boolean) { PlaybackService.crossfader?.setMuted(mute) }
}

/** Short label for an output chip: the device's own name for Bluetooth/USB when it has one, else its kind. */
internal fun outputLabel(kind: OutputKind, productName: String?): String {
    val name = productName?.trim().orEmpty()
    return when (kind) {
        OutputKind.SPEAKER -> "Speaker"
        OutputKind.PHONE -> "Phone"
        OutputKind.WIRED_HEADPHONES -> "Wired"
        OutputKind.BLUETOOTH -> name.ifEmpty { "Bluetooth" }
        OutputKind.USB -> name.ifEmpty { "USB" }
        OutputKind.UNKNOWN -> "Output"
    }
}
