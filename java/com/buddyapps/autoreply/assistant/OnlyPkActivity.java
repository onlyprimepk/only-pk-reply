package com.buddyapps.autoreply.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.buddyapps.autoreply.MainActivity;
import com.buddyapps.autoreply.Ui;

import org.json.JSONObject;

/**
 * Dedicated full-screen "ONLY PK · JARVIS AI OPERATING SYSTEM" mode.
 * Central original animated character, live voice conversation, real RMS
 * waveform, multilingual controls and working action dock. Reuses the existing
 * AssistantCore / AssistantVoice / AssistantStore / AiStore stack.
 */
public class OnlyPkActivity extends Activity {
    private static final int REQ_MIC = 4381;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String KEY_CONTINUOUS = "continuous_conversation";

    private Ui ui;
    private AssistantStore as;
    private JarvisStageView stage;
    private AnimeAvatarView avatar;
    private TextView stateLabel;
    private TextView characterChip;
    private TextView languageChip;
    private TextView caption;
    private TextView micButton;
    private TextView speakButton;
    private TextView continuousButton;
    private TextView bubbleButton;

    private boolean speakReplies;
    private boolean pendingTurn = false;
    private Runnable resumeListen;

    private final AssistantBus.Listener bus = new AssistantBus.Listener() {
        @Override public void onEvent(final String type, final String payload) {
            MAIN.post(new Runnable() {
                @Override public void run() {
                    if (AssistantBus.EVENT_STATE.equals(type)) {
                        applyState(payload);
                    } else if (AssistantBus.EVENT_TRANSCRIPT.equals(type)) {
                        try {
                            JSONObject j = new JSONObject(payload);
                            String q = j.optString("q", "");
                            String a = j.optString("a", "");
                            String src = j.optString("source", "");
                            caption.setText(clip("You: " + q + "\nPK: " + a, 240));
                            pendingTurn = !"Error".equals(src);
                            applyState(AssistantVoice.isSpeaking() ? "speaking" : "thinking");
                        } catch (Throwable ignored) {
                        }
                    } else if (AssistantBus.EVENT_REACTION.equals(type)) {
                        try {
                            avatar.showReactionEmoji(new JSONObject(payload).optString("emoji", "😊"));
                        } catch (Throwable ignored) {
                        }
                    }
                }
            });
        }
    };

    public static void open(Context ctx) {
        Intent i = new Intent(ctx, OnlyPkActivity.class);
        if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Color.parseColor("#050814"));
        getWindow().setNavigationBarColor(Color.parseColor("#050814"));
        getWindow().setFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,
                android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        ui = new Ui(this);
        as = new AssistantStore(this);
        speakReplies = as.voiceEnabled();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#050814"));
        setContentView(root);

        stage = new JarvisStageView(this);
        root.addView(stage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout hud = new LinearLayout(this);
        hud.setOrientation(LinearLayout.VERTICAL);
        root.addView(hud, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        hud.addView(buildTopBar());
        hud.addView(buildChips());

        // spacer that lets the stage/avatar occupy the center of the screen
        View spacer = new View(this);
        hud.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));

        hud.addView(buildCaption());
        hud.addView(ui.space(8));
        hud.addView(buildDock());
        hud.addView(ui.space(10));

