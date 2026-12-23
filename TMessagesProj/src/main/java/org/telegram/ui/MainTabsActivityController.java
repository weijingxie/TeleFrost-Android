package org.telegram.ui;

public interface MainTabsActivityController {
    void setTabsVisible(boolean visible);
    // [CUSTOM_HOOK: account_switcher]
    void openAccountSelector(android.view.View anchor);
    // [/CUSTOM_HOOK]
}
