package com.buddyapps.autoreply;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.buddyapps.autoreply.ai.AiClient;
import com.buddyapps.autoreply.ai.AiStore;
import com.buddyapps.autoreply.data.ConversationStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/** In-app AI test chat: talk to the configured provider with personality + memory; optional TTS. */
public class ChatActivity extends Activity {
    private static final String TEST_KEY = "test_chat";
    private Ui ui;
    private AiStore store;
    private LinearLayout messagesBox;
    private ScrollView scroll;
    private EditText input;
    private TextView sendBtn;
    private TextView meta;
    private AiClient.Call activeCall;
    private boolean busy = false;

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String pendingSpeak;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        ui = new Ui(this);
        store = new AiStore(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(ui.dp(16), ui.dp(22), ui.dp(16), ui.dp(12));
        setContentView(root);

        root.addView(ui.topBar("AI Chat", "Provider, personality aur memory test karein"));
        meta = ui.text("", 12f, Ui.SUB, false);
        meta.setPadding(ui.dp(2), ui.dp(10), ui.dp(2), ui.dp(8));
        root.addView(meta, ui.matchWrap());

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        messagesBox = new LinearLayout(this);
        messagesBox.setOrientation(LinearLayout.VERTICAL);
        messagesBox.setPadding(0, ui.dp(4), 0, ui.dp(8));
        scroll.addView(messagesBox, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.BOTTOM);

        input = new EditText(this);
        input.setHint("Message likhein… (Hinglish / Hindi / English / Nepali)");
        input.setHintTextColor(Color.parseColor("#6B7686"));
        input.setTextColor(Ui.TEXT);
        input.setTextSize(15f);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMaxLines(4);
        input.setMinHeight(ui.dp(48));
        input.setBackground(ui.outline(Ui.CARD_2, Ui.STROKE, 16, 1f));
        input.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inputRow.addView(input, ilp);

        sendBtn = ui.button("Send", Ui.ACCENT, Color.WHITE, 14, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                send();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(48));
        blp.leftMargin = ui.dp(8);
        inputRow.addView(sendBtn, blp);
        root.addView(inputRow, ui.matchWrap());

        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brlp = ui.matchWrap();
        brlp.topMargin = ui.dp(8);
        bottomRow.addView(ui.outlineButton("Clear chat", Color.parseColor("#55EF4444"), Color.parseColor("#F19A9A"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ConversationStore.clearHistory(ChatActivity.this, TEST_KEY);
                renderAll();
                ui.toast("Test chat clear ho gayi");
            }
        }));
        View sp = new View(this);
        bottomRow.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        CheckBox speak = new CheckBox(this);
        speak.setText("Speak replies (TTS)");
        speak.setTextColor(Ui.SUB);
        speak.setTextSize(12.5f);
        speak.setChecked(store.ttsEnabled());
        speak.setOnCheckedChangeListener((b, v) -> store.setTtsEnabled(v));
        bottomRow.addView(speak);
        root.addView(bottomRow, brlp);

        if (!store.ttsEnabled()) {
            // init TTS lazily when the user enables it in the checkbox listener below
        }
        speak.setOnCheckedChangeListener((b, v) -> {
            store.setTtsEnabled(v);
            if (v) ensureTts();
        });

