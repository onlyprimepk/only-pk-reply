package com.buddyapps.autoreply.assistant;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.buddyapps.autoreply.Ui;
import com.buddyapps.autoreply.ai.AiStore;

/** Dedicated "OnlyPK AI Assistant Settings" — every capability switch in one place. */
public class AssistantSettingsActivity extends Activity {
    private Ui ui;
    private AssistantStore as;
    private AiStore ai;
    private TextView permissionState;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Color.parseColor("#070912"));
        getWindow().setNavigationBarColor(Color.parseColor("#070912"));
        ui = new Ui(this);
        as = new AssistantStore(this);
        ai = new AiStore(this);

        LinearLayout root = new LinearLayout(this);
        setContentView(ui.scrollRoot(root, 16, 18, 34));
        root.addView(ui.topBar("OnlyPK AI Assistant Settings",
                "Floating character · voice · media · reactions · privacy"));
        root.addView(ui.space(12));

        // ---- Floating character
        LinearLayout floating = section("FLOATING ANIME CHARACTER");
        permissionState = ui.text(AssistantActionReceiver.canOverlay(this)
                ? "✅ Overlay permission granted" : "⚠️ Overlay permission needed for the floating bubble",
                12.5f, AssistantActionReceiver.canOverlay(this) ? Ui.GREEN : Ui.GOLD, false);
        floating.addView(permissionState);
        floating.addView(ui.space(8));
        floating.addView(ui.outlineButton("Display over other apps / Grant overlay permission",
                Color.parseColor("#38BDF8"), Ui.TEXT, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Throwable ignored) {
                            ui.toast("Overlay permission screen nahi khul paya");
                        }
                    }
                }));
        floating.addView(ui.space(8));
        addToggle(floating, "Floating character ON", "Show the animated AI bubble over other apps",
                AssistantStore.KEY_ENABLED, as.enabled(), new ToggleChange() {
                    @Override public void on(boolean v) {
                        if (v && !AssistantActionReceiver.canOverlay(AssistantSettingsActivity.this)) {
                            ui.toast("Pehle 'Display over other apps' permission dein");
                            return;
                        }
                        as.setHidden(false);
                        if (v) AssistantOverlayService.start(AssistantSettingsActivity.this);
                        else AssistantOverlayService.stop(AssistantSettingsActivity.this);
                    }
                });
        addChoice(floating, "Character", AssistantStore.CHARACTERS, as.character(), new ChoiceChange() {
            @Override public void on(String v) { as.setStr(AssistantStore.KEY_CHARACTER, v); }
        });
        addChoice(floating, "Animations", AssistantStore.ANIMATIONS, as.animation(), new ChoiceChange() {
            @Override public void on(String v) { as.setStr(AssistantStore.KEY_ANIMATION, v); }
        });
        addToggle(floating, "Low battery / low memory mode", "Fewer frames and calmer motion",
                AssistantStore.KEY_LOW_POWER, as.lowPower(), null);
        addSlider(floating, "Bubble size", 66, 150, as.bubbleSizeDp(), "dp", new SliderChange() {
            @Override public void on(int v) { as.setInt(AssistantStore.KEY_SIZE, v); }
        });
        addSlider(floating, "Bubble transparency", 35, 100, Math.round(as.bubbleAlpha() * 100), "%",
                new SliderChange() {
                    @Override public void on(int v) { as.setFloat(AssistantStore.KEY_ALPHA, v / 100f); }
                });
        floating.addView(ui.outlineButton("Restore / Show bubble", Color.parseColor("#22C55E"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        as.setHidden(false);
                        as.setMinimized(false);
                        as.setEnabled(true);
                        AssistantOverlayService.start(AssistantSettingsActivity.this);
                        AssistantOverlayService.refresh(AssistantSettingsActivity.this);
                    }
                }));
        root.addView(floating);
        root.addView(ui.space(12));

        // ---- Voice & AI
        LinearLayout voice = section("VOICE AI & LANGUAGE");
        addToggle(voice, "Voice assistant & voice replies", "Speech recognition + Text-to-Speech with multilingual fallback",
                AssistantStore.KEY_VOICE, as.voiceEnabled(), null);
        addToggle(voice, "Continuous live conversation", "Automatically listen again after ONLY PK finishes speaking",
                "continuous_conversation", as.bool("continuous_conversation", true), null);
        addChoice(voice, "Assistant language", AssistantStore.LANGUAGES, as.languagePref(), new ChoiceChange() {
            @Override public void on(String v) { as.setStr(AssistantStore.KEY_LANGUAGE, v); }
        });
        addChoice(voice, "Personality", com.buddyapps.autoreply.ai.AiStore.PERSONALITIES, ai.personality(),
                new ChoiceChange() {
                    @Override public void on(String v) { ai.setPersonality(v); }
                });
        addToggle(voice, "Conversation context / memory", "Send earlier ONLY PK turns to the AI for continuity",
                com.buddyapps.autoreply.ai.AiStore.KEY_CONTEXT, ai.contextEnabled(), new ToggleChange() {
                    @Override public void on(boolean v) { ai.setContextEnabled(v); }
                });
        addChoice(voice, "Memory turns", new String[]{"0", "2", "4", "8", "12", "20", "30"},
                String.valueOf(ai.memoryTurns()), new ChoiceChange() {
                    @Override public void on(String v) {
                        try { ai.setMemoryTurns(Integer.parseInt(v)); }
                        catch (Throwable ignored) { ai.setMemoryTurns(8); }
                    }
                });
        voice.addView(ui.text("AI model: " + ai.effectiveAiLabel(), 12.5f, Color.parseColor("#7DD3FC"), true));
        voice.addView(ui.outlineButton("AI Providers & Models", Color.parseColor("#8B5CF6"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        startActivity(new Intent(AssistantSettingsActivity.this, com.buddyapps.autoreply.SettingsActivity.class));
                    }
                }));
        root.addView(voice);
        root.addView(ui.space(12));

        // ---- Media & emotions
        LinearLayout media = section("MEDIA INTELLIGENCE & REACTIONS");
        addToggle(media, "Media understanding", "Analyse what Android legitimately exposes in notifications",
                AssistantStore.KEY_MEDIA, as.mediaEnabled(), null);
        addToggle(media, "Video / Reels / GIF analysis", "Uses notification preview when available",
                AssistantStore.KEY_VIDEO, as.videoAnalysis(), null);
        addToggle(media, "Voice / audio understanding", "Metadata, captions and STT where supported",
                AssistantStore.KEY_AUDIO, as.audioAnalysis(), null);
        addToggle(media, "Automatic emoji reactions", "Expression + emoji tied to real AI interpretation",
                AssistantStore.KEY_EMOJI_REACTIONS, as.emojiReactions(), null);
        addToggle(media, "Emoji-only direct replies", "Send just the emoji when a direct-reply action exists",
                AssistantStore.KEY_EMOJI_REPLIES, as.emojiReplies(), null);
        addToggle(media, "Automatic short text replies", "Allow auto-replies from the AI brain",
                AssistantStore.KEY_AUTO_TEXT, as.autoTextReplies(), null);
        addToggle(media, "Emotion detection", "Match character expression to message tone",
                AssistantStore.KEY_EMOTION, as.emotionDetection(), null);
        addToggle(media, "Reaction suggestion notification", "Copy emoji when an app has no reaction API",
                AssistantStore.KEY_REACTION_NOTIFY, as.reactionNotify(), null);
        root.addView(media);
        root.addView(ui.space(12));

        // ---- Privacy & battery
        LinearLayout privacy = section("MEDIA PRIVACY, NOTIFICATIONS & BATTERY");
        addToggle(privacy, "Analyse notification preview images",
                "Off = captions/metadata only, no preview bytes sent to AI",
                AssistantStore.KEY_PRIVACY_PREVIEW, as.allowPreviewImage(), null);
        addToggle(privacy, "Read granted shared media URIs",
                "Only when the sender app grants temporary read access",
                AssistantStore.KEY_PRIVACY_URI, as.allowContentUri(), null);
        addToggle(privacy, "Low-power animation", "Smooth · Calm · Off reduces CPU/battery use",
                AssistantStore.KEY_LOW_POWER, as.lowPower(), null);
        privacy.addView(ui.text("API keys remain encrypted in Android Keystore (AiStore). Conversations stay on this device. "
                + "This app never reads private chat databases or Accessibility data.", 12f, Ui.SUB, false));
        root.addView(privacy);
        root.addView(ui.space(12));

        privacy.addView(ui.space(8));
        privacy.addView(ui.outlineButton("🗑️ Clear ONLY PK chat history", Ui.RED, Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        com.buddyapps.autoreply.data.ConversationStore.clearHistory(
                                AssistantSettingsActivity.this, AssistantCore.CONV_KEY);
                        ui.toast("ONLY PK chat history clear ho gayi");
                    }
                }), ui.matchWrap());
        privacy.addView(ui.space(8));
        privacy.addView(ui.outlineButton("✨ Clear reaction/activity log", Ui.GOLD, Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        as.clearReactionLog();
                        AssistantBus.log("Reaction log cleared");
                        ui.toast("Reaction log clear ho gaya");
                    }
                }), ui.matchWrap());

        root.addView(ui.button("⚡  Open ONLY PK · JARVIS Mode", Color.parseColor("#0E7490"), Color.WHITE, 14,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        OnlyPkActivity.open(AssistantSettingsActivity.this);
                    }
                }));
        root.addView(ui.space(8));
        root.addView(ui.outlineButton("Open JARVIS AI Dashboard", Color.parseColor("#38BDF8"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        startActivity(new Intent(AssistantSettingsActivity.this, AssistantActivity.class));
                    }
                }));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (permissionState != null) {
            boolean ok = AssistantActionReceiver.canOverlay(this);
            permissionState.setText(ok ? "✅ Overlay permission granted"
                    : "⚠️ Overlay permission needed for the floating bubble");
            permissionState.setTextColor(ok ? Ui.GREEN : Ui.GOLD);
        }
    }

    private interface ToggleChange { void on(boolean v); }
    private interface ChoiceChange { void on(String v); }
    private interface SliderChange { void on(int v); }

    private LinearLayout section(String title) {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel(title));
        return card;
    }

    private void addToggle(LinearLayout parent, String title, String subtitle, final String key,
                           boolean initial, final ToggleChange change) {
        CheckBox cb = new CheckBox(this);
        cb.setText(title + "\n" + subtitle);
        cb.setTextColor(Ui.TEXT);
        cb.setTextSize(14f);
        cb.setChecked(initial);
        cb.setPadding(ui.dp(2), ui.dp(4), ui.dp(2), ui.dp(4));
        cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean v) {
                as.setBool(key, v);
                if (change != null) change.on(v);
                AssistantBus.emit(AssistantBus.EVENT_OVERLAY, "settings");
            }
        });
        parent.addView(cb, ui.matchWrap());
    }

    private void addChoice(LinearLayout parent, String label, String[] options, String current,
                           final ChoiceChange change) {
        TextView l = ui.text(label, 13f, Ui.SUB, true);
        l.setPadding(0, ui.dp(8), 0, ui.dp(4));
        parent.addView(l);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        parent.addView(row, ui.matchWrap());
        int maxWidth = getResources().getDisplayMetrics().widthPixels - ui.dp(48);
        float used = 0f;
        for (int i = 0; i < options.length; i++) {
            final String opt = options[i];
            float est = ui.dp(24) + opt.length() * ui.dp(7.2f);
            if (used > 0 && used + est > maxWidth) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                parent.addView(row, ui.matchWrap());
                used = 0f;
            }
            TextView chip = ui.chip(opt,
                    opt.equals(current) ? Color.WHITE : Ui.SUB,
                    opt.equals(current) ? Color.parseColor("#5538BDF8") : Color.parseColor("#161A22"),
                    opt.equals(current) ? Color.parseColor("#38BDF8") : Ui.STROKE);
            chip.setPadding(ui.dp(10), ui.dp(7), ui.dp(10), ui.dp(7));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    change.on(opt);
                    AssistantBus.emit(AssistantBus.EVENT_OVERLAY, "settings");
                    AssistantSettingsActivity.this.recreate();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = ui.dp(6);
            lp.bottomMargin = ui.dp(5);
            row.addView(chip, lp);
            used += est;
        }
    }

    private void addSlider(LinearLayout parent, String label, int min, int max, int initial,
                           String unit, final SliderChange change) {
        final TextView value = ui.text(label + ": " + initial + " " + unit, 13f, Ui.TEXT, true);
        value.setPadding(0, ui.dp(8), 0, ui.dp(2));
        parent.addView(value);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(initial - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (fromUser) value.setText(label + ": " + (min + progress) + " " + unit);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) {
                change.on(min + s.getProgress());
                AssistantBus.emit(AssistantBus.EVENT_OVERLAY, "settings");
            }
        });
        parent.addView(sb, ui.matchWrap());
    }
}
