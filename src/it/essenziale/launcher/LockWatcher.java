package it.essenziale.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

/**
 * 0.28: la schermata di blocco di −minus non dipende più dall'accesso alle notifiche. Un solo ricevitore
 * SCREEN_ON per processo, registrato sull'application context; lo avviano MainActivity e FilterService
 * (chiamate ripetute non registrano un secondo ricevitore, quindi la LockActivity non si apre due volte).
 * L'interruttore del blocco (U.K_LOCK) lo controlla LockActivity.showIfLocked a ogni accensione.
 */
final class LockWatcher {
    private LockWatcher() {}

    private static BroadcastReceiver receiver;

    static synchronized void start(Context c) {
        if (receiver != null || c == null) return;
        try {
            Context app = c.getApplicationContext();
            if (app == null) app = c;
            BroadcastReceiver r = new BroadcastReceiver() {
                public void onReceive(Context ctx, Intent i) {
                    if (i != null && Intent.ACTION_SCREEN_ON.equals(i.getAction())) LockActivity.showIfLocked(ctx);
                }
            };
            app.registerReceiver(r, new IntentFilter(Intent.ACTION_SCREEN_ON));
            receiver = r;
        } catch (Throwable ignored) {}
    }
}
