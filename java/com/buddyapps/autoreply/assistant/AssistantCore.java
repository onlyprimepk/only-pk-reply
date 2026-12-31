package com.buddyapps.autoreply.assistant;

import android.content.Context;

import com.buddyapps.autoreply.ReplyEngine;
import com.buddyapps.autoreply.ai.AiClient;
import com.buddyapps.autoreply.ai.AiStore;
import com.buddyapps.autoreply.data.ConversationStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shared AI chat brain for the floating assistant dashboard and voice commands.
 * Reuses the existing AiStore (providers, keys, models, personality, memory)
 * and ConversationStore — no duplicate AI stack.
 */
public final class AssistantCore {
    public static final String CONV_KEY = "assistant_main";
    private static final ExecutorService EXEC = Executors.newCachedThreadPool();

    private AssistantCore() {
    }

    public static void ask(final Context ctx, final String question, final boolean speakOut) {
        final Context app = ctx.getApplicationContext();
        AssistantVoice.get(app).stopSpeaking();
        final String q = question == null ? "" : question.trim();
        if (q.isEmpty()) return;
        AssistantBus.state("thinking");
        ConversationStore.append(app, CONV_KEY, "u", q);

        QuickCommands.Result cmd = QuickCommands.run(app, q);
        if (cmd.handled) {
            ConversationStore.append(app, CONV_KEY, "a", cmd.message);
            emitTurn(q, cmd.message, "Quick command", "");
            if (cmd.speak && speakOut) {
                AssistantVoice.get(app).speak(cmd.message, new AssistantStore(app).languagePref(), null);
            } else {
                AssistantBus.state("idle");
            }
            return;
        }

        EXEC.execute(new Runnable() {
            @Override public void run() {
                AiStore st = new AiStore(app);
                AssistantStore as = new AssistantStore(app);
                String answer;
                String source;
                if (st.activeAiReady()) {
                    try {
                        int turns = st.contextEnabled() ? st.memoryTurns() : 0;
                        JSONArray msgs = ConversationStore.historyForAi(app, CONV_KEY, turns);
                        // memoryTurns=0/context-off must still include the current question.
                        boolean hasCurrent = false;
                        for (int i = Math.max(0, msgs.length() - 2); i < msgs.length(); i++) {
                            JSONObject m = msgs.optJSONObject(i);
                            if (m != null && "u".equals(m.optString("r")) && q.equals(m.optString("t"))) {
                                hasCurrent = true;
                                break;
                            }
                        }
                        if (!hasCurrent) {
                            JSONObject current = new JSONObject();
                            current.put("r", "u");
                            current.put("t", q);
                            msgs.put(current);
                        }
                        AiClient.ReplyOutcome out = AiClient.replySync(st, msgs, st.jarvisSystemPrompt(), Math.min(st.maxChars(), 500));
                        if (out.ok) {
                            answer = ReplyEngine.normalizeReply(out.text, 500);
                            source = "AI · " + out.providerName + (out.failover ? " (fallback)" : "");
                        } else {
                            answer = "AI se jawab nahi mila: " + out.error;
                            source = "Error";
                            AssistantBus.state("error");
                        }
                    } catch (Throwable t) {
                        answer = "Error: " + t.getMessage();
                        source = "Error";
                        AssistantBus.state("error");
                    }
                } else {
                    answer = "Koi AI provider configured nahi hai. Dashboard me 'AI Providers' khol kar API key aur model add karein.";
                    source = "Setup needed";
                    AssistantBus.state("error");
                }
                if (answer.isEmpty()) answer = "Kuch keh nahi paaya, dobara try karein.";
                ConversationStore.append(app, CONV_KEY, "a", answer);
                emitTurn(q, answer, source, st.effectiveAiLabel());
                if (!"Error".equals(source) && as.emotionDetection()) {
                    String[] em = AssistantBridge.emotionFor(answer);
                    as.setReaction(em[0], em[1], "Assistant chat · " + source);
                    AssistantBus.reaction(em[0], em[1], answer);
                    AssistantBus.state(em[0]);
                }
                if (speakOut && as.voiceEnabled() && !"Error".equals(source)) {
                    AssistantVoice.get(app).speak(answer, as.languagePref(), null);
                } else if (!"Error".equals(source)) {
                    AssistantBus.state("idle");
                }
            }
        });
    }

    private static void emitTurn(String q, String a, String source, String model) {
        try {
            JSONObject j = new JSONObject();
            j.put("q", q);
            j.put("a", a);
            j.put("source", source);
            j.put("model", model);
            AssistantBus.emit(AssistantBus.EVENT_TRANSCRIPT, j.toString());
        } catch (Throwable ignored) {
        }
        AssistantBus.log("💬 " + (q.length() > 60 ? q.substring(0, 60) + "…" : q) + " → "
                + (a.length() > 90 ? a.substring(0, 90) + "…" : a));
    }
}
