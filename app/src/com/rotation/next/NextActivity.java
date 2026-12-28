package com.rotation.next;

import android.app.Activity;
import android.os.Bundle;

/** Invisible trampoline for the notification and tile buttons. */
public class NextActivity extends Activity {
    static final String ACTION_NEXT = "com.rotation.next.NEXT";
    static final String ACTION_PREV = "com.rotation.next.PREV";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Rotation.active(this)) {
            Rot r = Rotation.lastOrFirst(this);
            if (r == null || r.items.isEmpty()) {
                android.widget.Toast.makeText(this, "No rotations yet", android.widget.Toast.LENGTH_SHORT).show();
            } else {
                Rotation.start(this, r);
            }
        } else {
            int delta = ACTION_PREV.equals(getIntent().getAction()) ? -1 : 1;
            Rotation.step(this, delta);
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
