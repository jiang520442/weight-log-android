package com.ruipangpang.weightlog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ruipangpang.weightlog.ui.AppRoot
import com.ruipangpang.weightlog.ui.MainViewModel
import com.ruipangpang.weightlog.ui.theme.WeightLogTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 保持桌面版那种浅色底 + 深色状态栏图标
        window.statusBarColor = 0xFFF6F6F3.toInt()
        window.navigationBarColor = 0xFFF6F6F3.toInt()
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true

        setContent {
            WeightLogTheme {
                val vm: MainViewModel = viewModel()
                AppRoot(vm)
            }
        }
    }
}
