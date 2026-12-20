package com.computerworld.app.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncRepository: SyncRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val outcome = syncRepository.sync(checkLicense = true)
        if (outcome is SyncOutcome.Failed &&
            (outcome.kind == SyncErrorKind.NETWORK || outcome.kind == SyncErrorKind.SERVER) &&
            runAttemptCount < 3
        ) {
            return Result.retry()
        }
        return Result.success()
    }
}
