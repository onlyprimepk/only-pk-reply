package com.buddyapps.autoreply;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import com.buddyapps.autoreply.ai.AiStore;

/** Behaviour settings: automation mode, AI personality, reply limits, memory and system prompt. */
public class SettingsActivity extends Activity {
    private Ui ui;
    private AiStore store;

    private EditText delayField;
    private EditText maxCharsField;
    private EditText maxTokensField;
    private EditText memoryField;
    private EditText promptField;
    private SeekBar tempBar;
    private TextView tempValue;
    private Spinner personalitySpinner;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        ui = new Ui(this);
        store = new AiStore(this);

        LinearLayout root = new LinearLayout(this);
        setContentView(ui.scrollRoot(root, 20, 24, 40));

        root.addView(ui.topBar("Settings", "Automation, personality aur AI behaviour"));
        root.addView(ui.space(16));

        // ---- automation mode card
        LinearLayout modeCard = ui.card();
        modeCard.addView(ui.sectionLabel("AUTOMATION MODE"));

        Switch aiSwitch = new Switch(this);
        aiSwitch.setText("AI replies use karo");
        aiSwitch.setTextColor(Ui.TEXT);
        aiSwitch.setTextSize(15f);
        aiSwitch.setChecked(store.aiEnabled());
        modeCard.addView(aiSwitch, ui.matchWrap());
        TextView aiNote = ui.text("Off karne par har reply usi bhasha ka safe template hoga. On hone par configured AI provider (primary → fallback) se reply banta hai.", 12.5f, Ui.SUB, false);
        aiNote.setLineSpacing(ui.dp(2), 1f);
        aiNote.setPadding(0, ui.dp(4), 0, 0);
        modeCard.addView(aiNote);

        modeCard.addView(ui.divider());
        Switch manualSwitch = new Switch(this);
        manualSwitch.setText("Manual approval mode");
        manualSwitch.setTextColor(Ui.TEXT);
        manualSwitch.setTextSize(15f);
        manualSwitch.setChecked(store.manualApproval());
        modeCard.addView(manualSwitch, ui.matchWrap());
        TextView manNote = ui.text("On hone par reply seedha nahi jayega — pehle notification me approval aayega (Send / Skip). Default: OFF (automatic reply).", 12.5f, Ui.SUB, false);
        manNote.setLineSpacing(ui.dp(2), 1f);
        manNote.setPadding(0, ui.dp(4), 0, 0);
        modeCard.addView(manNote);

        modeCard.addView(ui.divider());
        final Switch onlySwitch = new Switch(this);
        onlySwitch.setText("Sirf allowed contacts ko reply karo");
        onlySwitch.setTextColor(Ui.TEXT);
        onlySwitch.setTextSize(15f);
        onlySwitch.setChecked(store.onlyAllowed());
        modeCard.addView(onlySwitch, ui.matchWrap());
        TextView onlyNote = ui.text("On hone par sirf Contacts screen me 'Allow' kiye hue logon ko auto-reply jayega. Blocked contacts ko kabhi reply nahi jata.", 12.5f, Ui.SUB, false);
        onlyNote.setLineSpacing(ui.dp(2), 1f);
        onlyNote.setPadding(0, ui.dp(4), 0, 0);
        modeCard.addView(onlyNote);

        final boolean[] flags = new boolean[]{store.aiEnabled(), store.manualApproval(), store.onlyAllowed()};
        aiSwitch.setOnCheckedChangeListener((b, v) -> flags[0] = v);
        manualSwitch.setOnCheckedChangeListener((b, v) -> flags[1] = v);
        onlySwitch.setOnCheckedChangeListener((b, v) -> flags[2] = v);
        root.addView(modeCard);
        root.addView(ui.space(14));

