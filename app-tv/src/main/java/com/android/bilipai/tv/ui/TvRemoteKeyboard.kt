@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.android.bilipai.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.android.bilipai.tv.R
import com.android.purebilibili.core.ui.ContainerLevel

/**
 * 遥控器屏幕键盘的布局与文本编辑模型（纯逻辑，TvRemoteKeyboardTest 覆盖）。
 *
 * TV 版输入契约：Android 11 TV 盒子普遍没有可用的系统输入法，手机版「聚焦输入框 →
 * 唤起 IME」的路径在 TV 上是死路；D-pad 网格键盘是唯一可靠输入，拼音走联想候选行。
 */
object TvKeyboardLayout {
    /** 退格哨兵键值（与可打印字符区分）。 */
    const val BACKSPACE = "\b"
    /** 单条搜索词长度上限，防遥控误触持续灌入。 */
    const val MAX_QUERY_LENGTH = 40

    /** 数字行 + 三行 QWERTY；符号不设行，依赖候选/热词覆盖常用词。 */
    val rows: List<List<String>> = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("z", "x", "c", "v", "b", "n", "m"),
    )

    /** 键盘呼出后焦点落点（首行首键）。 */
    val firstKey: String = rows.first().first()

    /** 应用一次按键：普通键追加、退格删尾、超长截断。 */
    fun applyKey(draft: String, key: String): String = when {
        key == BACKSPACE -> draft.dropLast(1)
        key.isEmpty() -> draft
        else -> (draft + key).take(MAX_QUERY_LENGTH)
    }
}

/**
 * 自绘 D-pad 屏幕键盘：呼出后焦点自动落首键，行内左右、行间上下由 Compose 焦点搜索完成；
 * 返回键收起由调用方的 BackHandler 接管；联想候选行位于键盘上方、由调用方渲染。
 */
@Composable
internal fun TvRemoteKeyboard(
    onKey: (String) -> Unit,
    onSearch: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstFocus.requestFocus() }
    Column(
        modifier
            .fillMaxWidth()
            .tvGlass(TvUiTokens.shape(ContainerLevel.Card), sampleBackdrop = false)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.tv_keyboard_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TvKeyboardLayout.rows.forEachIndexed { rowIndex, row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                row.forEach { key ->
                    TvKeyboardKey(
                        label = key,
                        testTag = "tv-key-$key",
                        onClick = { onKey(key) },
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (rowIndex == 0 && key == TvKeyboardLayout.firstKey) Modifier.focusRequester(firstFocus)
                                else Modifier,
                            ),
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            TvKeyboardKey(stringResource(R.string.tv_keyboard_backspace), "tv-key-backspace", { onKey(TvKeyboardLayout.BACKSPACE) }, Modifier.weight(1.6f))
            TvKeyboardKey(stringResource(R.string.tv_keyboard_space), "tv-key-space", { onKey(" ") }, Modifier.weight(2.4f))
            TvKeyboardKey(stringResource(R.string.tv_keyboard_hide), "tv-key-hide", onHide, Modifier.weight(1.6f))
            TvKeyboardKey(stringResource(R.string.tv_screen_search), "tv-key-search", onSearch, Modifier.weight(1.6f))
        }
    }
}

@Composable
private fun TvKeyboardKey(label: String, testTag: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactive = LocalTvInteractive.current
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = { if (interactive) onClick() },
        enabled = interactive,
        modifier = modifier
            .testTag(testTag)
            .heightIn(min = TvUiTokens.minimumButtonHeight),
        shape = ButtonDefaults.shape(shape = RoundedCornerShape(10.dp)),
        scale = ButtonDefaults.scale(focusedScale = 1f),
        colors = ButtonDefaults.colors(
            containerColor = colors.surfaceVariant,
            contentColor = colors.onSurface,
            focusedContainerColor = colors.primary,
            focusedContentColor = colors.onPrimary,
        ),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}
