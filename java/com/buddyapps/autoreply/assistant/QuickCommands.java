package com.buddyapps.autoreply.assistant;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.BatteryManager;
import android.provider.AlarmClock;
import android.text.TextUtils;

import com.buddyapps.autoreply.AutoReplyService;
import com.buddyapps.autoreply.Ui;
import com.buddyapps.autoreply.ai.AiStore;
import com.buddyapps.autoreply.data.ConversationStore;

import java.util.Locale;

/** Real, executable voice/text quick commands — no simulated actions. */
public final class QuickCommands {
    public static final class Result {
        public boolean handled;
        public String message = "";
        public boolean speak = true;
    }

    private static final String[][] APPS = {
            {"whatsapp", "com.whatsapp"},
            {"whatsapp business", "com.whatsapp.w4b"},
            {"telegram", "org.telegram.messenger"},
            {"instagram", "com.instagram.android"},
            {"messenger", "com.facebook.orca"},
            {"facebook", "com.facebook.katana"},
            {"tiktok", "com.zhiliaoapp.musically"},
            {"camera", "com.sec.android.app.camera"},
            {"settings", "com.android.settings"},
            {"chrome", "com.android.chrome"},
            {"gallery", "com.sec.android.gallery3d"},
            {"clock", "com.sec.android.app.clockpackage"},
            {"maps", "com.google.android.apps.maps"},
            {"youtube", "com.google.android.youtube"},
            {"messages", "com.google.android.apps.messaging"},
            {"samsung messages", "com.samsung.android.messaging"},
            {"phone", "com.google.android.dialer"}
    };

    private QuickCommands() {
    }

    public static Result run(Context ctx, String input) {
        Result r = new Result();
        String s = input == null ? "" : input.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return r;

        if (s.startsWith("open ") || s.startsWith("launch ") || s.startsWith("view ") || s.startsWith("show ")
                || s.contains("kholo") || s.contains("khol do") || s.contains("dikhao") || s.contains("dikha do")) {
            String target = s.replaceFirst("^(open|launch|view|show)\\s+", "")
                    .replace(" kholo", "").replace(" khol do", "").replace(" dikhao", "")
                    .replace(" dikha do", "").replace(" app", "").trim();
            for (String[] pair : APPS) {
                if (target.equals(pair[0]) || target.contains(pair[0])) {
                    Intent i = ctx.getPackageManager().getLaunchIntentForPackage(pair[1]);
                    if (i != null) {
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        try {
                            ctx.startActivity(i);
                            r.handled = true;
                            r.message = pair[0] + " khol raha hoon.";
                            return r;
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            r.handled = true;
            r.message = "Ye app install nahi hai ya launch nahi ho payi: " + target;
            return r;
        }

        java.util.regex.Matcher callM = java.util.regex.Pattern
                .compile("(?:call|dial)\\s+([+0-9][0-9\\s-]{2,})").matcher(s);
        if (callM.find()) {
            String number = callM.group(1).replaceAll("[\\s-]", "");
            try {
                Intent dial = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)));
                dial.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(dial);
                r.handled = true;
                r.message = "Dialer me " + number + " ready kar diya hai. Call button aap khud dabayenge.";
                return r;
            } catch (Throwable t) {
                r.handled = true;
                r.message = "Dialer open nahi ho paya.";
                return r;
            }
        }

        if ((s.contains("wifi") || s.contains("wi-fi")) && (s.contains("setting") || s.contains("open") || s.contains("khol"))) {
            return openSettings(ctx, r, android.provider.Settings.ACTION_WIFI_SETTINGS, "Wi-Fi settings");
        }
        if (s.contains("bluetooth") && (s.contains("setting") || s.contains("open") || s.contains("khol"))) {
            return openSettings(ctx, r, android.provider.Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth settings");
        }

        if (s.contains("auto reply") && (s.contains("on") || s.contains("off") || s.contains("toggle") || s.contains("band") || s.contains("chalu"))) {
            AiStore appStore = new AiStore(ctx);
            for (int i = 0; i < com.buddyapps.autoreply.ReplyEngine.APP_KEYS.length; i++) {
                String key = com.buddyapps.autoreply.ReplyEngine.APP_KEYS[i];
                String label = com.buddyapps.autoreply.ReplyEngine.APP_LABELS[i].toLowerCase(Locale.ROOT);
                if (!s.contains(label) && !s.contains(key)) continue;
                boolean cur = appStore.appEnabled(key);
                boolean next = s.contains("off") || s.contains("band") ? false
                        : (s.contains("on") || s.contains("chalu") ? true : !cur);
                appStore.setAppEnabled(key, next);
                r.handled = true;
                r.message = label + " par auto reply ab " + (next ? "ON" : "OFF") + " hai.";
                return r;
            }
            SharedPreferences prefs = ctx.getSharedPreferences(AutoReplyService.PREFS, Context.MODE_PRIVATE);
            boolean cur = prefs.getBoolean(AutoReplyService.KEY_ENABLED, true);
            boolean next = s.contains("off") || s.contains("band") ? false : (s.contains("on") || s.contains("chalu") ? true : !cur);
            prefs.edit().putBoolean(AutoReplyService.KEY_ENABLED, next).apply();
            r.handled = true;
            r.message = "Auto reply ab " + (next ? "ON" : "OFF") + " hai.";
            return r;
        }

        if (s.contains("bubble") || s.contains("character") || s.contains("avatar")) {
            AssistantStore as = new AssistantStore(ctx);
            if (s.contains("hide") || s.contains("chhupa") || s.contains("chupao")) {
                as.setHidden(true);
                AssistantOverlayService.refresh(ctx);
                r.handled = true;
                r.message = "Floating character hidden. Restore ke liye notification ya dashboard use karein.";
                return r;
            }
            if (s.contains("show") || s.contains("restore") || s.contains("wapas") || s.contains("lao")) {
                as.setHidden(false);
                as.setMinimized(false);
                as.setEnabled(true);
                AssistantActionReceiver.startIfAllowed(ctx);
                AssistantOverlayService.refresh(ctx);
                r.handled = true;
                r.message = "Floating character wapas aa gaya.";
                return r;
            }
            if (s.contains("minimize") || s.contains("chhota")) {
                as.setMinimized(true);
                AssistantOverlayService.refresh(ctx);
                r.handled = true;
                r.message = "Bubble minimize ho gaya.";
                return r;
            }
        }

        if (s.contains("timer") || s.contains("alarm")) {
            int n = 0;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(s);
            if (m.find()) {
                try {
                    n = Integer.parseInt(m.group(1));
                } catch (Throwable ignored) {
                }
            }
            if (n > 0) {
                int secs = s.contains("hour") || s.contains("ghanta") ? n * 3600
                        : (s.contains("minute") || s.contains("min") || s.contains("mint") ? n * 60 : n);
                Intent i = new Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH, (long) secs)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, "OnlyPK Assistant timer")
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    ctx.startActivity(i);
                    r.handled = true;
                    r.message = secs + " seconds ka timer set karne ke liye Clock khol raha hoon.";
                    return r;
                } catch (Throwable ignored) {
                }
            }
        }

