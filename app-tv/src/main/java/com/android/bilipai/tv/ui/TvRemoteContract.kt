package com.android.bilipai.tv.ui

import android.view.KeyEvent

/** 遥控器全局按键在非播放器页面上的语义。 */
enum class TvRemoteAction {
    /** 未消费，交回焦点链（子组件优先）。 */
    None,
    /** 呼出悬浮侧栏（MENU / 设置键）。 */
    OpenRail,
    /** 直达搜索页（SEARCH 键）。 */
    OpenSearch,
}

/**
 * 全局遥控契约：TV 版按键语义集中在这一处，便于单测与后续扩展。
 * 播放器页面（媒体键、方向键 seek）不走此契约，由 TvPlayerScreen 自己处理。
 */
object TvRemoteContract {
    fun actionFor(keyCode: Int): TvRemoteAction = when (keyCode) {
        KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> TvRemoteAction.OpenRail
        KeyEvent.KEYCODE_SEARCH -> TvRemoteAction.OpenSearch
        else -> TvRemoteAction.None
    }
}
