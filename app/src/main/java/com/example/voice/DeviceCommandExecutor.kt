package com.example.voice

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.example.data.model.AppLanguage
import com.example.data.model.DeviceActionType
import com.example.data.model.SensitiveActionRequest
import com.example.data.model.VolumeDirection

sealed interface CommandOutcome {
    data object NotACommand : CommandOutcome
    data class Executed(val replyMessage: String) : CommandOutcome
    data class NeedsConfirmation(val request: SensitiveActionRequest) : CommandOutcome
}

class DeviceCommandExecutor(private val context: Context) {

    private var torchEnabled: Boolean = false

    fun parseAndHandle(input: String, language: AppLanguage): CommandOutcome {
        val raw = input.trim()
        val lower = raw.lowercase()
            .replace("হে নোভা", "")
            .replace("hey nova", "")
            .replace("নোভা", "")
            .replace("nova", "")
            .trim()
        val isBn = language == AppLanguage.BENGALI

        // Sensitive actions ALWAYS require explicit confirmation!
        if (containsAny(lower, "কল করো", "call ", "ফোন করো", "ডায়াল")) {
            val numberOrTarget = extractPhoneOrTarget(raw)
            return CommandOutcome.NeedsConfirmation(
                SensitiveActionRequest(
                    action = DeviceActionType.ConfirmCall(numberOrTarget),
                    title = if (isBn) "কল করার অনুমতি দিন" else "Confirm Call Action",
                    description = if (isBn) {
                        "আপনি কি ডায়ালার খুলতে চান? নম্বর/নাম: ${numberOrTarget.ifBlank { "(নির্দিষ্ট নয়)" }}\nNova সরাসরি কল না করে আপনার অনুমতির পর ডায়ালার খুলবে।"
                    } else {
                        "Open the phone dialer for: ${numberOrTarget.ifBlank { "(unspecified)" }}? Nova will never place a call automatically without your confirmation."
                    },
                    confirmLabel = if (isBn) "ডায়ালার খুলুন" else "Open Dialer",
                )
            )
        }

        if (containsAny(lower, "মেসেজ পাঠাও", "এসএমএস", "sms ", "send message", "text ")) {
            val recipient = extractPhoneOrTarget(raw)
            return CommandOutcome.NeedsConfirmation(
                SensitiveActionRequest(
                    action = DeviceActionType.ConfirmSms(recipient, ""),
                    title = if (isBn) "মেসেজ পাঠানোর অনুমতি দিন" else "Confirm Message Action",
                    description = if (isBn) {
                        "আপনি কি SMS অ্যাপ খুলতে চান? প্রাপক: ${recipient.ifBlank { "(নির্দিষ্ট নয়)" }}"
                    } else {
                        "Open the SMS app for: ${recipient.ifBlank { "(unspecified)" }}? Nova will never send messages silently."
                    },
                    confirmLabel = if (isBn) "SMS অ্যাপ খুলুন" else "Open SMS App",
                )
            )
        }

        // Standard approved commands
        return when {
            containsAny(lower, "youtube", "ইউটিউব") -> executeAction(DeviceActionType.OpenYouTube, isBn)
            containsAny(lower, "calculator", "ক্যালকুলেটর", "হিসাব") -> executeAction(DeviceActionType.OpenCalculator, isBn)
            containsAny(lower, "camera", "ক্যামেরা") && !containsAny(lower, "ছবি বিশ্লেষণ", "analyze") ->
                executeAction(DeviceActionType.OpenCamera, isBn)
            containsAny(lower, "flashlight", "torch", "ফ্ল্যাশলাইট", "টর্চ", "লাইট") -> {
                val turnOn = when {
                    containsAny(lower, "বন্ধ", "অফ", "off", "stop") -> false
                    containsAny(lower, "চালু", "অন", "on", "open", "start") -> true
                    else -> null
                }
                executeAction(DeviceActionType.ToggleFlashlight(turnOn), isBn)
            }
            containsAny(lower, "alarm", "অ্যালার্ম", "এলার্ম") -> {
                val (h, m) = extractTime(raw)
                executeAction(
                    DeviceActionType.SetAlarm(h, m, if (isBn) "Nova অ্যালার্ম" else "Nova Alarm"),
                    isBn,
                )
            }
            containsAny(lower, "google maps", "maps", "ম্যাপ", "মানচিত্র") ->
                executeAction(DeviceActionType.OpenMaps, isBn)
            containsAny(lower, "settings", "সেটিংস", "সেটিং") ->
                executeAction(DeviceActionType.OpenSettings, isBn)
            containsAny(lower, "volume", "ভলিউম", "সাউন্ড", "আওয়াজ") -> {
                val dir = when {
                    containsAny(lower, "মিউট", "mute", "বন্ধ", "নীরব") -> VolumeDirection.MUTE
                    containsAny(lower, "কমা", "কম", "down", "lower", "decrease", "quiet") -> VolumeDirection.DOWN
                    else -> VolumeDirection.UP
                }
                executeAction(DeviceActionType.AdjustVolume(dir), isBn)
            }
            else -> CommandOutcome.NotACommand
        }
    }

