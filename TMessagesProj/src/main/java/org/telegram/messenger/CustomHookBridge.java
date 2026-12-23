package org.telegram.messenger;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Pure-Java inversion-of-control bridge registry hosted in :TMessagesProj.
 *
 * Official Telegram classes call only 1~3 line static hooks on this class.
 * Concrete implementations live exclusively in :custom_ui and are registered at
 * process startup from :app_frost's ApplicationLoaderImpl.
 *
 * All delegates default to thread-safe no-op instances so :TMessagesProj remains
 * self-contained and safe in unit tests or standalone builds.
 */
public final class CustomHookBridge {

    public interface AppLifecycleDelegate {
        void onAppCreated(@NonNull Application application);

        boolean isInitialized();
    }

    public interface ThemeHookDelegate {
        boolean isGlassModeEnabled();

        @Nullable
        Integer overrideThemeColor(int colorKey, int originalColor);

        void attachRootWallpaper(@NonNull Activity activity, @NonNull ViewGroup rootContainer);

        void onDayNightChanged(boolean isDark);

        default void onActivityDestroyed(@NonNull Activity activity) {
        }

        @Nullable
        default Drawable resolveChatBackgroundDrawable(@NonNull Context context) {
            return null;
        }

        default int adjustDialogCellHeightPx(int defaultHeightPx, int oneDpPx) {
            return defaultHeightPx;
        }
    }

    public interface NavigationShellDelegate {
        boolean isCustomShellEnabled();

        void attachBottomShell(@NonNull Activity activity, @NonNull ViewGroup rootContainer);

        void onNavigationStackChanged(int stackSize, @Nullable String topFragmentClassName);

        boolean shouldAllowNativeDrawer();

        default boolean shouldShowBottomDock() {
            return true;
        }

        default int getInitialTabIndex() {
            return 0;
        }

        default int getChatsTabPosition(int defaultPosition) {
            return defaultPosition;
        }

        default boolean canSwipeTabs() {
            return true;
        }

        @Nullable
        default Object createTabFragment(int position, int currentAccount) {
            return null;
        }

        default void attachMainTabsDock(
                @NonNull Activity activity,
                @NonNull Object mainTabsFragment,
                @NonNull ViewGroup contentView,
                @NonNull View nativeTabsWrapper,
                @Nullable View nativeFadeView,
                @Nullable View viewPager,
                @Nullable Drawable glassBackground
        ) {
        }

        default void onMainTabsPositionChanged(int position, float animatedPosition) {
        }

        default void onMainTabsUnreadCountChanged(int unreadCount) {
        }

        default void onMainTabsVisibilityChanged(boolean visible) {
        }

        default void onMainTabsThemeUpdated() {
        }

        default void onMainTabsDestroyed(@NonNull Object mainTabsFragment) {
        }

        default void onActivityDestroyed(@NonNull Activity activity) {
        }

        default boolean handleBackPressed(@NonNull Activity activity) {
            return false;
        }

        default void openMinimalistDrawer(@NonNull Activity activity) {
        }

        default void openModeAndThemeStudio(@NonNull Activity activity) {
        }

        default void openAccountSwitcher(@NonNull View anchor) {
        }

        default void openAppearanceStudio(@NonNull Activity activity) {
        }

        default void openHardcoreMods(@NonNull Activity activity) {
        }
    }

    public interface DialogsFilterDelegate {
        boolean shouldHideDialog(
                int currentAccount,
                long dialogId,
                int folderId,
                boolean isPinned,
                boolean isChannel,
                boolean isBot
        );

        @NonNull
        default <T> ArrayList<T> filterMainDialogs(
                int currentAccount,
                int folderId,
                @NonNull ArrayList<T> dialogs
        ) {
            return dialogs;
        }

        default void attachTab1CategoryBar(
                @NonNull Activity activity,
                @NonNull Object dialogsActivity,
                @NonNull ViewGroup contentView,
                @Nullable View searchField,
                int currentAccount
        ) {
        }

        default int getTab1CategoryBarHeightPx(@NonNull Object dialogsActivity, int currentAccount) {
            return 0;
        }

        default void onDialogsTopOffsetChanged(
                @NonNull Object dialogsActivity,
                @Nullable View searchField,
                @Nullable View actionBar
        ) {
        }

        default void onDialogsSearchProgress(@NonNull Object dialogsActivity, float progress) {
        }

        default void onDialogsThemeUpdated(@NonNull Object dialogsActivity) {
        }

        default void onDialogsDestroyed(@NonNull Object dialogsActivity) {
        }
    }

    public interface TranslationResultCallback {
        void onSuccess(@NonNull String translatedText);

        void onError(@NonNull String reason);
    }

    public interface TranslationHookDelegate {
        @Nullable
        String resolveInitialLocale();

        boolean isCustomTranslationEnabled();

        boolean shouldUnlockAutoTranslate();

