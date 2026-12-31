package com.buddyapps.autoreply.assistant;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.buddyapps.autoreply.MainActivity;

import org.json.JSONObject;

/**
 * Foreground service hosting the floating Anime AI character above other apps.
 * Uses TYPE_APPLICATION_OVERLAY with a non-focusable, touch-modal window so it
 * never steals keyboard focus or blocks taps outside the bubble.
 */
public class AssistantOverlayService extends Service {
    private static final String TAG = "OnlyPKOverlay";
    public static final String ACTION_START = "com.buddyapps.autoreply.assistant.START";
    public static final String ACTION_REFRESH = "com.buddyapps.autoreply.assistant.REFRESH";
    public static final String ACTION_STOP = "com.buddyapps.autoreply.assistant.STOP";
    public static final String ACTION_VOICE = "com.buddyapps.autoreply.assistant.VOICE";
    private static final String CHANNEL = "onlypk_assistant_service";

    private final Handler main = new Handler(Looper.getMainLooper());
    private AssistantStore store;
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private FrameLayout root;
    private AnimeAvatarView avatar;
    private TextView badge;
    private LinearLayout quickPanel;
    private boolean added;
    private boolean positioned;
    private float density = 1f;
    private long lastTap = 0;
    private long downAt = 0;
    private float downX = 0, downY = 0, startLpX = 0, startLpY = 0;
    private boolean dragging = false;
    private Runnable longPressTask;
    private Runnable singleTapTask;
    private Runnable idleResetTask;
    private boolean VoicePending = false;

    private final AssistantBus.Listener busListener = new AssistantBus.Listener() {
        @Override
        public void onEvent(final String type, final String payload) {
            main.post(new Runnable() {
                @Override
                public void run() {
                    if (avatar == null) return;
                    if (AssistantBus.EVENT_STATE.equals(type)) {
                        avatar.setState(payload);
                    } else if (AssistantBus.EVENT_REACTION.equals(type)) {
                        try {
                            JSONObject j = new JSONObject(payload);
                            String expr = j.optString("expression", "notification");
                            String emoji = j.optString("emoji", "👀");
                            avatar.setState(expr);
                            avatar.showReactionEmoji(emoji);
                            if (badge != null) {
                                badge.setText(emoji);
                                badge.setVisibility(View.VISIBLE);
                            }
                            main.removeCallbacks(idleResetTask);
                            idleResetTask = new Runnable() {
                                @Override
                                public void run() {
                                    avatar.setState("idle");
                                    avatar.showReactionEmoji("");
                                    if (badge != null) badge.setVisibility(View.GONE);
                                }
                            };
                            main.postDelayed(idleResetTask, 3500);
                        } catch (Throwable ignored) {
                        }
                    } else if (AssistantBus.EVENT_OVERLAY.equals(type)) {
                        refresh();
                    }
                }
            });
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        store = new AssistantStore(this);
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        density = getResources().getDisplayMetrics().density;
        ensureChannel();
        AssistantBus.register(busListener);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_VOICE.equals(action)) {
            VoicePending = true;
        }
        startForeground(9101, buildNotification());
        refresh();
        if (VoicePending) {
            VoicePending = false;
            main.postDelayed(new Runnable() {
                @Override
                public void run() {
                    AssistantActivity.open(AssistantOverlayService.this, AssistantActivity.TAB_VOICE, true);
                }
            }, 250);
        }
        return START_STICKY;
    }

    public static void start(Context ctx) {
        AssistantActionReceiver.startIfAllowed(ctx);
    }

    public static void stop(Context ctx) {
        try {
            Intent i = new Intent(ctx, AssistantOverlayService.class);
            i.setAction(ACTION_STOP);
            ctx.stopService(i);
        } catch (Throwable ignored) {
        }
    }

    public static void refresh(Context ctx) {
        if (!AssistantActionReceiver.canOverlay(ctx)) return;
        Intent i = new Intent(ctx, AssistantOverlayService.class);
        i.setAction(ACTION_REFRESH);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
        else ctx.startService(i);
    }