        // ---- per-app switches card
        LinearLayout appsCard = ui.card();
        appsCard.addView(ui.sectionLabel("AUTO-REPLY KIN APPS PAR"));
        final boolean[] appFlags = new boolean[ReplyEngine.APP_KEYS.length];
        for (int i = 0; i < ReplyEngine.APP_KEYS.length; i++) {
            final int idx = i;
            Switch sw = new Switch(this);
            sw.setText(ReplyEngine.APP_LABELS[i]);
            sw.setTextColor(Ui.TEXT);
            sw.setTextSize(15f);
            sw.setChecked(store.appEnabled(ReplyEngine.APP_KEYS[i]));
            appFlags[i] = sw.isChecked();
            sw.setOnCheckedChangeListener((b, v) -> appFlags[idx] = v);
            appsCard.addView(sw, ui.matchWrap());
            TextView an = ui.text(ReplyEngine.APP_NOTES[i], 11.5f, Ui.SUB, false);
            an.setPadding(ui.dp(4), 0, 0, ui.dp(4));
            appsCard.addView(an);
        }
        TextView appsNote = ui.text("OFF karne par us app ke kisi bhi message par reply nahi jayega — na AI, na template. Badlav save karne ke liye neeche 'Save settings' dabayein.", 12.5f, Ui.SUB, false);
        appsNote.setLineSpacing(ui.dp(2), 1f);
        appsNote.setPadding(0, ui.dp(6), 0, 0);
        appsCard.addView(appsNote);
        root.addView(appsCard);
        root.addView(ui.space(14));

        // ---- personality card
        LinearLayout toneCard = ui.card();
        toneCard.addView(ui.sectionLabel("PERSONALITY & TONE"));

