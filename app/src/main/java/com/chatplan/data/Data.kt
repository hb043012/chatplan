package com.chatplan.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

object CandidateState {
    const val PENDING = "PENDING"       // 분석 대기 (네트워크·API 오류)
    const val SUGGESTED = "SUGGESTED"   // 제안됨
    const val REGISTERED = "REGISTERED" // 등록됨
    const val IGNORED = "IGNORED"       // 무시됨
    const val FAILED = "FAILED"         // 분석 실패 (수동 확인 필요)
    val WAITING = listOf(SUGGESTED, PENDING, FAILED)
}

object CandidateType {
    const val NEW = "NEW"
    const val UPDATE = "UPDATE" // 기존 일정 변경 ("8시로 미루자")
    const val CANCEL = "CANCEL" // 기존 일정 취소
}

/** 대화 내보내기 파일에서 찾은 후보의 sourceApp */
const val FILE_SOURCE = "file"

object ScheduleStatus {
    const val CONFIRMED = "CONFIRMED"
    const val TENTATIVE = "TENTATIVE" // 미확정 ("3시쯤 어때?")
}

@Entity(tableName = "schedule")
data class Schedule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val date: String,              // yyyy-MM-dd
    val startTime: String? = null, // HH:mm, null이면 종일 일정
    val endTime: String? = null,
    val location: String? = null,
    val memo: String? = null,
    val status: String = ScheduleStatus.CONFIRMED,
    val sourceApp: String? = null,     // 출처 앱 패키지명, 직접 입력이면 null
    val sourceRoom: String? = null,
    val candidateId: Long? = null,
    val remindMinutes: Int = 60,       // -1이면 알림 없음
    val deviceEventId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "detected_candidate")
data class DetectedCandidate(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceApp: String,
    val sourceRoom: String,
    val originalText: String,
    val receivedAt: Long,
    val aiResultJson: String? = null,
    val type: String = "NEW", // NEW / UPDATE / CANCEL
    val state: String,
)

@Entity(tableName = "monitored_source")
data class MonitoredSource(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val roomName: String? = null, // null이면 앱 자체(앱 켜기/끄기) 행
    val enabled: Boolean = true,
)

@Dao
interface AppDao {
    // 일정
    @Query("SELECT * FROM schedule WHERE date >= :today ORDER BY date, startTime")
    fun upcoming(today: String): Flow<List<Schedule>>

    @Query("SELECT * FROM schedule WHERE date BETWEEN :from AND :to ORDER BY date, startTime")
    fun between(from: String, to: String): Flow<List<Schedule>>

    @Query("SELECT * FROM schedule WHERE id = :id")
    fun scheduleFlow(id: Long): Flow<Schedule?>

    @Query("SELECT * FROM schedule WHERE id = :id")
    suspend fun schedule(id: Long): Schedule?

    /** 같은 채팅방에서 등록된 앞으로의 일정 (최근 등록 순). 변경·취소 제안의 대상 찾기용 */
    @Query("SELECT * FROM schedule WHERE sourceApp = :pkg AND sourceRoom = :room AND date >= :today ORDER BY createdAt DESC")
    suspend fun fromRoom(pkg: String, room: String, today: String): List<Schedule>

    @Query("SELECT * FROM schedule WHERE date = :date")
    suspend fun onDate(date: String): List<Schedule>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(s: Schedule): Long

    @Delete
    suspend fun delete(s: Schedule)

    // 감지 후보
    @Insert
    suspend fun insert(c: DetectedCandidate): Long

    @Update
    suspend fun update(c: DetectedCandidate)

    @Delete
    suspend fun delete(c: DetectedCandidate)

    @Query("SELECT * FROM detected_candidate WHERE state IN (:states) ORDER BY receivedAt DESC")
    fun candidates(states: List<String>): Flow<List<DetectedCandidate>>

    @Query("SELECT * FROM detected_candidate WHERE id = :id")
    suspend fun candidate(id: Long): DetectedCandidate?

    @Query("SELECT * FROM detected_candidate WHERE state IN ('PENDING', 'FAILED')")
    suspend fun retryable(): List<DetectedCandidate>

    @Query("SELECT COUNT(*) FROM detected_candidate WHERE sourceApp = :pkg AND sourceRoom = :room AND originalText = :text AND receivedAt > :since")
    suspend fun countSame(pkg: String, room: String, text: String, since: Long): Int

    @Query("DELETE FROM detected_candidate WHERE receivedAt < :before")
    suspend fun deleteCandidatesBefore(before: Long)

    @Query("DELETE FROM detected_candidate WHERE state = 'IGNORED'")
    suspend fun deleteIgnored()

    // 감지 대상
    @Query("SELECT * FROM monitored_source ORDER BY appName, roomName")
    fun sources(): Flow<List<MonitoredSource>>

    @Query("SELECT * FROM monitored_source WHERE packageName = :pkg")
    suspend fun sourcesOf(pkg: String): List<MonitoredSource>

    @Insert
    suspend fun insert(s: MonitoredSource): Long

    @Update
    suspend fun update(s: MonitoredSource)

    @Delete
    suspend fun delete(s: MonitoredSource)
}

private val DEFAULT_SOURCES = listOf(
    Triple("com.kakao.talk", "카카오톡", true),
    Triple("com.discord", "디스코드", true),
    Triple("com.samsung.android.messaging", "메시지(삼성)", true),
    Triple("com.google.android.apps.messaging", "메시지(구글)", true),
    Triple("jp.naver.line.android", "라인", false),
    Triple("org.telegram.messenger", "텔레그램", false),
    Triple("org.telegram.messenger.web", "텔레그램(웹 배포판)", false),
)

@Database(entities = [Schedule::class, DetectedCandidate::class, MonitoredSource::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        fun build(ctx: Context) = Room.databaseBuilder(ctx, AppDatabase::class.java, "chatplan.db")
            .addCallback(object : Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    DEFAULT_SOURCES.forEach { (pkg, name, on) ->
                        db.execSQL(
                            "INSERT INTO monitored_source (packageName, appName, roomName, enabled) VALUES (?, ?, NULL, ?)",
                            arrayOf<Any>(pkg, name, if (on) 1 else 0),
                        )
                    }
                }
            })
            .build()
    }
}
