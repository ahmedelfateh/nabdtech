package app.nabd.ext

import app.nabd.*
import kotlinx.browser.document
import org.w3c.dom.*
import org.w3c.dom.events.Event

/** A few lines of DOM building instead of a framework. */
typealias E = HTMLElement

fun h(tag: String, cls: String = "", body: E.() -> Unit = {}): E = (document.createElement(tag) as E).apply { if (cls.isNotEmpty()) className = cls; body() }
fun Element.add(tag: String, cls: String = "", body: E.() -> Unit = {}): E = h(tag, cls, body).also { appendChild(it) }
fun Element.text(s: String) { appendChild(document.createTextNode(s)) }
/** Text in its own direction: Arabic runs right to left even when it opens with a Latin name. */
fun Element.say(tag: String, cls: String, s: String) = add(tag, cls) { dir = "auto"; text(s) }
fun E.on(event: String, f: (Event) -> Unit) = addEventListener(event, f)
fun E.click(f: () -> Unit) = on("click") { it.stopPropagation(); f() }
fun E.label(s: String) { setAttribute("aria-label", s); title = s }

private const val SVG = "http://www.w3.org/2000/svg"
private fun svg(tag: String) = document.createElementNS(SVG, tag)

/** Material Symbols (rounded set), drawn on a 24-unit grid. */
private val ICONS = mapOf(
    "news" to "M20 3H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16H4V5h16v14zM6 7h5v6H6zm7 0h5v2h-5zm0 4h5v2h-5zM6 15h12v2H6z",
    "sun" to "M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM11 1h2v3h-2zm0 19h2v3h-2zM3.5 4.9l1.4-1.4 2.1 2.1-1.4 1.4zm12.9 12.9 1.4-1.4 2.1 2.1-1.4 1.4zM1 11h3v2H1zm19 0h3v2h-3zM3.5 19.1l2.1-2.1 1.4 1.4-2.1 2.1zM16.4 5.6l2.1-2.1 1.4 1.4-2.1 2.1z",
    "bell" to "M12 22c1.1 0 2-.9 2-2h-4c0 1.1.89 2 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z",
    "bell-off" to "M12 22c1.1 0 2-.9 2-2h-4c0 1.1.9 2 2 2zm6-6v-5c0-3.07-1.63-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.64 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2zm-2 1H8v-6c0-2.48 1.51-4.5 4-4.5s4 2.02 4 4.5v6z",
    "saved" to "M17 3H7c-1.1 0-1.99.9-1.99 2L5 21l7-3 7 3V5c0-1.1-.9-2-2-2z",
    "save" to "M17 3H7c-1.1 0-1.99.9-1.99 2L5 21l7-3 7 3V5c0-1.1-.9-2-2-2zm0 15-5-2.18L7 18V5h10v13z",
    "rss" to "M6.18 15.64a2.18 2.18 0 0 1 2.18 2.18C8.36 19 7.38 20 6.18 20 5 20 4 19 4 17.82a2.18 2.18 0 0 1 2.18-2.18M4 4.44A15.56 15.56 0 0 1 19.56 20h-2.83A12.73 12.73 0 0 0 4 7.27V4.44m0 5.66a9.9 9.9 0 0 1 9.9 9.9h-2.83A7.07 7.07 0 0 0 4 12.93V10.1z",
    "settings" to "M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.488.488 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.484.484 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z",
    "search" to "M15.5 14h-.79l-.28-.27A6.471 6.471 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z",
    "refresh" to "M17.65 6.35A7.958 7.958 0 0 0 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0 1 12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z",
    "tune" to "M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z",
    "close" to "M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z",
    "back" to "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z",
    "open" to "M19 19H5V5h7V3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14c1.1 0 2-.9 2-2v-7h-2v7zM14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z",
    "copy" to "M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z",
    "spark" to "M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z",
    "expand" to "M16.59 8.59 12 13.17 7.41 8.59 6 10l6 6 6-6z",
    "delete" to "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM8 9h8v10H8V9zm7.5-5-1-1h-5l-1 1H5v2h14V4z",
    "add" to "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z",
    "translate" to "m12.87 15.07-2.54-2.51.03-.03A17.52 17.52 0 0 0 14.07 6H17V4h-7V2H8v2H1v2h11.17C11.5 7.92 10.44 9.75 9 11.35 8.07 10.32 7.3 9.19 6.69 8h-2c.73 1.63 1.73 3.17 2.98 4.56l-5.09 5.02L4 19l5-5 3.11 3.11.76-2.04zM18.5 10h-2L12 22h2l1.12-3h4.75L21 22h2l-4.5-12zm-2.62 7 1.62-4.33L19.12 17h-3.24z",
    "send" to "M2.01 21 23 12 2.01 3 2 10l15 2-15 2z",
    "tab" to "M21 3H3c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16H3V5h10v4h8v10z",
)
private val MIRRORED = setOf("back", "send")
fun icon(name: String): Element = svg("svg").apply {
    // Arrows that mean "back" or "send" point the other way in Arabic
    setAttribute("class", if (name in MIRRORED) "i mirror" else "i"); setAttribute("viewBox", "0 0 24 24"); setAttribute("aria-hidden", "true")
    appendChild(svg("path").apply { setAttribute("d", ICONS.getValue(name)) })
}
fun Element.iconButton(name: String, label: String, on: Boolean = false, enabled: Boolean = true, action: () -> Unit) = add("button", "icon-btn" + if (on) " on" else "") {
    appendChild(icon(name)); label(label); asDynamic().disabled = !enabled; click(action)
}
fun Element.button(text: String, style: String = "", icon: String? = null, enabled: Boolean = true, action: () -> Unit) = add("button", "btn $style".trim()) {
    if (icon != null) appendChild(icon(icon)); text(text); asDynamic().disabled = !enabled; click(action)
}

