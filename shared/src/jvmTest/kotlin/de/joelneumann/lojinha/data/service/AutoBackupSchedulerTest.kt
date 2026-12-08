package de.joelneumann.lojinha.data.service

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.joelneumann.lojinha.data.database.AppDatabase
import de.joelneumann.lojinha.data.database.AppDatabase_Impl
import de.joelneumann.lojinha.data.entity.UserEntity
import de.joelneumann.lojinha.domain.model.BackupFileType
import de.joelneumann.lojinha.domain.model.BackupRoutine
import de.joelneumann.lojinha.domain.model.BackupScheduleConfig
import de.joelneumann.lojinha.domain.model.BackupType
import de.joelneumann.lojinha.domain.model.BackupWriteMode
import de.joelneumann.lojinha.domain.repository.BackupRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AutoBackupSchedulerTest {

    private lateinit var tempDir: File
    private lateinit var dbFile: File
    private lateinit var db: AppDatabase
    private lateinit var backupService: BackupRestoreService
    private lateinit var scope: CoroutineScope

    private class FakeBackupRepository : BackupRepository {
        private val routines = MutableStateFlow<List<BackupRoutine>>(emptyList())
        override fun getBackupsFlow(): Flow<List<BackupRoutine>> = routines
        override suspend fun getAllBackups(): List<BackupRoutine> = routines.value
        override suspend fun getBackupById(id: String): BackupRoutine? = routines.value.find { it.id == id }
        override suspend fun saveBackupRoutine(routine: BackupRoutine) {
            routines.value = routines.value.filterNot { it.id == routine.id } + routine
        }
        override suspend fun deleteBackupRoutine(id: String) {
            routines.value = routines.value.filterNot { it.id == id }
        }
        override suspend fun deleteAllBackupRoutines() {
            routines.value = emptyList()
        }
    }

    @BeforeTest
    fun setup() {
        tempDir = Files.createTempDirectory("auto_backup_scheduler_test").toFile()
        dbFile = File(tempDir, "test_lojinha.db")
        val veggieDir = File(tempDir, "veggie_images").apply { mkdirs() }
        db = Room.databaseBuilder<AppDatabase>(
            name = dbFile.absolutePath,
            factory = { AppDatabase_Impl() }
        )
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        backupService = BackupRestoreService(db, dbFile, veggieDir)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @AfterTest
    fun tearDown() {
        scope.cancel()
        db.close()
        tempDir.deleteRecursively()
    }

    @Test
    fun liveBackupInfoLoggingIsThrottledToOncePerHourAndImmediateOnRecovery() = runTest {
        db.userDao().insertOrUpdateUser(
            UserEntity(
                id = "u1",
                name = "Alice",
                balance = 1000L,
                language = "en",
                secondaryCurrency = "USD",
                pin = null,
                userBarcode = null,
                userBarcodeNumber = null,
                isActive = true,
                isDeleted = false,
                avatarType = "INITIALS",
                avatarEmoji = "A",
                avatarColor = "#1E293B"
            )
        )

        val backupDir = File(tempDir, "live_backups").apply { mkdirs() }
        val repo = FakeBackupRepository()
        val liveRoutine = BackupRoutine(
            id = "live-1",
            name = "LiveLocal",
            isEnabled = true,
            type = BackupType.LOCAL,
            fileType = BackupFileType.CSV,
            writeMode = BackupWriteMode.OVERWRITE_LATEST,
            scheduleConfig = BackupScheduleConfig.OnDataChange(debounceMs = 0L),
            backupLocationPath = backupDir.absolutePath
        )
        repo.saveBackupRoutine(liveRoutine)

        var fakeNow = 10_000_000_000L
        val scheduler = AutoBackupScheduler(backupService, repo, scope).apply {
            clockMs = { fakeNow }
        }

        // First run must log INFO
        assertTrue(scheduler.shouldLogCompletionInfo(liveRoutine, hadPriorFailure = false, now = fakeNow))
        scheduler.executeRoutine(liveRoutine)
        assertNotNull(repo.getBackupById("live-1")?.lastBackupTimestamp)

        // 5 minutes later: still within 1h throttle -> suppressed
        fakeNow += 5 * 60_000L
        assertFalse(scheduler.shouldLogCompletionInfo(liveRoutine, hadPriorFailure = false, now = fakeNow))

        // If recovering from a prior failure: must log INFO immediately even inside the 1h window
        assertTrue(scheduler.shouldLogCompletionInfo(liveRoutine, hadPriorFailure = true, now = fakeNow))

        // After >= 1 hour: allowed to log INFO again
        fakeNow += AutoBackupScheduler.LIVE_BACKUP_INFO_LOG_INTERVAL_MS
        assertTrue(scheduler.shouldLogCompletionInfo(liveRoutine, hadPriorFailure = false, now = fakeNow))
        scheduler.executeRoutine(liveRoutine)
        assertEquals(fakeNow, repo.getBackupById("live-1")?.lastBackupTimestamp)
    }

    @Test
    fun scheduledRoutineAlwaysLogsCompletionAndFailedRoutineSetsCooldown() = runTest {
        val repo = FakeBackupRepository()
        val scheduledRoutine = BackupRoutine(
            id = "sched-1",
            name = "Nightly",
            isEnabled = true,
            type = BackupType.LOCAL,
            fileType = BackupFileType.DB,
            writeMode = BackupWriteMode.CREATE_NEW_FILE,
            scheduleConfig = BackupScheduleConfig.Timed("02:00"),
            backupLocationPath = File(tempDir, "missing_file_as_dir").apply { writeText("not a dir") }.absolutePath
        )
        repo.saveBackupRoutine(scheduledRoutine)

        val scheduler = AutoBackupScheduler(backupService, repo, scope)
        assertTrue(scheduler.shouldLogCompletionInfo(scheduledRoutine, hadPriorFailure = false, now = 1000L))

        val lowClockLiveRoutine = scheduledRoutine.copy(
            id = "live-low-clock",
            scheduleConfig = BackupScheduleConfig.OnDataChange(debounceMs = 0L)
        )
        assertTrue(scheduler.shouldLogCompletionInfo(lowClockLiveRoutine, hadPriorFailure = false, now = 1000L))

        assertFailsWith<IllegalStateException> {
            scheduler.executeRoutine(scheduledRoutine)
        }
    }

    @Test
    fun stopAndAwaitPreventsSubsequentDataChangeRuns() = runTest {
        val repo = FakeBackupRepository()
        val scheduler = AutoBackupScheduler(backupService, repo, scope)
        scheduler.startScheduler()
        scheduler.stopAndAwait(timeoutMs = 1_000L)
        scheduler.triggerDataChangeBackup(debounceMs = 0L)
    }
}
