package dev.ehssan.nextlevel

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.card.MaterialCardView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val MATCH = MATCH_PARENT
private const val WRAP = WRAP_CONTENT
private const val AUTH = "dev.ehssan.nextlevel.fileprovider"
private const val REQ_RESTORE = 91

class MainActivity : Activity() {

    private lateinit var db: Db
    private lateinit var rootView: FrameLayout
    private var tab = 0 // 0=hours 1=reports 2=settings
    private var weekStart: Calendar = mondayOf(Calendar.getInstance())
    private var reportMode = 0 // 0 week 1 month 2 year
    private var refresh: (() -> Unit)? = null

    // ---------- colors ----------
    private val cPrimary by lazy { color(R.color.primary) }
    private val cOnPrimary by lazy { color(R.color.on_primary) }
    private val cSurface by lazy { color(R.color.surface) }
    private val cSurfaceVariant by lazy { color(R.color.surface_variant) }
    private val cOutline by lazy { color(R.color.outline) }
    private val cOnSurface by lazy { color(R.color.on_surface) }
    private val cOnSurfaceVariant by lazy { color(R.color.on_surface_variant) }
    private val cOnSurfaceMuted by lazy { color(R.color.on_surface_muted) }
    private val cSuccess by lazy { color(R.color.success) }
    private val cSuccessBg by lazy { color(R.color.success_bg) }
    private val cDanger by lazy { color(R.color.danger) }
    private val cChipBg by lazy { color(R.color.chip_bg) }
    private val cChipText by lazy { color(R.color.chip_text) }
    private val cWindowBg by lazy { color(R.color.window_bg) }

