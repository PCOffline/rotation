package com.rotation.next;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.view.WindowManager;

/** Keeps the rotation notification alive and hosts the floating Next button in Button mode. */
public class RotationService extends Service {
    static final String ACTION_STOP = "com.rotation.next.STOP";

    private static RotationService instance;
    private WindowManager wm;
    private Bubble.BubbleView bubble;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() { super.onCreate(); instance = this; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            removeBubble();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(Rotation.NOTIF_ID, Rotation.build(this));
        if (!Rotation.active(this)) {
            removeBubble();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (Rotation.buttonShowing(this)) showBubble();
        else removeBubble();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        removeBubble();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    /** Updates the button's progress ring and badge after a step. */
    static void refreshBubble(android.content.Context c) {
        RotationService s = instance;
        if (s != null && s.bubble != null) Bubble.bindProgress(c, s.bubble);
    }

    private void showBubble() {
        Bubble.Style st = Bubble.style(this);
        if (bubble != null) {
            // Re-apply in case the look changed; resize the window to match.
            bubble.apply(st);
            Bubble.bindProgress(this, bubble);
            WindowManager.LayoutParams lp = (WindowManager.LayoutParams) bubble.getLayoutParams();
            lp.width = bubble.outerSize();
            lp.height = bubble.outerSize();
            try { wm.updateViewLayout(bubble, lp); } catch (Exception ignored) { }
            return;
        }
        wm = getSystemService(WindowManager.class);
        Ui ui = new Ui(this);
        bubble = new Bubble.BubbleView(this, ui);
        bubble.apply(st);
        bubble.setAlpha(0.95f);
        Bubble.bindProgress(this, bubble);
        WindowManager.LayoutParams lp = Bubble.overlayParams(this, bubble);
        Bubble.wire(this, wm, bubble, lp, new Bubble.Actions() {
            @Override public void tap() { Rotation.step(RotationService.this, 1); }
            @Override public void hold() {
                startActivity(new Intent(RotationService.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        });
        try {
            wm.addView(bubble, lp);
        } catch (Exception e) {
            bubble = null;
        }
    }

    private void removeBubble() {
        if (bubble != null && wm != null) {
            try { wm.removeView(bubble); } catch (Exception ignored) { }
        }
        bubble = null;
    }
}
