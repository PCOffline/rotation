package com.rotation.next;

import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: tap = Next. */
public class NextTileService extends TileService {
    @Override public void onTileAdded() { Rotation.prefs(this).edit().putBoolean("tileAdded", true).apply(); }
    @Override public void onTileRemoved() { Rotation.prefs(this).edit().putBoolean("tileAdded", false).apply(); }

    @Override
    public void onStartListening() {
        Rotation.prefs(this).edit().putBoolean("tileAdded", true).apply();
        Tile t = getQsTile();
        if (t == null) return;
        t.setLabel("Next");
        t.setState(Rotation.active(this) ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onClick() {
        Intent i = new Intent(this, NextActivity.class).setAction(NextActivity.ACTION_NEXT)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        startActivityAndCollapse(i);
    }
}
