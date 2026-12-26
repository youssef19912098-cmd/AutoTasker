package com.example.autotasker

import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AutoTaskerHomeScreen()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoTaskerHomeScreen() {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var tasks by remember { mutableStateOf(TaskRepository.loadTasks(context)) }
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(text = "AutoTasker", fontWeight = FontWeight.Bold)
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Schedule, contentDescription = null) },
                    label = { Text("المهام المجدولة") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Security, contentDescription = null) },
                    label = { Text("الصلاحيات") }
                )
            }
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "إضافة مهمة")
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (selectedTab == 0) {
                TasksListScreen(
                    tasks = tasks,
                    onToggle = { task, enabled ->
                        val updated = task.copy(enabled = enabled)
                        tasks = TaskRepository.upsertTask(context, updated)
                        if (enabled) TaskScheduler.schedule(context, updated)
                        else TaskScheduler.cancel(context, updated.id)
                    },
                    onDelete = { task ->
                        TaskScheduler.cancel(context, task.id)
                        tasks = TaskRepository.deleteTask(context, task.id)
                    },
                    onRunNow = { task ->
                        TaskAlarmReceiver.executeTask(context, task)
                        Toast.makeText(context, "جاري تنفيذ: ${task.title}", Toast.LENGTH_SHORT).show()
                    }
                )
            } else {
                PermissionsDashboardScreen()
            }
        }
    }

    if (showAddDialog) {
        AddTaskDialog(
            onDismiss = { showAddDialog = false },
            onSave = { task ->
                tasks = TaskRepository.upsertTask(context, task)
                TaskScheduler.schedule(context, task)
                showAddDialog = false
                Toast.makeText(context, "تمت جدولة المهمة الساعة ${task.formattedTime()}", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun TasksListScreen(
    tasks: List<ScheduledTask>,
    onToggle: (ScheduledTask, Boolean) -> Unit,
    onDelete: (ScheduledTask) -> Unit,
    onRunNow: (ScheduledTask) -> Unit
) {
    if (tasks.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.Schedule,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "لا توجد مهام مجدولة بعد",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "اضغط على زر + لإضافة مهمة جديدة مثل إرسال الموقع المباشر في واتساب.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(tasks, key = { it.id }) { task ->
                TaskCard(
                    task = task,
                    onToggle = { onToggle(task, it) },
                    onDelete = { onDelete(task) },
                    onRunNow = { onRunNow(task) }
                )
            }
        }
    }
}

@Composable
fun TaskCard(
    task: ScheduledTask,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onRunNow: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "الوقت: ${task.formattedTime()}  •  ${task.actionType.labelAr}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (task.targetText.isNotBlank()) {
                        Text(
                            text = "الهدف: ${task.targetText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Switch(checked = task.enabled, onCheckedChange = onToggle)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onRunNow) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("تشغيل الآن")
                }
                TextButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("حذف")
                }
            }
        }
    }
}

