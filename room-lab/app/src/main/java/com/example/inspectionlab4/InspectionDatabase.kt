package com.example.inspectionlab4

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.inspectionlab4.trip.InspectionTrip
import com.example.inspectionlab4.trip.InspectionTripDao
import com.example.inspectionlab4.trip.InspectionTripPoint

@Database(
    entities = [InspectionRecord::class, InspectionTrip::class, InspectionTripPoint::class],
    version = 2,
    exportSchema = false,
)
abstract class InspectionDatabase : RoomDatabase() {
    abstract fun recordDao(): InspectionRecordDao
    abstract fun tripDao(): InspectionTripDao

    companion object {
        private var instance: InspectionDatabase? = null

        @Synchronized
        fun get(context: Context): InspectionDatabase =
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                InspectionDatabase::class.java,
                "inspection.db",
            )
                // 实验七数据库只有记录表；v2 增加了行程两张表，重建即可（课程演示数据可重新采集）
                .fallbackToDestructiveMigration()
                .build()
                .also { instance = it }
    }
}
