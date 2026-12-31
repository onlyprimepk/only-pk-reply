package com.buddyapps.autoreply.assistant;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.buddyapps.autoreply.Ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Multi-file select, preview, summarize and Q&A using local extraction + configured AI provider. */
public class FilesActivity extends Activity {
    private static final int REQ_FILES = 4390;
    private static final ExecutorService WORK = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Ui ui;
    private final List<FileIntelligence.Doc> docs = new ArrayList<FileIntelligence.Doc>();
    private LinearLayout listBox;
    private TextView result;
    private EditText question;
    private TextView askBtn;
    private TextView summaryBtn;
    private boolean busy = false;

    public static void open(Context ctx) {
        Intent i = new Intent(ctx, FilesActivity.class);
        if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Color.parseColor("#070912"));
        getWindow().setNavigationBarColor(Color.parseColor("#070912"));
        ui = new Ui(this);
        LinearLayout root = new LinearLayout(this);
        setContentView(ui.scrollRoot(root, 14, 16, 30));

        root.addView(ui.topBar("ONLY PK · FILE CONVERSATION", "Local extraction · AI Q&A · Multi-document"));

        LinearLayout card = ui.card();
        card.addView(ui.sectionLabel("PRIVACY & SUPPORT"));
        card.addView(ui.text("Files are read on this phone. Content is sent to your configured AI provider only when you tap Ask or Summarize. "
                + "Supported: PDF, TXT, MD, CSV, JSON, XML, DOCX, XLSX, PPTX, images.", 12f, Ui.SUB, false));
        card.addView(ui.space(8));
        card.addView(ui.button("➕  Select Files (multiple)", Color.parseColor("#0E7490"), Color.WHITE, 14,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { pickFiles(); }
                }), ui.matchWrap());
        root.addView(card);
        root.addView(ui.space(10));

        LinearLayout files = ui.card();
        files.addView(ui.sectionLabel("SELECTED FILES"));
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        files.addView(listBox, ui.matchWrap());
        root.addView(files);
        root.addView(ui.space(10));

        LinearLayout ask = ui.card();
        ask.addView(ui.sectionLabel("ASK ABOUT YOUR FILES"));
        question = new EditText(this);
        question.setHint("e.g. Summarize key points / Is proton mercury / compare sheets…");
        question.setTextColor(Ui.TEXT);
        question.setHintTextColor(Color.parseColor("#6B7686"));
        question.setTextSize(14f);
        question.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        question.setBackground(ui.outline(Ui.CARD_2, Ui.STROKE, 12, 1f));
        question.setPadding(ui.dp(11), ui.dp(9), ui.dp(11), ui.dp(9));
        ask.addView(question, ui.matchWrap());

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, ui.dp(8), 0, 0);
        row.setWeightSum(2f);
        summaryBtn = ui.outlineButton("📝 Summarize", Color.parseColor("#8B5CF6"), Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { runQuery(""); }
                });
        row.addView(summaryBtn, new LinearLayout.LayoutParams(0, ui.dp(44), 1f));
        askBtn = ui.button("Ask AI", Color.parseColor("#38BDF8"), Color.parseColor("#08111E"), 12,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        runQuery(question.getText().toString().trim());
                    }
                });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(44), 1f);
        lp.leftMargin = ui.dp(6);
        row.addView(askBtn, lp);
        ask.addView(row, ui.matchWrap());

        result = ui.text("Select one or more files, then ask a question or tap Summarize.", 13f, Ui.SUB, false);
        result.setPadding(0, ui.dp(10), 0, 0);
        result.setLineSpacing(2f, 1.25f);
        ask.addView(result);
        root.addView(ask);
        renderFiles();
    }

    private void pickFiles() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "application/pdf", "text/*", "application/json", "application/xml", "application/msword",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "image/*"});
            startActivityForResult(i, REQ_FILES);
        } catch (Throwable t) {
            ui.toast("File picker khul nahi paya: " + t.getMessage());
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_FILES || res != RESULT_OK || data == null) return;
        List<Uri> picked = new ArrayList<Uri>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri u = clip.getItemAt(i).getUri();
                if (u != null) picked.add(u);
            }
        } else if (data.getData() != null) {
            picked.add(data.getData());
        }
        if (picked.isEmpty()) return;
        setBusy(true);
        result.setText("Reading " + picked.size() + " file(s) locally…");
        WORK.execute(new Runnable() {
            @Override public void run() {
                final List<FileIntelligence.Doc> added = new ArrayList<FileIntelligence.Doc>();
                for (Uri u : picked) added.add(FileIntelligence.inspect(FilesActivity.this, u));
                MAIN.post(new Runnable() {
                    @Override public void run() {
                        docs.clear();
                        docs.addAll(added);
                        setBusy(false);
                        renderFiles();
                        int ok = 0;
                        for (FileIntelligence.Doc d : docs) if (d.hasContent) ok++;
                        result.setText(ok + " of " + docs.size() + " file(s) ready for Q&A. "
                                + "Tap Summarize or type a question.");
                    }
                });
            }
        });
    }

    private void renderFiles() {
        listBox.removeAllViews();
        if (docs.isEmpty()) {
            listBox.addView(ui.text("Abhi koi file select nahi hai.", 12.5f, Ui.SUB, false));
            return;
        }
        for (int i = 0; i < docs.size(); i++) {
            final FileIntelligence.Doc d = docs.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(ui.outline(Ui.CARD_2, d.hasContent ? Color.parseColor("#3B82F6") : Ui.STROKE, 12, 1f));
            row.setPadding(ui.dp(10), ui.dp(9), ui.dp(10), ui.dp(9));
            row.addView(ui.text((i + 1) + ". " + d.name + "  ·  " + d.kind.toUpperCase(java.util.Locale.ROOT)
                    + (d.size > 0 ? " · " + (d.size / 1024) + " KB" : ""), 12.5f, Ui.TEXT, true));
            row.addView(ui.text(d.note, 11.5f, d.hasContent ? Color.parseColor("#6EE7B7") : Ui.GOLD, false));
            if (d.text.trim().length() > 0) {
                String preview = d.text.trim().replaceAll("\\s+", " ");
                if (preview.length() > 240) preview = preview.substring(0, 240) + "…";
                row.addView(ui.text("Preview: " + preview, 11f, Ui.SUB, false));
            }
            LinearLayout.LayoutParams lp = ui.matchWrap();
            lp.bottomMargin = ui.dp(7);
            listBox.addView(row, lp);
        }
    }

    private void runQuery(final String q) {
        if (docs.isEmpty()) {
            ui.toast("Pehle files select karein");
            return;
        }
        setBusy(true);
        result.setText("ONLY PK files padh raha hai…");
        final List<FileIntelligence.Doc> snapshot = new ArrayList<FileIntelligence.Doc>(docs);
        WORK.execute(new Runnable() {
            @Override public void run() {
                final String ans = FileIntelligence.answer(FilesActivity.this, snapshot, q);
                MAIN.post(new Runnable() {
                    @Override public void run() {
                        setBusy(false);
                        result.setText(ans);
                        AssistantBus.log("📄 " + (q.isEmpty() ? "Summarize" : q) + " → "
                                + (ans.length() > 100 ? ans.substring(0, 100) + "…" : ans));
                    }
                });
            }
        });
    }

    private void setBusy(boolean b) {
        busy = b;
        askBtn.setEnabled(!b);
        summaryBtn.setEnabled(!b);
        askBtn.setText(b ? "Thinking…" : "Ask AI");
    }

    @Override protected void onDestroy() {
        for (FileIntelligence.Doc d : docs) d.text = "";
        super.onDestroy();
    }
}
