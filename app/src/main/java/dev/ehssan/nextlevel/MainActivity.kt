package dev.ehssan.nextlevel

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val MATCH = MATCH_PARENT
private const val WRAP = WRAP_CONTENT
private const val AUTH = "dev.ehssan.nextlevel.fileprovider"

class MainActivity : Activity() {

    private lateinit var db: Db
    private lateinit var rootView: FrameLayout
    private var tab = 0 // 0=hours 1=reports 2=settings
    private var weekStart: Calendar = mondayOf(Calendar.getInstance())
    private var reportMode = 0 // 0 week 1 month 2 year
    private var refresh: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.load(this)
        db = Db(this)
        rootView = FrameLayout(this)
        rootView.setBackgroundColor(Color.parseColor("#121212"))
        rootView.layoutDirection = L.dir()
        setContentView(rootView)

        requestNotifPermission()

        if (!Room.isSet(this)) {
            showSetup()
        } else {
            Sync.start(this, db) { runOnUiThread { refresh?.invoke() } }
            BackupWorker.schedule(this)
            showMain()
        }
    }

    private fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            @Suppress("DEPRECATION")
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 61)
        }
    }

    private fun toast(s: String) = Toast.makeText(this, L.t(s), Toast.LENGTH_SHORT).show()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun lin(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = L.t(text)
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.setTypeface(t.typeface, android.graphics.Typeface.BOLD)
        return t
    }

    private fun rounded(color: Int, r: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(r).toFloat()
        return g
    }

    private fun primary(text: String, onClick: () -> Unit): TextView {
        val b = label(text, 16f, Color.WHITE, true)
        b.gravity = Gravity.CENTER
        b.background = rounded(Color.parseColor("#3B82F6"), 24)
        b.setPadding(dp(16), dp(14), dp(16), dp(14))
        b.setOnClickListener { onClick() }
        return b
    }

    private fun secondary(text: String, onClick: () -> Unit): TextView {
        val b = label(text, 15f, Color.parseColor("#93C5FD"), true)
        b.gravity = Gravity.CENTER
        b.background = rounded(Color.parseColor("#1E293B"), 24)
        b.setPadding(dp(16), dp(13), dp(16), dp(13))
        b.setOnClickListener { onClick() }
        return b
    }

    // ---------- setup / pairing ----------

    private fun showSetup() {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(24), dp(48), dp(24), dp(24))
        sv.addView(col)

        col.addView(label("Next Level", 26f, Color.WHITE, true))
        col.addView(label("سجّل ساعات شغلك، وخلّيها تظهر مباشرة بجهاز ثاني لو حبيت.", 14f, Color.parseColor("#9CA3AF")).also {
            it.setPadding(0, dp(8), 0, dp(24))
        })

        col.addView(primary("هذا الجهاز يسجّل الساعات") {
            val code = Room.newCode()
            Room.setup(this, "recorder", code)
            Sync.start(this, db) { runOnUiThread { refresh?.invoke() } }
            BackupWorker.schedule(this)
            showMain()
            showCodeDialog(code)
        }, lin(MATCH, WRAP))

        col.addView(secondary("متابعة فقط (مشاهدة ساعات جهاز آخر)") {
            showEnterCode()
        }, lin(MATCH, WRAP).also { it.topMargin = dp(12) })

        setRoot(sv)
    }

    private fun showEnterCode() {
        val input = EditText(this)
        input.hint = L.t("رمز الربط")
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(L.t("رمز الربط"))
            .setView(input)
            .setPositiveButton(L.t("حفظ")) { _, _ ->
                val code = input.text.toString().trim()
                if (code.isNotEmpty()) {
                    Room.setup(this, "viewer", code)
                    Sync.start(this, db) { runOnUiThread { refresh?.invoke() } }
                    showMain()
                }
            }
            .setNegativeButton(L.t("إلغاء"), null)
            .show()
    }

    private fun showCodeDialog(code: String) {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(L.t("رمز الربط"))
            .setMessage(code + "\n\n" + L.t("أدخل هذا الرمز في الجهاز الآخر (اختر متابعة فقط) حتى يشوف ساعاتك مباشرة."))
            .setPositiveButton(L.t("نسخ")) { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("code", code))
                toast("تم النسخ")
            }
            .setNegativeButton(L.t("إلغاء"), null)
            .show()
    }

    // ---------- main shell: tabs ----------

    private fun setRoot(v: View) {
        rootView.removeAllViews()
        rootView.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun showMain() {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL

        val content = FrameLayout(this)
        outer.addView(content, lin(MATCH, 0, 1f))

        val tabs = LinearLayout(this)
        tabs.orientation = LinearLayout.HORIZONTAL
        tabs.setBackgroundColor(Color.parseColor("#1A1A1A"))
        val names = arrayOf("الساعات", "التقارير", "الإعدادات")
        for (i in names.indices) {
            val t = label(names[i], 14f, if (tab == i) Color.WHITE else Color.parseColor("#6B7280"), tab == i)
            t.gravity = Gravity.CENTER
            t.setPadding(0, dp(14), 0, dp(14))
            t.setOnClickListener { tab = i; showMain() }
            tabs.addView(t, lin(0, WRAP, 1f))
        }
        outer.addView(tabs, lin(MATCH, WRAP))
        setRoot(outer)

        fun body() {
            content.removeAllViews()
            when (tab) {
                0 -> content.addView(buildHours(), FrameLayout.LayoutParams(MATCH, MATCH))
                1 -> content.addView(buildReports(), FrameLayout.LayoutParams(MATCH, MATCH))
                else -> content.addView(buildSettings(), FrameLayout.LayoutParams(MATCH, MATCH))
            }
        }
        refresh = { body() }
        body()
    }

    // ---------- hours (weekly) ----------

    private fun buildHours(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(24))
        sv.addView(col)

        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.gravity = Gravity.CENTER_VERTICAL
        val prev = label("‹‹", 20f, Color.WHITE, true).also { it.setPadding(dp(8), dp(8), dp(8), dp(8)) }
        prev.setOnClickListener { weekStart.add(Calendar.DAY_OF_YEAR, -7); refresh?.invoke() }
        val next = label("››", 20f, Color.WHITE, true).also { it.setPadding(dp(8), dp(8), dp(8), dp(8)) }
        next.setOnClickListener { weekStart.add(Calendar.DAY_OF_YEAR, 7); refresh?.invoke() }
        val weekEnd = weekStart.clone() as Calendar
        weekEnd.add(Calendar.DAY_OF_YEAR, 6)
        val disp = SimpleDateFormat("dd/MM", Locale.US)
        val rangeLbl = label(disp.format(weekStart.time) + " - " + disp.format(weekEnd.time), 16f, Color.WHITE, true)
        rangeLbl.gravity = Gravity.CENTER
        nav.addView(prev, lin(WRAP, WRAP))
        nav.addView(rangeLbl, lin(0, WRAP, 1f))
        nav.addView(next, lin(WRAP, WRAP))
        col.addView(nav)

        if (!Room.isRecorder(this)) {
            col.addView(label("متابعة فقط", 12f, Color.parseColor("#93C5FD")).also {
                it.setPadding(0, dp(8), 0, 0)
            })
        }

        val key = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        var totalMin = 0
        for (i in 0..6) {
            val day = weekStart.clone() as Calendar
            day.add(Calendar.DAY_OF_YEAR, i)
            val dateKey = key.format(day.time)
            val e = db.get(dateKey) ?: Entry(dateKey)
            val dur = e.durationMin()
            if (dur > 0) totalMin += dur

            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.background = rounded(Color.parseColor("#1E1E1E"), 14)
            card.setPadding(dp(14), dp(12), dp(14), dp(12))

            val head = LinearLayout(this)
            head.orientation = LinearLayout.HORIZONTAL
            val dayLbl = label(L.dayName(i) + " " + disp.format(day.time), 15f, Color.WHITE, true)
            head.addView(dayLbl, lin(0, WRAP, 1f))
            if (dur >= 0) head.addView(label(hm(dur), 15f, Color.parseColor("#93C5FD"), true))
            card.addView(head)

            val info = label(
                (if (e.arrival >= 0) L.t("الحضور") + " " + hm(e.arrival) else "—") + "   " +
                    (if (e.departure >= 0) L.t("الانصراف") + " " + hm(e.departure) else "—") +
                    (if (e.breakMin > 0) "   " + L.t("الاستراحة (د)") + " " + e.breakMin else ""),
                13f, Color.parseColor("#9CA3AF")
            )
            info.setPadding(0, dp(6), 0, 0)
            card.addView(info)

            if (e.comment.isNotEmpty()) {
                card.addView(label(e.comment, 12f, Color.parseColor("#6B7280")).also { it.setPadding(0, dp(4), 0, 0) })
            }

            if (Room.isRecorder(this)) {
                card.setOnClickListener { showEditDay(dateKey) }
            }
            col.addView(card, lin(MATCH, WRAP).also { it.topMargin = dp(10) })
        }

        val totalRow = label(L.t("الإجمالي") + ": " + hm(totalMin), 15f, Color.WHITE, true)
        totalRow.setPadding(0, dp(16), 0, 0)
        col.addView(totalRow)

        return sv
    }

    private fun hm(min: Int): String {
        if (min < 0) return "--:--"
        val h = min / 60
        val m = min % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    private fun showEditDay(dateKey: String) {
        val e = db.get(dateKey) ?: Entry(dateKey)
        var arrival = e.arrival
        var departure = e.departure

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(24), dp(16), dp(24), dp(8))

        val arrivalRow = secondary(if (arrival >= 0) L.t("الحضور") + " " + hm(arrival) else L.t("الحضور")) {}
        val departRow = secondary(if (departure >= 0) L.t("الانصراف") + " " + hm(departure) else L.t("الانصراف")) {}

        arrivalRow.setOnClickListener {
            val cal = Calendar.getInstance()
            val h = if (arrival >= 0) arrival / 60 else cal.get(Calendar.HOUR_OF_DAY)
            val m = if (arrival >= 0) arrival % 60 else 0
            TimePickerDialog(this, { _, hh, mm ->
                arrival = hh * 60 + mm
                arrivalRow.text = L.t("الحضور") + " " + hm(arrival)
            }, h, m, true).show()
        }
        departRow.setOnClickListener {
            val cal = Calendar.getInstance()
            val h = if (departure >= 0) departure / 60 else cal.get(Calendar.HOUR_OF_DAY)
            val m = if (departure >= 0) departure % 60 else 0
            TimePickerDialog(this, { _, hh, mm ->
                departure = hh * 60 + mm
                departRow.text = L.t("الانصراف") + " " + hm(departure)
            }, h, m, true).show()
        }

        col.addView(arrivalRow, lin(MATCH, WRAP))
        col.addView(departRow, lin(MATCH, WRAP).also { it.topMargin = dp(10) })

        val breakInput = EditText(this)
        breakInput.hint = L.t("الاستراحة (د)")
        breakInput.inputType = InputType.TYPE_CLASS_NUMBER
        breakInput.setText(if (e.breakMin > 0) e.breakMin.toString() else "")
        col.addView(breakInput, lin(MATCH, WRAP).also { it.topMargin = dp(14) })

        val commentInput = EditText(this)
        commentInput.hint = L.t("ملاحظة")
        commentInput.setText(e.comment)
        col.addView(commentInput, lin(MATCH, WRAP).also { it.topMargin = dp(10) })

        val builder = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(L.t("تعديل يوم") + " — " + dateKey)
            .setView(col)
            .setPositiveButton(L.t("حفظ")) { _, _ ->
                e.arrival = arrival
                e.departure = departure
                e.breakMin = breakInput.text.toString().toIntOrNull() ?: 0
                e.comment = commentInput.text.toString().trim()
                db.save(e)
                Sync.push(this, e)
                refresh?.invoke()
            }
            .setNegativeButton(L.t("إلغاء"), null)
        if (e.arrival >= 0 || e.departure >= 0 || e.comment.isNotEmpty()) {
            builder.setNeutralButton(L.t("حذف")) { _, _ ->
                val cleared = Entry(dateKey)
                db.save(cleared)
                Sync.push(this, cleared)
                refresh?.invoke()
            }
        }
        builder.show()
    }

    // ---------- reports ----------

    private fun buildReports(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(24))
        sv.addView(col)

        val modes = arrayOf("أسبوع", "شهر", "سنة")
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for (i in modes.indices) {
            val b = if (reportMode == i) primary(modes[i]) { reportMode = i; refresh?.invoke() }
            else secondary(modes[i]) { reportMode = i; refresh?.invoke() }
            row.addView(b, lin(0, WRAP, 1f).also { if (i > 0) it.marginStart = dp(8) })
        }
        col.addView(row)

        val key = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val disp = SimpleDateFormat("dd/MM", Locale.US)
        val now = weekStart.clone() as Calendar
        val from: Calendar
        val to: Calendar
        when (reportMode) {
            0 -> {
                from = mondayOf(now)
                to = from.clone() as Calendar
                to.add(Calendar.DAY_OF_YEAR, 6)
            }
            1 -> {
                from = now.clone() as Calendar
                from.set(Calendar.DAY_OF_MONTH, 1)
                to = from.clone() as Calendar
                to.add(Calendar.MONTH, 1)
                to.add(Calendar.DAY_OF_YEAR, -1)
            }
            else -> {
                from = now.clone() as Calendar
                from.set(Calendar.DAY_OF_YEAR, 1)
                to = from.clone() as Calendar
                to.add(Calendar.YEAR, 1)
                to.add(Calendar.DAY_OF_YEAR, -1)
            }
        }

        val periodLbl = label(disp.format(from.time) + " - " + disp.format(to.time), 14f, Color.parseColor("#9CA3AF"))
        periodLbl.setPadding(0, dp(10), 0, dp(6))
        col.addView(periodLbl)

        val entries = db.range(key.format(from.time), key.format(to.time)).filter { it.durationMin() >= 0 }
        var total = 0
        for (e in entries.sortedBy { it.date }) {
            total += e.durationMin()
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.setPadding(dp(4), dp(8), dp(4), dp(8))
            r.addView(label(e.date, 13f, Color.parseColor("#D1D5DB")), lin(0, WRAP, 1f))
            r.addView(label(hm(e.durationMin()), 13f, Color.WHITE, true))
            col.addView(r)
        }
        if (entries.isEmpty()) {
            col.addView(label("لا توجد بيانات بهذه الفترة", 13f, Color.parseColor("#6B7280")).also { it.setPadding(dp(4), dp(10), 0, 0) })
        }

        val totalRow = label(L.t("الإجمالي") + ": " + hm(total), 16f, Color.WHITE, true)
        totalRow.setPadding(0, dp(16), 0, 0)
        col.addView(totalRow)

        return sv
    }

    // ---------- settings ----------

    private fun buildSettings(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(20), dp(16), dp(28))
        sv.addView(col)

        col.addView(settingRow(
            L.t("الدور"),
            if (Room.isRecorder(this)) L.t("جهاز التسجيل") else L.t("متابعة فقط")
        ))
        if (Room.isRecorder(this)) {
            col.addView(settingRow(L.t("رمز الربط"), Room.code(this)) { showCodeDialog(Room.code(this)) })
        }
        col.addView(settingRow(L.t("تغيير الربط"), "") {
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setMessage(L.t("متابعة؟"))
                .setPositiveButton(L.t("حذف")) { _, _ -> Room.clear(this); showSetup() }
                .setNegativeButton(L.t("إلغاء"), null)
                .show()
        })
        col.addView(settingRow(L.t("اللغة"), L.name()) {
            L.set(this, L.next())
            rootView.layoutDirection = L.dir()
            showMain()
        })

        val lastBackup = Backup.lastBackupTime(this)
        col.addView(settingRow(
            L.t("النسخ الاحتياطي"),
            if (lastBackup > 0) SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date(lastBackup)) else L.t("لا توجد نسخة بعد")
        ))
        col.addView(secondary(L.t("نسخ احتياطي الآن")) {
            Thread {
                Backup.run(this, db)
                runOnUiThread { toast("تم الحفظ"); showMain() }
            }.start()
        }, lin(MATCH, WRAP).also { it.topMargin = dp(10) })
        col.addView(secondary(L.t("مشاركة آخر نسخة")) {
            val f = Backup.latestFile(this)
            if (f == null) {
                toast("لا توجد نسخة بعد")
            } else {
                val uri = FileProvider.getUriForFile(this, AUTH, f)
                val i = Intent(Intent.ACTION_SEND)
                i.type = "application/json"
                i.putExtra(Intent.EXTRA_STREAM, uri)
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(Intent.createChooser(i, L.t("مشاركة آخر نسخة")))
            }
        }, lin(MATCH, WRAP).also { it.topMargin = dp(8) })

        if (Room.isRecorder(this)) {
            col.addView(secondary(L.t("حذف كل البيانات")) {
                AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setMessage(L.t("متابعة؟"))
                    .setPositiveButton(L.t("حذف")) { _, _ ->
                        db.clearAll()
                        toast("تم الحذف")
                        showMain()
                    }
                    .setNegativeButton(L.t("إلغاء"), null)
                    .show()
            }, lin(MATCH, WRAP).also { it.topMargin = dp(24) })
        }

        return sv
    }

    private fun settingRow(title: String, value: String, onClick: (() -> Unit)? = null): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(dp(4), dp(14), dp(4), dp(14))
        val t = TextView(this)
        t.text = title
        t.textSize = 15f
        t.setTextColor(Color.WHITE)
        row.addView(t, lin(0, WRAP, 1f))
        val v = TextView(this)
        v.text = value
        v.textSize = 14f
        v.setTextColor(Color.parseColor("#9CA3AF"))
        row.addView(v, lin(WRAP, WRAP))
        if (onClick != null) row.setOnClickListener { onClick() }
        return row
    }
}

private fun mondayOf(cal: Calendar): Calendar {
    val c = cal.clone() as Calendar
    val weekday = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 // 0=Mon..6=Sun
    c.add(Calendar.DAY_OF_YEAR, -weekday)
    c.set(Calendar.HOUR_OF_DAY, 0)
    c.set(Calendar.MINUTE, 0)
    c.set(Calendar.SECOND, 0)
    c.set(Calendar.MILLISECOND, 0)
    return c
}