        @Nullable
        CharSequence convertScriptIfNeeded(@Nullable CharSequence text);

        default boolean shouldForceShowManualTranslate() {
            return false;
        }

        default boolean shouldKeepOriginalText() {
            return true;
        }

        default void onRemoteLanguagesLoaded(int currentAccount) {
        }

        default void translateTextAsync(
                int currentAccount,
                @NonNull String sourceText,
                @Nullable String targetLang,
                boolean formatBilingual,
                @NonNull TranslationResultCallback callback
        ) {
            callback.onError("not_configured");
        }
    }

    public interface BotUiHookDelegate {
        @Nullable
        CharSequence getTranslatedButtonText(
                int currentAccount,
                long dialogId,
                int messageId,
                int row,
                int col,
                @Nullable CharSequence originalText
        );

        boolean isInlineTranslateButtonEnabled();

        boolean isUiFallbackTranslateButtonEnabled();

        default void attachChatTranslateUi(
                @NonNull Activity activity,
                @NonNull Object chatActivity,
                @NonNull ViewGroup contentView,
                @Nullable View enterView
        ) {
        }

        default void onChatDestroyed(@NonNull Object chatActivity) {
        }

        default void onChatTranslateBotAction(
                @NonNull Activity activity,
                @NonNull Object chatActivity,
                boolean openMirrorSheet
        ) {
        }

        default void attachUiFallbackOverlay(@NonNull Activity activity, @NonNull ViewGroup rootContainer) {
        }

        default void onActiveFragmentChanged(int stackSize, @Nullable String topFragmentClassName) {
        }

        default void onActivityDestroyed(@NonNull Activity activity) {
        }

        default boolean handleBackPressed(@NonNull Activity activity) {
            return false;
        }
    }

    public interface HardcoreModsDelegate {
        default boolean isAntiRecallEnabled() {
            return false;
        }

        default boolean onIncomingDeleteMessages(int currentAccount, long dialogId, @Nullable ArrayList<Integer> messageIds) {
            return false;
        }

        default boolean isMessageRecalled(int currentAccount, long dialogId, long channelId, int messageId) {
            return false;
        }

        @Nullable
        default CharSequence decorateRecalledTimeString(
                int currentAccount,
                long dialogId,
                long channelId,
                int messageId,
                @Nullable CharSequence originalTime
        ) {
            return originalTime;
        }

        default boolean shouldBlockReadReceipt(int currentAccount, long dialogId) {
            return false;
        }

        default boolean shouldShowManualMarkReadAction(int currentAccount, long dialogId) {
            return false;
        }

        default void grantExplicitReadOnce(int currentAccount, long dialogId) {
        }

        default void onUserSentMessageInDialog(int currentAccount, long dialogId) {
        }

        default boolean shouldBlockTypingStatus(int currentAccount, long dialogId) {
            return false;
        }

        default boolean shouldBlockOnlineStatus(int currentAccount) {
            return false;
        }

        default boolean shouldBlockSponsoredMessages() {
            return false;
        }

        default boolean shouldForwardWithoutQuoteByDefault() {
            return false;
        }
    }

    private static final AppLifecycleDelegate NO_OP_APP_LIFECYCLE = new AppLifecycleDelegate() {
        @Override
        public void onAppCreated(@NonNull Application application) {
        }

        @Override
        public boolean isInitialized() {
            return false;
        }
    };

    private static final ThemeHookDelegate NO_OP_THEME = new ThemeHookDelegate() {
        @Override
        public boolean isGlassModeEnabled() {
            return false;
        }

        @Nullable
        @Override
        public Integer overrideThemeColor(int colorKey, int originalColor) {
            return null;
        }

        @Override
        public void attachRootWallpaper(@NonNull Activity activity, @NonNull ViewGroup rootContainer) {
        }

        @Override
        public void onDayNightChanged(boolean isDark) {
        }
    };

    private static final NavigationShellDelegate NO_OP_NAVIGATION = new NavigationShellDelegate() {
        @Override
        public boolean isCustomShellEnabled() {
            return false;
        }

        @Override
        public void attachBottomShell(@NonNull Activity activity, @NonNull ViewGroup rootContainer) {
        }

        @Override
        public void onNavigationStackChanged(int stackSize, @Nullable String topFragmentClassName) {
        }

        @Override
        public boolean shouldAllowNativeDrawer() {
            return true;
        }
    };

    private static final DialogsFilterDelegate NO_OP_DIALOGS_FILTER =
            (currentAccount, dialogId, folderId, isPinned, isChannel, isBot) -> false;

    private static final TranslationHookDelegate NO_OP_TRANSLATION = new TranslationHookDelegate() {
        @Nullable
        @Override
        public String resolveInitialLocale() {
            return null;
        }

        @Override
        public boolean isCustomTranslationEnabled() {
            return false;
        }

        @Override
        public boolean shouldUnlockAutoTranslate() {
            return false;
        }

        @Nullable
        @Override
        public CharSequence convertScriptIfNeeded(@Nullable CharSequence text) {
            return text;
        }
    };

