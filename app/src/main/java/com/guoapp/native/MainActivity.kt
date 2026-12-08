package com.guoapp.native

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.guoapp.native.ui.GuoappTheme
import com.guoapp.native.ui.MainScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GuoappTheme {
                MainScreen()
            }
        }
    }
}
