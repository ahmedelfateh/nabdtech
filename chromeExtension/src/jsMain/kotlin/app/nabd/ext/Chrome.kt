package app.nabd.ext

import kotlinx.coroutines.*
import kotlin.js.Promise

/** The extension APIs. Typed loosely on purpose: only a handful of calls are used. */
external val chrome: dynamic
private val navigator: dynamic get() = js("navigator")

fun obj(vararg pairs: Pair<String, Any?>): dynamic = kotlin.js.json(*pairs)
/** Always store the result in a typed val before using it as dynamic: Kotlin/JS skips the suspension check when a call's result is indexed straight away. */
suspend fun <T> wait(promise: dynamic): T = promise.unsafeCast<Promise<T>>().await()
/** Fire and forget, but say so in the console when it fails. */
fun quiet(promise: dynamic, what: String) { promise.unsafeCast<Promise<Any?>>().catch { e -> console.warn("NabdTech: $what failed", e) } }

const val ALARM = "refresh"
/** Only one copy of the engine may hold the data at a time: an open NabdTech tab, otherwise the background worker. */
const val LOCK = "nabd-data"
const val HANDOFF = "nabd-handoff"
/** Brings forward NabdTech if it is already open in this window, and otherwise opens it in a new tab. */
suspend fun openTab() {
    val page = chrome.runtime.getURL("app.html") as String
    // Lists the extension's own tabs, without needing permission to see every tab's address
    val open: Array<dynamic> = wait(chrome.runtime.getContexts(obj("contextTypes" to arrayOf("TAB"))))
    val window: dynamic = wait(chrome.windows.getCurrent())
    val here = open.firstOrNull { it.windowId == window.id && (it.documentUrl as? String)?.startsWith(page) == true }
    if (here != null) quiet(chrome.tabs.update(here.tabId, obj("active" to true)), "showing NabdTech") else quiet(chrome.tabs.create(obj("url" to page)), "opening NabdTech")
}

/** Asks for the data lock. With [ifAvailable], [block] gets false straight away when someone else holds it. */
fun withLock(ifAvailable: Boolean, block: (Boolean) -> Promise<Any?>?) {
    navigator.locks.request(LOCK, obj("ifAvailable" to ifAvailable)) { lock: dynamic -> block(lock != null) }
}

/** A worker is stopped after 30 idle seconds. Calling an extension API counts as activity, so long jobs check in every 20. */
suspend fun <T> keepAlive(block: suspend () -> T): T = coroutineScope {
    val ping = launch { while (true) { delay(20_000); quiet(chrome.runtime.getPlatformInfo(), "keep-alive") } }
    try { block() } finally { ping.cancel() }
}

suspend fun addBadge(n: Int) {
    val text: String = wait(chrome.action.getBadgeText(obj())); val now = text.toIntOrNull() ?: 0
    quiet(chrome.action.setBadgeText(obj("text" to "${now + n}")), "badge")
}
fun clearBadge() = quiet(chrome.action.setBadgeText(obj("text" to "")), "badge")
