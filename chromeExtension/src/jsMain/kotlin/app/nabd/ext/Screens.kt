package app.nabd.ext

import app.nabd.*
import app.nabd.ext.App.f
import app.nabd.ext.App.uiLang
import app.nabd.ext.App.now
import app.nabd.ext.App.p
import app.nabd.ext.App.repo
import app.nabd.ext.App.st
import kotlinx.coroutines.*
import org.w3c.dom.*

/** The tabs, following shared/src/commonMain/kotlin/app/nabd/Feed.kt and Screens.kt. */
object Screens {
    fun draw(tab: Tab, into: E) = when (tab) {
        Tab.Feed -> into.feed(); Tab.Brief -> into.brief(); Tab.Following -> into.following()
        Tab.Saved -> into.saved(); Tab.Sources -> into.sources(); Tab.Settings -> into.settings()
    }
    private fun Element.page(title: String, note: String? = null, body: E.() -> Unit) = add("div", "page") {
        add("div") { add("h1", "h-m title") { text(title) }; if (note != null) add("div", "b-m soft") { text(note) } }
        add("div") { body() }
    }
    private fun Element.field(key: String, value: String, placeholder: String, label: String? = null, type: String = "text", multiline: Boolean = false, onInput: (String) -> Unit, onEnter: (() -> Unit)? = null, trailing: (Element.() -> Unit)? = null) = add("div", "field") {
        if (label != null) add("label") { text(label) }
        val el = add(if (multiline) "textarea" else "input") {
            setAttribute("data-k", key); setAttribute("placeholder", placeholder); dir = "auto"
            if (multiline) (this as HTMLTextAreaElement).apply { this.value = value; rows = 3 } else (this as HTMLInputElement).apply { this.type = type; this.value = value }
            on("input") { onInput(asDynamic().value as String) }
            if (onEnter != null) on("keydown") { e -> if (e.asDynamic().key == "Enter" && !multiline) { e.preventDefault(); onEnter() } }
        }
        el.setAttribute("autocomplete", "off"); trailing?.invoke(this)
    }

    // News
    private var cache: Pair<List<Any?>, List<Story>>? = null
    /** Filtering is cheap, but not cheap enough for every redraw of a refresh in progress. */
    fun stories(): List<Story> {
        val key = listOf(st.articles, st.sources, st.settings, st.ratings, st.cards, st.personal, f.topic, f.sort, f.lang, f.unread, f.source, f.query, f.keep, now() / 600_000)
        cache?.let { (k, v) -> if (k.size == key.size && k.indices.all { k[it] === key[it] || k[it] == key[it] && k[it] !is List<*> && k[it] !is Map<*, *> }) return v }
        return filterStories(st, f, now()).also { cache = key to it }
    }
    var shown = 40
    private var translating: Job? = null
    /** Translate what is on screen, plus a little ahead, once scrolling settles. */
    fun feedScrolled(screen: E) {
        if (screen.scrollTop + screen.clientHeight > screen.scrollHeight - 800 && shown < stories().size) { shown += 30; App.render() }
        translating?.cancel(); translating = App.scope.launch {
            delay(350); if (!st.aiReady) return@launch
            val top = screen.getBoundingClientRect().top
            val first = screen.querySelectorAll("[data-i]").asList().map { it as E }.firstOrNull { it.getBoundingClientRect().bottom > top }?.getAttribute("data-i")?.toIntOrNull() ?: 0
            try { repo.translateCards(stories().drop(maxOf(0, first - 1)).take(14).map { it.lead }, uiLang) } catch (e: Exception) { if (e is CancellationException) throw e }
        }
    }

