package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.model.AppNotification
import com.example.model.HrSample
import com.example.model.LapSplit
import com.example.model.LocalTrainingPlan
import com.example.model.MobileTabId
import com.example.model.NotificationCategory
import com.example.model.NotificationSeverity
import com.example.model.PlannedWeek
import com.example.model.RunnerRace
import com.example.model.RunnerRun
import com.example.model.RunnerShoe
import com.example.model.TrackPoint
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "runs")
data class RunEntity(
    @PrimaryKey val id: String,
    val km: Double,
    val timeStr: String,
    val sec: Int,
    val paceSec: Int,
    val date: String,
    val type: String,
    val shoeId: String,
    val title: String?,
    val rpe: Int?,
    val notes: String?,
    val avgHr: Int?,
    val maxHr: Int?,
    val elevGainM: Int?,
    val avgCadence: Int?,
    val calories: Int?,
    val source: String?,
    val importHash: String?,
    val splits: List<LapSplit>?,
    val trackPoints: List<TrackPoint>?,
    val hrSamples: List<HrSample>?
)

@Entity(tableName = "shoes")
data class ShoeEntity(
    @PrimaryKey val id: String,
    val name: String,
    val surface: String,
    val initialKm: Double,
    val maxKm: Int,
    val retired: Boolean
)

@Entity(tableName = "races")
data class RaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val date: String,
    val distKm: Double,
    val type: String,
    val paid: Boolean,
    val target: String
)

@Entity(tableName = "training_plans")
data class TrainingPlanEntity(
    @PrimaryKey val id: String,
    val createdAt: String,
    val startDate: String?,
    val goalType: String?,
    val surface: String,
    val distanceKm: Double,
    val distanceLabel: String,
    val weeksCount: Int,
    val daysPerWeek: Int,
    val targetTimeStr: String,
    val targetPaceLabel: String,
    val targetElevationM: Int?,
    val assessmentSummary: String,
    val gearAdvice: String,
    val weeks: List<PlannedWeek>
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val category: String,
    val title: String,
    val message: String,
    val createdAt: String,
    val read: Boolean,
    val severity: String,
    val targetTab: String?
)

class MeteoTypeConverters {
    private val moshi = BackupManager.moshi
    private val splitsType = Types.newParameterizedType(List::class.java, LapSplit::class.java)
    private val trackType = Types.newParameterizedType(List::class.java, TrackPoint::class.java)
    private val hrType = Types.newParameterizedType(List::class.java, HrSample::class.java)
    private val weeksType = Types.newParameterizedType(List::class.java, PlannedWeek::class.java)

    private val splitsAdapter = moshi.adapter<List<LapSplit>>(splitsType)
    private val trackAdapter = moshi.adapter<List<TrackPoint>>(trackType)
    private val hrAdapter = moshi.adapter<List<HrSample>>(hrType)
    private val weeksAdapter = moshi.adapter<List<PlannedWeek>>(weeksType)

    @TypeConverter
    fun fromSplits(list: List<LapSplit>?): String? = list?.let { splitsAdapter.toJson(it) }

    @TypeConverter
    fun toSplits(json: String?): List<LapSplit>? =
        json?.takeIf { it.isNotBlank() }?.let { runCatching { splitsAdapter.fromJson(it) }.getOrNull() }

    @TypeConverter
    fun fromTrackPoints(list: List<TrackPoint>?): String? = list?.let { trackAdapter.toJson(it) }

    @TypeConverter
    fun toTrackPoints(json: String?): List<TrackPoint>? =
        json?.takeIf { it.isNotBlank() }?.let { runCatching { trackAdapter.fromJson(it) }.getOrNull() }

    @TypeConverter
    fun fromHrSamples(list: List<HrSample>?): String? = list?.let { hrAdapter.toJson(it) }

    @TypeConverter
    fun toHrSamples(json: String?): List<HrSample>? =
        json?.takeIf { it.isNotBlank() }?.let { runCatching { hrAdapter.fromJson(it) }.getOrNull() }

    @TypeConverter
    fun fromWeeks(list: List<PlannedWeek>?): String = weeksAdapter.toJson(list.orEmpty())

    @TypeConverter
    fun toWeeks(json: String?): List<PlannedWeek> =
        json?.takeIf { it.isNotBlank() }?.let { runCatching { weeksAdapter.fromJson(it) }.getOrNull() }.orEmpty()
}

