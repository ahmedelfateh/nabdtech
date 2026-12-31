package app.nabd.ext

import app.nabd.*
import kotlinx.coroutines.*

/** The service worker: opens NabdTech from the toolbar, checks the feeds on a timer while it is closed, and turns matches into notifications. */
@OptIn(DelicateCoroutinesApi::class)
fun background() {
    // Listeners have to be in place before the first await, or Chrome drops the event that woke the worker
    chrome.action.onClicked.addListener { GlobalScope.launch { openTab() } }
    quiet(chrome.action.setBadgeBackgroundColor(obj("color" to "#D63F22")), "badge")
    chrome.runtime.onInstalled.addListener { GlobalScope.launch { schedule(ExtPlatform.settings().refreshMinutes) } }
    chrome.runtime.onStartup.addListener { GlobalScope.launch { val alarm: Any? = wait(chrome.alarms.get(ALARM)); if (alarm == null) schedule(ExtPlatform.settings().refreshMinutes) } }
    chrome.alarms.onAlarm.addListener { alarm: dynamic -> if (alarm.name == ALARM) refresh() }
    chrome.notifications.onClicked.addListener { id: String ->
        if (id.startsWith("nabd:")) { quiet(chrome.tabs.create(obj("url" to id.removePrefix("nabd:"))), "opening a story"); quiet(chrome.notifications.clear(id), "notification") }
    }
}

@OptIn(DelicateCoroutinesApi::class)
private fun refresh() = withLock(ifAvailable = true) { free ->
    // While NabdTech is open it refreshes by itself
    if (!free) null else GlobalScope.promise { keepAlive {
        try {
            val p = ExtPlatform.load(); val repo = Repo(p); repo.ready()
            val alerts = repo.refresh(); repo.flush()
            if (alerts.isNotEmpty()) { p.notify(alerts, repo.state.value.settings.lang); addBadge(alerts.size) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { console.warn("NabdTech: background refresh failed", e) }
    } }
}
