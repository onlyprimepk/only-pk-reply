package com.buddyapps.autoreply;

import android.content.Context;

import com.buddyapps.autoreply.ai.AiClient;
import com.buddyapps.autoreply.ai.AiStore;
import com.buddyapps.autoreply.data.ContactRules;
import com.buddyapps.autoreply.data.ConversationStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The AI auto-reply pipeline (Phase 6):
 * app switch -> content/safety check -> stopped-conversation check -> contact rules
 * -> language detect -> conversation memory -> selected AI provider (primary + fallback)
 * or template fallback -> reply normalise/safety/no-repeat check.
 * Pure decision logic; actual sending is done by AutoReplyService / ApprovalReceiver,
 * and the in-app Simulator calls decide() directly for testing without a real message.
 */
public final class ReplyBrain {
    public static final String ACTION_SEND = "send";
    public static final String ACTION_SKIP = "skip";
    public static final String SOURCE_AI = "AI";
    public static final String SOURCE_TEMPLATE = "Template";

    private ReplyBrain() {
    }

    public static final class Result {
        public String action = ACTION_SKIP;
        public String reply = "";
        public String source = "";
        public String reason = "";
        public String lang = "english";
        public String provider = "";
        public String error = "";
    }

    /**
     * @param convKey   conversation key used for memory / stop state (null for one-off tests)
     * @param chatTitle optional group / conversation title used for contact-rule matching
     */
    public static Result decide(Context ctx, String pkg, String sender, String text, String convKey, String chatTitle) {
        Result r = new Result();
        String incoming = text == null ? "" : text.trim();
        String from = sender == null ? "" : sender.trim();
        String context = incoming.isEmpty() ? from : incoming;
        if (context.isEmpty()) {
            r.reason = "Message khali hai";
            return r;
        }

        String app = ReplyEngine.appLabel(pkg);
        AiStore store = new AiStore(ctx);

        // Per-app switch (Settings > auto-reply kin apps par). OFF means no reply, not even a template.
        if (!store.appEnabled(ReplyEngine.appKey(pkg))) {
            r.reason = app + " par auto-reply OFF hai (Settings me switch ON karein)";
            return r;
        }

        if (ReplyEngine.isSensitive(context)) {
            r.lang = ReplyEngine.detectLanguage(context, from);
            r.reason = "Sensitive content (OTP / bank / password / emergency) — skip";
            return r;
        }

        // User stopped this conversation: never reply, but keep the incoming message in memory
        // so the AI has full context if the user resumes later.
        if (convKey != null && ConversationStore.isStopped(ctx, convKey)) {
            r.lang = ReplyEngine.detectLanguage(context, from);
            if (!convKey.contains("::sim::") && !incoming.isEmpty()) {
                ConversationStore.append(ctx, convKey, "u", incoming);
            }
            r.reason = "Conversation stopped hai (dashboard me Resume dabayein)";
            return r;
        }

        if (ContactRules.isBlocked(ctx, from, chatTitle)) {
            r.reason = "Blocked contact (" + from + ")";
            return r;
        }

        if (store.onlyAllowed() && !ContactRules.isAllowed(ctx, from, chatTitle)) {
            r.reason = "Only allowed contacts mode — sender list me nahi hai (" + from + ")";
            return r;
        }

        String lang = ReplyEngine.detectLanguage(context, from);
        r.lang = lang;
        String lastAssistant = convKey == null ? "" : ConversationStore.lastAssistantText(ctx, convKey);

        if (store.aiEnabled() && store.activeAiReady()) {
            try {
                int turns = store.contextEnabled() ? store.memoryTurns() : 0;
                JSONArray history = ConversationStore.historyForAi(ctx, convKey, turns);
                JSONArray msgs = new JSONArray();
                for (int i = 0; i < history.length(); i++) msgs.put(history.opt(i));
                JSONObject userMsg = new JSONObject();
                userMsg.put("r", "u");
                userMsg.put("t", incoming.isEmpty() ? "(sender ne sirf naam bheja)" : incoming);
                userMsg.put("ts", System.currentTimeMillis());
                msgs.put(userMsg);

                String system = store.replySystemPrompt(app, from, lang);
                String lastErr = "";
                // Second attempt only when the model repeats its previous reply or produces
                // something unusable — network failures are already retried inside AiClient.
                for (int attempt = 0; attempt < 2; attempt++) {
                    String sys = attempt == 0 ? system
                            : system + " IMPORTANT: Your last draft was repeated or unusable. Write a fresh, different reply that moves the conversation forward; never repeat any earlier reply word-for-word.";
                    AiClient.ReplyOutcome out = AiClient.replySync(store, msgs, sys, store.maxChars());
                    if (!out.ok) {
                        lastErr = out.error;
                        break;
                    }
                    String norm = ReplyEngine.normalizeReply(out.text, store.maxChars());
                    if (norm.isEmpty() || ReplyEngine.isSensitive(norm)) {
                        lastErr = "AI reply safety check me ruk gaya";
                        continue;
                    }
                    if (!lastAssistant.isEmpty() && norm.equalsIgnoreCase(lastAssistant.trim())) {
                        lastErr = "AI ne pichhla jawab repeat kiya";
                        continue;
                    }
                    r.action = ACTION_SEND;
                    r.reply = norm;
                    r.source = SOURCE_AI + " · " + out.providerName + (out.failover ? " (fallback)" : "");
                    r.provider = out.providerName;
                    r.error = "";
                    return r;
                }
                r.error = lastErr;
            } catch (JSONException e) {
                r.error = "Prompt banane me error: " + e.getMessage();
            } catch (Throwable t) {
                r.error = "AI error: " + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
            }
        }

        // Template fallback (AI off, not configured, or failed). Alternate wording so the
        // same busy line is not sent twice in a row.
        int variant = ConversationStore.assistantCount(ctx, convKey) % 2;
        String tpl = ReplyEngine.replyFor(lang, variant);
        if (!lastAssistant.isEmpty() && tpl.equalsIgnoreCase(lastAssistant.trim())) {
            tpl = ReplyEngine.replyFor(lang, 1 - variant);
        }
        r.action = ACTION_SEND;
        r.reply = tpl;
        r.source = SOURCE_TEMPLATE + (r.error.isEmpty() ? "" : " (AI fail: " + shortErr(r.error) + ")");
        return r;
    }

    private static String shortErr(String e) {
        if (e == null) return "";
        String t = e.trim();
        return t.length() > 120 ? t.substring(0, 120) + "…" : t;
    }
}