    private void refresh() {
        if (!AssistantActionReceiver.canOverlay(this) || !store.enabled()) {
            removeView();
            if (!store.enabled()) {
                stopForeground(true);
                stopSelf();
            }
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(9101, buildNotification());
        if (store.hidden()) {
            removeView();
            return;
        }
        if (root == null) buildView();
        applyConfig();
        if (!added) {
            try {
                wm.addView(root, lp);
                added = true;
            } catch (Throwable t) {
                Log.w(TAG, "addView failed", t);
            }
        }
    }

    private void removeView() {
        if (added && root != null) {
            try {
                wm.removeView(root);
            } catch (Throwable ignored) {
            }
            added = false;
        }
    }

    private void applyConfig() {
        int sizeDp = store.minimized() ? 62 : store.bubbleSizeDp();
        int size = dp(sizeDp);
        int w = added ? lp.width : size;
        int h = added ? lp.height : size;
        if (lp == null) lp = makeParams(size, size);
        else {
            lp.width = size;
            lp.height = size;
        }
        avatar.configure(store.character(), store.animation(), store.lowPower());
        avatar.setAlpha(store.bubbleAlpha());
        if (badge != null) badge.setVisibility(View.GONE);
        removeQuickWindow();
        Rect bounds = usableBounds();
        if (!positioned) {
            lp.x = bounds.right - size - dp(10);
            lp.y = bounds.top + (bounds.bottom - bounds.top) / 3;
            positioned = true;
        }
        int left = bounds.left + dp(4);
        int right = bounds.right - size - dp(4);
        int top = bounds.top + dp(4);
        int bottom = bounds.bottom - size - dp(4);
        lp.x = Math.max(left, Math.min(right, lp.x));
        lp.y = Math.max(top, Math.min(bottom, lp.y));
        if (added) {
            try {
                wm.updateViewLayout(root, lp);
            } catch (Throwable ignored) {
            }
        }
    }

    private WindowManager.LayoutParams makeParams(int w, int h) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                w, h,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.windowAnimations = 0;
        return p;
    }

    private Rect usableBounds() {
        if (Build.VERSION.SDK_INT >= 30 && wm != null) {
            android.view.WindowMetrics m = wm.getCurrentWindowMetrics();
            Rect b = new Rect(m.getBounds());
            android.graphics.Insets ins = m.getWindowInsets().getSystemWindowInsets();
            b.left += ins.left;
            b.top += ins.top;
            b.right -= ins.right;
            b.bottom -= ins.bottom;
            if (b.width() > 100 && b.height() > 100) return b;
        }
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        return new Rect(0, dp(24), dm.widthPixels, dm.heightPixels - dp(24));
    }

