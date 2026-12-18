package app.pwdr.social

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.pwdr.MainActivity
import app.pwdr.R
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Fragt im Hintergrund etwa alle 15 Minuten den Stand der Kontofreigabe ab (my_status) und benachrichtigt:
 * Admins bei neuen wartenden Konten, neue Konten sobald sie freigegeben sind. Ohne Anmeldung passiert nichts.
 * Kein Push-Dienst nötig; Android kann die Abfrage im Stromsparmodus verzögern.
 */
class ApprovalCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val client = Backend.client
        try {
            client.auth.awaitInitialization()
            if (client.auth.currentSessionOrNull() == null) return Result.success()
            val rows = client.postgrest.rpc("my_status").decodeList<MyStatus>()
            val prefs = ApprovalPrefs(applicationContext)
            val result = ApprovalNotifyLogic.decide(prefs.seen, ApprovalLogic.fromRows(rows))
            prefs.seen = result.seen
            result.notices.forEach { notify(applicationContext, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Kein Netz, gesperrt oder Backend ohne 0007: beim nächsten Mal wieder.
            Log.d(TAG, "Freigabe-Abfrage: $e")
        }
        return Result.success()
    }

    companion object {
        private const val TAG = "PWDR-Approval"
        private const val WORK_NAME = "approval-check"
        const val CHANNEL_ID = "pwdr_account"
        private const val NOTIFICATION_APPROVED = 3001
        private const val NOTIFICATION_PENDING = 3002

        /** Beim App-Start: regelmässige Abfrage einplanen (eine bestehende bleibt, wie sie ist). */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ApprovalCheckWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        @SuppressLint("MissingPermission")
        private fun notify(context: Context, notice: ApprovalNotifyLogic.Notice) {
            val nm = NotificationManagerCompat.from(context)
            if (!nm.areNotificationsEnabled()) return
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Konto und Freigaben", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val open = PendingIntent.getActivity(
                context,
                2,
                Intent(context, MainActivity::class.java)
                    .putExtra(Social.EXTRA_OPEN_FRIENDS, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(ApprovalNotifyLogic.title(notice))
                .setContentText(ApprovalNotifyLogic.body(notice))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            val id = if (notice is ApprovalNotifyLogic.Notice.Approved) NOTIFICATION_APPROVED else NOTIFICATION_PENDING
            try {
                nm.notify(id, n)
            } catch (_: SecurityException) {
            }
        }
    }
}
