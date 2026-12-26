package com.example.autotasker

import android.content.Context

object TaskRepository {
    private const val PREFS_NAME = "autotasker_prefs"
    private const val KEY_TASKS = "scheduled_tasks"

    fun loadTasks(context: Context): List<ScheduledTask> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ScheduledTask.listFromJson(prefs.getString(KEY_TASKS, null))
    }

    fun saveTasks(context: Context, tasks: List<ScheduledTask>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_TASKS, ScheduledTask.listToJson(tasks)).apply()
    }

    fun upsertTask(context: Context, task: ScheduledTask): List<ScheduledTask> {
        val current = loadTasks(context).toMutableList()
        val idx = current.indexOfFirst { it.id == task.id }
        if (idx >= 0) {
            current[idx] = task
        } else {
            current.add(0, task)
        }
        saveTasks(context, current)
        return current
    }

    fun deleteTask(context: Context, taskId: String): List<ScheduledTask> {
        val updated = loadTasks(context).filterNot { it.id == taskId }
        saveTasks(context, updated)
        return updated
    }

    fun getTaskById(context: Context, taskId: String): ScheduledTask? {
        return loadTasks(context).firstOrNull { it.id == taskId }
    }
}
