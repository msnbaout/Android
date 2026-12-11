package com.example.inspectionlab4

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.example.inspectionlab4.trip.GpsProvider
import com.example.inspectionlab4.trip.InspectionTrip
import com.example.inspectionlab4.trip.InspectionTripPoint
import com.example.inspectionlab4.trip.TripRecorder
import com.example.inspectionlab4.trip.TripScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF164BB8))) {
                Surface {
                    InspectionApp(InspectionDatabase.get(applicationContext))
                }
            }
        }
    }
}

// 选中的巡检任务要能跨进程恢复：把四个字段拼成字符串存进 Bundle。
private val TaskSaver = Saver<InspectionTask?, String>(
    save = { task -> task?.let { "${it.id}\u0001${it.deviceName}\u0001${it.location}\u0001${it.status}" } },
    restore = { text ->
        val parts = text.split('\u0001')
        if (parts.size == 4) InspectionTask(parts[0], parts[1], parts[2], parts[3]) else null
    }
)

@Composable
fun InspectionApp(db: InspectionDatabase) {
    val recordDao = db.recordDao()
    val tripDao = db.tripDao()
    var tab by rememberSaveable { mutableStateOf(RootTab.PATROL) }
    var task by rememberSaveable(stateSaver = TaskSaver) { mutableStateOf<InspectionTask?>(null) }
    var detailId by rememberSaveable { mutableStateOf<Long?>(null) }

    val scope = rememberCoroutineScope()
    val controller = remember(scope) { InspectionController(scope) }
    val recorder = remember { TripRecorder() }
    var locationMessage by remember { mutableStateOf("") }
    var recording by rememberSaveable { mutableStateOf(false) }
    var livePoints by remember { mutableStateOf(recorder.points) }
    var gpsJob by remember { mutableStateOf<Job?>(null) }
    var selectedTripId by rememberSaveable { mutableStateOf<Long?>(null) }

    val context = LocalContext.current.applicationContext
    var hasFine by remember { mutableStateOf(GpsProvider.hasPermission(context)) }
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasFine = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || GpsProvider.hasPermission(context)
        if (!hasFine) locationMessage = "需要允许精确位置才能记录轨迹"
    }

    fun stopGps() {
        gpsJob?.cancel()
        gpsJob = null
        recording = false
        livePoints = recorder.points
    }

    fun startGps() {
        if (!hasFine) {
            locationPermission.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
            return
        }
        recorder.clear()
        livePoints = emptyList()
        recording = true
        gpsJob?.cancel()
        gpsJob = scope.launch {
            try {
                GpsProvider.listen(context) { sample ->
                    if (recorder.accept(sample)) livePoints = recorder.points
                    locationMessage = recorder.message
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                hasFine = false
                stopGps()
                locationMessage = "定位权限已失去，请重新授权"
            }
        }
    }

    DisposableEffect(Unit) { onDispose { gpsJob?.cancel() } }

    if (detailId != null) {
        BackHandler { detailId = null }
        InspectionDetailScreen(recordDao, detailId!!, onBack = { detailId = null })
        return
    }
    val currentTask = task
    if (currentTask != null) {
        BackHandler { task = null }
        InspectionForm(
            task = currentTask,
            dao = recordDao,
            onBack = { task = null },
            onSaved = { id ->
                task = null
                tab = RootTab.HISTORY
                detailId = id
            },
        )
        return
    }

    RootScaffold(selected = tab, onSelect = { tab = it }) { selected ->
        when (selected) {
            RootTab.PATROL -> PatrolScreen(
                controller = controller,
                recordDao = recordDao,
                onOpenTask = { task = it },
                onOpenLocalSample = {
                    task = InspectionTask("LOCAL-DEMO", "投影仪", "A203 实验室", "待巡检")
                },
                onOpenHistory = { tab = RootTab.HISTORY },
            )

            RootTab.HISTORY -> InspectionHistoryScreen(recordDao, onOpen = { detailId = it })

            RootTab.TRIP -> {
                val trips by remember(tripDao) { tripDao.observeTrips() }.collectAsState(initial = emptyList())
                val tripId = selectedTripId
                val storedPoints by remember(tripDao, tripId) {
                    if (tripId == null) flowOf(emptyList()) else tripDao.observePoints(tripId)
                }.collectAsState(initial = emptyList())
                TripScreen(
                    hasFineLocation = hasFine,
                    providerName = GpsProvider.name(context),
                    recording = recording,
                    livePoints = livePoints,
                    distanceMeters = recorder.distanceMeters,
                    message = locationMessage,
                    trips = trips,
                    storedPoints = storedPoints,
                    selectedTripId = tripId,
                    onPickTrip = { selectedTripId = it },
                    onBackToLive = { selectedTripId = null },
                    onRequestLocation = {
                        locationPermission.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    },
                    onStart = { startGps() },
                    onStop = { stopGps() },
                    onSave = {
                        val points = recorder.points
                        stopGps()
                        scope.launch {
                            if (points.isEmpty()) {
                                locationMessage = "没有采到有效定位点，本次不保存"
                            } else {
                                val tripId = tripDao.saveTrip(
                                    InspectionTrip(
                                        startedAt = points.first().time,
                                        endedAt = points.last().time,
                                        pointCount = points.size,
                                        distanceMeters = recorder.distanceMeters,
                                    ),
                                    points.mapIndexed { index, p ->
                                        InspectionTripPoint(
                                            sequence = index,
                                            latitude = p.latitude,
                                            longitude = p.longitude,
                                            accuracy = p.accuracy,
                                            recordedAt = p.time,
                                        )
                                    },
                                )
                                selectedTripId = tripId
                                recorder.clear()
                                livePoints = emptyList()
                                locationMessage = "已保存行程 #$tripId"
                            }
                        }
                    },
                    onOpenLocationSettings = {
                        context.startActivity(
                            Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                )
            }
        }
    }
}

@Suppress("unused")
private fun unusedUri(uri: Uri) = uri
