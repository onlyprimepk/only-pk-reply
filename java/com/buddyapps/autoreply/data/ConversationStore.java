package com.buddyapps.autoreply.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Local conversation memory (per contact/app), the recent activity log, the
 * per-conversation stop/resume list and duplicate/echo bookkeeping.
 * Everything stays in this app's private SharedPreferences; nothing is uploaded
 * except the message text sent to the selected AI provider for generating a reply.
 */
public final class ConversationStore {
    private static final String PREFS = "autoreply_conv";
    private static final String KEY_HISTORY = "history";
    private static final String KEY_LOG = "activity_log";
    private static final String KEY_STOPPED = "stopped";
    private static final String KEY_CONVS = "conversations";
    private static final String KEY_HANDLED = "handled";
    private static final String KEY_ECHO = "echo";
    private static final int MAX_MESSAGES_PER_CONV = 40;
    private static final int MAX_CONVERSATIONS = 60;
    private static final int MAX_LOG = 60;
    private static final int MAX_ECHO = 5;
    private static final long ECHO_WINDOW_MS = 2L * 60L * 1000L;

    private ConversationStore() {
    }

    private static SharedPreferences sp(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static JSONObject readObj(Context ctx, String key) {
        try {
            return new JSONObject(sp(ctx).getString(key, "{}"));
        } catch (Throwable t) {
            return new JSONObject();
        }
    }

    private static void writeObj(Context ctx, String key, JSONObject obj) {
        sp(ctx).edit().putString(key, obj == null ? "{}" : obj.toString()).apply();
    }

    private static JSONObject historyMap(Context ctx) {
        return readObj(ctx, KEY_HISTORY);
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------- memory
    public static synchronized JSONArray history(Context ctx, String key) {
        if (key == null) return new JSONArray();
        JSONArray a = historyMap(ctx).optJSONArray(key);
        return a == null ? new JSONArray() : a;
    }

    /** Returns the last {@code maxTurns*2} messages formatted for the AI client ({r:"u"/"a", t}). */
    public static JSONArray historyForAi(Context ctx, String key, int maxTurns) {
        JSONArray out = new JSONArray();
        if (maxTurns <= 0) return out;
        JSONArray all = history(ctx, key);
        int max = maxTurns * 2;
        for (int i = Math.max(0, all.length() - max); i < all.length(); i++) {
            JSONObject m = all.optJSONObject(i);
            if (m == null) continue;
            try {
                out.put(new JSONObject().put("r", m.optString("r", "u")).put("t", m.optString("t", "")).put("ts", m.optLong("ts", 0)));
            } catch (JSONException ignored) {
            }
        }
        return out;
    }

    /** Text of the last assistant (AI/auto) message in a conversation, or "" if none. */
    public static synchronized String lastAssistantText(Context ctx, String key) {
        if (key == null) return "";
        JSONArray all = history(ctx, key);
        for (int i = all.length() - 1; i >= 0; i--) {
            JSONObject m = all.optJSONObject(i);
            if (m != null && "a".equals(m.optString("r"))) return m.optString("t", "");
        }
        return "";
    }

    public static synchronized int assistantCount(Context ctx, String key) {
        if (key == null) return 0;
        JSONArray all = history(ctx, key);
        int n = 0;
        for (int i = 0; i < all.length(); i++) {
            JSONObject m = all.optJSONObject(i);
            if (m != null && "a".equals(m.optString("r"))) n++;
        }
        return n;
    }

    public static synchronized void append(Context ctx, String key, String role, String text) {
        if (key == null || text == null || text.trim().isEmpty()) return;
        JSONObject map = historyMap(ctx);
        JSONArray a = map.optJSONArray(key);
        if (a == null) a = new JSONArray();
        try {
            JSONObject m = new JSONObject();
            m.put("r", "a".equals(role) ? "a" : "u");
            m.put("t", text.trim());
            m.put("ts", System.currentTimeMillis());
            a.put(m);
        } catch (JSONException ignored) {
        }
        JSONArray trimmed = new JSONArray();
        for (int i = Math.max(0, a.length() - MAX_MESSAGES_PER_CONV); i < a.length(); i++) trimmed.put(a.opt(i));
        try {
            map.put(key, trimmed);
        } catch (JSONException ignored) {
        }
        // Drop the least recently used conversations when the map grows too large.
        while (map.length() > MAX_CONVERSATIONS) {
            String oldest = null;
            long oldestTs = Long.MAX_VALUE;
            Iterator<String> it = map.keys();
            while (it.hasNext()) {
                String k = it.next();
                long ts = lastTs(map, k);
                if (ts < oldestTs) {
                    oldestTs = ts;
                    oldest = k;
                }
            }
            if (oldest == null) break;
            map.remove(oldest);
        }
        writeObj(ctx, KEY_HISTORY, map);
    }

    private static long lastTs(JSONObject map, String key) {
        JSONArray a = map.optJSONArray(key);
        if (a == null || a.length() == 0) return 0;
        JSONObject m = a.optJSONObject(a.length() - 1);
        return m == null ? 0 : m.optLong("ts", 0);
    }

    /** Removes the last message of a conversation if it has the given role (used to roll back a failed send). */
    public static synchronized void removeLastIfRole(Context ctx, String key, String role) {
        if (key == null) return;
        JSONObject map = historyMap(ctx);
        JSONArray a = map.optJSONArray(key);
        if (a == null || a.length() == 0) return;
        JSONObject last = a.optJSONObject(a.length() - 1);
        if (last == null || !role.equals(last.optString("r"))) return;
        JSONArray out = new JSONArray();
        for (int i = 0; i < a.length() - 1; i++) out.put(a.opt(i));
        try {
            map.put(key, out);
        } catch (JSONException ignored) {
        }
        writeObj(ctx, KEY_HISTORY, map);
    }

    public static synchronized void clearHistory(Context ctx, String key) {
        if (key == null) return;
        JSONObject map = historyMap(ctx);
        map.remove(key);
        writeObj(ctx, KEY_HISTORY, map);
    }

    public static synchronized void clearAll(Context ctx) {
        sp(ctx).edit().remove(KEY_HISTORY).apply();
    }

    // ---------------------------------------------------------------- conversations & stop/resume
    /** Remembers a chat so the dashboard can list it with a Stop / Resume control. */
    public static synchronized void recordConversation(Context ctx, String key, String app, String sender) {
        if (key == null || key.isEmpty()) return;
        JSONObject map = readObj(ctx, KEY_CONVS);
        try {
            JSONObject prev = map.optJSONObject(key);
            JSONObject o = new JSONObject();
            // Keep the first recorded chat title/app: in groups the per-message sender
            // changes, but the conversation name (group title) should stay stable.
            String savedApp = prev != null && !prev.optString("app", "").isEmpty() ? prev.optString("app", "") : (app == null ? "" : app);
            String savedSender = prev != null && !prev.optString("sender", "").isEmpty() ? prev.optString("sender", "") : (sender == null ? "" : sender);
            o.put("app", savedApp);
            o.put("sender", savedSender);
            o.put("ts", System.currentTimeMillis());
            map.put(key, o);
        } catch (JSONException ignored) {
        }
        trimByOldest(map, 80, "ts");
        writeObj(ctx, KEY_CONVS, map);
    }

    private static void trimByOldest(JSONObject map, int max, String tsField) {
        while (map.length() > max) {
            String oldest = null;
            long oldestTs = Long.MAX_VALUE;
            Iterator<String> it = map.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject o = map.optJSONObject(k);
                long ts = o == null ? 0 : o.optLong(tsField, 0);
                if (ts < oldestTs) {
                    oldestTs = ts;
                    oldest = k;
                }
            }
            if (oldest == null) break;
            map.remove(oldest);
        }
    }

    public static synchronized boolean isStopped(Context ctx, String key) {
        return key != null && !key.isEmpty() && readObj(ctx, KEY_STOPPED).has(key);
    }

    /** Stops or resumes auto-reply for one conversation. Incoming messages are still saved to memory while stopped. */
    public static synchronized void setStopped(Context ctx, String key, String app, String sender, boolean stopped) {
        if (key == null || key.isEmpty()) return;
        JSONObject map = readObj(ctx, KEY_STOPPED);
        if (stopped) {
            try {
                JSONObject prev = readObj(ctx, KEY_CONVS).optJSONObject(key);
                JSONObject o = new JSONObject();
                String savedApp = prev != null && !prev.optString("app", "").isEmpty() ? prev.optString("app", "") : (app == null ? "" : app);
                String savedSender = prev != null && !prev.optString("sender", "").isEmpty() ? prev.optString("sender", "") : (sender == null ? "" : sender);
                o.put("app", savedApp);
                o.put("sender", savedSender);
                o.put("ts", System.currentTimeMillis());
                map.put(key, o);
            } catch (JSONException ignored) {
            }
            trimByOldest(map, 80, "ts");
        } else {
            map.remove(key);
        }
        writeObj(ctx, KEY_STOPPED, map);
        if (stopped) recordConversation(ctx, key, app, sender);
    }

    /**
     * Recent chats merged with stopped chats. Each item: {key, app, sender, ts, stopped}.
     * Sorted newest first; stopped chats always stay listed so they can be resumed.
     */
    public static synchronized JSONArray conversations(Context ctx, int limit) {
        JSONObject convs = readObj(ctx, KEY_CONVS);
        JSONObject stoppedMap = readObj(ctx, KEY_STOPPED);
        List<JSONObject> items = new ArrayList<JSONObject>();
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        Iterator<String> it = convs.keys();
        while (it.hasNext()) {
            String k = it.next();
            JSONObject o = convs.optJSONObject(k);
            if (o == null) continue;
            JSONObject s = stoppedMap.optJSONObject(k);
            items.add(item(k, o.optString("app", ""), o.optString("sender", ""),
                    Math.max(o.optLong("ts", 0), s == null ? 0 : s.optLong("ts", 0)), s != null));
            seen.add(k);
        }
        Iterator<String> sit = stoppedMap.keys();
        while (sit.hasNext()) {
            String k = sit.next();
            if (seen.contains(k)) continue;
            JSONObject s = stoppedMap.optJSONObject(k);
            if (s == null) continue;
            items.add(item(k, s.optString("app", ""), s.optString("sender", ""), s.optLong("ts", 0), true));
        }
        Collections.sort(items, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject a, JSONObject b) {
                long ta = a.optLong("ts", 0), tb = b.optLong("ts", 0);
                return ta == tb ? 0 : (tb < ta ? -1 : 1);
            }
        });
        JSONArray out = new JSONArray();
        for (int i = 0; i < items.size() && i < limit; i++) out.put(items.get(i));
        return out;
    }

    private static JSONObject item(String key, String app, String sender, long ts, boolean stopped) {
        JSONObject o = new JSONObject();
        try {
            o.put("key", key);
            o.put("app", app);
            o.put("sender", sender);
            o.put("ts", ts);
            o.put("stopped", stopped);
        } catch (JSONException ignored) {
        }
        return o;
    }

    // ---------------------------------------------------------------- duplicate & echo guard
    /**
     * Returns true when this incoming message was already handled (same signature, or same
     * text within {@code sameTextWindowMs}); otherwise remembers it and returns false.
     * A new, different message in the same chat is never blocked.
     */
    public static synchronized boolean isDuplicateAndMark(Context ctx, String key, String sig, String text, long sameTextWindowMs) {
        if (key == null || key.isEmpty()) return false;
        JSONObject map = readObj(ctx, KEY_HANDLED);
        long now = System.currentTimeMillis();
        JSONObject prev = map.optJSONObject(key);
        if (prev != null) {
            long at = prev.optLong("at", 0);
            String prevSig = prev.optString("sig", "");
            if (sig != null && !sig.isEmpty() && sig.equals(prevSig) && now - at < 24L * 60L * 60L * 1000L) {
                return true; // exact same notification message posted again
            }
            if (sameTextWindowMs > 0 && norm(text).equals(prev.optString("text", "")) && now - at < sameTextWindowMs) {
                return true; // same text redelivered quickly
            }
        }
        try {
            JSONObject cur = new JSONObject();
            cur.put("sig", sig == null ? "" : sig);
            cur.put("text", norm(text));
            cur.put("at", now);
            map.put(key, cur);
        } catch (JSONException ignored) {
        }
        trimByOldest(map, 80, "at");
        writeObj(ctx, KEY_HANDLED, map);
        return false;
    }

    /** Remembers a reply we are about to send so the app's own echo notification is never answered. */
    public static synchronized void addEcho(Context ctx, String key, String reply) {
        if (key == null || key.isEmpty() || reply == null || reply.trim().isEmpty()) return;
        JSONObject map = readObj(ctx, KEY_ECHO);
        JSONArray arr = map.optJSONArray(key);
        if (arr == null) arr = new JSONArray();
        JSONArray out = new JSONArray();
        long now = System.currentTimeMillis();
        for (int i = Math.max(0, arr.length() - (MAX_ECHO - 1)); i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) out.put(o);
        }
        try {
            out.put(new JSONObject().put("t", norm(reply)).put("at", now));
        } catch (JSONException ignored) {
        }
        try {
            map.put(key, out);
        } catch (JSONException ignored) {
        }
        writeObj(ctx, KEY_ECHO, map);
    }

    public static synchronized boolean isEcho(Context ctx, String key, String text) {
        if (key == null || key.isEmpty() || text == null) return false;
        JSONArray arr = readObj(ctx, KEY_ECHO).optJSONArray(key);
        if (arr == null) return false;
        String n = norm(text);
        long now = System.currentTimeMillis();
        for (int i = arr.length() - 1; i >= 0; i--) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (now - o.optLong("at", 0) <= ECHO_WINDOW_MS && n.equals(o.optString("t", ""))) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- activity log
    public static synchronized JSONArray log(Context ctx) {
        try {
            return new JSONArray(sp(ctx).getString(KEY_LOG, "[]"));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    public static synchronized void addLog(Context ctx, String app, String sender, String incoming, String reply, String source, String status) {
        addLog(ctx, app, sender, incoming, reply, source, status, null);
    }

    public static synchronized void addLog(Context ctx, String app, String sender, String incoming, String reply, String source, String status, String convKey) {
        JSONArray arr = log(ctx);
        try {
            JSONObject e = new JSONObject();
            e.put("ts", System.currentTimeMillis());
            e.put("app", app == null ? "" : app);
            e.put("sender", sender == null ? "" : sender);
            e.put("incoming", clip(incoming, 500));
            e.put("reply", clip(reply, 700));
            e.put("source", source == null ? "" : source);
            e.put("status", status == null ? "" : status);
            if (convKey != null) e.put("ck", convKey);
            arr.put(e);
        } catch (JSONException ignored) {
        }
        JSONArray out = new JSONArray();
        for (int i = Math.max(0, arr.length() - MAX_LOG); i < arr.length(); i++) out.put(arr.opt(i));
        sp(ctx).edit().putString(KEY_LOG, out.toString()).apply();
    }

    public static synchronized void clearLog(Context ctx) {
        sp(ctx).edit().remove(KEY_LOG).apply();
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) + "…" : t;
    }

    public static String timeLabel(long ts) {
        if (ts <= 0) return "";
        SimpleDateFormat f = new SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault());
        return f.format(new Date(ts));
    }

    public static String convKey(String pkg, String key) {
        return (pkg == null ? "app" : pkg) + "::" + (key == null ? "chat" : key);
    }
}