    private fun E.feed() {
        val now = now(); val items = stories()
        add("div", "bar") {
            add("div", "row") {
                if (f.searching) field("q", f.query, t("Search your news", "ابحث في أخبارك"), onInput = { f.query = it; shown = 40; App.render() }) {
                    iconButton("close", t("Close search", "إغلاق البحث")) { f.query = ""; f.searching = false; App.render() } }.also { it.style.flex = "1"; it.style.marginTop = "0" }
                else add("div", "brand") {
                    label(t("Refresh", "تحديث")); click { App.refreshNow() }
                    add("span", "name") { text(t("NabdTech", "نبض التقنية")) }
                    add("span", "beat") { appendChild(pulse(st.refreshing, 1)); if (st.lastRefresh > 0 && !st.refreshing) add("span", "l-s soft") { text(ago(st.lastRefresh, now)) } }
                }
                if (!f.searching) iconButton("search", t("Search", "بحث")) { f.searching = true; App.render(); (kotlinx.browser.document.querySelector("[data-k=q]") as? E)?.focus() }
                iconButton("refresh", t("Refresh", "تحديث"), enabled = !st.refreshing) { App.refreshNow() }
                iconButton("tune", t("Filter and group", "تصفية وتجميع")) { App.sheet = true; App.render() }.also { b -> if (f.filters > 0) b.add("span", "badge") { text("${f.filters}") } }
                iconButton("settings", t("Settings", "الإعدادات")) { App.go(Tab.Settings) }.classList.add("narrow-only")
            }
            add("div", "pills") {
                pill(t("All", "الكل"), f.topic == null) { f.topic = null; shown = 40; App.render() }
                TOPICS.forEach { tp -> pill(t(tp.en, tp.ar), f.topic == tp.id, tp.color) { f.topic = if (f.topic == tp.id) null else tp.id; shown = 40; App.render() } }
            }
        }
        st.aiError?.let { e -> add("div", "notice b-s") { text(e); click { App.go(Tab.Settings) } } }
        when {
            !st.loaded || (st.articles.isEmpty() && st.refreshing) -> add("div", "page") {
                loading(72); add("div", "t-m") { style.textAlign = "center"; text(t("Collecting the latest from ${st.sources.count { it.enabled }} sources", "نجمع آخر الأخبار من ${st.sources.count { it.enabled }} مصدراً")) }
                add("div", "b-m soft") { style.textAlign = "center"; text("${(st.progress * 100).toInt()}%") }
            }
            st.articles.isEmpty() -> empty(t("No news yet", "لا أخبار بعد"), t("Check your connection, then refresh to collect the latest from your sources.", "تحقق من الاتصال ثم حدّث لجمع آخر الأخبار من مصادرك."), t("Refresh", "تحديث")) { App.refreshNow() }
            items.isEmpty() -> empty(t("Nothing matches", "لا نتائج مطابقة"), t("Try another topic or clear your filters.", "جرّب موضوعاً آخر أو امسح عوامل التصفية."), t("Clear filters", "مسح التصفية")) {
                f.topic = null; f.lang = "all"; f.unread = false; f.source = null; f.query = ""; f.searching = false; App.render() }
            else -> add("div", "grid") {
                val visible = items.take(shown)
                val groups: List<Pair<String?, List<Story>>> = when (f.group) {
                    "topic" -> visible.groupBy { it.lead.topics.firstOrNull() }.map { (k, v) -> (topic(k.orEmpty())?.let { t(it.en, it.ar) } ?: t("Everything else", "أخرى")) to v }
                    "source" -> visible.groupBy { it.lead.sourceName }.map { it.key to it.value }.sortedByDescending { it.second.size }
                    "day" -> visible.groupBy { (now - it.all.first().published) / Repo.DAY }.toList().sortedBy { it.first }.map { (d, v) -> (when (d) { 0L -> t("Last 24 hours", "آخر 24 ساعة"); 1L -> t("A day ago", "أمس"); else -> t("$d days ago", "قبل $d أيام") }) to v }
                    else -> listOf(null to visible)
                }
                var n = 0
                groups.forEach { (name, list) ->
                    if (name != null) add("div", "group-head") { section(name, t("${list.size} stories", "${list.size} خبراً")) }
                    list.forEachIndexed { i, s ->
                        val text = textFor(st, s.lead, uiLang)
                        val card = if (i % 6 == 0) hero(s, text, now, i == 0 && name == null) else storyRow(s, text, now)
                        card.setAttribute("data-i", "${n++}"); if (i % 6 == 0) card.classList.add("full")
                    }
                }
                if (items.size > shown) add("div", "load-more") { button(t("Show more", "عرض المزيد"), "text") { shown += 30; App.render() } }
            }
        }
    }

