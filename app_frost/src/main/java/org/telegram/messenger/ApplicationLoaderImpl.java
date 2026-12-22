package org.telegram.messenger;

import android.content.Context;

import com.telefrost.customui.bridge.CustomHookBootstrap;
import com.telefrost.messenger.BuildConfig;

import org.telegram.tgnet.TLRPC;
import org.telegram.utils.twidget.WidgetEngineService;

/**
 * Isolated standalone Application entrypoint for TeleFrost (清霜电报).
 * Binds :custom_ui delegates into CustomHookBridge before Telegram core startup
 * while skipping the isolated WidgetEngineService process.
 */
public class ApplicationLoaderImpl extends ApplicationLoader {

    @Override
    public void onCreate() {
        if (!WidgetEngineService.isEngineProcess()) {
            CustomHookBootstrap.install(this);
        }
        super.onCreate();
    }

    @Override
    protected String onGetApplicationId() {
        return BuildConfig.APPLICATION_ID;
    }

    @Override
    protected boolean isStandalone() {
        return true;
    }

    @Override
    protected void checkForUpdatesInternal() {
        // Disabled so official Telegram self-updates never overwrite TeleFrost.
    }

    @Override
    public boolean showUpdateAppPopup(Context context, TLRPC.TL_help_appUpdate update, int account) {
        return false;
    }
}
