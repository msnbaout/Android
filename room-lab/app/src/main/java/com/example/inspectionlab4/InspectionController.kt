package com.example.inspectionlab4

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID

/** 设备查询的控制器：教室输入、加载、取消、成功/空数据/失败四种状态。 */
class InspectionController(private val scope: CoroutineScope) {
    var state by mutableStateOf(InspectionUiState())
        private set
    var room by mutableStateOf("A203")
        private set
    var scenario by mutableStateOf(DemoScenario.NORMAL)
        private set
    private var job: Job? = null
    private var requestKey = ""

    /** 教室输入框直接编辑；改动后回到初始状态，避免旧列表和新的教室不一致。 */
    fun editRoom(value: String) {
        if (state.phase == LoadPhase.LOADING) return
        room = value.trim().uppercase()
        if (state.phase != LoadPhase.INITIAL) state = InspectionUiState()
    }

    fun selectRoom(value: String) {
        if (state.phase == LoadPhase.LOADING) return
        room = value
        state = InspectionUiState()
    }

    fun selectScenario(value: DemoScenario) {
        if (state.phase == LoadPhase.LOADING) return
        scenario = value
        state = InspectionUiState()
    }

    fun load(retry: Boolean = false) {
        if (state.phase == LoadPhase.LOADING) return
        if (!retry) requestKey = UUID.randomUUID().toString()
        state = InspectionUiState(LoadPhase.LOADING)
        job = scope.launch {
            try {
                val tasks = loadInspectionTasks(room, scenario, requestKey)
                state = InspectionUiState(
                    if (tasks.isEmpty()) LoadPhase.EMPTY else LoadPhase.SUCCESS, tasks
                )
                Log.i("InspectionLab", "APPLY_RESULT $room ${tasks.size}")
            } catch (e: CancellationException) {
                Log.i("InspectionLab", "REQUEST_CANCELLED $room")
                throw e
            } catch (e: Exception) {
                state = InspectionUiState(
                    LoadPhase.ERROR, message = e.message ?: e.javaClass.simpleName
                )
            }
        }
    }

    fun cancel() {
        job?.cancel()
        state = InspectionUiState(message = "请求已取消，可以重新加载")
    }
}
