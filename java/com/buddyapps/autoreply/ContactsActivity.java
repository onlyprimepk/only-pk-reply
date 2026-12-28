package com.buddyapps.autoreply;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import com.buddyapps.autoreply.ai.AiStore;
import com.buddyapps.autoreply.data.ContactRules;

import org.json.JSONArray;
import org.json.JSONObject;

/** Per-contact settings: block a contact from auto-reply or allow only listed contacts. */
public class ContactsActivity extends Activity {
    private Ui ui;
    private AiStore store;
    private EditText patternField;
    private Spinner modeSpinner;
    private LinearLayout listBox;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        ui = new Ui(this);
        store = new AiStore(this);

        LinearLayout root = new LinearLayout(this);
        setContentView(ui.scrollRoot(root, 20, 24, 40));

        root.addView(ui.topBar("Contacts", "Per-contact allow / block rules"));
        root.addView(ui.space(16));

        LinearLayout modeCard = ui.card();
        modeCard.addView(ui.sectionLabel("WHO GETS AUTO-REPLY"));
        final Switch onlySwitch = new Switch(this);
        onlySwitch.setText("Sirf allowed contacts ko reply karo");
        onlySwitch.setTextColor(Ui.TEXT);
        onlySwitch.setTextSize(15f);
        onlySwitch.setChecked(store.onlyAllowed());
        onlySwitch.setOnCheckedChangeListener((b, v) -> store.setOnlyAllowed(v));
        modeCard.addView(onlySwitch, ui.matchWrap());
        TextView note = ui.text("Off: sabhi ko reply jayega siwaye 'Block' list wale contacts ke. On: sirf 'Allow' list wale contacts ko (agar allow list khali hai to koi reply nahi jayega).", 12.5f, Ui.SUB, false);
        note.setLineSpacing(ui.dp(2), 1f);
        note.setPadding(0, ui.dp(6), 0, 0);
        modeCard.addView(note);
        modeCard.addView(ui.space(10));
        addRuleRow(modeCard);
        root.addView(modeCard);
        root.addView(ui.space(14));

        LinearLayout listCard = ui.card();
        listCard.addView(ui.sectionLabel("SAVED RULES"));
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listCard.addView(listBox, ui.matchWrap());
        root.addView(listCard);

        root.addView(ui.space(12));
        root.addView(ui.text("Rule sender ke naam, chat title ya phone number (last 10 digits) se match hota hai — case-insensitive. Naam wahi likhein jo notification me sender ke roop me dikhta hai.", 12f, Ui.SUB, false), ui.matchWrap());

        refreshList();
    }

    private void addRuleRow(LinearLayout parent) {
        patternField = new EditText(this);
        patternField.setHint("Naam ya number — e.g. Rahul / 98XXXXXXXX");
        patternField.setTextColor(Ui.TEXT);
        patternField.setHintTextColor(Color.parseColor("#6B7686"));
        patternField.setTextSize(14.5f);
        patternField.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        patternField.setBackground(ui.outline(Ui.CARD_2, Ui.STROKE, 12, 1f));
        patternField.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        LinearLayout.LayoutParams flp = ui.matchWrap();
        flp.topMargin = ui.dp(8);
        parent.addView(patternField, flp);

        modeSpinner = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, new String[]{"Block — is contact ko kabhi reply nahi", "Allow — sirf inhe reply (only-allowed mode)"});
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        modeSpinner.setAdapter(a);
        LinearLayout.LayoutParams slp = ui.matchWrap();
        slp.topMargin = ui.dp(8);
        parent.addView(modeSpinner, slp);

        final LinearLayout self = parent;
        TextView add = ui.button("Add rule", Ui.ACCENT, Color.WHITE, 13, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String p = patternField.getText().toString().trim();
                if (p.isEmpty()) {
                    ui.toast("Naam ya number likhein");
                    return;
                }
                String mode = modeSpinner.getSelectedItemPosition() == 1 ? ContactRules.MODE_ALLOW : ContactRules.MODE_BLOCK;
                ContactRules.add(ContactsActivity.this, p, mode);
                patternField.setText("");
                refreshList();
                ui.toast("Rule add ho gaya");
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(46));
        alp.topMargin = ui.dp(10);
        parent.addView(add, alp);
        // keep reference used by refreshList rebuild
        this.modeSpinner = modeSpinner;
    }

    private void refreshList() {
        if (listBox == null) return;
        listBox.removeAllViews();
        JSONArray rules = ContactRules.rules(this);
        if (rules.length() == 0) {
            listBox.addView(ui.text("Abhi koi rule nahi. Upar se add karein.", 13f, Ui.SUB, false));
            return;
        }
        for (int i = 0; i < rules.length(); i++) {
            JSONObject r = rules.optJSONObject(i);
            if (r == null) continue;
            final String rid = r.optString("id");
            boolean allow = ContactRules.MODE_ALLOW.equals(r.optString("mode"));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, ui.dp(8), 0, ui.dp(8));

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(ui.text(r.optString("pattern", ""), 15f, Ui.TEXT, true));
            TextView m = ui.text(allow ? "Allow" : "Block", 12f, allow ? Ui.GREEN : Color.parseColor("#F19A9A"), true);
            m.setPadding(0, ui.dp(2), 0, 0);
            col.addView(m);
            row.addView(col, ui.wei(1));

            TextView del = ui.outlineButton("Remove", Color.parseColor("#55EF4444"), Color.parseColor("#F19A9A"), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ContactRules.remove(ContactsActivity.this, rid);
                    refreshList();
                }
            });
            row.addView(del);
            listBox.addView(row, ui.matchWrap());
            if (i < rules.length() - 1) listBox.addView(ui.divider());
        }
    }
}
