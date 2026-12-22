package com.telefrost.customui.bridge

import android.app.Activity
import android.view.ViewGroup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.telegram.messenger.CustomHookBridge

class CustomHookBridgeTest {

    @Before
    fun setUp() {
        CustomHookBridge.resetToNoOp()
    }

    @After
    fun tearDown() {
        CustomHookBridge.resetToNoOp()
    }

    @Test
    fun defaultNoOpDelegates_areSafeAndNonBlocking() {
        assertFalse(CustomHookBridge.getAppLifecycle().isInitialized())
        assertFalse(CustomHookBridge.getThemeHook().isGlassModeEnabled())
        assertNull(CustomHookBridge.getThemeHook().overrideThemeColor(1, 0xFFFFFFFF.toInt()))
        assertFalse(CustomHookBridge.getNavigationShell().isCustomShellEnabled())
        assertTrue(CustomHookBridge.getNavigationShell().shouldAllowNativeDrawer())
        assertFalse(CustomHookBridge.getDialogsFilter().shouldHideDialog(0, 123L, 0, false, true, false))
        assertNull(CustomHookBridge.getTranslationHook().resolveInitialLocale())
        assertFalse(CustomHookBridge.getTranslationHook().isCustomTranslationEnabled())
        assertEquals("Hello", CustomHookBridge.getTranslationHook().convertScriptIfNeeded("Hello"))
        assertEquals("Deposit", CustomHookBridge.getBotUiHook().getTranslatedButtonText(0, 1L, 2, 0, 0, "Deposit"))
        assertFalse(CustomHookBridge.getBotUiHook().isInlineTranslateButtonEnabled())
    }

    @Test
    fun registeredDelegates_routeCallsCorrectlyAndResetSafely() {
        CustomHookBridge.setThemeHook(object : CustomHookBridge.ThemeHookDelegate {
            override fun isGlassModeEnabled(): Boolean = true

            override fun overrideThemeColor(colorKey: Int, originalColor: Int): Int = 0x80FFFFFF.toInt()

            override fun attachRootWallpaper(activity: Activity, rootContainer: ViewGroup) = Unit

            override fun onDayNightChanged(isDark: Boolean) = Unit
        })

        CustomHookBridge.setDialogsFilter { _, _, folderId, isPinned, isChannel, isBot ->
            folderId == 0 && !isPinned && (isChannel || isBot)
        }

        assertTrue(CustomHookBridge.getThemeHook().isGlassModeEnabled())
        assertEquals(0x80FFFFFF.toInt(), CustomHookBridge.getThemeHook().overrideThemeColor(1, 0))
        assertTrue(CustomHookBridge.getDialogsFilter().shouldHideDialog(0, 100L, 0, false, true, false))
        assertFalse(CustomHookBridge.getDialogsFilter().shouldHideDialog(0, 100L, 0, true, true, false))
        assertFalse(CustomHookBridge.getDialogsFilter().shouldHideDialog(0, 100L, 2, false, true, false))

        CustomHookBridge.resetToNoOp()
        assertFalse(CustomHookBridge.getThemeHook().isGlassModeEnabled())
        assertFalse(CustomHookBridge.getDialogsFilter().shouldHideDialog(0, 100L, 0, false, true, false))
    }
}
