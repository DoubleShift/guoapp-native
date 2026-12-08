package com.guoapp.app.core

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "GuoappNative"

/** File-based debug log — bypasses Flyme logcat restrictions. Written to external files dir (globally readable via adb). */
private var logFile: File? = null
private val logTimeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

fun initDebugLog(context: Context) {
    // External files dir is readable by adb without run-as (which Flyme blocks).
    logFile = File(context.getExternalFilesDir(null), "debug.log")?.apply {
        parentFile?.mkdirs()
        writeText("")
    } ?: File(context.filesDir, "debug.log").apply { writeText("") }
    log("=== debug log started ===")
}

fun log(msg: String) {
    val line = "${logTimeFmt.format(Date())} $msg"
    Log.i(TAG, msg)
    try { logFile?.appendText(line + "\n") } catch (_: Throwable) {}
}

/**
 * JNI bridge to libduanju_core.so (Go core).
 * The bridge exports standard JNI symbols Java_com_guoapp_app_core_NativeCore_nativeRequest
 * and Java_com_guoapp_app_core_NativeCore_nativeFree, which the external funs below bind to.
 * Real protocol: initialize -> prepareModule(source=id) -> installModule(token).
 * The Go core downloads module packages itself (index voting + SHA-256 + proxy).
 */
object NativeCore {
    @Volatile
    private var loaded = false

    @Volatile
    private var initialized = false

    fun ensureLoaded(): Boolean {
        synchronized(this) {
            if (loaded) return true
        }
        return try {
            log("ensureLoaded: loading libduanju_core...")
            System.loadLibrary("duanju_core")
            loaded = true
            log("ensureLoaded: libduanju_core loaded OK")
            true
        } catch (t: Throwable) {
            log("ensureLoaded FAILED: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    // Bound to Java_com_guoapp_app_core_NativeCore_nativeRequest / nativeFree in bridge/main.go.
    private external fun nativeRequest(input: String): String
    private external fun nativeFree(value: String)

    /** Suspend wrapper — Go work runs off the main thread. */
    suspend fun request(json: String): String = withContext(Dispatchers.IO) {
        if (!ensureLoaded()) {
            log("request: core not loaded, abort")
            return@withContext """{"ok":false,"error":"Go core not loaded"}"""
        }
        try {
            log("request >>> ${json.take(200)}")
            val result = nativeRequest(json)
            log("request <<< ${result.take(300)}")
            result
        } catch (t: Throwable) {
            log("nativeRequest THREW: ${t.javaClass.simpleName}: ${t.message}")
            """{"ok":false,"error":"${t.message?.replace("\"", "'") ?: "native error"}"}"""
        }
    }

    /** Step 1: initialize the engine with absolute data/cache/download paths. */
    suspend fun initialize(context: Context): Boolean {
        if (initialized) return true
        val dir = context.filesDir.absolutePath
        val cache = java.io.File(context.cacheDir, "core").absolutePath
        val downloads = java.io.File(context.filesDir, "downloads").absolutePath
        java.io.File(cache).mkdirs()
        java.io.File(downloads).mkdirs()
        val json = JSONObject().apply {
            put("action", "initialize")
            put("directory", dir)
            put("cache", cache)
            put("downloads", downloads)
        }.toString()
        val ok = request(json).contains("\"ok\":true")
        initialized = ok
        return ok
    }

    /** Step 2: stage a module package by id; Go core downloads + verifies it. */
    suspend fun prepareModule(id: String, bundled: Boolean = false): String? {
        val json = JSONObject().apply {
            put("action", "prepareModule")
            put("source", id)
            put("bundled", bundled)
        }.toString()
        val result = request(json)
        if (!result.contains("\"ok\":true")) return null
        return try {
            JSONObject(result).getJSONObject("data").optString("token").takeIf { it.isNotEmpty() }
        } catch (_: Throwable) { null }
    }

    /** Step 2 (local): stage a module from a local zip file path. Bypasses network download. */
    suspend fun prepareModuleLocal(filePath: String): String? {
        val json = JSONObject().apply {
            put("action", "prepareModule")
            put("file", filePath)
        }.toString()
        val result = request(json)
        log("prepareModuleLocal($filePath) >>> ${result.take(200)}")
        if (!result.contains("\"ok\":true")) return null
        return try {
            JSONObject(result).getJSONObject("data").optString("token").takeIf { it.isNotEmpty() }
        } catch (_: Throwable) { null }
    }

    /** Step 3: commit a staged module by token. */
    suspend fun installModule(token: String): Boolean {
        val json = JSONObject().apply {
            put("action", "installModule")
            put("token", token)
        }.toString()
        return request(json).contains("\"ok\":true")
    }

    /** List installed modules. */
    suspend fun modules(): List<ModuleInfo> {
        val result = request("""{"action":"modules"}""")
        if (!result.contains("\"ok\":true")) return emptyList()
        return try {
            val items = JSONObject(result).getJSONObject("data").getJSONArray("items")
            (0 until items.length()).map { i ->
                val o = items.getJSONObject(i)
                ModuleInfo(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    version = o.optString("version"),
                    installed = o.optBoolean("installed"),
                )
            }
        } catch (_: Throwable) { emptyList() }
    }

    data class ModuleInfo(val id: String, val name: String, val version: String, val installed: Boolean)

    /** Catalog page for an installed source. */
    suspend fun catalog(sourceId: String, page: Int, category: String, session: String): String {
        val json = JSONObject().apply {
            put("action", "catalog")
            put("source", sourceId)
            put("page", page)
            put("category", category)
            put("session", session)
            put("sequence", System.currentTimeMillis())
        }.toString()
        return request(json)
    }
}
