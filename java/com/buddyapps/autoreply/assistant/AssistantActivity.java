package com.buddyapps.autoreply.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.buddyapps.autoreply.ChatActivity;
import com.buddyapps.autoreply.MainActivity;
import com.buddyapps.autoreply.ReplyEngine;
import com.buddyapps.autoreply.Ui;
import com.buddyapps.autoreply.ai.AiStore;
import com.buddyapps.autoreply.data.ConversationStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** JARVIS-style futuristic mini dashboard for the floating OnlyPK AI Assistant. */
public class AssistantActivity extends Activity {
    public static final String TAB_CHAT = "chat";
    public static final String TAB_VOICE = "voice";
    public static final String TAB_VISION = "vision";
    public static final String TAB_REACTIONS = "reactions";
    public static final String TAB_COMMANDS = "commands";
    public static final String TAB_APPS = "apps";
    public static final String TAB_STATUS = "status";
    public static final String TAB_HISTORY = "history";
    public static final String TAB_FILES = "files";

    private static final String[] TABS = {TAB_CHAT, TAB_VOICE, TAB_VISION, TAB_FILES, TAB_REACTIONS,
            TAB_COMMANDS, TAB_APPS, TAB_STATUS, TAB_HISTORY};
    private static final String[] TAB_LABELS = {"💬 Chat", "🎧 Voice", "👁️ Vision", "📁 Files", "✨ Reactions",
            "⚡ Commands", "🧩 Apps", "📊 Status", "🕘 History"};

    private static final ExecutorService WORK = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int REQ_IMAGE = 4312;
    private static final int REQ_MIC = 4313;
    private static final int REQ_CAMERA = 4314;
    private static final int REQ_CAMERA_STORAGE = 4315;

    private Ui ui;
    private AiStore ai;
    private AssistantStore as;
    private String tab = TAB_CHAT;
    private AnimeAvatarView avatar;
    private TextView stateLabel;
    private TextView overlayBtn;
    private LinearLayout tabRow;
    private LinearLayout content;
    private LinearLayout chatBox;
    private TextView voiceStatus;
    private TextView visionResult;
    private Uri pickedImage;
    private Uri cameraOutputUri;
    private final java.util.List<Uri> pickedImages = new java.util.ArrayList<Uri>();
    private boolean speakReplies = true;
    private boolean autoRunDiag = false;

    private final AssistantBus.Listener bus = new AssistantBus.Listener() {
        @Override public void onEvent(final String type, final String payload) {
            MAIN.post(new Runnable() {
                @Override public void run() {
                    if (AssistantBus.EVENT_STATE.equals(type)) {
                        if (avatar != null) avatar.setState(payload);
                        if (stateLabel != null) stateLabel.setText("STATE · " + payload.toUpperCase(java.util.Locale.ROOT));
                        if (voiceStatus != null) voiceStatus.setText("AI state: " + payload);
                    } else if (AssistantBus.EVENT_REACTION.equals(type)) {
                        if (avatar != null) {
                            try {
                                avatar.showReactionEmoji(new JSONObject(payload).optString("emoji", "😊"));
                            } catch (Throwable ignored) {
                            }
                        }
                        if (TAB_REACTIONS.equals(tab)) renderTab();
                    } else if (AssistantBus.EVENT_TRANSCRIPT.equals(type)) {
                        if (TAB_CHAT.equals(tab)) renderTab();
                    } else if (AssistantBus.EVENT_LOG.equals(type)) {
                        if (TAB_STATUS.equals(tab)) renderTab();
                    }
                }
            });
        }
    };

    public static void open(Context ctx, String targetTab, boolean startVoice) {
        Intent i = new Intent(ctx, AssistantActivity.class);
        i.putExtra("tab", targetTab == null ? TAB_CHAT : targetTab);
        i.putExtra("voice", startVoice);
        if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Color.parseColor("#070912"));
        getWindow().setNavigationBarColor(Color.parseColor("#070912"));
        ui = new Ui(this);
        ai = new AiStore(this);
        as = new AssistantStore(this);
        speakReplies = as.voiceEnabled();
        String t = getIntent().getStringExtra("tab");
        for (String s : TABS) if (s.equals(t)) tab = s;
        autoRunDiag = getIntent().getBooleanExtra("run_diag", false)
                || "diagnostics".equals(getIntent().getStringExtra("deep_link"));

