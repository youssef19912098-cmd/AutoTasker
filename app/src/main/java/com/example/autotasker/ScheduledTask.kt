package com.example.autotasker

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class TaskActionType(val labelAr: String) {
    SMART_COMMAND("أمر ذكي حر / AI (أي تطبيق أو جهة اتصال)"),
    WHATSAPP_LIVE_LOCATION("واتساب: إرسال الموقع المباشر (اسم / جروب / رقم)"),
    WHATSAPP_MESSAGE("واتساب: إرسال رسالة (اسم / جروب / رقم)"),
    OPEN_APP("فتح تطبيق فقط"),
    CLICK_TEXT("فتح تطبيق والضغط على نص معين")
}

data class ScheduledTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val packageName: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val actionType: TaskActionType = TaskActionType.SMART_COMMAND,
    val targetText: String = "",
    val messageText: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("packageName", packageName)
        put("hour", hour)
        put("minute", minute)
        put("enabled", enabled)
        put("actionType", actionType.name)
        put("targetText", targetText)
        put("messageText", messageText)
    }

    fun formattedTime(): String = String.format("%02d:%02d", hour, minute)

    companion object {
        fun fromJson(obj: JSONObject): ScheduledTask {
            val typeName = obj.optString("actionType", TaskActionType.OPEN_APP.name)
            val actionType = runCatching { TaskActionType.valueOf(typeName) }
                .getOrDefault(TaskActionType.SMART_COMMAND)
            return ScheduledTask(
                id = obj.getString("id"),
                title = obj.getString("title"),
                packageName = obj.optString("packageName", ""),
                hour = obj.getInt("hour"),
                minute = obj.getInt("minute"),
                enabled = obj.optBoolean("enabled", true),
                actionType = actionType,
                targetText = obj.optString("targetText", ""),
                messageText = obj.optString("messageText", "")
            )
        }

        fun listToJson(tasks: List<ScheduledTask>): String {
            val arr = JSONArray()
            tasks.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(json: String?): List<ScheduledTask> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
            }.getOrDefault(emptyList())
        }
    }
}
