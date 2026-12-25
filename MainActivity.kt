package iq.samawah.dawam

import android.app.*
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.graphics.pdf.PdfDocument
import android.os.*
import android.view.View
import android.widget.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.*
import org.json.*
import java.time.*

typealias Doc = Map<String, Any?>
fun Doc.s(k: String) = this[k]?.toString() ?: ""

class MainActivity : Activity() {
    // معرّفات الحسابات (User UID) من Firebase
    private val roles = mapOf("6yCyCXLhyCTvHPZ35xLLNfUMUxD2" to "mgr", "7M9OZ85DH0TYx1BZ8bCevRLxwhQ2" to "hr", "cMkjaBc7ywSJoxVc1hqgoO8fW0n2" to "it")
    private val titles = mapOf("hr" to "مسؤول الموظفين", "mgr" to "القائمقام", "it" to "معاون مدير الإدارة")
    private val slots = listOf("09:00", "12:00", "14:00")
    private val cols = listOf("emps", "leaves", "exits", "moves", "att", "reports")
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val fs by lazy { FirebaseFirestore.getInstance() }
    private val db = mutableMapOf<String, List<Doc>>()
    private val pending = mutableSetOf<String>()
    private val sent = mutableSetOf<String>()
    private var subs = listOf<ListenerRegistration>()
    private var me = ""
    private var tab = ""
    private var dirty = false
    private var output = ByteArray(0)
    private lateinit var head: TextView
    private lateinit var nav: LinearLayout
    private lateinit var body: LinearLayout
    private val timer = Handler(Looper.getMainLooper())
    private val tick = object : Runnable { override fun run() { autoClose(); timer.postDelayed(this, 30000) } }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        head = TextView(this).apply { textSize = 18f; setPadding(30, 30, 30, 30); setTextColor(Color.WHITE); setBackgroundColor(0xff123c46.toInt()) }
        nav = LinearLayout(this).apply { setPadding(dp(8), dp(4), dp(8), 0) }
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24); setBackgroundColor(0xffeef2f1.toInt()) }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL; fitsSystemWindows = true
            setBackgroundColor(0xffeef2f1.toInt())
            addView(head); addView(View(context).apply { setBackgroundColor(0xffb8892e.toInt()) }, LinearLayout.LayoutParams(-1, dp(4))); addView(HorizontalScrollView(context).apply { addView(nav) })
            addView(ScrollView(context).apply { addView(body) })
        })
        auth.addAuthStateListener { start() }
        tick.run()
    }

    private fun start() {
        subs.forEach { it.remove() }; db.clear(); pending.clear()
        me = roles[auth.currentUser?.uid] ?: ""
        if (me == "") { login(); return }
        go("الرئيسية")
        subs = cols.map { c -> fs.collection(c).addSnapshotListener(MetadataChanges.INCLUDE) { q, e ->
            if (e != null) toast("خطأ: ${e.message}")
            if (q != null) {
                db[c] = q.documents.map { it.data ?: emptyMap() }
                if (q.metadata.hasPendingWrites()) pending.add(c) else pending.remove(c)
                autoClose()
                if (!dirty && tab != "report") go(tab)
            }
        } }
    }

    private fun list(c: String) = db[c] ?: emptyList()
    private fun staff() = list("emps").filter { it["gone"] != true }
    private fun name(id: String) = list("emps").find { it.s("id") == id }?.s("name") ?: "محذوف"
    private fun today() = LocalDate.now().toString()
    private fun clock() = LocalTime.now().toString().take(5)
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    private fun put(c: String, d: Doc) {
        val id = d.s("id").ifEmpty { System.currentTimeMillis().toString() }
        fs.collection(c).document(id).set(d + ("id" to id)).addOnFailureListener { toast("تعذر الحفظ: ${it.message}") }
    }
    private fun onLeave(id: String, day: String = today()) = list("leaves").find {
        it.s("emp") == id && it.s("type") != "زمنية" && it.s("from") <= day && it.s("to") >= day }
    private fun used(id: String, month: YearMonth, all: List<Doc>) = all.filter { it.s("emp") == id }.sumOf { l ->
        if (l.s("type") == "زمنية") { if (l.s("from").startsWith(month.toString())) l.s("hours").toDouble() / 7 else 0.0 }
        else if (l.s("type") == "يومية") generateSequence(LocalDate.parse(l.s("from"))) { it.plusDays(1) }
            .takeWhile { it.toString() <= l.s("to") }.count { YearMonth.from(it) == month }.toDouble()
        else 0.0
    }
    private fun quota(e: Doc) = if (e.s("sex") == "f") 4 else 3

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private fun box(color: Long, line: Long = color) = GradientDrawable().apply { setColor(color.toInt()); cornerRadius = dp(12).toFloat(); setStroke(dp(1), line.toInt()) }
    private fun gap(w: Int = -1, weight: Float = 0f) = LinearLayout.LayoutParams(w, -2, weight).apply { setMargins(dp(4), dp(5), dp(4), dp(5)) }
    private fun text(t: String) = TextView(this).apply {
        text = t; textSize = 16f; setTextColor(0xff14252b.toInt()); setLineSpacing(0f, 1.25f)
        background = box(0xffffffff, 0xffc9d8d5); setPadding(dp(14), dp(12), dp(14), dp(12)); body.addView(this, gap()) }
    private fun button(t: String, p: LinearLayout = body, f: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; stateListAnimator = null; setTextColor(Color.WHITE); setPadding(dp(16), dp(8), dp(16), dp(8))
        background = box(if (t.startsWith("حذف") || t == "خروج") 0xffa63d3d else if (t == tab) 0xffb8892e else 0xff176b5b)
        setOnClickListener { f() }; p.addView(this, gap(if (p === body) -1 else -2)) }
    private fun input(h: String, type: Int = 1) = EditText(this).apply {
        hint = h; inputType = type; background = box(0xffffffff, 0xff9fb2b4); setPadding(dp(14), dp(12), dp(14), dp(12))
        setOnFocusChangeListener { _, _ -> dirty = true }; body.addView(this, gap()) }
    private fun choose(items: List<String>) = Spinner(this).apply {
        adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, items)
        background = box(0xffffffff, 0xff9fb2b4); setPadding(dp(8), dp(8), dp(8), dp(8))
        setOnTouchListener { _, _ -> dirty = true; false }; body.addView(this, gap()) }
    private fun tiles(items: List<Triple<String, Long, () -> Unit>>) = items.chunked(2).forEach { pair ->
        val row = LinearLayout(this); body.addView(row)
        pair.forEach { (label, color, f) -> row.addView(TextView(this).apply {
            text = label; textSize = 18f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); minHeight = dp(96)
            background = box(color); setOnClickListener { f() } }, gap(0, 1f)) }
    }
    private fun home(tabs: List<String>) {
        val out = list("exits").count { it.s("back") == "" } + list("moves").count { it.s("back") == "" }
        text("اليوم ${today()}")
        tiles(listOf("${staff().size}\nعدد الموظفين" to "الموظفون", "${staff().count { onLeave(it.s("id")) != null }}\nمجاز اليوم" to "الموظفون",
            "$out\nخارج الدائرة" to "الخروج", "${list("reports").count { it["seen"] != true }}\nمطالعة غير مقروءة" to "المطالعات")
            .map { (label, t) -> Triple(label, 0xff123c46L) { go(t) } })
        text("الأقسام")
        val icons = mapOf("الموظفون" to "👥", "الإجازات" to "🗓️", "الغياب" to "✅", "الخروج" to "🚪", "حركة اللجان" to "🚗", "المطالعات" to "📄", "النظام" to "⚙️")
        tiles(tabs.map { t -> Triple("${icons[t]}\n$t", 0xff176b5bL) { go(t) } })
    }
    private fun date(label: String): () -> String {
        var v = today()
        lateinit var b: Button
        b = button("$label: $v") {
            dirty = true
            val d = LocalDate.parse(v)
            DatePickerDialog(this, { _, y, m, day -> v = LocalDate.of(y, m + 1, day).toString(); b.text = "$label: $v" }, d.year, d.monthValue - 1, d.dayOfMonth).show()
        }
        return { v }
    }
    private fun confirm(t: String, f: () -> Unit) { AlertDialog.Builder(this).setMessage(t).setPositiveButton("نعم") { _, _ -> f() }.setNegativeButton("لا", null).show() }

    private fun login() {
        nav.removeAllViews(); body.removeAllViews(); head.text = "قائمقامية قضاء السماوة"
        text("نظام حضور وإجازات الموظفين\nسجّل الدخول بحسابك"); val u = input("البريد", 33); val p = input("كلمة السر", 129)
        button("دخول") { if (u.text.isNotBlank() && p.text.isNotBlank()) auth.signInWithEmailAndPassword(u.text.toString().trim(), p.text.toString()).addOnFailureListener { toast("تعذر الدخول") } }
        button("نسيت كلمة السر") { if (u.text.isNotBlank()) auth.sendPasswordResetEmail(u.text.toString().trim()).addOnSuccessListener { toast("أرسلنا رابطاً إلى بريدك") } }
    }

    private fun go(t: String) {
        tab = t; dirty = false; body.removeAllViews(); nav.removeAllViews()
        head.text = "قائمقامية السماوة - ${titles[me]}" + if (pending.isEmpty()) "" else " (بانتظار المزامنة)"
        val tabs = when (me) { "hr" -> listOf("الموظفون", "الإجازات", "الغياب", "الخروج", "حركة اللجان", "المطالعات")
            "mgr" -> listOf("المطالعات", "الموظفون", "الخروج", "حركة اللجان") else -> listOf("الموظفون", "المطالعات", "الخروج", "حركة اللجان", "النظام") }
        if (t != "الرئيسية") button("الرئيسية", nav) { go("الرئيسية") }
        button("خروج", nav) { confirm("تسجيل الخروج؟") { auth.signOut() } }
        if (t != "الرئيسية") text(t)
        when (t) {
            "الرئيسية" -> home(tabs)
            "الموظفون" -> employees()
            "الإجازات" -> leaves()
            "الغياب" -> attendance()
            "الخروج" -> log("exits", staff())
            "حركة اللجان" -> log("moves", staff().filter { it.s("com") != "" })
            "المطالعات" -> list("reports").reversed().forEach { r -> button("${r.s("date")} سجل ${r.s("time")}" + if (r["seen"] == true) "" else " (جديدة)") { report(r) } }
            "النظام" -> button("تصدير نسخة احتياطية") {
                val j = JSONObject(); cols.forEach { c -> j.put(c, JSONArray(list(c).map { m -> JSONObject().also { o -> m.forEach { (k, v) -> o.put(k, JSONObject.wrap(v)) } } })) }
                save("backup.json", "application/json", j.toString().toByteArray()) }
        }
    }

    private fun employees() {
        if (me != "mgr") {
            val n = input("اسم الموظف"); val sex = choose(listOf("موظف", "موظفة")); val com = choose(listOf("بدون لجنة", "عضو لجنة", "رئيس لجنة"))
            button("إضافة") { if (n.text.isNotBlank()) { put("emps", mapOf("name" to n.text.toString().trim(), "sex" to if (sex.selectedItemPosition == 1) "f" else "m",
                "com" to if (com.selectedItemPosition == 0) "" else com.selectedItem.toString())); go(tab) } }
        }
        staff().forEach { e ->
            val id = e.s("id"); val l = onLeave(id); val left = quota(e) - used(id, YearMonth.now(), list("leaves"))
            text("${e.s("name")} ${e.s("com")}\n" + (if (l != null) "متمتع بالاجازة (${l.s("type")}) لغاية ${l.s("to")}" else "غير مجاز") +
                "\n" + (if (left > 0.01) "لديه رصيد: %.2f يوم".format(left) else "لا يوجد رصيد") + "\nعدد الإجازات المأخوذة: ${list("leaves").count { it.s("emp") == id }}")
            if (me != "mgr") button("حذف ${e.s("name")}") { confirm("حذف الموظف؟") { put("emps", e + ("gone" to true)) } }
        }
    }

    private fun leaves() {
        val es = staff(); val who = choose(es.map { it.s("name") })
        val type = choose(listOf("يومية", "زمنية", "مرضية", "اجازة 21 يوم", "اجازة سنة", "امومة"))
        val from = date("من"); val to = date("إلى"); val hours = input("عدد الساعات (للزمنية)", 2)
        button("تسجيل الإجازة") {
            val e = es.getOrNull(who.selectedItemPosition) ?: return@button
            val id = e.s("id"); val t = type.selectedItem.toString(); val start = LocalDate.parse(from())
            val end = when (t) { "اجازة 21 يوم" -> start.plusDays(20).toString(); "اجازة سنة" -> start.plusYears(1).minusDays(1).toString(); "زمنية" -> from(); else -> to() }
            val h = hours.text.toString().toIntOrNull() ?: 0
            val new: Doc = mapOf("emp" to id, "type" to t, "from" to from(), "to" to end, "hours" to h.toString())
            val after = list("leaves") + new
            when {
                t == "امومة" && e.s("sex") != "f" -> toast("الأمومة للموظفات فقط")
                t == "زمنية" && h !in 1..6 -> toast("اكتب الساعات من 1 إلى 6")
                end < from() -> toast("تاريخ النهاية غير صحيح")
                list("leaves").any { it.s("emp") == id && it.s("type") != "زمنية" && it.s("from") <= end && it.s("to") >= from() } -> toast("الموظف متمتع بإجازة في هذه المدة")
                (t == "يومية" || t == "زمنية") && listOf(from(), end).any { used(id, YearMonth.from(LocalDate.parse(it)), after) > quota(e) + 0.001 } -> toast("لا يوجد رصيد كافٍ")
                else -> { put("leaves", new); toast("تم التسجيل"); go(tab) }
            }
        }
        list("leaves").reversed().forEach { l ->
            text("${name(l.s("emp"))}: ${l.s("type")}\n${l.s("from")} إلى ${l.s("to")}")
            button("حذف (تصحيح خطأ)") { confirm("حذف الإجازة؟") { fs.collection("leaves").document(l.s("id")).delete() } }
        }
    }

    private fun attendance() {
        val i = slots.indexOfFirst { clock() < it }
        if (i < 0) { text("أقفلت سجلات اليوم"); return }
        val id = "${today()}_$i"
        val old = list("att").find { it.s("id") == id }?.get("ids") as? List<*> ?: emptyList<Any>()
        text("سجل ${i + 1} يقفل ${slots[i]} - أشّر على الغائبين")
        val boxes = staff().filter { onLeave(it.s("id")) == null }.map { e ->
            e.s("id") to CheckBox(this).apply { text = e.s("name"); isChecked = e.s("id") in old; setOnClickListener { dirty = true }; body.addView(this) } }
        button("حفظ السجل") {
            if (clock() >= slots[i]) toast("أقفل السجل") else { put("att", mapOf("id" to id, "ids" to boxes.filter { it.second.isChecked }.map { it.first })); toast("تم الحفظ"); go(tab) }
        }
    }

    private fun log(c: String, people: List<Doc>) {
        if (me == "hr") {
            val who = choose(people.map { it.s("name") }); val why = input(if (c == "exits") "سبب الخروج" else "الوجهة والغرض")
            button("تسجيل") { people.getOrNull(who.selectedItemPosition)?.let { put(c, mapOf("emp" to it.s("id"), "why" to why.text.toString(), "date" to today(), "out" to clock(), "back" to "")); go(tab) } }
        }
        list(c).reversed().forEach { x ->
            text("${name(x.s("emp"))}: ${x.s("why")}\n${x.s("date")} خرج ${x.s("out")} " + if (x.s("back") == "") "ولم يرجع" else "ورجع ${x.s("back")}")
            if (me == "hr" && x.s("back") == "") button("تسجيل رجوع") { put(c, x + ("back" to clock())) }
        }
    }

    // المطالعة يصدرها هاتف مسؤول الموظفين فقط
    private fun autoClose() {
        if (me != "hr" || db.size < cols.size) return
        val now = LocalDate.now()
        val due = list("att").map { it.s("id") }.toMutableSet()
        if (now.dayOfWeek != DayOfWeek.FRIDAY && now.dayOfWeek != DayOfWeek.SATURDAY && staff().isNotEmpty()) slots.indices.forEach { due.add("${now}_$it") }
        due.forEach { id ->
            val (d, n) = id.split("_"); val time = slots[n.toInt()]
            if ((d < today() || d == today() && clock() >= time) && list("reports").none { it.s("id") == id } && sent.add(id)) {
                val a = list("att").find { it.s("id") == id }
                put("reports", mapOf("id" to id, "date" to d, "time" to time, "marked" to (a != null), "seen" to false,
                    "absent" to (a?.get("ids") as? List<*> ?: emptyList<Any>()).map { name(it.toString()) },
                    "leave" to staff().filter { onLeave(it.s("id"), d) != null }.map { it.s("name") }))
            }
        }
    }

    private fun rows(r: Doc) = (r["absent"] as? List<*> ?: emptyList<Any>()).map { "$it - غائب" } + (r["leave"] as? List<*> ?: emptyList<Any>()).map { "$it - مجاز" }

    private fun report(r: Doc) {
        tab = "report"; body.removeAllViews()
        if (me == "mgr" && r["seen"] != true) fs.collection("reports").document(r.s("id")).update("seen", true)
        val note = if (r["marked"] != true) "لم يتم تأشير هذا السجل قبل إقفاله." else "الموقف حسب التأشير:"
        text("مطالعة الغياب ${r.s("date")} الساعة ${r.s("time")}\n$note\n" + rows(r).joinToString("\n"))
        button("تصدير PDF") { pdf(r, note) }
        button("رجوع") { go("المطالعات") }
    }

    private fun pdf(r: Doc, note: String) {
        val doc = PdfDocument()
        val paint = Paint().apply { textSize = 13f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
        val all = rows(r); val pages = all.chunked(22).ifEmpty { listOf(emptyList()) }
        pages.forEachIndexed { p, part ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, p + 1).create()); val c = page.canvas
            var y = 50f
            fun line(t: String) { c.drawText(t, 555f, y, paint); y += 24f }
            line("جمهورية العراق - قائمقامية قضاء السماوة"); line("م / مطالعة الغياب اليومي"); line("إلى: السيد القائمقام المحترم")
            line("التاريخ: ${r.s("date")}   الساعة: ${r.s("time")}"); line(note); y += 10f
            part.forEachIndexed { i, t ->
                c.drawLine(40f, y - 18f, 555f, y - 18f, paint); line("${p * 22 + i + 1}.  $t") }
            c.drawLine(40f, y - 18f, 555f, y - 18f, paint)
            if (p == pages.lastIndex) { y += 30f; line("توقيع مسؤول الموظفين: ................"); y += 20f; line("توقيع القائمقام: ................") }
            doc.finishPage(page)
        }
        val out = java.io.ByteArrayOutputStream(); doc.writeTo(out); doc.close()
        save("mutalaa-${r.s("id")}.pdf", "application/pdf", out.toByteArray())
    }

    private fun save(file: String, mime: String, data: ByteArray) {
        output = data
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, file), 1)
    }

    override fun onActivityResult(q: Int, result: Int, i: Intent?) {
        val uri = i?.data ?: return
        if (result == RESULT_OK) contentResolver.openOutputStream(uri)?.use { it.write(output); toast("تم حفظ الملف") }
    }
}
