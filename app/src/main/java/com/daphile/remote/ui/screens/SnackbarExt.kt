package com.daphile.remote.ui.screens

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 操作提示保留时长：比 Material 默认的 4 秒更短，减少遮挡。 */
private const val QUICK_SNACKBAR_MS = 1600L

/**
 * 轻量操作提示：
 * 1. 连续触发时立即关闭上一条，保证用户看到的是最新提示；
 * 2. 1.6 秒后自动消失，不阻塞连续操作。
 */
suspend fun SnackbarHostState.showQuick(message: String) {
    currentSnackbarData?.dismiss()
    coroutineScope {
        val dismissJob = launch {
            delay(QUICK_SNACKBAR_MS)
            currentSnackbarData?.dismiss()
        }
        try {
            showSnackbar(message = message, duration = SnackbarDuration.Indefinite)
        } finally {
            dismissJob.cancel()
        }
    }
}
