package com.buddyapps.autoreply;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Shared UI helpers for all Only PK Auto Reply screens (plain Android views, dark theme). */
public final class Ui {
    public static final int BG = Color.parseColor("#090B10");
    public static final int CARD = Color.parseColor("#161A22");
    public static final int CARD_2 = Color.parseColor("#1E2430");
    public static final int STROKE = Color.parseColor("#2A3140");
    public static final int TEXT = Color.parseColor("#F5F7FB");
    public static final int SUB = Color.parseColor("#9AA4B2");
    public static final int ACCENT = Color.parseColor("#8B5CF6");
    public static final int ACCENT_DARK = Color.parseColor("#2B2350");
    public static final int GOLD = Color.parseColor("#F59E0B");
    public static final int GREEN = Color.parseColor("#22C55E");
    public static final int RED = Color.parseColor("#EF4444");
    public static final int AMBER = Color.parseColor("#F59E0B");
    public static final int BODY = Color.parseColor("#D7DCE4");

    public final Activity a;

    public Ui(Activity activity) {
        this.a = activity;
    }

    public int dp(float value) {
        return Math.round(a.getResources().getDisplayMetrics().density * value);
    }

    public ScrollView scrollRoot(LinearLayout root, int padH, int padTop, int padBottom) {
        ScrollView scroll = new ScrollView(a);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(padH), dp(padTop), dp(padH), dp(padBottom));
        scroll.addView(root, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    public TextView text(String s, float sizeSp, int color, boolean bold) {
        TextView tv = new TextView(a);
        tv.setText(s);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    public TextView sectionLabel(String s) {
        TextView tv = text(s, 10.5f, SUB, true);
        tv.setLetterSpacing(0.10f);
        tv.setPadding(0, 0, 0, dp(8));
        return tv;
    }

    public LinearLayout card() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        c.setBackground(outline(CARD, STROKE, 20, 1f));
        return c;
    }

    public View space(int heightDp) {
        View v = new View(a);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        return v;
    }

    public View divider() {
        View v = new View(a);
        v.setBackgroundColor(Color.parseColor("#232A36"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(12);
        lp.bottomMargin = dp(12);
        v.setLayoutParams(lp);
        return v;
    }

    public LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public LinearLayout.LayoutParams wei(int weight) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
    }

    public GradientDrawable fill(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    public GradientDrawable outline(int fillColor, int strokeColor, int radiusDp, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        return d;
    }

    public GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    /** A styled, clickable button-like TextView. */
    public TextView button(String label, int bgColor, int fgColor, int radiusDp, View.OnClickListener click) {
        TextView b = text(label, 14.5f, fgColor, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        b.setBackground(fill(bgColor, radiusDp));
        b.setClickable(true);
        b.setFocusable(true);
        if (click != null) b.setOnClickListener(click);
        return b;
    }

    public TextView outlineButton(String label, int stroke, int fg, View.OnClickListener click) {
        TextView b = text(label, 13.5f, fg, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(9), dp(12), dp(9));
        b.setBackground(outline(CARD_2, stroke, 13, 1f));
        b.setClickable(true);
        b.setFocusable(true);
        if (click != null) b.setOnClickListener(click);
        return b;
    }

    public TextView chip(String label, int fg, int bg, int stroke) {
        TextView chip = text(label, 12f, fg, true);
        chip.setPadding(dp(11), dp(6), dp(11), dp(6));
        chip.setBackground(outline(bg, stroke, 999, 1f));
        return chip;
    }

    public void addChipRow(LinearLayout parent, String[] labels, int fg, int bg, int stroke) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(4), 0, dp(2));
        for (String label : labels) {
            TextView chip = chip(label, fg, bg, stroke);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            row.addView(chip, lp);
        }
        parent.addView(row, matchWrap());
    }

    /** Top bar with back button + title + subtitle (works in every sub-screen). */
    public LinearLayout topBar(String title, String subtitle) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView back = text("←", 22f, TEXT, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(outline(CARD, STROKE, 14, 1f));
        back.setClickable(true);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.onBackPressed();
            }
        });
        row.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = dp(12);
        row.addView(col, clp);
        col.addView(text(title, 21f, TEXT, true));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(subtitle, 12.5f, SUB, false);
            sub.setPadding(0, dp(2), 0, 0);
            col.addView(sub);
        }
        return row;
    }

    public LinearLayout field(String label, String hint, String value, int inputType) {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView l = text(label, 12f, SUB, true);
        col.addView(l);
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setText(value == null ? "" : value);
        e.setTextColor(TEXT);
        e.setHintTextColor(Color.parseColor("#6B7686"));
        e.setTextSize(14.5f);
        e.setInputType(inputType);
        e.setBackground(outline(CARD_2, STROKE, 12, 1f));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(5);
        col.addView(e, lp);
        return col;
    }

    public static int textInput() {
        return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
    }

    public static int numberInput() {
        return InputType.TYPE_CLASS_NUMBER;
    }

    public static int passwordInput() {
        return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
    }

    public void toast(String msg) {
        Toast.makeText(a, msg, Toast.LENGTH_SHORT).show();
    }

    public static boolean isNotificationAccessEnabled(Context ctx) {
        try {
            String flat = Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners");
            if (flat == null) return false;
            ComponentName mine = new ComponentName(ctx, AutoReplyService.class);
            String[] names = flat.split(":");
            for (String name : names) {
                ComponentName cn = ComponentName.unflattenFromString(name);
                if (mine.equals(cn)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static int spToPx(Context ctx, float sp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, ctx.getResources().getDisplayMetrics()));
    }
}
