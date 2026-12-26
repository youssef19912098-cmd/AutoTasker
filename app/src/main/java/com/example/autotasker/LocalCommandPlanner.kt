package com.example.autotasker

sealed class PlannedIntent {
    data class WhatsAppLiveLocation(
        val recipientNameOrNumber: String,
        val phoneDigits: String?,
        val live: Boolean = true,
        val durationMinutes: Int = 15
    ) : PlannedIntent()

    data class WhatsAppMessage(
        val recipientNameOrNumber: String,
        val phoneDigits: String?,
        val messageText: String
    ) : PlannedIntent()

    data class WhatsAppOpenChat(
        val recipientNameOrNumber: String,
        val phoneDigits: String?
    ) : PlannedIntent()

    data class AppSearch(
        val appQuery: String,
        val searchQuery: String
    ) : PlannedIntent()

    data class AppOpenAndClick(
        val appQuery: String,
        val clickTarget: String
    ) : PlannedIntent()

    data class OpenApp(val appQuery: String) : PlannedIntent()
    data class OpenSystemSetting(val keyword: String) : PlannedIntent()
    data class DialNumber(val phoneDigits: String) : PlannedIntent()
    data class GlobalAction(val type: String) : PlannedIntent() // back, home, recents, notifications
    data class GenericClick(val text: String) : PlannedIntent()
}

/**
 * Offline smart natural-language command planner supporting Arabic and English.
 * Works immediately without any API key or internet connection.
 */
object LocalCommandPlanner {

    fun parse(rawCommand: String, defaultCountryCode: String = "962", defaultLiveMinutes: Int = 15): PlannedIntent {
        val text = rawCommand.trim()
        val lower = text.lowercase()

        // 1. Global device actions
        when {
            lower == "رجوع" || lower == "ارجع" || lower == "ارجع للخلف" || lower == "back" ->
                return PlannedIntent.GlobalAction("back")
            lower == "الرئيسية" || lower == "الصفحة الرئيسية" || lower == "home" ->
                return PlannedIntent.GlobalAction("home")
            lower.contains("اشعارات") || lower.contains("إشعارات") || lower.contains("notifications") ->
                return PlannedIntent.GlobalAction("notifications")
            lower.contains("التطبيقات الاخيرة") || lower.contains("التطبيقات الأخيرة") || lower.contains("recents") ->
                return PlannedIntent.GlobalAction("recents")
        }

        // 2. Extract phone number if present anywhere in the command
        val phone = extractNormalizedPhone(text, defaultCountryCode)

        // 3. Direct phone call
        if ((lower.startsWith("اتصل") || lower.startsWith("call")) && phone != null) {
            return PlannedIntent.DialNumber(phone)
        }

        // 4. WhatsApp detection (explicit or implied by "موقعي المباشر" / "موقع مباشر" / "live location")
        val mentionsWhatsApp = lower.contains("واتساب") || lower.contains("واتس اب") ||
            lower.contains("واتس") || lower.contains("whatsapp")
        val mentionsLocation = lower.contains("الموقع") || lower.contains("موقعي") ||
            lower.contains("موقع") || lower.contains("location")
        val mentionsLive = lower.contains("المباشر") || lower.contains("مباشر") || lower.contains("live")

        if (mentionsLocation && (mentionsWhatsApp || mentionsLive)) {
            val minutes = extractDurationMinutes(lower) ?: defaultLiveMinutes
            val target = extractRecipient(text, phone)
            return PlannedIntent.WhatsAppLiveLocation(
                recipientNameOrNumber = target,
                phoneDigits = phone,
                live = mentionsLive,
                durationMinutes = minutes
            )
        }

        if (mentionsWhatsApp) {
            val message = extractMessageBody(text)
            val target = extractRecipient(text, phone, removeAfterColon = true)
            if (message.isNotBlank()) {
                return PlannedIntent.WhatsAppMessage(
                    recipientNameOrNumber = target,
                    phoneDigits = phone,
                    messageText = message
                )
            }
            if (target.isNotBlank() || phone != null) {
                return PlannedIntent.WhatsAppOpenChat(
                    recipientNameOrNumber = target,
                    phoneDigits = phone
                )
            }
            return PlannedIntent.OpenApp("whatsapp")
        }

        // 5. System settings shortcuts
        if (lower.contains("واي فاي") || lower.contains("wifi") || lower.contains("بلوتوث") ||
            lower.contains("bluetooth") || lower.contains("اعدادات الموقع") || lower.contains("إعدادات الموقع") ||
            lower.contains("gps")
        ) {
            return PlannedIntent.OpenSystemSetting(text)
        }

        // 6. Open any app + Search
        val searchRegex = Regex(
            """(?:افتح|شغل|open)\s+(?:تطبيق\s+)?(.+?)\s+(?:وابحث عن|واعمل بحث عن|ابحث عن|search for|search)\s+(.+)""",
            RegexOption.IGNORE_CASE
        )
        searchRegex.find(text)?.let { match ->
            return PlannedIntent.AppSearch(
                appQuery = match.groupValues[1].trim(),
                searchQuery = match.groupValues[2].trim()
            )
        }

        // 7. Open any app + Click target
        val clickRegex = Regex(
            """(?:افتح|شغل|open)\s+(?:تطبيق\s+)?(.+?)\s+(?:واضغط على|واضغط|اضغط على|اكبس على|click on|click|tap)\s+(.+)""",
            RegexOption.IGNORE_CASE
        )
        clickRegex.find(text)?.let { match ->
            return PlannedIntent.AppOpenAndClick(
                appQuery = match.groupValues[1].trim(),
                clickTarget = match.groupValues[2].trim()
            )
        }

        // 8. Generic open app
        val openRegex = Regex("""^(?:افتح|شغل|open)\s+(?:تطبيق\s+)?(.+)""", RegexOption.IGNORE_CASE)
        openRegex.find(text)?.let { match ->
            return PlannedIntent.OpenApp(match.groupValues[1].trim())
        }

        // 9. Click something on current screen
        val onlyClickRegex = Regex("""^(?:اضغط على|اضغط|اكبس على|click on|click|tap)\s+(.+)""", RegexOption.IGNORE_CASE)
        onlyClickRegex.find(text)?.let { match ->
            return PlannedIntent.GenericClick(match.groupValues[1].trim())
        }

        // 10. Fallback: treat text as app name to launch
        return PlannedIntent.OpenApp(text)
    }

