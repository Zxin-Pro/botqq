package io.github.zxinpro.botqq.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * 软键盘高度兜底：个别机型在 edge-to-edge 下拿不到 WindowInsets.ime，
 * 用 windowVisibleDisplayFrame 算出的键盘高度顶上。
 */
object KeyboardState {
    var heightPx by mutableIntStateOf(0)
}
