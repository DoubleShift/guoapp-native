package com.guoapp.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.guoapp.app.core.initDebugLog
import com.guoapp.app.core.log
import com.guoapp.app.ui.GuoappTheme
import com.guoapp.app.ui.MainScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initDebugLog(this)
        log("MainActivity.onCreate")
        setContent {
            GuoappTheme {
                MainScreen()
            }
        }
    }
}
