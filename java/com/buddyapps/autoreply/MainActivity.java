package com.buddyapps.autoreply;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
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
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.buddyapps.autoreply.ai.AiStore;
import com.buddyapps.autoreply.assistant.AssistantActionReceiver;
import com.buddyapps.autoreply.assistant.AssistantActivity;
import com.buddyapps.autoreply.assistant.AssistantSettingsActivity;
import com.buddyapps.autoreply.assistant.AssistantStore;
import com.buddyapps.autoreply.assistant.FilesActivity;
import com.buddyapps.autoreply.assistant.OnlyPkActivity;
import com.buddyapps.autoreply.data.ConversationStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/** OnlyPK Auto Reply — main dashboard. */
public class MainActivity extends Activity {
    private Ui ui;
    private SharedPreferences prefs;
    private boolean updating = false;

    private TextView statusText;
    private View statusDot;
    private TextView accessBtn;
    private Switch enableSwitch;
    private CheckBox skipGroups;
    private TextView sentCount;
    private TextView skippedCount;
    private TextView lastLine;
    private TextView lastReply;
    private TextView badge;
    private TextView modeLine;
    private TextView aiLine;
    private TextView usageLine;
    private TextView appsLine;
    private LinearLayout convBox;
    private LinearLayout activityBox;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (routeDeepLink(getIntent())) return;
        prefs = getSharedPreferences(AutoReplyService.PREFS, Context.MODE_PRIVATE);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        ui = new Ui(this);

        LinearLayout root = new LinearLayout(this);
        setContentView(ui.scrollRoot(root, 20, 26, 36));

        root.addView(buildHeader());
        root.addView(ui.space(18));
        root.addView(buildAccessCard());
        root.addView(ui.space(14));
        root.addView(buildToggleCard());
        root.addView(ui.space(14));
        root.addView(buildActionsCard());
        root.addView(ui.space(14));
        root.addView(buildStatsCard());
        root.addView(ui.space(14));
        root.addView(buildConversationsCard());
        root.addView(ui.space(14));
        root.addView(buildActivityCard());
        root.addView(ui.space(14));
        root.addView(buildAppsCard());
        root.addView(ui.space(14));
        root.addView(buildHowCard());
        root.addView(ui.space(18));

