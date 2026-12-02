package dev.ehssan.nextlevel

import android.content.Context
import android.view.View

/** Tiny ar/en/de localization helper, same shape as the other kiosk apps. Arabic is the
 *  source language used as the map's keys and as the fallback when a key is missing. */
object L {
    private var lang = "ar"

    fun load(ctx: Context) {
        lang = ctx.getSharedPreferences("nl_cfg", Context.MODE_PRIVATE).getString("lang", "ar") ?: "ar"
    }

    fun set(ctx: Context, l: String) {
        lang = l
        ctx.getSharedPreferences("nl_cfg", Context.MODE_PRIVATE).edit().putString("lang", l).apply()
    }

    fun next(): String = when (lang) { "ar" -> "en"; "en" -> "de"; else -> "ar" }
    fun name(): String = when (lang) { "ar" -> "العربية"; "en" -> "English"; else -> "Deutsch" }
    fun dir(): Int = if (lang == "ar") View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
    fun isAr(): Boolean = lang == "ar"

    fun t(ar: String): String {
        if (lang == "ar") return ar
        val e = map[ar] ?: return ar
        return if (lang == "de") e[1] else e[0]
    }

    fun pick(ar: String, en: String, de: String) = when (lang) { "ar" -> ar; "en" -> en; else -> de }

    fun dayName(weekday: Int) = pick(
        arrayOf("الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")[weekday],
        arrayOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[weekday],
        arrayOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")[weekday]
    )

    /** month: 0=January..11=December (java.util.Calendar.MONTH convention). */
    fun monthName(month: Int) = pick(
        arrayOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")[month],
        arrayOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")[month],
        arrayOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")[month]
    )

    private val map: Map<String, Array<String>> = mapOf(
        "الساعات" to arrayOf("Hours", "Stunden"),
        "التقارير" to arrayOf("Reports", "Berichte"),
        "الإعدادات" to arrayOf("Settings", "Einstellungen"),
        "اليوم" to arrayOf("Day", "Tag"),
        "الحضور" to arrayOf("Arrival", "Ankunft"),
        "الانصراف" to arrayOf("Departure", "Abfahrt"),
        "الاستراحة (د)" to arrayOf("Break (min)", "Pause (Min)"),
        "المدة" to arrayOf("Duration", "Dauer"),
        "ملاحظة" to arrayOf("Comment", "Kommentar"),
        "الإجمالي" to arrayOf("Total", "Gesamt"),
        "حفظ" to arrayOf("Save", "Speichern"),
        "إلغاء" to arrayOf("Cancel", "Abbrechen"),
        "حذف" to arrayOf("Delete", "Löschen"),
        "تعديل يوم" to arrayOf("Edit day", "Tag bearbeiten"),
        "أسبوع" to arrayOf("Week", "Woche"),
        "شهر" to arrayOf("Month", "Monat"),
        "سنة" to arrayOf("Year", "Jahr"),
        "اللغة" to arrayOf("Language", "Sprache"),
        "متابعة فقط" to arrayOf("View only", "Nur ansehen"),
        "جهاز التسجيل" to arrayOf("Recording device", "Aufzeichnungsgerät"),
        "رمز الربط" to arrayOf("Pairing code", "Kopplungscode"),
        "أدخل رمز الربط للمتابعة" to arrayOf("Enter the pairing code to follow along", "Kopplungscode eingeben, um mitzuverfolgen"),
        "متابعة" to arrayOf("Follow", "Folgen"),
        "نسخ" to arrayOf("Copy", "Kopieren"),
        "تم النسخ" to arrayOf("Copied", "Kopiert"),
        "النسخ الاحتياطي" to arrayOf("Backups", "Sicherungen"),
        "نسخ احتياطي الآن" to arrayOf("Back up now", "Jetzt sichern"),
        "مشاركة آخر نسخة" to arrayOf("Share latest backup", "Letzte Sicherung teilen"),
        "استعادة من ملف" to arrayOf("Restore from file", "Aus Datei wiederherstellen"),
        "هل لديك رمز ربط سابق تريد المتابعة عليه، أم تريد رمزاً جديداً؟" to arrayOf(
            "Do you have an existing pairing code to continue with, or do you want a new one?",
            "Hast du schon einen Kopplungscode, mit dem du weitermachen möchtest, oder willst du einen neuen?"
        ),
        "رمز جديد" to arrayOf("New code", "Neuer Code"),
        "لدي رمز سابق" to arrayOf("I have a code", "Ich habe einen Code"),
        "لا توجد نسخة بعد" to arrayOf("No backup yet", "Noch keine Sicherung"),
        "تم الحفظ" to arrayOf("Saved", "Gespeichert"),
        "حذف كل البيانات" to arrayOf("Delete all data", "Alle Daten löschen"),
        "متابعة؟" to arrayOf("Continue?", "Fortfahren?"),
        "تم الحذف" to arrayOf("Deleted", "Gelöscht"),
        "الدور" to arrayOf("Role", "Rolle"),
        "تغيير الربط" to arrayOf("Change pairing", "Kopplung ändern"),
        "الحساب" to arrayOf("Account", "Konto"),
        "التفضيلات" to arrayOf("Preferences", "Einstellungen"),
        "منطقة الخطر" to arrayOf("Danger zone", "Gefahrenzone"),
        "آخر نسخة" to arrayOf("Last backup", "Letzte Sicherung"),
        "اختر طريقة الاستخدام" to arrayOf("Choose how to use it", "Wähle, wie du es nutzt"),
        "هذا الأسبوع" to arrayOf("This week", "Diese Woche"),
        "لا توجد بيانات بهذه الفترة" to arrayOf("No data for this period", "Keine Daten für diesen Zeitraum"),
        "تتبّع ساعات شغلك بسهولة، وشاركها مباشرة مع جهاز ثاني." to arrayOf(
            "Track your work hours easily, and share them live with a second device.",
            "Verfolge deine Arbeitsstunden einfach und teile sie live mit einem zweiten Gerät."
        ),
        "جدول أسبوعي واضح لساعاتك" to arrayOf("A clear weekly table of your hours", "Eine klare Wochentabelle deiner Stunden"),
        "مزامنة فورية بين جهازين" to arrayOf("Instant sync between two devices", "Sofortige Synchronisierung zwischen zwei Geräten"),
        "نسخة احتياطية تلقائية يوميًا" to arrayOf("Automatic daily backup", "Automatische tägliche Sicherung"),
        "هذا الجهاز يسجّل الساعات" to arrayOf("This device records hours", "Dieses Gerät erfasst die Stunden"),
        "أنت من يضيف الساعات، ويولّد رمز ربط لجهاز ثاني" to arrayOf(
            "You add the hours, and generate a pairing code for a second device",
            "Du trägst die Stunden ein und erzeugst einen Kopplungscode für ein zweites Gerät"
        ),
        "تشوف الساعات أول بأول بدون تعديل" to arrayOf("See hours live, with no editing", "Stunden live sehen, ohne zu bearbeiten"),
        "متابعة فقط — تقدر تشوف الساعات بس ما تقدر تعدّلها" to arrayOf(
            "View only — you can see the hours but can't edit them",
            "Nur Ansicht — du siehst die Stunden, kannst sie aber nicht bearbeiten"
        )
    )
}
