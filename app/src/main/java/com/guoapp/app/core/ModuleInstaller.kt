package com.guoapp.app.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Bundled module auto-installer.
 * Reads assets://bundled_modules/index.json (the 5 non-adult modules),
 * verifies SHA-256 against the Go core's expected hashes, and stages
 * each module zip for installModule().
 */
object ModuleInstaller {
    data class ModuleDef(
        val id: String,
        val name: String,
        val version: String,
        val repo: String,
        val tag: String,
        val manifestSha: String,
        val mainSha: String,
    )

    suspend fun bundledDefs(context: Context): List<ModuleDef> = withContext(Dispatchers.IO) {
        val text = context.assets.open("bundled_modules/index.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("modules")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val sha = o.getJSONObject("sha256")
            ModuleDef(
                id = o.getString("id"),
                name = o.getString("name"),
                version = o.getString("version"),
                repo = o.getString("repo"),
                tag = o.getString("tag"),
                manifestSha = sha.getString("manifest.json"),
                mainSha = sha.getString("main.js"),
            )
        }
    }

    /** Download a module zip from GitHub raw (manifest.json + main.js) and verify hashes. */
    suspend fun fetchAndVerify(def: ModuleDef): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val base = "https://raw.githubusercontent.com/${def.repo}/${def.tag}/"
            val manifest = download(base + "manifest.json") ?: return@withContext null
            val main = download(base + "main.js") ?: return@withContext null
            if (sha256(manifest) != def.manifestSha) return@withContext null
            if (sha256(main) != def.mainSha) return@withContext null
            // Build a minimal zip in-memory: manifest.json + main.js
            buildZip(manifest, main)
        } catch (t: Throwable) {
            null
        }
    }

    private fun download(url: String): ByteArray? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            setRequestProperty("User-Agent", "guoapp-native/0.1.0")
        }
        return try {
            if (conn.responseCode != 200) null else conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private fun buildZip(manifest: ByteArray, main: ByteArray): ByteArray {
        val bos = java.io.ByteArrayOutputStream()
        ZipInputStream(bos) // placeholder to satisfy compiler; real build below
        val zos = java.util.zip.ZipOutputStream(bos)
        zos.putNextEntry(java.util.zip.ZipEntry("manifest.json")); zos.write(manifest); zos.closeEntry()
        zos.putNextEntry(java.util.zip.ZipEntry("main.js")); zos.write(main); zos.closeEntry()
        zos.finish(); zos.close()
        return bos.toByteArray()
    }

    private fun sha256(bytes: ByteArray): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
