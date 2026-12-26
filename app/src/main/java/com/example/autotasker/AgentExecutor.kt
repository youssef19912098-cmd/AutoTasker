package com.example.autotasker

import android.content.Context
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Executes free-text/voice commands and scheduled tasks asynchronously on a background thread.
 * Uses a hybrid architecture:
 *  - Deterministic smart local engine (wait & retry, search fallback, wa.me deep links, scrolling)
 *  - Optional AI Brain loop when user enables AI and provides an API key in Settings.
 */
object AgentExecutor {

    private val executor = Executors.newSingleThreadExecutor()
    private val cancelRequested = AtomicBoolean(false)

    fun stopCurrentTask() {
        cancelRequested.set(true)
        AgentLog.add("تم طلب إيقاف المهمة الحالية.")
    }

    fun runCommand(context: Context, commandText: String, forceOffline: Boolean = false) {
        val task = ScheduledTask(
            title = commandText.take(40),
            packageName = "",
            hour = 0,
            minute = 0,
            actionType = TaskActionType.SMART_COMMAND,
            targetText = commandText
        )
        runTask(context, task, forceOffline)
    }

    fun runTask(context: Context, task: ScheduledTask, forceOffline: Boolean = false) {
        val appContext = context.applicationContext
        cancelRequested.set(false)

        executor.execute {
            AgentLog.setBusy(true)
            try {
                val svc = AutomationAccessibilityService.instance
                if (svc == null) {
                    AgentLog.add("تنبيه: خدمة إمكانية الوصول غير مفعّلة! فعّلها من تبويب الصلاحيات.")
                    return@execute
                }

                val config = AiSettings.load(appContext)
                AgentLog.add("بدء تنفيذ: ${task.title}")

                when (task.actionType) {
                    TaskActionType.OPEN_APP -> {
                        val pkg = svc.resolvePackageName(task.packageName) ?: task.packageName
                        val ok = svc.launchApp(pkg)
                        AgentLog.add(if (ok) "تم فتح التطبيق: $pkg" else "تعذر فتح التطبيق: $pkg")
                    }

                    TaskActionType.CLICK_TEXT -> {
                        val pkg = svc.resolvePackageName(task.packageName) ?: task.packageName
                        if (pkg.isNotBlank()) svc.launchApp(pkg)
                        sleepSafe(2000)
                        val clicked = waitAndClick(svc, listOf(task.targetText), timeoutMs = 8000, scrollOnRetry = true)
                        AgentLog.add(
                            if (clicked) "تم النقر على: ${task.targetText}"
                            else "لم أجد العنصر: ${task.targetText}"
                        )
                    }

                    TaskActionType.WHATSAPP_LIVE_LOCATION -> {
                        val raw = task.targetText.trim()
                        val phone = LocalCommandPlanner.extractNormalizedPhone(raw, config.defaultCountryCode)
                        executeWhatsAppLocation(
                            svc = svc,
                            recipient = raw,
                            phoneDigits = phone,
                            live = true,
                            durationMinutes = config.liveLocationMinutes
                        )
                    }

                    TaskActionType.WHATSAPP_MESSAGE -> {
                        val raw = task.targetText.trim()
                        val phone = LocalCommandPlanner.extractNormalizedPhone(raw, config.defaultCountryCode)
                        executeWhatsAppMessage(
                            svc = svc,
                            recipient = raw,
                            phoneDigits = phone,
                            message = task.messageText
                        )
                    }

                    TaskActionType.SMART_COMMAND -> {
                        val cmd = task.targetText.ifBlank { task.title }
                        val planned = LocalCommandPlanner.parse(
                            rawCommand = cmd,
                            defaultCountryCode = config.defaultCountryCode,
                            defaultLiveMinutes = config.liveLocationMinutes
                        )

                        // Use fast, rock-solid local engine first for explicit WhatsApp/device intents,
                        // or switch to AI Brain loop for arbitrary/complex tasks when enabled!
                        if (!forceOffline && config.isAiReady() && shouldUseAiBrain(planned, cmd)) {
                            AgentLog.add("تشغيل العقل الذكي (${config.modelName})...")
                            runAiAgentLoop(svc, config, cmd)
                        } else {
                            val ok = executePlannedIntent(svc, planned)
                            if (!ok && !forceOffline && config.isAiReady() && !cancelRequested.get()) {
                                AgentLog.add("التنفيذ المحلي لم يكتمل — التحويل إلى العقل الذكي...")
                                runAiAgentLoop(svc, config, cmd)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                AgentLog.add("خطأ أثناء التنفيذ: ${e.message ?: "غير معروف"}")
            } finally {
                AgentLog.setBusy(false)
            }
        }
    }

    private fun shouldUseAiBrain(planned: PlannedIntent, rawCommand: String): Boolean {
        val wordCount = rawCommand.trim().split(Regex("\\s+")).size
        return when (planned) {
            is PlannedIntent.WhatsAppLiveLocation -> false // local hybrid flow is faster & safer
            is PlannedIntent.GlobalAction -> false
            is PlannedIntent.DialNumber -> false
            is PlannedIntent.OpenSystemSetting -> false
            else -> wordCount >= 6 || planned is PlannedIntent.GenericClick || planned is PlannedIntent.AppOpenAndClick
        }
    }

    private fun executePlannedIntent(svc: AutomationAccessibilityService, intent: PlannedIntent): Boolean {
        return when (intent) {
            is PlannedIntent.GlobalAction -> {
                val ok = when (intent.type) {
                    "back" -> svc.pressBack()
                    "home" -> svc.pressHome()
                    "recents" -> svc.openRecents()
                    "notifications" -> svc.openNotifications()
                    else -> false
                }
                AgentLog.add(if (ok) "تم تنفيذ أمر الجهاز: ${intent.type}" else "فشل أمر الجهاز")
                ok
            }

            is PlannedIntent.DialNumber -> {
                val ok = svc.openDialer(intent.phoneDigits)
                AgentLog.add("فتح الاتصال بالرقم: ${intent.phoneDigits}")
                ok
            }

            is PlannedIntent.OpenSystemSetting -> {
                val ok = svc.openSettingsByKeyword(intent.keyword)
                AgentLog.add("تم فتح إعدادات النظام.")
                ok
            }

            is PlannedIntent.OpenApp -> {
                val pkg = svc.resolvePackageName(intent.appQuery)
                if (pkg != null && svc.launchApp(pkg)) {
                    AgentLog.add("تم فتح التطبيق: ${intent.appQuery} ($pkg)")
                    true
                } else {
                    AgentLog.add("لم أتمكن من العثور على التطبيق: ${intent.appQuery}")
                    false
                }
            }

            is PlannedIntent.GenericClick -> {
                val ok = waitAndClick(svc, listOf(intent.text), timeoutMs = 6000, scrollOnRetry = true)
                AgentLog.add(if (ok) "تم النقر على: ${intent.text}" else "لم أجد العنصر: ${intent.text}")
                ok
            }

            is PlannedIntent.AppOpenAndClick -> {
                val pkg = svc.resolvePackageName(intent.appQuery) ?: return false.also {
                    AgentLog.add("لم أجد التطبيق: ${intent.appQuery}")
                }
                svc.launchApp(pkg)
                AgentLog.add("فتح ${intent.appQuery} ثم البحث عن: ${intent.clickTarget}")
                sleepSafe(2000)
                val ok = waitAndClick(svc, listOf(intent.clickTarget), timeoutMs = 9000, scrollOnRetry = true)
                AgentLog.add(if (ok) "تم النقر بنجاح على: ${intent.clickTarget}" else "تعذر إيجاد: ${intent.clickTarget}")
                ok
            }

            is PlannedIntent.AppSearch -> {
                val pkg = svc.resolvePackageName(intent.appQuery) ?: return false.also {
                    AgentLog.add("لم أجد التطبيق: ${intent.appQuery}")
                }
                svc.launchApp(pkg)
                AgentLog.add("فتح ${intent.appQuery} للبحث عن: ${intent.searchQuery}")
                sleepSafe(2200)
                val openedSearch = waitAndClick(
                    svc,
                    listOf("بحث", "Search", "ابحث"),
                    viewIds = listOf(
                        "com.google.android.youtube:id/menu_item_search",
                        "com.whatsapp:id/menuitem_search",
                        "com.android.chrome:id/search_box_text"
                    ),
                    timeoutMs = 5000
                )
                sleepSafe(700)
                val typed = svc.setTextByIndexOrBest(null, intent.searchQuery)
                if (typed) {
                    sleepSafe(500)
                    svc.submitFocusedInput()
                    AgentLog.add("تم البحث عن: ${intent.searchQuery}")
                    true
                } else {
                    AgentLog.add(if (openedSearch) "فُتح البحث لكن لم أجد حقل الكتابة." else "لم أجد زر البحث داخل التطبيق.")
                    false
                }
            }

            is PlannedIntent.WhatsAppOpenChat -> {
                openWhatsAppTargetChat(svc, intent.recipientNameOrNumber, intent.phoneDigits)
            }

            is PlannedIntent.WhatsAppMessage -> {
                executeWhatsAppMessage(svc, intent.recipientNameOrNumber, intent.phoneDigits, intent.messageText)
            }

            is PlannedIntent.WhatsAppLiveLocation -> {
                executeWhatsAppLocation(
                    svc,
                    intent.recipientNameOrNumber,
                    intent.phoneDigits,
                    intent.live,
                    intent.durationMinutes
                )
            }
        }
    }

    private fun openWhatsAppTargetChat(
        svc: AutomationAccessibilityService,
        recipient: String,
        phoneDigits: String?,
        prefillMessage: String = ""
    ): Boolean {
        if (cancelRequested.get()) return false

        // Best path for phone numbers: direct wa.me deep link (works even if unsaved!)
        if (!phoneDigits.isNullOrBlank()) {
            AgentLog.add("فتح محادثة واتساب مباشرة للرقم: $phoneDigits")
            val ok = svc.openWhatsAppChatByNumber(phoneDigits, prefillMessage)
            sleepSafe(2400)
            return ok
        }

        // Launch WhatsApp
        if (!svc.launchApp("com.whatsapp")) {
            AgentLog.add("تطبيق واتساب غير مثبت.")
            return false
        }
        AgentLog.add("تم فتح واتساب — جاري البحث عن: $recipient")
        sleepSafe(2200)

        if (recipient.isBlank()) {
            AgentLog.add("لم يتم تحديد اسم جهة اتصال أو رقم.")
            return false
        }

        // Check if recipient is already directly visible on main list
        if (tryClickChatResult(svc, recipient)) {
            AgentLog.add("تم فتح محادثة: $recipient")
            sleepSafe(1200)
            return true
        }

        // Otherwise tap Search icon inside WhatsApp (works for ANY person or group!)
        val searchOpened = waitAndClick(
            svc,
            candidates = listOf("بحث", "Search", "اسأل Meta AI أو ابحث", "Ask Meta AI or Search"),
            viewIds = listOf(
                "com.whatsapp:id/menuitem_search",
                "com.whatsapp:id/my_search_bar",
                "com.whatsapp:id/search_bar_inner_layout"
            ),
            timeoutMs = 5000
        )

        if (searchOpened) {
            sleepSafe(800)
            val typed = svc.setTextByViewId("com.whatsapp:id/search_src_text", recipient) ||
                svc.setTextByViewId("com.whatsapp:id/search_input", recipient) ||
                svc.setTextByIndexOrBest(null, recipient)
            if (typed) {
                AgentLog.add("تمت كتابة '$recipient' في بحث واتساب — انتظار النتيجة...")
                sleepSafe(1400)
                // Try clicking the chat result (avoiding the search input box itself!)
                val clickedResult = waitForWhatsAppSearchResult(svc, recipient, timeoutMs = 5000)
                if (clickedResult) {
                    AgentLog.add("تم الدخول إلى محادثة: $recipient")
                    sleepSafe(1200)
                    return true
                }
            }
        }

        // Final fallback: scroll down list trying to find the name
        val scrolledFound = waitAndClick(svc, listOf(recipient), timeoutMs = 6000, scrollOnRetry = true)
        if (scrolledFound) {
            AgentLog.add("تم العثور على المحادثة بالتمرير: $recipient")
            sleepSafe(1200)
            return true
        }

        AgentLog.add("تعذر العثور على '$recipient' في واتساب.")
        return false
    }

    private fun tryClickChatResult(svc: AutomationAccessibilityService, name: String): Boolean {
        val elements = svc.dumpScreenElements(120)
        val norm = name.trim().lowercase()
        val match = elements.firstOrNull { el ->
            !el.editable && !el.viewId.contains("search") &&
                (el.text.lowercase().contains(norm) || el.contentDesc.lowercase().contains(norm))
        }
        return if (match != null) svc.clickElementByIndex(match.index) else false
    }

    private fun waitForWhatsAppSearchResult(
        svc: AutomationAccessibilityService,
        recipient: String,
        timeoutMs: Long
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline && !cancelRequested.get()) {
            if (tryClickChatResult(svc, recipient)) return true
            sleepSafe(500)
        }
        return false
    }

    private fun executeWhatsAppMessage(
        svc: AutomationAccessibilityService,
        recipient: String,
        phoneDigits: String?,
        message: String
    ): Boolean {
        if (message.isBlank()) {
            AgentLog.add("نص الرسالة فارغ.")
            return false
        }

        // If we have a phone number, wa.me pre-fills the message directly!
        val prefilled = !phoneDigits.isNullOrBlank()
        val opened = openWhatsAppTargetChat(svc, recipient, phoneDigits, if (prefilled) message else "")
        if (!opened || cancelRequested.get()) return false

        if (!prefilled) {
            sleepSafe(800)
            val typed = svc.setTextByViewId("com.whatsapp:id/entry", message) ||
                svc.setTextByIndexOrBest(null, message)
            if (!typed) {
                AgentLog.add("لم أجد مربع كتابة الرسالة داخل واتساب.")
                return false
            }
            sleepSafe(600)
        } else {
            sleepSafe(900)
        }

        val sent = waitAndClick(
            svc,
            candidates = listOf("إرسال", "Send"),
            viewIds = listOf("com.whatsapp:id/send"),
            timeoutMs = 5000
        )
        AgentLog.add(if (sent) "تم إرسال الرسالة بنجاح إلى $recipient!" else "تعذر الضغط على زر الإرسال.")
        return sent
    }

    private fun executeWhatsAppLocation(
        svc: AutomationAccessibilityService,
        recipient: String,
        phoneDigits: String?,
        live: Boolean,
        durationMinutes: Int
    ): Boolean {
        val opened = openWhatsAppTargetChat(svc, recipient, phoneDigits)
        if (!opened || cancelRequested.get()) return false

        AgentLog.add("الضغط على زر المرفقات...")
        val attached = waitAndClick(
            svc,
            candidates = listOf("إرفاق", "ارفاق", "Attach", "مرفق"),
            viewIds = listOf("com.whatsapp:id/input_attach_button"),
            timeoutMs = 6000
        )
        if (!attached) {
            AgentLog.add("لم أجد زر المرفقات داخل المحادثة.")
            return false
        }
        sleepSafe(900)

        AgentLog.add("اختيار الموقع...")
        val locClicked = waitAndClick(
            svc,
            candidates = listOf("الموقع", "موقع", "Location"),
            timeoutMs = 6000
        )
        if (!locClicked) {
            AgentLog.add("لم أجد خيار 'الموقع' في قائمة المرفقات.")
            return false
        }
        sleepSafe(1500)

        // Handle optional runtime permission / GPS dialog if it pops up
        if (svc.hasAnyText(listOf("متابعة", "Continue", "أثناء استخدام التطبيق", "While using the app"))) {
            svc.clickByAnyText(listOf("متابعة", "Continue", "أثناء استخدام التطبيق", "While using the app"))
            sleepSafe(1000)
        }

        if (live) {
            AgentLog.add("اختيار مشاركة الموقع المباشر...")
            val liveClicked = waitAndClick(
                svc,
                candidates = listOf("مشاركة الموقع المباشر", "الموقع المباشر", "Share live location"),
                timeoutMs = 7000
            )
            if (!liveClicked) {
                AgentLog.add("لم أجد خيار 'مشاركة الموقع المباشر' — تحقق من تفعيل الـ GPS.")
                return false
            }
            sleepSafe(1100)

            // Handle optional WhatsApp "Live location" confirmation dialog ("Continue" / "OK" / "متابعة")
            if (svc.hasAnyText(listOf("متابعة", "حسناً", "موافق", "Continue", "OK"))) {
                svc.clickByAnyText(listOf("متابعة", "حسناً", "موافق", "Continue", "OK"))
                sleepSafe(900)
            }

            // Select requested duration
            val durationLabels = when (durationMinutes) {
                480 -> listOf("8 ساعات", "٨ ساعات", "8 hours")
                60 -> listOf("ساعة واحدة", "1 ساعة", "1 hour")
                else -> listOf("15 دقيقة", "١٥ دقيقة", "15 minutes")
            }
            svc.clickByAnyText(durationLabels)
            sleepSafe(500)

            val sent = waitAndClick(
                svc,
                candidates = listOf("إرسال", "Send"),
                viewIds = listOf("com.whatsapp:id/send"),
                timeoutMs = 6000
            )
            AgentLog.add(
                if (sent) "تم إرسال الموقع المباشر بنجاح إلى $recipient!"
                else "وصلت لشاشة الموقع المباشر لكن تعذر الضغط على زر الإرسال."
            )
            return sent
        } else {
            val sent = waitAndClick(
                svc,
                candidates = listOf("إرسال موقعك الحالي", "الموقع الحالي", "Send your current location"),
                timeoutMs = 6000
            )
            AgentLog.add(if (sent) "تم إرسال موقعك الحالي إلى $recipient!" else "تعذر إرسال الموقع الحالي.")
            return sent
        }
    }

    private fun runAiAgentLoop(
        svc: AutomationAccessibilityService,
        config: AiConfig,
        goal: String,
        maxSteps: Int = 14
    ) {
        val history = mutableListOf<String>()

        for (step in 1..maxSteps) {
            if (cancelRequested.get()) {
                AgentLog.add("تم إيقاف المهمة بواسطة المستخدم.")
                return
            }

            val screen = svc.dumpScreenForPrompt(65)
            AgentLog.add("خطوة ذكية $step/$maxSteps — قراءة الشاشة...")

            val decision = try {
                AiAgentClient.decideNextAction(config, goal, screen, history)
            } catch (e: Exception) {
                AgentLog.add("خطأ في الذكاء الاصطناعي: ${e.message?.take(140)}")
                return
            }

            val desc = "${decision.action}(${decision.target.ifBlank { decision.text.ifBlank { decision.phone.ifBlank { decision.index?.toString() ?: "" } } }})"
            AgentLog.add("قرار AI: $desc ${if (decision.reason.isNotBlank()) "- ${decision.reason}" else ""}")

            when (decision.action) {
                "done" -> {
                    AgentLog.add("اكتملت المهمة: ${decision.summary.ifBlank { "تم التنفيذ بنجاح." }}")
                    return
                }
                "fail" -> {
                    AgentLog.add("تعذر الإكمال: ${decision.summary}")
                    return
                }
                "open_app" -> {
                    val pkg = svc.resolvePackageName(decision.target) ?: decision.target
                    svc.launchApp(pkg)
                    sleepSafe(1800)
                }
                "whatsapp_phone" -> {
                    svc.openWhatsAppChatByNumber(decision.phone, decision.text)
                    sleepSafe(2000)
                }
                "click_index" -> {
                    val ok = decision.index?.let { svc.clickElementByIndex(it) } ?: false
                    history.add("$desc -> $ok")
                    sleepSafe(1200)
                    continue
                }
                "click_text" -> {
                    val ok = svc.clickByText(decision.text)
                    history.add("$desc -> $ok")
                    sleepSafe(1200)
                    continue
                }
                "type" -> {
                    val ok = svc.setTextByIndexOrBest(decision.index, decision.text)
                    if (ok && decision.submit) {
                        sleepSafe(500)
                        svc.submitFocusedInput()
                    }
                    history.add("$desc -> $ok")
                    sleepSafe(1200)
                    continue
                }
                "scroll_down" -> {
                    svc.scrollDown()
                    sleepSafe(900)
                }
                "scroll_up" -> {
                    svc.scrollUp()
                    sleepSafe(900)
                }
                "back" -> {
                    svc.pressBack()
                    sleepSafe(800)
                }
                "home" -> {
                    svc.pressHome()
                    sleepSafe(800)
                }
                "wait" -> sleepSafe(decision.ms)
                else -> sleepSafe(1000)
            }
            history.add(desc)
        }
        AgentLog.add("انتهى الحد الأقصى من الخطوات ($maxSteps).")
    }

    private fun waitAndClick(
        svc: AutomationAccessibilityService,
        candidates: List<String>,
        viewIds: List<String> = emptyList(),
        timeoutMs: Long = 6000,
        scrollOnRetry: Boolean = false
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        var attempts = 0
        while (System.currentTimeMillis() < deadline && !cancelRequested.get()) {
            if (viewIds.isNotEmpty() && svc.clickByAnyViewId(viewIds)) return true
            if (candidates.isNotEmpty() && svc.clickByAnyText(candidates)) return true
            attempts++
            if (scrollOnRetry && attempts % 3 == 0) {
                svc.scrollDown()
            }
            sleepSafe(550)
        }
        return false
    }

    private fun sleepSafe(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end && !cancelRequested.get()) {
            try {
                Thread.sleep(minOf(150L, end - System.currentTimeMillis()).coerceAtLeast(10L))
            } catch (_: InterruptedException) {
                return
            }
        }
    }
}
