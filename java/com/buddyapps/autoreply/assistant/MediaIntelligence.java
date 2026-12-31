package com.buddyapps.autoreply.assistant;

import android.app.Notification;
import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Base64;
import android.util.Log;

import com.buddyapps.autoreply.ai.AiClient;
import com.buddyapps.autoreply.ai.AiStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import android.os.Parcelable;
import java.util.Locale;

/**
 * Honest media understanding built on the existing AiClient / AiStore (same API keys,
 * models and failovers). Uses only content Android legitimately exposes through
 * NotificationListener or a user-picked file — never claims to have seen or heard
 * media it could not actually access.
 */
public final class MediaIntelligence {
    private static final String TAG = "OnlyPKMedia";

    public static final class MediaInfo {
        public String kind = "text";          // photo, video, reel, gif, sticker, meme, screenshot, voice, audio, link, text
        public String caption = "";            // legitimate visible caption / title / subtitle
        public String mime = "";               // Notification MessagingStyle data MIME when available
        public String uri = "";                // content URI when the app granted access
        public String base64Image = "";        // downsampled preview image for real vision
        public String imageSource = "";        // "preview", "attachment" or ""
        public boolean accessibleContent;      // true only if actual image bytes were read
        public boolean mediaDetected;          // true if notification represents media
        public String detail = "";             // human-readable note about what was accessible
    }

    public static final class Reaction {
        public String expression = "notification";
        public String emoji = "👀";
        public String reply = "";              // optional short natural text; empty = emoji-only
        public String source = "Neutral";      // Vision, Caption, Metadata, Neutral
        public String caption = "";            // honest description ("" when not accessible)
        public String mediaKind = "text";
        public String language = "";
        public boolean accessibleContent;
    }

    private MediaIntelligence() {
    }

