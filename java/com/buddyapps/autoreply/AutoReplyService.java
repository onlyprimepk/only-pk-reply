package com.buddyapps.autoreply;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.util.Log;

import com.buddyapps.autoreply.ai.AiStore;
import com.buddyapps.autoreply.assistant.AssistantActionReceiver;
import com.buddyapps.autoreply.assistant.AssistantBridge;
import com.buddyapps.autoreply.assistant.AssistantOverlayService;
import com.buddyapps.autoreply.assistant.AssistantStore;
import com.buddyapps.autoreply.data.ContactRules;
import com.buddyapps.autoreply.data.ConversationStore;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Listens for notifications from supported messaging apps and answers them
 * through the notification's own direct reply action (RemoteInput).
 *
 * Pipeline: app filter + per-app switch -> global ON -> group filter -> only messages
 * with a direct-reply action -> own-echo guard -> duplicate guard (per chat, new text
 * always passes) -> delay (state re-checked afterwards) -> ReplyBrain (app switch,
 * safety, stopped chat, contact rules, language, memory, AI primary+fallback or template,
 * no-repeat) -> send directly (automatic) or post approval (manual) -> save memory/log.
 *
 * All notifications are handled one at a time on a single worker thread, so replies
 * leave in the exact order the incoming messages arrived. Nothing is ever sent unless
 * a fresh incoming notification triggered this run.
 */
public class AutoReplyService extends NotificationListenerService {
    private static final String TAG = "AutoReply";
    public static final String PREFS = "auto_reply_prefs";
    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_SKIP_GROUPS = "skip_groups";
    public static final String KEY_SENT = "sent";
    public static final String KEY_SKIPPED = "skipped";
    public static final String KEY_LAST = "last";
    public static final String KEY_LAST_REPLY = "last_reply";
    public static final String CHANNEL_APPROVALS = "onlypk_approvals";

    /** Same text arriving again within this window is treated as a notification redelivery. */
    private static final long SAME_TEXT_WINDOW_MS = 30_000L;

    private ExecutorService worker;

    private static final class ReplyTarget {
        final Notification.Action action;
        final RemoteInput input;

        ReplyTarget(Notification.Action action, RemoteInput input) {
            this.action = action;
            this.input = input;
        }
    }

    /** The one latest incoming message extracted from a notification. */
    private static final class Incoming {
        String sender = "";
        String text = "";
        String sig = "";
        boolean own = false;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        worker = Executors.newSingleThreadExecutor();
        // Floating AI character rides along with the notification listener (permission-gated).
        if (new AssistantStore(this).enabled() && AssistantActionReceiver.canOverlay(this)) {
            AssistantActionReceiver.startIfAllowed(this);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (worker != null) worker.shutdownNow();
    }

