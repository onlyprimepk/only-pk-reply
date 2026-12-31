package com.buddyapps.autoreply.assistant;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.service.notification.StatusBarNotification;

import com.buddyapps.autoreply.ApprovalReceiver;
import com.buddyapps.autoreply.MainActivity;

import java.util.Locale;

/**
 * Connects NotificationListener, MediaIntelligence and the floating character.
 * Every reaction is tied to actually accessible content; if a platform does not
 * expose a reaction API, the user gets a Copy suggestion instead of a false "sent".
 */
public final class AssistantBridge {
    public static final String CHANNEL_REACTIONS = "onlypk_ai_reactions";

    public static final class Decision {
        public MediaIntelligence.Reaction reaction;
        public String sendText = "";      // when non-empty, send this via the direct-reply RemoteInput
        public boolean skipTextReply;     // when true, do not run the normal ReplyBrain text reply
        public String note = "";
    }

    private AssistantBridge() {
    }

    /** Called for every accepted notification so the character looks toward it. */
    public static void onNotificationSeen(Context ctx, String app, String sender, String text) {
        AssistantStore as = new AssistantStore(ctx);
        if (!as.enabled()) return;
        AssistantBus.state("notification");
        AssistantBus.log("👀 " + app + (sender.isEmpty() ? "" : " · " + sender)
                + (text.isEmpty() ? "" : " · " + shortText(text, 70)));
    }

    /**
     * Analyses accessible media in an incoming notification and picks an honest reaction.
     * Returns null when the notification has no detectable media (normal text chat continues
     * through ReplyBrain unchanged).
     */
    public static Decision onIncoming(Context ctx, StatusBarNotification sbn, String pkg, String app,
                                      String sender, String text, String convKey, boolean canSendDirectReply) {
        AssistantStore as = new AssistantStore(ctx);
        if (!as.enabled() || !as.mediaEnabled()) return null;

        Notification n = sbn.getNotification();
        MediaIntelligence.MediaInfo info = MediaIntelligence.inspect(ctx, n, n.extras, text, sender);
        if (!info.mediaDetected && "text".equals(info.kind)) return null;

        // Respect per-type analysis switches before any AI / image work.
        boolean isVideo = "video".equals(info.kind) || "reel".equals(info.kind) || "gif".equals(info.kind);
        boolean isAudio = "voice".equals(info.kind) || "audio".equals(info.kind);
        if ((isVideo && !as.videoAnalysis()) || (isAudio && !as.audioAnalysis())) {
            info.base64Image = "";
            info.accessibleContent = false;
            info.detail = "Analysis disabled in Assistant Settings";
        }

        Decision d = new Decision();
        MediaIntelligence.Reaction r;
        if (as.emojiReactions()) {
            r = MediaIntelligence.analyze(ctx, info, sender, app);
        } else {
            r = new MediaIntelligence.Reaction();
            r.mediaKind = info.kind;
            r.source = "Off";
            r.caption = info.caption;
            r.expression = "notification";
            r.emoji = "👀";
            r.accessibleContent = info.accessibleContent;
        }
        d.reaction = r;

        String detail = app + " · " + r.mediaKind + " · " + r.source
                + (r.caption.isEmpty() ? "" : " · " + shortText(r.caption, 80));
        as.setReaction(r.expression, r.emoji, detail);
        AssistantBus.reaction(r.expression, r.emoji, detail);
        AssistantBus.state(r.expression);
        AssistantBus.log(r.emoji + " " + app + " · " + r.source + " · " + info.detail);

        // Auto-send an emoji/short reaction only through a genuine direct-reply RemoteInput.
        if (as.emojiReactions() && as.autoTextReplies() && canSendDirectReply) {
            String candidate = "";
            if (as.emojiReplies()) {
                candidate = r.emoji.trim();
                if (!r.reply.trim().isEmpty() && r.reply.trim().length() <= 70) {
                    candidate = (candidate + " " + r.reply.trim()).trim();
                }
            } else if (!r.reply.trim().isEmpty()) {
                candidate = r.reply.trim();
            }
            if (!candidate.isEmpty()) {
                d.sendText = candidate.length() > 90 ? candidate.substring(0, 90) : candidate;
                d.note = "Emoji/short reaction sent via direct-reply action (" + r.source + ")";
            }
        }

        if (!as.autoTextReplies()) d.skipTextReply = true;

        // Honest alternative when the app exposes no reaction button / direct reply.
        if (as.reactionNotify() && d.sendText.isEmpty() && as.emojiReactions()) {
            postSuggestion(ctx, app, sender, r);
        }
        return d;
    }

