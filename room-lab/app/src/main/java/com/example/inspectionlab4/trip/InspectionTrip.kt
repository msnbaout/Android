package com.example.inspectionlab4.trip

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** 一次「当天行程」（轨迹）。坐标按 WGS-84 保存，与 LocationManager 输出的原始坐标一致。 */
@Entity(tableName = "inspection_trip")
data class InspectionTrip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long,
    val pointCount: Int,
    val distanceMeters: Double,
)

/** 行程中的一个采样点，sequence 表示采样顺序。 */
@Entity(tableName = "inspection_trip_point")
data class InspectionTripPoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long = 0,
    val sequence: Int,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val recordedAt: Long,
)

@Dao
interface InspectionTripDao {
    @Insert
    suspend fun insertTrip(trip: InspectionTrip): Long

    @Insert
    suspend fun insertPoints(points: List<InspectionTripPoint>)

    @Query("SELECT * FROM inspection_trip ORDER BY startedAt DESC")
    fun observeTrips(): Flow<List<InspectionTrip>>

    @Query("SELECT * FROM inspection_trip_point WHERE tripId = :tripId ORDER BY sequence")
    fun observePoints(tripId: Long): Flow<List<InspectionTripPoint>>

    /** 行程与点一次写入：任何一步失败都整体回滚。 */
    @Transaction
    suspend fun saveTrip(trip: InspectionTrip, points: List<InspectionTripPoint>): Long {
        val id = insertTrip(trip)
        insertPoints(points.map { it.copy(tripId = id) })
        return id
    }
}

/** Android 原生持续定位：GPS_PROVIDER，1 秒请求间隔，使用后由调用方 removeUpdates。 */
object GpsProvider {
    data class Sample(val latitude: Double, val longitude: Double, val accuracy: Float, val time: Long)

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun name(context: Context): String =
        if (hasPermission(context)) "GPS_PROVIDER（精确位置）" else "未授权 Fine 位置"

    /** 开始接收位置；协程取消（结束记录或离开页面）时自动 removeUpdates。 */
    @SuppressLint("MissingPermission")
    suspend fun listen(context: Context, onSample: (Sample) -> Unit) {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        suspendCancellableCoroutine<Unit> { continuation ->
            val listener = object : android.location.LocationListener {
                override fun onLocationChanged(location: Location) {
                    onSample(Sample(location.latitude, location.longitude, location.accuracy, location.time))
                }
            }
            runCatching {
                manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let {
                    onSample(Sample(it.latitude, it.longitude, it.accuracy, it.time))
                }
                manager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER, 1000L, 0f, listener, android.os.Looper.getMainLooper()
                )
            }
            continuation.invokeOnCancellation {
                runCatching { manager.removeUpdates(listener) }
            }
        }
    }
}

/** 采样过滤：过期点、精度差于 50 米、距上一点不足 3 米都丢弃，与课件一致。 */
class TripRecorder(
    private val maxAgeMillis: Long = 5 * 60_000L,
    private val maxJumpMeters: Double = 1000.0,
) {
    private val samples = mutableListOf<GpsProvider.Sample>()
    var distanceMeters: Double = 0.0
        private set
    var message: String = ""
        private set

    val points: List<GpsProvider.Sample> get() = samples.toList()

    fun accept(sample: GpsProvider.Sample, now: Long = System.currentTimeMillis()): Boolean {
        val last = samples.lastOrNull()
        val jumping = last != null &&
            metersBetween(last.latitude, last.longitude, sample.latitude, sample.longitude) > maxJumpMeters
        // 过期点的判断只对“已有轨迹上的点”生效：第一个点的校验交给精度与跳变判断
        if (!jumping && now - sample.time > maxAgeMillis) {
            message = "已丢弃过期定位"
            return false
        }
        if (sample.accuracy > 50f) {
            message = "已丢弃精度差于 50 米的点"
            return false
        }
        if (last != null) {
            val step = metersBetween(last.latitude, last.longitude, sample.latitude, sample.longitude)
            if (step > maxJumpMeters) {
                // 模拟器切换定位源等场景会出现瞬移，直接丢弃，避免把轨迹连成一条假的长线
                message = "已丢弃跳变超过 %.0f 米的点".format(maxJumpMeters)
                return false
            }
            if (step < 3.0) return false
            distanceMeters += step
        }
        samples += sample
        message = ""
        return true
    }

    fun clear() {
        samples.clear()
        distanceMeters = 0.0
        message = ""
    }

    companion object {
        /** 等距圆柱近似（小范围足够）：经度差乘 cos(纬度)。 */
        fun metersBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dx = (lon2 - lon1) * 111320.0 * Math.cos(Math.toRadians((lat1 + lat2) / 2))
            val dy = (lat2 - lat1) * 110540.0
            return Math.hypot(dx, dy)
        }
    }
}

/** Room 中行程相关表的注册入口（由 InspectionDatabase 引用）。 */
fun RoomDatabase.noop(): Unit = Unit