    /** Extract a phone number from text and normalize local numbers (e.g., 079... -> 96279...). */
    fun extractNormalizedPhone(text: String, defaultCountryCode: String = "962"): String? {
        // Convert Arabic-Indic digits to Western digits
        val normalized = text
            .replace('٠', '0').replace('١', '1').replace('٢', '2').replace('٣', '3').replace('٤', '4')
            .replace('٥', '5').replace('٦', '6').replace('٧', '7').replace('٨', '8').replace('٩', '9')

        val regex = Regex("""(\+?\d[\d\s\-]{6,16}\d)""")
        val match = regex.find(normalized) ?: return null
        val raw = match.groupValues[1]
        val hasPlus = raw.trim().startsWith("+")
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 7) return null

        val cc = defaultCountryCode.filter { it.isDigit() }.ifBlank { "962" }
        return when {
            hasPlus -> digits
            digits.startsWith("00") -> digits.removePrefix("00")
            digits.startsWith(cc) -> digits
            digits.startsWith("0") -> cc + digits.removePrefix("0")
            digits.length in 8..9 -> cc + digits
            else -> digits
        }
    }

    private fun extractDurationMinutes(lower: String): Int? {
        return when {
            lower.contains("8 ساعات") || lower.contains("٨ ساعات") || lower.contains("8 hour") || lower.contains("8h") -> 480
            lower.contains("ساعة") || lower.contains("ساعه") || lower.contains("1 hour") || lower.contains("60") -> 60
            lower.contains("15") || lower.contains("١٥") || lower.contains("ربع ساعة") -> 15
            else -> null
        }
    }

    private fun extractMessageBody(text: String): String {
        // Priority 1: text after colon ":" or "："
        val colonIdx = text.indexOf(':')
        if (colonIdx >= 0 && colonIdx < text.lastIndex) {
            return text.substring(colonIdx + 1).trim().trim('"', '”', '“', '\'')
        }
        // Priority 2: quoted text
        val quoteRegex = Regex("""["“”']([^"“”']+)["“”']""")
        quoteRegex.find(text)?.let {
            return it.groupValues[1].trim()
        }
        // Priority 3: keywords like "وقل له" / "وقوله" / "نصها" / "محتواها" / "saying"
        val kwRegex = Regex("""(?:وقل له|وقل|وقوله|نصها|محتواها|الرسالة هي|saying|message)\s+(.+)""", RegexOption.IGNORE_CASE)
        kwRegex.find(text)?.let {
            return it.groupValues[1].trim()
        }
        return ""
    }

    private fun extractRecipient(text: String, phone: String?, removeAfterColon: Boolean = false): String {
        if (phone != null) return phone

        var work = if (removeAfterColon && text.contains(':')) {
            text.substringBefore(':')
        } else {
            text
        }
        // Remove quoted message if present
        work = work.replace(Regex("""["“”'][^"“”']+["“”']"""), " ")

        // Strip trailing "على واتساب" / "في واتساب" / "on whatsapp"
        work = work.replace(Regex("""(?:على|في|عبر|ب|on|via|in)\s*(?:تطبيق\s*)?(?:واتساب|واتس اب|واتس|whatsapp).*""", RegexOption.IGNORE_CASE), " ")

        // Look for recipient after "لـ" / "إلى" / "الى" / "ل" / "to"
        val toRegex = Regex("""(?:لـ|إلى|الى|لرقم|للشخص|لجروب|لقروب|to)\s+(.+)""", RegexOption.IGNORE_CASE)
        val match = toRegex.find(work)
        var recipient = match?.groupValues?.get(1)?.trim() ?: ""

        // Cleanup trailing action phrases
        recipient = recipient
            .replace(Regex("""(?:وقل له|وقل|وقوله|نصها|محتواها|لمدة|لمده|saying|for\s+\d+).*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^(?:رقم|شخص|جهة اتصال|جروب|قروب|مجموعة|group|contact)\s+""", RegexOption.IGNORE_CASE), "")
            .trim(' ', ',', '،', '.', ':')

        return recipient
    }
}
