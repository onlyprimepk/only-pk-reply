package com.buddyapps.autoreply.assistant;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Settings and transient state for the OnlyPK Floating Anime AI Assistant.
 * Non-secret preferences only — API keys stay in AiStore/SecureStore (Android Keystore).
 */
public final class AssistantStore {
    public static final String PREFS = "autoreply_assistant";

    public static final String KEY_ENABLED = "assistant_enabled";
    public static final String KEY_CHARACTER = "assistant_character";
    public static final String KEY_ANIMATION = "assistant_animation";
    public static final String KEY_SIZE = "bubble_size_dp";
    public static final String KEY_ALPHA = "bubble_alpha";
    public static final String KEY_VOICE = "voice_assistant";
    public static final String KEY_MEDIA = "media_understanding";
    public static final String KEY_EMOJI_REACTIONS = "emoji_reactions";
    public static final String KEY_EMOJI_REPLIES = "emoji_replies";
    public static final String KEY_AUTO_TEXT = "auto_text_replies";
    public static final String KEY_VIDEO = "video_analysis";
    public static final String KEY_AUDIO = "audio_analysis";
    public static final String KEY_EMOTION = "emotion_detection";
    public static final String KEY_LANGUAGE = "language_pref";
    public static final String KEY_PRIVACY_PREVIEW = "privacy_preview";
    public static final String KEY_PRIVACY_URI = "privacy_uri";
    public static final String KEY_REACTION_NOTIFY = "reaction_notify";
    public static final String KEY_LOW_POWER = "low_power";

    public static final String KEY_MINIMIZED = "bubble_minimized";
    public static final String KEY_HIDDEN = "bubble_hidden";
    public static final String KEY_X = "bubble_x";
    public static final String KEY_Y = "bubble_y";
    public static final String KEY_SIDE = "bubble_side";
    public static final String KEY_EXPRESSION = "last_expression";
    public static final String KEY_EMOJI = "last_emoji";
    public static final String KEY_REACTION_LOG = "reaction_log";
    public static final String KEY_PERMISSION_ASKED = "overlay_permission_asked";

    public static final String[] CHARACTERS = {
            "Nova (Anime Girl)", "Astra (Futuristic Holo)", "Kai (Anime Boy)",
            "Mira (Cute Companion)", "Orion (Pro JARVIS)", "Riya (Hinglish Assistant)"
    };
    public static final String[] ANIMATIONS = {"Smooth", "Calm", "Off"};
    public static final String[] LANGUAGES = {
            "Automatic", "Hindi", "English", "Hinglish", "Bhojpuri", "Nepali",
            "Bengali", "Urdu", "Punjabi", "Marathi", "Gujarati", "Tamil", "Telugu",
            "Spanish", "French", "German", "Japanese", "Korean", "Chinese"
    };

    private final SharedPreferences sp;