    fun filterSheet(into: Element) = into.add("div", "scrim") {
        click { App.sheet = false; App.render() }
        add("div", "sheet") {
            on("click") { it.stopPropagation() }; add("div", "handle")
            fun row(title: String, opts: List<Pair<String, String>>, sel: String, set: (String) -> Unit) { add("div", "t-s") { text(title) }; choice(opts, sel) { set(it); shown = 40; App.render() } }
            row(t("Order", "الترتيب"), if (st.personal) listOf("top" to t("For you", "لك"), "covered" to t("Top stories", "الأهم"), "new" to t("Newest first", "الأحدث")) else listOf("top" to t("Top stories", "الأهم"), "new" to t("Newest first", "الأحدث")), if (!st.personal && f.sort == "covered") "top" else f.sort) { f.sort = it }
            row(t("Group by", "التجميع حسب"), listOf("none" to t("No groups", "بلا تجميع"), "topic" to t("Topic", "الموضوع"), "source" to t("Source", "المصدر"), "day" to t("Day", "اليوم")), f.group) { f.group = it }
            row(t("Article language", "لغة المقال"), listOf("all" to t("Both", "الكل"), "en" to "English", "ar" to "العربية"), f.lang) { f.lang = it }
            row(t("Show", "عرض"), listOf("all" to t("Everything", "الكل"), "unread" to t("Unread only", "غير المقروء")), if (f.unread) "unread" else "all") { f.unread = it == "unread" }
            row(t("Source", "المصدر"), listOf("" to t("All sources", "كل المصادر")) + st.sources.filter { it.enabled }.map { it.id to it.name }, f.source.orEmpty()) { f.source = it.ifEmpty { null } }
        }
    }

