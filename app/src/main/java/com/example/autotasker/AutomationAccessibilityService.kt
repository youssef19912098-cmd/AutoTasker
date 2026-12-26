package com.example.autotasker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLEncoder

data class UiElement(
    val index: Int,
    val text: String,
    val contentDesc: String,
    val hint: String,
    val viewId: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val bounds: Rect,
    val node: AccessibilityNodeInfo
) {
    fun label(): String {
        return when {
            text.isNotBlank() -> text
            contentDesc.isNotBlank() -> contentDesc
            hint.isNotBlank() -> hint
            else -> ""
        }
    }

    fun shortSummary(): String {
        val parts = mutableListOf<String>()
        if (text.isNotBlank()) parts.add("t=\"${text.take(40)}\"")
        if (contentDesc.isNotBlank() && contentDesc != text) parts.add("d=\"${contentDesc.take(40)}\"")
        if (hint.isNotBlank()) parts.add("h=\"${hint.take(24)}\"")
        val shortId = viewId.substringAfter(":id/", "")
        if (shortId.isNotBlank()) parts.add("id=$shortId")
        val flags = buildString {
            if (clickable) append("C")
            if (editable) append("E")
            if (scrollable) append("S")
        }
        return "[$index]($flags) ${parts.joinToString(" ")}"
    }
}

/**
 * Supercharged AccessibilityService capable of inspecting and controlling
 * ANY app on the device (clicks, text input, gestures, scrolling, global
 * navigation, dynamic app launching, and WhatsApp deep links).
 */
class AutomationAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "AutoTaskerService"

        @Volatile
        var instance: AutomationAccessibilityService? = null
            private set

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _lastPackageName = MutableStateFlow<String?>(null)
        val lastPackageName: StateFlow<String?> = _lastPackageName.asStateFlow()

        private val KNOWN_APP_ALIASES = mapOf(
            "whatsapp" to "com.whatsapp",
            "واتساب" to "com.whatsapp",
            "واتس اب" to "com.whatsapp",
            "واتس" to "com.whatsapp",
            "telegram" to "org.telegram.messenger",
            "تيليجرام" to "org.telegram.messenger",
            "تليجرام" to "org.telegram.messenger",
            "تلغرام" to "org.telegram.messenger",
            "youtube" to "com.google.android.youtube",
            "يوتيوب" to "com.google.android.youtube",
            "instagram" to "com.instagram.android",
            "انستقرام" to "com.instagram.android",
            "انستجرام" to "com.instagram.android",
            "facebook" to "com.facebook.katana",
            "فيسبوك" to "com.facebook.katana",
            "فيس بوك" to "com.facebook.katana",
            "messenger" to "com.facebook.orca",
            "ماسنجر" to "com.facebook.orca",
            "maps" to "com.google.android.apps.maps",
            "خرائط" to "com.google.android.apps.maps",
            "الخرائط" to "com.google.android.apps.maps",
            "chrome" to "com.android.chrome",
            "كروم" to "com.android.chrome",
            "settings" to "com.android.settings",
            "اعدادات" to "com.android.settings",
            "الإعدادات" to "com.android.settings",
            "الاعدادات" to "com.android.settings",
            "camera" to "com.sec.android.app.camera",
            "كاميرا" to "com.sec.android.app.camera",
            "الكاميرا" to "com.sec.android.app.camera",
            "tiktok" to "com.zhiliaoapp.musically",
            "تيك توك" to "com.zhiliaoapp.musically",
            "snapchat" to "com.snapchat.android",
            "سناب" to "com.snapchat.android",
            "سناب شات" to "com.snapchat.android",
            "gmail" to "com.google.android.gm",
            "جيميل" to "com.google.android.gm"
        )
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isRunning.value = true
        Log.i(TAG, "Accessibility service connected")
        AgentLog.add("خدمة إمكانية الوصول متصلة وجاهزة.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            _lastPackageName.value = pkg
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "Accessibility service interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        _isRunning.value = false
        Log.i(TAG, "Accessibility service destroyed")
    }

    fun currentPackageName(): String {
        return rootInActiveWindow?.packageName?.toString() ?: _lastPackageName.value ?: ""
    }

    /** Dump meaningful interactive/readable elements from the active screen. */
    fun dumpScreenElements(maxItems: Int = 80): List<UiElement> {
        val root = rootInActiveWindow ?: return emptyList()
        val result = mutableListOf<UiElement>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty() && result.size < maxItems) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim() ?: ""
            val desc = node.contentDescription?.toString()?.trim() ?: ""
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()?.trim() ?: ""
            } else ""
            val viewId = node.viewIdResourceName ?: ""
            val clickable = node.isClickable
            val editable = node.isEditable
            val scrollable = node.isScrollable

            val meaningful = node.isVisibleToUser && (
                text.isNotEmpty() || desc.isNotEmpty() || hint.isNotEmpty() ||
                    clickable || editable || scrollable
                )

            if (meaningful) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    result.add(
                        UiElement(
                            index = result.size,
                            text = text,
                            contentDesc = desc,
                            hint = hint,
                            viewId = viewId,
                            className = node.className?.toString()?.substringAfterLast('.') ?: "",
                            clickable = clickable,
                            editable = editable,
                            scrollable = scrollable,
                            bounds = rect,
                            node = node
                        )
                    )
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return result
    }

    /** Compact text representation of the current screen for the AI Brain. */
    fun dumpScreenForPrompt(maxItems: Int = 65): String {
        val pkg = currentPackageName()
        val elements = dumpScreenElements(maxItems)
        if (elements.isEmpty()) return "App: $pkg\n(No readable UI elements)"
        val sb = StringBuilder()
        sb.append("App: $pkg\n")
        for (el in elements) {
            sb.append(el.shortSummary()).append('\n')
        }
        return sb.toString()
    }

    /** Launch an installed app by its exact package name. */
    fun launchApp(packageName: String): Boolean {
        return try {
            val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch $packageName", e)
            false
        }
    }

    /** Resolve an app package name from either a package ID, Arabic/English alias, or installed app label. */
    fun resolvePackageName(query: String): String? {
        val cleaned = query.trim().lowercase()
        if (cleaned.isEmpty()) return null

        // Direct package name check
        if (cleaned.contains('.') && packageManager.getLaunchIntentForPackage(query.trim()) != null) {
            return query.trim()
        }

        // Known aliases (Arabic & English)
        for ((alias, pkg) in KNOWN_APP_ALIASES) {
            if (cleaned == alias || cleaned.contains(alias)) {
                if (packageManager.getLaunchIntentForPackage(pkg) != null) {
                    return pkg
                }
                // Special fallback for Samsung/Google Settings & Camera
                if (pkg == "com.sec.android.app.camera") {
                    val cam = findCameraPackage()
                    if (cam != null) return cam
                }
            }
        }

        // Search all installed launchable apps by label
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        var partialMatch: String? = null
        for (ri in apps) {
            val label = ri.loadLabel(packageManager).toString().trim().lowercase()
            val pkg = ri.activityInfo.packageName
            if (label == cleaned) return pkg
            if (partialMatch == null && (label.contains(cleaned) || cleaned.contains(label))) {
                partialMatch = pkg
            }
        }
        return partialMatch
    }

    private fun findCameraPackage(): String? {
        val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
        val ri = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return ri?.activityInfo?.packageName
    }

    /** Open WhatsApp chat directly with ANY phone number (even if NOT saved in contacts). */
    fun openWhatsAppChatByNumber(phoneDigits: String, prefillMessage: String = ""): Boolean {
        val clean = phoneDigits.filter { it.isDigit() }
        if (clean.length < 7) return false
        val encodedMsg = if (prefillMessage.isNotBlank()) {
            "?text=" + URLEncoder.encode(prefillMessage, "UTF-8")
        } else ""
        val url = "https://wa.me/$clean$encodedMsg"
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (packageManager.getLaunchIntentForPackage("com.whatsapp") != null) {
                    setPackage("com.whatsapp")
                }
            }
            startActivity(intent)
            true
        } catch (e: Exception) {
            // Fallback without explicit package (e.g. WhatsApp Business)
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (e2: Exception) {
                false
            }
        }
    }

    /** Open phone dialer with a number. */
    fun openDialer(phoneDigits: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneDigits"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Open a system settings screen (wifi, bluetooth, location, etc.). */
    fun openSystemSetting(action: String): Boolean {
        return try {
            startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) {
            launchApp("com.android.settings")
        }
    }

    /** Click an element by its index from the latest dumpScreenElements(). */
    fun clickElementByIndex(index: Int): Boolean {
        val elements = dumpScreenElements()
        val target = elements.firstOrNull { it.index == index } ?: return false
        return clickNodeOrGesture(target.node, target.bounds)
    }

    /** Find the first UI node matching text OR contentDescription OR hint (case-insensitive). */
    fun clickByText(query: String, exactOnly: Boolean = false): Boolean {
        return clickByAnyText(listOf(query), exactOnly)
    }

    /** Match any candidate label across text, contentDescription, and hintText. */
    fun clickByAnyText(candidates: List<String>, exactOnly: Boolean = false): Boolean {
        val cleanedCandidates = candidates.map { normalizeText(it) }.filter { it.isNotEmpty() }
        if (cleanedCandidates.isEmpty()) return false

        val elements = dumpScreenElements(120)

        // First pass: exact match
        for (el in elements) {
            val t = normalizeText(el.text)
            val d = normalizeText(el.contentDesc)
            val h = normalizeText(el.hint)
            if (cleanedCandidates.any { it == t || it == d || it == h }) {
                if (clickNodeOrGesture(el.node, el.bounds)) return true
            }
        }
        if (exactOnly) return false

        // Second pass: substring match (preferring shorter/more specific matches)
        val sorted = elements.sortedBy { it.label().length }
        for (el in sorted) {
            val t = normalizeText(el.text)
            val d = normalizeText(el.contentDesc)
            val h = normalizeText(el.hint)
            if (cleanedCandidates.any {
                    (t.isNotEmpty() && t.contains(it)) ||
                        (d.isNotEmpty() && d.contains(it)) ||
                        (h.isNotEmpty() && h.contains(it))
                }
            ) {
                if (clickNodeOrGesture(el.node, el.bounds)) return true
            }
        }
        return false
    }

    /** Find the first UI node matching the given viewIdResourceName and click it. */
    fun clickByViewId(viewId: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
        for (node in nodes) {
            if (!node.isVisibleToUser) continue
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (clickNodeOrGesture(node, rect)) return true
        }
        return false
    }

    /** Click any viewId from a list of fallback IDs. */
    fun clickByAnyViewId(viewIds: List<String>): Boolean {
        for (id in viewIds) {
            if (clickByViewId(id)) return true
        }
        return false
    }

    /** Set text inside an editable node found by viewId. */
    fun setTextByViewId(viewId: String, text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
        for (node in nodes) {
            if (setTextOnNode(node, text)) return true
        }
        return false
    }

    /** Set text inside an element by index, or fallback to the best visible editable input. */
    fun setTextByIndexOrBest(index: Int?, text: String): Boolean {
        val elements = dumpScreenElements(120)
        if (index != null) {
            val byIdx = elements.firstOrNull { it.index == index }
            if (byIdx != null && setTextOnNode(byIdx.node, text)) return true
        }
        // Prefer currently focused editable node
        val focused = elements.firstOrNull { it.editable && it.node.isFocused }
        if (focused != null && setTextOnNode(focused.node, text)) return true
        // Fallback: first visible editable node
        val anyEditable = elements.firstOrNull { it.editable }
        if (anyEditable != null && setTextOnNode(anyEditable.node, text)) return true
        return false
    }

    private fun setTextOnNode(node: AccessibilityNodeInfo, text: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /** Trigger IME Enter/Search action on focused or first editable node. */
    fun submitFocusedInput(): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (focused.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) {
                return true
            }
        }
        return clickByAnyText(listOf("إرسال", "Send", "بحث", "Search", "تم", "Done"))
    }

    /** Check if any of the candidate labels are currently visible on screen. */
    fun hasAnyText(candidates: List<String>): Boolean {
        val cleaned = candidates.map { normalizeText(it) }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return false
        val elements = dumpScreenElements(120)
        return elements.any { el ->
            val t = normalizeText(el.text)
            val d = normalizeText(el.contentDesc)
            val h = normalizeText(el.hint)
            cleaned.any {
                (t.isNotEmpty() && t.contains(it)) ||
                    (d.isNotEmpty() && d.contains(it)) ||
                    (h.isNotEmpty() && h.contains(it))
            }
        }
    }

    fun scrollDown(): Boolean {
        val elements = dumpScreenElements(120)
        val scrollable = elements.firstOrNull { it.scrollable }
        if (scrollable != null && scrollable.node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
            return true
        }
        val dm = resources.displayMetrics
        return swipe(
            dm.widthPixels / 2f,
            dm.heightPixels * 0.72f,
            dm.widthPixels / 2f,
            dm.heightPixels * 0.28f
        )
    }

    fun scrollUp(): Boolean {
        val elements = dumpScreenElements(120)
        val scrollable = elements.firstOrNull { it.scrollable }
        if (scrollable != null && scrollable.node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            return true
        }
        val dm = resources.displayMetrics
        return swipe(
            dm.widthPixels / 2f,
            dm.heightPixels * 0.30f,
            dm.widthPixels / 2f,
            dm.heightPixels * 0.72f
        )
    }

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    private fun clickNodeOrGesture(node: AccessibilityNodeInfo?, bounds: Rect): Boolean {
        var current = node
        while (current != null) {
            if (current.isClickable) {
                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                break
            }
            current = current.parent
        }
        // Gesture tap fallback for custom/Compose/non-standard clickable views
        return if (!bounds.isEmpty) {
            tapAt(bounds.exactCenterX(), bounds.exactCenterY())
        } else {
            false
        }
    }

    fun tapAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 320): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun normalizeText(value: String): String {
        return value.trim().lowercase()
            .replace("أ", "ا")
            .replace("إ", "ا")
            .replace("آ", "ا")
            .replace("ة", "ه")
            .replace("ى", "ي")
    }

    fun openSettingsByKeyword(keyword: String): Boolean {
        val k = keyword.lowercase()
        val action = when {
            k.contains("واي فاي") || k.contains("wifi") || k.contains("wi-fi") -> Settings.ACTION_WIFI_SETTINGS
            k.contains("بلوتوث") || k.contains("bluetooth") -> Settings.ACTION_BLUETOOTH_SETTINGS
            k.contains("موقع") || k.contains("location") || k.contains("gps") -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            k.contains("صوت") || k.contains("sound") -> Settings.ACTION_SOUND_SETTINGS
            k.contains("شاشه") || k.contains("شاشة") || k.contains("display") -> Settings.ACTION_DISPLAY_SETTINGS
            k.contains("بطاريه") || k.contains("بطارية") || k.contains("battery") -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return openSystemSetting(action)
    }
}
