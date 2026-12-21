package com.example.services

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

data class ActionOutcome(
    val success: Boolean,
    val verified: Boolean,
    val message: String
)

/**
 * Executes safe, official Android intents and AccessibilityService actions.
 * Never claims success without checking Android API return values, and masks
 * sensitive password/PIN/OTP values from returned status messages.
 */
object AndroidActionExecutor {
    private val sensitiveFieldKeywords = listOf("password", "passcode", "pin", "otp", "cvv", "secret", "token")

    private fun isSensitiveFieldName(field: String): Boolean {
        val lower = field.lowercase()
        return sensitiveFieldKeywords.any { lower.contains(it) }
    }

    fun openAccessibilitySettings(context: Context): ActionOutcome {
        return try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionOutcome(true, true, "Opened Android Accessibility Settings")
        } catch (e: Exception) {
            ActionOutcome(false, false, "Unable to open Accessibility Settings: ${e.localizedMessage}")
        }
    }

    fun openOverlaySettings(context: Context): ActionOutcome {
        return try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            ActionOutcome(true, true, "Opened Draw-over-apps settings")
        } catch (e: Exception) {
            ActionOutcome(false, false, "Unable to open overlay settings: ${e.localizedMessage}")
        }
    }

    fun openUrl(context: Context, rawUrl: String): ActionOutcome {
        val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            rawUrl
        } else {
            "https://$rawUrl"
        }
        return try {
            val uri = Uri.parse(normalized)
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionOutcome(true, true, "Launched browser to $normalized")
        } catch (e: Exception) {
            ActionOutcome(false, false, "Could not launch URL: ${e.localizedMessage}")
        }
    }

    fun launchAppByLabel(context: Context, label: String): ActionOutcome {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().contains(label, ignoreCase = true)
        } ?: return ActionOutcome(false, true, "No installed app matched \"$label\"")
        val pkg = match.activityInfo.packageName
        val launch = pm.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return ActionOutcome(false, true, "Found $pkg but launch intent unavailable")
        return try {
            context.startActivity(launch)
            ActionOutcome(true, true, "Opened ${match.loadLabel(pm)} ($pkg)")
        } catch (e: Exception) {
            ActionOutcome(false, false, "Failed to launch $pkg: ${e.localizedMessage}")
        }
    }

    fun isAccessibilityReady(): Boolean = IronmanAccessibilityService.instance != null

    fun readActiveScreen(): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        val summary = svc.formatScreenSummary()
        return ActionOutcome(true, true, summary)
    }

    fun clickElement(label: String): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        val clicked = svc.clickByText(label)
        return if (clicked) {
            ActionOutcome(true, true, "Clicked UI element matching \"$label\"")
        } else {
            ActionOutcome(false, true, "No clickable element matched \"$label\"")
        }
    }

    fun clickByViewId(viewId: String): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        val clicked = svc.clickByViewId(viewId)
        return if (clicked) {
            ActionOutcome(true, true, "Clicked element with view ID \"$viewId\"")
        } else {
            ActionOutcome(false, true, "No clickable element matched ID \"$viewId\"")
        }
    }

    fun tapCoordinates(x: Float, y: Float): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        val dispatched = svc.tapAtCoordinates(x, y)
        return if (dispatched) {
            ActionOutcome(true, true, "Tapped screen at (${x.toInt()}, ${y.toInt()})")
        } else {
            ActionOutcome(false, false, "Coordinate tap rejected by Android")
        }
    }

    fun typeIntoFocusedField(text: String): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        val typed = svc.setTextOnFocused(text)
        return if (typed) {
            ActionOutcome(true, true, "Typed text into focused input field")
        } else {
            ActionOutcome(false, true, "No focused editable input field found")
        }
    }

    fun fillField(fieldQuery: String, value: String): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        val (ok, isPassword) = svc.fillFieldByQuery(fieldQuery, value)
        val shownValue = if (isPassword || isSensitiveFieldName(fieldQuery)) "[REDACTED]" else "\"${value.take(40)}\""
        return if (ok) {
            ActionOutcome(true, true, "Filled \"$fieldQuery\" with $shownValue")
        } else {
            ActionOutcome(false, true, "Could not locate editable field matching \"$fieldQuery\"")
        }
    }

    fun fillForm(entries: List<Pair<String, String>>): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        val nonEmpty = entries.filter { it.first.isNotBlank() && it.second.isNotBlank() }
        if (nonEmpty.isEmpty()) {
            return ActionOutcome(false, true, "Add at least one field name and value to fill")
        }
        val details = mutableListOf<String>()
        var filledCount = 0
        for ((field, value) in nonEmpty) {
            val (ok, isPassword) = svc.fillFieldByQuery(field.trim(), value)
            val masked = if (isPassword || isSensitiveFieldName(field)) "[REDACTED]" else value.take(24)
            if (ok) {
                filledCount++
                details.add("✓ $field=$masked")
            } else {
                details.add("✗ $field (not found)")
            }
        }
        val allOk = filledCount == nonEmpty.size
        return ActionOutcome(
            success = filledCount > 0,
            verified = true,
            message = "Filled $filledCount/${nonEmpty.size} field(s): ${details.joinToString(", ")}"
        )
    }

    fun scroll(down: Boolean): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        val dispatched = svc.performScroll(down)
        return if (dispatched) {
            ActionOutcome(true, true, "Performed ${if (down) "scroll down" else "scroll up"}")
        } else {
            ActionOutcome(false, false, "Scroll action rejected by Android")
        }
    }

    fun pressBack(): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        return ActionOutcome(svc.pressBackGlobal(), true, "Performed global Back action")
    }

    fun pressHome(): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        return ActionOutcome(svc.pressHomeGlobal(), true, "Navigated to Home screen")
    }

    fun openRecents(): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        return ActionOutcome(svc.openRecentsGlobal(), true, "Opened Recent Apps overview")
    }

    fun openNotifications(): ActionOutcome {
        val svc = IronmanAccessibilityService.instance
            ?: return ActionOutcome(false, true, "Accessibility Service is not enabled")
        return ActionOutcome(svc.openNotificationsGlobal(), true, "Expanded notification shade")
    }

    // ---- OpenJarvis / Jiwa Official Android System Intents ----
    fun setAlarm(context: Context, hour: Int, minute: Int, message: String = "Ironman Alarm"): ActionOutcome {
        return try {
            val intent = Intent(android.provider.AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, message.take(60))
                putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionOutcome(true, true, "Set alarm for %02d:%02d (%s)".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59), message))
        } catch (e: Exception) {
            ActionOutcome(false, false, "Unable to set alarm: ${e.localizedMessage}")
        }
    }

    fun setTimer(context: Context, seconds: Int, message: String = "Ironman Timer"): ActionOutcome {
        val safeSec = seconds.coerceAtLeast(1)
        return try {
            val intent = Intent(android.provider.AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(android.provider.AlarmClock.EXTRA_LENGTH, safeSec)
                putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, message.take(60))
                putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val label = if (safeSec >= 60 && safeSec % 60 == 0) "${safeSec / 60}m" else "${safeSec}s"
            ActionOutcome(true, true, "Started $label timer ($message)")
        } catch (e: Exception) {
            ActionOutcome(false, false, "Unable to set timer: ${e.localizedMessage}")
        }
    }

    fun openDialer(context: Context, rawNumber: String): ActionOutcome {
        val digits = rawNumber.filter { it.isDigit() || it == '+' }
        if (digits.isBlank()) return ActionOutcome(false, true, "Provide a valid phone number")
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionOutcome(true, true, "Opened dialer with $digits")
        } catch (e: Exception) {
            ActionOutcome(false, false, "Unable to open dialer: ${e.localizedMessage}")
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String): ActionOutcome {
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
            ActionOutcome(true, true, "Copied ${text.length} char(s) to clipboard")
        } catch (e: Exception) {
            ActionOutcome(false, false, "Clipboard write failed: ${e.localizedMessage}")
        }
    }

    fun getClipboardText(context: Context): String {
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        }.getOrDefault("")
    }

    fun getScreenSizePx(context: Context): Pair<Int, Int> {
        val dm = context.resources.displayMetrics
        return dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
    }

    fun searchYouTube(context: Context, query: String): ActionOutcome {
        return try {
            val encoded = Uri.encode(query)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionOutcome(true, true, "Opened YouTube and searched for \"$query\"")
        } catch (e: Exception) {
            ActionOutcome(false, false, "Could not open YouTube search: ${e.localizedMessage}")
        }
    }

    fun sendWhatsAppMessage(context: Context, phoneOrContact: String, message: String): ActionOutcome {
        return try {
            val cleanPhone = phoneOrContact.filter { it.isDigit() || it == '+' }
            val url = if (cleanPhone.isNotBlank()) {
                "https://api.whatsapp.com/send?phone=$cleanPhone&text=${Uri.encode(message)}"
            } else {
                "https://api.whatsapp.com/send?text=${Uri.encode("To $phoneOrContact: $message")}"
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionOutcome(true, true, "Opened WhatsApp to send message to $phoneOrContact")
        } catch (e: Exception) {
            try {
                val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=${Uri.encode(message)}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
                ActionOutcome(true, true, "Opened WhatsApp web intent for message")
            } catch (ex: Exception) {
                ActionOutcome(false, false, "Could not open WhatsApp: ${ex.localizedMessage}")
            }
        }
    }

    fun setRingerMode(context: Context, silent: Boolean): ActionOutcome {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            am.ringerMode = if (silent) android.media.AudioManager.RINGER_MODE_SILENT else android.media.AudioManager.RINGER_MODE_NORMAL
            ActionOutcome(true, true, if (silent) "Set phone to Silent mode" else "Set phone to Normal ringer mode")
        } catch (e: Exception) {
            ActionOutcome(false, false, "Unable to change ringer mode: ${e.localizedMessage}")
        }
    }
}
