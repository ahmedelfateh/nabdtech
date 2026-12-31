package app.nabd.ext

import app.nabd.*
import app.nabd.ext.App.uiLang
import app.nabd.ext.App.now
import app.nabd.ext.App.p
import app.nabd.ext.App.repo
import app.nabd.ext.App.st
import kotlinx.coroutines.*
import org.w3c.dom.*

/** One story, full page. Follows shared/src/commonMain/kotlin/app/nabd/Reader.kt. */
object Reader {
    private var current: View? = null
    private val bodies = HashMap<String, Body>(); private val translated = HashMap<String, List<Block>>(); private val wantTr = HashSet<String>(); private val trError = HashMap<String, String>()
    private val asks = HashMap<String, MutableList<Pair<String, String>>>(); private val asking = HashSet<String>(); private val question = HashMap<String, String>()
    private var related: Pair<String, List<Article>>? = null; private var progress: E? = null

    fun scrolled() { val s = App.readerScroll; progress?.style?.width = "${if (s.scrollHeight <= s.clientHeight) 100 else (100.0 * s.scrollTop / (s.scrollHeight - s.clientHeight)).toInt()}%" }

    fun draw(v: View) {
        val a = when (v) { is View.Story -> st.articles.firstOrNull { it.id == v.id } }
        if (v != current) { current = v; App.readerScroll.scrollTop = 0.0; if (a != null) start(a) }
        App.swap(App.readerBar) { bar(a) }
        App.swap(App.readerScroll) { if (a == null) expired() else page(a) }
        scrolled()
    }
    private fun start(a: Article) {
        repo.markRead(a.id)
        if (a.id !in bodies) App.launch { bodies[a.id] = repo.body(a); App.render() }
    }

    private fun E.bar(a: Article?) {
        iconButton("back", t("Back", "رجوع")) { App.back() }; add("div", "grow")
        if (a != null) {
            val following = st.settings.stories.any { it.title == a.title }
            iconButton(if (following) "bell" else "bell-off", if (following) t("Stop following story", "إلغاء متابعة القصة") else t("Follow this story", "تابع هذه القصة"), on = following) {
                repo.settings { s -> s.copy(stories = if (following) s.stories.filter { it.title != a.title } else s.stories + StoryFollow(a.title, now())) } }
            saveButton(a)
            iconButton("copy", t("Copy link", "نسخ الرابط")) { p.share(a.title, a.url) }
            iconButton("open", t("Open original", "فتح الأصل")) { p.openUrl(a.url) }
        }
        progress = add("div", "progress")
    }
    private fun E.expired() = empty(t("This story has expired", "انتهت صلاحية هذا الخبر"), t("Older stories are cleared after three weeks unless you save them.", "تُحذف الأخبار القديمة بعد ثلاثة أسابيع ما لم تحفظها."))

