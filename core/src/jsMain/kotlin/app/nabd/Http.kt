package app.nabd

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.js.Js
import io.ktor.client.plugins.api.createClientPlugin

/** Anthropic refuses calls made from a browser unless they say so. The key is the reader's own, kept in their browser. */
private val BrowserAccess = createClientPlugin("BrowserAccess") {
    onRequest { request, _ -> if (request.url.host == "api.anthropic.com") request.headers.append("anthropic-dangerous-direct-browser-access", "true") }
}

internal actual fun httpClient(config: HttpClientConfig<*>.() -> Unit) = HttpClient(Js) { config(); install(BrowserAccess) }
