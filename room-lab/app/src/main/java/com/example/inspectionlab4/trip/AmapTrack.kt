package com.example.inspectionlab4.trip

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 未接入高德时的默认实现：轨迹只用自绘的轨迹示意显示。
 * 接入高德地图的步骤见 README（替换本文件为 app/amap-sample/AmapTrack.amap.kt）。
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun AmapTrack(points: List<InspectionTripPoint>, modifier: Modifier = Modifier) = Unit
