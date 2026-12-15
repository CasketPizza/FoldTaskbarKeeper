package local.fold.squarebridge;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public final class RedirectTile extends TileService {
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("bridge", MODE_PRIVATE);
    }

    static boolean paused(Context c) {
        return prefs(c).getBoolean("paused", false)
                || prefs(c).getLong("editUntil", 0) > System.currentTimeMillis();
    }

    static void toggle(Context c) {
        prefs(c).edit().putBoolean("paused", !paused(c)).remove("editUntil").apply();
    }

    @Override public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setIcon(Icon.createWithResource(this, R.drawable.tile));
        boolean off = paused(this);
        t.setState(off ? Tile.STATE_INACTIVE : Tile.STATE_ACTIVE);
        t.setSubtitle(off ? "Paused" : "On");
        t.updateTile();
    }

    @Override public void onClick() {
        if (isLocked()) {
            unlockAndRun(this::flip);
        } else {
            flip();
        }
    }

    private void flip() {
        toggle(this);
        onStartListening();
    }
}
