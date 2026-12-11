package com.example.inspectionlab4.trip

/**
 * 是否把高德底图编进来：由 app/build.gradle.kts 按 local.properties 中的 AMAP_API_KEY 生成
 * BuildConfig.HAS_AMAP（未配置时为 false），此时只能使用轨迹示意。
 */
object AmapAvailability {
    /** 有 Key 编译进来的版本才返回 true；否则只有“轨迹示意”。 */
    fun enabled(): Boolean = try {
        val field = Class.forName("com.example.inspectionlab4.BuildConfig").getField("HAS_AMAP")
        field.getBoolean(null)
    } catch (_: Throwable) {
        false
    }
}
