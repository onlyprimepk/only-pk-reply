package com.buddyapps.autoreply.assistant;

import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

/** Handles notification actions for the floating assistant and honest reaction suggestions. */
public class AssistantActionReceiver extends BroadcastReceiver {
    public static final String ACTION_HIDE = "com.buddyapps.autoreply.assistant.HIDE";
    public static final String ACTION_RESTORE = "com.buddyapps.autoreply.assistant.RESTORE";
    public static final String ACTION_STOP = "com.buddyapps.autoreply.assistant.STOP";
    public static final String ACTION_COPY_EMOJI = "com.buddyapps.autoreply.assistant.COPY_EMOJI";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String a = intent.getAction();
        AssistantStore as = new AssistantStore(ctx);
        if (ACTION_COPY_EMOJI.equals(a)) {
            String em = intent.getStringExtra("emoji");
            if (em != null && !em.isEmpty()) {
                try {
                    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("OnlyPK reaction", em));
                    Toast.makeText(ctx, "Emoji copy ho gaya: " + em, Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {
                }
            }
            return;
        }
        if (ACTION_STOP.equals(a)) {
            as.setEnabled(false);
            as.setHidden(true);
            AssistantOverlayService.stop(ctx);
            return;
        }
        if (ACTION_HIDE.equals(a)) {
            as.setHidden(true);
            AssistantOverlayService.refresh(ctx);
            return;
        }
        if (ACTION_RESTORE.equals(a)) {
            as.setHidden(false);
            as.setMinimized(false);
            AssistantOverlayService.refresh(ctx);
        }
    }

    /** Starts or refreshes the overlay service only if Android overlay permission is granted. */
    public static void startIfAllowed(Context ctx) {
        if (!canOverlay(ctx)) return;
        Intent i = new Intent(ctx, AssistantOverlayService.class);
        i.setAction(AssistantOverlayService.ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
        else ctx.startService(i);
    }

    public static boolean canOverlay(Context ctx) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx);
    }
}
