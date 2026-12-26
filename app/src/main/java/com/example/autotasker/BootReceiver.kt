package com.example.autotasker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Reschedules all enabled tasks automatically after device reboot. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val tasks = TaskRepository.loadTasks(context)
            tasks.filter { it.enabled }.forEach { task ->
                TaskScheduler.schedule(context, task)
            }
        }
    }
}
