package app.nabd.ext

import app.nabd.*
import app.nabd.ext.App.uiLang
import app.nabd.ext.App.repo
import app.nabd.ext.App.st
import org.w3c.dom.Element

/** Pieces several screens use, matching shared/src/commonMain/kotlin/app/nabd/Components.kt. */

fun Element.section(title: String, note: String? = null) = add("div", "section") { add("h2", "t-l") { text(title) }; if (note != null) add("div", "b-s soft") { text(note) } }
fun Element.empty(title: String, note: String, action: String? = null, onAction: () -> Unit = {}) = add("div", "empty") {
    appendChild(pulse(false, 1)); add("div", "t-l") { text(title) }; add("div", "b-m soft") { text(note) }
    if (action != null) button(action, action = onAction)
}
fun Element.pill(text: String, on: Boolean, color: Long? = null, action: () -> Unit) = add("button", "pill" + if (on) " on" else "") {
    if (color != null) add("span", "dot") { style.background = "#" + (color and 0xffffff).toString(16).padStart(6, '0') }
    text(text); click(action)
}
fun Element.choice(opts: List<Pair<String, String>>, sel: String, set: (String) -> Unit) = add("div", "wrap") { opts.forEach { (id, n) -> pill(n, id == sel) { set(id) } } }

fun Element.meta(a: Article, sources: Int, now: Long, forYou: Boolean = false) = add("div", "meta l-m") {
    if (forYou) add("span") { label(t("Matches your interests", "يوافق اهتماماتك")); appendChild(icon("spark")) }
    add("span", "src") { text(a.sourceName) }; add("span") { text("·") }; add("span") { text(ago(a.published, now)) }
    if (sources > 1) add("span", "cov l-s") { text(t("$sources sources", "$sources مصادر")) }
}
fun Element.saveButton(a: Article) = iconButton(if (a.saved) "saved" else "save", if (a.saved) t("Remove from saved", "إزالة من المحفوظات") else t("Save", "حفظ"), on = a.saved) { repo.toggleSaved(a.id) }

fun Element.hero(s: Story, text: CardText, now: Long, big: Boolean) = add("button", "hero" + if (big) " big" else "") {
    appendChild(art(s.lead, markTop = true)); add("div", "shade")
    add("div", "text") { say("div", "h-s clamp4", text.title); meta(s.lead, s.sources, now, s.forYou) }
    click { App.open(View.Story(s.lead.id)) }
}

/** Compact story. The arrow opens the summary in place; clicking anywhere else opens the full page. */
fun Element.storyRow(s: Story, text: CardText, now: Long, expandable: Boolean = true) = add("div", "row-card" + (if (s.lead.read) " read" else "") + if (s.lead.id in Parts.open) " open" else "") {
    val a = s.lead; val open = a.id in Parts.open
    add("div", "top") { say("div", "t-m" + if (open) "" else " clamp4", text.title); appendChild(art(a)) }
    if (open && expandable) add("div", "more") { on("click") { it.stopPropagation() }; summary(a, st.settings.autoSummary, compact = true) }
    add("div", "foot") {
        meta(a, s.sources, now, s.forYou); saveButton(a)
        if (expandable) add("span", "expand") { iconButton("expand", if (open) t("Collapse", "طي") else t("Show summary", "عرض الملخص")) { if (open) Parts.open -= a.id else Parts.open += a.id; App.render() } }
    }
    click { App.open(View.Story(a.id)) }
}
fun Element.miniRow(a: Article, text: CardText, now: Long, view: View = View.Story(a.id)) = add("div", "mini") {
    appendChild(art(a)); add("div") { say("div", "t-s clamp3", text.title); meta(a, 1, now) }; click { App.open(view) }
}

/** AI summary with loading, error and finished states. Used in the reader and in expanded rows. */
fun Element.summary(a: Article, auto: Boolean, compact: Boolean = false) = add("div", "sum") {
    val key = "${a.id}:$uiLang"; val d = st.digests[key]; val wanted = auto || key in Parts.asked; val error = Parts.failed[key]
    if (d == null && wanted && st.aiReady && error == null && key !in Parts.pending) {
        Parts.pending += key
        App.launch { try { repo.digest(a, uiLang) } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; Parts.failed[key] = e.message ?: "Error" } finally { Parts.pending -= key; App.render() } }
    }
    when {
        d != null -> {
            say("div", if (compact) "b-m" else "lead", d.summary)
            add("ul", "points b-m") { (if (compact) d.points.take(3) else d.points).forEachIndexed { i, x -> add("li") { dir = "auto"; style.animationDelay = "${i * 80}ms"; text(x) } } }
            if (!compact && d.why.isNotBlank()) add("div", "why") { add("div", "t-s") { text(t("Why it matters", "لماذا يهمك")) }; say("div", "b-m", d.why) }
        }
        error != null -> { add("div", "b-s err") { text(error) }; add("div") { button(t("Try again", "حاول مجدداً"), "text") { Parts.failed.remove(key); Parts.asked += key; App.render() } } }
        wanted && st.aiReady -> { loading(36); add("div", "b-s soft") { text(t("Reading the article and summarising", "جارٍ قراءة المقال وتلخيصه")) } }
        else -> {
            if (compact) textFor(st, a, uiLang).excerpt.let { say("div", "b-m clamp9", it.ifBlank { t("Open the story to read it.", "افتح الخبر لقراءته.") }) }
            if (st.aiReady) add("div") { button(t("Summarise", "لخّص المقال"), "tonal", "spark") { Parts.asked += key; App.render() } }
            else if (!compact) add("div") { button(t("Set up AI summaries", "إعداد الملخصات الذكية"), "text") { App.go(Tab.Settings) } }
        }
    }
}

object Parts {
    /** Expanded story rows */
    val open = HashSet<String>()
    /** Summaries asked for by hand, those being written, and those that failed, by "id:uiLang" */
    val asked = HashSet<String>(); val pending = HashSet<String>(); val failed = HashMap<String, String>()
}