        String version = "3.4";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) { }
        TextView footer = ui.text("OnlyPK Auto Reply v" + version + " · local-first · API keys Android Keystore me encrypted", 11.5f, Ui.SUB, false);
        footer.setGravity(Gravity.CENTER);
        root.addView(footer, ui.matchWrap());

        refresh();
    }

    /** Internal deep links used by shortcuts, automation and on-device verification. */
    private boolean routeDeepLink(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction()) || intent.getData() == null) return false;
        String host = intent.getData().getHost();
        if (host == null) return false;
        if ("jarvis".equals(host)) {
            OnlyPkActivity.open(this);
            finish();
            return true;
        }
        if ("files".equals(host)) {
            FilesActivity.open(this);
            finish();
            return true;
        }
        if ("settings".equals(host) || "assistant-settings".equals(host)) {
            startActivity(new Intent(this, AssistantSettingsActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
            return true;
        }
        String tab = AssistantActivity.TAB_CHAT;
        if ("vision".equals(host)) tab = AssistantActivity.TAB_VISION;
        else if ("voice".equals(host)) tab = AssistantActivity.TAB_VOICE;
        else if ("reactions".equals(host)) tab = AssistantActivity.TAB_REACTIONS;
        else if ("commands".equals(host)) tab = AssistantActivity.TAB_COMMANDS;
        else if ("apps".equals(host)) tab = AssistantActivity.TAB_APPS;
        else if ("history".equals(host)) tab = AssistantActivity.TAB_HISTORY;
        else if ("files-tab".equals(host)) tab = AssistantActivity.TAB_FILES;
        else if ("status".equals(host) || "diagnostics".equals(host)) tab = AssistantActivity.TAB_STATUS;
        Intent next = new Intent(this, AssistantActivity.class);
        next.putExtra("tab", tab);
        if ("diagnostics".equals(host)) next.putExtra("run_diag", true);
        next.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(next);
        finish();
        return true;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (routeDeepLink(intent)) return;
        setIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ui != null) refresh();
        if (new AssistantStore(this).enabled() && AssistantActionReceiver.canOverlay(this)) {
            AssistantActionReceiver.startIfAllowed(this);
        }
    }

    private View buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LogoView logo = new LogoView(this);
        logo.setAnimated(true);
        row.addView(logo, new LinearLayout.LayoutParams(ui.dp(62), ui.dp(62)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = ui.dp(10);
        row.addView(col, clp);

        col.addView(ui.text("OnlyPK", 24f, Ui.TEXT, true));
        TextView sub = ui.text("Auto Reply", 14f, Ui.GOLD, true);
        sub.setPadding(0, ui.dp(1), 0, 0);
        col.addView(sub);
        TextView tag = ui.text("Har message ka jawab, usi bhasha me", 11.5f, Ui.SUB, false);
        tag.setPadding(0, ui.dp(2), 0, 0);
        col.addView(tag);

        badge = ui.text("SETUP", 10.5f, Ui.AMBER, true);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(5));
        badge.setBackground(ui.outline(Color.parseColor("#33F59E0B"), Color.parseColor("#80F59E0B"), 999, 1f));
        row.addView(badge);
        return row;
    }

    private View buildAccessCard() {
        LinearLayout card = ui.card();

        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusDot = new View(this);
        statusRow.addView(statusDot, new LinearLayout.LayoutParams(ui.dp(11), ui.dp(11)));
        statusText = ui.text("Notification access check ho raha hai…", 15.5f, Ui.TEXT, true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = ui.dp(10);
        statusRow.addView(statusText, slp);
        card.addView(statusRow);
        card.addView(ui.space(8));

        TextView desc = ui.text("Auto Reply ko notifications padhne ki permission chahiye — sirf ek baar on karna hoga. Uske baad naya message aate hi reply khud chala jayega.", 13f, Ui.SUB, false);
        desc.setLineSpacing(ui.dp(2), 1f);
        card.addView(desc);
        card.addView(ui.space(14));

        accessBtn = ui.button("Enable Notification Access", Ui.ACCENT, Color.WHITE, 15, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAccessSettings();
            }
        });
        card.addView(accessBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(50)));
        return card;
    }

    private View buildToggleCard() {
        LinearLayout card = ui.card();

        enableSwitch = new Switch(this);
        enableSwitch.setText("Auto reply ON");
        enableSwitch.setTextColor(Ui.TEXT);
        enableSwitch.setTextSize(15.5f);
        enableSwitch.setTypeface(Typeface.DEFAULT_BOLD);
        enableSwitch.setPadding(0, ui.dp(2), 0, ui.dp(2));
        enableSwitch.setChecked(prefs.getBoolean(AutoReplyService.KEY_ENABLED, true));
        enableSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (updating) return;
                prefs.edit().putBoolean(AutoReplyService.KEY_ENABLED, isChecked).apply();
                refresh();
            }
        });
        card.addView(enableSwitch, ui.matchWrap());
        card.addView(ui.space(4));
        card.addView(ui.text("OFF karne par koi auto-reply nahi jayega.", 12.5f, Ui.SUB, false));

        card.addView(ui.divider());
        modeLine = ui.text("", 13.5f, Ui.TEXT, true);
        card.addView(modeLine);
        aiLine = ui.text("", 12.5f, Ui.SUB, false);
        aiLine.setPadding(0, ui.dp(3), 0, 0);
        card.addView(aiLine);
        appsLine = ui.text("", 12.5f, Color.parseColor("#B9A4FF"), false);
        appsLine.setPadding(0, ui.dp(3), 0, 0);
        card.addView(appsLine);
        TextView settingsBtn = ui.outlineButton("Behaviour, apps & AI settings", Color.parseColor("#558B5CF6"), Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = ui.dp(10);
        card.addView(settingsBtn, blp);

        card.addView(ui.divider());
        skipGroups = new CheckBox(this);
        skipGroups.setText("Group chats skip karo");
        skipGroups.setTextColor(Ui.TEXT);
        skipGroups.setTextSize(14.5f);
        skipGroups.setPadding(0, 0, 0, 0);
        skipGroups.setChecked(prefs.getBoolean(AutoReplyService.KEY_SKIP_GROUPS, false));
        skipGroups.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (updating) return;
                prefs.edit().putBoolean(AutoReplyService.KEY_SKIP_GROUPS, isChecked).apply();
            }
        });
        card.addView(skipGroups, ui.matchWrap());
        TextView gnote = ui.text("Tick karne par group messages ka auto-reply nahi jayega.", 12.5f, Ui.SUB, false);
        gnote.setPadding(ui.dp(2), ui.dp(2), 0, 0);
        card.addView(gnote);
        return card;
    }

    private View buildActionsCard() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("DASHBOARD"));

        TextView onlyPk = ui.button("⚡  ONLY PK  ·  JARVIS MODE", Color.parseColor("#0E7490"), Color.WHITE, 16, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                com.buddyapps.autoreply.assistant.OnlyPkActivity.open(MainActivity.this);
            }
        });
        card.addView(onlyPk, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(52)));
        card.addView(ui.space(8));

        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        r1.addView(actionButton("AI Providers", ProvidersActivity.class, Ui.ACCENT), buttonLp(true));
        r1.addView(actionButton("Settings", SettingsActivity.class, Ui.ACCENT), buttonLp(false));
        card.addView(r1, ui.matchWrap());

        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2lp = ui.matchWrap();
        r2lp.topMargin = ui.dp(8);
        r2.addView(actionButton("Contacts", ContactsActivity.class, Ui.ACCENT), buttonLp(true));
        r2.addView(actionButton("AI Chat", ChatActivity.class, Ui.ACCENT), buttonLp(false));
        card.addView(r2, r2lp);

        LinearLayout r3 = new LinearLayout(this);
        r3.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r3lp = ui.matchWrap();
        r3lp.topMargin = ui.dp(8);
        r3.addView(actionButton("Permissions & Apps", PermissionsActivity.class, Ui.GOLD), buttonLp(true));
        TextView sim = ui.outlineButton("Simulator", Ui.ACCENT, Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSimulator();
            }
        });
        r3.addView(sim, buttonLp(false));
        card.addView(r3, r3lp);

        LinearLayout r4 = new LinearLayout(this);
        r4.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r4lp = ui.matchWrap();
        r4lp.topMargin = ui.dp(8);
        r4.addView(actionButton("✨ AI Assistant", AssistantActivity.class, Color.parseColor("#38BDF8")), buttonLp(true));
        r4.addView(actionButton("Assistant Settings", AssistantSettingsActivity.class, Color.parseColor("#38BDF8")), buttonLp(false));
        card.addView(r4, r4lp);
        return card;
    }

    private LinearLayout.LayoutParams buttonLp(boolean left) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (left) lp.rightMargin = ui.dp(4);
        else lp.leftMargin = ui.dp(4);
        return lp;
    }

    private TextView actionButton(String label, final Class<?> target, int stroke) {
        return ui.outlineButton(label, stroke, Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, target));
            }
        });
    }

    private View buildStatsCard() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("LIVE STATUS"));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout c1 = statColumn("REPLIES SENT", "sentCount");
        sentCount = (TextView) c1.getChildAt(0);
        row.addView(c1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout c2 = statColumn("SKIPPED", "skippedCount");
        skippedCount = (TextView) c2.getChildAt(0);
        row.addView(c2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.addView(row);
        card.addView(ui.divider());

        usageLine = ui.text("", 12.5f, Ui.SUB, false);
        card.addView(usageLine);
        card.addView(ui.divider());

        TextView lbl = ui.text("LAST REPLY", 10.5f, Ui.SUB, true);
        lbl.setLetterSpacing(0.08f);
        card.addView(lbl);
        lastLine = ui.text("Abhi tak koi reply nahi gaya", 14f, Ui.TEXT, true);
        lastLine.setPadding(0, ui.dp(5), 0, 0);
        card.addView(lastLine);
        lastReply = ui.text("", 12.5f, Ui.SUB, false);
        lastReply.setPadding(0, ui.dp(4), 0, 0);
        card.addView(lastReply);
        return card;
    }

    private LinearLayout statColumn(String label, String tag) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView value = ui.text("0", 30f, Ui.TEXT, true);
        col.addView(value);
        TextView lbl = ui.text(label, 10.5f, Ui.SUB, true);
        lbl.setLetterSpacing(0.08f);
        col.addView(lbl);
        return col;
    }

    private View buildConversationsCard() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("CONVERSATIONS · STOP / RESUME"));
        TextView note = ui.text("Kisi chat ko Stop karein to us chat par aage koi auto-reply nahi jayega (aayi hui messages memory me save hoti rahengi). Resume karne par AI pichhli baaton ko dhyan me rakhkar phir se jawab dega.", 12.5f, Ui.SUB, false);
        note.setLineSpacing(ui.dp(2), 1f);
        card.addView(note);
        card.addView(ui.space(8));
        convBox = new LinearLayout(this);
        convBox.setOrientation(LinearLayout.VERTICAL);
        card.addView(convBox, ui.matchWrap());
        return card;
    }

    private void refreshConversations() {
        if (convBox == null) return;
        convBox.removeAllViews();
        JSONArray list = ConversationStore.conversations(this, 8);
        int shown = 0;
        for (int i = 0; i < list.length(); i++) {
            final JSONObject c = list.optJSONObject(i);
            if (c == null) continue;
            final String key = c.optString("key", "");
            final String app = c.optString("app", "");
            final String sender = c.optString("sender", "");
            final boolean stopped = c.optBoolean("stopped", false);
            final long ts = c.optLong("ts", 0);
            // Simulator test chats only show up while stopped (so they can be resumed from here).
            if (!stopped && key.contains("::sim::")) continue;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rlp = ui.matchWrap();
            rlp.topMargin = ui.dp(6);
            rlp.bottomMargin = ui.dp(6);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            String name = app + (sender.isEmpty() ? "" : " · " + sender);
            TextView title = ui.text(name, 14f, Ui.TEXT, true);
            title.setMaxLines(1);
            col.addView(title);
            TextView stat = ui.text((stopped ? "STOPPED · auto-reply band" : "Active")
                    + (ts > 0 ? " · " + ConversationStore.timeLabel(ts) : ""), 11.5f, stopped ? Ui.AMBER : Ui.GREEN, false);
            stat.setPadding(0, ui.dp(2), 0, 0);
            col.addView(stat);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.rightMargin = ui.dp(10);
            row.addView(col, clp);

            TextView btn = ui.outlineButton(stopped ? "Resume" : "Stop", stopped ? Ui.GREEN : Ui.AMBER, Ui.TEXT, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ConversationStore.setStopped(MainActivity.this, key, app, sender, !stopped);
                    ui.toast(stopped ? "Chat resume ho gayi — agli message par reply aayega" : "Chat stop ho gayi — ab is chat par reply nahi jayega");
                    refresh();
                }
            });
            row.addView(btn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (shown > 0) {
                View d = new View(this);
                d.setBackgroundColor(Color.parseColor("#202632"));
                convBox.addView(d, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(1)));
            }
            convBox.addView(row, rlp);
            shown++;
        }
        if (shown == 0) {
            TextView empty = ui.text("Abhi koi chat list me nahi hai. Auto-reply wali chat yahan aayegi — phir yahin se Stop/Resume kar payenge.", 12.5f, Ui.SUB, false);
            empty.setLineSpacing(ui.dp(2), 1f);
            convBox.addView(empty);
        }
    }

    private View buildActivityCard() {
        LinearLayout card = ui.card();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView lbl = ui.sectionLabel("RECENT ACTIVITY");
        head.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView viewAll = ui.text("View all", 12.5f, Color.parseColor("#B9A4FF"), true);
        viewAll.setPadding(ui.dp(8), 0, ui.dp(8), ui.dp(8));
        viewAll.setClickable(true);
        viewAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAllLog();
            }
        });
        head.addView(viewAll);
        TextView clear = ui.text("Clear", 12.5f, Ui.SUB, true);
        clear.setPadding(ui.dp(8), 0, 0, ui.dp(8));
        clear.setClickable(true);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ConversationStore.clearLog(MainActivity.this);
                refresh();
                ui.toast("Activity log clear ho gaya");
            }
        });
        head.addView(clear);
        card.addView(head, ui.matchWrap());

        activityBox = new LinearLayout(this);
        activityBox.setOrientation(LinearLayout.VERTICAL);
        card.addView(activityBox, ui.matchWrap());
        return card;
    }

    private View buildAppsCard() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("SUPPORTED APPS"));

        ui.addChipRow(card, new String[]{"WhatsApp", "Messenger", "Facebook", "Instagram", "TikTok"}, Color.parseColor("#E8EBF2"), Ui.CARD_2, Ui.STROKE);
        ui.addChipRow(card, new String[]{"Facebook Lite", "Threads", "Muse", "SMS"}, Color.parseColor("#E8EBF2"), Ui.CARD_2, Ui.STROKE);

        TextView note = ui.text("Phone me jo apps installed hain unhi ke notifications aate hain. App un notifications par kaam karta hai jinme seedha Reply box hota hai — message aate hi reply chala jata hai.", 12.5f, Ui.SUB, false);
        note.setPadding(0, ui.dp(10), 0, 0);
        note.setLineSpacing(ui.dp(2), 1f);
        card.addView(note);

        TextView warn = ui.text("Comment, like, live, promo ya bina Reply box wali notifications skip hoti hain. Puri chat history read nahi hoti — sirf notification me aaya message/sender padha jata hai.", 12.5f, Color.parseColor("#E5B86A"), false);
        warn.setPadding(0, ui.dp(8), 0, 0);
        warn.setLineSpacing(ui.dp(2), 1f);
        card.addView(warn);
        return card;
    }

    private View buildHowCard() {
        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("KAISE KAAM KARTA HAI"));
        addStep(card, "1", "Notification aaya — app message aur sender ka naam padhta hai.");
        addStep(card, "2", "OTP, bank/payment, password aur emergency wale messages turant skip hote hain.");
        addStep(card, "3", "Bhasha detect hoti hai, phir AI provider (primary → fallback) se reply banta hai — key na ho ya fail ho to usi bhasha ka safe template.");
        addStep(card, "4", "Notification ke Reply box se seedha bhej deta hai — app band ya phone locked ho tab bhi. Manual mode me pehle approval notification aata hai.");
        addStep(card, "5", "Har chat ki apni memory; nayi message ka jawab usi order me jata hai. Same message dobara post ho to duplicate reply nahi, aur apni bheji reply ka echo ignore hota hai.");
        addStep(card, "6", "Settings me per-app switches (WhatsApp, Messenger, Facebook, Instagram, TikTok, SMS...) aur dashboard se kisi bhi chat ko Stop / Resume kar sakte hain.");
        return card;
    }

    private void addStep(LinearLayout parent, String num, String txt) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, ui.dp(5), 0, ui.dp(5));

        TextView n = ui.text(num, 12f, Color.WHITE, true);
        n.setGravity(Gravity.CENTER);
        n.setBackground(ui.fill(Ui.ACCENT_DARK, 999));
        row.addView(n, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));

        TextView t = ui.text(txt, 13f, Ui.BODY, false);
        t.setLineSpacing(ui.dp(1.5f), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = ui.dp(10);
        row.addView(t, lp);
        parent.addView(row);
    }

    private void refresh() {
        if (statusText == null) return;
        boolean listening = Ui.isNotificationAccessEnabled(this);
        boolean enabled = prefs.getBoolean(AutoReplyService.KEY_ENABLED, true);
        AiStore store = new AiStore(this);

        statusText.setText(listening ? "Notification access: ON" : "Notification access: OFF");
        statusText.setTextColor(listening ? Ui.GREEN : Ui.RED);
        statusDot.setBackground(ui.circle(listening ? Ui.GREEN : Ui.RED));
        accessBtn.setText(listening ? "Notification Access Settings" : "Enable Notification Access");

        if (listening && enabled) {
            setBadge("ACTIVE", Color.parseColor("#3322C55E"), Color.parseColor("#9922C55E"), Ui.GREEN);
        } else if (!listening) {
            setBadge("SETUP CHAHIYE", Color.parseColor("#33F59E0B"), Color.parseColor("#99F59E0B"), Ui.AMBER);
        } else {
            setBadge("PAUSED", Color.parseColor("#33EF4444"), Color.parseColor("#99EF4444"), Ui.RED);
        }

        updating = true;
        enableSwitch.setChecked(enabled);
        skipGroups.setChecked(prefs.getBoolean(AutoReplyService.KEY_SKIP_GROUPS, false));
        updating = false;

        boolean aiOn = store.aiEnabled() && store.activeAiReady();
        String mode = store.manualApproval() ? "Manual approval" : "Automatic reply";
        String engine = aiOn ? "AI reply" : "Template reply";
        modeLine.setText(mode + " · " + engine);
        String delay = store.replyDelaySec() > 0 ? " · delay " + store.replyDelaySec() + "s" : "";
        aiLine.setText("AI: " + store.effectiveAiLabel() + " · Personality: " + store.personality() + delay);
        appsLine.setText("Auto-reply ON apps: " + store.enabledAppsLabel());

        sentCount.setText(String.valueOf(prefs.getInt(AutoReplyService.KEY_SENT, 0)));
        skippedCount.setText(String.valueOf(prefs.getInt(AutoReplyService.KEY_SKIPPED, 0)));

        int req = store.stat("stat_requests");
        int inTok = store.stat("stat_in");
        int outTok = store.stat("stat_out");
        int failover = store.stat("stat_failover");
        String usage = "AI requests: " + req + " · tokens in " + inTok + " / out " + outTok + " · failovers " + failover;
        usageLine.setText(usage);

        String last = prefs.getString(AutoReplyService.KEY_LAST, "");
        lastLine.setText(last.isEmpty() ? "Abhi tak koi reply nahi gaya" : last);
        String reply = prefs.getString(AutoReplyService.KEY_LAST_REPLY, "");
        lastReply.setText(reply.isEmpty() ? "" : "“" + reply + "”");
        lastReply.setVisibility(reply.isEmpty() ? View.GONE : View.VISIBLE);

        refreshConversations();
        refreshActivity();
    }

    private void refreshActivity() {
        if (activityBox == null) return;
        activityBox.removeAllViews();
        JSONArray log = ConversationStore.log(this);
        if (log.length() == 0) {
            TextView empty = ui.text("Abhi tak koi activity nahi. Koi message aate hi yahan dikhega (ya Simulator se test karein).", 12.5f, Ui.SUB, false);
            empty.setLineSpacing(ui.dp(2), 1f);
            activityBox.addView(empty);
            return;
        }
        int shown = 0;
        for (int i = log.length() - 1; i >= 0 && shown < 4; i--) {
            JSONObject e = log.optJSONObject(i);
            if (e == null) continue;
            activityBox.addView(logRow(e, false));
            if (shown < 3 && i > log.length() - 4 && i > 0) {
                View d = new View(this);
                d.setBackgroundColor(Color.parseColor("#202632"));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(1));
                dlp.topMargin = ui.dp(8);
                dlp.bottomMargin = ui.dp(8);
                activityBox.addView(d, dlp);
            }
            shown++;
        }
    }

    private View logRow(JSONObject e, boolean full) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        String status = e.optString("status", "");
        int color = "Sent".equals(status) ? Ui.GREEN : ("Skipped".equals(status) ? Ui.AMBER : Ui.GOLD);
        String head = ConversationStore.timeLabel(e.optLong("ts", 0)) + " · " + e.optString("app", "") + (e.optString("sender", "").isEmpty() ? "" : " · " + e.optString("sender", ""));
        TextView h = ui.text(head + "  [" + status + "]", 12f, color, true);
        col.addView(h);

        String incoming = e.optString("incoming", "");
        if (!incoming.isEmpty()) {
            TextView in = ui.text("→ " + incoming, 12.5f, Ui.BODY, false);
            in.setPadding(0, ui.dp(3), 0, 0);
            if (!full) in.setMaxLines(2);
            col.addView(in);
        }
        String reply = e.optString("reply", "");
        String source = e.optString("source", "");
        if (!reply.isEmpty()) {
            TextView re = ui.text("← " + reply, 12.5f, Color.parseColor("#B9A4FF"), false);
            re.setPadding(0, ui.dp(2), 0, 0);
            if (!full) re.setMaxLines(3);
            col.addView(re);
            if (!source.isEmpty()) {
                TextView s = ui.text(source, 11f, Ui.SUB, false);
                s.setPadding(0, ui.dp(2), 0, 0);
                col.addView(s);
            }
        } else if (!source.isEmpty()) {
            TextView s = ui.text(source, 11f, Ui.SUB, false);
            s.setPadding(0, ui.dp(2), 0, 0);
            col.addView(s);
        }
        return col;
    }

    private void showAllLog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
        JSONArray log = ConversationStore.log(this);
        if (log.length() == 0) {
            box.addView(ui.text("Activity log khali hai.", 14f, Ui.TEXT, false));
        } else {
            for (int i = log.length() - 1; i >= 0; i--) {
                JSONObject e = log.optJSONObject(i);
                if (e == null) continue;
                box.addView(logRow(e, true));
                if (i > 0) box.addView(ui.divider());
            }
        }
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.CARD);
        sv.addView(box);
        new AlertDialog.Builder(this)
                .setTitle("Activity log")
                .setView(sv)
                .setPositiveButton("Band karein", null)
                .show();
    }

    // ---------------------------------------------------------------- simulator
    private void openSimulator() {
        final String[] labels = {"WhatsApp", "Messenger", "Facebook", "Instagram", "TikTok", "SMS"};
        final String[] pkgs = {"com.whatsapp", "com.facebook.orca", "com.facebook.katana", "com.instagram.android", "com.zhiliaoapp.musically", "com.samsung.android.messaging"};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(8));

        box.addView(ui.text("Incoming message simulate karke dekhein ki reply pipeline kya karega. Ye koi asli message nahi bhejta.", 12.5f, Ui.SUB, false));
        box.addView(ui.space(10));

        TextView appLbl = ui.text("App", 12f, Ui.SUB, true);
        box.addView(appLbl);
        final Spinner appSpinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        appSpinner.setAdapter(adapter);
        box.addView(appSpinner, ui.matchWrap());
        box.addView(ui.space(8));

        box.addView(ui.field("Sender ka naam", "e.g. Rahul", "", Ui.textInput()));
        box.addView(ui.space(8));
        box.addView(ui.field("Message", "e.g. Kal milte hain?", "", Ui.textInput()));
        box.addView(ui.space(8));
        final Switch simStop = new Switch(this);
        simStop.setText("Simulated chat ko Stop karke test karein");
        simStop.setTextColor(Ui.TEXT);
        simStop.setTextSize(13.5f);
        box.addView(simStop, ui.matchWrap());
        TextView simStopNote = ui.text("Tick karne par is sender ki simulated chat 'stopped' ho jayegi aur reply SKIP hoga. Untick karke dobara try karne par reply aayega.", 11.5f, Ui.SUB, false);
        simStopNote.setLineSpacing(ui.dp(1.5f), 1f);
        box.addView(simStopNote, ui.matchWrap());
        box.addView(ui.space(10));

        final TextView result = ui.text("", 13f, Ui.TEXT, false);
        result.setLineSpacing(ui.dp(2), 1f);
        result.setBackground(ui.outline(Ui.CARD_2, Ui.STROKE, 12, 1f));
        result.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        result.setVisibility(View.GONE);
        box.addView(result, ui.matchWrap());

        final EditText[] fields = new EditText[2];
        // find the two EditTexts inside the field containers (children index 3 and 5)
        collectEditTexts(box, fields);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Simulator")
                .setView(box)
                .setPositiveButton("Generate reply", null)
                .setNegativeButton("Band karein", null)
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String sender = fields[0] == null ? "" : fields[0].getText().toString().trim();
                final String msg = fields[1] == null ? "" : fields[1].getText().toString().trim();
                if (sender.isEmpty() && msg.isEmpty()) {
                    ui.toast("Sender ya message likhein");
                    return;
                }
                final String pkg = pkgs[appSpinner.getSelectedItemPosition()];
                result.setVisibility(View.VISIBLE);
                result.setText("Soch raha hoon…");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        // Simulator uses its own "sim::" conversation key so testing never pollutes
                        // real chat memory, but Stop/Resume state for a simulated chat still applies.
                        final String simKey = sender.isEmpty() ? null : ConversationStore.convKey(pkg, "sim::" + sender.toLowerCase(Locale.ROOT));
                        final boolean stopSim = simStop.isChecked();
                        if (simKey != null) {
                            ConversationStore.setStopped(getApplicationContext(), simKey, ReplyEngine.appLabel(pkg),
                                    sender + " (sim)", stopSim);
                        }
                        final ReplyBrain.Result r = ReplyBrain.decide(getApplicationContext(), pkg, sender, msg, simKey, "");
                        // Keep simulated chats in their own memory so continuing conversations can be tested.
                        if (simKey != null && !stopSim && ReplyBrain.ACTION_SEND.equals(r.action)) {
                            if (!msg.isEmpty()) ConversationStore.append(getApplicationContext(), simKey, "u", msg);
                            ConversationStore.append(getApplicationContext(), simKey, "a", r.reply);
                        }
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                refresh();
                            }
                        });
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                StringBuilder sb = new StringBuilder();
                                sb.append("Action: ").append(ReplyBrain.ACTION_SEND.equals(r.action) ? "SEND" : "SKIP").append("\n");
                                sb.append("Language: ").append(ReplyEngine.languageLabel(r.lang)).append("\n");
                                if (ReplyBrain.ACTION_SEND.equals(r.action)) {
                                    sb.append("Source: ").append(r.source).append("\n\n");
                                    sb.append("Reply: ").append(r.reply);
                                } else {
                                    sb.append("Reason: ").append(r.reason);
                                }
                                if (r.error != null && !r.error.isEmpty()) {
                                    sb.append("\n\nAI error: ").append(r.error);
                                }
                                sb.append("\n\n(Simulation only — koi message send nahi hua)");
                                result.setText(sb.toString());
                            }
                        });
                    }
                }, "onlypk-sim").start();
            }
        });
    }

    private void collectEditTexts(LinearLayout box, EditText[] out) {
        int n = 0;
        for (int i = 0; i < box.getChildCount() && n < out.length; i++) {
            View child = box.getChildAt(i);
            if (child instanceof EditText) out[n++] = (EditText) child;
            else if (child instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) child;
                for (int j = 0; j < g.getChildCount() && n < out.length; j++) {
                    if (g.getChildAt(j) instanceof EditText) out[n++] = (EditText) g.getChildAt(j);
                }
            }
        }
    }

    private void setBadge(String label, int bg, int stroke, int fg) {
        badge.setText(label);
        badge.setTextColor(fg);
        badge.setBackground(ui.outline(bg, stroke, 999, 1f));
    }

    private void openAccessSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            Toast.makeText(this, "Settings me OnlyPK Auto Reply ko ON karein", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            try {
                startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
            } catch (Throwable t2) {
                Toast.makeText(this, "Settings khol nahi paya — Settings > Notification access me jayein", Toast.LENGTH_LONG).show();
            }
        }
    }
}
