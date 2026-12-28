package com.buddyapps.autoreply.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * Per-contact rules: "block" (never auto-reply) and "allow" (used with the
 * "only allowed contacts" mode). Matching is case-insensitive on sender name /
 * chat title and on the digits of a phone number.
 */
public final class ContactRules {
    public static final String MODE_BLOCK = "block";
    public static final String MODE_ALLOW = "allow";
    private static final String PREFS = "autoreply_rules";
    private static final String KEY_RULES = "rules";

    private ContactRules() {
    }

    private static SharedPreferences sp(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized JSONArray rules(Context ctx) {
        try {
            return new JSONArray(sp(ctx).getString(KEY_RULES, "[]"));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    public static synchronized void save(Context ctx, JSONArray arr) {
        sp(ctx).edit().putString(KEY_RULES, arr == null ? "[]" : arr.toString()).apply();
    }

    public static synchronized void add(Context ctx, String pattern, String mode) {
        String p = pattern == null ? "" : pattern.trim();
        if (p.isEmpty()) return;
        String m = MODE_ALLOW.equals(mode) ? MODE_ALLOW : MODE_BLOCK;
        JSONArray arr = rules(ctx);
        // replacing an existing rule for the same pattern
        JSONArray out = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (!o.optString("pattern", "").equalsIgnoreCase(p)) out.put(o);
        }
        try {
            JSONObject n = new JSONObject();
            n.put("id", Long.toString(System.currentTimeMillis(), 36));
            n.put("pattern", p);
            n.put("mode", m);
            out.put(n);
        } catch (JSONException ignored) {
        }
        save(ctx, out);
    }

    public static synchronized void remove(Context ctx, String id) {
        JSONArray arr = rules(ctx);
        JSONArray out = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null || id == null || !id.equals(o.optString("id"))) out.put(o);
        }
        save(ctx, out);
    }

    public static boolean isBlocked(Context ctx, String sender, String chatTitle) {
        JSONArray arr = rules(ctx);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null || !MODE_BLOCK.equals(o.optString("mode"))) continue;
            String p = o.optString("pattern", "");
            if (matches(p, sender) || matches(p, chatTitle)) return true;
        }
        return false;
    }

    public static boolean isAllowed(Context ctx, String sender, String chatTitle) {
        JSONArray arr = rules(ctx);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null || !MODE_ALLOW.equals(o.optString("mode"))) continue;
            String p = o.optString("pattern", "");
            if (matches(p, sender) || matches(p, chatTitle)) return true;
        }
        return false;
    }

    public static boolean hasAllowRules(Context ctx) {
        JSONArray arr = rules(ctx);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && MODE_ALLOW.equals(o.optString("mode"))) return true;
        }
        return false;
    }

    public static boolean matches(String pattern, String hay) {
        if (pattern == null || hay == null) return false;
        String p = pattern.trim().toLowerCase(Locale.ROOT);
        String h = hay.trim().toLowerCase(Locale.ROOT);
        if (p.isEmpty() || h.isEmpty()) return false;
        if (h.contains(p)) return true;
        String pd = digits(p);
        if (pd.length() >= 5) {
            String hd = digits(h);
            if (hd.contains(pd)) return true;
            if (pd.length() >= 10 && hd.length() >= 10) {
                // compare last 10 digits (country code differences)
                return pd.substring(pd.length() - 10).equals(hd.substring(hd.length() - 10));
            }
        }
        return false;
    }

    private static String digits(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
        }
        return sb.toString();
    }
}
