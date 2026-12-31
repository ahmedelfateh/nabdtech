package app.nabd.ext

/** One script for both halves: the service worker has no document, the page does. */
fun main() { if (js("typeof document === 'undefined'") as Boolean) background() else page() }
