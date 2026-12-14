package dev.aladins.focustube.data.remote.captions

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * The caption client's cookies, in memory only (never saved, never logged). YouTube sets a few on
 * the watch page; the consent cookie is added by hand when YouTube asks for consent.
 */
class MemoryCookieJar : CookieJar {
    private val cookies = mutableMapOf<String, Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { this.cookies[key(it)] = it }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        this.cookies.values.removeAll { it.expiresAt < now }
        return this.cookies.values.filter { it.matches(url) }
    }

    @Synchronized
    fun add(cookie: Cookie) {
        cookies[key(cookie)] = cookie
    }

    @Synchronized
    fun clear() = cookies.clear()

    private fun key(cookie: Cookie) = "${cookie.domain}|${cookie.path}|${cookie.name}"
}
