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

        // 开启边到边：窗口不再被遗留 adjustResize 二次压缩，键盘高度统一由 WindowInsets.ime 精确下发
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // 暖白铺底 + 深色状态栏图标，与毛玻璃首页一致
        window.statusBarColor = 0xFFFFF8F2.toInt()
        window.navigationBarColor = 0xFFFFF8F2.toInt()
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
