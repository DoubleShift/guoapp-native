package com.guoapp.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.guoapp.app.core.NativeCore
import com.guoapp.app.core.log
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import java.io.File
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen() {
    val context = LocalContext.current
    var installStatus by remember { mutableStateOf("正在初始化核心…") }
    var modulesReady by remember { mutableStateOf(false) }
    var installedNames by remember { mutableStateOf(listOf<String>()) }

    LaunchedEffect(Unit) {
        log("DiscoverScreen.LaunchedEffect: start")
        // Step 1: initialize Go core engine
        val initOk = NativeCore.initialize(context)
        log("DiscoverScreen: initialize=$initOk")
        if (!initOk) {
            installStatus = "核心初始化失败，请重启应用"
            return@LaunchedEffect
        }
        installStatus = "正在自动安装模块…"

        // Read bundled module defs from assets (id + name only; Go core downloads)
        val defs = try {
            val text = context.assets.open("bundled_modules/index.json").bufferedReader().use { it.readText() }
            val arr = org.json.JSONObject(text).getJSONArray("modules")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                o.getString("id") to o.getString("name")
            }
        } catch (t: Throwable) {
            log("DiscoverScreen: asset read FAILED: ${t.javaClass.simpleName}: ${t.message}")
            emptyList()
        }
        log("DiscoverScreen: defs=${defs.size} ids=${defs.map { it.first }}")

        // Steps 2+3: read module files from assets -> write local zip -> prepareModuleLocal -> installModule
        val names = mutableListOf<String>()
        val cacheDir = File(context.cacheDir, "modules").apply { mkdirs() }
        for ((id, name) in defs) {
            log("DiscoverScreen: installing $id from assets...")
            try {
                // Read manifest.json + main.js from assets
                val manifestBytes = context.assets.open("bundled_modules/$id/manifest.json").readBytes()
                val mainBytes = context.assets.open("bundled_modules/$id/main.js").readBytes()
                // Write zip to cache dir
                val zipFile = File(cacheDir, "$id.zip")
                ZipOutputStream(zipFile.outputStream()).use { zos ->
                    zos.putNextEntry(ZipEntry("manifest.json"))
                    zos.write(manifestBytes)
                    zos.closeEntry()
                    zos.putNextEntry(ZipEntry("main.js"))
                    zos.write(mainBytes)
                    zos.closeEntry()
                }
                log("DiscoverScreen: zip written ${zipFile.absolutePath} (${zipFile.length()} bytes)")
                // Stage via local file path (bypasses GitHub download)
                val token = NativeCore.prepareModuleLocal(zipFile.absolutePath)
                log("DiscoverScreen: prepareModuleLocal($id) token=$token")
                if (token != null) {
                    val ok = NativeCore.installModule(token)
                    log("DiscoverScreen: installModule($token) ok=$ok")
                    if (ok) names.add(name)
                }
            } catch (t: Throwable) {
                log("DiscoverScreen: install $id FAILED: ${t.javaClass.simpleName}: ${t.message}")
            }
        }
        installedNames = names
        installStatus = if (names.isNotEmpty()) "${names.size} 个模块已自动安装" else "模块安装失败，请查看日志"
        modulesReady = names.isNotEmpty()
        log("DiscoverScreen: done names=$names ready=$modulesReady")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
    ) {
        item {
            Text("发现", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(installStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!modulesReady) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else {
            items(installedNames) { name ->
                Card(modifier = Modifier.fillMaxWidth(), onClick = { /* open catalog */ }) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(modifier = Modifier.size(42.dp), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
                            Box(contentAlignment = Alignment.Center) { Text(name.first().toString(), style = MaterialTheme.typography.titleMedium) }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(name, style = MaterialTheme.typography.bodyLarge)
                            Text("已就绪 · 点击浏览", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    var selectedTab by remember { mutableIntStateOf(0) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0 }, icon = { Icon(Icons.Default.Search, contentDescription = "发现") }, label = { Text("发现") })
                NavigationBarItem(selected = selectedTab == 1, onClick = { selectedTab = 1 }, icon = { Icon(Icons.Default.Favorite, contentDescription = "追剧") }, label = { Text("追剧") })
                NavigationBarItem(selected = selectedTab == 2, onClick = { selectedTab = 2 }, icon = { Icon(Icons.Default.Person, contentDescription = "我的") }, label = { Text("我的") })
            }
        },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (selectedTab) {
                0 -> DiscoverScreen()
                1 -> PlaceholderScreen("追剧")
                else -> PlaceholderScreen("我的")
            }
        }
    }
}

@Composable
private fun PlaceholderScreen(name: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(name, style = MaterialTheme.typography.headlineSmall)
    }
}
