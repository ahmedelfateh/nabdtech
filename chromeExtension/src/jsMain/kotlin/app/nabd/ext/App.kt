package app.nabd.ext

import app.nabd.*
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.*
import org.w3c.dom.*
import org.w3c.dom.events.KeyboardEvent
import kotlin.js.Promise

enum class Tab(val en: String, val ar: String, val icon: String) {
    Feed("News", "الأخبار", "news"), Brief("Today", "اليوم", "sun"), Following("Following", "المتابعة", "bell"),
    Saved("Saved", "محفوظ", "saved"), Sources("Sources", "المصادر", "rss"), Settings("Settings", "الإعدادات", "settings"),
}

/** Feed choices. Held here so they survive opening an article. */
class Choices : StoryFilter {
    override var topic: String? = null; override var sort = "top"; override var lang = "all"; override var unread = false
    override var source: String? = null; override var query = ""; override var keep = emptySet<String>()
    var group = "none"; var searching = false
    val filters get() = listOf(lang != "all", unread, group != "none", source != null).count { it }
}

/** What the reader shows. */
sealed interface View { data class Story(val id: String) : View }

/** NabdTech in a browser tab. Redraws from [State] whenever it changes, like the apps do with Compose. */
object App {
    lateinit var repo: Repo; lateinit var p: ExtPlatform
    val scope = MainScope()
    var st = State()
    /** The interface language. Not called "lang": inside element builders that name means the element's own lang attribute. */
    val uiLang get() = st.settings.lang
    var tab = Tab.Feed; val stack = mutableListOf<View>(); val f = Choices()
    var sheet = false; var paused = false

