package com.example.autotasker

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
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
                        PermissionsDashboardScreen()
                    }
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

    val serviceConnected by AutomationAccessibilityService.isRunning.collectAsState()

    fun refreshPermissions() {
        accessibilityGranted = PermissionUtils.isAccessibilityEnabled(context)
        batteryGranted = PermissionUtils.isIgnoringBatteryOptimizations(context)
        alarmGranted = PermissionUtils.canScheduleExactAlarms(context)
        overlayGranted = PermissionUtils.canDrawOverlays(context)
    }

    // Refresh permission states whenever user returns from Settings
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
            text = "إعداد AutoTasker",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "قم بتفعيل الصلاحيات التالية ليتمكن التطبيق من فتح التطبيقات الأخرى وتنفيذ المهام المجدولة نيابةً عنك.",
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
                    text = "جميع الصلاحيات مفعّلة! التطبيق جاهز للخطوة التالية (جدولة المهام ومحرك التنفيذ).",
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
