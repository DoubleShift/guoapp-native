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
import com.guoapp.app.core.ModuleInstaller
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen() {
    val context = LocalContext.current
    var installStatus by remember { mutableStateOf("正在自动安装模块…") }
    var modulesReady by remember { mutableStateOf(false) }
    var installedNames by remember { mutableStateOf(listOf<String>()) }

    LaunchedEffect(Unit) {
        val defs = ModuleInstaller.bundledDefs(context)
        val names = mutableListOf<String>()
        for (def in defs) {
            val zip = ModuleInstaller.fetchAndVerify(def)
            if (zip != null) {
                val result = NativeCore.installModule(def.id, java.util.Base64.getEncoder().encodeToString(zip))
                if (result.contains("\"ok\":true")) names.add(def.name)
            }
        }
        installedNames = names
        installStatus = if (names.isNotEmpty()) "${names.size} 个模块已自动安装" else "模块安装失败，请检查网络"
        modulesReady = names.isNotEmpty()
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