    public AssistantStore(Context context) {
        this.sp = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() {
        return sp;
    }

    public boolean bool(String key, boolean def) {
        return sp.getBoolean(key, def);
    }

    public void setBool(String key, boolean v) {
        sp.edit().putBoolean(key, v).apply();
    }

    public String str(String key, String def) {
        String v = sp.getString(key, def);
        return v == null ? def : v;
    }

    public void setStr(String key, String v) {
        sp.edit().putString(key, v == null ? "" : v).apply();
    }

    public int integer(String key, int def) {
        return sp.getInt(key, def);
    }

    public void setInt(String key, int v) {
        sp.edit().putInt(key, v).apply();
    }

    public float flt(String key, float def) {
        return sp.getFloat(key, def);
    }

    public void setFloat(String key, float v) {
        sp.edit().putFloat(key, v).apply();
    }

    public boolean enabled() {
        return bool(KEY_ENABLED, true);
    }

    public void setEnabled(boolean v) {
        setBool(KEY_ENABLED, v);
    }

    public String character() {
        String c = str(KEY_CHARACTER, CHARACTERS[0]);
        for (String x : CHARACTERS) if (x.equals(c)) return x;
        if ("Nova".equals(c)) return CHARACTERS[0];
        if ("Astra".equals(c)) return CHARACTERS[1];
        if ("Kai".equals(c)) return CHARACTERS[2];
        return CHARACTERS[0];
    }

    public String characterId() {
        String c = character();
        if (c.startsWith("Astra")) return "Astra";
        if (c.startsWith("Kai")) return "Kai";
        if (c.startsWith("Mira")) return "Mira";
        if (c.startsWith("Orion")) return "Orion";
        if (c.startsWith("Riya")) return "Riya";
        return "Nova";
    }

    public String animation() {
        String a = str(KEY_ANIMATION, "Smooth");
        for (String x : ANIMATIONS) if (x.equals(a)) return x;
        return "Smooth";
    }

    public int bubbleSizeDp() {
        return Math.max(66, Math.min(150, integer(KEY_SIZE, 98)));
    }

    public float bubbleAlpha() {
        return Math.max(0.35f, Math.min(1f, flt(KEY_ALPHA, 0.94f)));
    }

    public boolean voiceEnabled() {
        return bool(KEY_VOICE, true);
    }

    public boolean mediaEnabled() {
        return bool(KEY_MEDIA, true);
    }

    public boolean emojiReactions() {
        return bool(KEY_EMOJI_REACTIONS, true);
    }

    /** Send an emoji-only direct reply when an incoming notification is purely media (no typed text). */
    public boolean emojiReplies() {
        return bool(KEY_EMOJI_REPLIES, true);
    }

    public boolean autoTextReplies() {
        return bool(KEY_AUTO_TEXT, true);
    }

    public boolean videoAnalysis() {
        return bool(KEY_VIDEO, true);
    }

    public boolean audioAnalysis() {
        return bool(KEY_AUDIO, true);
    }

    public boolean emotionDetection() {
        return bool(KEY_EMOTION, true);
    }

    public String languagePref() {
        String l = str(KEY_LANGUAGE, "Automatic");
        for (String x : LANGUAGES) if (x.equals(l)) return x;
        return "Automatic";
    }

    public String recognizerLocale() {
        switch (languagePref()) {
            case "Hindi": return "hi-IN";
            case "Nepali": return "ne-NP";
            case "English": return "en-IN";
            case "Hinglish": return "hi-IN";
            case "Bhojpuri": return "hi-IN";
            case "Bengali": return "bn-IN";
            case "Urdu": return "ur-IN";
            case "Punjabi": return "pa-IN";
            case "Marathi": return "mr-IN";
            case "Gujarati": return "gu-IN";
            case "Tamil": return "ta-IN";
            case "Telugu": return "te-IN";
            case "Spanish": return "es-ES";
            case "French": return "fr-FR";
            case "German": return "de-DE";
            case "Japanese": return "ja-JP";
            case "Korean": return "ko-KR";
            case "Chinese": return "zh-CN";
            default: return "";
        }
    }

    public String ttsLocale() {
        String r = recognizerLocale();
        return r.isEmpty() ? "en-IN" : r;
    }

    public boolean allowPreviewImage() {
        return bool(KEY_PRIVACY_PREVIEW, true);
    }

    public boolean allowContentUri() {
        return bool(KEY_PRIVACY_URI, false);
    }

    public boolean reactionNotify() {
        return bool(KEY_REACTION_NOTIFY, false);
    }

    public boolean lowPower() {
        return bool(KEY_LOW_POWER, false);
    }

    public boolean minimized() {
        return bool(KEY_MINIMIZED, false);
    }

    public void setMinimized(boolean v) {
        setBool(KEY_MINIMIZED, v);
    }

    public boolean hidden() {
        return bool(KEY_HIDDEN, false);
    }

    public void setHidden(boolean v) {
        setBool(KEY_HIDDEN, v);
    }

    public String side() {
        return "left".equals(str(KEY_SIDE, "right")) ? "left" : "right";
    }

    public void savePosition(int x, int y, String side) {
        sp.edit().putInt(KEY_X, x).putInt(KEY_Y, y).putString(KEY_SIDE, side).apply();
    }

    /** Remembers the most recent character expression and emoji shown on the bubble. */
    public void setReaction(String expression, String emoji, String detail) {
        sp.edit().putString(KEY_EXPRESSION, expression == null ? "idle" : expression)
                .putString(KEY_EMOJI, emoji == null ? "😊" : emoji).apply();
        JSONArray log = reactionLog();
        try {
            JSONObject e = new JSONObject();
            e.put("expression", expression == null ? "idle" : expression);
            e.put("emoji", emoji == null ? "😊" : emoji);
            e.put("detail", detail == null ? "" : detail.substring(0, Math.min(160, detail.length())));
            e.put("ts", System.currentTimeMillis());
            log.put(e);
        } catch (JSONException ignored) {
        }
        JSONArray trimmed = new JSONArray();
        for (int i = Math.max(0, log.length() - 20); i < log.length(); i++) trimmed.put(log.opt(i));
        sp.edit().putString(KEY_REACTION_LOG, trimmed.toString()).apply();
    }

    public JSONArray reactionLog() {
        try {
            return new JSONArray(sp.getString(KEY_REACTION_LOG, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    public void clearReactionLog() {
        sp.edit().remove(KEY_REACTION_LOG).apply();
    }
}
