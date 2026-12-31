package com.buddyapps.autoreply;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Transparent permission dashboard + messaging platform status + security notes. */
public class PermissionsActivity extends Activity {
    private static final int REQ_NOTIF = 4101;
    private Ui ui;
    private TextView notifPermText;
    private TextView notifPermBtn;
    private TextView micTextView;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        ui = new Ui(this);

        LinearLayout root = new LinearLayout(this);
        setContentView(ui.scrollRoot(root, 20, 24, 40));

        root.addView(ui.topBar("Permissions & Apps", "Sirf jo zaroori hai — sab transparent"));
        root.addView(ui.space(16));

        // ---- notification listener
        LinearLayout listenerCard = ui.card();
        listenerCard.addView(ui.sectionLabel("NOTIFICATION ACCESS (CORE)"));
        final TextView listenerStatus = ui.text("", 15f, Ui.TEXT, true);
        lastListenerText = listenerStatus;
        listenerCard.addView(listenerStatus);
        TextView ldesc = ui.text("Isse app doosri messaging apps ke naye message notifications padh sakti hai aur unke Reply box se jawab bhej sakti hai. Iske bina auto-reply kaam nahi karega.", 12.5f, Ui.SUB, false);
        ldesc.setLineSpacing(ui.dp(2), 1f);
        ldesc.setPadding(0, ui.dp(6), 0, 0);
        listenerCard.addView(ldesc);
        listenerCard.addView(ui.space(12));
        listenerCard.addView(ui.button("Notification Access Settings kholo", Ui.ACCENT, Color.WHITE, 14, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                } catch (Throwable t) {
                    ui.toast("Settings nahi khul paya");
                }
            }
        }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(48)));
        root.addView(listenerCard);
        root.addView(ui.space(14));

        // ---- app permissions
        LinearLayout permCard = ui.card();
        permCard.addView(ui.sectionLabel("APP PERMISSIONS"));

        LinearLayout notifRow = new LinearLayout(this);
        notifRow.setOrientation(LinearLayout.HORIZONTAL);
        notifRow.setGravity(Gravity.CENTER_VERTICAL);
        notifPermText = ui.text("", 14f, Ui.TEXT, false);
        notifRow.addView(notifPermText, ui.wei(1));
        notifPermBtn = ui.outlineButton("Allow", Color.parseColor("#558B5CF6"), Ui.TEXT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
                } else {
                    ui.toast("Is Android version par notification permission already granted hai");
                }
            }
        });
        notifRow.addView(notifPermBtn);
        permCard.addView(notifRow, ui.matchWrap());
        TextView nn = ui.text("Manual approval notifications dikhane ke liye (Android 13+). Automatic mode ke liye zaroori nahi.", 11.5f, Ui.SUB, false);
        nn.setPadding(0, ui.dp(4), 0, ui.dp(10));
        nn.setLineSpacing(ui.dp(1.5f), 1f);
        permCard.addView(nn, ui.matchWrap());

        permCard.addView(ui.divider());
        final TextView netText = ui.text("", 14f, Ui.TEXT, false);
        netTextView = netText;
        permCard.addView(netText, ui.matchWrap());
        TextView netNote = ui.text("AI replies ke liye internet chahiye. Reply text sirf selected AI provider ke server par jata hai; template replies (AI off/fail) ke liye internet bhi nahi chahiye.", 11.5f, Ui.SUB, false);
        netNote.setPadding(0, ui.dp(4), 0, 0);
        netNote.setLineSpacing(ui.dp(1.5f), 1f);
        permCard.addView(netNote, ui.matchWrap());

        permCard.addView(ui.divider());
        permCard.addView(ui.divider());
        final TextView micText = ui.text("", 14f, Ui.TEXT, false);
        micTextView = micText;
        permCard.addView(micText, ui.matchWrap());
        TextView micNote = ui.text("Voice AI assistant ke liye sirf tab maangi jaati hai jab aap mic dabayein. Gallery / SMS / Contacts / Location permissions nahi maangi jaatin; media sirf aapke pick kiye hue file ya notification preview se analyze hota hai.", 11.5f, Ui.SUB, false);
        micNote.setPadding(0, ui.dp(4), 0, 0);
        permCard.addView(micNote, ui.matchWrap());
        permCard.addView(ui.divider());
        TextView overlayNote = ui.text("Display over other apps (Overlay): floating Anime AI character ke liye. Aap ise Assistant Settings se ON/OFF, hide ya restore kar sakte hain.", 12.5f, Ui.SUB, false);
        permCard.addView(overlayNote, ui.matchWrap());
        root.addView(permCard);
        root.addView(ui.space(14));

        // ---- platforms
        LinearLayout platCard = ui.card();
        platCard.addView(ui.sectionLabel("MESSAGING PLATFORM STATUS"));
        addPlatform(platCard, "WhatsApp", new String[]{"com.whatsapp", "com.whatsapp.w4b"});
        addPlatform(platCard, "Telegram", new String[]{"org.telegram.messenger", "org.telegram.messenger.web"});
        addPlatform(platCard, "Facebook Messenger", new String[]{"com.facebook.orca", "com.facebook.mlite"});
        addPlatform(platCard, "Facebook", new String[]{"com.facebook.katana", "com.facebook.lite"});
        addPlatform(platCard, "Instagram", new String[]{"com.instagram.android"});
        addPlatform(platCard, "Threads", new String[]{"com.instagram.barcelona"});
        addPlatform(platCard, "TikTok", new String[]{"com.zhiliaoapp.musically", "com.ss.android.ugc.trill"});
        addPlatform(platCard, "Muse (Meta)", new String[]{"com.facebook.aura"});
        addPlatform(platCard, "SMS (Samsung / Google Messages)", new String[]{"com.samsung.android.messaging", "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.mms"});
        TextView pnote = ui.text("Status Package Manager se live check hota hai. Installed apps hi notifications bhej sakti hain. Har integration official Android notification reply action se chalta hai — koi unofficial API ya fake integration nahi.", 12.5f, Ui.SUB, false);
        pnote.setPadding(0, ui.dp(10), 0, 0);
        pnote.setLineSpacing(ui.dp(2), 1f);
        platCard.addView(pnote, ui.matchWrap());
        root.addView(platCard);
        root.addView(ui.space(14));

        // ---- security
        LinearLayout secCard = ui.card();
        secCard.addView(ui.sectionLabel("SECURITY & PRIVACY"));
        addBullet(secCard, "API keys Android Keystore (AES-256-GCM) me encrypted — koi hardcoded key nahi, koi key backup me nahi.");
        addBullet(secCard, "OTP, password, PIN, bank/payment, card, crypto aur emergency wale messages AI ko nahi bheje jate — pipeline unhe turant skip karti hai.");
        addBullet(secCard, "Messages aur memory sirf is phone ki private app storage me rehti hain. Reply ke liye sirf notification ka text selected AI provider ko jata hai.");
        addBullet(secCard, "App backup disabled hai (allowBackup=false) — data cloud backup me nahi jata.");
        addBullet(secCard, "Blocked contacts aur 'only allowed' list aapke control me; manual approval mode me har reply pehle approve hota hai.");
        addBullet(secCard, "Phone reboot ke baad Android khud Notification access service reconnect karta hai — koi extra battery permission nahi maangi jaati.");
        root.addView(secCard);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatuses();
    }

    private void refreshStatuses() {
        boolean listener = Ui.isNotificationAccessEnabled(this);
        // statuses are re-read by scanning card? keep simple: update notifPerm fields only
        boolean notif = isNotifGranted();
        if (notifPermText != null) {
            notifPermText.setText("Post notifications: " + (notif ? "Allowed ✓" : "Not allowed"));
            notifPermText.setTextColor(notif ? Ui.GREEN : Ui.AMBER);
        }
        if (notifPermBtn != null) {
            notifPermBtn.setVisibility(Build.VERSION.SDK_INT >= 33 && !notif ? View.VISIBLE : View.GONE);
        }
        if (netTextView != null) netTextView.setText(networkLine());
        if (micTextView != null) {
            boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
            micTextView.setText("Voice AI microphone: " + (mic ? "Allowed ✓" : "Not granted (optional)"));
            micTextView.setTextColor(mic ? Ui.GREEN : Ui.SUB);
        }
        if (lastListenerText != null) {
            lastListenerText.setText(listener ? "Notification access: ON ✓" : "Notification access: OFF");
            lastListenerText.setTextColor(listener ? Ui.GREEN : Ui.RED);
        }
    }

    private TextView lastListenerText;
    private TextView netTextView;

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refreshStatuses();
        if (requestCode == REQ_NOTIF && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            ui.toast("Notification permission mil gayi");
        } else {
            ui.toast("Permission nahi mili — manual approval notifications nahi dikhenge");
        }
    }

    private boolean isNotifGranted() {
        if (Build.VERSION.SDK_INT < 33) return true;
        return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private String networkLine() {
        boolean online = false;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network n = cm.getActiveNetwork();
                NetworkCapabilities caps = n == null ? null : cm.getNetworkCapabilities(n);
                online = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            }
        } catch (Throwable ignored) {
        }
        return "Internet: granted ✓ · Network: " + (online ? "Connected" : "Offline");
    }

    private void addPlatform(LinearLayout parent, String label, String[] pkgs) {
        String installed = null;
        for (String p : pkgs) {
            if (isInstalled(p)) {
                installed = p;
                break;
            }
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, ui.dp(7), 0, ui.dp(7));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(ui.text(label, 14f, Ui.TEXT, true));
        TextView sub = ui.text(installed == null ? "Not installed" : "Installed · " + installed, 11.5f, Ui.SUB, false);
        sub.setPadding(0, ui.dp(2), 0, 0);
        col.addView(sub);
        row.addView(col, ui.wei(1));

        TextView chip = installed == null
                ? ui.chip("NOT INSTALLED", Ui.SUB, Ui.CARD_2, Ui.STROKE)
                : ui.chip("READY", Ui.GREEN, Color.parseColor("#3322C55E"), Color.parseColor("#8022C55E"));
        row.addView(chip);
        parent.addView(row, ui.matchWrap());
    }

    private boolean isInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void addBullet(LinearLayout parent, String text) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, ui.dp(4), 0, ui.dp(4));
        TextView dot = ui.text("•", 14f, Ui.GOLD, true);
        row.addView(dot);
        TextView t = ui.text(text, 13f, Ui.BODY, false);
        t.setLineSpacing(ui.dp(1.8f), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = ui.dp(6);
        row.addView(t, lp);
        parent.addView(row, ui.matchWrap());
    }
}