        renderAll();
        refreshMeta();
    }

    private void refreshMeta() {
        String label = store.effectiveAiLabel();
        meta.setText("Using: " + label + " · Personality: " + store.personality() + " · Memory: " + store.memoryTurns() + " turns");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store != null) {
            store = new AiStore(this);
            if (meta != null) refreshMeta();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (activeCall != null) activeCall.cancel();
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Throwable ignored) {
            }
        }
    }

    private void renderAll() {
        messagesBox.removeAllViews();
        JSONArray hist = ConversationStore.history(this, TEST_KEY);
        if (hist.length() == 0) {
            TextView hello = ui.text("Namaste! 👋 Main Only PK AI hoon. Yahan aap apne configured AI provider se baat karke test kar sakte hain — auto-reply isi engine, personality aur memory ko use karta hai.", 13.5f, Ui.SUB, false);
            hello.setLineSpacing(ui.dp(2), 1f);
            hello.setPadding(ui.dp(4), ui.dp(12), ui.dp(4), ui.dp(4));
            messagesBox.addView(hello, ui.matchWrap());
            return;
        }
        for (int i = 0; i < hist.length(); i++) {
            JSONObject m = hist.optJSONObject(i);
            if (m == null) continue;
            addBubble(m.optString("t", ""), "a".equals(m.optString("r", "u")), false);
        }
        scrollDown();
    }

    private TextView addBubble(String text, boolean isUser, boolean error) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, ui.dp(4), 0, ui.dp(4));
        row.setGravity(isUser ? Gravity.END : Gravity.START);

        TextView bubble = ui.text(text, 14.5f, error ? Color.parseColor("#F5B5B5") : (isUser ? Color.WHITE : Ui.TEXT), false);
        bubble.setLineSpacing(ui.dp(2), 1f);
        bubble.setTextIsSelectable(true);
        if (isUser) {
            bubble.setBackground(ui.fill(Ui.ACCENT, 16));
        } else if (error) {
            bubble.setBackground(ui.outline(Color.parseColor("#2A1618"), Color.parseColor("#66EF4444"), 16, 1f));
        } else {
            bubble.setBackground(ui.outline(Ui.CARD, Ui.STROKE, 16, 1f));
        }
        bubble.setPadding(ui.dp(13), ui.dp(10), ui.dp(13), ui.dp(10));
        int maxW = Math.round(getResources().getDisplayMetrics().widthPixels * 0.82f);
        bubble.setMaxWidth(maxW);
        row.addView(bubble, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        messagesBox.addView(row, ui.matchWrap());
        scrollDown();
        return bubble;
    }

    private void scrollDown() {
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    private void send() {
        if (busy) {
            ui.toast("Reply aa raha hai… thoda intezaar karein");
            return;
        }
        final String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        store = new AiStore(this);
        String providerId = pickProvider(store);
        if (providerId.isEmpty()) {
            addBubble("Koi AI provider configured nahi hai. Pehle AI Providers screen me API key aur model add karein (ya local provider set karein).", false, true);
            return;
        }
        input.setText("");
        ConversationStore.append(this, TEST_KEY, "u", text);
        addBubble(text, true, false);

        final TextView typing = addBubble("Soch raha hoon…", false, false);
        busy = true;
        sendBtn.setAlpha(0.5f);

        int turns = store.contextEnabled() ? Math.max(store.memoryTurns(), 12) : 0;
        JSONArray history = ConversationStore.historyForAi(this, TEST_KEY, turns);
        String system = store.chatSystemPrompt();
        final String[] lastError = new String[]{null};

        activeCall = AiClient.stream(store, providerId, history, system, new AiClient.Listener() {
            @Override
            public void onDelta(String full) {
                if (full == null || full.trim().isEmpty()) return;
                typing.setText(full);
                scrollDown();
            }

            @Override
            public void onDone(final String full, String usage) {
                busy = false;
                sendBtn.setAlpha(1f);
                String clean = full == null ? "" : full.trim();
                if (clean.isEmpty()) {
                    typing.setText("Model ne khali jawab diya. Dobara try karein.");
                    typing.setTextColor(Color.parseColor("#F5B5B5"));
                    return;
                }
                // remove typing bubble and store the final answer
                View bubbleRow = (View) typing.getParent();
                messagesBox.removeView(bubbleRow);
                ConversationStore.append(ChatActivity.this, TEST_KEY, "a", clean);
                addBubble(clean, false, false);
                if (store.ttsEnabled()) speak(clean);
                refreshMeta();
            }

            @Override
            public void onError(String message) {
                busy = false;
                sendBtn.setAlpha(1f);
                lastError[0] = message;
                typing.setText("Error: " + message);
                typing.setTextColor(Color.parseColor("#F5B5B5"));
                // remove the failed user message from memory so retry doesn't duplicate context
                ConversationStore.removeLastIfRole(ChatActivity.this, TEST_KEY, "u");
                scrollDown();
                refreshMeta();
            }
        });
    }

    private String pickProvider(AiStore st) {
        String primary = st.primaryId();
        if (st.isConfigured(primary)) return primary;
        String fb = st.fallbackId();
        if (!fb.isEmpty() && st.isConfigured(fb)) return fb;
        JSONArray ps = st.providers();
        for (int i = 0; i < ps.length(); i++) {
            JSONObject o = ps.optJSONObject(i);
            if (o != null && st.isConfigured(o.optString("id"))) return o.optString("id");
        }
        return "";
    }

    // ---------------------------------------------------------------- TTS
    private void ensureTts() {
        if (tts != null) return;
        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                ttsReady = status == TextToSpeech.SUCCESS;
                if (ttsReady && pendingSpeak != null) {
                    String p = pendingSpeak;
                    pendingSpeak = null;
                    speak(p);
                } else if (!ttsReady) {
                    ui.toast("TTS engine available nahi hai");
                }
            }
        });
    }

    private void speak(String text) {
        if (!store.ttsEnabled() || text == null || text.trim().isEmpty()) return;
        if (tts == null || !ttsReady) {
            pendingSpeak = text;
            ensureTts();
            return;
        }
        try {
            String lang = ReplyEngine.detectLanguage(text, "");
            Locale loc;
            if ("hindi".equals(lang) || "hinglish".equals(lang)) loc = new Locale("hi", "IN");
            else if ("nepali".equals(lang) || "nepali_roman".equals(lang)) loc = new Locale("ne", "NP");
            else loc = Locale.US;
            int res = tts.setLanguage(loc);
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.US);
            }
            tts.setSpeechRate(1.0f);
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "onlypk-reply");
        } catch (Throwable ignored) {
        }
    }
}
