package com.buddyapps.autoreply.assistant;

import android.content.Context;
import android.content.pm.PackageManager;

import com.buddyapps.autoreply.ReplyEngine;
import com.buddyapps.autoreply.ai.AiStore;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Modular multi-app adapter catalogue. What Android actually allows here is
 * NotificationListener + RemoteInput direct replies + notification previews.
 * No private app databases, no Accessibility abuse, no fake native reactions.
 */
public final class AdapterRegistry {
    public static final class Adapter {
        public String name;
        public String[] packages;
        public String appKey;
        public boolean installed;
        public boolean enabled;
        public String capabilities;
        public String limitation;

        Adapter(String name, String[] pkgs, String appKey, String caps, String limitation) {
            this.name = name;
            this.packages = pkgs;
            this.appKey = appKey;
            this.capabilities = caps;
            this.limitation = limitation;
        }
    }

    private AdapterRegistry() {
    }

    public static JSONArray list(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        AiStore store = new AiStore(ctx);
        Adapter[] adapters = new Adapter[]{
                new Adapter("WhatsApp", new String[]{"com.whatsapp", "com.whatsapp.w4b"}, "whatsapp",
                        "Notifications, MessagingStyle, direct-reply RemoteInput, BigPicture preview",
                        "Native tap-back emoji reactions and private media bytes are not exposed to third-party apps."),
                new Adapter("Telegram", new String[]{"org.telegram.messenger", "org.telegram.messenger.web"}, "telegram",
                        "Notifications, MessagingStyle, direct-reply RemoteInput, preview images",
                        "No official bot/reaction API for personal accounts; emoji sent as a direct reply when available."),
                new Adapter("Instagram", new String[]{"com.instagram.android", "com.instagram.barcelona"}, "instagram",
                        "Notification text, BigPicture preview, caption/metadata understanding",
                        "Reels frames, DM reaction buttons and voice-message audio are not accessible via Notification Access."),
                new Adapter("Messenger", new String[]{"com.facebook.orca", "com.facebook.mlite"}, "messenger",
                        "Notifications, MessagingStyle, direct-reply RemoteInput, previews",
                        "Native reaction button not exposed; emoji sent as direct reply when RemoteInput exists."),
                new Adapter("Messages / SMS", new String[]{
                        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "com.samsung.android.mms"
                }, "sms",
                        "Notifications, MessagingStyle, direct-reply RemoteInput, MMS preview",
                        "MMS image/audio bytes usually need a granted content URI from the messaging app."),
                new Adapter("TikTok / Muse / Facebook", new String[]{
                        "com.facebook.katana", "com.facebook.lite", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.facebook.aura"
                }, "tiktok",
                        "Notification text, preview, metadata & honest neutral reactions",
                        "Features depend entirely on what each app publishes in its notifications.")
        };
        JSONArray out = new JSONArray();
        for (Adapter a : adapters) {
            for (String p : a.packages) {
                try {
                    if (pm.getPackageInfo(p, 0) != null) {
                        a.installed = true;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            a.enabled = store.appEnabled(a.appKey);
            try {
                JSONObject j = new JSONObject();
                j.put("name", a.name);
                j.put("appKey", a.appKey);
                j.put("installed", a.installed);
                j.put("enabled", a.enabled);
                j.put("capabilities", a.capabilities);
                j.put("limitation", a.limitation);
                out.put(j);
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    public static String describeCapability(String pkg) {
        String app = ReplyEngine.appLabel(pkg);
        if ("Telegram".equals(app)) return "Notification + direct reply + preview";
        if ("Instagram".equals(app)) return "Notification + preview/caption (media bytes private)";
        if ("Messenger".equals(app) || "WhatsApp".equals(app)) return "Notification + direct reply + preview";
        return "Notification-intelligence only (supported Android APIs)";
    }
}
