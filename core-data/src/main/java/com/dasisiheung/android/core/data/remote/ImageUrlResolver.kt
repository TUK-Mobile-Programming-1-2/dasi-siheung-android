package com.dasisiheung.android.core.data.remote

/** Resolves photo paths against the backend that returned them. Absolute URLs stay intact. */
class ImageUrlResolver(baseUrl: String) {
    private val server = baseUrl.trimEnd('/')

    fun resolve(url: String?): String? {
        val path = url?.trim().orEmpty()
        return when {
            path.isEmpty() -> null
            path.startsWith("http://") || path.startsWith("https://") -> path
            else -> "$server/${path.trimStart('/')}"
        }
    }
}
