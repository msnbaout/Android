package com.example.inspectionlab4

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun Long.formatTime(pattern: String): String =
    SimpleDateFormat(pattern, Locale.SIMPLIFIED_CHINESE).format(Date(this))

internal fun InspectionRecord.photos(): List<String> =
    photoNames.lineSequence().filter(String::isNotBlank).toList()

/** 历史记录页：按天分组，最新在前（DAO 已按 recordedAt DESC, id DESC 排序）。 */
@Composable
fun InspectionHistoryScreen(dao: InspectionRecordDao, onOpen: (Long) -> Unit) {
    val records by remember(dao) { dao.observeAll() }.collectAsState(initial = null)
    LazyColumn(
        Modifier.fillMaxSize().testTag("historyList"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text("历史记录", style = MaterialTheme.typography.headlineMedium) }
        val current = records
        when {
            current == null -> item { Text("正在读取历史记录") }
            current.isEmpty() -> item { Text("暂无巡检记录", modifier = Modifier.testTag("historyEmpty")) }
            else -> current.groupBy { it.recordedAt.formatTime("yyyy年M月d日") }.forEach { (day, entries) ->
                item(key = day) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(day, style = MaterialTheme.typography.titleMedium)
                        AssistChip(onClick = {}, enabled = false, label = { Text("${entries.size} 条") })
                    }
                }
                items(entries, key = { it.id }) { record ->
                    Card(onClick = { onOpen(record.id) }, modifier = Modifier.fillMaxWidth().testTag("history_${record.id}")) {
                        ListItem(
                            headlineContent = { Text(record.deviceName) },
                            supportingContent = {
                                Text(
                                    listOf(record.taskId, record.location,
                                        "${record.photos().size} 张照片",
                                        record.inspectorName.ifBlank { "未设置巡检员" })
                                        .joinToString(" · ")
                                )
                            },
                            trailingContent = { Text("${record.recordedAt.formatTime("HH:mm")}  ›") },
                        )
                    }
                }
            }
        }
    }
}

/** 详情页：按记录 ID 订阅 Room 的 Flow，数据库变化时自动刷新。 */
@Composable
fun InspectionDetailScreen(dao: InspectionRecordDao, id: Long, onBack: () -> Unit) {
    val record by remember(dao, id) { dao.observeById(id) }.collectAsState(initial = null)
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeading("巡检详情", onBack)
        val item = record
        if (item == null) {
            Text("未找到该巡检记录")
        } else {
            Text(item.deviceName, style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.testTag("detailDevice"))
            Text("任务  ${item.taskId}", modifier = Modifier.testTag("detailTask"))
            Text("时间  ${item.recordedAt.formatTime("yyyy年M月d日 HH:mm")}")
            Text("地址  ${item.location}", modifier = Modifier.testTag("detailLocation"))
            if (item.inspectorName.isNotBlank()) {
                Text("巡检员  ${item.inspectorName}", modifier = Modifier.testTag("detailInspector"))
            }
            HorizontalDivider()
            Text("现场照片", style = MaterialTheme.typography.titleMedium)
            if (item.photos().isEmpty()) Text("暂无照片") else PhotoStrip(item.photos())
            Text("备注", style = MaterialTheme.typography.titleMedium)
            Text(item.note.ifBlank { "无备注" }, modifier = Modifier.testTag("detailNote"))
        }
    }
}
