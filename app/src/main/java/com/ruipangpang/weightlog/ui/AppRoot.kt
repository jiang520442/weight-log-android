package com.ruipangpang.weightlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ruipangpang.weightlog.ui.dialogs.AiSettingsDialog
import com.ruipangpang.weightlog.ui.dialogs.DishResultDialog
import com.ruipangpang.weightlog.ui.dialogs.ImagePreviewDialog
import com.ruipangpang.weightlog.ui.dialogs.ProfileDialog
import com.ruipangpang.weightlog.ui.dialogs.UploadConfirmDialog
import com.ruipangpang.weightlog.ui.theme.AppColors

/** 应用根：加载中 → 主界面；弹窗按状态叠加在界面之上。 */
@Composable
fun AppRoot(vm: MainViewModel) {
    val app = vm.app
    if (app == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(AppColors.Bg),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = AppColors.Accent)
        }
        return
    }

    Box(Modifier.fillMaxSize()) {
        HomeScreen(vm, app)
        com.ruipangpang.weightlog.ui.components.FloatingAssistant(vm)
    }

    if (vm.profileDialog) {
        ProfileDialog(
            profile = app.profile,
            onCancel = { vm.cancelProfile() },
            onSave = { age, height, sex, start, target ->
                vm.saveProfile(age, height, sex, start, target)
            },
        )
    }

    vm.aiInfo?.let { info ->
        if (vm.aiDialog) {
            AiSettingsDialog(
                info = info,
                testResult = vm.aiTestResult,
                onTest = { vm.testAi() },
                onCancel = { vm.closeAi() },
                onSave = { base, model, key, enabled, limit, policy, deepThinking ->
                    vm.saveAiSettings(base, model, key, enabled, limit, policy, deepThinking)
                },
            )
        }
    }

    vm.uploadConfirm?.let { pending ->
        UploadConfirmDialog(
            model = pending.model,
            onChoice = { vm.uploadDecision(it) },
        )
    }

    vm.dishDialog?.let { dish ->
        DishResultDialog(
            state = dish,
            onCancel = { vm.closeDish() },
            onConfirm = { selected -> vm.addDishes(selected, vm.mealType) },
        )
    }

    vm.previewImage?.let { url ->
        ImagePreviewDialog(dataUrl = url, onClose = { vm.closePreview() })
    }
}
