package it.essenziale.launcher;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Build;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 0.29 (Evolutiva 029): i segnali d'uso delle app negli ultimi 7 giorni, letti dai dati di utilizzo di Android
 * (restano sul telefono). Il giudizio su cosa proporre sta in {@link Avvio}, logica pura e testata.
 */
final class UsoApp {
    private UsoApp() {}

    static final long GIORNI = 7, DAY = 24L * 3600 * 1000;
    static final long BREVE_MS = 60000;        // sessione breve: meno di un minuto
    static final long DOPO_SBLOCCO_MS = 10000; // aperta entro 10 secondi dallo sblocco
    private static final int SCREEN_INTERACTIVE = 15, KEYGUARD_HIDDEN = 18; // Android 9+

    /** I segnali per le app indicate (le altre si ignorano); vuoto se i dati di utilizzo non ci sono. */
    static List<Avvio.Uso> read(Context c, List<U.AppInfo> apps) {
        List<Avvio.Uso> out = new ArrayList<Avvio.Uso>();
        if (!Pill.usageGranted(c)) return out;
        Map<String, U.AppInfo> byPkg = new HashMap<String, U.AppInfo>();
        for (U.AppInfo a : apps) byPkg.put(a.pkg, a);
        Map<String, long[]> acc = new HashMap<String, long[]>(); // aperture, brevi, dopo lo sblocco, ms
        Map<String, Set<Long>> nights = new HashMap<String, Set<Long>>();
        int bed = Notte.bedMin(Night.wakeMin(c), Night.sleepMin(c));
        long now = System.currentTimeMillis(), from = now - GIORNI * DAY;
        try {
            UsageStatsManager um = (UsageStatsManager) c.getSystemService("usagestats");
            UsageEvents ev = um.queryEvents(from, now);
            UsageEvents.Event e = new UsageEvents.Event();
            String fgPkg = null;
            long fgAt = 0, unlockAt = -1;
            java.util.Calendar cal = java.util.Calendar.getInstance();
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                int type = e.getEventType();
                long t = e.getTimeStamp();
                if (Build.VERSION.SDK_INT >= 28 && (type == KEYGUARD_HIDDEN || type == SCREEN_INTERACTIVE)) { unlockAt = t; continue; }
                String pkg = e.getPackageName();
                if (!byPkg.containsKey(pkg)) {
                    if (type == Tempo.FG) { fgPkg = null; }
                    continue;
                }
                long[] a = acc.get(pkg);
                if (a == null) { a = new long[4]; acc.put(pkg, a); }
                if (type == Tempo.FG) {
                    if (!pkg.equals(fgPkg)) {
                        a[0]++;
                        if (unlockAt > 0 && t - unlockAt >= 0 && t - unlockAt <= DOPO_SBLOCCO_MS) a[2]++;
                        cal.setTimeInMillis(t);
                        int min = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE);
                        if (late(min, bed)) {
                            Set<Long> s = nights.get(pkg);
                            if (s == null) { s = new HashSet<Long>(); nights.put(pkg, s); }
                            s.add((t - 6 * 3600000L) / DAY); // la notte appartiene al giorno prima delle 6
                        }
                    }
                    fgPkg = pkg;
                    fgAt = t;
                } else if (type == Tempo.BG && pkg.equals(fgPkg)) {
                    long d = t - fgAt;
                    if (d > 0 && d < 6 * 3600000L) { a[3] += d; if (d < BREVE_MS) a[1]++; }
                    fgPkg = null;
                }
            }
        } catch (Exception ignored) {
            return out;
        }
        for (Map.Entry<String, long[]> en : acc.entrySet()) {
            U.AppInfo ai = byPkg.get(en.getKey());
            long[] a = en.getValue();
            Set<Long> n = nights.get(en.getKey());
            boolean sv = U.isSocial(ai.pkg) || OnboardingActivity.isVideo(ai);
            out.add(new Avvio.Uso(ai.pkg, ai.label, sv, a[0] / (double) GIORNI, a[1] / (double) GIORNI, a[2] / (double) GIORNI,
                    n == null ? 0 : Math.min(7, n.size()), a[3] / 60000.0 / GIORNI));
        }
        return out;
    }

    /** Dopo l'ora di dormire e prima delle 5. */
    static boolean late(int min, int bed) {
        if (bed >= 18 * 60) return min >= bed || min < 5 * 60;
        return min >= bed && min < 5 * 60;
    }
}
