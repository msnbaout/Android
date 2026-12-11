package com.example.inspectionlab4

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 一次巡检记录：id 是数据库主键；taskId 可重复（同一设备可以巡检多次）。照片字段以换行分隔文件名。 */
@Entity(tableName = "inspection_records")
data class InspectionRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: String,
    val deviceName: String,
    val location: String,
    val inspectorName: String,
    val note: String = "",
    val photoNames: String = "",
    val recordedAt: Long = System.currentTimeMillis(),
)
