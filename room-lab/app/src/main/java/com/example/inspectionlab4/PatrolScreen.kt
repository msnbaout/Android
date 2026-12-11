package com.example.inspectionlab4

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** 与课件的三栏底部导航一致：设备巡检 / 历史记录 / 当天行程。 */
enum class RootTab(val label: String) {
    PATROL("设备巡检"), HISTORY("历史记录"), TRIP("当天行程")
}

@Composable
fun RootScaffold(selected: RootTab, onSelect: (RootTab) -> Unit, content: @Composable (RootTab) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).safeDrawingPadding()) { content(selected) }
        NavigationBar(Modifier.testTag("bottomBar")) {
            RootTab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = selected == tab,
                    onClick = { onSelect(tab) },
                    icon = {
                        Text(
                            when (tab) {
                                RootTab.PATROL -> "☷"
                                RootTab.HISTORY -> "◷"
                                RootTab.TRIP -> "⌖"
                            }
                        )
                    },
                    label = {
                        Text(
                            tab.label,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                        )
                    },
                    modifier = Modifier.testTag("tab_${tab.name}")
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 巡检页

@Composable
fun PatrolScreen(
    controller: InspectionController,
    recordDao: InspectionRecordDao,
    onOpenTask: (InspectionTask) -> Unit,
    onOpenLocalSample: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val inspectorName by remember(context) { InspectorNameStore.observe(context) }
        .collectAsState(initial = "")
    val recordedIds by remember(recordDao) { recordDao.observeRecordedTaskIds() }
        .collectAsState(initial = emptyList())
    val state = controller.state
    val loading = state.phase == LoadPhase.LOADING

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("设备巡检", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = controller.room,
            onValueChange = { controller.editRoom(it) },
            label = { Text("教室（例如 A203、A204）") },
            singleLine = true,
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().testTag("roomInput")
        )
        Button(
            onClick = { controller.load() },
            enabled = !loading && controller.room.isNotBlank(),
            modifier = Modifier.fillMaxWidth().testTag("loadDevices")
        ) { Text("查询设备") }
        TextButton(onClick = onOpenLocalSample, modifier = Modifier.testTag("openLocalSample")) {
            Text("打开本地示例设备")
        }
        InspectorSettingsCard()
        if (inspectorName.isNotBlank()) {
            Text("当前巡检员：$inspectorName", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("patrolInspector"))
        }
        when (state.phase) {
            LoadPhase.INITIAL -> Text(
                state.message.ifBlank { "输入教室后查询巡检任务。" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("patrolInitial")
            )
            LoadPhase.LOADING -> {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("patrolLoading"))
                OutlinedButton(onClick = { controller.cancel() }, modifier = Modifier.testTag("cancelQuery")) {
                    Text("取消查询")
                }
            }
            LoadPhase.EMPTY -> Text("${controller.room} 暂无巡检任务", modifier = Modifier.testTag("patrolEmpty"))
            LoadPhase.ERROR -> {
                Text("查询失败：${state.message}", color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("patrolError"))
                OutlinedButton(onClick = { controller.load(retry = true) }, modifier = Modifier.testTag("retryQuery")) {
                    Text("重新查询")
                }
            }
            LoadPhase.SUCCESS -> {
                val recorded = recordedIds.toSet()
                val done = state.tasks.count { it.id in recorded || it.status == "已完成" }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${controller.room} · 共${state.tasks.size}项 · 待巡检${state.tasks.size - done} · 已完成$done",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f).testTag("summary")
                    )
                    TextButton(onClick = onOpenHistory, modifier = Modifier.testTag("openHistory")) {
                        Text("历史记录")
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.tasks.forEach { task ->
                        TaskCard(task, task.id in recorded) { onOpenTask(task) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskCard(task: InspectionTask, localDone: Boolean, onClick: () -> Unit) {
    val status = if (localDone) "已完成" else task.status
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("task_${task.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(task.deviceName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(status, style = MaterialTheme.typography.labelLarge,
                    color = if (status == "已完成") MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${task.id} · ${task.location}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------- 巡检员设置

@Composable
fun InspectorSettingsCard() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val saved by remember(context) { InspectorNameStore.observe(context) }.collectAsState(initial = "")
    var input by remember { mutableStateOf("") }
    LaunchedEffect(saved) { if (input.isBlank()) input = saved }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("巡检员", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(input, { input = it }, label = { Text("输入巡检员姓名") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("inspectorInput"))
        Button(enabled = input.isNotBlank(),
            onClick = { scope.launch { InspectorNameStore.save(context, input.trim()) } },
            modifier = Modifier.testTag("saveInspector")) { Text("保存巡检员") }
        Text("已保存：${saved.ifBlank { "（未设置）" }}", style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("savedInspector"))
    }
}

// ---------------------------------------------------------------- 照片缩略图

@Composable
fun StoredPhoto(name: String, modifier: Modifier = Modifier, description: String = "现场照片") {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, name) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            InspectionPhotos.decode(context, name, 640)
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) {
            Image(image, description, Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        } else {
            Text("照片", style = MaterialTheme.typography.labelSmall)
        }
    }
}