@Composable
fun AddTaskDialog(
    onDismiss: () -> Unit,
    onSave: (ScheduledTask) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("إرسال الموقع المباشر للعمل") }
    var actionType by remember { mutableStateOf(TaskActionType.WHATSAPP_LIVE_LOCATION) }
    var packageName by remember { mutableStateOf("com.whatsapp") }
    var targetText by remember { mutableStateOf("جروب العمل") }
    var hour by remember { mutableIntStateOf(9) }
    var minute by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة مهمة مجدولة", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("اسم المهمة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("نوع المهمة:", style = MaterialTheme.typography.labelLarge)
                TaskActionType.entries.forEach { type ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RadioButton(
                            selected = actionType == type,
                            onClick = {
                                actionType = type
                                if (type == TaskActionType.WHATSAPP_LIVE_LOCATION) {
                                    packageName = "com.whatsapp"
                                }
                            }
                        )
                        Text(text = type.labelAr, style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (actionType != TaskActionType.WHATSAPP_LIVE_LOCATION) {
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it },
                        label = { Text("اسم الحزمة (Package Name)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (actionType != TaskActionType.OPEN_APP) {
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { targetText = it },
                        label = {
                            Text(
                                if (actionType == TaskActionType.WHATSAPP_LIVE_LOCATION)
                                    "اسم الجروب أو جهة الاتصال"
                                else
                                    "النص المراد النقر عليه"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedButton(
                    onClick = {
                        TimePickerDialog(context, { _, h, m ->
                            hour = h
                            minute = m
                        }, hour, minute, true).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(String.format("الوقت المختار: %02d:%02d", hour, minute))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeTitle = title.ifBlank { actionType.labelAr }
                    val safePkg = packageName.ifBlank { "com.whatsapp" }
                    onSave(
                        ScheduledTask(
                            title = safeTitle,
                            packageName = safePkg,
                            hour = hour,
                            minute = minute,
                            enabled = true,
                            actionType = actionType,
                            targetText = targetText.trim()
                        )
                    )
                }
            ) {
                Text("حفظ وجدولة")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
fun PermissionsDashboardScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var accessibilityGranted by remember { mutableStateOf(PermissionUtils.isAccessibilityEnabled(context)) }
    var batteryGranted by remember { mutableStateOf(PermissionUtils.isIgnoringBatteryOptimizations(context)) }
    var alarmGranted by remember { mutableStateOf(PermissionUtils.canScheduleExactAlarms(context)) }
    var overlayGranted by remember { mutableStateOf(PermissionUtils.canDrawOverlays(context)) }

    val serviceConnected by AutomationAccessibilityService.isRunning.collectAsState()

    fun refreshPermissions() {
        accessibilityGranted = PermissionUtils.isAccessibilityEnabled(context)
        batteryGranted = PermissionUtils.isIgnoringBatteryOptimizations(context)
        alarmGranted = PermissionUtils.canScheduleExactAlarms(context)
        overlayGranted = PermissionUtils.canDrawOverlays(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val allReady = accessibilityGranted && batteryGranted && alarmGranted && overlayGranted

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "إعداد الصلاحيات",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "فعّل الصلاحيات التالية ليتمكن التطبيق من فتح التطبيقات الأخرى وتنفيذ المهام المجدولة نيابةً عنك.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        PermissionCard(
            title = "خدمة إمكانية الوصول (Accessibility)",
            description = "ضرورية لقراءة عناصر الشاشة والنقر والكتابة داخل التطبيقات الأخرى مثل واتساب.",
            isGranted = accessibilityGranted || serviceConnected,
            onEnableClick = { PermissionUtils.openAccessibilitySettings(context) }
        )

        PermissionCard(
            title = "استثناء من تحسين البطارية",
            description = "يمنع النظام من إيقاف التطبيق في الخلفية لضمان تنفيذ المهام.",
            isGranted = batteryGranted,
            onEnableClick = { PermissionUtils.openBatteryOptimizationSettings(context) }
        )

        PermissionCard(
            title = "المنبهات الدقيقة (Exact Alarms)",
            description = "يسمح بتشغيل المهام المجدولة في الوقت المحدد بالضبط.",
            isGranted = alarmGranted,
            onEnableClick = { PermissionUtils.openExactAlarmSettings(context) }
        )

        PermissionCard(
            title = "الظهور فوق التطبيقات الأخرى",
            description = "يساعد في إطلاق التطبيقات وعرض مؤشر أثناء تنفيذ المهمة.",
            isGranted = overlayGranted,
            onEnableClick = { PermissionUtils.openOverlaySettings(context) }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                val svc = AutomationAccessibilityService.instance
                if (svc != null) {
                    val launched = svc.launchApp("com.whatsapp")
                    if (!launched) {
                        Toast.makeText(context, "تطبيق واتساب غير مثبت على الجهاز", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, "يرجى تفعيل خدمة إمكانية الوصول أولاً", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = accessibilityGranted || serviceConnected
        ) {
            Text(text = "اختبار الخدمة (فتح واتساب)")
        }

        if (allReady) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "جميع الصلاحيات مفعّلة! التطبيق جاهز لتنفيذ المهام المجدولة.",
                    modifier = Modifier.padding(16.dp),
                    color = Color(0xFF1B5E20),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
fun PermissionCard(
    title: String,
    description: String,
    isGranted: Boolean,
    onEnableClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isGranted) Color(0xFF2E7D32) else Color(0xFFED6C02),
                modifier = Modifier.size(32.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isGranted) {
                Button(onClick = onEnableClick) {
                    Text(text = "تفعيل")
                }
            }
        }
    }
}
