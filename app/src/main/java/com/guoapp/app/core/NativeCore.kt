package com.guoapp.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * JNI bridge to libduanju_core.so (Go core).
 * Mirrors the original guoapp DuanjuRequest/DuanjuFree contract:
 * a single JSON-in / JSON-out request dispatcher.
 */
object NativeCore {
    @Volatile
    private var loaded = false

    fun ensureLoaded(): Boolean = synchronized(this) {
        if (loaded) {
            true
        } else {
            try {
                System.loadLibrary("duanju_core")
                loaded = true
            } catch (t: Throwable) {
                false
            }
        }
    }

    private external fun nativeRequest(input: String): String
    private external fun nativeFree(value: String)

    /** Suspend wrapper — Go work runs off the main thread. */
    suspend fun request(json: String): String = withContext(Dispatchers.IO) {
        if (!ensureLoaded()) return@withContext """{"ok":false,"error":"Go core not loaded"}"""
        try {
            nativeRequest(json)
        } catch (t: Throwable) {
            """{"ok":false,"error":"${t.message?.replace("\"", "'") ?: "native error"}"}"""
        }
    }

    /** High-level: install a module from staged zip bytes (base64). */
    suspend fun installModule(id: String, zipBase64: String): String =
        request("""{"action":"installModule","id":"$id","zip":"$zipBase64"}""")

    /** High-level: list installed modules. */
    suspend fun modules(): String =
        request("""{"action":"modules"}""")

    /** High-level: catalog page for a source. */
    suspend fun catalog(sourceId: String, page: Int, category: String): String =
        request("""{"action":"catalog","source":"$sourceId","page":$page,"category":"$category"}""")

    /** High-level: search across a source. */
    suspend fun search(sourceId: String, page: Int, query: String): String =
        request("""{"action":"search","source":"$sourceId","page":$page,"query":"$query"}""")
}
