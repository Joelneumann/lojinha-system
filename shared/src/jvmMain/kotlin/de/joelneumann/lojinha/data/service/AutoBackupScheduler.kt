package de.joelneumann.lojinha.data.service

import de.joelneumann.lojinha.domain.model.BackupRoutine
import de.joelneumann.lojinha.domain.model.BackupType
import de.joelneumann.lojinha.domain.model.BackupWriteMode
import de.joelneumann.lojinha.domain.repository.BackupRepository
import de.joelneumann.lojinha.domain.repository.SettingsRepository
import de.joelneumann.lojinha.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

class AutoBackupScheduler(
    private val backupRestoreService: BackupRestoreService,
    private val backupRepository: BackupRepository,
    private val externalScope: CoroutineScope,
    private val settingsRepository: SettingsRepository? = null,
    private val oneDriveBackupService: OneDriveBackupService? = null
) {
    companion object {
        private const val TAG = "AutoBackupScheduler"
        internal const val LIVE_BACKUP_INFO_LOG_INTERVAL_MS = 60 * 60_000L // Max 1 INFO line per hour per live routine
    }

    private var schedulerJob: Job? = null
    private val executionMutex = Mutex()
    private val failureCooldownMap = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val lastLiveSuccessLogMap = java.util.concurrent.ConcurrentHashMap<String, Long>()
    internal var clockMs: () -> Long = System::currentTimeMillis

    @Volatile
    private var isStopped = false

    fun startScheduler() {
        isStopped = false
        schedulerJob?.cancel()
        schedulerJob = externalScope.launch(Dispatchers.IO) {
            // 1. Initial catch-up check on app startup
            evaluateAndRunRoutines()

            // 2. Periodic loop checking every 60 seconds
            while (isActive) {
                delay(60_000L) // 1 minute ticker
                evaluateAndRunRoutines()
            }
        }
    }

    fun stopScheduler() {
        isStopped = true
        schedulerJob?.cancel()
        schedulerJob = null
        synchronized(this) {
            hasPendingDataChange = false
            dataChangeDebounceJob?.cancel()
            dataChangeDebounceJob = null
        }
    }

    suspend fun stopAndAwait(timeoutMs: Long = 3_000L) {
        isStopped = true
        val activeScheduler = schedulerJob
        val activeDebounce: Job?
        synchronized(this) {
            hasPendingDataChange = false
            activeDebounce = dataChangeDebounceJob
            dataChangeDebounceJob = null
        }
        schedulerJob = null
        activeScheduler?.cancel()
        activeDebounce?.cancel()
        withTimeoutOrNull(timeoutMs) {
            activeScheduler?.join()
            activeDebounce?.join()
            executionMutex.withLock { }
        }
    }

    private var dataChangeDebounceJob: Job? = null
    @Volatile
    private var isExecutingDataChange = false
    @Volatile
    private var hasPendingDataChange = false

    @Synchronized
    fun triggerDataChangeBackup(debounceMs: Long = 1000L) {
        if (isStopped) return
        if (isExecutingDataChange) {
            hasPendingDataChange = true
            return
        }
        dataChangeDebounceJob?.cancel()
        dataChangeDebounceJob = externalScope.launch(Dispatchers.IO) {
            try {
                if (backupRestoreService.isDatabaseEmpty()) return@launch

                val activeRoutines = backupRepository.getAllBackups().filter {
                    it.isEnabled && it.scheduleConfig is de.joelneumann.lojinha.domain.model.BackupScheduleConfig.OnDataChange
                }
                if (activeRoutines.isEmpty()) return@launch

                val configuredDebounce = activeRoutines.mapNotNull {
                    (it.scheduleConfig as? de.joelneumann.lojinha.domain.model.BackupScheduleConfig.OnDataChange)?.debounceMs
                }.minOrNull() ?: debounceMs

                if (configuredDebounce > 0) {
                    delay(configuredDebounce)
                }

                synchronized(this@AutoBackupScheduler) {
                    if (isStopped) return@launch
                    if (isExecutingDataChange) {
                        hasPendingDataChange = true
                        return@launch
                    }
                    isExecutingDataChange = true
                    hasPendingDataChange = false
                }

                try {
                    evaluateAndRunDataChangeRoutines()
                } finally {
                    val shouldRerun: Boolean
                    synchronized(this@AutoBackupScheduler) {
                        isExecutingDataChange = false
                        shouldRerun = hasPendingDataChange && !isStopped && externalScope.isActive
                        hasPendingDataChange = false
                    }
                    if (shouldRerun) {
                        triggerDataChangeBackup(debounceMs)
                    }
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                // Expected when debouncing rapid successive data changes
            }
        }
    }

    private suspend fun evaluateAndRunDataChangeRoutines() =
        evaluateRoutines(isLive = true, label = "Real-time data change") { _, _ -> true }

    private suspend fun evaluateAndRunRoutines() =
        evaluateRoutines(isLive = false, label = "Scheduled backup") { routine, now ->
            now >= routine.calculateNextDueTimestamp()
        }

    private suspend fun evaluateRoutines(
        isLive: Boolean,
        label: String,
        isDue: (BackupRoutine, Long) -> Boolean
    ) {
        val activeRoutines = backupRepository.getAllBackups().filter {
            val routineIsLive = it.scheduleConfig is de.joelneumann.lojinha.domain.model.BackupScheduleConfig.OnDataChange
            it.isEnabled && routineIsLive == isLive
        }
        val now = clockMs()

        for (routine in activeRoutines) {
            try {
                val nextRetry = failureCooldownMap[routine.id] ?: 0L
                if (now < nextRetry) continue
                if (!isDue(routine, now)) continue
                if (!ensureLocalDirectoryReady(routine, now)) continue

                executeRoutineFromScheduler(routine)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppLogger.error(TAG, "$label routine '${routine.name}' failed: ${e.message}", e)
            }
        }
    }

    private fun ensureLocalDirectoryReady(routine: BackupRoutine, now: Long): Boolean {
        if (routine.type != BackupType.LOCAL) return true
        if (routine.backupLocationPath.isBlank()) return false
        val dir = File(routine.backupLocationPath)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        if (dir.exists() && dir.isDirectory) {
            return true
        }
        AppLogger.warn(
            TAG,
            "Skipping backup '${routine.name}': local directory is unavailable (${routine.backupLocationPath})."
        )
        failureCooldownMap[routine.id] = now + 15 * 60_000L
        return false
    }

    private suspend fun executeRoutineFromScheduler(routine: BackupRoutine) {
        try {
            executeRoutine(routine)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            // Error is already logged and cooldown applied inside executeRoutine()
        }
    }

    internal fun shouldLogCompletionInfo(
        routine: BackupRoutine,
        hadPriorFailure: Boolean,
        now: Long
    ): Boolean {
        val isLive = routine.scheduleConfig is de.joelneumann.lojinha.domain.model.BackupScheduleConfig.OnDataChange
        if (!isLive || hadPriorFailure) return true
        val lastLogged = lastLiveSuccessLogMap[routine.id] ?: return true
        return now - lastLogged >= LIVE_BACKUP_INFO_LOG_INTERVAL_MS
    }

    suspend fun executeRoutine(routine: BackupRoutine) = executionMutex.withLock {
        if (routine.writeMode == BackupWriteMode.OVERWRITE_LATEST && backupRestoreService.isDatabaseEmpty()) {
            AppLogger.info(TAG, "Skipping OVERWRITE_LATEST backup for routine '${routine.name}' because database is empty.")
            failureCooldownMap[routine.id] = clockMs() + 60 * 60_000L
            return@withLock
        }

        var isTempFolder = false
        var tempFolderToDelete: File? = null
        try {
            val now = clockMs()
            var targetDir = File(routine.backupLocationPath)
            if (routine.type == BackupType.ONEDRIVE) {
                targetDir = File(System.getProperty("java.io.tmpdir"), "lojinha_onedrive_temp_$now").apply { mkdirs() }
                isTempFolder = true
                tempFolderToDelete = targetDir
            } else {
                if (!targetDir.exists()) {
                    targetDir.mkdirs()
                }
                if (!targetDir.isDirectory) {
                    error("Backup location is not a valid directory: ${targetDir.absolutePath}")
                }
            }

            val routineForBackup = routine.copy(backupLocationPath = targetDir.absolutePath)
            val generatedFiles = backupRestoreService.executeRoutineBackup(routineForBackup)

            if (routine.type == BackupType.ONEDRIVE) {
                uploadToOneDriveIfConfigured(routine, generatedFiles)
            }

            val completedAt = clockMs()
            // Re-fetch current routine to ensure it wasn't deleted or modified during slow backup upload
            val currentRoutine = backupRepository.getAllBackups().find { it.id == routine.id }
            if (currentRoutine != null) {
                val updated = currentRoutine.copy(lastBackupTimestamp = completedAt)
                backupRepository.saveBackupRoutine(updated)
            }
            val hadPriorFailure = failureCooldownMap.remove(routine.id) != null
            if (shouldLogCompletionInfo(routine, hadPriorFailure, completedAt)) {
                lastLiveSuccessLogMap[routine.id] = completedAt
                val kind = if (routine.scheduleConfig is de.joelneumann.lojinha.domain.model.BackupScheduleConfig.OnDataChange) {
                    "Live"
                } else {
                    "Scheduled"
                }
                AppLogger.info(
                    TAG,
                    "$kind backup '${routine.name}' (${routine.type.name}) completed (${generatedFiles.size} output(s))."
                )
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            AppLogger.error(TAG, "Routine backup '${routine.name}' failed: ${e.message}", e)
            failureCooldownMap[routine.id] = clockMs() + 15 * 60_000L
            throw e
        } finally {
            if (isTempFolder && tempFolderToDelete != null) {
                tempFolderToDelete.deleteRecursively()
            }
        }
    }

    private suspend fun uploadToOneDriveIfConfigured(routine: BackupRoutine, files: List<File>) {
        val settings = settingsRepository?.getSettings() ?: error("OneDrive backup failed: SettingsRepository not configured")
        val oneDriveService = oneDriveBackupService ?: error("OneDrive backup failed: OneDriveBackupService not configured")
        val refreshToken = settings.oneDriveRefreshToken?.takeIf { it.isNotBlank() }
            ?: error("OneDrive backup failed: not authenticated (missing refresh token)")

        val clientId = settings.oneDriveClientId.ifBlank { "202e1c94-b152-4751-b0e6-a2a4b8eb4901" }
        val tenant = settings.oneDriveTenant.ifBlank { "common" }

        val tokenRes = oneDriveService.refreshAccessToken(clientId, refreshToken, tenant)
        val tokenData = tokenRes.getOrThrow()
        val accessToken = tokenData.accessToken ?: error("OneDrive refresh token response did not contain an access token")

        tokenData.refreshToken?.let { newRefresh ->
            if (newRefresh != refreshToken) {
                settingsRepository.updateSettings(settings.copy(oneDriveRefreshToken = newRefresh), notifyDataChanged = false)
            }
        }

        val remoteFolder = if (routine.backupLocationPath.isNotBlank() && routine.backupLocationPath.startsWith("/")) {
            routine.backupLocationPath
        } else {
            settings.oneDriveDefaultFolder.ifBlank { "/LojinhaBackups" }
        }

        for (fileOrDir in files) {
            if (fileOrDir.isDirectory) {
                val subFolder = "$remoteFolder/${fileOrDir.name}"
                fileOrDir.listFiles()?.forEach { subFile ->
                    if (subFile.isFile) {
                        oneDriveService.uploadFile(accessToken, subFile, subFolder).getOrThrow()
                    }
                }
            } else if (fileOrDir.isFile) {
                oneDriveService.uploadFile(accessToken, fileOrDir, remoteFolder).getOrThrow()
            }
        }
    }
}
