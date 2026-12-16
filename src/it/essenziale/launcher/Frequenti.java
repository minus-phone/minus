package it.essenziale.launcher;

import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 0.31: dove −minus tiene quanto usi app e persone (la logica è in {@link Uso}). Resta tutto sul telefono.
 */
final class Frequenti {
    private Frequenti() {}

    static final String K_USO = "uso";               // chiave | punti | quando
    static final String K_ULTIMA = "ultima_app";     // nome normalizzato | codice dell'app

    private static List<String> lines(Context c, String k) { return SearchActivity.readLines(c, k); }

    static synchronized void bump(Context c, String key, double weight) {
        if (c == null || key == null) return;
        try {
            U.prefs(c).edit().putString(K_USO, U.lines(Uso.bump(lines(c, K_USO), key, weight, System.currentTimeMillis()))).apply();
        } catch (Exception ignored) {}
    }

    static void app(Context c, String pkg) { if (pkg != null) bump(c, Uso.appKey(pkg), Uso.OPEN); }

    static void person(Context c, String name, double weight) { if (name != null) bump(c, Uso.personKey(name), weight); }

    static Map<String, Double> scores(Context c) { return Uso.scores(lines(c, K_USO), System.currentTimeMillis()); }

    static String lastApp(Context c, String name) { return Uso.lastApp(lines(c, K_ULTIMA), name); }

    static synchronized void setLastApp(Context c, String name, String code) {
        if (name == null || code == null) return;
        U.prefs(c).edit().putString(K_ULTIMA, U.lines(Uso.setLastApp(lines(c, K_ULTIMA), name, code))).apply();
    }

    private static Map<String, Long> minutes;
    private static long minutesAt;

    /** I minuti già letti, senza aspettare (vuoto se non ancora letti). */
    static synchronized Map<String, Long> peekMinutes() { return minutes != null ? minutes : new HashMap<String, Long>(); }

    /** Minuti per app nelle ultime due settimane, dai dati di utilizzo (vuoto senza accesso). Si rilegge ogni 10 minuti. */
    static synchronized Map<String, Long> appMinutes(Context c) {
        long now = System.currentTimeMillis();
        if (minutes != null && now - minutesAt < 10 * 60000L) return minutes;
        Map<String, Long> m = new HashMap<String, Long>();
        if (Pill.usageGranted(c)) {
            try {
                UsageStatsManager um = (UsageStatsManager) c.getSystemService("usagestats");
                Map<String, UsageStats> all = um.queryAndAggregateUsageStats(now - Uso.HALF_MS, now);
                if (all != null) for (Map.Entry<String, UsageStats> e : all.entrySet())
                    m.put(e.getKey(), e.getValue().getTotalTimeInForeground() / 60000L);
            } catch (Exception ignored) {}
        }
        minutes = m;
        minutesAt = now;
        return m;
    }
}
