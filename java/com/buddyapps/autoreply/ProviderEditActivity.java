package com.buddyapps.autoreply;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.buddyapps.autoreply.ai.AiClient;
import com.buddyapps.autoreply.ai.AiStore;

import org.json.JSONObject;

import java.util.List;

/** Add/edit one AI provider: base URL, model, API key (encrypted), stream/vision flags, test. */
public class ProviderEditActivity extends Activity {
    private Ui ui;
    private AiStore store;
    private String id;

    private EditText nameField;
    private EditText baseField;
    private EditText modelField;
    private EditText keyField;
    private CheckBox visionBox;
    private CheckBox streamBox;
    private TextView testResult;
    private TextView keyInfo;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        ui = new Ui(this);
        store = new AiStore(this);
        id = getIntent().getStringExtra("providerId");
        JSONObject p = store.provider(id);
        if (p.length() == 0) {
            ui.toast("Provider nahi mila");
            finish();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        setContentView(ui.scrollRoot(root, 20, 24, 40));

        root.addView(ui.topBar(p.optString("name", "Provider"), "kind: " + p.optString("kind", "openai") + " · id: " + id));
        root.addView(ui.space(16));

        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("CONNECTION"));

        nameField = addField(card, "Display name", "e.g. OpenAI", p.optString("name", ""), Ui.textInput());
        card.addView(ui.space(10));
        String kind = p.optString("kind", "openai");
        String baseHint;
        if ("gemini".equals(kind)) baseHint = "https://generativelanguage.googleapis.com";
        else if ("anthropic".equals(kind)) baseHint = "https://api.anthropic.com";
        else baseHint = "https://api.openai.com/v1";
        baseField = addField(card, "Base URL", baseHint, p.optString("baseUrl", ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        card.addView(ui.space(4));
        card.addView(ui.text("OpenAI-compatible: .../v1 · Gemini: https://generativelanguage.googleapis.com · Claude: https://api.anthropic.com · Local: http://localhost:11434/v1", 11.5f, Ui.SUB, false), ui.matchWrap());
        card.addView(ui.space(10));
        modelField = addField(card, "Model ID", "e.g. gemini-2.5-flash / gpt-4o-mini / deepseek-chat", p.optString("model", ""), Ui.textInput());
        TextView loadModels = ui.outlineButton("Available models load karein (saved key se)", Color.parseColor("#558B5CF6"), Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadModels();
            }
        });
        LinearLayout.LayoutParams lmlp = ui.matchWrap();
        lmlp.topMargin = ui.dp(8);
        lmlp.bottomMargin = ui.dp(10);
        card.addView(loadModels, lmlp);