    // Today
    var briefKey: String? = null; private var briefBusy = false; private var briefError: String? = null
    private fun main(s: State, now: Long) = filterStories(s, Filter(), now).filter { now - it.all.first().published < 36 * 3600_000L }.take(9)
    private fun make(force: Boolean) {
        if (briefBusy || main(st, now()).isEmpty()) return; briefBusy = true; briefError = null; App.render()
        App.scope.launch { try {
            // An online service rates new stories in seconds, so wait for it
            repo.rate(); repo.brief(main(repo.state.value, now()), uiLang, force)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { briefError = e.message } finally { briefBusy = false; App.render() } }
    }
    private fun E.brief() {
        val now = now(); val b = st.briefs[uiLang]; val top = main(st, now)
        val key = "${st.aiReady}|$uiLang|${top.isNotEmpty()}|${st.settings.interests}"
        if (key != briefKey) { briefKey = key; if (st.aiReady && st.settings.autoSummary) make(false) }
        fun E.row(i: Int, a: Article?, title: String, line: String, open: () -> Unit) = add("div", "brief-row") {
            add("div", "n") { text("${i + 1}") }; add("div") { say("div", "t-m", title); if (line.isNotBlank()) say("div", "b-m soft", line) }
            if (a != null) appendChild(art(a)); click(open)
        }
        page(t("Today in tech", "التقنية اليوم"), if (st.personal) t("Picked for your interests and by how many sources cover them", "مختارة حسب اهتماماتك وعدد المصادر التي نشرتها") else t("The stories most of your sources are covering", "أكثر القصص تداولاً بين مصادرك")) {
            if (briefBusy) loading(56)
            briefError?.let { add("div", "b-s err") { text(it) } }
            if (b != null) {
                say("div", "t-l", b.intro).also { it.style.padding = "8px 0" }
                b.items.forEachIndexed { i, x -> row(i, st.articles.firstOrNull { it.id == x.id }, x.headline, x.line) { App.open(View.Story(x.id)) } }
                add("div", "btns") { add("div", "l-m soft") { style.flex = "1"; text(t("Written ${ago(b.at, now)} ago", "كُتب ${ago(b.at, now)}")) }; button(t("Rewrite now", "أعد الكتابة"), "text", enabled = !briefBusy && st.aiReady) { make(true) } }
            } else if (!briefBusy) {
                top.forEachIndexed { i, s -> val x = textFor(st, s.lead, uiLang); row(i, s.lead, x.title, clip(x.excerpt, 170)) { App.open(View.Story(s.lead.id)) } }
                if (top.isEmpty()) empty(t("Nothing to brief yet", "لا يوجد موجز بعد"), t("Refresh the feed and your briefing will appear here.", "حدّث الأخبار وسيظهر موجزك هنا."))
                else if (st.aiReady) add("div", "btns") { button(t("Write my briefing", "اكتب موجزي")) { make(true) } }
            }
        }
    }

    // Following
    private val words = HashMap<String, String>(); private var interests: String? = null
    private var hitsCache: Pair<List<Any?>, List<Article>>? = null
    private fun Element.wordList(key: String, list: List<String>, hint: String, set: (List<String>) -> Unit) {
        fun addNow() { val n = words[key].orEmpty().split(',', '،').map { it.trim() }.filter { it.length > 1 }; if (n.isNotEmpty()) set((list + n).distinctBy { it.lowercase() }); words[key] = ""; App.render() }
        field(key, words[key].orEmpty(), hint, onInput = { words[key] = it }, onEnter = ::addNow) { iconButton("add", t("Add", "إضافة")) { addNow() } }
        if (list.isNotEmpty()) add("div", "wrap") { style.marginTop = "8px"; list.forEach { w -> add("span", "chip") { text(w); add("button") { label(t("Remove", "إزالة")); appendChild(icon("close")); click { set(list - w) } } } } }
    }
    private fun E.following() {
        val s = st.settings; val now = now()
        val key = listOf(st.articles, s, st.sources)
        val hits = hitsCache?.takeIf { (k, _) -> k.indices.all { k[it] === key[it] } }?.second ?: run {
            val sim = Similarity(st.articles)
            st.articles.filter { a -> s.keywords.any { matchesKeyword(a, it) } || a.topics.any { it in s.topicAlerts } || s.stories.any { followsStory(a, it, sim) } || st.sources.any { it.notify && it.id == a.sourceId } }.distinctBy { it.cluster }.take(40)
        }.also { hitsCache = key to it }
        page(t("Following", "المتابعة"), t("You get a notification when something new matches", "يصلك إشعار عند ظهور خبر جديد مطابق")) {
            section(t("Words and names", "كلمات وأسماء"), t("A product, company or person, in English or Arabic", "منتج أو شركة أو شخص، بالعربية أو الإنجليزية"))
            wordList("kw", s.keywords, t("Claude, Kotlin, Nvidia", "كلود، كوتلن، إنفيديا")) { v -> repo.settings { it.copy(keywords = v) } }
            section(t("Topics", "مواضيع"))
            add("div", "wrap") { TOPICS.forEach { tp -> val on = tp.id in s.topicAlerts; pill(t(tp.en, tp.ar), on, tp.color) { repo.settings { it.copy(topicAlerts = if (on) it.topicAlerts - tp.id else it.topicAlerts + tp.id) } } } }
            if (s.stories.isNotEmpty()) { section(t("Stories", "قصص")); s.stories.forEach { x -> add("div", "src-row") { say("div", "b-m clamp3", x.title); iconButton("close", t("Stop following", "إلغاء المتابعة")) { repo.settings { it.copy(stories = it.stories - x) } } } } }
            section(t("Your interests", "اهتماماتك"), t("Describe what you like and what bores you. AI moves matching stories up in News and Today. This doesn't send notifications.", "صف ما يعجبك وما لا يهمك. يرفع الذكاء الاصطناعي الأخبار المطابقة في الأخبار واليوم، دون إرسال إشعارات."))
            val draft = interests ?: s.interests
            field("interests", draft, t("I build Android apps and like small AI models. Less about funding and gadgets.", "أطوّر تطبيقات أندرويد وتهمني نماذج الذكاء الاصطناعي الصغيرة. قلّل أخبار التمويل والأجهزة."), multiline = true, onInput = { interests = it.take(500); App.render() })
            add("div", "btns") {
                button(t("Save", "حفظ"), enabled = draft.trim() != s.interests) { val v = draft.trim(); interests = null; repo.settings { it.copy(interests = v) } }
                if (s.interests.isNotEmpty()) button(t("Clear", "مسح"), "text") { interests = null; repo.settings { it.copy(interests = "") } }
                if (!st.aiReady) button(t("Set up AI", "إعداد الذكاء الاصطناعي"), "text") { App.go(Tab.Settings) }
            }
            add("div", "b-s soft") { style.marginTop = "4px"; text(when {
                !st.aiReady -> t("This needs an AI service, which is off or not set up yet.", "يحتاج هذا إلى خدمة ذكاء اصطناعي، وهي متوقفة أو غير مُعدّة بعد.")
                st.rating -> t("Rating your stories…", "جارٍ تقييم أخبارك…")
                else -> t("This text, headlines and opening lines are sent to your AI service, which bills your account.", "يُرسل هذا النص مع العناوين والأسطر الأولى إلى خدمة الذكاء الاصطناعي، وتُحسب التكلفة على حسابك.")
            }) }
            st.aiError?.let { add("div", "b-s err") { text(it) } }
            section(t("Hide stories containing", "إخفاء الأخبار التي تحتوي على"))
            wordList("mute", s.muted, t("crypto, deals", "عملات رقمية، عروض")) { v -> repo.settings { it.copy(muted = v) } }
            section(t("Matching now", "مطابق الآن"))
            if (hits.isEmpty()) add("div", "b-m soft") { text(t("Nothing yet. Add a word or pick a topic above.", "لا شيء بعد. أضف كلمة أو اختر موضوعاً أعلاه.")) }
            hits.forEach { miniRow(it, textFor(st, it, uiLang), now) }
        }
    }

    // Saved
    private fun E.saved() {
        val now = now(); val list = st.articles.filter { it.saved }
        page(t("Saved", "المحفوظات")) {
            if (list.isEmpty()) empty(t("Nothing saved yet", "لا محفوظات بعد"), t("Click the bookmark on any story to keep it here for good.", "اضغط علامة الحفظ على أي خبر ليبقى هنا."))
            add("div", "grid") { style.padding = "8px 0"; list.forEach { storyRow(Story(it, listOf(it), 0.0), textFor(st, it, uiLang), now, expandable = false) } }
        }
    }

    // Sources
    private var query = ""; private var finding = false; private var found: Found? = null
    private fun find() {
        if (query.isBlank() || finding) return; finding = true; found = null; App.render()
        App.scope.launch { found = try { Discovery.find(query) } catch (e: CancellationException) { throw e } catch (e: Exception) { Found.None("unreachable") }; finding = false; App.render() }
    }
    private fun E.sources() = page(t("Sources", "المصادر"), t("Turn sources on or off, or add your own", "فعّل المصادر أو أوقفها، أو أضف مصدرك")) {
        field("src", query, t("Website, RSS, YouTube, @handle or any words", "موقع أو RSS أو يوتيوب أو @حساب أو كلمات"), t("Add a source", "أضف مصدراً"), onInput = { query = it }, onEnter = ::find) {
            iconButton("search", t("Find", "بحث"), enabled = !finding) { find() } }.also { it.style.marginTop = "18px" }
        add("div", "b-s soft") { style.marginTop = "6px"; text(t("Also works with r/subreddit, Bluesky, Mastodon and GitHub links.", "يعمل أيضاً مع r/subreddit وروابط بلوسكاي وماستودون وGitHub.")) }
        if (finding) loading(44)
        when (val x = found) {
            is Found.None -> add("div", "b-m err") { style.marginTop = "10px"; text(if (x.reason == "nofeed") t("No feed found there. Try the site's RSS link.", "لم نجد خلاصة هناك. جرّب رابط RSS للموقع.") else t("That source didn't answer. Check the address, or try again in a minute.", "لم يستجب هذا المصدر. تحقق من العنوان أو حاول بعد دقيقة.")) }
            is Found.XAccount -> add("div", "b-m") { style.marginTop = "10px"; text(if (x.list.isEmpty()) t("X doesn't offer free feeds, and no similar Bluesky account was found for @${x.handle}. You can paste a feed link from an X-to-RSS service instead.", "لا يوفر X خلاصات مجانية، ولم نجد حساباً مشابهاً على بلوسكاي لـ @${x.handle}. يمكنك لصق رابط من خدمة تحوّل X إلى RSS.")
                else t("X doesn't offer free feeds. These Bluesky accounts have similar names; check it's the right person before adding. You can also paste a feed link from an X-to-RSS service.", "لا يوفر X خلاصات مجانية. هذه حسابات بأسماء مشابهة على بلوسكاي؛ تأكد من الشخص قبل الإضافة. يمكنك أيضاً لصق رابط من خدمة تحوّل X إلى RSS.")) }
            else -> Unit
        }
        val options = when (val x = found) { is Found.Ok -> x.list; is Found.XAccount -> x.list; else -> emptyList() }
        options.forEach { c -> val added = st.sources.any { it.feedUrl == c.feedUrl }
            add("div", "cand") {
                add("div", "top") { add("div") { say("div", "t-m", c.name); if (c.note.isNotBlank()) add("div", "l-m soft") { text(c.note) } }; button(if (added) t("Added", "أُضيف") else t("Add", "إضافة"), enabled = !added) { repo.addSource(c) } }
                c.samples.forEach { say("div", "b-s soft one", it).also { e -> e.style.marginTop = "6px" } }
            }
        }
        st.sources.groupBy { it.group }.toList().sortedBy { if (it.first == "Custom") 0 else 1 }.forEach { (g, list) ->
            section(when (g) { "Custom" -> t("Added by you", "أضفتها أنت"); "Tech" -> t("Tech news", "أخبار التقنية"); "Developers" -> t("Developers", "المطورون"); "Security" -> t("Security", "الأمن"); "AI" -> t("AI", "الذكاء الاصطناعي"); else -> t("Arabic", "العربية") })
            list.forEach { src -> add("div", "src-row") {
                add("div") { say("div", "b-m one", src.name); val err = st.failures[src.id]; add("div", "l-s one " + if (err != null) "err" else "soft") { text(if (err != null) t("Couldn't update: $err", "تعذر التحديث: $err") else hostOf(src.feedUrl)) } }
                iconButton(if (src.notify) "bell" else "bell-off", if (src.notify) t("Turn off alerts", "إيقاف التنبيهات") else t("Alert me about every story", "نبهني بكل خبر"), on = src.notify, enabled = src.enabled) { repo.editSource(src.id) { it.copy(notify = !it.notify) } }
                if (!src.builtIn) iconButton("delete", t("Remove", "إزالة")) { repo.removeSource(src.id) }
                add("input", "switch") { val box = this as HTMLInputElement; box.type = "checkbox"; box.checked = src.enabled; label(src.name); on("change") { repo.editSource(src.id) { it.copy(enabled = box.checked) } } }
            } }
        }
    }

    // Settings
    private var models = emptyList<String>(); private var aiMsg: String? = null; private var aiBusy = false; private var key = ""; private var forProvider = ""
    private var backupMsg: String? = null; private var backupBusy = false
    private fun E.settings() {
        val s = st.settings
        if (forProvider != s.provider) { forProvider = s.provider; models = emptyList(); aiMsg = null; key = "" }
        fun E.toggle(title: String, note: String, on: Boolean, set: (Boolean) -> Unit) = add("label", "toggle") {
            add("div") { add("div", "b-m") { text(title) }; add("div", "b-s soft") { text(note) } }
            add("input", "switch") { val box = this as HTMLInputElement; box.type = "checkbox"; box.checked = on; on("change") { set(box.checked) } }
        }
        page(t("Settings", "الإعدادات")) {
            section(t("Language", "اللغة")); choice(listOf("en" to "English", "ar" to "العربية"), s.lang) { v -> repo.settings { it.copy(lang = v) } }
            section(t("Appearance", "المظهر")); choice(listOf("system" to t("Match device", "مثل الجهاز"), "light" to t("Light", "فاتح"), "dark" to t("Dark", "داكن")), s.theme) { v -> repo.settings { it.copy(theme = v) } }
            section(t("Check for news every", "التحقق من الأخبار كل"), t("Chrome checks while it is open, even with NabdTech closed", "يتحقق كروم ما دام مفتوحاً، حتى مع إغلاق نبض التقنية"))
            choice(listOf("15" to t("15 min", "15 دقيقة"), "30" to t("30 min", "30 دقيقة"), "60" to t("1 hour", "ساعة"), "180" to t("3 hours", "3 ساعات")), "${s.refreshMinutes}") { v -> repo.settings { it.copy(refreshMinutes = v.toInt()) } }
            section(t("AI service", "خدمة الذكاء الاصطناعي"), t("Writes summaries, briefings and translations. Article text is sent to the service you choose, and it bills your own account.", "تكتب الملخصات والموجز والترجمة. يُرسل نص المقال إلى الخدمة التي تختارها وتُحسب التكلفة على حسابك."))
            choice(listOf("none" to t("Off", "إيقاف"), "claude" to "Claude", "gemini" to "Gemini", "openai" to t("OpenAI-compatible", "متوافق مع OpenAI")), s.provider) { v -> repo.settings { it.copy(provider = v) } }
            if (s.provider != "none") {
                val has = repo.hasKey(s.provider)
                if (s.provider == "openai") field("base", s.baseUrl, "https://api.openai.com/v1", t("Service address", "عنوان الخدمة"), onInput = { v -> repo.settings { it.copy(baseUrl = v.trim()) } }).also { it.style.marginTop = "18px" }
                field("key", key, "", if (has) t("Key saved. Paste a new one to replace it", "المفتاح محفوظ. الصق مفتاحاً جديداً لاستبداله") else t("API key", "مفتاح API"), "password", onInput = { key = it; App.render() }).also { it.style.marginTop = "18px" }
                add("div", "b-s soft") { style.marginTop = "4px"; text(when (s.provider) { "claude" -> "platform.claude.com"; "gemini" -> "aistudio.google.com"; else -> t("The address must start with https://. Leave the key empty for a model on your own network", "يجب أن يبدأ العنوان بـ https://. اترك المفتاح فارغاً لنموذج على شبكتك") } + " · " + t("Keys stay in this browser profile and are never part of a backup.", "تبقى المفاتيح في ملف تعريف المتصفح هذا ولا تدخل في النسخ الاحتياطي.")) }
                field("model", s.model, "", t("Model", "النموذج"), onInput = { v -> repo.settings { it.copy(models = it.models + (it.provider to v.trim())) } }).also { it.style.marginTop = "18px" }
                if (s.provider == "claude") add("div", "b-s soft") { style.marginTop = "4px"; text(t("Opus writes best. claude-haiku-5-5 costs far less if you translate a lot.", "‏Opus الأفضل كتابةً، و claude-haiku-5-5 أقل تكلفة بكثير عند كثرة الترجمة.")) }
                add("div", "btns") {
                    button(t("Save and test", "احفظ واختبر"), enabled = !aiBusy && (key.isNotBlank() || has || s.provider == "openai")) {
                        if (key.isNotBlank()) { repo.setKey(s.provider, key); key = "" }
                        aiBusy = true; aiMsg = null; App.render()
                        App.scope.launch { try { models = repo.ai.models(); aiMsg = t("Connected. Pick a model below or keep the current one.", "تم الاتصال. اختر نموذجاً أدناه أو أبقِ الحالي.") } catch (e: CancellationException) { throw e } catch (e: Exception) { aiMsg = e.message } finally { aiBusy = false; App.render() } }
                    }
                    if (has) button(t("Remove key", "إزالة المفتاح"), "text") { repo.setKey(s.provider, ""); models = emptyList(); aiMsg = null }
                }
                if (aiBusy) loading(36); aiMsg?.let { add("div", "b-s") { style.marginTop = "8px"; text(it) } }
                if (models.isNotEmpty()) add("div") { style.marginTop = "8px"; choice(models.take(24).map { it to it }, s.model) { v -> repo.settings { it.copy(models = it.models + (it.provider to v)) } } }
                toggle(t("Summarise automatically", "تلخيص تلقائي"), t("When you open or expand a story. Off means only when you ask.", "عند فتح خبر أو توسيعه. الإيقاف يعني عند الطلب فقط."), s.autoSummary) { v -> repo.settings { it.copy(autoSummary = v) } }
                toggle(t("Translate headlines", "ترجمة العناوين"), t("Shows every story in your language, as you scroll", "يعرض كل الأخبار بلغتك أثناء التصفح"), s.autoTranslate) { v -> repo.settings { it.copy(autoTranslate = v) } }
            }
            section(t("Backup", "النسخ الاحتياطي"), t("Your sources, settings and saved stories in one file, to keep or move to another device. API keys are not included.", "مصادرك وإعداداتك وأخبارك المحفوظة في ملف واحد، للاحتفاظ به أو نقله إلى جهاز آخر. لا يتضمن مفاتيح API."))
            fun run(block: suspend () -> Unit) { backupBusy = true; backupMsg = null; App.render(); App.scope.launch { try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { backupMsg = t("That didn't work. ${e.message.orEmpty()}", "تعذر ذلك. ${e.message.orEmpty()}") } finally { backupBusy = false; App.render() } } }
            add("div", "btns") {
                button(t("Save backup", "حفظ نسخة"), "tonal", enabled = !backupBusy) { run { if (p.saveFile("nabdtech-backup.json", repo.backup())) backupMsg = t("Backup saved.", "حُفظت النسخة الاحتياطية.") } }
                button(t("Restore", "استعادة"), "outlined", enabled = !backupBusy) { run { p.openFile()?.let { text -> val n = repo.restore(text); backupMsg = if (n == null) t("This file isn't a NabdTech backup.", "هذا الملف ليس نسخة احتياطية من نبض التقنية.") else t("Restored your sources, settings and saved stories ($n).", "استُعيدت مصادرك وإعداداتك وأخبارك المحفوظة ($n).") } } }
            }
            backupMsg?.let { add("div", "b-s") { style.marginTop = "8px"; text(it) } }
            section(t("About NabdTech", "عن نبض التقنية"), t("A free reader by SanabelApps, with its source code available. Every story belongs to the publisher named on it.", "قارئ مجاني من سنابل، وشيفرته المصدرية متاحة. كل خبر ملك للناشر المذكور عليه.") + " " + t("Version ${p.version}.", "الإصدار ${p.version}."))
            add("div", "wrap") {
                listOf(t("Contact us", "تواصل معنا") to "https://sanabelapps.com/contact/", t("Privacy", "الخصوصية") to "https://sanabelapps.com/apps/nabdtech/privacy/", t("Source code", "الشيفرة المصدرية") to "https://github.com/AhmadMansy/nabdtech")
                    .forEach { (name, url) -> button(name, "text") { p.openUrl(url) } }
            }
        }
    }
}
