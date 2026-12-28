package com.buddyapps.autoreply;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.buddyapps.autoreply.ai.AiClient;
import com.buddyapps.autoreply.ai.AiStore;

import org.json.JSONArray;
import org.json.JSONObject;

/** AI provider dashboard: configure providers, set primary/fallback, test connections. */
public class ProvidersActivity extends Activity {
    private Ui ui;
    private AiStore store;
    private LinearLayout listBox;
    private TextView summary;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        ui = new Ui(this);
        store = new AiStore(this);

        LinearLayout root = new LinearLayout(this);
        setContentView(ui.scrollRoot(root, 20, 24, 40));

        root.addView(ui.topBar("AI Providers", "Multi-model engine · primary → fallback"));
        root.addView(ui.space(16));

        LinearLayout sumCard = ui.card();
        sumCard.addView(ui.sectionLabel("ROUTING"));
        summary = ui.text("", 13f, Ui.TEXT, false);
        summary.setLineSpacing(ui.dp(2), 1f);
        sumCard.addView(summary);
        TextView note = ui.text("Reply pehle Primary provider se banta hai. Wo fail ho (network, quota, key error) to automatically Fallback try hota hai — phir baaki configured providers. Har key Android Keystore me AES-256-GCM se encrypted rehti hai.", 12.5f, Ui.SUB, false);
        note.setLineSpacing(ui.dp(2), 1f);
        note.setPadding(0, ui.dp(10), 0, 0);
        sumCard.addView(note);
        root.addView(sumCard);
        root.addView(ui.space(14));

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox, ui.matchWrap());
        root.addView(ui.space(14));

        TextView addOpenAi = ui.outlineButton("+ OpenAI-compatible provider add karein", Color.parseColor("#668B5CF6"), Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                promptAdd("openai");
            }
        });
        root.addView(addOpenAi, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(ui.space(8));
        TextView addClaude = ui.outlineButton("+ Anthropic-style provider add karein", Color.parseColor("#668B5CF6"), Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                promptAdd("anthropic");
            }
        });
        root.addView(addClaude, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        refreshList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ui != null) refreshList();
    }

    private void refreshList() {
        if (listBox == null) return;
        store = new AiStore(this);
        listBox.removeAllViews();
        String primary = store.primaryId();
        String fallback = store.fallbackId();
        summary.setText("Primary: " + store.providerName(primary) + (store.isConfigured(primary) ? " ✓" : " (not configured)")
                + "\nFallback: " + (fallback.isEmpty() ? "None" : store.providerName(fallback) + (store.isConfigured(fallback) ? " ✓" : " (not configured)"))
                + "\nEffective: " + store.effectiveAiLabel()
                + "\nRequests: " + store.stat("stat_requests") + " · Failures: " + store.stat("stat_failures")
                + " · Tokens in " + store.stat("stat_in") + " / out " + store.stat("stat_out")
                + " · Failovers: " + store.stat("stat_failover"));

        JSONArray ps = store.providers();
        for (int i = 0; i < ps.length(); i++) {
            JSONObject p = ps.optJSONObject(i);
            if (p == null) continue;
            listBox.addView(providerCard(p));
            listBox.addView(ui.space(12));
        }
    }

    private View providerCard(final JSONObject p) {
        final String id = p.optString("id");
        LinearLayout card = ui.card();

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = ui.text(p.optString("name", id), 17f, Ui.TEXT, true);
        head.addView(name, ui.wei(1));

        boolean isPrimary = id.equals(store.primaryId());
        boolean isFallback = id.equals(store.fallbackId());
        if (isPrimary) {
            TextView b = ui.chip("PRIMARY", Color.WHITE, Ui.ACCENT, Ui.ACCENT);
            head.addView(b, chipLp());
        }
        if (isFallback) {
            TextView b = ui.chip("FALLBACK", Ui.GOLD, Color.parseColor("#33F59E0B"), Color.parseColor("#66F59E0B"));
            head.addView(b, chipLp());
        }
        card.addView(head, ui.matchWrap());

        boolean configured = store.isConfigured(id);
        String stat = store.providerStatus(id);
        String chipText;
        int fg, bg, stroke;
        if (!configured) {
            chipText = "SETUP CHAHIYE";
            fg = Ui.AMBER;
            bg = Color.parseColor("#33F59E0B");
            stroke = Color.parseColor("#80F59E0B");
        } else if ("ok".equals(stat)) {
            chipText = "CONNECTED";
            fg = Ui.GREEN;
            bg = Color.parseColor("#3322C55E");
            stroke = Color.parseColor("#8022C55E");
        } else if ("error".equals(stat)) {
            chipText = "ERROR";
            fg = Ui.RED;
            bg = Color.parseColor("#33EF4444");
            stroke = Color.parseColor("#80EF4444");
        } else {
            chipText = "KEY SAVED";
            fg = Color.parseColor("#B9A4FF");
            bg = Color.parseColor("#338B5CF6");
            stroke = Color.parseColor("#808B5CF6");
        }
        TextView statusChip = ui.chip(chipText, fg, bg, stroke);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = ui.dp(8);
        card.addView(statusChip, slp);

        TextView meta = ui.text("Model: " + (p.optString("model", "").isEmpty() ? "—" : p.optString("model", ""))
                + "\nBase URL: " + p.optString("baseUrl", "")
                + "\nAPI key: " + (store.secure().has("sk_" + id) ? store.secure().hint("sk_" + id) : (AiStore.isLocal(p.optString("baseUrl", "")) ? "not needed (local)" : "not set")), 12.5f, Ui.SUB, false);
        meta.setLineSpacing(ui.dp(2), 1f);
        meta.setPadding(0, ui.dp(10), 0, 0);
        card.addView(meta);

        if ("error".equals(stat)) {
            String err = store.providerError(id);
            if (!err.isEmpty()) {
                TextView e = ui.text("Last error: " + err, 12f, Color.parseColor("#F19A9A"), false);
                e.setPadding(0, ui.dp(6), 0, 0);
                e.setLineSpacing(ui.dp(1.5f), 1f);
                card.addView(e);
            }
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = ui.matchWrap();
        rlp.topMargin = ui.dp(12);
        row.addView(ui.outlineButton("Edit", Color.parseColor("#558B5CF6"), Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(ProvidersActivity.this, ProviderEditActivity.class);
                i.putExtra("providerId", id);
                startActivity(i);
            }
        }), ui.wei(1));
        View sp1 = new View(this);
        row.addView(sp1, new LinearLayout.LayoutParams(ui.dp(8), 1));
        row.addView(ui.outlineButton("Test", Color.parseColor("#5522C55E"), Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testProvider(id);
            }
        }), ui.wei(1));
        card.addView(row, rlp);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2lp = ui.matchWrap();
        r2lp.topMargin = ui.dp(8);
        row2.addView(ui.outlineButton(isPrimary ? "Primary ✓" : "Set Primary", Color.parseColor("#558B5CF6"), isPrimary ? Ui.GREEN : Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!store.isConfigured(id)) {
                    ui.toast("Pehle key/model save karein");
                }
                store.setPrimary(id);
                refreshList();
                ui.toast(store.providerName(id) + " primary set ho gaya");
            }
        }), ui.wei(1));
        View sp2 = new View(this);
        row2.addView(sp2, new LinearLayout.LayoutParams(ui.dp(8), 1));
        row2.addView(ui.outlineButton(isFallback ? "Fallback ✓" : "Set Fallback", Color.parseColor("#55F59E0B"), isFallback ? Ui.GOLD : Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                store.setFallback(isFallback ? "" : id);
                refreshList();
                ui.toast(isFallback ? "Fallback hata diya" : store.providerName(id) + " fallback set ho gaya");
            }
        }), ui.wei(1));
        card.addView(row2, r2lp);
        return card;
    }

    private LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = ui.dp(6);
        return lp;
    }

    private void testProvider(final String id) {
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Test connection · " + store.providerName(id))
                .setMessage("Testing…")
                .setPositiveButton("Band karein", null)
                .show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String result = AiClient.testConnection(new AiStore(getApplicationContext()), id);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            dialog.setMessage(result);
                        } catch (Throwable ignored) {
                        }
                        refreshList();
                    }
                });
            }
        }, "onlypk-test").start();
    }

    private void promptAdd(final String kind) {
        final EditText input = new EditText(this);
        input.setHint(kind.equals("anthropic") ? "e.g. My Claude proxy" : "e.g. Groq / OpenRouter / Local");
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Color.parseColor("#6B7686"));
        input.setBackground(ui.outline(Ui.CARD_2, Ui.STROKE, 12, 1f));
        int pad = ui.dp(16);
        input.setPadding(pad, pad, pad, pad);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
        wrap.addView(input, ui.matchWrap());
        new AlertDialog.Builder(this)
                .setTitle("Naya provider")
                .setView(wrap)
                .setPositiveButton("Add", (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    String newId = store.addCustomProvider(kind, name.isEmpty() ? "Custom Provider" : name);
                    Intent i = new Intent(ProvidersActivity.this, ProviderEditActivity.class);
                    i.putExtra("providerId", newId);
                    startActivity(i);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
