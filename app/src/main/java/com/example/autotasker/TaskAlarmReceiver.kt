package com.example.autotasker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Triggered by AlarmManager when a scheduled task is due.
 * Launches the target app and dispatches basic UI automation steps.
 */
class TaskAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(TaskScheduler.EXTRA_TASK_ID) ?: return
        val task = TaskRepository.getTaskById(context, taskId) ?: return
        if (!task.enabled) return

        Log.i("TaskAlarmReceiver", "Executing task: ${task.title} (${task.actionType})")
        executeTask(context, task)

        // Reschedule for the next day
        TaskScheduler.schedule(context, task)
    }

    companion object {
        fun executeTask(context: Context, task: ScheduledTask) {
            val svc = AutomationAccessibilityService.instance
            val launched = if (svc != null) {
                svc.launchApp(task.packageName)
            } else {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(task.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    context.startActivity(launchIntent)
                    true
                } else {
                    false
                }
            }

            if (!launched || svc == null) return

            val handler = Handler(Looper.getMainLooper())
            when (task.actionType) {
                TaskActionType.OPEN_APP -> Unit

                TaskActionType.CLICK_TEXT -> {
                    if (task.targetText.isNotBlank()) {
                        handler.postDelayed({ svc.clickByText(task.targetText) }, 2200)
                    }
                }

                TaskActionType.WHATSAPP_LIVE_LOCATION -> {
                    // Best-effort UI step sequence for WhatsApp (Arabic & English labels)
                    val groupName = task.targetText.trim()
                    if (groupName.isNotEmpty()) {
                        handler.postDelayed({ svc.clickByText(groupName) }, 2500)
                    }
                    handler.postDelayed({
                        svc.clickByViewId("com.whatsapp:id/input_attach_button")
                            || svc.clickByText("إرفاق")
                            || svc.clickByText("Attach")
                    }, 4200)
                    handler.postDelayed({
                        svc.clickByText("الموقع") || svc.clickByText("Location")
                    }, 5600)
                    handler.postDelayed({
                        svc.clickByText("مشاركة الموقع المباشر") || svc.clickByText("Share live location")
                    }, 7600)
                    handler.postDelayed({
                        svc.clickByViewId("com.whatsapp:id/send")
                            || svc.clickByText("إرسال")
                            || svc.clickByText("Send")
                    }, 9500)
                }
            }
        }
    }
}