    private static final BotUiHookDelegate NO_OP_BOT_UI = new BotUiHookDelegate() {
        @Nullable
        @Override
        public CharSequence getTranslatedButtonText(
                int currentAccount,
                long dialogId,
                int messageId,
                int row,
                int col,
                @Nullable CharSequence originalText
        ) {
            return originalText;
        }

        @Override
        public boolean isInlineTranslateButtonEnabled() {
            return false;
        }

        @Override
        public boolean isUiFallbackTranslateButtonEnabled() {
            return false;
        }
    };

    private static final HardcoreModsDelegate NO_OP_HARDCORE_MODS = new HardcoreModsDelegate() {
    };

    private static volatile AppLifecycleDelegate appLifecycle = NO_OP_APP_LIFECYCLE;
    private static volatile ThemeHookDelegate themeHook = NO_OP_THEME;
    private static volatile NavigationShellDelegate navigationShell = NO_OP_NAVIGATION;
    private static volatile DialogsFilterDelegate dialogsFilter = NO_OP_DIALOGS_FILTER;
    private static volatile TranslationHookDelegate translationHook = NO_OP_TRANSLATION;
    private static volatile BotUiHookDelegate botUiHook = NO_OP_BOT_UI;
    private static volatile HardcoreModsDelegate hardcoreMods = NO_OP_HARDCORE_MODS;

    private CustomHookBridge() {
    }

    public static void register(
            @Nullable AppLifecycleDelegate appLifecycleDelegate,
            @Nullable ThemeHookDelegate themeHookDelegate,
            @Nullable NavigationShellDelegate navigationShellDelegate,
            @Nullable DialogsFilterDelegate dialogsFilterDelegate,
            @Nullable TranslationHookDelegate translationHookDelegate,
            @Nullable BotUiHookDelegate botUiHookDelegate
    ) {
        appLifecycle = appLifecycleDelegate != null ? appLifecycleDelegate : NO_OP_APP_LIFECYCLE;
        themeHook = themeHookDelegate != null ? themeHookDelegate : NO_OP_THEME;
        navigationShell = navigationShellDelegate != null ? navigationShellDelegate : NO_OP_NAVIGATION;
        dialogsFilter = dialogsFilterDelegate != null ? dialogsFilterDelegate : NO_OP_DIALOGS_FILTER;
        translationHook = translationHookDelegate != null ? translationHookDelegate : NO_OP_TRANSLATION;
        botUiHook = botUiHookDelegate != null ? botUiHookDelegate : NO_OP_BOT_UI;
    }

    public static void setAppLifecycle(@Nullable AppLifecycleDelegate delegate) {
        appLifecycle = delegate != null ? delegate : NO_OP_APP_LIFECYCLE;
    }

    public static void setThemeHook(@Nullable ThemeHookDelegate delegate) {
        themeHook = delegate != null ? delegate : NO_OP_THEME;
    }

    public static void setNavigationShell(@Nullable NavigationShellDelegate delegate) {
        navigationShell = delegate != null ? delegate : NO_OP_NAVIGATION;
    }

    public static void setDialogsFilter(@Nullable DialogsFilterDelegate delegate) {
        dialogsFilter = delegate != null ? delegate : NO_OP_DIALOGS_FILTER;
    }

    public static void setTranslationHook(@Nullable TranslationHookDelegate delegate) {
        translationHook = delegate != null ? delegate : NO_OP_TRANSLATION;
    }

    public static void setBotUiHook(@Nullable BotUiHookDelegate delegate) {
        botUiHook = delegate != null ? delegate : NO_OP_BOT_UI;
    }

    public static void setHardcoreMods(@Nullable HardcoreModsDelegate delegate) {
        hardcoreMods = delegate != null ? delegate : NO_OP_HARDCORE_MODS;
    }

    public static void resetToNoOp() {
        register(null, null, null, null, null, null);
        hardcoreMods = NO_OP_HARDCORE_MODS;
    }

    @NonNull
    public static AppLifecycleDelegate getAppLifecycle() {
        return appLifecycle;
    }

    @NonNull
    public static ThemeHookDelegate getThemeHook() {
        return themeHook;
    }

    @NonNull
    public static NavigationShellDelegate getNavigationShell() {
        return navigationShell;
    }

    @NonNull
    public static DialogsFilterDelegate getDialogsFilter() {
        return dialogsFilter;
    }

    @NonNull
    public static TranslationHookDelegate getTranslationHook() {
        return translationHook;
    }

    @NonNull
    public static BotUiHookDelegate getBotUiHook() {
        return botUiHook;
    }

    @NonNull
    public static HardcoreModsDelegate getHardcoreMods() {
        return hardcoreMods;
    }
}