/** The app's signature: a heartbeat trace. It runs while something is loading and rests otherwise. */
private val BEAT = doubleArrayOf(0.0, 0.0, 0.0, -.12, 0.0, 0.0, .15, -1.0, .7, 0.0, 0.0, -.25, -.1, 0.0, 0.0, 0.0)
fun pulse(running: Boolean, beats: Int = 3, cls: String = ""): Element = svg("svg").apply {
    val n = beats * BEAT.size; setAttribute("class", "pulse ${if (running) "run" else ""} $cls".trim()); setAttribute("viewBox", "0 0 $n 10"); setAttribute("preserveAspectRatio", "none")
    val d = (0..n).joinToString("") { i -> (if (i == 0) "M" else "L") + "$i ${5.8 + BEAT[i % BEAT.size] * 5}" }
    listOf("", "head").forEach { c -> appendChild(svg("path").apply { setAttribute("d", d); setAttribute("pathLength", "100"); if (c.isNotEmpty()) setAttribute("class", c) }) }
}
fun Element.loading(height: Int = 40) = add("div", "loading") { appendChild(pulse(true).also { it.setAttribute("style", "height:${height}px") }) }

private fun mix(a: Long, b: Long, t: Double): String {
    fun ch(c: Long, s: Int) = (c shr s and 0xff).toInt()
    val rgb = listOf(16, 8, 0).map { s -> (ch(a, s) + (ch(b, s) - ch(a, s)) * t).toInt() }
    return "rgb(${rgb.joinToString()})"
}
/** Pictures fail all the time, so the loaded ones are remembered to skip the fade on the next redraw. */
private val shown = HashSet<String>()
/** The article's picture, over drawn artwork that shows whenever a feed has no image or it fails to load. */
fun art(a: Article, cls: String = "", markTop: Boolean = false): E = h("div", "art $cls" + if (markTop) " mark-top" else "") {
    val base = topic(a.topics.firstOrNull().orEmpty())?.color ?: 0xFF1F5F52; val seed = a.id.hashCode()
    style.setProperty("--art", mix(base, 0xFF0B1210, .45)); style.setProperty("--x", "${20 + (seed and 0xff) * 100 / 420}%")
    style.setProperty("--y", "${25 + (seed shr 8 and 0xff) * 100 / 500}%"); style.setProperty("--r", "clamp(16px, 13%, 60px)")
    appendChild(pulse(false, 1))
    val src = a.image ?: return@h
    add("img") { val img = this as HTMLImageElement; img.alt = ""; setAttribute("loading", "lazy"); setAttribute("referrerpolicy", "no-referrer")
        if (src in shown) img.classList.add("ok")
        on("load") { shown += src; img.classList.add("ok") }; on("error") { img.remove() }; img.src = src }
}

fun t(en: String, ar: String) = if (App.uiLang == "ar") ar else en
fun ago(at: Long, now: Long): String {
    val m = ((now - at) / 60000).coerceAtLeast(0)
    return when { m < 1 -> t("now", "الآن"); m < 60 -> t("${m}m", "قبل $m د"); m < 1440 -> t("${m / 60}h", "قبل ${m / 60} س"); else -> t("${m / 1440}d", "قبل ${m / 1440} ي") }
}
