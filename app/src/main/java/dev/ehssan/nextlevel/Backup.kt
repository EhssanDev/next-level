package dev.ehssan.nextlevel

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Writes a dated JSON snapshot of every entry to the app's own storage, as a local safety net —
 *  independent of the Firestore sync, so hours are still recoverable even with no internet or no
 *  pairing set up. Keeps the most recent [KEEP] backups and prunes older ones. */
object Backup {
    private const val KEEP = 10
    private val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)

    private fun dir(ctx: Context): File {
        val d = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Backups")
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun lastBackupTime(ctx: Context): Long =
        dir(ctx).listFiles()?.maxOfOrNull { it.lastModified() } ?: 0L

    fun latestFile(ctx: Context): File? =
        dir(ctx).listFiles()?.filter { it.isFile }?.maxByOrNull { it.lastModified() }

    /** Blocking — call off the main thread. Returns the backup file written. */
    fun run(ctx: Context, db: Db): File {
        val arr = JSONArray()
        for (e in db.all()) {
            val o = JSONObject()
            o.put("date", e.date)
            o.put("arrival", e.arrival)
            o.put("departure", e.departure)
            o.put("breakMin", e.breakMin)
            o.put("comment", e.comment)
            o.put("updated", e.updated)
            arr.put(o)
        }
        val f = File(dir(ctx), "backup_${stamp.format(Date())}.json")
        f.writeText(arr.toString())
        val old = dir(ctx).listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
        for (stale in old.drop(KEEP)) stale.delete()
        return f
    }

    /** Restores every entry found in [json] (the same array shape [run] writes — also what
     *  "مشاركة آخر نسخة" shares) into the local db, replacing whatever's there for those dates.
     *  Returns how many entries were restored. Doesn't touch Firestore — the caller decides
     *  whether to push the restored entries up too (only possible once paired as a recorder). */
    fun importFrom(db: Db, json: JSONArray): Int {
        var n = 0
        for (i in 0 until json.length()) {
            val o = json.optJSONObject(i) ?: continue
            val date = o.optString("date", "")
            if (date.isEmpty()) continue
            db.restore(
                Entry(
                    date,
                    o.optInt("arrival", -1),
                    o.optInt("departure", -1),
                    o.optInt("breakMin", 0),
                    o.optString("comment", ""),
                    o.optLong("updated", System.currentTimeMillis())
                )
            )
            n++
        }
        return n
    }
}

class BackupWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        try {
            Backup.run(applicationContext, Db(applicationContext))
        } catch (e: Exception) {
            return Result.retry()
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "nl_backup"

        fun schedule(ctx: Context) {
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.NOT_REQUIRED).build()
            val req = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