        LinearLayout root = new LinearLayout(this);
        setContentView(ui.scrollRoot(root, 16, 18, 34));
        AssistantBus.register(bus);

        root.addView(buildHeader());
        root.addView(ui.space(12));
        tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        android.widget.HorizontalScrollView tabsScroll = new android.widget.HorizontalScrollView(this);
        tabsScroll.addView(tabRow);
        root.addView(tabsScroll, ui.matchWrap());
        renderTabs();
        root.addView(ui.space(12));
        content = new LinearLayout(this);
        root.addView(content, ui.matchWrap());

        renderTab();
        if (as.enabled() && AssistantActionReceiver.canOverlay(this)) AssistantOverlayService.refresh(this);
        if (getIntent().getBooleanExtra("voice", false)) {
            MAIN.postDelayed(new Runnable() {
                @Override public void run() {
                    startVoiceInput();
                }
            }, 450);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (avatar != null) avatar.setAnimationActive(true);
    }

    @Override
    protected void onPause() {
        AssistantVoice.get(this).stopListening();
        AssistantVoice.get(this).stopSpeaking();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (avatar != null) avatar.setAnimationActive(false);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        AssistantBus.unregister(bus);
        AssistantVoice.get(this).stopListening();
        AssistantVoice.get(this).stopSpeaking();
        super.onDestroy();
    }

