package it.essenziale.launcher;

import android.accounts.Account;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.os.Bundle;
import android.provider.CalendarContract;

import java.util.HashSet;
import java.util.Set;

/**
 * 0.28: i calendari condivisi (Google) tornano a sincronizzarsi. All'apertura di home e Settimana −minus
 * (1) aggiunge ai mostrati i calendari apparsi dopo la scelta, (2) accende SYNC_EVENTS dove è spento
 * (serve WRITE_CALENDAR) e (3) chiede ad Android la sincronizzazione, al massimo ogni 2 minuti, in sottofondo.
 * La logica pura sta in {@link Calendari}.
 */
final class CalSync {
    private CalSync() {}

    static final String K_SEEN = "cal_seen";        // id dei calendari già visti, separati da virgola
    static final String K_SYNC_AT = "cal_sync_at";  // ultimo istante in cui si è chiesta la sincronizzazione

    private static final Object LOCK = new Object();

    /** Da chiamare in onResume di home e Settimana. Non blocca l'interfaccia e non dà errori se manca il permesso. */
    static void onOpen(Context c) {
        try {
            if (c == null || !U.hasCalendar(c)) return;
            final Context app = c.getApplicationContext();
            reconcile(app);
            long now = System.currentTimeMillis();
            synchronized (LOCK) {
                long last = U.prefs(app).getLong(K_SYNC_AT, 0);
                if (!Calendari.syncDovuta(last, now)) return;
                U.prefs(app).edit().putLong(K_SYNC_AT, now).apply();
            }
            Thread t = new Thread(new Runnable() { public void run() { sync(app); } }, "cal-sync");
            t.setDaemon(true);
            t.start();
        } catch (Throwable ignored) {}
    }

    /** Un calendario mai visto prima entra tra i mostrati; chi ne ha nascosto uno a mano lo ritrova nascosto. */
    static void reconcile(Context c) {
        try {
            if (!U.hasCalendar(c)) return;
            Set<Long> present = new HashSet<Long>();
            for (U.CalRow r : U.allCalendars(c)) present.add(r.id);
            if (present.isEmpty()) return; // niente lettura (o nessun calendario): non si tocca nulla
            synchronized (LOCK) {
                Set<Long> seen = Calendari.parseIds(U.prefs(c).getString(K_SEEN, null));
                String sel = U.prefs(c).getString(U.K_CAL_SEL, null);
                // Scelta mai fatta: valgono i visibili di sistema, quindi i nuovi arrivano da soli; basta ricordarli.
                if (sel != null && seen != null) {
                    Set<Long> chosen = Calendari.parseIds(sel);
                    Set<Long> next = Calendari.mostrati(chosen, seen, present);
                    if (!next.equals(chosen)) U.prefs(c).edit().putString(U.K_CAL_SEL, Calendari.joinIds(next)).apply();
                }
                Set<Long> after = Calendari.vistiDopo(seen, present);
                if (seen == null || !after.equals(seen)) U.prefs(c).edit().putString(K_SEEN, Calendari.joinIds(after)).apply();
            }
        } catch (Throwable ignored) {}
    }

    private static void sync(Context c) {
        try {
            reconcile(c);
            Set<Long> shown = U.shownCalendars(c);
            if (shown.isEmpty()) return;
            boolean canWrite = U.canWriteCalendar(c);
            Set<String> done = new HashSet<String>();
            Cursor cur = null;
            try {
                cur = c.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI,
                        new String[]{CalendarContract.Calendars._ID, CalendarContract.Calendars.ACCOUNT_NAME,
                                CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.Calendars.SYNC_EVENTS},
                        null, null, null);
                while (cur != null && cur.moveToNext()) {
                    long id = cur.getLong(0);
                    if (!shown.contains(id)) continue;
                    String name = cur.getString(1), type = cur.getString(2);
                    if (canWrite && cur.getInt(3) == 0) { // SYNC_EVENTS spento: si riaccende
                        try {
                            ContentValues v = new ContentValues();
                            v.put(CalendarContract.Calendars.SYNC_EVENTS, 1);
                            c.getContentResolver().update(ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, id), v, null, null);
                        } catch (Throwable ignored) {}
                    }
                    if (name == null || type == null || Calendari.LOCAL_TYPE.equals(type)) continue; // il calendario locale non ha nulla da sincronizzare
                    if (!done.add(type + "\n" + name)) continue;
                    try {
                        Bundle extras = new Bundle();
                        extras.putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true);
                        extras.putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true);
                        ContentResolver.requestSync(new Account(name, type), CalendarContract.AUTHORITY, extras);
                    } catch (Throwable ignored) {}
                }
            } finally {
                if (cur != null) cur.close();
            }
        } catch (Throwable ignored) {}
    }
}