        if (s.contains("battery") || s.contains("charge") || s.contains("batteri")) {
            Intent stuck = ctx.registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int level = stuck == null ? -1 : stuck.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            boolean charging = stuck != null && stuck.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_CHARGING;
            r.handled = true;
            r.message = level >= 0 ? ("Battery " + level + " percent" + (charging ? ", charge ho raha hai." : "."))
                    : "Battery level abhi read nahi ho paya.";
            return r;
        }

        if (s.contains("status") || s.contains("which model") || s.contains("provider") || s.contains("kaun sa model")) {
            AiStore st = new AiStore(ctx);
            r.handled = true;
            r.message = "AI: " + st.effectiveAiLabel() + ". Notification access: "
                    + (Ui.isNotificationAccessEnabled(ctx) ? "ON" : "OFF") + ". Floating overlay: "
                    + (AssistantActionReceiver.canOverlay(ctx) ? "allowed" : "permission needed") + ".";
            return r;
        }

        if (s.contains("last reply") || s.contains("pichhla jawab") || s.contains("last message")) {
            SharedPreferences prefs = ctx.getSharedPreferences(AutoReplyService.PREFS, Context.MODE_PRIVATE);
            String last = prefs.getString(AutoReplyService.KEY_LAST_REPLY, "");
            r.handled = true;
            r.message = last.isEmpty() ? "Abhi tak koi auto-reply nahi gaya." : ("Pichhla reply: " + last);
            return r;
        }

        if (s.contains("clear chat") || s.contains("clear history") || s.contains("chat delete")) {
            ConversationStore.clearHistory(ctx, "assistant_main");
            r.handled = true;
            r.message = "Assistant chat history clear ho gayi.";
            return r;
        }

        if (s.equals("stop") || s.equals("band karo") || s.equals("cancel") || s.contains("stop speaking")) {
            AssistantVoice.get(ctx).stopSpeaking();
            AssistantVoice.get(ctx).stopListening();
            r.handled = true;
            r.message = "Ruk gaya.";
            return r;
        }

        if ((s.contains("call") || s.contains("phone"))
                && (s.contains("answer") || s.contains("pick up") || s.contains("uthao") || s.contains("utha")
                    || s.contains("receive") || s.contains("record") || s.contains("attend"))) {
            r.handled = true;
            r.message = "Main third-party apps ki calls secretly utha ya record nahi sakta. Android call control sirf default Phone app aur aapki approved action ke saath possible hai — bina aapki bataye koi call recording nahi.";
            return r;
        }

        if (s.contains("help") || s.contains("commands") || s.contains("kya kar sakte")) {
            r.handled = true;
            r.speak = false;
            r.message = "Commands: 'open WhatsApp', 'auto reply on/off', 'WhatsApp auto reply off', 'hide/show bubble', "
                    + "'set timer 5 minutes', 'battery', 'status', 'last reply', 'clear chat', 'stop'.";
            return r;
        }
        return r;
    }

    private static Result openSettings(Context ctx, Result r, String action, String label) {
        try {
            Intent i = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            r.handled = true;
            r.message = label + " khol raha hoon.";
        } catch (Throwable t) {
            r.handled = true;
            r.message = label + " is phone par open nahi ho sakti.";
        }
        return r;
    }
}
