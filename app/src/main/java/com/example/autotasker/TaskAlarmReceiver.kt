package com.example.autotasker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log

/**
 * Triggered by AlarmManager when a scheduled task is due.
 * Acquires a brief wake lock and delegates execution to AgentExecutor.
 */
class TaskAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(TaskScheduler.EXTRA_TASK_ID) ?: return
        val task = TaskRepository.getTaskById(context, taskId) ?: return
        if (!task.enabled) return

        Log.i("TaskAlarmReceiver", "Executing scheduled task: ${task.title} (${task.actionType})")

        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "AutoTasker::TaskWakeLock"
        )
        wakeLock.acquire(60_000L)

        try {
            AgentExecutor.runTask(context, task)
        } finally {
            // Reschedule for the next day
            TaskScheduler.schedule(context, task)
            if (wakeLock.isHeld) {
                runCatching { wakeLock.release() }
            }
        }
    }

    companion object {
        fun executeTask(context: Context, task: ScheduledTask) {
            AgentExecutor.runTask(context, task)
        }
    }
}
