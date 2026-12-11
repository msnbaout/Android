package com.example.inspectionlab4.trip

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 当天行程页：开始/结束连续定位、查看实时轨迹与距离、保存后回看历史行程。
 * 坐标来自 LocationManager 的 GPS_PROVIDER（WGS-84），按经纬度等比缩绘为轨迹示意。
 */
@Composable
fun TripScreen(
    hasFineLocation: Boolean,
    providerName: String,
    recording: Boolean,
    livePoints: List<GpsProvider.Sample>,
    distanceMeters: Double,
    message: String,
    trips: List<InspectionTrip>,
    storedPoints: List<InspectionTripPoint>,
    selectedTripId: Long?,
    onPickTrip: (Long?) -> Unit,
    onBackToLive: () -> Unit,
    onRequestLocation: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onSave: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    val viewing = selectedTripId != null
    val amapAvailable = AmapAvailability.enabled()
    var useMap by remember { mutableStateOf(false) }
    val points: List<InspectionTripPoint> = if (viewing) {
        storedPoints
    } else {
        livePoints.mapIndexed { index, s ->
            InspectionTripPoint(sequence = index, latitude = s.latitude, longitude = s.longitude,
                accuracy = s.accuracy, recordedAt = s.time)
        }
    }
    val shownDistance = if (viewing) {
        trips.firstOrNull { it.id == selectedTripId }?.distanceMeters ?: 0.0
    } else {
        distanceMeters
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("当天行程", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("记录巡检路线，并回看保存在本机的行程", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            if (amapAvailable) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !useMap, onClick = { useMap = false },
                        label = { Text("轨迹示意") }, modifier = Modifier.testTag("viewSketch"))
                    FilterChip(selected = useMap, onClick = { useMap = true },
                        label = { Text("高德底图") }, modifier = Modifier.testTag("viewMap"))
                }
            } else {
                Text("轨迹示意", style = MaterialTheme.typography.titleMedium)
            }
            if (viewing) {
                TextButton(onClick = onBackToLive, modifier = Modifier.testTag("backToLive")) {
                    Text("返回实时轨迹")
                }
            } else {
                Text(providerName, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Card(Modifier.fillMaxWidth().height(300.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            if (points.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (viewing) "这条行程没有采集到有效点" else "开始记录后显示路线",
                        modifier = Modifier.testTag("tripEmpty"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (amapAvailable && useMap) {
                AmapTrack(points, Modifier.fillMaxSize().testTag("tripMap"))
            } else {
                TripSketch(points, Modifier.fillMaxSize().testTag("tripSketch"), fit = viewing)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricCard("轨迹点", "${points.size} 个", Modifier.weight(1f))
            MetricCard("距离", "%.0f 米".format(shownDistance), Modifier.weight(1f))
            MetricCard("状态", when {
                viewing -> "回看"
                recording -> "记录中"
                else -> "待开始"
            }, Modifier.weight(1f))
        }

        if (!hasFineLocation) {
            Text("当前没有精确位置授权，无法采样 GPS 点。",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("tripPermission"))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onRequestLocation, modifier = Modifier.testTag("requestLocation")) {
                    Text("授予定位权限")
                }
                OutlinedButton(onClick = onOpenLocationSettings, modifier = Modifier.testTag("openLocationSettings")) {
                    Text("打开定位设置")
                }
            }
        }

        if (!viewing) {
            if (recording) {
                Button(onClick = onStop, modifier = Modifier.fillMaxWidth().testTag("stopTrack")) {
                    Text("结束记录")
                }
            } else {
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth().testTag("startTrack")) {
                    Text("开始记录")
                }
            }
            Button(
                onClick = onSave,
                enabled = livePoints.isNotEmpty() && !recording,
                modifier = Modifier.fillMaxWidth().testTag("saveTrack")
            ) { Text("结束并保存") }
        }

        if (message.isNotBlank()) {
            Text(message, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("tripMessage"))
        }

        HorizontalDivider()
        Text("行程记录（${trips.size} 条）", style = MaterialTheme.typography.titleMedium)
        if (trips.isEmpty()) {
            Text("还没有已保存的行程", modifier = Modifier.testTag("tripListEmpty"),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            trips.forEach { trip ->
                val selected = trip.id == selectedTripId
                Card(
                    onClick = { onPickTrip(trip.id) },
                    modifier = Modifier.fillMaxWidth().testTag("trip_${trip.id}"),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("行程 #${trip.id} · ${trip.pointCount} 个点 · %.0f 米".format(trip.distanceMeters),
                            style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${formatClock(trip.startedAt)} — ${formatClock(trip.endedAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Text(
            "坐标来源：Android LocationManager 的 GPS_PROVIDER（WGS-84）。若改接高德/百度地图，显示前需要先转成 GCJ-02/BD-09。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

private fun formatClock(millis: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(Date(millis))
