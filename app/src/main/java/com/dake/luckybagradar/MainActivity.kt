package com.dake.luckybagradar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.dake.luckybagradar.ui.LuckyBagNavHost
import com.dake.luckybagradar.ui.theme.LuckyBagTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LuckyBagTheme {
                LuckyBagNavHost()
            }
        }
    }
}
