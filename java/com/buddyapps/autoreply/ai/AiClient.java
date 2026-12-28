package com.buddyapps.autoreply.ai;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Provider-independent AI engine for Only PK Auto Reply.
 * Supports OpenAI-compatible APIs (OpenAI, DeepSeek, Groq, OpenRouter, Ollama, LM Studio ...),
 * native Google Gemini and Anthropic Claude Messages API.
 * No keys are hardcoded: keys are read from SecureStore through AiStore, model ids and
 * capabilities come from provider config. Includes timeout, retry, streaming and
 * automatic primary -> fallback failover with usage accounting.
 */
public final class AiClient {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    public static final String ANTHROPIC_VERSION = "2023-06-01";
    private static final Pattern USAGE_IN = Pattern.compile("in\\s+(\\d+)");
    private static final Pattern USAGE_OUT = Pattern.compile("out\\s+(\\d+)");

    public interface Listener {
        void onDelta(String full);
        void onDone(String full, String usage);
        void onError(String message);
    }

    public static class Call {
        volatile boolean cancelled;
        volatile HttpURLConnection conn;

        public void cancel() {
            cancelled = true;
            try {
                if (conn != null) conn.disconnect();
            } catch (Throwable ignored) {
            }
        }

        public boolean isCancelled() {
            return cancelled;
        }
    }

    public static class ApiException extends Exception {
        public ApiException(String m) {
            super(m);
        }
    }

    /** Result of a blocking reply generation attempt with failover. */
    public static final class ReplyOutcome {
        public boolean ok;
        public String text = "";
        public String providerId = "";
        public String providerName = "";
        public String model = "";
        public String error = "";
        public boolean failover;
        public String usage = "";
    }

    private AiClient() {
    }

