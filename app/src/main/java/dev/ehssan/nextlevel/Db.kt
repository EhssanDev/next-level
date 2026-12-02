package dev.ehssan.nextlevel

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * One row per calendar day. [date] (yyyy-MM-dd) is the natural primary key — also used as the
 * Firestore document id, so a day is the same "thing" locally and in the cloud, no separate id
 * needed. arrival/departure are minutes since midnight, -1 = not set.
 */
class Entry(
    val date: String,
    var arrival: Int = -1,
    var departure: Int = -1,
    var breakMin: Int = 0,
    var comment: String = "",
    var updated: Long = 0
) {
    /** Minutes worked, or -1 if arrival/departure aren't both set. Handles an overnight shift. */
    fun durationMin(): Int {
        if (arrival < 0 || departure < 0) return -1
        var d = departure - arrival
        if (d < 0) d += 24 * 60
        d -= breakMin
        return if (d < 0) 0 else d
    }
}

class Db(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "next_level.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE entries(date TEXT PRIMARY KEY, arrival INTEGER DEFAULT -1, " +
                "departure INTEGER DEFAULT -1, breakMin INTEGER DEFAULT 0, comment TEXT DEFAULT '', " +
                "updated INTEGER DEFAULT 0)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    private fun values(e: Entry): ContentValues {
        val v = ContentValues()
        v.put("date", e.date)
        v.put("arrival", e.arrival)
        v.put("departure", e.departure)
        v.put("breakMin", e.breakMin)
        v.put("comment", e.comment)
        v.put("updated", e.updated)
        return v
    }

    private fun read(c: Cursor) = Entry(
        c.getString(0), c.getInt(1), c.getInt(2), c.getInt(3), c.getString(4) ?: "", c.getLong(5)
    )

    private val cols = arrayOf("date", "arrival", "departure", "breakMin", "comment", "updated")

    fun get(date: String): Entry? {
        readableDatabase.query("entries", cols, "date=?", arrayOf(date), null, null, null).use {
            return if (it.moveToFirst()) read(it) else null
        }
    }

    /** Inclusive range, ordered by date. */
    fun range(fromDate: String, toDate: String): List<Entry> {
        val out = ArrayList<Entry>()
        readableDatabase.query(
            "entries", cols, "date>=? AND date<=?", arrayOf(fromDate, toDate),
            null, null, "date ASC"
        ).use { c -> while (c.moveToNext()) out.add(read(c)) }
        return out
    }

    fun all(): List<Entry> {
        val out = ArrayList<Entry>()
        readableDatabase.query("entries", cols, null, null, null, null, "date ASC").use { c ->
            while (c.moveToNext()) out.add(read(c))
        }
        return out
    }

    /** Local edit: bumps [Entry.updated] to now, since this is a genuinely new change. */
    fun save(e: Entry) {
        e.updated = System.currentTimeMillis()
        writableDatabase.insertWithOnConflict("entries", null, values(e), SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Incoming from the cloud: only applies if it isn't older than what's already here. */
    fun upsertRemote(e: Entry): Boolean {
        val old = get(e.date)
        if (old != null && e.updated < old.updated) return false
        writableDatabase.insertWithOnConflict("entries", null, values(e), SQLiteDatabase.CONFLICT_REPLACE)
        return true
    }

    fun clearAll() {
        writableDatabase.delete("entries", null, null)
    }

    /** Explicit restore from a backup file — unlike [upsertRemote], always replaces regardless
     *  of what's already there (the user asked for this file's contents specifically), but
     *  keeps the backup's own [Entry.updated] timestamp rather than stamping "now", so a later
     *  Firestore sync still compares ages correctly instead of treating every restored day as
     *  the newest edit. */
    fun restore(e: Entry) {
        writableDatabase.insertWithOnConflict("entries", null, values(e), SQLiteDatabase.CONFLICT_REPLACE)
    }
}