    private fun color(res: Int) = androidx.core.content.ContextCompat.getColor(this, res)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.load(this)
        db = Db(this)
        rootView = FrameLayout(this)
        rootView.setBackgroundColor(cWindowBg)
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

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_RESTORE && resultCode == Activity.RESULT_OK) {
            data?.data?.let { readRestoreFrom(it) }
        }
    }

    /** Opens the system file picker to restore from a previously exported/shared backup JSON
     *  file — the same shape "مشاركة آخر نسخة" produces. Unlike the daily local backups (which
     *  live only on this device), this is the one way to bring hours back after the app itself
     *  was deleted and reinstalled, independent of whether the pairing code was kept or not. */
    private fun launchRestorePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "*/*"
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQ_RESTORE)
    }

    private fun readRestoreFrom(uri: Uri) {
        Thread {
            try {
                val text = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    ?: throw java.io.IOException("openInputStream=null")
                val arr = org.json.JSONArray(text)
                val n = Backup.importFrom(db, arr)
                // Also push every restored day to Firestore if this device can write to the
                // current room — so a paired viewer picks it up too, and a future reinstall
                // under the same code finds it there as well.
                if (Room.isRecorder(this)) {
                    for (e in db.all()) Sync.push(this, e)
                }
                runOnUiThread {
                    toast("تمت استعادة $n يوم بنجاح")
                    refresh?.invoke()
                }
            } catch (e: Exception) {
                runOnUiThread { toast("تعذّرت الاستعادة: ${e.message}") }
            }
        }.start()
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

    private fun rounded(c: Int, r: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(c)
        g.cornerRadius = dp(r).toFloat()
        return g
    }

    /** Adds a tap ripple WITHOUT touching the view's existing background — setBackgroundResource()
     *  would replace whatever color/shape was already drawn there (a card's fill, a chip's pill). */
    private fun rippleBg(view: View) {
        val out = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
        if (out.resourceId != 0) view.foreground = getDrawable(out.resourceId)
        view.isClickable = true
        view.isFocusable = true
    }

    private fun label(text: String, size: Float, c: Int, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = L.t(text)
        t.textSize = size
        t.setTextColor(c)
        if (bold) t.setTypeface(t.typeface, android.graphics.Typeface.BOLD)
        return t
    }

    private fun icon(res: Int, size: Int = 20, tint: Int = cOnSurfaceVariant): ImageView {
        val iv = ImageView(this)
        iv.setImageResource(res)
        iv.imageTintList = ColorStateList.valueOf(tint)
        iv.layoutParams = lin(dp(size), dp(size))
        return iv
    }

    private fun divider(): View {
        val v = View(this)
        v.setBackgroundColor(cOutline)
        return v
    }

    private fun sectionHeader(text: String): TextView {
        val t = label(text, 12.5f, cOnSurfaceMuted, true)
        t.setPadding(dp(4), dp(18), dp(4), dp(8))
        return t
    }

    private fun badge(text: String, bg: Int, fg: Int): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = 12f
        t.setTypeface(t.typeface, android.graphics.Typeface.BOLD)
        t.setTextColor(fg)
        t.background = rounded(bg, 10)
        t.setPadding(dp(10), dp(4), dp(10), dp(4))
        return t
    }

    private fun card(): MaterialCardView {
        val c = MaterialCardView(this)
        c.radius = dp(16).toFloat()
        c.cardElevation = 0f
        c.strokeWidth = dp(1)
        c.strokeColor = cOutline
        c.setCardBackgroundColor(cSurface)
        return c
    }

    private fun primary(text: String, onClick: () -> Unit): TextView {
        val b = label(text, 16f, cOnPrimary, true)
        b.gravity = Gravity.CENTER
        b.background = rounded(cPrimary, 24)
        b.setPadding(dp(16), dp(14), dp(16), dp(14))
        b.setOnClickListener { onClick() }
        return b
    }

    private fun secondary(text: String, onClick: () -> Unit): TextView {
        val b = label(text, 15f, cChipText, true)
        b.gravity = Gravity.CENTER
        b.background = rounded(cChipBg, 24)
        b.setPadding(dp(16), dp(13), dp(16), dp(13))
        b.setOnClickListener { onClick() }
        return b
    }

    private fun iconRow(
        iconRes: Int, title: String, value: String? = null, showChevron: Boolean = false,
        danger: Boolean = false, onClick: (() -> Unit)? = null
    ): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(16), dp(14), dp(16), dp(14))
        row.addView(icon(iconRes, 20, if (danger) cDanger else cOnSurfaceVariant), lin(WRAP, WRAP).also { it.marginEnd = dp(14) })
        val t = label(title, 15f, if (danger) cDanger else cOnSurface)
        row.addView(t, lin(0, WRAP, 1f))
        if (value != null) {
            row.addView(label(value, 13.5f, cOnSurfaceVariant), lin(WRAP, WRAP).also { it.marginEnd = dp(8) })
        }
        if (showChevron) row.addView(icon(if (L.isAr()) R.drawable.ic_chevron_left else R.drawable.ic_chevron_right, 16, cOnSurfaceMuted))
        if (onClick != null) {
            rippleBg(row)
            row.setOnClickListener { onClick() }
        }
        return row
    }

    private fun groupCard(rows: List<View>): View {
        val c = card()
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        for ((i, r) in rows.withIndex()) {
            col.addView(r, lin(MATCH, WRAP))
            if (i < rows.size - 1) col.addView(divider(), lin(MATCH, dp(1)).also { it.marginStart = dp(50) })
        }
        c.addView(col)
        return c
    }

    // ---------- setup / pairing ----------

    private fun choiceCard(iconRes: Int, title: String, desc: String, onClick: () -> Unit): View {
        val c = card()
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(16), dp(16), dp(16), dp(16))
        val badgeBg = View(this)
        badgeBg.background = rounded(cChipBg, 14)
        val iv = icon(iconRes, 22, cChipText)
        val badgeWrap = FrameLayout(this)
        badgeWrap.addView(badgeBg, FrameLayout.LayoutParams(dp(44), dp(44)))
        badgeWrap.addView(iv, FrameLayout.LayoutParams(dp(22), dp(22)).also { it.gravity = Gravity.CENTER })
        row.addView(badgeWrap, lin(WRAP, WRAP).also { it.marginEnd = dp(14) })

        val textCol = LinearLayout(this)
        textCol.orientation = LinearLayout.VERTICAL
        textCol.addView(label(title, 15.5f, cOnSurface, true))
        textCol.addView(label(desc, 13f, cOnSurfaceVariant).also { it.setPadding(0, dp(3), 0, 0) })
        row.addView(textCol, lin(0, WRAP, 1f))
        row.addView(icon(if (L.isAr()) R.drawable.ic_chevron_left else R.drawable.ic_chevron_right, 18, cOnSurfaceMuted))

        c.addView(row)
        rippleBg(c)
        c.setOnClickListener { onClick() }
        return c
    }

    private fun showSetup() {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(24), dp(56), dp(24), dp(24))
        sv.addView(col)

        val heroWrap = FrameLayout(this)
        val heroBg = View(this)
        heroBg.background = rounded(cChipBg, 20)
        heroWrap.addView(heroBg, FrameLayout.LayoutParams(dp(72), dp(72)))
        heroWrap.addView(icon(R.drawable.ic_clock, 36, cChipText), FrameLayout.LayoutParams(dp(36), dp(36)).also { it.gravity = Gravity.CENTER })
        col.addView(heroWrap, lin(WRAP, WRAP))

        col.addView(label(getString(R.string.app_name), 26f, cOnSurface, true).also { it.setPadding(0, dp(18), 0, dp(6)) })

        // This build (app/build.gradle.kts "viewerOnly" flavor) only ever does one thing —
        // follow someone else's hours — so it skips the marketing copy, the feature list and
        // the role choice entirely and just asks for the pairing code right here. It's also
        // the only screen of its kind: the recorder choice, and every other path that could
        // set this device's role to "recorder", simply isn't offered, so there's no way on
        // this device to start recording, whether by mistake or on purpose.
        if (BuildConfig.VIEWER_ONLY) {
            col.addView(label("أدخل رمز الربط للمتابعة", 14.5f, cOnSurfaceVariant).also {
                it.setPadding(0, 0, 0, dp(22))
            })
            val input = EditText(this)
            input.hint = L.t("رمز الربط")
            input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            input.background = rounded(cChipBg, 12)
            input.setPadding(dp(14), dp(12), dp(14), dp(12))
            col.addView(input, lin(MATCH, WRAP))
            col.addView(outlinedButton(R.drawable.ic_eye, L.t("متابعة")) {
                val code = input.text.toString().trim()
                if (code.isNotEmpty()) {
                    Room.setup(this, "viewer", code)
                    Sync.start(this, db) { runOnUiThread { refresh?.invoke() } }
                    showMain()
                }
            }, lin(MATCH, WRAP).also { it.topMargin = dp(14) })

            setRoot(sv)
            return
        }

        col.addView(label("تتبّع ساعات شغلك بسهولة، وشاركها مباشرة مع جهاز ثاني.", 14.5f, cOnSurfaceVariant).also {
            it.setPadding(0, 0, 0, dp(26))
        })

        val features = listOf(
            "جدول أسبوعي واضح لساعاتك",
            "مزامنة فورية بين جهازين",
            "نسخة احتياطية تلقائية يوميًا"
        )
        for (f in features) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(5), 0, dp(5))
            row.addView(icon(R.drawable.ic_check_circle, 18), lin(WRAP, WRAP).also { it.marginEnd = dp(10) })
            row.addView(label(f, 13.5f, cOnSurfaceVariant))
            col.addView(row)
        }

        col.addView(label("اختر طريقة الاستخدام", 13f, cOnSurfaceMuted, true).also {
            it.setPadding(0, dp(28), 0, dp(10))
        })

        col.addView(choiceCard(
            R.drawable.ic_record_dot, "هذا الجهاز يسجّل الساعات",
            "أنت من يضيف الساعات، ويولّد رمز ربط لجهاز ثاني"
        ) {
            // After a reinstall this device may already have a room code from before (e.g.
            // from Settings > "رمز الربط", or just remembered) — asking first avoids silently
            // minting a brand-new, empty room and stranding whatever was recorded under the
            // old code.
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("رمز الربط"))
                .setMessage(L.t("هل لديك رمز ربط سابق تريد المتابعة عليه، أم تريد رمزاً جديداً؟"))
                .setPositiveButton(L.t("رمز جديد")) { _, _ ->
                    val code = Room.newCode()
                    Room.setup(this, "recorder", code)
                    Sync.start(this, db) { runOnUiThread { refresh?.invoke() } }
                    BackupWorker.schedule(this)
                    showMain()
                    showCodeDialog(code)
                }
                .setNegativeButton(L.t("لدي رمز سابق")) { _, _ -> showEnterCode(asRecorder = true) }
                .show()
        }, lin(MATCH, WRAP))

        col.addView(choiceCard(
            R.drawable.ic_eye, "متابعة فقط",
            "تشوف الساعات أول بأول بدون تعديل"
        ) {
            showEnterCode(asRecorder = false)
        }, lin(MATCH, WRAP).also { it.topMargin = dp(10) })

        setRoot(sv)
    }

    private fun showEnterCode(asRecorder: Boolean = false) {
        val input = EditText(this)
        input.hint = L.t("رمز الربط")
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(L.t("رمز الربط"))
            .setView(input)
            .setPositiveButton(L.t("حفظ")) { _, _ ->
                val code = input.text.toString().trim()
                if (code.isNotEmpty()) {
                    Room.setup(this, if (asRecorder) "recorder" else "viewer", code)
                    Sync.start(this, db) { runOnUiThread { refresh?.invoke() } }
                    if (asRecorder) BackupWorker.schedule(this)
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

    // ---------- main shell ----------

    private fun setRoot(v: View) {
        rootView.removeAllViews()
        rootView.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun topBar(): View {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setBackgroundColor(cSurface)
        bar.setPadding(dp(18), dp(14), dp(18), dp(14))
        bar.elevation = dp(2).toFloat()

        val brandWrap = FrameLayout(this)
        val brandBg = View(this)
        brandBg.background = rounded(cChipBg, 10)
        brandWrap.addView(brandBg, FrameLayout.LayoutParams(dp(30), dp(30)))
        brandWrap.addView(icon(R.drawable.ic_clock, 16, cChipText), FrameLayout.LayoutParams(dp(16), dp(16)).also { it.gravity = Gravity.CENTER })
        bar.addView(brandWrap, lin(WRAP, WRAP).also { it.marginEnd = dp(10) })

        bar.addView(label(getString(R.string.app_name), 18f, cOnSurface, true), lin(0, WRAP, 1f))

        val roleText = if (Room.isRecorder(this)) L.t("جهاز التسجيل") else L.t("متابعة فقط")
        val roleBadge = badge(roleText, cChipBg, cChipText)
        rippleBg(roleBadge)
        roleBadge.setOnClickListener { tab = 2; showMain() }
        bar.addView(roleBadge, lin(WRAP, WRAP).also { it.marginEnd = dp(10) })

        val langBtn = icon(R.drawable.ic_globe, 20, cOnSurfaceVariant)
        val langWrap = FrameLayout(this)
        langWrap.addView(langBtn, FrameLayout.LayoutParams(dp(20), dp(20)).also { it.gravity = Gravity.CENTER })
        langWrap.setPadding(dp(6), dp(6), dp(6), dp(6))
        rippleBg(langWrap)
        langWrap.setOnClickListener {
            L.set(this, L.next())
            rootView.layoutDirection = L.dir()
            showMain()
        }
        bar.addView(langWrap, lin(WRAP, WRAP))
        return bar
    }

    private fun showMain() {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL

        outer.addView(topBar(), lin(MATCH, WRAP))

        val content = FrameLayout(this)
        outer.addView(content, lin(MATCH, 0, 1f))

        val nav = BottomNavigationView(this)
        nav.setBackgroundColor(cSurface)
        nav.elevation = dp(4).toFloat()
        nav.itemIconTintList = androidx.core.content.res.ResourcesCompat.getColorStateList(resources, R.color.nav_item_color, theme)
        nav.itemTextColor = androidx.core.content.res.ResourcesCompat.getColorStateList(resources, R.color.nav_item_color, theme)
        nav.inflateMenu(R.menu.bottom_nav_menu)
        nav.menu.findItem(R.id.nav_hours).title = L.t("الساعات")
        nav.menu.findItem(R.id.nav_reports).title = L.t("التقارير")
        nav.menu.findItem(R.id.nav_settings).title = L.t("الإعدادات")
        nav.selectedItemId = when (tab) { 0 -> R.id.nav_hours; 1 -> R.id.nav_reports; else -> R.id.nav_settings }
        nav.setOnItemSelectedListener {
            tab = when (it.itemId) { R.id.nav_hours -> 0; R.id.nav_reports -> 1; else -> 2 }
            body(content)
            true
        }
        outer.addView(nav, lin(MATCH, WRAP))
        setRoot(outer)

        refresh = { body(content) }
        body(content)
    }

    private fun body(content: FrameLayout) {
        content.removeAllViews()
        when (tab) {
            0 -> content.addView(buildHours(), FrameLayout.LayoutParams(MATCH, MATCH))
            1 -> content.addView(buildReports(), FrameLayout.LayoutParams(MATCH, MATCH))
            else -> content.addView(buildSettings(), FrameLayout.LayoutParams(MATCH, MATCH))
        }
    }

    // ---------- hours (weekly) ----------

    private fun weekNav(): View {
        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.gravity = Gravity.CENTER_VERTICAL

        val prevWrap = FrameLayout(this)
        prevWrap.addView(icon(R.drawable.ic_chevron_left, 20), FrameLayout.LayoutParams(dp(20), dp(20)).also { it.gravity = Gravity.CENTER })
        prevWrap.setPadding(dp(10), dp(10), dp(10), dp(10))
        rippleBg(prevWrap)
        prevWrap.setOnClickListener { weekStart.add(Calendar.DAY_OF_YEAR, -7); refresh?.invoke() }

        val nextWrap = FrameLayout(this)
        nextWrap.addView(icon(R.drawable.ic_chevron_right, 20), FrameLayout.LayoutParams(dp(20), dp(20)).also { it.gravity = Gravity.CENTER })
        nextWrap.setPadding(dp(10), dp(10), dp(10), dp(10))
        rippleBg(nextWrap)
        nextWrap.setOnClickListener { weekStart.add(Calendar.DAY_OF_YEAR, 7); refresh?.invoke() }

        val weekEnd = weekStart.clone() as Calendar
        weekEnd.add(Calendar.DAY_OF_YEAR, 6)
        val disp = SimpleDateFormat("dd/MM", Locale.US)
        val rangeLbl = label(disp.format(weekStart.time) + " – " + disp.format(weekEnd.time), 16f, cOnSurface, true)
        rangeLbl.gravity = Gravity.CENTER

        nav.addView(prevWrap, lin(WRAP, WRAP))
        nav.addView(rangeLbl, lin(0, WRAP, 1f))
        nav.addView(nextWrap, lin(WRAP, WRAP))

        if (!isCurrentWeek()) {
            val todayBtn = secondary("هذا الأسبوع") { weekStart = mondayOf(Calendar.getInstance()); refresh?.invoke() }
            todayBtn.textSize = 12.5f
            todayBtn.setPadding(dp(12), dp(7), dp(12), dp(7))
            nav.addView(todayBtn, lin(WRAP, WRAP).also { it.marginStart = dp(8) })
        }
        return nav
    }

    private fun isCurrentWeek(): Boolean {
        val now = mondayOf(Calendar.getInstance())
        val key = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return key.format(now.time) == key.format(weekStart.time)
    }

    private fun dayCard(dateKey: String, e: Entry, dur: Int, disp: SimpleDateFormat, dayIdx: Int): View {
        val cardBody = card()
        cardBody.strokeColor = if (dur >= 0) cSuccess else cOutline
        cardBody.strokeWidth = dp(1)

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14), dp(12), dp(14), dp(12))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val day = weekStart.clone() as Calendar
        day.add(Calendar.DAY_OF_YEAR, dayIdx)
        head.addView(label(L.dayName(dayIdx) + "  ·  " + disp.format(day.time), 15f, cOnSurface, true), lin(0, WRAP, 1f))
        if (dur >= 0) {
            head.addView(badge(hm(dur), cSuccessBg, cSuccess))
        } else {
            head.addView(label("—", 14f, cOnSurfaceMuted))
        }
        if (Room.isRecorder(this)) {
            head.addView(icon(if (L.isAr()) R.drawable.ic_chevron_left else R.drawable.ic_chevron_right, 15, cOnSurfaceMuted), lin(WRAP, WRAP).also { it.marginStart = dp(8) })
        }
        col.addView(head)

        val info = label(
            (if (e.arrival >= 0) L.t("الحضور") + " " + hm(e.arrival) else L.t("الحضور") + " —") + "    " +
                (if (e.departure >= 0) L.t("الانصراف") + " " + hm(e.departure) else L.t("الانصراف") + " —") +
                (if (e.breakMin > 0) "    " + L.t("الاستراحة (د)") + " " + e.breakMin else ""),
            12.5f, cOnSurfaceVariant
        )
        info.setPadding(0, dp(7), 0, 0)
        col.addView(info)

        if (e.comment.isNotEmpty()) {
            col.addView(label(e.comment, 12f, cOnSurfaceMuted).also { it.setPadding(0, dp(5), 0, 0) })
        }

        cardBody.addView(col)
        if (Room.isRecorder(this)) {
            rippleBg(cardBody)
            cardBody.setOnClickListener { showEditDay(dateKey) }
        }
        return cardBody
    }

    private fun buildHours(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(24))
        sv.addView(col)

        col.addView(weekNav(), lin(MATCH, WRAP))

        val key = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val disp = SimpleDateFormat("dd/MM", Locale.US)
        var totalMin = 0
        for (i in 0..6) {
            val day = weekStart.clone() as Calendar
            day.add(Calendar.DAY_OF_YEAR, i)
            val dateKey = key.format(day.time)
            val e = db.get(dateKey) ?: Entry(dateKey)
            val dur = e.durationMin()
            if (dur > 0) totalMin += dur
            col.addView(dayCard(dateKey, e, dur, disp, i), lin(MATCH, WRAP).also { it.topMargin = dp(10) })
        }

        col.addView(totalCard(L.t("الإجمالي"), hm(totalMin)), lin(MATCH, WRAP).also { it.topMargin = dp(18) })

        return sv
    }

    private fun totalCard(title: String, value: String): View {
        val c = card()
        c.strokeColor = cPrimary
        c.setCardBackgroundColor(cChipBg)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(18), dp(16), dp(18), dp(16))
        row.addView(icon(R.drawable.ic_clock, 24, cChipText), lin(WRAP, WRAP).also { it.marginEnd = dp(12) })
        row.addView(label(title, 14.5f, cChipText, true), lin(0, WRAP, 1f))
        row.addView(label(value, 22f, cOnSurface, true))
        c.addView(row)
        return c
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

    private fun segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit): View {
        val holder = LinearLayout(this)
        holder.orientation = LinearLayout.HORIZONTAL
        holder.background = rounded(cSurfaceVariant, 14)
        holder.setPadding(dp(3), dp(3), dp(3), dp(3))
        for ((i, opt) in options.withIndex()) {
            val seg = label(opt, 13.5f, if (i == selected) cOnPrimary else cOnSurfaceVariant, i == selected)
            seg.gravity = Gravity.CENTER
            seg.setPadding(0, dp(9), 0, dp(9))
            if (i == selected) seg.background = rounded(cPrimary, 11)
            seg.setOnClickListener { onSelect(i) }
            holder.addView(seg, lin(0, WRAP, 1f).also { if (i > 0) it.marginStart = dp(2) })
        }
        return holder
    }

    private fun buildReports(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(24))
        sv.addView(col)

        col.addView(segmented(listOf(L.t("أسبوع"), L.t("شهر"), L.t("سنة")), reportMode) {
            reportMode = it; refresh?.invoke()
        }, lin(MATCH, WRAP))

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

        val periodLbl = label(disp.format(from.time) + " – " + disp.format(to.time), 13.5f, cOnSurfaceMuted)
        periodLbl.gravity = Gravity.CENTER
        periodLbl.setPadding(0, dp(12), 0, dp(14))
        col.addView(periodLbl)

        val entries = db.range(key.format(from.time), key.format(to.time)).filter { it.durationMin() >= 0 }
            .sortedByDescending { it.date }
        var total = 0

        // In Year mode, one row per month (its total hours) reads far better than every
        // single day of the year listed out — Week/Month keep the per-day breakdown.
        data class Row(val label: String, val dur: Int)
        val rows: List<Row> = if (reportMode == 2) {
            val byMonth = LinkedHashMap<String, Int>() // "yyyy-MM" -> total minutes
            for (e in entries) {
                val mk = e.date.substring(0, 7) // "yyyy-MM"
                byMonth[mk] = (byMonth[mk] ?: 0) + e.durationMin()
            }
            byMonth.entries.sortedByDescending { it.key }.map { (mk, dur) ->
                val month = mk.substring(5, 7).toInt() - 1
                val year = mk.substring(0, 4)
                Row("${L.monthName(month)} $year", dur)
            }
        } else {
            entries.map { Row(it.date, it.durationMin()) }
        }
        total = entries.sumOf { it.durationMin() }
        val maxDur = (rows.maxOfOrNull { it.dur } ?: 0).coerceAtLeast(60)

        if (rows.isEmpty()) {
            val empty = card()
            val t = label("لا توجد بيانات بهذه الفترة", 13.5f, cOnSurfaceMuted)
            t.gravity = Gravity.CENTER
            t.setPadding(dp(16), dp(28), dp(16), dp(28))
            empty.addView(t)
            col.addView(empty, lin(MATCH, WRAP))
        } else {
            val listCard = card()
            val listCol = LinearLayout(this)
            listCol.orientation = LinearLayout.VERTICAL
            for ((i, r) in rows.withIndex()) {
                val dur = r.dur
                val row = LinearLayout(this)
                row.orientation = LinearLayout.VERTICAL
                row.setPadding(dp(14), dp(10), dp(14), dp(10))

                val top = LinearLayout(this)
                top.orientation = LinearLayout.HORIZONTAL
                top.addView(label(r.label, 13f, cOnSurface, true), lin(0, WRAP, 1f))
                top.addView(label(hm(dur), 13f, cOnSurfaceVariant, true))
                row.addView(top)

                val track = FrameLayout(this)
                track.background = rounded(cSurfaceVariant, 4)
                val fillWidthFrac = dur.toFloat() / maxDur.toFloat()
                val fill = View(this)
                fill.background = rounded(cPrimary, 4)
                track.addView(fill, FrameLayout.LayoutParams(0, dp(7)))
                row.addView(track, lin(MATCH, dp(7)).also { it.topMargin = dp(8) })
                track.post {
                    val w = (track.width * fillWidthFrac).toInt().coerceAtLeast(dp(7))
                    fill.layoutParams = FrameLayout.LayoutParams(w, dp(7))
                }

                listCol.addView(row)
                if (i < rows.size - 1) listCol.addView(divider(), lin(MATCH, dp(1)).also { it.marginStart = dp(14) })
            }
            listCard.addView(listCol)
            col.addView(listCard, lin(MATCH, WRAP))
        }

        // Only in Year mode: each row is already a month's own total, so a grand total
        // underneath was just a duplicate number, not new information.
        if (reportMode != 2) {
            col.addView(totalCard(L.t("الإجمالي"), hm(total)), lin(MATCH, WRAP).also { it.topMargin = dp(16) })
        }

        return sv
    }

    // ---------- settings ----------

    private fun buildSettings(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(4), dp(16), dp(28))
        sv.addView(col)

        col.addView(sectionHeader("الحساب"))
        val accountRows = mutableListOf(
            iconRow(
                if (Room.isRecorder(this)) R.drawable.ic_record_dot else R.drawable.ic_eye,
                L.t("الدور"),
                if (Room.isRecorder(this)) L.t("جهاز التسجيل") else L.t("متابعة فقط")
            )
        )
        if (Room.isRecorder(this)) {
            accountRows.add(iconRow(R.drawable.ic_link, L.t("رمز الربط"), Room.code(this), true) { showCodeDialog(Room.code(this)) })
        }
        accountRows.add(iconRow(R.drawable.ic_trash, L.t("تغيير الربط"), null, false, danger = true) {
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setMessage(L.t("متابعة؟"))
                .setPositiveButton(L.t("حذف")) { _, _ -> Room.clear(this); showSetup() }
                .setNegativeButton(L.t("إلغاء"), null)
                .show()
        })
        col.addView(groupCard(accountRows), lin(MATCH, WRAP))

        col.addView(sectionHeader("التفضيلات"))
        col.addView(groupCard(listOf(
            iconRow(R.drawable.ic_globe, L.t("اللغة"), L.name(), true) {
                L.set(this, L.next())
                rootView.layoutDirection = L.dir()
                showMain()
            }
        )), lin(MATCH, WRAP))

        col.addView(sectionHeader(L.t("النسخ الاحتياطي")))
        val lastBackup = Backup.lastBackupTime(this)
        col.addView(groupCard(listOf(
            iconRow(
                R.drawable.ic_cloud, L.t("آخر نسخة"),
                if (lastBackup > 0) SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date(lastBackup)) else L.t("لا توجد نسخة بعد")
            )
        )), lin(MATCH, WRAP))

        val backupBtns = LinearLayout(this)
        backupBtns.orientation = LinearLayout.HORIZONTAL
        val backupNowBtn = outlinedButton(R.drawable.ic_sync, L.t("نسخ احتياطي الآن")) {
            Thread {
                Backup.run(this, db)
                runOnUiThread { toast("تم الحفظ"); showMain() }
            }.start()
        }
        val shareBtn = outlinedButton(R.drawable.ic_share, L.t("مشاركة آخر نسخة")) {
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
        }
        backupBtns.addView(backupNowBtn, lin(0, WRAP, 1f))
        backupBtns.addView(shareBtn, lin(0, WRAP, 1f).also { it.marginStart = dp(10) })
        col.addView(backupBtns, lin(MATCH, WRAP).also { it.topMargin = dp(10) })

        // The one recovery path that doesn't depend on the pairing code or Firestore at all —
        // restoring straight from a backup file someone shared or saved earlier (even from a
        // now-deleted install of this same app).
        col.addView(outlinedButton(R.drawable.ic_sync, L.t("استعادة من ملف")) { launchRestorePicker() },
            lin(MATCH, WRAP).also { it.topMargin = dp(10) })

        if (Room.isRecorder(this)) {
            col.addView(sectionHeader("منطقة الخطر"))
            col.addView(groupCard(listOf(
                iconRow(R.drawable.ic_trash, L.t("حذف كل البيانات"), null, false, danger = true) {
                    AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setMessage(L.t("متابعة؟"))
                        .setPositiveButton(L.t("حذف")) { _, _ ->
                            db.clearAll()
                            toast("تم الحذف")
                            showMain()
                        }
                        .setNegativeButton(L.t("إلغاء"), null)
                        .show()
                }
            )), lin(MATCH, WRAP))
        }

        return sv
    }

    private fun outlinedButton(iconRes: Int, text: String, onClick: () -> Unit): View {
        val b = LinearLayout(this)
        b.orientation = LinearLayout.HORIZONTAL
        b.gravity = Gravity.CENTER
        b.background = rounded(cChipBg, 14)
        b.setPadding(dp(12), dp(12), dp(12), dp(12))
        b.addView(icon(iconRes, 16, cChipText), lin(WRAP, WRAP).also { it.marginEnd = dp(8) })
        b.addView(label(text, 13f, cChipText, true))
        b.setOnClickListener { onClick() }
        return b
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