@Dao
interface RunDao {
    @Query("SELECT * FROM runs ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<RunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(run: RunEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(runs: List<RunEntity>)

    @Query("DELETE FROM runs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM runs")
    suspend fun clearAll()
}

@Dao
interface ShoeDao {
    @Query("SELECT * FROM shoes ORDER BY retired ASC, id ASC")
    fun observeAll(): Flow<List<ShoeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(shoe: ShoeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(shoes: List<ShoeEntity>)

    @Query("DELETE FROM shoes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM shoes")
    suspend fun clearAll()
}

@Dao
interface RaceDao {
    @Query("SELECT * FROM races ORDER BY date ASC")
    fun observeAll(): Flow<List<RaceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(race: RaceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(races: List<RaceEntity>)

    @Query("DELETE FROM races WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM races")
    suspend fun clearAll()
}

@Dao
interface TrainingPlanDao {
    @Query("SELECT * FROM training_plans ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TrainingPlanEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(plan: TrainingPlanEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(plans: List<TrainingPlanEntity>)

    @Query("DELETE FROM training_plans WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM training_plans")
    suspend fun clearAll()
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY createdAt DESC LIMIT 40")
    fun observeAll(): Flow<List<NotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(notification: NotificationEntity)

    @Query("UPDATE notifications SET read = 1 WHERE id = :id")
    suspend fun markRead(id: String)

    @Query("UPDATE notifications SET read = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM notifications WHERE title = :title AND message = :message")
    suspend fun deleteByTitleAndMessage(title: String, message: String)

    @Query("DELETE FROM notifications")
    suspend fun clearAll()
}

@Database(
    entities = [
        RunEntity::class,
        ShoeEntity::class,
        RaceEntity::class,
        TrainingPlanEntity::class,
        NotificationEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(MeteoTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun runDao(): RunDao
    abstract fun shoeDao(): ShoeDao
    abstract fun raceDao(): RaceDao
    abstract fun trainingPlanDao(): TrainingPlanDao
    abstract fun notificationDao(): NotificationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "meteorun_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

private fun RunEntity.toDomain() = RunnerRun(
    id = id, km = km, timeStr = timeStr, sec = sec, paceSec = paceSec,
    date = date, type = type, shoeId = shoeId, title = title, rpe = rpe,
    notes = notes, avgHr = avgHr, maxHr = maxHr, elevGainM = elevGainM,
    avgCadence = avgCadence, calories = calories, source = source,
    importHash = importHash, splits = splits, trackPoints = trackPoints, hrSamples = hrSamples
)

private fun RunnerRun.toEntity() = RunEntity(
    id = id, km = km, timeStr = timeStr, sec = sec, paceSec = paceSec,
    date = date, type = type, shoeId = shoeId, title = title, rpe = rpe,
    notes = notes, avgHr = avgHr, maxHr = maxHr, elevGainM = elevGainM,
    avgCadence = avgCadence, calories = calories, source = source,
    importHash = importHash, splits = splits, trackPoints = trackPoints, hrSamples = hrSamples
)

private fun ShoeEntity.toDomain() = RunnerShoe(
    id = id, name = name, surface = surface, initialKm = initialKm, maxKm = maxKm, retired = retired
)

private fun RunnerShoe.toEntity() = ShoeEntity(
    id = id, name = name, surface = surface, initialKm = initialKm, maxKm = maxKm, retired = retired
)

private fun RaceEntity.toDomain() = RunnerRace(
    id = id, name = name, date = date, distKm = distKm, type = type, paid = paid, target = target
)

private fun RunnerRace.toEntity() = RaceEntity(
    id = id, name = name, date = date, distKm = distKm, type = type, paid = paid, target = target
)

private fun TrainingPlanEntity.toDomain() = LocalTrainingPlan(
    id = id, createdAt = createdAt, startDate = startDate, goalType = goalType,
    surface = surface, distanceKm = distanceKm, distanceLabel = distanceLabel,
    weeksCount = weeksCount, daysPerWeek = daysPerWeek, targetTimeStr = targetTimeStr,
    targetPaceLabel = targetPaceLabel, targetElevationM = targetElevationM,
    assessmentSummary = assessmentSummary, gearAdvice = gearAdvice, weeks = weeks
)

private fun LocalTrainingPlan.toEntity() = TrainingPlanEntity(
    id = id, createdAt = createdAt, startDate = startDate, goalType = goalType,
    surface = surface, distanceKm = distanceKm, distanceLabel = distanceLabel,
    weeksCount = weeksCount, daysPerWeek = daysPerWeek, targetTimeStr = targetTimeStr,
    targetPaceLabel = targetPaceLabel, targetElevationM = targetElevationM,
    assessmentSummary = assessmentSummary, gearAdvice = gearAdvice, weeks = weeks
)

private fun NotificationEntity.toDomain() = AppNotification(
    id = id,
    category = NotificationCategory.fromWire(category),
    title = title,
    message = message,
    createdAt = createdAt,
    read = read,
    severity = NotificationSeverity.fromWire(severity),
    targetTab = targetTab?.let { MobileTabId.fromWire(it) }
)

private fun AppNotification.toEntity() = NotificationEntity(
    id = id,
    category = category.wire,
    title = title,
    message = message,
    createdAt = createdAt,
    read = read,
    severity = severity.wire,
    targetTab = targetTab?.wire
)

class MeteoLocalRepository(private val db: AppDatabase) {
    val runs: Flow<List<RunnerRun>> = db.runDao().observeAll().map { list -> list.map { it.toDomain() } }
    val shoes: Flow<List<RunnerShoe>> = db.shoeDao().observeAll().map { list -> list.map { it.toDomain() } }
    val races: Flow<List<RunnerRace>> = db.raceDao().observeAll().map { list -> list.map { it.toDomain() } }
    val trainingPlans: Flow<List<LocalTrainingPlan>> = db.trainingPlanDao().observeAll().map { list -> list.map { it.toDomain() } }
    val notifications: Flow<List<AppNotification>> = db.notificationDao().observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun upsertRun(run: RunnerRun) = db.runDao().upsert(run.toEntity())
    suspend fun upsertRuns(runs: List<RunnerRun>) = db.runDao().upsertAll(runs.map { it.toEntity() })
    suspend fun replaceAllRuns(runs: List<RunnerRun>) {
        db.runDao().clearAll()
        if (runs.isNotEmpty()) db.runDao().upsertAll(runs.map { it.toEntity() })
    }
    suspend fun deleteRun(id: String) = db.runDao().deleteById(id)

    suspend fun upsertShoe(shoe: RunnerShoe) = db.shoeDao().upsert(shoe.toEntity())
    suspend fun replaceAllShoes(shoes: List<RunnerShoe>) {
        db.shoeDao().clearAll()
        if (shoes.isNotEmpty()) db.shoeDao().upsertAll(shoes.map { it.toEntity() })
    }
    suspend fun deleteShoe(id: String) = db.shoeDao().deleteById(id)

    suspend fun upsertRace(race: RunnerRace) = db.raceDao().upsert(race.toEntity())
    suspend fun replaceAllRaces(races: List<RunnerRace>) {
        db.raceDao().clearAll()
        if (races.isNotEmpty()) db.raceDao().upsertAll(races.map { it.toEntity() })
    }
    suspend fun deleteRace(id: String) = db.raceDao().deleteById(id)

    suspend fun upsertTrainingPlan(plan: LocalTrainingPlan) = db.trainingPlanDao().upsert(plan.toEntity())
    suspend fun replaceAllTrainingPlans(plans: List<LocalTrainingPlan>) {
        db.trainingPlanDao().clearAll()
        if (plans.isNotEmpty()) db.trainingPlanDao().upsertAll(plans.map { it.toEntity() })
    }
    suspend fun deleteTrainingPlan(id: String) = db.trainingPlanDao().deleteById(id)

    suspend fun pushNotification(notification: AppNotification, replaceDuplicate: Boolean = false) {
        if (replaceDuplicate) {
            db.notificationDao().deleteByTitleAndMessage(notification.title, notification.message)
        }
        db.notificationDao().upsert(notification.toEntity())
    }
    suspend fun markNotificationRead(id: String) = db.notificationDao().markRead(id)
    suspend fun markAllNotificationsRead() = db.notificationDao().markAllRead()
    suspend fun clearNotifications() = db.notificationDao().clearAll()

    suspend fun clearAllUserData() {
        db.runDao().clearAll()
        db.shoeDao().clearAll()
        db.raceDao().clearAll()
        db.trainingPlanDao().clearAll()
        db.notificationDao().clearAll()
    }
}
