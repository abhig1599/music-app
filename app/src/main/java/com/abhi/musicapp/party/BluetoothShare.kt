package com.abhi.musicapp.party

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings

/**
 * What this phone's own Bluetooth can do for playing one song on several devices at once.
 *
 * Android sends music to one classic Bluetooth device at a time and an app cannot change that. More is possible only
 * where the phone itself supports it, which depends on its Bluetooth hardware and its maker:
 *  - LE Audio sharing (Bluetooth 5.2+ LE Audio with broadcast, Android 13+): two LE Audio buds or speakers.
 *  - Samsung Dual Audio: two classic Bluetooth devices, from the Media output panel (all recent Galaxy phones).
 *  - Xiaomi / Redmi / POCO, OPPO / Realme / OnePlus, Vivo / iQOO: a "Share audio" style setting on some models only,
 *    so it is shown as a possible second slot, never promised.
 *  - Everyone else (Motorola, Infinix, Tecno, Nokia, ...): one device; for more, a Wi-Fi party.
 * The exact Bluetooth version number is not available to apps; the supported features tell 5.2+ / 5 / 4.x apart.
 */
object BluetoothShare {
    enum class Kind { AUDIO_SHARING, SAMSUNG_DUAL, ONE_DEVICE, BLUETOOTH_OFF }
    enum class DeviceKind { HEADPHONES, SPEAKER, CAR, OTHER }

    data class Device(val name: String, val kind: DeviceKind)

    data class Info(
        val kind: Kind,
        val connected: List<Device>,
        /** Devices that certainly play together on this phone. */
        val capacity: Int = if (kind == Kind.AUDIO_SHARING || kind == Kind.SAMSUNG_DUAL) 2 else 1,
        /** A second device that some models of this brand allow, with the setting's name ("Share audio"); null if none. */
        val maybeFeature: String? = null,
        /** "Bluetooth 5.2+ · LE Audio", "Bluetooth 5", "Bluetooth 4.x". */
        val bluetoothLevel: String = "",
        /** "Realme RMX3869". */
        val phone: String = "",
    ) {
        val limitLabel get() = when (kind) {
            Kind.BLUETOOTH_OFF -> "Bluetooth is off"
            else -> if (capacity == 1) "Plays to 1 Bluetooth device" else "Plays to $capacity Bluetooth devices"
        }
    }

    fun check(ctx: Context): Info {
        val adapter = runCatching { (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter }.getOrNull()
        val on = adapter != null && runCatching { adapter.isEnabled }.getOrDefault(true)
        val leAudio = Build.VERSION.SDK_INT >= 33 && runCatching {
            adapter?.isLeAudioSupported == android.bluetooth.BluetoothStatusCodes.FEATURE_SUPPORTED
        }.getOrDefault(false)
        val sharing = Build.VERSION.SDK_INT >= 33 && runCatching {
            adapter?.isLeAudioBroadcastSourceSupported == android.bluetooth.BluetoothStatusCodes.FEATURE_SUPPORTED
        }.getOrDefault(false)
        val bt5 = runCatching { adapter?.isLe2MPhySupported == true || adapter?.isLeExtendedAdvertisingSupported == true }.getOrDefault(false)
        val brand = Build.MANUFACTURER.orEmpty()
        val kind = when {
            !on -> Kind.BLUETOOTH_OFF
            sharing -> Kind.AUDIO_SHARING
            brand.equals("samsung", ignoreCase = true) -> Kind.SAMSUNG_DUAL
            else -> Kind.ONE_DEVICE
        }
        return Info(
            kind = kind, connected = connectedOutputs(ctx),
            maybeFeature = if (kind == Kind.ONE_DEVICE) brandFeature(brand) else null,
            bluetoothLevel = levelLabel(leAudio, bt5),
            phone = (brand.replaceFirstChar { it.uppercase() } + " " + Build.MODEL).trim(),
        )
    }

    internal fun levelLabel(leAudio: Boolean, bt5: Boolean) = when {
        leAudio -> "Bluetooth 5.2+ · LE Audio"
        bt5 -> "Bluetooth 5"
        else -> "Bluetooth 4.x"
    }

    /** The second-device setting some models of a brand have (not every model; shown as a possibility). */
    internal fun brandFeature(manufacturer: String): String? = when (manufacturer.lowercase()) {
        "xiaomi", "redmi", "poco" -> "Share audio"
        "oppo", "realme", "oneplus" -> "Share audio"
        "vivo", "iqoo" -> "Audio sharing"
        else -> null
    }

    /** Headphones, speaker or car from the device's type, or its name when the type is the generic Bluetooth one. */
    internal fun kindOf(type: Int, name: String): DeviceKind {
        if (Build.VERSION.SDK_INT >= 31) {
            if (type == AudioDeviceInfo.TYPE_BLE_HEADSET) return DeviceKind.HEADPHONES
            if (type == AudioDeviceInfo.TYPE_BLE_SPEAKER) return DeviceKind.SPEAKER
        }
        val n = name.lowercase()
        val headphoneWords = listOf("bud", "pod", "headphone", "headset", "earphone", "ear", "airdopes", "neckband", "wh-", "wf-", "tune", "freebuds", "rockerz", "nirvana")
        val speakerWords = listOf("speaker", "flip", "charge", "go ", "go3", "go 3", "go4", "clip", "boom", "soundbar", "soundlink", "soundcore motion", "echo", "home", "party", "stone")
        val carWords = listOf("car", "uconnect", "sync", "carplay", "android auto", "mylink")
        return when {
            headphoneWords.any { n.contains(it) } -> DeviceKind.HEADPHONES
            carWords.any { n.contains(it) } -> DeviceKind.CAR
            speakerWords.any { n.contains(it) } -> DeviceKind.SPEAKER
            else -> DeviceKind.OTHER
        }
    }

    /** The Bluetooth audio devices connected right now (no Bluetooth permission needed for these). */
    fun connectedOutputs(ctx: Context): List<Device> {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val bt = mutableSetOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        if (Build.VERSION.SDK_INT >= 31) { bt += AudioDeviceInfo.TYPE_BLE_HEADSET; bt += AudioDeviceInfo.TYPE_BLE_SPEAKER }
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.type in bt }
            .map { val name = it.productName.toString().ifBlank { "Bluetooth device" }; Device(name, kindOf(it.type, name)) }
            .distinctBy { it.name }
    }

    fun openBluetoothSettings(ctx: Context) {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
