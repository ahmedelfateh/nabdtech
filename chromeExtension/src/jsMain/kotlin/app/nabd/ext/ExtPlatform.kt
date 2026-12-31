package app.nabd.ext

import app.nabd.*
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.*
import org.w3c.dom.HTMLAnchorElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.url.URL
import org.w3c.files.Blob
import org.w3c.files.BlobPropertyBag
import kotlin.coroutines.resume
import kotlin.js.Date
import kotlin.js.Promise

/**
 * The browser side of [Platform]. The engine reads its files without waiting, so everything is loaded from
 * chrome.storage once at start and kept in memory; each write goes to both.
 * API keys sit in this browser profile's extension storage. They are not encrypted, and backups never include them.
 */
class ExtPlatform private constructor(private val files: MutableMap<String, String>, private val secrets: MutableMap<String, String>) : Platform {
    companion object {
        suspend fun load(): ExtPlatform {
            val got: Any? = wait(chrome.storage.local.get(null)); val all = got.asDynamic(); val f = HashMap<String, String>(); val s = HashMap<String, String>()
            (js("Object.keys")(all) as Array<String>).forEach { k -> val v = all[k] as? String ?: return@forEach; if (k.startsWith("f:")) f[k.drop(2)] = v else if (k.startsWith("s:")) s[k.drop(2)] = v }
            return ExtPlatform(f, s)
        }
        /** Settings without starting the whole engine, for the background worker. */
        suspend fun settings(): Settings {
            val got: Any? = wait(chrome.storage.local.get("f:settings.json"))
            return got.asDynamic()["f:settings.json"].unsafeCast<String?>()?.let { runCatching { json.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings()
        }
        private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    }
    /** Shows a short message on the page, in English and Arabic. */
    var toast: (String, String) -> Unit = { _, _ -> }
    /** Set once another window has taken over the data, so late writes from this one are dropped. */
    var frozen = false

    override val isDesktop = true
    override val version: String = chrome.runtime.getManifest().version as String
    override fun now() = Date.now().toLong()
    override fun systemLang() = chrome.i18n.getUILanguage() as String
    override fun read(name: String) = files[name]
    override fun write(name: String, text: String) { if (frozen) return; files[name] = text; quiet(chrome.storage.local.set(obj("f:$name" to text)), "saving $name") }
    override fun delete(name: String) { if (frozen) return; files.remove(name); quiet(chrome.storage.local.remove("f:$name"), "deleting $name") }
    override fun files() = files.keys.toList()
    override fun getSecret(name: String) = secrets[name]
    override fun setSecret(name: String, value: String) {
        if (frozen) return
        if (value.isBlank()) { secrets.remove(name); quiet(chrome.storage.local.remove("s:$name"), "removing a key") }
        else { secrets[name] = value; quiet(chrome.storage.local.set(obj("s:$name" to value)), "saving a key") }
    }
    override fun openUrl(url: String) { if (url.startsWith("http")) quiet(chrome.tabs.create(obj("url" to url)), "opening a tab") }
    override fun share(title: String, url: String) {
        window.navigator.clipboard.writeText("$title\n$url").then({ toast("Link copied", "تم نسخ الرابط") }, { toast(url, url) })
    }
    override fun notify(alerts: List<Alert>, lang: String) {
        alerts.take(3).forEach { (a, why) ->
            quiet(chrome.notifications.create("nabd:" + a.url, obj("type" to "basic", "iconUrl" to "icons/nabd.png", "title" to "$why · ${a.sourceName}", "message" to a.title, "contextMessage" to if (lang == "ar") "نبض التقنية" else "NabdTech")), "notification")
        }
    }
    override fun scheduleRefresh(minutes: Int) = schedule(minutes)

    override suspend fun saveFile(name: String, text: String): Boolean {
        // Chrome's save dialog when it is available; a plain download otherwise
        val picker = window.asDynamic().showSaveFilePicker
        if (picker != undefined) try {
            val handle: Any? = wait(picker(obj("suggestedName" to name, "types" to arrayOf(obj("description" to "NabdTech backup", "accept" to obj("application/json" to arrayOf(".json")))))))
            val out: Any? = wait(handle.asDynamic().createWritable()); wait<Any?>(out.asDynamic().write(text)); wait<Any?>(out.asDynamic().close()); return true
        } catch (e: Throwable) { if (e.asDynamic().name == "AbortError") return false }
        val url = URL.createObjectURL(Blob(arrayOf(text), BlobPropertyBag("application/json")))
        (document.createElement("a") as HTMLAnchorElement).apply { href = url; download = name }.click()
        window.setTimeout({ URL.revokeObjectURL(url) }, 10_000); return true
    }
    override suspend fun openFile(): String? = suspendCancellableCoroutine { c ->
        val input = document.createElement("input") as HTMLInputElement; input.type = "file"; input.accept = ".json,application/json"
        input.onchange = { val f = input.files?.item(0); if (f == null) c.resume(null) else if (f.size.toDouble() > 64.0 * 1024 * 1024) c.resume("") else f.asDynamic().text().unsafeCast<Promise<String>>().then({ c.resume(it) }, { c.resume(null) }); Unit }
        input.addEventListener("cancel", { if (c.isActive) c.resume(null) })
        input.click()
    }
}

fun schedule(minutes: Int) = quiet(chrome.alarms.create(ALARM, obj("periodInMinutes" to minutes, "delayInMinutes" to minutes)), "scheduling")
