package com.buddyapps.autoreply.assistant;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restores the floating character after boot or app update where Android permits. */
public class AssistantBootstrap extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String a = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)
                && !"android.intent.action.LOCKED_BOOT_COMPLETED".equals(a)) return;
        AssistantStore as = new AssistantStore(ctx);
        if (!as.enabled() || as.hidden()) return;
        AssistantActionReceiver.startIfAllowed(ctx);
    }
}
