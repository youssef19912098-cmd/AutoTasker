package com.example.autotasker

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.concurrent.thread

private val BrandNavy = Color(0xFF0D1B2A)
private val BrandCyan = Color(0xFF00B4D8)
private val BrandPurple = Color(0xFF7B2CBF)
private val SuccessGreen = Color(0xFF2E7D32)
private val WarningOrange = Color(0xFFED6C02)

private val AutoTaskerColorScheme = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    secondary = BrandPurple,
    tertiary = BrandCyan,
    background = Color(0xFFF4F6FA),
    surface = Color.White
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = AutoTaskerColorScheme) {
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
    var prefillCommandForSchedule by remember { mutableStateOf("") }

    val serviceConnected by AutomationAccessibilityService.isRunning.collectAsState()
    val isBusy by AgentLog.isBusy.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BrandNavy,
                    titleContentColor = Color.White
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "AutoTasker Logo",
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Column {
                            Text(
                                text = "AutoTasker AI",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (serviceConnected) Color(0xFF4ADE80) else Color(0xFFFB923C))
                                )
                                Text(
                                    text = if (serviceConnected) "متصل وجاهز للعمل" else "فعّل خدمة الوصول",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFCBD5E1)
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (isBusy) {
                        TextButton(onClick = { AgentExecutor.stopCurrentTask() }) {
                            Icon(Icons.Default.Stop, contentDescription = null, tint = Color(0xFFF87171))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إيقاف", color = Color(0xFFF87171))
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                    label = { Text("المساعد") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Schedule, contentDescription = null) },
                    label = { Text("المهام") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Psychology, contentDescription = null) },
                    label = { Text("الذكاء") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Security, contentDescription = null) },
                    label = { Text("الصلاحيات") }
                )
            }
        },
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(onClick = {
                    prefillCommandForSchedule = ""
                    showAddDialog = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = "إضافة مهمة")
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            when (selectedTab) {
                0 -> SmartAgentScreen(
                    onScheduleCommand = { cmd ->
                        prefillCommandForSchedule = cmd
                        showAddDialog = true
                    },
                    onOpenPermissions = { selectedTab = 3 }
                )

                1 -> TasksListScreen(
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
                        AgentExecutor.runTask(context, task)
                        selectedTab = 0
                        Toast.makeText(context, "جاري تنفيذ: ${task.title}", Toast.LENGTH_SHORT).show()
                    }
                )

                2 -> AiSettingsScreen()

                3 -> PermissionsDashboardScreen()
            }
        }
    }

    if (showAddDialog) {
        AddTaskDialog(
            initialCommand = prefillCommandForSchedule,
            onDismiss = { showAddDialog = false },
            onSave = { task ->
                tasks = TaskRepository.upsertTask(context, task)
                TaskScheduler.schedule(context, task)
                showAddDialog = false
                selectedTab = 1
                Toast.makeText(context, "تمت جدولة المهمة الساعة ${task.formattedTime()}", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun SmartAgentScreen(
    onScheduleCommand: (String) -> Unit,
    onOpenPermissions: () -> Unit
) {
    val context = LocalContext.current
    var commandText by remember { mutableStateOf("") }
    val logs by AgentLog.logs.collectAsState()
    val isBusy by AgentLog.isBusy.collectAsState()
    val serviceConnected by AutomationAccessibilityService.isRunning.collectAsState()
    val aiConfig = AiSettings.load(context)

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim()
            if (!spoken.isNullOrBlank()) {
                commandText = spoken
                Toast.makeText(context, "تم التقاط الأمر الصوتي", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchVoiceInput() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-JO")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث بالأمر المطلوب (مثال: ارسل موقعي المباشر لأحمد على واتساب)")
            }
            voiceLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "التعرف الصوتي غير متاح على الجهاز", Toast.LENGTH_SHORT).show()
        }
    }

    val examples = listOf(
        "ارسل الموقع المباشر لأحمد على واتساب",
        "ارسل رسالة لرقم 0791234567 على واتساب: وصلت الآن",
        "افتح يوتيوب وابحث عن أخبار الأردن",
        "افتح الإعدادات واضغط على الواي فاي",
        "افتح محادثة العائلة على واتساب"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!serviceConnected) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF7ED)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = WarningOrange)
                    Text(
                        text = "خدمة إمكانية الوصول غير مفعّلة بعد.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenPermissions) { Text("تفعيل") }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "اكتب أو تكلّم بأي مهمة على الجهاز",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                text = if (aiConfig.isAiReady()) "هجين + AI" else "محلي ذكي",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }

                OutlinedTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    label = { Text("مثال: ارسل موقعي المباشر لـ محمد على واتساب") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(onClick = { launchVoiceInput() }) {
                            Icon(
                                Icons.Default.Mic,
                                contentDescription = "أمر صوتي",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (commandText.isBlank()) {
                                Toast.makeText(context, "اكتب أو قل الأمر أولاً", Toast.LENGTH_SHORT).show()
                            } else {
                                AgentExecutor.runCommand(context, commandText.trim())
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("نفّذ الآن")
                    }

                    OutlinedButton(
                        onClick = {
                            if (commandText.isBlank()) {
                                Toast.makeText(context, "اكتب أو قل الأمر أولاً", Toast.LENGTH_SHORT).show()
                            } else {
                                onScheduleCommand(commandText.trim())
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("جدولته")
                    }
                }
            }
        }

        Text(
            text = "أمثلة سريعة (اضغط للتعبئة):",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            examples.forEach { sample ->
                SuggestionChip(
                    onClick = { commandText = sample },
                    label = { Text(sample, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "سجل التنفيذ المباشر",
                        color = Color(0xFF38BDF8),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { AgentLog.clear() }) {
                        Text("مسح", color = Color(0xFF94A3B8), style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (logs.isEmpty()) {
                    Text(
                        text = "سيظهر هنا كل ما يفعله الوكيل خطوة بخطوة (فتح التطبيق، البحث، الضغط، أو سبب أي توقف).",
                        color = Color(0xFF94A3B8),
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    logs.takeLast(16).forEach { line ->
                        Text(
                            text = line,
                            color = Color(0xFFE2E8F0),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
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
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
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
                text = "اضغط + لإضافة مهمة ذكية مجدولة لأي شخص أو رقم أو تطبيق على الجهاز.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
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
                            text = "التفاصيل: ${task.targetText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (task.messageText.isNotBlank()) {
                        Text(
                            text = "الرسالة: ${task.messageText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                Switch(checked = task.enabled, onCheckedChange = onToggle)
            }
            Spacer(modifier = Modifier.height(6.dp))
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
    initialCommand: String = "",
    onDismiss: () -> Unit,
    onSave: (ScheduledTask) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(if (initialCommand.isNotBlank()) initialCommand.take(28) else "") }
    var actionType by remember { mutableStateOf(TaskActionType.SMART_COMMAND) }
    var packageName by remember { mutableStateOf("com.whatsapp") }
    var targetText by remember { mutableStateOf(initialCommand) }
    var messageText by remember { mutableStateOf("") }
    var hour by remember { mutableIntStateOf(9) }
    var minute by remember { mutableIntStateOf(0) }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
            if (!spoken.isNullOrBlank()) {
                targetText = spoken
                if (title.isBlank()) title = spoken.take(28)
            }
        }
    }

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
                    label = { Text("اسم المهمة (اختياري)") },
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
                                if (type == TaskActionType.WHATSAPP_LIVE_LOCATION || type == TaskActionType.WHATSAPP_MESSAGE) {
                                    packageName = "com.whatsapp"
                                }
                            }
                        )
                        Text(text = type.labelAr, style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (actionType == TaskActionType.OPEN_APP || actionType == TaskActionType.CLICK_TEXT) {
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it },
                        label = { Text("اسم التطبيق أو الحزمة (Package)") },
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
                                when (actionType) {
                                    TaskActionType.SMART_COMMAND -> "الأمر الحر (مثال: ارسل موقعي لأحمد على واتساب)"
                                    TaskActionType.WHATSAPP_LIVE_LOCATION,
                                    TaskActionType.WHATSAPP_MESSAGE -> "اسم الشخص / الجروب / الرقم (079...)"
                                    else -> "النص المراد النقر عليه"
                                }
                            )
                        },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            if (actionType == TaskActionType.SMART_COMMAND) {
                                IconButton(onClick = {
                                    runCatching {
                                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-JO")
                                        }
                                        voiceLauncher.launch(intent)
                                    }
                                }) {
                                    Icon(Icons.Default.Mic, contentDescription = "صوت")
                                }
                            }
                        }
                    )
                }

                if (actionType == TaskActionType.WHATSAPP_MESSAGE) {
                    OutlinedTextField(
                        value = messageText,
                        onValueChange = { messageText = it },
                        label = { Text("نص الرسالة") },
                        maxLines = 3,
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
                    val safeTitle = title.ifBlank {
                        targetText.take(28).ifBlank { actionType.labelAr }
                    }
                    onSave(
                        ScheduledTask(
                            title = safeTitle,
                            packageName = packageName.trim(),
                            hour = hour,
                            minute = minute,
                            enabled = true,
                            actionType = actionType,
                            targetText = targetText.trim(),
                            messageText = messageText.trim()
                        )
                    )
                }
            ) {
                Text("حفظ وجدولة")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun AiSettingsScreen() {
    val context = LocalContext.current
    val initial = remember { AiSettings.load(context) }

    var aiEnabled by remember { mutableStateOf(initial.aiEnabled) }
    var provider by remember { mutableStateOf(initial.provider) }
    var apiKey by remember { mutableStateOf(initial.apiKey) }
    var modelName by remember { mutableStateOf(initial.modelName) }
    var baseUrl by remember { mutableStateOf(initial.customBaseUrl) }
    var countryCode by remember { mutableStateOf(initial.defaultCountryCode) }
    var liveMinutes by remember { mutableIntStateOf(initial.liveLocationMinutes) }
    var showKey by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Device-specific recommendation card for Galaxy S26 Ultra
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFEEF2FF)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "أنسب النماذج لجهاز Galaxy S26 Ultra",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E3A8A)
                )
                Text(
                    text = "• محلياً على الجهاز: يدعم S26 Ultra (Snapdragon 8 Elite Gen 5 و 12/16GB RAM) كلاً من Gemini Nano 4 المدمج و Gemma 4 E2B (2.58GB، سرعة ممتازة على GPU).\n• سحابياً (الأدق للتحكم المتعدد بالتطبيقات): gemini-3.5-flash-lite (الأسرع والأوفر) أو gemini-3.8-flash (للمهام المعقدة).",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF1E293B)
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("تفعيل الذكاء الاصطناعي السحابي (AI Brain)", fontWeight = FontWeight.Bold)
                        Text(
                            text = "عند إيقافه يعمل المحرك المحلي الذكي مجاناً بدون إنترنت.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = aiEnabled, onCheckedChange = { aiEnabled = it })
                }

                HorizontalDivider()

                Text("المزوّد:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiProvider.entries.forEach { p ->
                        FilterChip(
                            selected = provider == p,
                            onClick = {
                                provider = p
                                if (p == AiProvider.GEMINI && !modelName.startsWith("gemini")) {
                                    modelName = AiConfig.DEFAULT_GEMINI_MODEL
                                }
                            },
                            label = { Text(p.labelAr) }
                        )
                    }
                }

                if (provider == AiProvider.GEMINI) {
                    Text("اختر نموذج Gemini:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            AiConfig.DEFAULT_GEMINI_MODEL to "Flash-Lite (سريع)",
                            AiConfig.RECOMMENDED_SMART_MODEL to "3.8 Flash (أذكى)",
                            "gemini-2.5-flash-lite" to "2.5 Flash-Lite"
                        ).forEach { (id, label) ->
                            FilterChip(
                                selected = modelName == id,
                                onClick = { modelName = id },
                                label = { Text(label) }
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Base URL (OpenAI / Ollama / LM Studio)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("اسم النموذج (Model ID)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("مفتاح API (اختياري — يُحفظ محلياً فقط)") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = countryCode,
                        onValueChange = { countryCode = it.filter { c -> c.isDigit() } },
                        label = { Text("مفتاح الدولة") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("مدة مشاركة الموقع المباشر الافتراضية:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15 to "15 دقيقة", 60 to "1 ساعة", 480 to "8 ساعات").forEach { (mins, label) ->
                        FilterChip(
                            selected = liveMinutes == mins,
                            onClick = { liveMinutes = mins },
                            label = { Text(label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            AiSettings.save(
                                context,
                                AiConfig(
                                    aiEnabled = aiEnabled,
                                    provider = provider,
                                    apiKey = apiKey,
                                    modelName = modelName,
                                    customBaseUrl = baseUrl,
                                    defaultCountryCode = countryCode,
                                    liveLocationMinutes = liveMinutes
                                )
                            )
                            Toast.makeText(context, "تم حفظ الإعدادات الهجينة بنجاح", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("حفظ الإعدادات")
                    }

                    OutlinedButton(
                        enabled = !testing,
                        onClick = {
                            val cfg = AiConfig(
                                aiEnabled = true,
                                provider = provider,
                                apiKey = apiKey,
                                modelName = modelName,
                                customBaseUrl = baseUrl,
                                defaultCountryCode = countryCode,
                                liveLocationMinutes = liveMinutes
                            )
                            testing = true
                            testStatus = "جاري اختبار الاتصال..."
                            thread {
                                val (_, msg) = AiAgentClient.testConnection(cfg)
                                Handler(Looper.getMainLooper()).post {
                                    testStatus = msg
                                    testing = false
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("اختبار الاتصال")
                    }
                }

                if (testStatus.isNotBlank()) {
                    Text(
                        text = testStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testStatus.contains("بنجاح")) SuccessGreen else MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionsDashboardScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var accessibilityGranted by remember { mutableStateOf(PermissionUtils.isAccessibilityEnabled(context)) }
    var batteryGranted by remember { mutableStateOf(PermissionUtils.isIgnoringBatteryOptimizations(context)) }
    var alarmGranted by remember { mutableStateOf(PermissionUtils.canScheduleExactAlarms(context)) }
    var overlayGranted by remember { mutableStateOf(PermissionUtils.canDrawOverlays(context)) }
    var micGranted by remember { mutableStateOf(PermissionUtils.hasMicrophonePermission(context)) }

    val serviceConnected by AutomationAccessibilityService.isRunning.collectAsState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
    }

    fun refreshPermissions() {
        accessibilityGranted = PermissionUtils.isAccessibilityEnabled(context)
        batteryGranted = PermissionUtils.isIgnoringBatteryOptimizations(context)
        alarmGranted = PermissionUtils.canScheduleExactAlarms(context)
        overlayGranted = PermissionUtils.canDrawOverlays(context)
        micGranted = PermissionUtils.hasMicrophonePermission(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val allReady = (accessibilityGranted || serviceConnected) && batteryGranted && alarmGranted && overlayGranted

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "إعداد الصلاحيات",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "فعّل الصلاحيات ليتمكن التطبيق من التحكم الكامل بالجهاز وتنفيذ الأوامر الصوتية والمجدولة.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        PermissionCard(
            title = "خدمة إمكانية الوصول (Accessibility)",
            description = "ضرورية لقراءة الشاشة والنقر والكتابة داخل أي تطبيق على الجهاز.",
            isGranted = accessibilityGranted || serviceConnected,
            onEnableClick = { PermissionUtils.openAccessibilitySettings(context) }
        )

        if (!(accessibilityGranted || serviceConnected)) {
            OutlinedButton(
                onClick = { PermissionUtils.openAppDetailsSettings(context) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("سامسونج/أندرويد 13+: فتح إعدادات التطبيق (Allow restricted settings)")
            }
        }

        PermissionCard(
            title = "استثناء من تحسين البطارية",
            description = "يمنع النظام من إيقاف التطبيق في الخلفية.",
            isGranted = batteryGranted,
            onEnableClick = { PermissionUtils.openBatteryOptimizationSettings(context) }
        )

        PermissionCard(
            title = "المنبهات الدقيقة (Exact Alarms)",
            description = "لتشغيل المهام المجدولة في الوقت المحدد بالضبط.",
            isGranted = alarmGranted,
            onEnableClick = { PermissionUtils.openExactAlarmSettings(context) }
        )

        PermissionCard(
            title = "الظهور فوق التطبيقات الأخرى",
            description = "يساعد في إطلاق التطبيقات والتنفيذ السلس.",
            isGranted = overlayGranted,
            onEnableClick = { PermissionUtils.openOverlaySettings(context) }
        )

        PermissionCard(
            title = "الميكروفون (الأوامر الصوتية)",
            description = "يتيح لك نطق المهمة بدلاً من كتابتها.",
            isGranted = micGranted,
            onEnableClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        )

        Button(
            onClick = {
                val svc = AutomationAccessibilityService.instance
                if (svc != null) {
                    val elements = svc.dumpScreenElements(12)
                    AgentLog.add("فحص الشاشة الحالية: ${svc.currentPackageName()} (${elements.size} عناصر)")
                    Toast.makeText(context, "الخدمة تقرأ الشاشة بنجاح (${elements.size} عنصر)", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "فعّل خدمة إمكانية الوصول أولاً", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = accessibilityGranted || serviceConnected
        ) {
            Text("اختبار قراءة الشاشة")
        }

        if (allReady) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "جميع الصلاحيات الأساسية مفعّلة! الوكيل جاهز للعمل على كامل الجهاز.",
                    modifier = Modifier.padding(14.dp),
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
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isGranted) SuccessGreen else WarningOrange,
                modifier = Modifier.size(30.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isGranted) {
                Button(onClick = onEnableClick) { Text("تفعيل") }
            }
        }
    }
}