    private View buildHeader() {
        LinearLayout card = ui.card();
        card.setBackground(glassCard());

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        avatar = new AnimeAvatarView(this);
        avatar.configure(as.characterId(), as.animation(), as.lowPower());
        row.addView(avatar, new LinearLayout.LayoutParams(ui.dp(86), ui.dp(86)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = ui.dp(12);
        row.addView(col, clp);

        col.addView(ui.text("ONLYPK · JARVIS AI", 18f, Ui.TEXT, true));
        col.addView(ui.text("Personal floating AI companion", 12f, Color.parseColor("#38BDF8"), false));
        stateLabel = ui.text("STATE · IDLE", 11f, Color.parseColor("#A78BFA"), true);
        stateLabel.setPadding(0, ui.dp(5), 0, 0);
        col.addView(stateLabel);
        TextView model = ui.text(ai.effectiveAiLabel(), 11f, Ui.SUB, false);
        model.setPadding(0, ui.dp(2), 0, 0);
        col.addView(model);
        card.addView(row, ui.matchWrap());

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setWeightSum(4f);
        btns.setPadding(0, ui.dp(10), 0, 0);
        overlayBtn = ui.outlineButton(as.enabled() ? "🟢 Bubble ON" : "⚪ Bubble OFF",
                Color.parseColor("#38BDF8"), Ui.TEXT, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!AssistantActionReceiver.canOverlay(AssistantActivity.this)) {
                            askOverlayPermission();
                            return;
                        }
                        as.setEnabled(!as.enabled());
                        as.setHidden(false);
                        if (as.enabled()) AssistantOverlayService.start(AssistantActivity.this);
                        else AssistantOverlayService.stop(AssistantActivity.this);
                        overlayBtn.setText(as.enabled() ? "🟢 Bubble ON" : "⚪ Bubble OFF");
                        ui.toast(as.enabled() ? "Floating character ON" : "Floating character OFF");
                    }
                });
        btns.addView(overlayBtn, new LinearLayout.LayoutParams(0, ui.dp(42), 1f));
        LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(0, ui.dp(42), 1f);
        m.leftMargin = ui.dp(6);
        btns.addView(ui.outlineButton("⚙️ Settings", Color.parseColor("#8B5CF6"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        startActivity(new Intent(AssistantActivity.this, AssistantSettingsActivity.class));
                    }
                }), m);
        LinearLayout.LayoutParams m2 = new LinearLayout.LayoutParams(0, ui.dp(42), 1f);
        m2.leftMargin = ui.dp(6);
        btns.addView(ui.outlineButton(as.hidden() ? "👁️ Restore" : "🙈 Hide",
                Color.parseColor("#F59E0B"), Ui.TEXT, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        as.setHidden(!as.hidden());
                        AssistantOverlayService.refresh(AssistantActivity.this);
                        renderTab();
                    }
                }), m2);
        LinearLayout.LayoutParams m3 = new LinearLayout.LayoutParams(0, ui.dp(42), 1f);
        m3.leftMargin = ui.dp(6);
        btns.addView(ui.outlineButton("⚡ Full", Color.parseColor("#22D3EE"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        OnlyPkActivity.open(AssistantActivity.this);
                    }
                }), m3);
        card.addView(btns, ui.matchWrap());
        return card;
    }

    private android.graphics.drawable.GradientDrawable glassCard() {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(Color.parseColor("#E8141B31"));
        g.setStroke(ui.dp(1), Color.parseColor("#5538BDF8"));
        g.setCornerRadius(ui.dp(18));
        return g;
    }

    private void askOverlayPermission() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            ui.toast("Overlay permission ON karke wapas aayein");
        } catch (Throwable t) {
            ui.toast("Overlay permission screen nahi khul paya");
        }
    }

    private void renderTabs() {
        tabRow.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final String t = TABS[i];
            boolean active = t.equals(tab);
            TextView chip = ui.chip(TAB_LABELS[i],
                    active ? Color.WHITE : Color.parseColor("#9AA4B2"),
                    active ? Color.parseColor("#5538BDF8") : Color.parseColor("#161A22"),
                    active ? Color.parseColor("#38BDF8") : Color.parseColor("#2A3140"));
            chip.setPadding(ui.dp(10), ui.dp(7), ui.dp(10), ui.dp(7));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    tab = t;
                    renderTabs();
                    renderTab();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = ui.dp(6);
            tabRow.addView(chip, lp);
        }
    }

    private void renderTab() {
        content.removeAllViews();
        if (TAB_CHAT.equals(tab)) renderChat();
        else if (TAB_VOICE.equals(tab)) renderVoice();
        else if (TAB_VISION.equals(tab)) renderVision();
        else if (TAB_FILES.equals(tab)) renderFilesTab();
        else if (TAB_REACTIONS.equals(tab)) renderReactions();
        else if (TAB_COMMANDS.equals(tab)) renderCommands();
        else if (TAB_APPS.equals(tab)) renderApps();
        else if (TAB_STATUS.equals(tab)) renderStatus();
        else if (TAB_HISTORY.equals(tab)) renderHistory();
    }

    // ------------------------------------------------------------------ chat
    private void renderChat() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("AI CHAT · SAME PROVIDER & MEMORY"));
        chatBox = new LinearLayout(this);
        chatBox.setOrientation(LinearLayout.VERTICAL);
        card.addView(chatBox, ui.matchWrap());
        loadChatMessages();
        card.addView(ui.divider());

        final EditText input = new EditText(this);
        input.setHint("Pradeep se baat karein…");
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Color.parseColor("#6B7686"));
        input.setTextSize(15f);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setBackground(ui.outline(Ui.CARD_2, Ui.STROKE, 12, 1f));
        input.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        card.addView(input, ui.matchWrap());

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, ui.dp(8), 0, 0);
        row.setWeightSum(3f);
        TextView send = ui.button("Send", Color.parseColor("#38BDF8"), Color.parseColor("#08111E"), 12,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String q = input.getText().toString().trim();
                        if (q.isEmpty()) return;
                        input.setText("");
                        AssistantCore.ask(AssistantActivity.this, q, speakReplies);
                    }
                });
        row.addView(send, new LinearLayout.LayoutParams(0, ui.dp(44), 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(44), 1f);
        lp.leftMargin = ui.dp(6);
        row.addView(ui.outlineButton("🎧 Mic", Color.parseColor("#8B5CF6"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { startVoiceInput(); }
                }), lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ui.dp(44), 1f);
        lp2.leftMargin = ui.dp(6);
        row.addView(ui.outlineButton(speakReplies ? "🔊 On" : "🔇 Off",
                Color.parseColor("#F59E0B"), Ui.TEXT, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        speakReplies = !speakReplies;
                        as.setBool(AssistantStore.KEY_VOICE, speakReplies);
                        renderTab();
                    }
                }), lp2);
        card.addView(row, ui.matchWrap());
        content.addView(card);
    }

    private void loadChatMessages() {
        chatBox.removeAllViews();
        JSONArray h = ConversationStore.history(this, AssistantCore.CONV_KEY);
        int from = Math.max(0, h.length() - 10);
        if (from == h.length()) {
            chatBox.addView(ui.text("Koi chat nahi hai. Puchho kuch bhi ya 🎧 Mic dabayein.", 13f, Ui.SUB, false));
            return;
        }
        for (int i = from; i < h.length(); i++) {
            JSONObject m = h.optJSONObject(i);
            if (m == null) continue;
            boolean user = "u".equals(m.optString("r"));
            String text = m.optString("t", "");
            TextView bubble = ui.text((user ? "You: " : "PK: ") + text, 13.5f,
                    user ? Color.parseColor("#E0F2FE") : Ui.TEXT, !user);
            bubble.setBackground(ui.outline(
                    user ? Color.parseColor("#1E2C44") : Color.parseColor("#231E42"),
                    user ? Color.parseColor("#38638B") : Color.parseColor("#5B4B9E"), 12, 1f));
            bubble.setPadding(ui.dp(11), ui.dp(8), ui.dp(11), ui.dp(8));
            LinearLayout.LayoutParams lp = ui.matchWrap();
            lp.topMargin = ui.dp(5);
            chatBox.addView(bubble, lp);
        }
    }

    // ------------------------------------------------------------------ voice
    private void renderVoice() {
        LinearLayout card = ui.card();
        card.setBackground(glassCard());
        card.addView(ui.sectionLabel("VOICE AI ASSISTANT"));
        voiceStatus = ui.text("Mic dabayein aur bolein (Hindi / English / Nepali)", 14f, Ui.TEXT, true);
        voiceStatus.setPadding(0, ui.dp(4), 0, ui.dp(10));
        card.addView(voiceStatus);

        TextView mic = ui.button("🎧  BOLNA SHURU KAREIN", Color.parseColor("#38BDF8"),
                Color.parseColor("#08111E"), 16, new View.OnClickListener() {
                    @Override public void onClick(View v) { startVoiceInput(); }
                });
        card.addView(mic, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(52)));

        card.addView(ui.space(10));
        TextView stop = ui.outlineButton("⏹️  Sunna / Bolna Band karein", Color.parseColor("#EF4444"),
                Ui.TEXT, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        AssistantVoice.get(AssistantActivity.this).stopListening();
                        AssistantVoice.get(AssistantActivity.this).stopSpeaking();
                        AssistantBus.state("idle");
                        voiceStatus.setText("Band kar diya.");
                    }
                });
        card.addView(stop, ui.matchWrap());
        card.addView(ui.divider());
        card.addView(ui.text("Speech recognition aur TTS device ke system engines se chalta hai. "
                + "RECORD_AUDIO permission required. Language: " + as.languagePref()
                + " (Hindi/English/Hinglish/Bhojpuri/Nepali + supported system languages). Voice replies: " + (speakReplies ? "ON" : "OFF")
                + ". Agar provider/voice kisi bhasha ko support na kare to safe fallback use hoga.", 12f, Ui.SUB, false));
        content.addView(card);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == REQ_MIC && results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            startVoiceInput();
        } else if (code == REQ_MIC) {
            ui.toast("Mic permission nahi mili — voice assistant ke liye Allow karein");
            AssistantBus.state("error");
        } else if (code == REQ_CAMERA_STORAGE) {
            boolean ok = results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
            if (ok) openCameraCapture();
            else ui.toast("Camera photo save karne ke liye storage permission chahiye");
        }
    }

    private void startVoiceInput() {
        if (!AssistantVoice.micPermissionGranted(this)) {
            try {
                requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            } catch (Throwable t) {
                ui.toast("Mic permission nahi hai — Settings > Apps > OnlyPK Auto Reply > Permissions se allow karein");
                AssistantBus.state("error");
            }
            return;
        }
        AssistantBus.state("listening");
        if (voiceStatus != null) voiceStatus.setText("🎧 Sun raha hoon… bolein");
        AssistantVoice.get(this).listen(as.recognizerLocale(), new AssistantVoice.ListenCallback() {
            @Override public void onReady() {
                AssistantBus.state("listening");
            }
            @Override public void onPartial(String text) {
                if (voiceStatus != null) voiceStatus.setText("🎧 " + text);
            }
            @Override public void onResult(final String text) {
                if (voiceStatus != null) voiceStatus.setText("Sun liya: " + text);
                AssistantCore.ask(AssistantActivity.this, text, speakReplies);
            }
            @Override public void onError(String message) {
                if (voiceStatus != null) voiceStatus.setText(message);
                ui.toast(message);
            }
        });
    }

    // ------------------------------------------------------------------ vision
    private void renderVision() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("AI VISION · REAL IMAGE ANALYSIS"));
        card.addView(ui.text("Sirf wahi image analyze hoti hai jo aap pick karein. Image aapke configured vision model ko bheji jaati hai; "
                + "bina image ke AI kabhi ye nahi kahega ki usne kuch dekha.", 12.5f, Ui.SUB, false));
        card.addView(ui.space(10));

        LinearLayout imagePickRow = new LinearLayout(this);
        imagePickRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView pick = ui.button(pickedImages.isEmpty() ? "🖼️ Gallery (multi)"
                : "🖼️ " + pickedImages.size() + " picked · Change",
                Color.parseColor("#8B5CF6"), Color.WHITE, 13, new View.OnClickListener() {
                    @Override public void onClick(View v) { openGalleryPicker(); }
                });
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(0, ui.dp(46), 1f);
        imagePickRow.addView(pick, gp);
        TextView camera = ui.outlineButton("📷 Camera", Color.parseColor("#38BDF8"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openCameraCapture(); }
                });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ui.dp(46), 0.82f);
        cp.leftMargin = ui.dp(8);
        imagePickRow.addView(camera, cp);
        card.addView(imagePickRow, ui.matchWrap());
        if (!pickedImages.isEmpty()) {
            card.addView(ui.outlineButton("🗑️ Clear images", Ui.GOLD, Ui.TEXT, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pickedImages.clear();
                    pickedImage = null;
                    renderTab();
                }
            }), ui.matchWrap());
        }
        card.addView(ui.space(10));

        final EditText q = new EditText(this);
        q.setHint("Question (optional): is photo me kya hai?");
        q.setTextColor(Ui.TEXT);
        q.setHintTextColor(Color.parseColor("#6B7686"));
        q.setBackground(ui.outline(Ui.CARD_2, Ui.STROKE, 10, 1f));
        q.setPadding(ui.dp(11), ui.dp(9), ui.dp(11), ui.dp(9));
        card.addView(q, ui.matchWrap());

        TextView go = ui.button("👁️  Analyse karein", Color.parseColor("#38BDF8"),
                Color.parseColor("#08111E"), 14, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (pickedImages.isEmpty() && pickedImage == null) {
                            ui.toast("Pehle image pick karein");
                            return;
                        }
                        final java.util.List<Uri> selected = new java.util.ArrayList<Uri>(pickedImages);
                        if (selected.isEmpty()) selected.add(pickedImage);
                        final String question = q.getText().toString().trim();
                        visionResult = ui.text("Analysing…", 13.5f, Ui.SUB, false);
                        AssistantBus.state("thinking");
                        WORK.execute(new Runnable() {
                            @Override public void run() {
                                final String ans = selected.size() > 1
                                        ? MediaIntelligence.visionAnswerMulti(AssistantActivity.this, selected, question)
                                        : MediaIntelligence.visionAnswer(AssistantActivity.this, selected.get(0), question);
                                MAIN.post(new Runnable() {
                                    @Override public void run() {
                                        AssistantBus.state(ans.startsWith("Vision") || ans.startsWith("Koi AI")
                                                ? "error" : "excited");
                                        if (visionResult != null) visionResult.setText(ans);
                                        AssistantBus.log("👁️ Vision: " + ans.substring(0, Math.min(120, ans.length())));
                                    }
                                });
                            }
                        });
                    }
                });
        LinearLayout.LayoutParams glp = ui.matchWrap();
        glp.topMargin = ui.dp(10);
        card.addView(go, glp);
        visionResult = ui.text("Result yahin aayega.", 13f, Ui.BODY, false);
        visionResult.setPadding(0, ui.dp(12), 0, 0);
        card.addView(visionResult);
        content.addView(card);
    }

    private void openGalleryPicker() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i, REQ_IMAGE);
        } catch (Throwable t) {
            ui.toast("Image picker nahi khul paya");
        }
    }

    private void openCameraCapture() {
        if (android.os.Build.VERSION.SDK_INT <= 28
                && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_CAMERA_STORAGE);
            return;
        }
        try {
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,
                    "ONLYPK_" + System.currentTimeMillis() + ".jpg");
            cv.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                cv.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                        android.os.Environment.DIRECTORY_PICTURES + "/OnlyPK");
            }
            cameraOutputUri = getContentResolver().insert(
                    android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (cameraOutputUri == null) {
                ui.toast("Camera file create nahi ho payi");
                return;
            }
            Intent camera = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
            camera.putExtra(android.provider.MediaStore.EXTRA_OUTPUT, cameraOutputUri);
            camera.setClipData(android.content.ClipData.newUri(getContentResolver(), "OnlyPK photo", cameraOutputUri));
            camera.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if (camera.resolveActivity(getPackageManager()) == null) {
                ui.toast("Is phone par camera app nahi mili");
                return;
            }
            startActivityForResult(camera, REQ_CAMERA);
        } catch (Throwable t) {
            ui.toast("Camera open nahi ho paya: " + t.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_CAMERA) {
            if (res == RESULT_OK && cameraOutputUri != null) {
                if (!pickedImages.contains(cameraOutputUri)) pickedImages.add(cameraOutputUri);
                pickedImage = pickedImages.get(0);
                try {
                    getContentResolver().takePersistableUriPermission(cameraOutputUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Throwable ignored) { }
                renderTab();
            }
            cameraOutputUri = null;
            return;
        }
        if (req == REQ_IMAGE && res == RESULT_OK && data != null) {
            pickedImages.clear();
            android.content.ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) {
                    Uri u = clip.getItemAt(i).getUri();
                    if (u != null) pickedImages.add(u);
                }
            } else if (data.getData() != null) {
                pickedImages.add(data.getData());
            }
            pickedImage = pickedImages.isEmpty() ? null : pickedImages.get(0);
            for (Uri u : pickedImages) {
                try {
                    getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Throwable ignored) { }
            }
            renderTab();
        }
    }

    // ------------------------------------------------------------------ files
    private void renderFilesTab() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("FILE CONVERSATION ENGINE"));
        card.addView(ui.text("PDF, TXT, MD, CSV, JSON, XML, DOCX, XLSX, PPTX aur images select karein, "
                + "preview dekhein, summarize karein ya multi-document question puchhein. "
                + "Text local phone par extract hota hai; AI ko sirf tab bheja jata hai jab aap Ask karein.", 12.5f, Ui.SUB, false));
        LinearLayout.LayoutParams lp = ui.matchWrap();
        lp.topMargin = ui.dp(12);
        card.addView(ui.button("📁  Open File Conversation", Color.parseColor("#0E7490"), Color.WHITE, 14,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { FilesActivity.open(AssistantActivity.this); }
                }), lp);
        content.addView(card);
    }

    // ------------------------------------------------------------------ reactions
    private void renderReactions() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("SMART REACTIONS · LIVE FROM NOTIFICATIONS"));
        JSONArray log = as.reactionLog();
        if (log.length() == 0) {
            card.addView(ui.text("Abhi tak koi reaction nahi hui. Jab koi photo / reel / voice message aayega to yahan dikhega "
                    + "ki AI ne kis source (Vision / Caption / Metadata / Neutral) se reaction choose ki.", 13f, Ui.SUB, false));
        } else {
            for (int i = log.length() - 1; i >= 0; i--) {
                JSONObject e = log.optJSONObject(i);
                if (e == null) continue;
                TextView line = ui.text(e.optString("emoji", "👀") + "  " + e.optString("expression", "idle")
                        + "  ·  " + e.optString("detail", ""), 12.5f, Ui.BODY, false);
                line.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
                line.setBackground(ui.outline(Ui.CARD_2, Ui.STROKE, 10, 1f));
                LinearLayout.LayoutParams lp = ui.matchWrap();
                lp.bottomMargin = ui.dp(5);
                card.addView(line, lp);
            }
        }
        card.addView(ui.divider());
        card.addView(ui.sectionLabel("CHARACTER EXPRESSION TEST"));
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < AnimeAvatarView.STATES.length; i++) {
            final String st = AnimeAvatarView.STATES[i];
            TextView b = ui.chip(AnimeAvatarView.emojiFor(st) + " " + st,
                    Ui.TEXT, Color.parseColor("#1E2430"), Color.parseColor("#38BDF8"));
            b.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    AssistantBus.state(st);
                    AssistantBus.reaction(st, AnimeAvatarView.emojiFor(st), "Manual expression test");
                    ui.toast(st + " · " + AnimeAvatarView.emojiFor(st));
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = ui.dp(5);
            lp.bottomMargin = ui.dp(5);
            grid.addView(b, lp);
        }
        card.addView(grid);
        card.addView(ui.space(6));
        card.addView(ui.outlineButton("Clear reaction log", Ui.RED, Ui.RED, new View.OnClickListener() {
            @Override public void onClick(View v) {
                as.clearReactionLog();
                renderTab();
            }
        }));
        content.addView(card);
    }

    // ------------------------------------------------------------------ commands
    private void renderCommands() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("QUICK COMMANDS · VOICE OR TAP"));
        String[] cmds = {
                "battery", "status", "last reply", "set timer 1 minute",
                "auto reply off", "auto reply on", "hide bubble", "show bubble", "help"
        };
        for (final String c : cmds) {
            TextView t = ui.outlineButton("⚡  " + c, Color.parseColor("#38BDF8"), Ui.TEXT,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            AssistantCore.ask(AssistantActivity.this, c, speakReplies);
                            ui.toast("Command chala: " + c);
                        }
                    });
            LinearLayout.LayoutParams lp = ui.matchWrap();
            lp.bottomMargin = ui.dp(6);
            card.addView(t, lp);
        }
        card.addView(ui.text("Voice me bhi yehi commands bol sakte hain. 'open WhatsApp', 'clear chat', 'stop' bhi support hain.",
                12f, Ui.SUB, false));
        content.addView(card);
    }

    // ------------------------------------------------------------------ apps
    private void renderApps() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("MULTI-APP ADAPTERS & PLUGINS"));
        card.addView(ui.text("Android Notification Access + RemoteInput par based adapters. "
                + "Jis app me reaction button expose nahi hota, wahan emoji direct reply ya Copy suggestion milta hai — kabhi jhootha 'sent' nahi.",
                12.5f, Ui.SUB, false));
        card.addView(ui.space(10));
        JSONArray adapters = AdapterRegistry.list(this);
        for (int i = 0; i < adapters.length(); i++) {
            JSONObject a = adapters.optJSONObject(i);
            if (a == null) continue;
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(ui.outline(Ui.CARD_2, Ui.STROKE, 12, 1f));
            box.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
            final String key = a.optString("appKey");
            CheckBox sw = new CheckBox(this);
            sw.setText(a.optString("name") + (a.optBoolean("installed") ? "  ✓ installed" : "  (not installed)"));
            sw.setTextColor(Ui.TEXT);
            sw.setTextSize(14f);
            sw.setChecked(a.optBoolean("enabled"));
            sw.setPadding(0, 0, 0, 0);
            sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton b, boolean v) {
                    ai.setAppEnabled(key, v);
                }
            });
            box.addView(sw, ui.matchWrap());
            box.addView(ui.text("Capabilities: " + a.optString("capabilities"), 11.5f, Color.parseColor("#7DD3FC"), false));
            box.addView(ui.text("Limit: " + a.optString("limitation"), 11.5f, Ui.SUB, false));
            LinearLayout.LayoutParams lp = ui.matchWrap();
            lp.bottomMargin = ui.dp(8);
            card.addView(box, lp);
        }
        content.addView(card);
    }

    // ------------------------------------------------------------------ status
    private void renderStatus() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("AI PROVIDER & PERMISSION STATUS"));
        addStatus(card, "AI provider / model", ai.effectiveAiLabel());
        addStatus(card, "Primary model", ai.primaryModelLabel());
        addStatus(card, "Notification access", Ui.isNotificationAccessEnabled(this) ? "ON" : "OFF");
        addStatus(card, "Overlay permission", AssistantActionReceiver.canOverlay(this) ? "Granted" : "Not granted");
        addStatus(card, "Microphone", AssistantVoice.micPermissionGranted(this) ? "Granted" : "Not granted");
        addStatus(card, "Floating character", as.enabled() ? (as.hidden() ? "Hidden" : "Visible") : "OFF");
        addStatus(card, "Character / animation", as.character() + " · " + as.animation());
        addStatus(card, "Language", as.languagePref());
        addStatus(card, "Reactions recorded", String.valueOf(as.reactionLog().length()));
        if (!AssistantActionReceiver.canOverlay(this)) {
            TextView grant = ui.outlineButton("Grant Overlay Permission", Color.parseColor("#38BDF8"), Ui.TEXT,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { askOverlayPermission(); }
                    });
            LinearLayout.LayoutParams lp = ui.matchWrap();
            lp.topMargin = ui.dp(8);
            card.addView(grant, lp);
        }
        card.addView(ui.divider());
        card.addView(ui.sectionLabel("ON-DEVICE DIAGNOSTICS"));
        final TextView diag = ui.text("Tap Run Diagnostics to check file extraction, language mapping and commands.",
                12f, Ui.SUB, false);
        diag.setLineSpacing(2f, 1.25f);
        card.addView(diag);
        card.addView(ui.outlineButton("🩺 Run Diagnostics", Color.parseColor("#6EE7B7"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { runDiagnostics(diag); }
                }), ui.matchWrap());
        if (autoRunDiag) {
            autoRunDiag = false;
            runDiagnostics(diag);
        }
        card.addView(ui.divider());
        card.addView(ui.sectionLabel("RECENT ACTIVITY"));
        JSONArray log = ConversationStore.log(this);
        int from = Math.max(0, log.length() - 6);
        for (int i = log.length() - 1; i >= from; i--) {
            JSONObject e = log.optJSONObject(i);
            if (e == null) continue;
            card.addView(ui.text(ConversationStore.timeLabel(e.optLong("ts"))
                    + " · " + e.optString("app", "") + " · " + e.optString("status", "")
                    + (e.optString("incoming", "").isEmpty() ? "" : " · " + e.optString("incoming", "")),
                    11.5f, Ui.SUB, false));
        }
        content.addView(card);
    }

    private void runDiagnostics(final TextView diag) {
        if (diag == null) return;
        diag.setText("Running checks…");
        WORK.execute(new Runnable() {
            @Override public void run() {
                final String report = SelfTest.run(AssistantActivity.this);
                try {
                    java.io.File f = new java.io.File(getExternalFilesDir(null), "selftest-report.txt");
                    java.io.FileWriter w = new java.io.FileWriter(f);
                    w.write(report);
                    w.close();
                } catch (Throwable ignored) { }
                MAIN.post(new Runnable() {
                    @Override public void run() { diag.setText(report); }
                });
            }
        });
    }

    private void addStatus(LinearLayout card, String k, String v) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.addView(ui.text(k, 13f, Ui.SUB, false), ui.wei(1));
        TextView val = ui.text(v, 13f, Ui.TEXT, true);
        r.addView(val);
        card.addView(r, ui.matchWrap());
    }

    // ------------------------------------------------------------------ history
    private void renderHistory() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("CONVERSATION HISTORY"));
        JSONArray cs = ConversationStore.conversations(this, 20);
        if (cs.length() == 0) {
            card.addView(ui.text("Abhi tak koi conversation save nahi hui.", 13f, Ui.SUB, false));
        } else {
            for (int i = 0; i < cs.length(); i++) {
                JSONObject c = cs.optJSONObject(i);
                if (c == null) continue;
                card.addView(ui.text((c.optBoolean("stopped") ? "⏸️ " : "💬 ")
                        + c.optString("app", "") + " · " + c.optString("sender", "")
                        + "  (" + c.optInt("count", 0) + " msgs)", 13f, Ui.BODY, false));
            }
        }
        card.addView(ui.divider());
        card.addView(ui.outlineButton("Open full AI Chat", Color.parseColor("#8B5CF6"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        startActivity(new Intent(AssistantActivity.this, ChatActivity.class));
                    }
                }));
        card.addView(ui.space(8));
        card.addView(ui.outlineButton("Back to Auto Reply dashboard", Color.parseColor("#38BDF8"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        startActivity(new Intent(AssistantActivity.this, MainActivity.class));
                    }
                }));
        content.addView(card);
    }
}