    private fun E.page(a: Article) {
        val now = now(); val text = textFor(st, a, uiLang)
        val coverage = st.articles.filter { it.cluster == a.cluster && it.id != a.id && it.sourceName != a.sourceName }.distinctBy { it.sourceName }
        val similar = related?.takeIf { it.first == "${a.id}:${st.articles.size}" }?.second
            ?: related(a, st.articles).filter { c -> coverage.none { it.id == c.id } }.also { related = "${a.id}:${st.articles.size}" to it }
        appendChild(art(a, "cover"))
        add("div", "col") {
            say("h1", "h-m", text.title).also { it.style.marginTop = "18px" }
            add("div") { style.marginTop = "10px"; meta(a, outlets(coverage + a), now) }
            if (a.author.isNotBlank() && a.author != a.sourceName) say("div", "l-m soft", a.author)
            add("div", "topics") { a.topics.mapNotNull(::topic).forEach { tp -> pill(t(tp.en, tp.ar), false, tp.color) { App.f.topic = tp.id; App.go(Tab.Feed) } } }
            add("div", "box") { summary(a, st.settings.autoSummary) }
            if (a.lang != uiLang && st.aiReady) add("div") {
                style.marginTop = "8px"; val key = "${a.id}:$uiLang"; val on = key in wantTr
                button(if (on) t("Show original", "عرض الأصل") else t("Translate full article", "ترجمة المقال كاملاً"), "text", "translate") { if (on) wantTr -= key else { wantTr += key; trError.remove(key) }; App.render() }
                if (on && key !in translated && key !in trError) { loading(32); if (asking.add("tr:$key")) App.launch { try { translated[key] = repo.translated(a, uiLang) } catch (e: Exception) { if (e is CancellationException) throw e; trError[key] = e.message ?: "Error"; wantTr -= key } finally { asking -= "tr:$key"; App.render() } } }
                trError[key]?.let { add("div", "b-s err") { text(it) } }
            }
            val b = bodies[a.id]
            if (b == null) add("div") { style.marginTop = "28px"; loading(44) }
            else {
                val blocks = (if ("${a.id}:$uiLang" in wantTr) translated["${a.id}:$uiLang"] else null) ?: b.blocks
                add("div", "body") { blocks.filterIndexed { i, x -> !(x.type == "img" && i < 3 && a.image != null) && !(i < 2 && x.type == "h" && x.text == a.title) }.forEach { block(it) } }
                if (!b.full) add("div") { style.marginTop = "16px"; add("div", "b-s soft") { text(t("This site only shares a preview here. Open the original to read the rest.", "يشارك هذا الموقع معاينة فقط. افتح الأصل لقراءة الباقي.")) }; add("div", "btns") { button(t("Open original", "فتح الأصل")) { p.openUrl(a.url) } } }
            }
            if (st.aiReady) ask(a)
            if (coverage.isNotEmpty()) { section(t("Same story, other sources", "القصة نفسها في مصادر أخرى")); coverage.forEach { miniRow(it, textFor(st, it, uiLang), now) } }
            if (similar.isNotEmpty()) { section(t("Related news", "أخبار ذات صلة")); similar.forEach { miniRow(it, textFor(st, it, uiLang), now) } }
        }
    }

    private fun Element.block(b: Block) {
        when (b.type) {
            "h" -> say("h3", "", b.text)
            "img" -> add("img") { val img = this as HTMLImageElement; img.alt = b.text; setAttribute("loading", "lazy"); setAttribute("referrerpolicy", "no-referrer"); on("error") { img.remove() }; img.src = b.url }
            "quote" -> say("blockquote", "", b.text)
            "code" -> add("pre") { text(b.text) }
            "li" -> say("div", "li", b.text)
            else -> say("p", "", b.text)
        }
    }

    private fun Element.ask(a: Article) {
        val log = asks.getOrPut(a.id) { mutableListOf() }; val busy = a.id in asking
        fun send() {
            val q = question[a.id].orEmpty().trim(); if (q.isEmpty() || busy) return
            question[a.id] = ""; asking += a.id; App.render()
            App.scope.launch { val r = try { repo.ask(a, q, uiLang) } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "Error" }; log += q to r; asking -= a.id; App.render() }
        }
        section(t("Ask about this article", "اسأل عن هذا المقال"))
        add("div", "qa") { log.forEach { (q, r) -> say("div", "t-s q", q); say("div", "b-m", r) } }
        if (log.isNotEmpty()) button(t("Report a problem with an answer", "أبلغ عن مشكلة في إجابة"), "text") { p.openUrl("https://sanabelapps.com/contact/") }
        if (busy) loading(32)
        add("div", "field") {
            val input = add("input") { setAttribute("data-k", "ask:${a.id}"); setAttribute("placeholder", t("What does this mean for developers?", "ماذا يعني هذا للمطورين؟")); dir = "auto"; asDynamic().value = question[a.id].orEmpty() }
            input.on("input") { question[a.id] = input.asDynamic().value as String }
            input.on("keydown") { e -> if (e.asDynamic().key == "Enter") { e.preventDefault(); send() } }
            iconButton("send", t("Send", "إرسال"), enabled = !busy) { send() }
        }
    }
}