        // Center the avatar exactly on the stage's orbital center (0.41 * height)
        avatar = new AnimeAvatarView(this);
        avatar.configure(as.characterId(), as.animation(), as.lowPower());
        root.addView(avatar);
        root.post(new Runnable() {
            @Override public void run() {
                int h = root.getHeight();
                int w = root.getWidth();
                int size = Math.max(ui.dp(190), Math.min(w * 62 / 100, h * 28 / 100));
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size);
                lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                lp.topMargin = (int) (h * 0.41f - size / 2f);
                avatar.setLayoutParams(lp);
            }
        });

        AssistantBus.register(bus);
        applyState("idle");
        if (as.enabled() && AssistantActionReceiver.canOverlay(this)) AssistantOverlayService.refresh(this);
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(ui.dp(16), ui.dp(20), ui.dp(14), ui.dp(8));

        LinearLayout title = new LinearLayout(this);
        title.setOrientation(LinearLayout.VERTICAL);
        title.addView(ui.text("ONLY PK", 22f, Color.WHITE, true));
        title.addView(ui.text("JARVIS AI OPERATING SYSTEM", 9.5f, Color.parseColor("#38BDF8"), true));
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        bar.addView(iconBtn("⚙️", new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(OnlyPkActivity.this, AssistantSettingsActivity.class));
            }
        }));
        bar.addView(iconBtn("⌂", new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(OnlyPkActivity.this, MainActivity.class));
                finish();
            }
        }));
        bubbleButton = iconBtn(as.enabled() ? "🟢" : "⚪", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!AssistantActionReceiver.canOverlay(OnlyPkActivity.this)) {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Throwable ignored) { }
                    ui.toast("Overlay permission ON karke wapas aayein");
                    return;
                }
                as.setEnabled(!as.enabled());
                as.setHidden(false);
                if (as.enabled()) AssistantOverlayService.start(OnlyPkActivity.this);
                else AssistantOverlayService.stop(OnlyPkActivity.this);
                bubbleButton.setText(as.enabled() ? "🟢" : "⚪");
                ui.toast(as.enabled() ? "Floating character ON" : "Floating character OFF");
            }
        });
        bar.addView(bubbleButton);
        return bar;
    }

    private TextView iconBtn(String label, View.OnClickListener click) {
        TextView t = ui.outlineButton(label, Color.parseColor("#5538BDF8"), Ui.TEXT, click);
        t.setTextSize(14f);
        t.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = ui.dp(5);
        t.setLayoutParams(lp);
        return t;
    }

    private View buildChips() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(ui.dp(14), ui.dp(4), ui.dp(14), ui.dp(4));

        characterChip = hudChip(as.characterId(), new View.OnClickListener() {
            @Override public void onClick(View v) {
                String[] chars = AssistantStore.CHARACTERS;
                String cur = as.character();
                int next = 0;
                for (int i = 0; i < chars.length; i++) if (chars[i].equals(cur)) next = (i + 1) % chars.length;
                as.setStr(AssistantStore.KEY_CHARACTER, chars[next]);
                avatar.configure(as.characterId(), as.animation(), as.lowPower());
                stage.configure("idle", as.characterId(), as.lowPower());
                characterChip.setText(as.characterId());
                ui.toast("Character: " + chars[next]);
            }
        });
        row.addView(characterChip);

        languageChip = hudChip(as.languagePref(), new View.OnClickListener() {
            @Override public void onClick(View v) {
                String[] langs = AssistantStore.LANGUAGES;
                String cur = as.languagePref();
                int next = 0;
                for (int i = 0; i < langs.length; i++) if (langs[i].equals(cur)) next = (i + 1) % langs.length;
                as.setStr(AssistantStore.KEY_LANGUAGE, langs[next]);
                languageChip.setText(langs[next]);
                ui.toast("Language: " + langs[next]);
            }
        });
        row.addView(languageChip);

        stateLabel = hudChip("STATE · IDLE", null);
        stateLabel.setTypeface(null, Typeface.BOLD);
        row.addView(stateLabel);
        return row;
    }

    private TextView hudChip(String label, View.OnClickListener click) {
        TextView t = ui.chip(label, Color.parseColor("#DCF7FF"), Color.parseColor("#141E33"),
                Color.parseColor("#3A5678"));
        t.setTextSize(10.5f);
        t.setPadding(ui.dp(8), ui.dp(5), ui.dp(8), ui.dp(5));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = ui.dp(6);
        t.setLayoutParams(lp);
        if (click != null) t.setOnClickListener(click);
        return t;
    }

    private View buildCaption() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(ui.dp(18), 0, ui.dp(18), 0);
        LinearLayout card = ui.card();
        card.setBackground(ui.outline(Color.parseColor("#D60E172C"), Color.parseColor("#4B3A8AFA"), 16, 1f));
        card.setPadding(ui.dp(14), ui.dp(11), ui.dp(14), ui.dp(11));
        caption = ui.text("Tap the mic and talk to ONLY PK. Hindi, English, Hinglish, Bhojpuri, Nepali aur more.",
                13f, Ui.TEXT, false);
        caption.setLineSpacing(2f, 1.25f);
        card.addView(caption);
        wrap.addView(card, ui.matchWrap());
        return wrap;
    }

    private View buildDock() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(ui.dp(14), 0, ui.dp(14), 0);

        LinearLayout primary = new LinearLayout(this);
        primary.setOrientation(LinearLayout.HORIZONTAL);
        primary.setGravity(Gravity.CENTER_VERTICAL);
        primary.setWeightSum(3f);

        TextView stopBtn = ui.outlineButton("⏹ Stop", Color.parseColor("#EF4444"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { stopAll(); }
                });
        primary.addView(stopBtn, new LinearLayout.LayoutParams(0, ui.dp(52), 0.85f));

        micButton = ui.button("🎧  TALK", Color.parseColor("#0E7490"), Color.WHITE, 26,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { onMicTap(); }
                });
        micButton.setTextSize(15f);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ui.dp(56), 1.3f);
        mlp.leftMargin = ui.dp(8);
        mlp.rightMargin = ui.dp(8);
        primary.addView(micButton, mlp);

        speakButton = ui.outlineButton(speakReplies ? "🔊 Voice" : "🔇 Mute",
                Color.parseColor("#8B5CF6"), Ui.TEXT, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        speakReplies = !speakReplies;
                        as.setBool(AssistantStore.KEY_VOICE, speakReplies);
                        if (!speakReplies) AssistantVoice.get(OnlyPkActivity.this).stopSpeaking();
                        speakButton.setText(speakReplies ? "🔊 Voice" : "🔇 Mute");
                    }
                });
        primary.addView(speakButton, new LinearLayout.LayoutParams(0, ui.dp(52), 0.85f));
        wrap.addView(primary, ui.matchWrap());

        LinearLayout secondary = new LinearLayout(this);
        secondary.setOrientation(LinearLayout.HORIZONTAL);
        secondary.setGravity(Gravity.CENTER_HORIZONTAL);
        secondary.setPadding(0, ui.dp(10), 0, 0);

        continuousButton = hudChip(continuous() ? "🎙️ Continuous ON" : "🎙️ Continuous OFF",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        as.setBool(KEY_CONTINUOUS, !continuous());
                        continuousButton.setText(continuous() ? "🎙️ Continuous ON" : "🎙️ Continuous OFF");
                        ui.toast(continuous() ? "Live conversation ON" : "Tap mic for each turn");
                    }
                });
        secondary.addView(continuousButton);
        secondary.addView(hudChip("💬 Chat", new View.OnClickListener() {
            @Override public void onClick(View v) { AssistantActivity.open(OnlyPkActivity.this, AssistantActivity.TAB_CHAT, false); }
        }));
        secondary.addView(hudChip("👁️ Vision", new View.OnClickListener() {
            @Override public void onClick(View v) { AssistantActivity.open(OnlyPkActivity.this, AssistantActivity.TAB_VISION, false); }
        }));
        secondary.addView(hudChip("📁 Files", new View.OnClickListener() {
            @Override public void onClick(View v) { FilesActivity.open(OnlyPkActivity.this); }
        }));
        secondary.addView(hudChip("✨ More", new View.OnClickListener() {
            @Override public void onClick(View v) { AssistantActivity.open(OnlyPkActivity.this, AssistantActivity.TAB_REACTIONS, false); }
        }));
        android.widget.HorizontalScrollView scroller = new android.widget.HorizontalScrollView(this);
        scroller.addView(secondary);
        wrap.addView(scroller, ui.matchWrap());
        return wrap;
    }

    private boolean continuous() {
        return as.bool(KEY_CONTINUOUS, true);
    }

    private void onMicTap() {
        if (AssistantVoice.isListening()) {
            AssistantVoice.get(this).stopListening();
            micButton.setText("🎧  TALK");
            applyState("idle");
        } else if (AssistantVoice.isSpeaking()) {
            stopAll();
        } else {
            startListening();
        }
    }

    private void startListening() {
        cancelResume();
        if (!AssistantVoice.micPermissionGranted(this)) {
            try {
                requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            } catch (Throwable t) {
                caption.setText("Mic permission nahi hai — Settings > Apps > OnlyPK Auto Reply > Permissions se allow karein.");
                applyState("error");
            }
            return;
        }
        AssistantVoice.get(this).stopSpeaking();
        AssistantBus.state("listening");
        caption.setText("🎧 Sun raha hoon… bolein");
        micButton.setText("⏹ Listening");
        AssistantVoice.get(this).listen(as.recognizerLocale(), new AssistantVoice.ListenCallback() {
            @Override public void onReady() {
                applyState("listening");
            }
            @Override public void onPartial(String text) {
                caption.setText("🎧 " + text);
            }
            @Override public void onResult(String text) {
                micButton.setText("🎧  TALK");
                caption.setText(clip("You: " + text, 160));
                AssistantCore.ask(OnlyPkActivity.this, text, speakReplies);
            }
            @Override public void onError(String message) {
                micButton.setText("🎧  TALK");
                caption.setText(message);
                ui.toast(message);
                applyState("error");
            }
        });
    }

    private void stopAll() {
        cancelResume();
        pendingTurn = false;
        AssistantVoice.get(this).stopListening();
        AssistantVoice.get(this).stopSpeaking();
        micButton.setText("🎧  TALK");
        applyState("idle");
        caption.setText("Stopped. Tap 🎧 TALK to start again.");
    }

    private void cancelResume() {
        if (resumeListen != null) {
            MAIN.removeCallbacks(resumeListen);
            resumeListen = null;
        }
    }

    private void applyState(String s) {
        String st = s == null ? "idle" : s;
        avatar.setState(st);
        stage.setState(st);
        stage.configure(st, as.characterId(), as.lowPower());
        stateLabel.setText("STATE · " + st.toUpperCase(java.util.Locale.ROOT));
        if ("idle".equals(st)) {
            micButton.setText("🎧  TALK");
            if (pendingTurn && continuous() && !AssistantVoice.isListening()) {
                pendingTurn = false;
                cancelResume();
                resumeListen = new Runnable() {
                    @Override public void run() {
                        resumeListen = null;
                        startListening();
                    }
                };
                MAIN.postDelayed(resumeListen, 850);
            }
        } else if ("speaking".equals(st)) {
            micButton.setText("⏹ Interrupt");
        } else if ("error".equals(st)) {
            pendingTurn = false;
            micButton.setText("🎧  TALK");
        }
    }

    private static String clip(String s, int max) {
        return s == null ? "" : (s.length() > max ? s.substring(0, max) + "…" : s);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == REQ_MIC) {
            boolean ok = results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
            if (ok) startListening();
            else {
                caption.setText("Mic permission nahi mili — voice ke liye Allow karein.");
                applyState("error");
            }
        }
    }

    @Override public void onStart() {
        super.onStart();
        stage.setAnimationActive(true);
        avatar.setAnimationActive(true);
    }

    @Override protected void onPause() {
        cancelResume();
        AssistantVoice.get(this).stopListening();
        AssistantVoice.get(this).stopSpeaking();
        super.onPause();
    }

    @Override protected void onStop() {
        stage.setAnimationActive(false);
        avatar.setAnimationActive(false);
        super.onStop();
    }

    @Override protected void onDestroy() {
        cancelResume();
        AssistantBus.unregister(bus);
        AssistantVoice.get(this).stopListening();
        AssistantVoice.get(this).stopSpeaking();
        super.onDestroy();
    }
}
