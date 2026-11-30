package dev.ehssan.nextlevel

import android.content.Context
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import kotlin.random.Random

/**
 * Two devices, one shared "room" keyed by a short pairing code:
 *  - the "recorder" device types in the hours and pushes every change to Firestore.
 *  - a "viewer" device only listens — same data shows up live, but it never writes.
 * Both roles keep a local copy in Room/Db so the Reports screen works offline too.
 */
object Room {
    private fun cfg(ctx: Context) = ctx.getSharedPreferences("nl_cfg", Context.MODE_PRIVATE)

    fun role(ctx: Context): String = cfg(ctx).getString("role", "") ?: ""
    fun code(ctx: Context): String = cfg(ctx).getString("room", "") ?: ""
    fun isRecorder(ctx: Context) = role(ctx) == "recorder"
    fun isSet(ctx: Context) = role(ctx).isNotEmpty() && code(ctx).isNotEmpty()

    fun setup(ctx: Context, role: String, code: String) {
        cfg(ctx).edit().putString("role", role).putString("room", code.trim().uppercase()).apply()
    }

    fun clear(ctx: Context) {
        cfg(ctx).edit().remove("role").remove("room").apply()
    }

    fun newCode(): String {
        val chars = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ" // no 0/O/1/I to avoid mix-ups
        return (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }
}

object Sync {
    private var listening = false

    fun push(ctx: Context, e: Entry) {
        val code = Room.code(ctx)
        if (code.isEmpty()) return
        ensureAuth {
            val m = hashMapOf<String, Any>(
                "arrival" to e.arrival,
                "departure" to e.departure,
                "breakMin" to e.breakMin,
                "comment" to e.comment,
                "updated" to e.updated
            )
            Firebase.firestore.collection("rooms").document(code)
                .collection("entries").document(e.date).set(m)
        }
    }

    /** Starts (once) listening for live updates into the local db. Safe to call repeatedly. */
    fun start(ctx: Context, db: Db, onChange: () -> Unit) {
        if (listening || !Room.isSet(ctx)) return
        listening = true
        ensureAuth {
            val code = Room.code(ctx)
            Firebase.firestore.collection("rooms").document(code).collection("entries")
                .addSnapshotListener { snap, _ ->
                    if (snap == null) return@addSnapshotListener
                    var any = false
                    for (doc in snap.documentChanges) {
                        val d = doc.document
                        val e = Entry(
                            d.id,
                            (d.getLong("arrival") ?: -1L).toInt(),
                            (d.getLong("departure") ?: -1L).toInt(),
                            (d.getLong("breakMin") ?: 0L).toInt(),
                            d.getString("comment") ?: "",
                            d.getLong("updated") ?: 0L
                        )
                        if (db.upsertRemote(e)) any = true
                    }
                    if (any) onChange()
                }
        }
    }

    private fun ensureAuth(then: () -> Unit) {
        val auth = Firebase.auth
        if (auth.currentUser != null) {
            then()
        } else {
            auth.signInAnonymously().addOnSuccessListener { then() }
        }
    }
}