    private void buildView() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.TRANSPARENT);

        avatar = new AnimeAvatarView(this);
        avatar.configure(store.character(), store.animation(), store.lowPower());
        root.addView(avatar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        badge = new TextView(this);
        badge.setTextSize(15f);
        badge.setGravity(Gravity.CENTER);
        badge.setBackgroundColor(Color.parseColor("#CC12172A"));
        badge.setPadding(dp(6), dp(2), dp(6), dp(2));
        badge.setVisibility(View.GONE);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.BOTTOM | Gravity.END;
        blp.rightMargin = dp(2);
        blp.bottomMargin = dp(2);
        root.addView(badge, blp);

        lp = makeParams(dp(store.bubbleSizeDp()), dp(store.bubbleSizeDp()));
        lp.x = store.integer(AssistantStore.KEY_X, -1);
        lp.y = store.integer(AssistantStore.KEY_Y, -1);
        positioned = lp.x >= 0 && lp.y >= 0;
        root.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                return handleTouch(e);
            }
        });
    }

    private LinearLayout buildQuickPanel() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(8), dp(8), dp(8), dp(8));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Color.parseColor("#F0161A2E"));
        bg.setStroke(dp(1), Color.parseColor("#AA38BDF8"));
        bg.setCornerRadius(dp(16));
        p.setBackground(bg);
        p.setElevation(dp(8));

        addQuick(p, "💬  AI Chat", new View.OnClickListener() {
            @Override public void onClick(View v) { openAssistant(false); }
        });
        addQuick(p, "🎧  Voice", new View.OnClickListener() {
            @Override public void onClick(View v) { openAssistant(true); }
        });
        addQuick(p, "👁️  AI Vision", new View.OnClickListener() {
            @Override public void onClick(View v) { AssistantActivity.open(AssistantOverlayService.this, AssistantActivity.TAB_VISION, false); }
        });
        addQuick(p, store.minimized() ? "⬆️  Expand" : "🔻  Minimize", new View.OnClickListener() {
            @Override public void onClick(View v) {
                store.setMinimized(!store.minimized());
                dismissQuick();
                refresh();
            }
        });
        addQuick(p, "⚙️  Assistant Settings", new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(AssistantOverlayService.this, AssistantSettingsActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                dismissQuick();
            }
        });
        addQuick(p, "🙈  Hide bubble", new View.OnClickListener() {
            @Override public void onClick(View v) {
                store.setHidden(true);
                dismissQuick();
                refresh();
                toast("Bubble hidden — notification se Restore karein");
            }
        });
        return p;
    }

    private void addQuick(LinearLayout parent, String label, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Color.parseColor("#F5F7FB"));
        t.setTextSize(13f);
        t.setPadding(dp(10), dp(9), dp(10), dp(9));
        t.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(2);
        parent.addView(t, lp);
    }

    private boolean handleTouch(MotionEvent e) {
        if (lp == null) return false;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downAt = SystemClock.uptimeMillis();
            downX = e.getRawX();
            downY = e.getRawY();
            startLpX = lp.x;
            startLpY = lp.y;
            dragging = false;
            main.removeCallbacks(singleTapTask);
            main.removeCallbacks(longPressTask);
            longPressTask = new Runnable() {
                @Override public void run() {
                    if (!dragging) {
                        vibrate(25);
                        showQuickPanel();
                    }
                }
            };
            main.postDelayed(longPressTask, 520);
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            float dx = e.getRawX() - downX;
            float dy = e.getRawY() - downY;
            if (!dragging && (Math.abs(dx) > dp(8) || Math.abs(dy) > dp(8))) {
                dragging = true;
                main.removeCallbacks(longPressTask);
                dismissQuick();
            }
            if (dragging) {
                Rect b = usableBounds();
                lp.x = (int) Math.max(b.left, Math.min(b.right - lp.width, startLpX + dx));
                lp.y = (int) Math.max(b.top, Math.min(b.bottom - lp.height, startLpY + dy));
                try {
                    wm.updateViewLayout(root, lp);
                } catch (Throwable ignored) {
                }
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            main.removeCallbacks(longPressTask);
            if (action == MotionEvent.ACTION_CANCEL) return true;
            if (dragging) {
                snapToEdge();
                return true;
            }
            long now = SystemClock.uptimeMillis();
            if (now - lastTap < 310) {
                main.removeCallbacks(singleTapTask);
                lastTap = 0;
                AssistantBus.state("listening");
                openAssistant(true);
            } else {
                lastTap = now;
                singleTapTask = new Runnable() {
                    @Override public void run() {
                        if (store.minimized()) {
                            store.setMinimized(false);
                            refresh();
                        } else {
                            openAssistant(false);
                        }
                    }
                };
                main.postDelayed(singleTapTask, 315);
            }
            return true;
        }
        return false;
    }

    private void snapToEdge() {
        final Rect b = usableBounds();
        final int left = b.left + dp(4);
        final int right = b.right - lp.width - dp(4);
        final int top = b.top + dp(4);
        final int bottom = b.bottom - lp.height - dp(4);
        final int targetX = (lp.x - left) < (right - lp.x) ? left : right;
        final int targetY = Math.max(top, Math.min(bottom, lp.y));
        final int fromX = lp.x, fromY = lp.y;
        final long start = SystemClock.uptimeMillis();
        final Runnable anim = new Runnable() {
            @Override public void run() {
                float t = Math.min(1f, (SystemClock.uptimeMillis() - start) / 190f);
                float ease = 1f - (1f - t) * (1f - t) * (1f - t);
                lp.x = (int) (fromX + (targetX - fromX) * ease);
                lp.y = (int) (fromY + (targetY - fromY) * ease);
                try {
                    wm.updateViewLayout(root, lp);
                } catch (Throwable ignored) {
                }
                if (t < 1f) main.postDelayed(this, 16);
                else store.savePosition(lp.x, lp.y, targetX == left ? "left" : "right");
            }
        };
        main.post(anim);
    }

    private void showQuickPanel() {
        if (lp == null) return;
        Rect b = usableBounds();
        int panelW = dp(168);
        int panelH = dp(246);
        int px = "left".equals(store.side()) ? lp.x + lp.width + dp(6) : lp.x - panelW - dp(6);
        px = Math.max(b.left + dp(4), Math.min(b.right - panelW - dp(4), px));
        int py = Math.max(b.top + dp(40), Math.min(b.bottom - panelH - dp(8), lp.y));
        showQuickWindow(px, py, panelW);
    }

    private void dismissQuick() {
        removeQuickWindow();
    }

    private WindowManager.LayoutParams quickLp;
    private boolean quickAdded;

    private void showQuickWindow(int x, int y, int w) {
        removeQuickWindow();
        LinearLayout panel = buildQuickPanel();
        quickLp = new WindowManager.LayoutParams(
                w, WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        quickLp.gravity = Gravity.TOP | Gravity.START;
        quickLp.x = x;
        quickLp.y = Math.max(dp(40), y);
        try {
            wm.addView(panel, quickLp);
            quickPanel = panel;
            quickAdded = true;
        } catch (Throwable ignored) {
        }
    }

    private void removeQuickWindow() {
        if (quickAdded && quickPanel != null) {
            try {
                wm.removeView(quickPanel);
            } catch (Throwable ignored) {
            }
        }
        quickAdded = false;
    }

    private void openAssistant(boolean voice) {
        AssistantActivity.open(this, AssistantActivity.TAB_CHAT, voice);
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, AssistantActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent hide = new Intent(this, AssistantActionReceiver.class);
        hide.setAction(AssistantActionReceiver.ACTION_HIDE);
        PendingIntent hpi = PendingIntent.getBroadcast(this, 2, hide,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent restore = new Intent(this, AssistantActionReceiver.class);
        restore.setAction(AssistantActionReceiver.ACTION_RESTORE);
        PendingIntent rpi = PendingIntent.getBroadcast(this, 3, restore,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, AssistantActionReceiver.class);
        stop.setAction(AssistantActionReceiver.ACTION_STOP);
        PendingIntent spi = PendingIntent.getBroadcast(this, 4, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String state = store.hidden() ? "Bubble hidden · Restore karne ke liye tap karein"
                : "Floating AI character active · Tap to open dashboard";
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("OnlyPK AI Assistant")
                .setContentText(state)
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true);
        if (store.hidden()) {
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_view, "Restore", rpi).build());
        } else {
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_view, "Open", pi).build());
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Hide", hpi).build());
        }
        b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_delete, "Stop", spi).build());
        return b.build();
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "OnlyPK Floating Assistant",
                NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Keeps the floating AI character available over other apps");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private void vibrate(long ms) {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null) return;
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            else v.vibrate(ms);
        } catch (Throwable ignored) {
        }
    }

    private void toast(String s) {
        try {
            Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    @Override
    public void onDestroy() {
        main.removeCallbacks(longPressTask);
        main.removeCallbacks(singleTapTask);
        main.removeCallbacks(idleResetTask);
        AssistantBus.unregister(busListener);
        removeQuickWindow();
        removeView();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