        TextView pLbl = ui.text("Personality", 12f, Ui.SUB, true);
        toneCard.addView(pLbl);
        personalitySpinner = new Spinner(this);
        ArrayAdapter<String> pa = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, AiStore.PERSONALITIES);
        pa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        personalitySpinner.setAdapter(pa);
        for (int i = 0; i < AiStore.PERSONALITIES.length; i++) {
            if (AiStore.PERSONALITIES[i].equals(store.personality())) personalitySpinner.setSelection(i);
        }
        LinearLayout.LayoutParams plp = ui.matchWrap();
        plp.topMargin = ui.dp(4);
        toneCard.addView(personalitySpinner, plp);

        toneCard.addView(ui.space(12));
        TextView pNote = ui.text("AI kabhi khud ko account owner nahi bolega — puchhe jane par batayega ki wo AI assistant hai. Har reply sender ki bhasha me hota hai.", 12.5f, Ui.SUB, false);
        pNote.setLineSpacing(ui.dp(2), 1f);
        toneCard.addView(pNote);

        toneCard.addView(ui.divider());
        LinearLayout tempHead = new LinearLayout(this);
        tempHead.setOrientation(LinearLayout.HORIZONTAL);
        TextView tl = ui.text("Temperature (creativity)", 12.5f, Ui.SUB, true);
        tempHead.addView(tl, ui.wei(1));
        tempValue = ui.text("", 12.5f, Ui.TEXT, true);
        tempHead.addView(tempValue);
        toneCard.addView(tempHead, ui.matchWrap());
        tempBar = new SeekBar(this);
        tempBar.setMax(150);
        tempBar.setProgress(Math.round(store.temperature() * 100));
        tempValue.setText(String.format(java.util.Locale.US, "%.2f", store.temperature()));
        tempBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                tempValue.setText(String.format(java.util.Locale.US, "%.2f", progress / 100f));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        toneCard.addView(tempBar, ui.matchWrap());
        root.addView(toneCard);
        root.addView(ui.space(14));

        // ---- limits card
        LinearLayout limitCard = ui.card();
        limitCard.addView(ui.sectionLabel("REPLY LIMITS & MEMORY"));
        delayField = addNumberField(limitCard, "Reply delay (seconds, 0-60)", String.valueOf(store.replyDelaySec()), "Message aane ke baad kitni der se reply bhejein.");
        maxCharsField = addNumberField(limitCard, "Max reply length (characters, 60-2000)", String.valueOf(store.maxChars()), "Isse lambi AI reply ko word boundary par kata jata hai.");
        limitCard.addView(ui.text("Continuous chat: har nayi incoming message ka reply usi order me jata hai — koi per-chat cooldown nahi. Sirf wahi message dobara nahi bheja jata jo pehle se handle ho chuka ho (duplicate guard) ya jo aapki hi bheji reply ka echo ho.", 12f, Ui.SUB, false), ui.matchWrap());
        limitCard.addView(ui.space(10));
        maxTokensField = addNumberField(limitCard, "Max output tokens (64-8192)", String.valueOf(store.maxTokens()), "AI provider ko diya jane wala max_tokens.");
        memoryField = addNumberField(limitCard, "Conversation memory turns (0-30)", String.valueOf(store.memoryTurns()), "Har contact ke liye kitne pichhle messages AI ko diye jayein. 0 = memory off.");
        root.addView(limitCard);
        root.addView(ui.space(14));

        // ---- system prompt card
        LinearLayout promptCard = ui.card();
        promptCard.addView(ui.sectionLabel("SYSTEM PROMPT"));
        promptCard.addView(ui.text("Khali chhodein to personality ke hisaab se default prompt use hoga. Language, safety aur length rules hamesha automatically add hote hain.", 12.5f, Ui.SUB, false));
        promptField = new EditText(this);
        promptField.setText(store.customPrompt());
        promptField.setHint("Custom system prompt (optional)");
        promptField.setTextColor(Ui.TEXT);
        promptField.setHintTextColor(Color.parseColor("#6B7686"));
        promptField.setTextSize(14f);
        promptField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        promptField.setMinLines(4);
        promptField.setGravity(View.TEXT_ALIGNMENT_TEXT_START);
        promptField.setBackground(ui.outline(Ui.CARD_2, Ui.STROKE, 12, 1f));
        promptField.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        LinearLayout.LayoutParams qlp = ui.matchWrap();
        qlp.topMargin = ui.dp(10);
        promptCard.addView(promptField, qlp);
        TextView reset = ui.outlineButton("Default prompt par reset karein", Ui.GOLD, Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                promptField.setText(store.defaultPrompt(AiStore.PERSONALITIES[Math.max(0, personalitySpinner.getSelectedItemPosition())]));
            }
        });
        LinearLayout.LayoutParams rlp = ui.matchWrap();
        rlp.topMargin = ui.dp(10);
        promptCard.addView(reset, rlp);
        root.addView(promptCard);
        root.addView(ui.space(18));

        TextView save = ui.button("Save settings", Ui.ACCENT, Color.WHITE, 15, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveAll(flags, appFlags);
            }
        });
        root.addView(save, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(52)));
        root.addView(ui.space(10));
        TextView hint = ui.text("API keys aur model AI Providers screen me add hote hain — wo Android Keystore me encrypted rehti hain.", 12f, Ui.SUB, false);
        hint.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        root.addView(hint, ui.matchWrap());
    }

    private EditText addNumberField(LinearLayout card, String label, String value, String note) {
        LinearLayout col = ui.field(label, "", value, InputType.TYPE_CLASS_NUMBER);
        card.addView(col, ui.matchWrap());
        TextView n = ui.text(note, 11.5f, Ui.SUB, false);
        n.setPadding(ui.dp(2), ui.dp(3), 0, ui.dp(10));
        n.setLineSpacing(ui.dp(1.5f), 1f);
        card.addView(n);
        EditText e = null;
        for (int i = 0; i < col.getChildCount(); i++) {
            if (col.getChildAt(i) instanceof EditText) e = (EditText) col.getChildAt(i);
        }
        return e;
    }

    private int num(EditText e, int def) {
        if (e == null) return def;
        try {
            return Integer.parseInt(e.getText().toString().trim());
        } catch (Throwable t) {
            return def;
        }
    }

    private void saveAll(boolean[] flags, boolean[] appFlags) {
        store.setAiEnabled(flags[0]);
        store.setReplyMode(flags[1] ? AiStore.MODE_MANUAL : AiStore.MODE_AUTO);
        store.setOnlyAllowed(flags[2]);
        for (int i = 0; i < ReplyEngine.APP_KEYS.length && i < appFlags.length; i++) {
            store.setAppEnabled(ReplyEngine.APP_KEYS[i], appFlags[i]);
        }
        store.setPersonality(AiStore.PERSONALITIES[Math.max(0, personalitySpinner.getSelectedItemPosition())]);
        store.setTemperature(tempBar.getProgress() / 100f);
        store.setReplyDelaySec(num(delayField, 2));
        store.setMaxChars(num(maxCharsField, 300));
        store.setMaxTokens(num(maxTokensField, 400));
        store.setMemoryTurns(num(memoryField, 8));
        String p = promptField.getText().toString().trim();
        if (p.isEmpty()) store.resetSystemPrompt();
        else store.setSystemPrompt(p);
        ui.toast("Settings save ho gayi");
        finish();
    }
}
