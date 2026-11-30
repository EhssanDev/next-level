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
        "نسخ" to arrayOf("Copy", "Kopieren"),
        "تم النسخ" to arrayOf("Copied", "Kopiert"),
        "النسخ الاحتياطي" to arrayOf("Backups", "Sicherungen"),
        "نسخ احتياطي الآن" to arrayOf("Back up now", "Jetzt sichern"),
        "مشاركة آخر نسخة" to arrayOf("Share latest backup", "Letzte Sicherung teilen"),
        "لا توجد نسخة بعد" to arrayOf("No backup yet", "Noch keine Sicherung"),
        "تم الحفظ" to arrayOf("Saved", "Gespeichert"),
        "حذف كل البيانات" to arrayOf("Delete all data", "Alle Daten löschen"),
        "متابعة؟" to arrayOf("Continue?", "Fortfahren?"),
        "تم الحذف" to arrayOf("Deleted", "Gelöscht"),
        "الدور" to arrayOf("Role", "Rolle"),
        "تغيير الربط" to arrayOf("Change pairing", "Kopplung ändern")
    )
}
