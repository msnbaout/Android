package com.example.inspectionlab4.trip

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.CoordinateConverter
import com.amap.api.maps.TextureMapView
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.PolylineOptions

/**
 * 高德底图 + 轨迹（接入示意，需按 README 的四个步骤启用）。
 * Room 里保存的是 WGS-84 原始坐标，交给高德前用 CoordinateConverter 转成 GCJ-02。
 */
@Composable
fun AmapTrack(points: List<InspectionTripPoint>, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context -> TextureMapView(context).apply { onCreate(null) } },
        update = { view ->
            val map = view.map
            val converted = points.map {
                CoordinateConverter(view.context)
                    .from(CoordinateConverter.CoordType.GPS)
                    .coord(LatLng(it.latitude, it.longitude))
                    .convert()
            }
            map.clear()
            if (converted.size >= 2) {
                map.addPolyline(PolylineOptions().addAll(converted).width(12f).color(0xFF164BB8.toInt()))
            }
            converted.firstOrNull()?.let { map.addMarker(MarkerOptions().position(it).title("起点")) }
            converted.lastOrNull()?.let { map.addMarker(MarkerOptions().position(it).title("当前位置")) }
            when {
                converted.size >= 2 -> {
                    val builder = LatLngBounds.Builder()
                    converted.forEach(builder::include)
                    map.moveCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 80))
                }
                converted.isNotEmpty() -> map.moveCamera(CameraUpdateFactory.newLatLngZoom(converted.last(), 17f))
            }
        },
        onReset = { it.onResume() },
        onRelease = { it.onDestroy() },
    )
}
