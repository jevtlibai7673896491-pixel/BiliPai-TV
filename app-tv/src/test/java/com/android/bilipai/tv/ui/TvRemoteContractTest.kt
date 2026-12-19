package com.android.bilipai.tv.ui

import android.view.KeyEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** 全局遥控契约：MENU/设置键呼出侧栏、SEARCH 直达搜索、其余按键不被根级拦截。 */
class TvRemoteContractTest {

    @Test
    fun menuKeyOpensSideRail() {
        assertEquals(TvRemoteAction.OpenRail, TvRemoteContract.actionFor(KeyEvent.KEYCODE_MENU))
        assertEquals(TvRemoteAction.OpenRail, TvRemoteContract.actionFor(KeyEvent.KEYCODE_SETTINGS))
    }

    @Test
    fun searchKeyOpensSearchPage() {
        assertEquals(TvRemoteAction.OpenSearch, TvRemoteContract.actionFor(KeyEvent.KEYCODE_SEARCH))
    }

    @Test
    fun dpadKeysAreNotConsumedGlobally() {
        assertEquals(TvRemoteAction.None, TvRemoteContract.actionFor(KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(TvRemoteAction.None, TvRemoteContract.actionFor(KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(TvRemoteAction.None, TvRemoteContract.actionFor(KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(TvRemoteAction.None, TvRemoteContract.actionFor(KeyEvent.KEYCODE_ENTER))
    }

    @Test
    fun backKeyIsNeverInterceptedByRootContract() {
        assertEquals(TvRemoteAction.None, TvRemoteContract.actionFor(KeyEvent.KEYCODE_BACK))
    }

    @Test
    fun mediaKeysStayScopedToPlayerAndAreNotRootActions() {
        assertEquals(TvRemoteAction.None, TvRemoteContract.actionFor(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertEquals(TvRemoteAction.None, TvRemoteContract.actionFor(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD))
    }
}