    /** Maps real reply/emotion text to a character expression + emoji. */
    public static String[] emotionFor(String text) {
        String x = text == null ? "" : text.toLowerCase(Locale.ROOT);
        if (x.contains("❤️") || x.contains("love") || x.contains("🥰") || x.contains("pyaar") || x.contains("love you")) {
            return new String[]{"love", "🥰❤️"};
        }
        if (x.contains("😂") || x.contains("haha") || x.contains("lol") || x.contains("funny") || x.contains("🤣")) {
            return new String[]{"funny", "😂"};
        }
        if (x.contains("sorry") || x.contains("sad") || x.contains("🥺") || x.contains("😢")) {
            return new String[]{"sad", "🥺❤️"};
        }
        if (x.contains("🔥") || x.contains("amazing") || x.contains("incredible") || x.contains("congrat") || x.contains("🤩")) {
            return new String[]{"excited", "🤩🔥"};
        }
        if (x.contains("wow") || x.contains("😲") || x.contains("really?")) {
            return new String[]{"surprised", "😲"};
        }
        if (x.contains("?") && x.contains("think")) {
            return new String[]{"thinking", "🤔"};
        }
        return new String[]{"happy", "😊"};
    }

    /** Maps the AI's actual reply/emotion to a character expression after a reply is sent. */
    public static void onReplySent(Context ctx, String app, String sender, String incoming, String reply, String source) {
        AssistantStore as = new AssistantStore(ctx);
        if (!as.enabled()) return;
        String[] em = as.emotionDetection() ? emotionFor(incoming + " " + reply) : new String[]{"happy", "😊"};
        String expr = em[0], emoji = em[1];
        if ("Template".equals(source)) {
            expr = "idle"; emoji = "😊";
        }
        as.setReaction(expr, emoji, app + " · reply (" + source + ")");
        AssistantBus.reaction(expr, emoji, app + " · " + shortText(reply, 80));
        AssistantBus.state(expr);
    }

    private static void postSuggestion(Context ctx, String app, String sender, MediaIntelligence.Reaction r) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null || !nm.areNotificationsEnabled()) return;
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL_REACTIONS) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL_REACTIONS, "AI reaction suggestions",
                        NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("Emoji suggested from accessible notification context");
                nm.createNotificationChannel(ch);
            }
            int id = (int) (System.currentTimeMillis() % 100000000L);
            Intent copy = new Intent(ctx, AssistantActionReceiver.class);
            copy.setAction(AssistantActionReceiver.ACTION_COPY_EMOJI);
            copy.putExtra("emoji", r.emoji);
            PendingIntent pi = PendingIntent.getBroadcast(ctx, id, copy,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Intent open = new Intent(ctx, MainActivity.class);
            PendingIntent oi = PendingIntent.getActivity(ctx, id + 1, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            String body = "Suggested for " + app + (sender.isEmpty() ? "" : " · " + sender)
                    + ": " + r.emoji + " (" + r.source + "). This app does not expose a reaction button, so nothing was sent.";
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(ctx, CHANNEL_REACTIONS)
                    : new Notification.Builder(ctx);
            b.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("OnlyPK AI reaction suggestion")
                    .setContentText(body)
                    .setStyle(new Notification.BigTextStyle().bigText(body))
                    .setAutoCancel(true)
                    .setContentIntent(oi)
                    .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_share, "Copy emoji", pi).build());
            nm.notify(80000 + (id % 1000), b.build());
        } catch (Throwable ignored) {
        }
    }

    private static String shortText(String s, int max) {
        if (s == null) return "";
        String t = s.replace('\n', ' ').trim();
        return t.length() > max ? t.substring(0, max) + "…" : t;
    }
}