        String keyHint;
        if (store.secure().has("sk_" + id)) keyHint = "Saved: " + store.secure().hint("sk_" + id) + " — badalne ke liye nayi key likhein";
        else keyHint = "API key (local providers ke liye khali chhod sakte hain)";
        keyField = addField(card, "API key", keyHint, "", Ui.passwordInput());
        card.addView(ui.space(4));
        keyInfo = ui.text("Key Android Keystore (AES-256-GCM) me encrypted save hoti hai. Khali chhodne par purani key waise hi rahegi.", 11.5f, Ui.SUB, false);
        keyInfo.setLineSpacing(ui.dp(1.5f), 1f);
        card.addView(keyInfo, ui.matchWrap());
        if (store.secure().has("sk_" + id)) {
            TextView removeKey = ui.text("Saved key hatao", 12.5f, Color.parseColor("#F19A9A"), true);
            removeKey.setPadding(0, ui.dp(8), 0, 0);
            removeKey.setClickable(true);
            removeKey.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    store.setProviderKey(id, "");
                    keyField.setText("");
                    ui.toast("API key hata di gayi");
                    recreate();
                }
            });
            card.addView(removeKey);
        }

        card.addView(ui.divider());
        visionBox = new CheckBox(this);
        visionBox.setText("Vision (image input) supported");
        visionBox.setTextColor(Ui.TEXT);
        visionBox.setTextSize(14f);
        visionBox.setChecked(p.optBoolean("vision", true));
        card.addView(visionBox, ui.matchWrap());
        streamBox = new CheckBox(this);
        streamBox.setText("Streaming supported (chat streaming)");
        streamBox.setTextColor(Ui.TEXT);
        streamBox.setTextSize(14f);
        streamBox.setChecked(p.optBoolean("stream", true));
        card.addView(streamBox, ui.matchWrap());

        root.addView(card);
        root.addView(ui.space(14));

        LinearLayout actions = ui.card();
        actions.addView(ui.sectionLabel("ACTIONS"));
        TextView save = ui.button("Save provider", Ui.ACCENT, Color.WHITE, 15, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (save(false)) {
                    ui.toast("Provider save ho gaya");
                    finish();
                }
            }
        });
        actions.addView(save, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(50)));
        actions.addView(ui.space(10));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(ui.outlineButton("Save & Test", Color.parseColor("#5522C55E"), Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (save(false)) testConnection();
            }
        }), ui.wei(1));
        View sp = new View(this);
        row.addView(sp, new LinearLayout.LayoutParams(ui.dp(8), 1));
        row.addView(ui.outlineButton("Save & Primary", Color.parseColor("#558B5CF6"), Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (save(false)) {
                    store.setPrimary(id);
                    ui.toast("Save ho gaya · primary set");
                    finish();
                }
            }
        }), ui.wei(1));
        actions.addView(row, ui.matchWrap());
        actions.addView(ui.space(8));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.addView(ui.outlineButton("Save & Fallback", Color.parseColor("#55F59E0B"), Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (save(false)) {
                    store.setFallback(id);
                    ui.toast("Save ho gaya · fallback set");
                    finish();
                }
            }
        }), ui.wei(1));
        View sp2 = new View(this);
        row2.addView(sp2, new LinearLayout.LayoutParams(ui.dp(8), 1));
        if (!p.optBoolean("builtin", true)) {
            row2.addView(ui.outlineButton("Delete", Color.parseColor("#55EF4444"), Color.parseColor("#F19A9A"), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmDelete();
                }
            }), ui.wei(1));
        }
        actions.addView(row2, ui.matchWrap());

        testResult = ui.text("", 13f, Ui.TEXT, false);
        testResult.setLineSpacing(ui.dp(2), 1f);
        testResult.setPadding(0, ui.dp(12), 0, 0);
        actions.addView(testResult, ui.matchWrap());
        root.addView(actions);

        root.addView(ui.space(12));
        root.addView(ui.text("Test connection provider ko ek chhota ping bhejta hai (models list ya single word reply). Isme token cost bahut kam/zero hota hai.", 12f, Ui.SUB, false), ui.matchWrap());
    }

    private EditText addField(LinearLayout parent, String label, String hint, String value, int type) {
        LinearLayout col = ui.field(label, hint, value, type);
        parent.addView(col, ui.matchWrap());
        EditText e = null;
        for (int i = 0; i < col.getChildCount(); i++) {
            if (col.getChildAt(i) instanceof EditText) e = (EditText) col.getChildAt(i);
        }
        return e;
    }

    private boolean save(boolean quiet) {
        JSONObject p = store.provider(id);
        if (p.length() == 0) return false;
        try {
            String name = nameField.getText().toString().trim();
            String base = baseField.getText().toString().trim();
            while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
            String model = modelField.getText().toString().trim();
            String key = keyField.getText().toString().trim();
            if (base.isEmpty()) {
                ui.toast("Base URL zaroori hai");
                return false;
            }
            if (name.isEmpty()) name = p.optString("name", "Provider");
            p.put("name", name);
            p.put("baseUrl", base);
            p.put("model", model);
            p.put("vision", visionBox.isChecked());
            p.put("stream", streamBox.isChecked());
            if (!key.isEmpty()) {
                if (!store.setProviderKey(id, key)) {
                    ui.toast("Key encrypt karke save nahi ho payi");
                    return false;
                }
                p.put("keyHint", store.secure().hint("sk_" + id));
            }
            if (store.isConfigured(id)) {
                p.put("status", "saved");
            } else {
                p.put("status", "not_configured");
            }
            store.updateProvider(p);
            store.clearProviderStatus(id);
            return true;
        } catch (Throwable t) {
            ui.toast("Save fail: " + t.getMessage());
            return false;
        }
    }

    /** Saves the form, then asks the provider for its model list using the saved encrypted key. */
    private void loadModels() {
        if (!save(false)) return;
        testResult.setTextColor(Ui.SUB);
        testResult.setText("Available models load ho rahe hain…");
        ui.toast("Models load ho rahe hain…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final AiStore st = new AiStore(getApplicationContext());
                final JSONObject provider = st.provider(id);
                final String key = st.providerKey(id);
                List<String> models = null;
                String error = null;
                try {
                    models = AiClient.listModels(provider, key);
                } catch (Throwable t) {
                    error = AiClient.friendly(t);
                }
                final List<String> found = models;
                final String err = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        if (found == null || found.isEmpty()) {
                            String msg = err != null ? "Models load nahi hue: " + err
                                    : "Models list khali aayi — model ID manually daalein.";
                            testResult.setTextColor(Color.parseColor("#F19A9A"));
                            testResult.setText(msg);
                            return;
                        }
                        testResult.setTextColor(Ui.GREEN);
                        testResult.setText(found.size() + " models mile — list se model chunein.");
                        showModelPicker(found);
                    }
                });
            }
        }, "onlypk-models").start();
    }

    private void showModelPicker(final List<String> models) {
        String[] items = new String[models.size()];
        for (int i = 0; i < models.size(); i++) items[i] = models.get(i);
        new AlertDialog.Builder(this)
                .setTitle("Available models (" + models.size() + ")")
                .setItems(items, (dialog, which) -> {
                    String picked = models.get(which);
                    modelField.setText(picked);
                    modelField.setSelection(picked.length());
                    ui.toast("Model chuna: " + picked + " — ab Save provider dabayein");
                })
                .setNegativeButton("Band karein", null)
                .show();
    }

    private void testConnection() {
        testResult.setTextColor(Ui.SUB);
        testResult.setText("Testing… (network call)");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String result = AiClient.testConnection(new AiStore(getApplicationContext()), id);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        testResult.setText(result);
                        testResult.setTextColor(result.startsWith("Connected") ? Ui.GREEN : Color.parseColor("#F19A9A"));
                    }
                });
            }
        }, "onlypk-test").start();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("Provider delete karein?")
                .setMessage("Is provider ki API key bhi securely delete ho jayegi.")
                .setPositiveButton("Delete", (dialog, which) -> {
                    store.removeProvider(id);
                    ui.toast("Provider delete ho gaya");
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