    fun now() = p.now()
    fun go(t: Tab) { tab = t; stack.clear(); if (t == Tab.Brief) Screens.briefKey = null; render() }
    fun open(v: View) { if (stack.lastOrNull() != v) { if (v is View.Story) f.keep = f.keep + v.id; stack += v }; render() }
    fun back(): Boolean { if (sheet) sheet = false else if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) else if (tab != Tab.Feed) tab = Tab.Feed else return false; render(); return true }

    fun launch(block: suspend () -> Unit) = scope.launch { try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { console.warn("NabdTech:", e.message) } }
    fun refreshNow() { if (!st.refreshing && !paused) launch { val alerts = repo.refresh(); if (alerts.isNotEmpty()) p.notify(alerts, uiLang) } }

    // Drawing
    private val root get() = document.getElementById("app") as E
    private lateinit var screens: Map<Tab, E>; private lateinit var nav: E; private lateinit var overlay: E
    lateinit var reader: E; lateinit var readerBar: E; lateinit var readerScroll: E
    private var queued = false
    fun render() {
        if (queued || paused) return; queued = true
        val go = { queued = false; if (!paused) draw() }
        // A hidden page gets no animation frames; drawing anyway means it is current the moment it shows (as a tab next to the page it reads)
        if (document.asDynamic().hidden == true) window.setTimeout(go, 50) else window.requestAnimationFrame { go() }
    }

    private fun shell() {
        root.innerHTML = ""
        root.add("div", "shell") {
            nav = add("nav", "nav")
            val box = add("div", "screens")
            screens = Tab.entries.associateWith { t -> box.add("section", "screen") { if (t == Tab.Feed) on("scroll") { Screens.feedScrolled(this) } } }
        }
        reader = root.add("div", "reader") { readerBar = add("div", "rbar"); readerScroll = add("div", "scroll") { on("scroll") { Reader.scrolled() } } }
        overlay = root.add("div")
    }

    private fun draw() {
        val html = document.documentElement as E
        html.setAttribute("lang", uiLang); html.dir = if (uiLang == "ar") "rtl" else "ltr"
        if (st.settings.theme == "system") html.removeAttribute("data-theme") else html.setAttribute("data-theme", st.settings.theme)
        document.title = t("NabdTech", "نبض التقنية")
        val view = stack.lastOrNull(); reader.classList.toggle("on", view != null)
        if (view != null) Reader.draw(view)
        else Tab.entries.forEach { x -> val s = screens.getValue(x); s.classList.toggle("on", x == tab); if (x == tab) swap(s) { Screens.draw(x, this) } }
        swap(nav) {
            Tab.entries.forEach { x -> add("button", (if (x == tab) "on" else "") + if (x == Tab.Settings) " wide-only" else "") {
                add("span", "ind") { appendChild(icon(x.icon)) }; add("span", "l-s") { text(t(x.en, x.ar)) }; click { go(x) }
            } }
        }
        swap(overlay) { if (sheet) Screens.filterSheet(this) }
    }

    /** Rebuilds an element's content, keeping its scroll position and the field being typed in. */
    fun swap(target: E, build: E.() -> Unit) {
        val active = document.activeElement as? E; val key = active?.getAttribute("data-k")
        val sel = (active as? HTMLInputElement)?.let { runCatching { it.selectionStart to it.selectionEnd }.getOrNull() } ?: (active as? HTMLTextAreaElement)?.let { it.selectionStart to it.selectionEnd }
        val y = target.scrollTop; val fresh = h("div").apply(build)
        target.innerHTML = ""; while (fresh.firstChild != null) target.appendChild(fresh.firstChild!!)
        target.scrollTop = y
        if (key != null) (target.querySelector("[data-k=\"$key\"]") as? E)?.let { el ->
            el.focus(); sel?.let { (a, b) -> runCatching { el.asDynamic().setSelectionRange(a, b) } }
        }
    }

    private var toastJob: Job? = null
    fun toast(en: String, ar: String) {
        toastJob?.cancel(); document.querySelector(".toast")?.remove()
        val el = root.add("div", "toast") { text(t(en, ar)) }
        toastJob = scope.launch { delay(2500); el.remove() }
    }

    suspend fun start() {
        p = ExtPlatform.load(); p.toast = ::toast; repo = Repo(p); repo.ready(); st = repo.state.value
        shell(); clearBadge()
        val alarm: Any? = wait(chrome.alarms.get(ALARM)); if (alarm == null) schedule(st.settings.refreshMinutes)
        var rated: String? = null
        scope.launch { repo.state.collect { s -> st = s; render()
            // Rate new stories against the reader's interests while NabdTech is open
            val key = "${s.loaded}|${s.lastRefresh}|${s.personal}|${s.settings.interests}|${s.settings.provider}"
            if (key != rated) { rated = key; if (s.personal) launch { repo.rate() } }
        } }
        if (now() - st.lastRefresh > 10 * 60_000) refreshNow()
        scope.launch { while (true) { delay(60_000); if (now() - st.lastRefresh > st.settings.refreshMinutes * 60_000L) refreshNow(); render() } }
        document.addEventListener("keydown", { e -> if ((e as KeyboardEvent).key == "Escape" && back()) e.preventDefault() })
        window.addEventListener("pagehide", { launch { repo.flush() } })
    }

    /** NabdTech opened in another tab, which asked for the data. Save everything and step aside until this one is used again. */
    suspend fun pause() {
        runCatching { repo.flush() }; paused = true; p.frozen = true; repo.scope.cancel()
        root.innerHTML = ""
        // Reloading starts over and asks for the data back. Whichever copy the reader is looking at should have it.
        val resume = { window.location.reload() }
        root.add("div", "paused") {
            appendChild(pulse(false, 1).also { it.setAttribute("style", "width:150px;height:44px;color:var(--outline)") })
            add("div", "t-l") { text(t("NabdTech is open in another tab", "نبض التقنية مفتوح في تبويب آخر")) }
            add("div", "b-m soft") { text(t("Only one can use your news at a time, so nothing gets overwritten. Click here and it moves back.", "تستخدم نسخة واحدة أخبارك في كل مرة حتى لا يُستبدل شيء. اضغط هنا لتعود إليها.")) }
            button(t("Use it here", "استخدمه هنا")) { resume() }
            on("pointerdown") { resume() }
        }
        document.addEventListener("visibilitychange", { if (document.asDynamic().visibilityState == "visible") resume() })
        window.addEventListener("focus", { resume() })
    }
}

@OptIn(DelicateCoroutinesApi::class)
fun page() {
    var release: (() -> Unit)? = null
    fun hold(): Promise<Any?> = Promise { resolve, _ -> release = { resolve(null) }; App.scope.launch { App.start() } }
    chrome.runtime.onMessage.addListener { msg: dynamic, _: dynamic, _: dynamic ->
        if (msg?.type == HANDOFF) release?.let { r -> release = null; GlobalScope.launch { App.pause(); r() } }; undefined
    }
    withLock(ifAvailable = true) { free ->
        if (free) hold() else {
            // Ask whoever has it to let go, then wait. The background worker finishes its refresh first.
            // Nobody may be listening (the background worker doesn't), which is fine
            chrome.runtime.sendMessage(obj("type" to HANDOFF)).catch { _: dynamic -> }
            withLock(ifAvailable = false) { hold() }; null
        }
    }
}