    /** Reads only what Android's NotificationListener exposes. */
    public static MediaInfo inspect(Context ctx, Notification n, Bundle extras, String text, String sender) {
        MediaInfo info = new MediaInfo();
        if (extras == null) return info;

        StringBuilder cap = new StringBuilder();
        add(cap, str(extras.getCharSequence(Notification.EXTRA_TITLE)));
        add(cap, str(extras.getCharSequence(Notification.EXTRA_SUB_TEXT)));
        add(cap, str(extras.getCharSequence(Notification.EXTRA_INFO_TEXT)));
        add(cap, text);
        info.caption = cap.toString().trim();

        // 1) MessagingStyle message data URI / MIME (API 28+), if the sender granted read access.
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                Parcelable[] raw = extras.getParcelableArray(Notification.EXTRA_MESSAGES);
                java.util.List<Notification.MessagingStyle.Message> msgs =
                        Notification.MessagingStyle.Message.getMessagesFromBundleArray(raw);
                if (msgs != null && !msgs.isEmpty()) {
                    Notification.MessagingStyle.Message last = msgs.get(msgs.size() - 1);
                    String mime = last.getDataMimeType();
                    Uri u = last.getDataUri();
                    if (mime != null) info.mime = mime;
                    if (u != null) info.uri = u.toString();
                    if (mime != null || u != null) info.mediaDetected = true;
                }
            }
        } catch (Throwable ignored) {
        }

        // 2) BigPicture / notification picture preview supplied by the app itself.
        Bitmap bm = null;
        try {
            Object o = extras.getParcelable("android.picture");
            if (o instanceof Bitmap) bm = (Bitmap) o;
        } catch (Throwable ignored) {
        }
        if (bm == null) {
            try {
                Object big = extras.getParcelable("android.bigPicture");
                if (big instanceof Bitmap) bm = (Bitmap) big;
            } catch (Throwable ignored) {
            }
        }
        if (bm == null) {
            try {
                Object big = extras.getParcelable(Notification.EXTRA_LARGE_ICON);
                if (big instanceof Bitmap) bm = (Bitmap) big;
            } catch (Throwable ignored) {
            }
        }

        info.kind = detectKind(info.mime + " " + info.caption + " " + info.uri);

        AssistantStore privacy = new AssistantStore(ctx);
        if (bm != null && privacy.allowPreviewImage()) {
            String b64 = encodeBitmap(bm, 448, 72);
            if (!b64.isEmpty()) {
                info.base64Image = b64;
                info.accessibleContent = true;
                info.imageSource = "preview";
                info.mediaDetected = true;
                info.detail = "Notification preview image";
            }
        } else if (bm != null) {
            info.detail = "Media privacy: preview analysis OFF";
        }

        if (!info.mediaDetected && !"text".equals(info.kind)) info.mediaDetected = true;

        // 3) Granted MessagingStyle attachment URI (rare; some apps grant temporary read access).
        if (privacy.allowContentUri() && info.base64Image.isEmpty() && !info.uri.isEmpty()) {
            Bitmap fromUri = decodeUri(ctx, Uri.parse(info.uri));
            if (fromUri != null) {
                String b64 = encodeBitmap(fromUri, 448, 72);
                if (!b64.isEmpty()) {
                    info.base64Image = b64;
                    info.accessibleContent = true;
                    info.imageSource = "attachment";
                    info.detail = "Shared media attachment";
                }
            } else {
                info.detail = "Media URI present but Android did not grant read access";
            }
        }

        if (info.detail.isEmpty()) {
            if (info.accessibleContent) info.detail = "Visible notification preview analysed";
            else if (info.mediaDetected) info.detail = "Only notification caption/metadata available (media bytes not exposed)";
            else info.detail = "Text notification";
        }
        return info;
    }

    public static Bitmap decodeUri(Context ctx, Uri uri) {
        try {
            ContentResolver cr = ctx.getContentResolver();
            InputStream in = cr.openInputStream(uri);
            if (in == null) return null;
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 2;
                return BitmapFactory.decodeStream(in, null, o);
            } finally {
                in.close();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    public static String encodeBitmap(Bitmap bm, int maxDim, int quality) {
        try {
            int w = bm.getWidth(), h = bm.getHeight();
            if (w <= 0 || h <= 0) return "";
            float scale = Math.min(1f, (float) maxDim / Math.max(w, h));
            Bitmap small = scale < 1f
                    ? Bitmap.createScaledBitmap(bm, Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), true)
                    : bm;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            small.compress(Bitmap.CompressFormat.JPEG, quality, out);
            if (small != bm) small.recycle();
            byte[] bytes = out.toByteArray();
            if (bytes.length > 130_000) return "";
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Throwable t) {
            return "";
        }
    }

    private static void add(StringBuilder b, String s) {
        if (s == null || s.trim().isEmpty()) return;
        if (b.length() > 0) b.append(" | ");
        b.append(s.trim());
    }

    /** Classifies media type from notification text and MIME — honest, no invented content. */
    public static String detectKind(String s) {
        if (s == null) return "text";
        String x = s.toLowerCase(Locale.ROOT);
        if (x.contains("audio/") || x.contains("voice message") || x.contains("voice note") || x.contains("voice msg")
                || x.contains("audio message") || x.contains("🎤") || x.contains("sent a voice")) return "voice";
        if (x.contains("video/") || x.contains("reel") || x.contains("shorts") || x.contains("status video")
                || x.contains("sent a video") || x.contains("video message") || x.contains("🎬")) return x.contains("reel") ? "reel" : "video";
        if (x.contains("image/gif") || x.contains("gif") || x.contains("sticker") || x.contains("sent a sticker")) {
            return x.contains("sticker") ? "sticker" : "gif";
        }
        if (x.contains("image/") || x.contains("photo") || x.contains("picture") || x.contains("image")
                || x.contains("screenshot") || x.contains("meme") || x.contains("📷") || x.contains("🖼️")) {
            if (x.contains("screenshot")) return "screenshot";
            if (x.contains("meme")) return "meme";
            return "photo";
        }
        if (x.contains("http://") || x.contains("https://") || x.contains("youtu.be") || x.contains("youtube.com")) return "link";
        return "text";
    }

    /**
     * Produces a contextual reaction using the configured AI provider (with vision when
     * real image bytes exist). Falls back to honest caption/metadata heuristics.
     */
    public static Reaction analyze(Context ctx, MediaInfo info, String sender, String app) {
        Reaction r = new Reaction();
        r.mediaKind = info.kind;
        r.accessibleContent = info.accessibleContent;
        r.caption = info.caption;
        AssistantStore as = new AssistantStore(ctx);
        AiStore st = new AiStore(ctx);

        if (st.activeAiReady()) {
            try {
                String system = "You are OnlyPK's visual & emotional reaction engine for a personal messaging assistant. "
                        + "Return ONLY one compact JSON object, no markdown: "
                        + "{\"expression\":\"<one of: idle,listening,thinking,speaking,happy,love,funny,surprised,sad,excited,notification,error>\","
                        + "\"emoji\":\"<1-3 fitting emojis>\",\"reply\":\"<optional short natural response up to 60 chars, or empty string>\","
                        + "\"caption\":\"<what you actually see, or empty string if no image/audio was provided>\",\"language\":\"<english|hindi|hinglish|nepali>\"}.\n"
                        + "CRITICAL HONESTY: If no image is attached, NEVER claim to have seen, watched or heard the media. "
                        + "Use only the notification text/caption/metadata given below; set caption to empty string. "
                        + "Pick the expression and emoji from REAL available context, never randomly. "
                        + "For media without accessible bytes, prefer emoji-only (reply empty) or a very short natural line. "
                        + "Respond in the same language as the caption when it has words.";

                JSONArray msgs = new JSONArray();
                JSONObject u = new JSONObject();
                u.put("r", "u");
                StringBuilder prompt = new StringBuilder();
                prompt.append("App: ").append(app).append(" | Sender: ").append(sender == null ? "" : sender)
                        .append(" | Detected type: ").append(info.kind)
                        .append(" | Media access: ").append(info.accessibleContent
                                ? (info.imageSource + " image provided") : "NO media bytes accessible (caption/metadata only)")
                        .append(" | Visible caption/metadata: ").append(info.caption.isEmpty() ? "(none)" : info.caption);
                u.put("t", prompt.toString());
                if (info.accessibleContent && !info.base64Image.isEmpty() && as.allowPreviewImage()) {
                    u.put("img", info.base64Image);
                }
                msgs.put(u);

                AiClient.ReplyOutcome out = AiClient.replySync(st, msgs, system, 160);
                if (out.ok) {
                    Reaction ai = parseReaction(out.text, info);
                    if (ai != null) {
                        ai.source = info.accessibleContent && as.allowPreviewImage() ? "Vision" : "Caption";
                        if (!info.accessibleContent) ai.caption = "";
                        return ai;
                    }
                }
                Log.w(TAG, "AI reaction failed: " + out.error);
            } catch (Throwable t) {
                Log.w(TAG, "AI reaction error", t);
            }
        }

        Reaction h = heuristic(info, sender);
        h.source = info.accessibleContent ? "Preview" : (info.caption.isEmpty() ? "Neutral" : "Metadata");
        return h;
    }

    private static Reaction parseReaction(String raw, MediaInfo info) {
        if (raw == null) return null;
        String s = raw.trim();
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start < 0 || end <= start) return null;
        try {
            JSONObject j = new JSONObject(s.substring(start, end + 1));
            Reaction r = new Reaction();
            r.mediaKind = info.kind;
            r.accessibleContent = info.accessibleContent;
            String expr = j.optString("expression", "").toLowerCase(Locale.ROOT).trim();
            boolean valid = false;
            for (String st : AnimeAvatarView.STATES) if (st.equals(expr)) valid = true;
            r.expression = valid ? expr : "notification";
            String em = j.optString("emoji", "").trim();
            r.emoji = em.isEmpty() ? "👀" : (em.length() > 16 ? em.substring(0, 16) : em);
            String rep = j.optString("reply", "").trim();
            r.reply = rep.length() > 100 ? rep.substring(0, 100) : rep;
            r.caption = j.optString("caption", "").trim();
            String lang = j.optString("language", "").toLowerCase(Locale.ROOT).trim();
            r.language = lang.isEmpty() ? "english" : lang;
            return r;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Deterministic, honest fallback when AI is unavailable or returns non-JSON. */
    public static Reaction heuristic(MediaInfo info, String sender) {
        Reaction r = new Reaction();
        r.mediaKind = info.kind;
        r.accessibleContent = info.accessibleContent;
        r.caption = info.accessibleContent ? info.caption : "";
        String x = (info.caption + " " + info.mime).toLowerCase(Locale.ROOT);
        r.language = "english";

        if ("voice".equals(info.kind) || x.contains("voice message") || x.contains("voice note")) {
            r.expression = "listening";
            r.emoji = "🎧";
            r.reply = "";
            r.source = "Metadata";
            return r;
        }
        if (x.contains("birthday") || x.contains("happy birthday")) {
            r.expression = "happy"; r.emoji = "🎂🎉"; r.reply = "Happy Birthday! 🎂"; return r;
        }
        if (x.contains("cute") || x.contains("puppy") || x.contains("kitten") || x.contains("baby")
                || x.contains("cat") || x.contains("dog") || x.contains("🐶") || x.contains("🐱")) {
            r.expression = "love"; r.emoji = "🥰🐾"; r.reply = "Awww 🥰"; return r;
        }
        if (x.contains("funny") || x.contains("meme") || x.contains("haha") || x.contains("lol")
                || x.contains("comedy") || x.contains("😂") || "meme".equals(info.kind)) {
            r.expression = "funny"; r.emoji = "😂🤣"; r.reply = ""; return r;
        }
        if (x.contains("romantic") || x.contains("love") || x.contains("❤️") || x.contains("valentine")) {
            r.expression = "love"; r.emoji = "🥰❤️"; r.reply = ""; return r;
        }
        if (x.contains("sad") || x.contains("sorry") || x.contains(" Cry") || x.contains("😢")) {
            r.expression = "sad"; r.emoji = "🥺❤️"; r.reply = ""; return r;
        }
        if (x.contains("motivation") || x.contains("achievement") || x.contains("congrat")
                || x.contains("success") || x.contains("passed") || x.contains("win") || x.contains("goal")) {
            r.expression = "excited"; r.emoji = "👏🎉🔥"; r.reply = "That's amazing! 🔥"; return r;
        }
        if (x.contains("nature") || x.contains("sunset") || x.contains("mountain") || x.contains("flower")
                || x.contains("beach") || x.contains("🌸")) {
            r.expression = "happy"; r.emoji = "🌸😍"; r.reply = "Absolutely beautiful! ❤️"; return r;
        }
        if (x.contains("tech") || x.contains("ai") || x.contains("robot") || x.contains("code") || x.contains("🤖")) {
            r.expression = "excited"; r.emoji = "🤖🔥"; r.reply = ""; return r;
        }
        if (x.contains("surprise") || x.contains("wow") || x.contains("omg") || x.contains("shock")) {
            r.expression = "surprised"; r.emoji = "😲"; r.reply = ""; return r;
        }
        if ("reel".equals(info.kind) || "video".equals(info.kind) || "gif".equals(info.kind)) {
            r.expression = info.accessibleContent ? "excited" : "notification";
            r.emoji = info.accessibleContent ? "🤩🔥" : "👀";
            r.reply = "";
            r.source = info.accessibleContent ? "Preview" : "Metadata";
            return r;
        }
        if ("photo".equals(info.kind) || "meme".equals(info.kind) || "screenshot".equals(info.kind) || "sticker".equals(info.kind)) {
            r.expression = info.accessibleContent ? "happy" : "notification";
            r.emoji = info.accessibleContent ? "❤️😍" : "👀";
            r.reply = "";
            r.source = info.accessibleContent ? "Preview" : "Metadata";
            return r;
        }
        if ("link".equals(info.kind)) {
            r.expression = "notification"; r.emoji = "👀"; r.reply = ""; return r;
        }
        if (info.caption.trim().endsWith("?")) {
            r.expression = "thinking"; r.emoji = "🤔"; r.reply = ""; return r;
        }
        r.expression = "notification";
        r.emoji = "👀";
        r.reply = "";
        r.source = "Neutral";
        return r;
    }

    /** Dashboard AI Vision: analyse a user-picked image file with a question. */
    public static String visionAnswer(Context ctx, Uri uri, String question) {
        AiStore st = new AiStore(ctx);
        if (!st.activeAiReady()) return "Koi AI provider configured nahi hai. AI Providers me key aur model add karein.";
        Bitmap bm = decodeUri(ctx, uri);
        if (bm == null) return "Is image ko read nahi kar paaya (file permission ya format problem).";
        String b64 = encodeBitmap(bm, 768, 78);
        if (b64.isEmpty()) return "Image bahut badi hai ya encode nahi ho payi.";
        try {
            JSONArray msgs = new JSONArray();
            JSONObject u = new JSONObject();
            u.put("r", "u");
            u.put("t", question == null || question.trim().isEmpty()
                    ? "Describe this image accurately, then give a short natural reaction."
                    : question.trim());
            u.put("img", b64);
            msgs.put(u);
            AiClient.ReplyOutcome out = AiClient.replySync(st, msgs,
                    "You are OnlyPK AI Vision. Describe only what you actually see in the image, accurately and briefly. "
                            + "Reply in the language of the question. Never invent details.", 400);
            if (out.ok) return out.text;
            return "Vision analysis fail: " + out.error;
        } catch (Throwable t) {
            return "Vision error: " + t.getMessage();
        }
    }

    /** Multi-image Q&A: sends each selected image as its own vision message, then the question. */
    public static String visionAnswerMulti(Context ctx, java.util.List<Uri> uris, String question) {
        AiStore st = new AiStore(ctx);
        if (!st.activeAiReady()) return "Koi AI provider configured nahi hai. AI Providers me key aur model add karein.";
        if (uris == null || uris.isEmpty()) return "Koi image select nahi ki gayi.";
        try {
            JSONArray msgs = new JSONArray();
            int ok = 0;
            for (int i = 0; i < uris.size(); i++) {
                Bitmap bm = decodeUri(ctx, uris.get(i));
                String b64 = bm == null ? "" : encodeBitmap(bm, 640, 72);
                if (bm != null) bm.recycle();
                if (b64.isEmpty()) continue;
                JSONObject u = new JSONObject();
                u.put("r", "u");
                u.put("t", "Image " + (ok + 1) + " of " + uris.size() + ":");
                u.put("img", b64);
                msgs.put(u);
                ok++;
            }
            if (ok == 0) return "Selected images read nahi ho payin (format ya permission problem).";
            JSONObject q = new JSONObject();
            q.put("r", "u");
            q.put("t", (question == null || question.trim().isEmpty()
                    ? "Describe these images accurately and compare them briefly."
                    : question.trim()) + (ok < uris.size() ? " (Note: " + (uris.size() - ok) + " image(s) could not be read.)" : ""));
            msgs.put(q);
            AiClient.ReplyOutcome out = AiClient.replySync(st, msgs,
                    "You are OnlyPK AI Vision. Describe only what is actually visible in the provided images. "
                            + "If several images are present, compare them when asked. Never invent details. "
                            + "Reply in the language of the question.", 500);
            return out.ok ? out.text : "Vision analysis fail: " + out.error;
        } catch (Throwable t) {
            return "Vision error: " + t.getMessage();
        }
    }

    /** Encodes a bitmap for direct vision chat from a notification preview. */
    public static String describeBitmap(Context ctx, Bitmap bm, String question) {
        AiStore st = new AiStore(ctx);
        if (!st.activeAiReady()) return "Koi AI provider configured nahi hai.";
        String b64 = encodeBitmap(bm, 640, 75);
        if (b64.isEmpty()) return "Preview encode nahi ho paya.";
        try {
            JSONArray msgs = new JSONArray();
            JSONObject u = new JSONObject();
            u.put("r", "u");
            u.put("t", question == null || question.trim().isEmpty() ? "What do you see in this image?" : question.trim());
            u.put("img", b64);
            msgs.put(u);
            AiClient.ReplyOutcome out = AiClient.replySync(st, msgs,
                    "Describe only what is actually visible in this image, briefly and honestly.", 350);
            return out.ok ? out.text : "Vision fail: " + out.error;
        } catch (Throwable t) {
            return "Vision error: " + t.getMessage();
        }
    }

    private static String str(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }
}