    @Override
    public void onNotificationPosted(final StatusBarNotification sbn) {
        try {
            if (sbn == null || sbn.getNotification() == null) return;
            final String pkg = sbn.getPackageName();
            if (!ReplyEngine.isTargetPackage(pkg)) return;
            final SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (!prefs.getBoolean(KEY_ENABLED, true)) return;
            if (!new AiStore(this).appEnabled(ReplyEngine.appKey(pkg))) return;
            final Notification n = sbn.getNotification();
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
            if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;
            if (sbn.isOngoing()) return;
            if (worker == null) worker = Executors.newSingleThreadExecutor();
            worker.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        handle(sbn);
                    } catch (Throwable t) {
                        Log.w(TAG, "handle failed", t);
                    }
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "onNotificationPosted failed", t);
        }
    }

    private void handle(StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        final SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_ENABLED, true)) return;
        AiStore store = new AiStore(this);
        if (!store.appEnabled(ReplyEngine.appKey(pkg))) return;

        Notification n = sbn.getNotification();
        Bundle extras = n.extras;
        if (extras == null) return;

        String app = ReplyEngine.appLabel(pkg);
        boolean isGroup = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false);
        String title = str(extras.getCharSequence(Notification.EXTRA_TITLE));
        String convTitle = str(extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
        String chatName = !title.isEmpty() ? title : convTitle;

        if (isGroup && prefs.getBoolean(KEY_SKIP_GROUPS, false)) {
            recordSkipped(this, app, chatName, "", "Group chat skipped");
            return;
        }

        // Only notifications that actually carry a direct-reply RemoteInput can be answered.
        // Comments, likes, live alerts, promos etc. are ignored silently so stats/log stay clean.
        ReplyTarget target = findReplyTarget(n);
        if (target == null) return;

        Incoming in = extractIncoming(n, extras, isGroup, title, convTitle);
        if (in.text.isEmpty() && in.sender.isEmpty()) {
            recordSkipped(this, app, chatName, "", "Empty notification");
            return;
        }
        if (chatName.isEmpty()) chatName = in.sender;
        // Stable per-chat key: app + chat name (survives notification updates / dismiss + repost).
        String convKey = chatName.isEmpty()
                ? ConversationStore.convKey(pkg, "key::" + sbn.getKey())
                : ConversationStore.convKey(pkg, chatName);

        // 1) Own outgoing message echo (e.g. notification updated after our RemoteInput send) — ignore.
        if (in.own || ConversationStore.isEcho(this, convKey, in.text)) return;

        // 2) Duplicate guard: same message reposted, or same text redelivered within 30s.
        //    A genuinely new message always passes, so continuous two-way chat works.
        if (ConversationStore.isDuplicateAndMark(this, convKey, in.sig, in.text, SAME_TEXT_WINDOW_MS)) {
            Log.i(TAG, "duplicate ignored on " + app);
            return;
        }

        ConversationStore.recordConversation(this, convKey, app, chatName.isEmpty() ? in.sender : chatName);
        AssistantBridge.onNotificationSeen(this, app, in.sender, in.text);

        int delaySec = Math.min(20, store.replyDelaySec());
        if (delaySec > 0) {
            try {
                Thread.sleep(delaySec * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        // State may have changed while waiting (user turned global / app switch off).
        if (!prefs.getBoolean(KEY_ENABLED, true)) return;
        store = new AiStore(this);
        if (!store.appEnabled(ReplyEngine.appKey(pkg))) return;

        // Media / emoji intelligence: only analyses what Android exposes in this notification.
        // Never send media to AI or auto-react for sensitive messages, stopped chats, or blocked senders.
        boolean blockedOrSensitive = ConversationStore.isStopped(this, convKey)
                || ReplyEngine.isSensitive(in.text)
                || ContactRules.isBlocked(this, in.sender, chatName)
                || (store.onlyAllowed() && !ContactRules.isAllowed(this, in.sender, chatName));
        AssistantBridge.Decision media = blockedOrSensitive ? null
                : AssistantBridge.onIncoming(this, sbn, pkg, app, in.sender, in.text, convKey, true);
        ReplyBrain.Result r = ReplyBrain.decide(this, pkg, in.sender, in.text, convKey, chatName);
        boolean mediaOnlyReply = false;
        String outText = r.reply == null ? "" : r.reply.trim();
        String outSource = r.source;

        if (media != null && media.sendText != null && !media.sendText.isEmpty()) {
            if (ReplyBrain.ACTION_SEND.equals(r.action) && !r.reply.trim().isEmpty()) {
                outText = media.sendText;
                outSource = "AI reaction · " + media.reaction.source;
                r.action = ReplyBrain.ACTION_SEND;
                r.reply = outText;
                r.source = outSource;
            } else if (!blockedOrSensitive && !store.manualApproval()
                    && !ConversationStore.isStopped(this, convKey)
                    && prefs.getBoolean(KEY_ENABLED, true) && store.appEnabled(ReplyEngine.appKey(pkg))) {
                // A photo/reel/voice notification often has no typed text for ReplyBrain;
                // a genuine RemoteInput direct reply still allows an honest emoji reaction.
                mediaOnlyReply = true;
                outText = media.sendText;
                outSource = "AI reaction · " + media.reaction.source;
                r.action = ReplyBrain.ACTION_SEND;
                r.reply = outText;
                r.source = outSource;
            }
        }

        if (!ReplyBrain.ACTION_SEND.equals(r.action) || outText.isEmpty()) {
            recordSkipped(this, app, in.sender, in.text, r.reason == null || r.reason.isEmpty() ? "Skipped" : r.reason, convKey);
            return;
        }

        if (store.manualApproval()) {
            if (ConversationStore.isStopped(this, convKey)) {
                recordSkipped(this, app, in.sender, in.text, "Conversation stopped hai (dashboard me Resume dabayein)", convKey);
                return;
            }
            boolean posted = postApproval(sbn, pkg, app, in.sender, in.text, r, target, convKey);
            if (posted) {
                ConversationStore.addLog(this, app, in.sender, in.text, r.reply, r.source, "Approval pending", convKey);
            } else {
                recordSkipped(this, app, in.sender, in.text, "Approval notification post nahi ho payi (Notifications allowed hain?)", convKey);
            }
            return;
        }

        // Final state check right before sending (stop / global off / app off during AI call).
        if (ConversationStore.isStopped(this, convKey)) {
            recordSkipped(this, app, in.sender, in.text, "Conversation stopped hai (dashboard me Resume dabayein)", convKey);
            return;
        }
        if (!prefs.getBoolean(KEY_ENABLED, true) || !store.appEnabled(ReplyEngine.appKey(pkg))) return;

        // Remember our reply BEFORE sending so its echo notification is never answered.
        ConversationStore.addEcho(this, convKey, outText);
        if (!sendReply(target, outText)) {
            recordSkipped(this, app, in.sender, in.text, "Reply action failed / cancelled", convKey);
            return;
        }
        recordSent(this, app, in.sender, in.text, outText, outSource, convKey);
        AssistantBridge.onReplySent(this, app, in.sender, in.text, outText, mediaOnlyReply ? "Reaction" : outSource);
        Log.i(TAG, "replied on " + app + " via " + outSource);
    }

    /** Adds sent counters, last-reply preview, conversation memory and activity log entry. */
    public static void recordSent(Context ctx, String app, String sender, String incoming, String reply, String source, String convKey) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now));
        String lastLine = app + " · " + source + " · " + time;
        prefs.edit()
                .putInt(KEY_SENT, prefs.getInt(KEY_SENT, 0) + 1)
                .putString(KEY_LAST, lastLine)
                .putString(KEY_LAST_REPLY, reply)
                .apply();
        if (convKey != null) {
            ConversationStore.append(ctx, convKey, "u", incoming);
            ConversationStore.append(ctx, convKey, "a", reply);
            ConversationStore.recordConversation(ctx, convKey, app, sender);
        }
        ConversationStore.addLog(ctx, app, sender, incoming, reply, source, "Sent", convKey);
    }

    /** Increments skipped counter and writes the activity log. */
    public static void recordSkipped(Context ctx, String app, String sender, String incoming, String reason) {
        recordSkipped(ctx, app, sender, incoming, reason, null);
    }

    public static void recordSkipped(Context ctx, String app, String sender, String incoming, String reason, String convKey) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit().putInt(KEY_SKIPPED, prefs.getInt(KEY_SKIPPED, 0) + 1).apply();
        if (convKey != null && !convKey.contains("::sim::")) ConversationStore.recordConversation(ctx, convKey, app, sender);
        ConversationStore.addLog(ctx, app, sender, incoming, "", "Skipped", reason, convKey);
    }

    private static String str(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    private static boolean isOwnName(String name) {
        if (name == null) return false;
        String n = name.trim().toLowerCase(Locale.ROOT);
        return n.equals("you") || n.equals("me") || n.equals("aap") || n.equals("आप") || n.equals("तुम");
    }

    /**
     * Extracts only the latest incoming message (plus sender and a stable signature
     * when the notification carries a message timestamp). Older lines in a stacked
     * notification are never passed off as a new message.
     */
    private Incoming extractIncoming(Notification n, Bundle extras, boolean isGroup, String title, String convTitle) {
        Incoming in = new Incoming();
        String convName = !title.isEmpty() ? title : convTitle;

        // 1) MessagingStyle messages (Notification.EXTRA_MESSAGES): exact latest message,
        //    its sender and timestamp.
        try {
            Parcelable[] raw = extras.getParcelableArray(Notification.EXTRA_MESSAGES);
            List<Notification.MessagingStyle.Message> list = Notification.MessagingStyle.Message.getMessagesFromBundleArray(raw);
            if (list != null) {
                for (int i = list.size() - 1; i >= 0; i--) {
                    Notification.MessagingStyle.Message m = list.get(i);
                    if (m == null) continue;
                    String txt = str(m.getText());
                    if (txt.isEmpty()) continue;
                    String senderName = "";
                    try {
                        if (Build.VERSION.SDK_INT >= 28 && m.getSenderPerson() != null) {
                            senderName = str(m.getSenderPerson().getName());
                        }
                    } catch (Throwable ignored) {
                    }
                    if (senderName.isEmpty()) {
                        try {
                            senderName = str(m.getSender());
                        } catch (Throwable ignored) {
                        }
                    }
                    in.own = isOwnName(senderName);
                    in.text = txt;
                    if (isGroup && !senderName.isEmpty() && !in.own) in.sender = senderName;
                    else in.sender = convName.isEmpty() ? senderName : convName;
                    long ts = m.getTimestamp();
                    if (ts > 0) in.sig = "m:" + ts + ":" + Integer.toHexString(txt.hashCode());
                    return in;
                }
            }
        } catch (Throwable ignored) {
        }

        // 2) EXTRA_TEXT_LINES fallback: use only the last non-empty line.
        CharSequence[] lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lines != null) {
            for (int i = lines.length - 1; i >= 0; i--) {
                String line = str(lines[i]);
                if (line.isEmpty()) continue;
                String senderName = "";
                int idx = line.indexOf(": ");
                if (idx > 0 && idx <= 40) {
                    String pre = line.substring(0, idx).trim();
                    String rest = line.substring(idx + 2).trim();
                    if (isOwnName(pre)) {
                        in.own = true;
                        line = rest;
                    } else if (isGroup) {
                        senderName = pre;
                        line = rest;
                    } else if (convName.isEmpty() || pre.equalsIgnoreCase(convName)) {
                        senderName = pre;
                        line = rest;
                    }
                }
                if (line.isEmpty()) continue;
                in.text = line;
                in.sender = isGroup && !senderName.isEmpty() ? senderName : (convName.isEmpty() ? senderName : convName);
                return in;
            }
        }

        // 3) Plain EXTRA_TEXT / BIG_TEXT / SUMMARY_TEXT fallback.
        String text = str(extras.getCharSequence(Notification.EXTRA_TEXT));
        if (text.isEmpty()) text = str(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (text.isEmpty()) text = str(extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT));
        in.text = text;
        in.sender = convName;
        return in;
    }

    private static ReplyTarget findReplyTarget(Notification n) {
        if (n.actions == null) return null;
        for (Notification.Action action : n.actions) {
            if (action == null || action.actionIntent == null) continue;
            RemoteInput[] inputs = action.getRemoteInputs();
            if (inputs == null) continue;
            for (RemoteInput input : inputs) {
                if (input == null) continue;
                if (input.isDataOnly()) continue;
                if (TextUtils.isEmpty(input.getResultKey())) continue;
                return new ReplyTarget(action, input);
            }
        }
        return null;
    }

    private boolean sendReply(ReplyTarget target, String reply) {
        try {
            Bundle results = new Bundle();
            results.putCharSequence(target.input.getResultKey(), reply);
            Intent intent = new Intent();
            RemoteInput.addResultsToIntent(new RemoteInput[]{target.input}, intent, results);
            target.action.actionIntent.send(this, 0, intent);
            return true;
        } catch (PendingIntent.CanceledException e) {
            Log.w(TAG, "reply action cancelled", e);
            return false;
        } catch (Throwable t) {
            Log.w(TAG, "reply send failed", t);
            return false;
        }
    }

    // ---------------------------------------------------------------- manual approval
    private boolean postApproval(StatusBarNotification sbn, String pkg, String app, String sender, String text,
                                 ReplyBrain.Result r, ReplyTarget target, String convKey) {
        try {
            int id = (int) (System.currentTimeMillis() % 100000000L) + 1000;
            ensureApprovalChannel();

            Intent sendIntent = new Intent(this, ApprovalReceiver.class);
            sendIntent.setAction(ApprovalReceiver.ACTION_SEND);
            sendIntent.putExtra("reply", r.reply);
            sendIntent.putExtra("app", app);
            sendIntent.putExtra("sender", sender);
            sendIntent.putExtra("incoming", text);
            sendIntent.putExtra("convKey", convKey);
            sendIntent.putExtra("source", r.source);
            sendIntent.putExtra("resultKey", target.input.getResultKey());
            sendIntent.putExtra("replyAction", target.action.actionIntent);
            sendIntent.putExtra("notifId", id);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            PendingIntent sendPi = PendingIntent.getBroadcast(this, id, sendIntent, flags);

            Intent skipIntent = new Intent(this, ApprovalReceiver.class);
            skipIntent.setAction(ApprovalReceiver.ACTION_SKIP);
            skipIntent.putExtra("app", app);
            skipIntent.putExtra("sender", sender);
            skipIntent.putExtra("incoming", text);
            skipIntent.putExtra("convKey", convKey);
            skipIntent.putExtra("notifId", id);
            PendingIntent skipPi = PendingIntent.getBroadcast(this, id + 1, skipIntent, flags);

            Intent stopIntent = new Intent(this, ApprovalReceiver.class);
            stopIntent.setAction(ApprovalReceiver.ACTION_STOP);
            stopIntent.putExtra("app", app);
            stopIntent.putExtra("sender", sender);
            stopIntent.putExtra("convKey", convKey);
            stopIntent.putExtra("notifId", id);
            PendingIntent stopPi = PendingIntent.getBroadcast(this, id + 2, stopIntent, flags);

            String title = "Approve reply · " + app + (sender.isEmpty() ? "" : " · " + sender);
            String incoming = text.isEmpty() ? "(no text)" : text;
            String big = "Aaya message:\n" + incoming + "\n\n" + r.source + " reply:\n" + r.reply
                    + "\n\nTip: 'Stop chat' is chat ke aage ke saare auto-replies band kar dega.";

            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, CHANNEL_APPROVALS)
                    : new Notification.Builder(this);
            b.setSmallIcon(android.R.drawable.ic_dialog_email)
                    .setContentTitle(title)
                    .setContentText(incoming + "  →  " + r.reply)
                    .setStyle(new Notification.BigTextStyle().bigText(big))
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_send, "Send", sendPi).build())
                    .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Skip", skipPi).build())
                    .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause, "Stop chat", stopPi).build());
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null || !nm.areNotificationsEnabled()) return false;
            nm.notify(id, b.build());
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "approval notification failed", t);
            return false;
        }
    }

    private void ensureApprovalChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel(CHANNEL_APPROVALS) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_APPROVALS, "Reply approvals", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Manual approval notifications for AI auto-replies");
        nm.createNotificationChannel(ch);
    }
}