    private static void post(Runnable r) {
        MAIN.post(r);
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return s == null ? "" : s;
        }
    }

    private static String trimBase(String base) {
        String b = base == null ? "" : base.trim();
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        return b;
    }

    // ------------------------------------------------------------------ public streaming API
    /** Starts a streaming (or blocking when provider.stream=false) chat request. Callbacks run on the main thread. */
    public static Call stream(final AiStore st, final String providerId, final JSONArray history, final String system, final Listener listener) {
        final Call call = new Call();
        final JSONObject provider = st.provider(providerId);
        final String key = st.providerKey(providerId);
        final float temperature = st.temperature();
        final int maxTokens = st.maxTokens();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                final StringBuilder full = new StringBuilder();
                final String[] usage = new String[]{""};
                Listener bridge = new Listener() {
                    @Override
                    public void onDelta(String all) {
                        full.setLength(0);
                        full.append(all);
                        post(new Runnable() {
                            @Override
                            public void run() {
                                listener.onDelta(full.toString());
                            }
                        });
                    }

                    @Override
                    public void onDone(String all, String u) {
                        if (u != null && !u.isEmpty()) usage[0] = u;
                        post(new Runnable() {
                            @Override
                            public void run() {
                                listener.onDone(all, usage[0]);
                            }
                        });
                    }

                    @Override
                    public void onError(String message) {
                        post(new Runnable() {
                            @Override
                            public void run() {
                                listener.onError(message);
                            }
                        });
                    }
                };
                try {
                    execute(provider, key, null, history, system, temperature, maxTokens, null, call, bridge);
                } catch (Throwable e) {
                    if (call.isCancelled()) {
                        bridge.onDone(full.toString(), usage[0]);
                    } else {
                        bridge.onError(friendly(e));
                    }
                }
            }
        }, "onlypk-reply-ai");
        t.setDaemon(true);
        t.start();
        return call;
    }

    public static String friendly(Throwable e) {
        if (e instanceof ApiException) return e.getMessage();
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (e instanceof UnknownHostException) return "Internet ya server nahi mila — connection check karein.";
        if (e instanceof SocketTimeoutException) return "Request timeout ho gayi — network slow hai ya server jawab nahi de raha.";
        if (e instanceof javax.net.ssl.SSLException) return "Secure connection (SSL) fail hua — base URL check karein.";
        if (e instanceof java.net.ConnectException) return "Server se connect nahi ho paya — base URL ya internet check karein.";
        return "Network problem: " + m;
    }

    private static boolean retryable(Throwable e) {
        if (e instanceof UnknownHostException || e instanceof javax.net.ssl.SSLException) return false;
        if (e instanceof IOException) return true;
        String m = e.getMessage() == null ? "" : e.getMessage();
        return m.contains("server error (5") || m.contains("timeout") || m.contains("Timeout")
                || m.contains("Network problem") || m.contains("Rate limit");
    }

    private static void execute(JSONObject provider, String key, String modelOverride, JSONArray history, String system,
                                float temperature, int maxTokens, Boolean forceNonStream, Call call, Listener l) throws Exception {
        String kind = provider.optString("kind", "openai");
        String base = trimBase(provider.optString("baseUrl", ""));
        String model = modelOverride != null && !modelOverride.trim().isEmpty() ? modelOverride.trim() : provider.optString("model", "").trim();
        if (kind.isEmpty()) kind = "openai";
        if (base.isEmpty()) throw new ApiException("Base URL set nahi hai. AI Providers me provider edit karein.");
        if (model.isEmpty()) throw new ApiException("Model select nahi hai. AI Providers me model ID daalein.");
        boolean local = AiStore.isLocal(base);
        if ((key == null || key.isEmpty()) && !local) {
            throw new ApiException("API key set nahi hai. AI Providers me key add karein.");
        }
        boolean vision = provider.optBoolean("vision", true);
        boolean stream = forceNonStream != null ? !forceNonStream : provider.optBoolean("stream", true);
        if ("anthropic".equals(kind)) runAnthropic(base, key, model, system, mainMessages(history), vision, stream, temperature, maxTokens, call, l);
        else if ("gemini".equals(kind)) runGemini(base, key, model, system, history, vision, stream, temperature, maxTokens, call, l);
        else runOpenAi(base, key, model, system, history, vision, stream, temperature, maxTokens, call, l);
    }

    private static JSONArray mainMessages(JSONArray history) {
        JSONArray out = new JSONArray();
        if (history == null) return out;
        for (int i = 0; i < history.length(); i++) {
            JSONObject m = history.optJSONObject(i);
            if (m == null) continue;
            String r = m.optString("r", "");
            if (!"u".equals(r) && !"a".equals(r)) continue;
            String t = m.optString("t", "");
            String img = m.optString("img", "");
            if (r.equals("u") && t.trim().isEmpty() && img.isEmpty()) continue;
            if (r.equals("a") && t.trim().isEmpty()) continue;
            out.put(m);
        }
        return out;
    }

    private static JSONArray window(JSONArray msgs, int max) {
        JSONArray out = new JSONArray();
        for (int i = Math.max(0, msgs.length() - max); i < msgs.length(); i++) out.put(msgs.opt(i));
        return out;
    }

    // ------------------------------------------------------------------ OpenAI-compatible
    private static void runOpenAi(String base, String key, String model, String system, JSONArray history, boolean vision, boolean stream,
                                  float temperature, int maxTokens, Call call, Listener l) throws Exception {
        String url = base.endsWith("/chat/completions") ? base : base + "/chat/completions";
        JSONArray msgs = window(mainMessages(history), 24);
        JSONArray wire = new JSONArray();
        wire.put(new JSONObject().put("role", "system").put("content", system));
        for (int i = 0; i < msgs.length(); i++) {
            JSONObject m = msgs.optJSONObject(i);
            if (m == null) continue;
            String role = "a".equals(m.optString("r")) ? "assistant" : "user";
            String text = m.optString("t", "");
            String img = m.optString("img", "");
            if ("user".equals(role) && !img.isEmpty() && vision) {
                JSONArray parts = new JSONArray();
                if (!text.trim().isEmpty()) parts.put(new JSONObject().put("type", "text").put("text", text));
                JSONObject iu = new JSONObject().put("url", "data:image/jpeg;base64," + img);
                parts.put(new JSONObject().put("type", "image_url").put("image_url", iu));
                wire.put(new JSONObject().put("role", role).put("content", parts));
            } else {
                String plain = text;
                if ("user".equals(role) && !img.isEmpty() && !vision) {
                    plain = (plain + "\n[Image attached — selected model has image input disabled]").trim();
                }
                if (plain.isEmpty() && "assistant".equals(role)) continue;
                wire.put(new JSONObject().put("role", role).put("content", plain));
            }
        }
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("messages", wire);
        body.put("temperature", temperature);
        body.put("max_tokens", maxTokens);
        body.put("stream", stream);

        HttpURLConnection c = open(url, "POST", key, "openai", call);
        c.setRequestProperty("Accept", stream ? "text/event-stream" : "application/json");
        writeBody(c, body.toString());
        int code = c.getResponseCode();
        if (code < 200 || code >= 300) throw new ApiException(httpError(code, readAll(c.getErrorStream())));
        if (!stream) {
            String all = readAll(c.getInputStream());
            c.disconnect();
            JSONObject root = new JSONObject(all);
            JSONArray choices = root.optJSONArray("choices");
            if (choices == null || choices.length() == 0) throw new ApiException(noChoicesMessage(root));
            JSONObject msg = choices.optJSONObject(0) == null ? null : choices.optJSONObject(0).optJSONObject("message");
            String text = msg == null ? "" : contentText(msg.opt("content"));
            if (text.trim().isEmpty()) throw new ApiException("Model ne khali jawab diya. Dobara try karein.");
            l.onDelta(text);
            l.onDone(text, usage(root.optJSONObject("usage"), "prompt_tokens", "completion_tokens"));
            return;
        }
        BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
        StringBuilder full = new StringBuilder();
        String usage = "";
        String line;
        while ((line = br.readLine()) != null) {
            if (call.isCancelled()) break;
            line = line.trim();
            if (!line.startsWith("data:")) continue;
            String data = line.substring(5).trim();
            if (data.isEmpty()) continue;
            if ("[DONE]".equals(data)) break;
            JSONObject j;
            try {
                j = new JSONObject(data);
            } catch (Exception parse) {
                continue;
            }
            if (j.has("error")) throw new ApiException(errorFrom(j));
            JSONObject u = j.optJSONObject("usage");
            if (u != null) usage = usage(u, "prompt_tokens", "completion_tokens");
            JSONArray choices = j.optJSONArray("choices");
            if (choices == null || choices.length() == 0) continue;
            JSONObject ch = choices.optJSONObject(0);
            if (ch == null) continue;
            JSONObject delta = ch.optJSONObject("delta");
            String piece = null;
            if (delta != null) piece = contentText(delta.opt("content"));
            if ((piece == null || piece.isEmpty()) && ch.optJSONObject("message") != null) {
                piece = contentText(ch.optJSONObject("message").opt("content"));
            }
            if (piece != null && !piece.isEmpty()) {
                full.append(piece);
                l.onDelta(full.toString());
            }
        }
        br.close();
        c.disconnect();
        if (full.length() == 0 && !call.isCancelled()) throw new ApiException("Model ne khali jawab diya. Dobara try karein.");
        l.onDone(full.toString(), usage);
    }

    private static String contentText(Object content) {
        if (content == null || content == JSONObject.NULL) return "";
        if (content instanceof String) return (String) content;
        if (content instanceof JSONArray) {
            StringBuilder sb = new StringBuilder();
            JSONArray a = (JSONArray) content;
            for (int i = 0; i < a.length(); i++) {
                Object item = a.opt(i);
                if (item instanceof String) sb.append((String) item);
                else if (item instanceof JSONObject) {
                    JSONObject o = (JSONObject) item;
                    String t = o.optString("text", "");
                    if (!t.isEmpty()) sb.append(t);
                }
            }
            return sb.toString();
        }
        return "";
    }

    // ------------------------------------------------------------------ Anthropic Claude
    private static void runAnthropic(String base, String apiKey, String model, String system, JSONArray msgsAll, boolean vision, boolean stream,
                                     float temperature, int maxTokens, Call call, Listener l) throws Exception {
        String url;
        if (base.endsWith("/v1/messages") || base.endsWith("/messages")) url = base;
        else if (base.endsWith("/v1")) url = base + "/messages";
        else url = base + "/v1/messages";
        JSONArray msgs = window(msgsAll, 24);
        JSONArray wire = new JSONArray();
        JSONArray currentBlocks = null;
        String currentRole = null;
        for (int i = 0; i < msgs.length(); i++) {
            JSONObject m = msgs.optJSONObject(i);
            if (m == null) continue;
            String role = "a".equals(m.optString("r")) ? "assistant" : "user";
            String text = m.optString("t", "");
            String img = m.optString("img", "");
            JSONArray blocks = new JSONArray();
            if ("user".equals(role) && !img.isEmpty() && vision) {
                blocks.put(new JSONObject().put("type", "image").put("source", new JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", img)));
            }
            if (!text.trim().isEmpty() || ("user".equals(role) && img.isEmpty())) {
                blocks.put(new JSONObject().put("type", "text").put("text", text));
            }
            if (blocks.length() == 0) continue;
            if (currentRole != null && currentRole.equals(role)) {
                for (int k = 0; k < blocks.length(); k++) currentBlocks.put(blocks.opt(k));
            } else {
                currentBlocks = new JSONArray();
                currentRole = role;
                for (int k = 0; k < blocks.length(); k++) currentBlocks.put(blocks.opt(k));
                wire.put(new JSONObject().put("role", role).put("content", currentBlocks));
            }
        }
        if (wire.length() > 0 && "assistant".equals(wire.optJSONObject(0).optString("role"))) {
            wire.put(0, new JSONObject().put("role", "assistant").put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", "…"))));
        }
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", maxTokens);
        body.put("system", system);
        body.put("messages", wire);
        body.put("temperature", temperature);
        body.put("stream", stream);

        HttpURLConnection c = open(url, "POST", apiKey, "anthropic", call);
        c.setRequestProperty("Accept", stream ? "text/event-stream" : "application/json");
        writeBody(c, body.toString());
        int code = c.getResponseCode();
        if (code < 200 || code >= 300) throw new ApiException(httpError(code, readAll(c.getErrorStream())));
        if (!stream) {
            String all = readAll(c.getInputStream());
            c.disconnect();
            JSONObject root = new JSONObject(all);
            if (root.has("error")) throw new ApiException(errorFrom(root));
            JSONArray content = root.optJSONArray("content");
            StringBuilder text = new StringBuilder();
            if (content != null) {
                for (int i = 0; i < content.length(); i++) {
                    JSONObject blk = content.optJSONObject(i);
                    if (blk != null && "text".equals(blk.optString("type"))) text.append(blk.optString("text", ""));
                }
            }
            if (text.toString().trim().isEmpty()) throw new ApiException("Model ne khali jawab diya. Dobara try karein.");
            l.onDelta(text.toString());
            l.onDone(text.toString(), usage(root.optJSONObject("usage"), "input_tokens", "output_tokens"));
            return;
        }
        BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
        StringBuilder full = new StringBuilder();
        long inTok = 0, outTok = 0;
        String line;
        while ((line = br.readLine()) != null) {
            if (call.isCancelled()) break;
            line = line.trim();
            if (!line.startsWith("data:")) continue;
            String data = line.substring(5).trim();
            if (data.isEmpty()) continue;
            JSONObject j;
            try {
                j = new JSONObject(data);
            } catch (Exception parse) {
                continue;
            }
            String type = j.optString("type", "");
            if ("error".equals(type) || j.has("error")) throw new ApiException(errorFrom(j));
            if ("message_start".equals(type)) {
                JSONObject msg = j.optJSONObject("message");
                if (msg != null && msg.optJSONObject("usage") != null) inTok = msg.optJSONObject("usage").optLong("input_tokens", 0);
            } else if ("content_block_delta".equals(type)) {
                JSONObject delta = j.optJSONObject("delta");
                if (delta != null && "text_delta".equals(delta.optString("type"))) {
                    String piece = delta.optString("text", "");
                    if (!piece.isEmpty()) {
                        full.append(piece);
                        l.onDelta(full.toString());
                    }
                }
            } else if ("message_delta".equals(type)) {
                JSONObject u = j.optJSONObject("usage");
                if (u != null) outTok = u.optLong("output_tokens", outTok);
            } else if ("message_stop".equals(type)) {
                break;
            }
        }
        br.close();
        c.disconnect();
        if (full.length() == 0 && !call.isCancelled()) throw new ApiException("Model ne khali jawab diya. Dobara try karein.");
        String usage = (inTok > 0 || outTok > 0) ? ("in " + inTok + " · out " + outTok + " tokens") : "";
        l.onDone(full.toString(), usage);
    }

    // ------------------------------------------------------------------ Google Gemini (native)
    private static String geminiRoot(String base) {
        String b = trimBase(base);
        if (b.endsWith("/v1beta")) b = b.substring(0, b.length() - 8);
        else if (b.endsWith("/v1")) b = b.substring(0, b.length() - 3);
        return b;
    }

    private static void runGemini(String base, String apiKey, String model, String system, JSONArray history, boolean vision, boolean stream,
                                  float temperature, int maxTokens, Call call, Listener l) throws Exception {
        String root = geminiRoot(base);
        String m = model.startsWith("models/") ? model.substring(7) : model;
        String url = root + "/v1beta/models/" + enc(m) + (stream ? ":streamGenerateContent?alt=sse" : ":generateContent");
        if (apiKey != null && !apiKey.isEmpty()) url += (url.contains("?") ? "&" : "?") + "key=" + enc(apiKey);
        JSONArray msgs = window(mainMessages(history), 24);
        JSONArray contents = new JSONArray();
        JSONArray currentParts = null;
        String currentRole = null;
        for (int i = 0; i < msgs.length(); i++) {
            JSONObject msg = msgs.optJSONObject(i);
            if (msg == null) continue;
            String role = "a".equals(msg.optString("r")) ? "model" : "user";
            String text = msg.optString("t", "");
            String img = msg.optString("img", "");
            JSONArray parts = new JSONArray();
            if ("user".equals(role) && !img.isEmpty() && vision) {
                JSONObject inline = new JSONObject().put("mime_type", "image/jpeg").put("data", img);
                parts.put(new JSONObject().put("inline_data", inline));
            }
            if (!text.trim().isEmpty() || ("user".equals(role) && img.isEmpty())) {
                parts.put(new JSONObject().put("text", text));
            }
            if (parts.length() == 0) continue;
            if (currentRole != null && currentRole.equals(role)) {
                for (int k = 0; k < parts.length(); k++) currentParts.put(parts.opt(k));
            } else {
                currentParts = new JSONArray();
                currentRole = role;
                for (int k = 0; k < parts.length(); k++) currentParts.put(parts.opt(k));
                contents.put(new JSONObject().put("role", role).put("parts", currentParts));
            }
        }
        JSONObject gen = new JSONObject();
        gen.put("temperature", temperature);
        gen.put("maxOutputTokens", maxTokens);
        JSONObject body = new JSONObject();
        body.put("contents", contents);
        body.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", system))));
        body.put("generationConfig", gen);

        HttpURLConnection c = open(url, "POST", apiKey, "gemini", call);
        c.setRequestProperty("Accept", stream ? "text/event-stream" : "application/json");
        writeBody(c, body.toString());
        int code = c.getResponseCode();
        if (code < 200 || code >= 300) throw new ApiException(httpError(code, readAll(c.getErrorStream())));
        if (!stream) {
            String all = readAll(c.getInputStream());
            c.disconnect();
            JSONObject rootJ = new JSONObject(all);
            if (rootJ.has("error")) throw new ApiException(errorFrom(rootJ));
            String text = geminiText(rootJ);
            if (text.trim().isEmpty()) throw new ApiException(geminiEmptyReason(rootJ));
            l.onDelta(text);
            l.onDone(text, geminiUsage(rootJ.optJSONObject("usageMetadata")));
            return;
        }
        BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
        StringBuilder full = new StringBuilder();
        String usage = "";
        String line;
        while ((line = br.readLine()) != null) {
            if (call.isCancelled()) break;
            line = line.trim();
            if (!line.startsWith("data:")) continue;
            String data = line.substring(5).trim();
            if (data.isEmpty() || "[DONE]".equals(data)) continue;
            JSONObject j;
            try {
                j = new JSONObject(data);
            } catch (Exception parse) {
                continue;
            }
            if (j.has("error")) throw new ApiException(errorFrom(j));
            JSONObject um = j.optJSONObject("usageMetadata");
            if (um != null) usage = geminiUsage(um);
            String piece = geminiText(j);
            if (!piece.isEmpty()) {
                full.append(piece);
                l.onDelta(full.toString());
            } else if (j.has("promptFeedback")) {
                String reason = geminiBlockReason(j);
                if (!reason.isEmpty()) throw new ApiException("Gemini ne request block kar di: " + reason);
            }
        }
        br.close();
        c.disconnect();
        if (full.length() == 0 && !call.isCancelled()) throw new ApiException("Model ne khali jawab diya. Dobara try karein.");
        l.onDone(full.toString(), usage);
    }

    private static String geminiText(JSONObject root) {
        StringBuilder sb = new StringBuilder();
        JSONArray cands = root.optJSONArray("candidates");
        if (cands == null) return "";
        for (int i = 0; i < cands.length(); i++) {
            JSONObject cand = cands.optJSONObject(i);
            if (cand == null) continue;
            JSONObject content = cand.optJSONObject("content");
            if (content == null) continue;
            JSONArray parts = content.optJSONArray("parts");
            if (parts == null) continue;
            for (int k = 0; k < parts.length(); k++) {
                JSONObject part = parts.optJSONObject(k);
                if (part == null) continue;
                if (part.has("thought") && part.optBoolean("thought")) continue;
                String t = part.optString("text", "");
                if (!t.isEmpty()) sb.append(t);
            }
        }
        return sb.toString();
    }

    private static String geminiBlockReason(JSONObject root) {
        JSONArray cands = root.optJSONArray("candidates");
        if (cands != null) {
            for (int i = 0; i < cands.length(); i++) {
                JSONObject cand = cands.optJSONObject(i);
                if (cand != null && !cand.optString("finishReason", "").isEmpty() && !"STOP".equals(cand.optString("finishReason"))) {
                    return cand.optString("finishReason");
                }
            }
        }
        JSONObject pf = root.optJSONObject("promptFeedback");
        if (pf != null) return pf.optString("blockReason", "");
        return "";
    }

    private static String geminiEmptyReason(JSONObject root) {
        String r = geminiBlockReason(root);
        if (!r.isEmpty()) return "Gemini ne jawab nahi diya (" + r + "). Prompt badal kar try karein.";
        return "Model ne khali jawab diya. Dobara try karein.";
    }

    private static String geminiUsage(JSONObject u) {
        if (u == null) return "";
        long in = u.optLong("promptTokenCount", 0), out = u.optLong("candidatesTokenCount", 0);
        if (in == 0 && out == 0) return "";
        return "in " + in + " · out " + out + " tokens";
    }

    // ------------------------------------------------------------------ HTTP helpers
    private static HttpURLConnection open(String url, String method, String key, String kind, Call call) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        call.conn = c;
        c.setRequestMethod(method);
        c.setConnectTimeout(30000);
        c.setReadTimeout(90000);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("User-Agent", "OnlyPK-AutoReply/2.0 Android");
        if ("anthropic".equals(kind)) {
            if (key != null && !key.isEmpty()) c.setRequestProperty("x-api-key", key);
            c.setRequestProperty("anthropic-version", ANTHROPIC_VERSION);
        } else if ("openai".equals(kind)) {
            if (key != null && !key.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + key);
        }
        c.setDoInput(true);
        return c;
    }

    private static void writeBody(HttpURLConnection c, String json) throws Exception {
        c.setDoOutput(true);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        c.setFixedLengthStreamingMode(bytes.length);
        OutputStream os = c.getOutputStream();
        os.write(bytes);
        os.flush();
        os.close();
    }

    private static String readAll(InputStream in) {
        if (in == null) return "";
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            int guard = 0;
            while ((line = br.readLine()) != null && guard < 2000) {
                sb.append(line).append('\n');
                guard++;
            }
            br.close();
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private static String errorFrom(JSONObject root) {
        Object err = root.opt("error");
        if (err instanceof JSONObject) {
            JSONObject e = (JSONObject) err;
            String m = e.optString("message", "");
            if (m.isEmpty()) m = e.toString();
            return m;
        }
        if (err instanceof String) return (String) err;
        return root.optString("message", "Unknown error");
    }

    private static String parseErrorBody(String body) {
        if (body == null) return "";
        try {
            JSONObject j = new JSONObject(body);
            return errorFrom(j);
        } catch (Throwable ignored) {
        }
        String b = body.replaceAll("\\s+", " ").trim();
        return b.length() > 220 ? b.substring(0, 220) + "…" : b;
    }

    private static String httpError(int code, String body) {
        String detail = parseErrorBody(body);
        String extra = detail.isEmpty() ? "" : " (" + detail + ")";
        if (code == 400) return "Request error 400" + extra + " — model ID / base URL check karein.";
        if (code == 401) return "API key galat ya expire ho gayi (401). AI Providers me key update karein." + (detail.isEmpty() ? "" : " " + detail);
        if (code == 403) return "Access denied (403). Key me is model ki permission nahi hai." + (detail.isEmpty() ? "" : " " + detail);
        if (code == 404) return "Endpoint ya model nahi mila (404). Model ID aur Base URL check karein." + (detail.isEmpty() ? "" : " " + detail);
        if (code == 429) return "Rate limit ya quota khatam (429). Thodi der baad try karein ya provider plan check karein." + (detail.isEmpty() ? "" : " " + detail);
        if (code >= 500) return "Provider server error (" + code + "). Baad me try karein." + (detail.isEmpty() ? "" : " " + detail);
        return "Model error (" + code + ")" + (detail.isEmpty() ? "" : ": " + detail);
    }

    private static String usage(JSONObject u, String inK, String outK) {
        if (u == null) return "";
        long i = u.optLong(inK, 0), o = u.optLong(outK, 0);
        if (i == 0 && o == 0) return "";
        return "in " + i + " · out " + o + " tokens";
    }

    private static String noChoicesMessage(JSONObject root) {
        if (root.has("error")) return errorFrom(root);
        return "Provider ne koi jawab nahi bheja.";
    }

    // ------------------------------------------------------------------ blocking reply with failover
    /** Blocking call — run on a worker thread. Tries primary, then fallback, then any other configured provider. */
    public static ReplyOutcome replySync(AiStore st, JSONArray history, String system, int maxChars) {
        ReplyOutcome out = new ReplyOutcome();
        List<String> candidates = new ArrayList<String>();
        String primary = st.primaryId();
        if (!primary.isEmpty() && st.isConfigured(primary)) candidates.add(primary);
        String fb = st.fallbackId();
        if (!fb.isEmpty() && !candidates.contains(fb) && st.isConfigured(fb)) candidates.add(fb);
        JSONArray ps = st.providers();
        for (int i = 0; i < ps.length(); i++) {
            JSONObject o = ps.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id");
            if (!id.isEmpty() && !candidates.contains(id) && st.isConfigured(id)) candidates.add(id);
        }
        if (candidates.isEmpty()) {
            out.error = "Koi AI provider configured nahi hai. AI Providers me key aur model add karein.";
            return out;
        }
        StringBuilder errors = new StringBuilder();
        int idx = 0;
        for (String id : candidates) {
            JSONObject provider = st.provider(id);
            String key = st.providerKey(id);
            String model = provider.optString("model", "").trim();
            String lastErr = "";
            for (int attempt = 0; attempt < 2; attempt++) {
                final String[] text = new String[]{""};
                final String[] usageStr = new String[]{""};
                final String[] err = new String[]{null};
                Call call = new Call();
                try {
                    execute(provider, key, null, history, system, st.temperature(), st.maxTokens(), true, call, new Listener() {
                        @Override
                        public void onDelta(String full) {
                        }

                        @Override
                        public void onDone(String full, String usage) {
                            text[0] = full;
                            usageStr[0] = usage == null ? "" : usage;
                        }

                        @Override
                        public void onError(String message) {
                            err[0] = message;
                        }
                    });
                } catch (Throwable t) {
                    err[0] = friendly(t);
                }
                if (err[0] == null && text[0] != null && !text[0].trim().isEmpty()) {
                    out.ok = true;
                    out.text = text[0].trim();
                    out.providerId = id;
                    out.providerName = st.providerName(id);
                    out.model = model;
                    out.usage = usageStr[0];
                    out.failover = idx > 0;
                    int[] tok = parseUsage(usageStr[0]);
                    st.recordSuccess(id, tok[0], tok[1]);
                    if (idx > 0) st.recordFailover();
                    return out;
                }
                lastErr = err[0] != null ? err[0] : "Model ne khali jawab diya.";
                if (attempt == 0 && isRetryMessage(lastErr)) {
                    try {
                        Thread.sleep(700);
                    } catch (InterruptedException ignored) {
                    }
                    continue;
                }
                break;
            }
            st.recordFailure(id, lastErr);
            if (errors.length() > 0) errors.append(" | ");
            errors.append(st.providerName(id)).append(": ").append(lastErr);
            idx++;
        }
        out.error = errors.length() == 0 ? "AI reply fail ho gaya." : errors.toString();
        if (out.error.length() > 400) out.error = out.error.substring(0, 400) + "…";
        return out;
    }

    private static boolean isRetryMessage(String msg) {
        if (msg == null) return false;
        return msg.contains("timeout") || msg.contains("Timeout") || msg.contains("Network problem")
                || msg.contains("server error (5") || msg.contains("Rate limit") || msg.contains("Internet ya server");
    }

    public static int[] parseUsage(String usage) {
        int in = 0, out = 0;
        if (usage == null) return new int[]{0, 0};
        Matcher a = USAGE_IN.matcher(usage);
        if (a.find()) {
            try {
                in = Integer.parseInt(a.group(1));
            } catch (Exception ignored) {
            }
        }
        Matcher b = USAGE_OUT.matcher(usage);
        if (b.find()) {
            try {
                out = Integer.parseInt(b.group(1));
            } catch (Exception ignored) {
            }
        }
        return new int[]{in, out};
    }

    // ------------------------------------------------------------------ model discovery & connection test
    /** Blocking network call — run on a worker thread. Returns discovered model ids. */
    public static List<String> listModels(JSONObject provider, String key) throws Exception {
        String kind = provider.optString("kind", "openai");
        String base = trimBase(provider.optString("baseUrl", ""));
        if (base.isEmpty()) throw new ApiException("Base URL set nahi hai.");
        List<String> out = new ArrayList<String>();
        if ("gemini".equals(kind)) {
            String root = geminiRoot(base);
            String url = root + "/v1beta/models" + (key != null && !key.isEmpty() ? "?key=" + enc(key) + "&pageSize=200" : "?pageSize=200");
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("GET");
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new ApiException(httpError(code, readAll(c.getErrorStream())));
            JSONObject rootJ = new JSONObject(readAll(c.getInputStream()));
            c.disconnect();
            JSONArray arr = rootJ.optJSONArray("models");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject m = arr.optJSONObject(i);
                    if (m == null) continue;
                    JSONArray methods = m.optJSONArray("supportedGenerationMethods");
                    boolean ok = methods == null;
                    if (methods != null) {
                        for (int k = 0; k < methods.length(); k++) {
                            if ("generateContent".equals(methods.optString(k))) ok = true;
                        }
                    }
                    if (!ok) continue;
                    String name = m.optString("name", "");
                    if (name.startsWith("models/")) name = name.substring(7);
                    if (!name.isEmpty()) out.add(name);
                }
            }
        } else {
            String b = base;
            if (b.endsWith("/chat/completions")) b = b.substring(0, b.length() - "/chat/completions".length());
            String url;
            if ("anthropic".equals(kind)) {
                url = b.endsWith("/v1") ? b + "/models?limit=100" : b + "/v1/models?limit=100";
            } else {
                url = b + "/models";
            }
            HttpURLConnection c = open(url, "GET", key, kind, new Call());
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new ApiException(httpError(code, readAll(c.getErrorStream())));
            String body = readAll(c.getInputStream());
            c.disconnect();
            JSONObject rootJ = new JSONObject(body);
            if (rootJ.has("error")) throw new ApiException(errorFrom(rootJ));
            JSONArray arr = rootJ.optJSONArray("data");
            if (arr == null) arr = rootJ.optJSONArray("models");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    Object item = arr.opt(i);
                    String id = "";
                    if (item instanceof JSONObject) id = ((JSONObject) item).optString("id", ((JSONObject) item).optString("name", ""));
                    else if (item instanceof String) id = (String) item;
                    if (!id.isEmpty() && !out.contains(id)) out.add(id);
                }
            }
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** Blocking connection test (worker thread): tries model discovery, falls back to a tiny ping. */
    public static String testConnection(AiStore st, String providerId) {
        JSONObject p = st.provider(providerId);
        String key = st.providerKey(providerId);
        try {
            List<String> models = listModels(p, key);
            if (!models.isEmpty()) {
                st.recordSuccess(providerId, 0, 0);
                return "Connected ✓ " + models.size() + " models mile.";
            }
            return "Connected ✓ (models list khali hai — model ID manually daalein)";
        } catch (Throwable first) {
            String kind = p.optString("kind", "openai");
            String base = trimBase(p.optString("baseUrl", ""));
            String model = p.optString("model", "");
            if (model.trim().isEmpty() || base.isEmpty()) {
                String msg = "Fail: " + friendly(first);
                st.recordFailure(providerId, msg);
                return msg;
            }
            JSONArray hist = new JSONArray();
            try {
                hist.put(new JSONObject().put("r", "u").put("t", "Reply with the single word: ok").put("ts", System.currentTimeMillis()));
            } catch (Exception ignored) {
            }
            final String[] text = new String[]{null};
            final String[] err = new String[]{null};
            try {
                execute(p, key, model, hist, "You are a connection test. Reply only: ok", 0f, 16, true, new Call(), new Listener() {
                    @Override
                    public void onDelta(String full) {
                    }

                    @Override
                    public void onDone(String full, String usage) {
                        text[0] = full;
                    }

                    @Override
                    public void onError(String message) {
                        err[0] = message;
                    }
                });
            } catch (Throwable t) {
                err[0] = friendly(t);
            }
            if (text[0] != null && !text[0].trim().isEmpty()) {
                st.recordSuccess(providerId, 0, 0);
                return "Connected ✓ Model jawab de raha hai.";
            }
            String msg = "Fail: " + (err[0] != null ? err[0] : friendly(first));
            st.recordFailure(providerId, msg);
            return msg;
        }
    }
}