    fun executeAction(action: DeviceActionType, isBn: Boolean): CommandOutcome.Executed {
        return when (action) {
            DeviceActionType.OpenYouTube -> {
                val intent = context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                    ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"))
                val ok = launchSafe(intent)
                CommandOutcome.Executed(
                    if (ok) {
                        if (isBn) "YouTube খোলা হচ্ছে।" else "Opening YouTube."
                    } else {
                        if (isBn) "YouTube বা ব্রাউজার খোলা যায়নি।" else "Could not open YouTube."
                    }
                )
            }
            DeviceActionType.OpenCalculator -> {
                val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
                val fallback1 = context.packageManager.getLaunchIntentForPackage("com.google.android.calculator")
                val fallback2 = context.packageManager.getLaunchIntentForPackage("com.android.calculator2")
                val ok = launchSafe(intent) || (fallback1 != null && launchSafe(fallback1)) ||
                    (fallback2 != null && launchSafe(fallback2))
                CommandOutcome.Executed(
                    if (ok) {
                        if (isBn) "Calculator খোলা হচ্ছে।" else "Opening Calculator."
                    } else {
                        if (isBn) "এই ডিভাইসে Calculator অ্যাপ পাওয়া যায়নি।" else "No Calculator app found on this device."
                    }
                )
            }
            DeviceActionType.OpenCamera -> {
                val ok = launchSafe(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) ||
                    launchSafe(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
                CommandOutcome.Executed(
                    if (ok) {
                        if (isBn) "Camera খোলা হচ্ছে।" else "Opening Camera."
                    } else {
                        if (isBn) "Camera অ্যাপ খোলা যায়নি।" else "Could not open Camera."
                    }
                )
            }
            is DeviceActionType.ToggleFlashlight -> {
                val desired = action.turnOn ?: !torchEnabled
                val resultMsg = toggleFlashlight(desired, isBn)
                CommandOutcome.Executed(resultMsg)
            }
            is DeviceActionType.SetAlarm -> {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, action.hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                }
                val ok = launchSafe(intent)
                val timeStr = String.format("%02d:%02d", action.hour, action.minute)
                CommandOutcome.Executed(
                    if (ok) {
                        if (isBn) "$timeStr সময়ের জন্য Alarm সেট স্ক্রিন খোলা হয়েছে।" else "Opened alarm setup for $timeStr."
                    } else {
                        if (isBn) "Clock/Alarm অ্যাপ পাওয়া যায়নি।" else "No Clock app found to set an alarm."
                    }
                )
            }
            DeviceActionType.OpenSettings -> {
                val ok = launchSafe(Intent(Settings.ACTION_SETTINGS))
                CommandOutcome.Executed(
                    if (ok) {
                        if (isBn) "ফোনের Settings খোলা হচ্ছে।" else "Opening device Settings."
                    } else {
                        if (isBn) "Settings খোলা যায়নি।" else "Could not open Settings."
                    }
                )
            }
            is DeviceActionType.AdjustVolume -> {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                if (audioManager == null) {
                    CommandOutcome.Executed(
                        if (isBn) "Audio সার্ভিস পাওয়া যায়নি।" else "Audio service unavailable."
                    )
                } else {
                    when (action.direction) {
                        VolumeDirection.UP -> {
                            audioManager.adjustStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                AudioManager.ADJUST_RAISE,
                                AudioManager.FLAG_SHOW_UI,
                            )
                            CommandOutcome.Executed(if (isBn) "মিডিয়া Volume বাড়ানো হয়েছে।" else "Media volume turned up.")
                        }
                        VolumeDirection.DOWN -> {
                            audioManager.adjustStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                AudioManager.ADJUST_LOWER,
                                AudioManager.FLAG_SHOW_UI,
                            )
                            CommandOutcome.Executed(if (isBn) "মিডিয়া Volume কমানো হয়েছে।" else "Media volume turned down.")
                        }
                        VolumeDirection.MUTE -> {
                            audioManager.adjustStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                AudioManager.ADJUST_MUTE,
                                AudioManager.FLAG_SHOW_UI,
                            )
                            CommandOutcome.Executed(if (isBn) "মিডিয়া Volume Mute করা হয়েছে।" else "Media volume muted.")
                        }
                    }
                }
            }
            DeviceActionType.OpenMaps -> {
                val mapIntent = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.maps")
                    ?: Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))
                val ok = launchSafe(mapIntent) || launchSafe(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com")))
                CommandOutcome.Executed(
                    if (ok) {
                        if (isBn) "Google Maps খোলা হচ্ছে।" else "Opening Google Maps."
                    } else {
                        if (isBn) "Maps খোলা যায়নি।" else "Could not open Maps."
                    }
                )
            }
            is DeviceActionType.ConfirmCall -> {
                val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                    data = Uri.parse("tel:${Uri.encode(action.phoneOrQuery.filter { it.isDigit() || it == '+' })}")
                }
                val ok = launchSafe(dialIntent)
                CommandOutcome.Executed(
                    if (ok) {
                        if (isBn) "অনুমতির পর Phone Dialer খোলা হয়েছে।" else "Opened Phone Dialer after your confirmation."
                    } else {
                        if (isBn) "Dialer অ্যাপ পাওয়া যায়নি।" else "No Phone Dialer available."
                    }
                )
            }
            is DeviceActionType.ConfirmSms -> {
                val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("smsto:${Uri.encode(action.recipient.filter { it.isDigit() || it == '+' })}")
                    if (action.body.isNotBlank()) putExtra("sms_body", action.body)
                }
                val ok = launchSafe(smsIntent)
                CommandOutcome.Executed(
                    if (ok) {
                        if (isBn) "অনুমতির পর SMS অ্যাপ খোলা হয়েছে।" else "Opened SMS app after your confirmation."
                    } else {
                        if (isBn) "SMS অ্যাপ পাওয়া যায়নি।" else "No SMS app available."
                    }
                )
            }
            is DeviceActionType.ConfirmShare -> {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, action.text)
                }
                val ok = launchSafe(Intent.createChooser(shareIntent, null))
                CommandOutcome.Executed(
                    if (ok) {
                        if (isBn) "শেয়ার মেনু খোলা হয়েছে।" else "Opened share sheet."
                    } else {
                        if (isBn) "শেয়ার করা যায়নি।" else "Could not open share sheet."
                    }
                )
            }
        }
    }

    private fun toggleFlashlight(turnOn: Boolean, isBn: Boolean): String {
        val camManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return if (isBn) "Camera সার্ভিস পাওয়া যায়নি।" else "Camera service unavailable."
        return try {
            val flashCamId = camManager.cameraIdList.firstOrNull { id ->
                camManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (flashCamId == null) {
                if (isBn) "এই ডিভাইসে Flashlight হার্ডওয়্যার পাওয়া যায়নি।" else "No flashlight hardware found on this device."
            } else {
                camManager.setTorchMode(flashCamId, turnOn)
                torchEnabled = turnOn
                if (turnOn) {
                    if (isBn) "Flashlight চালু করা হয়েছে।" else "Flashlight turned on."
                } else {
                    if (isBn) "Flashlight বন্ধ করা হয়েছে।" else "Flashlight turned off."
                }
            }
        } catch (e: Exception) {
            if (isBn) "Flashlight পরিবর্তন করা যায়নি: ${e.localizedMessage ?: "অনুমতি/হার্ডওয়্যার ত্রুটি"}"
            else "Could not toggle flashlight: ${e.localizedMessage ?: "hardware unavailable"}"
        }
    }

    private fun launchSafe(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it, ignoreCase = true) }

    private fun extractPhoneOrTarget(raw: String): String {
        val digits = Regex("[+0-9][0-9\\s-]{2,}").find(raw)?.value?.trim()
        if (!digits.isNullOrBlank()) return digits
        return raw.replace(Regex("(?i)(নোভা|nova|কল করো|ফোন করো|call|মেসেজ পাঠাও|sms|text|কে|to)"), "").trim()
    }

    private fun extractTime(raw: String): Pair<Int, Int> {
        val match = Regex("(\\d{1,2})[:.](\\d{2})").find(raw)
        if (match != null) {
            val h = match.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: 7
            val m = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
            return h to m
        }
        val hourOnly = Regex("(\\d{1,2})").find(raw)?.groupValues?.get(1)?.toIntOrNull()
        val adjusted = if (hourOnly != null) hourOnly.coerceIn(0, 23) else 7
        return adjusted to 0
    }
}
