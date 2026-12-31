package com.buddyapps.autoreply;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import com.buddyapps.autoreply.assistant.AssistantBridge;
import com.buddyapps.autoreply.data.ConversationStore;

/** Handles the "Send" / "Skip" / "Stop chat" actions on a manual-approval notification. */
public class ApprovalReceiver extends BroadcastReceiver {
    private static final String TAG = "AutoReplyApproval";
    public static final String ACTION_SEND = "com.buddyapps.autoreply.APPROVAL_SEND";
    public static final String ACTION_SKIP = "com.buddyapps.autoreply.APPROVAL_SKIP";
    public static final String ACTION_STOP = "com.buddyapps.autoreply.APPROVAL_STOP";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        int notifId = intent.getIntExtra("notifId", 0);
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && notifId != 0) nm.cancel(notifId);
        } catch (Throwable ignored) {
        }
        String app = intent.getStringExtra("app");
        String sender = intent.getStringExtra("sender");
        String incoming = intent.getStringExtra("incoming");
        String convKey = intent.getStringExtra("convKey");

        if (ACTION_STOP.equals(action)) {
            if (convKey != null && !convKey.isEmpty()) {
                ConversationStore.setStopped(context, convKey, app == null ? "App" : app, sender == null ? "" : sender, true);
                toast(context, "Is chat ke auto-reply band kar diye — dashboard se Resume kar sakte hain");
            } else {
                toast(context, "Chat identify nahi hui — dashboard se Stop karein");
            }
            return;
        }

        if (ACTION_SKIP.equals(action)) {
            AutoReplyService.recordSkipped(context, app == null ? "App" : app, sender == null ? "" : sender,
                    incoming == null ? "" : incoming, "Manually skipped", convKey);
            return;
        }
        if (!ACTION_SEND.equals(action)) return;

        if (convKey != null && ConversationStore.isStopped(context, convKey)) {
            toast(context, "Ye chat stopped hai — reply nahi bheja. Resume karke dobara try karein");
            AutoReplyService.recordSkipped(context, app == null ? "App" : app, sender == null ? "" : sender,
                    incoming == null ? "" : incoming, "Conversation stopped (approval send blocked)", convKey);
            return;
        }

        String reply = intent.getStringExtra("reply");
        String source = intent.getStringExtra("source");
        String resultKey = intent.getStringExtra("resultKey");
        if (reply == null || reply.trim().isEmpty() || resultKey == null || resultKey.isEmpty()) {
            toast(context, "Reply data missing — skip kiya");
            return;
        }
        PendingIntent replyAction = null;
        try {
            replyAction = intent.getParcelableExtra("replyAction");
        } catch (Throwable t) {
            Log.w(TAG, "replyAction extra not readable", t);
        }
        if (replyAction == null) {
            toast(context, "Reply action mila nahi — message app se manually reply karein");
            AutoReplyService.recordSkipped(context, app == null ? "App" : app, sender == null ? "" : sender,
                    incoming == null ? "" : incoming, "Approval send failed (reply action missing)", convKey);
            return;
        }
        try {
            // Remember our reply before sending so its echo notification is never auto-answered.
            if (convKey != null) ConversationStore.addEcho(context, convKey, reply);
            Bundle results = new Bundle();
            results.putCharSequence(resultKey, reply);
            Intent fillIn = new Intent();
            RemoteInput.addResultsToIntent(new RemoteInput[]{new RemoteInput.Builder(resultKey).build()}, fillIn, results);
            replyAction.send(context, 0, fillIn);
            AutoReplyService.recordSent(context, app == null ? "App" : app, sender == null ? "" : sender,
                    incoming == null ? "" : incoming, reply, source == null || source.isEmpty() ? "Approved" : source, convKey);
            AssistantBridge.onReplySent(context, app == null ? "App" : app, sender == null ? "" : sender,
                    incoming == null ? "" : incoming, reply, source == null || source.isEmpty() ? "Approved" : source);
            toast(context, "Reply bhej diya");
        } catch (Throwable t) {
            Log.w(TAG, "approved reply failed", t);
            AutoReplyService.recordSkipped(context, app == null ? "App" : app, sender == null ? "" : sender,
                    incoming == null ? "" : incoming, "Approval send failed", convKey);
            toast(context, "Reply nahi ja paya — notification purani ho gayi");
        }
    }

    private static void toast(Context ctx, String msg) {
        try {
            Toast.makeText(ctx.getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }
}
