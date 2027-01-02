package it.essenziale.launcher;

/**
 * 0.32: i promemoria di impegni e task. Logica pura (nessuna dipendenza da Android), coperta dai test.
 * Un avviso è un codice: «no» nessuno, «0» all'ora dell'impegno, «10», «30», «60» minuti prima,
 * «g18» il giorno prima alle 18.
 */
public final class Avvisi {
    private Avvisi() {}

    public static final String NO = "no", G18 = "g18", DEFAULT = "30";
    private static final String[] TIMED = {NO, "0", "10", "30", "60", G18};
    private static final String[] ALL_DAY = {NO, G18};
    private static final long MIN = 60000L, HOUR = 60 * MIN, DAY = 24 * HOUR;

    /** Le scelte possibili: per gli impegni di tutto il giorno solo «Nessuno» e «Il giorno prima, alle 18». */
    public static String[] codes(boolean allDay) { return allDay ? ALL_DAY.clone() : TIMED.clone(); }

    /** Il codice adatto all'impegno: per tutto il giorno un anticipo in minuti diventa «il giorno prima». */
    public static String fit(String code, boolean allDay) {
        if (code == null) return DEFAULT;
        if (!allDay) return code;
        return NO.equals(code) ? NO : G18;
    }

    public static String label(String code) {
        if (NO.equals(code)) return "Nessuno";
        if ("0".equals(code)) return "All'ora dell'impegno";
        if ("60".equals(code)) return "1 ora prima";
        if (G18.equals(code)) return "Il giorno prima, alle 18";
        if (code == null) return "Come nel calendario";
        return code + " minuti prima";
    }

    /** Il valore sottolineato nella riga «Avviso». */
    public static String shortLabel(String code) {
        if (NO.equals(code)) return "Nessuno";
        if ("0".equals(code)) return "All'ora";
        if ("60".equals(code)) return "1 ora prima";
        if (G18.equals(code)) return "Il giorno prima";
        if (code == null) return "Come nel calendario";
        return code + " min prima";
    }

    /**
     * I minuti di anticipo da scrivere nel calendario; -1 = nessun avviso.
     * {@code dayStart} è la mezzanotte locale del giorno dell'impegno. Per tutto il giorno le app di calendario
     * contano dalla mezzanotte locale: 360 minuti prima = le 18 del giorno prima.
     */
    public static int minutes(String code, long start, boolean allDay, long dayStart) {
        if (code == null || NO.equals(code)) return -1;
        if (G18.equals(code)) return allDay ? 360 : (int) ((start - (dayStart - 6 * HOUR)) / MIN);
        try { return Math.max(0, Integer.parseInt(code)); } catch (NumberFormatException e) { return -1; }
    }

    /** Da un avviso già nel calendario al codice; null se non è una delle scelte (si lascia com'è). */
    public static String codeFor(int minutes, long start, boolean allDay, long dayStart) {
        if (minutes < 0) return NO;
        if (minutes == minutes(G18, start, allDay, dayStart)) return G18;
        if (allDay) return null;
        for (String c : TIMED) if (!NO.equals(c) && !G18.equals(c) && Integer.parseInt(c) == minutes) return c;
        return null;
    }

    /** Quando avvisa −minus per un impegno senza avviso. */
    public static long at(long start, int minutes) { return start - minutes * MIN; }

    /** Un avviso perso (telefono spento, Android in riposo) arriva lo stesso se non è passato troppo. */
    public static final long LATE_MS = 15 * MIN;

    public static boolean due(long at, long start, long now) { return at <= now && now - at <= LATE_MS && start > now - 5 * MIN; }

    /** «tra 30 minuti», «adesso», «domani». */
    public static String relative(long start, long now, long todayStart) {
        if (start >= todayStart + DAY) return "domani";
        long m = Math.round((start - now) / (double) MIN);
        if (m <= 0) return "adesso";
        if (m == 1) return "tra 1 minuto";
        if (m < 60) return "tra " + m + " minuti";
        if (m < 120 && m % 60 == 0) return "tra un'ora";
        long h = m / 60, r = m % 60;
        if (r == 0) return "tra " + h + " ore";
        return "tra " + (h == 1 ? "un'ora" : h + " ore") + " e " + r + " min";
    }

    /**
     * La giornata al mattino: mezz'ora dopo la sveglia, se la sveglia è tra le 4 e mezzogiorno di quel giorno;
     * altrimenti alle 8. {@code alarm} ≤ 0 = nessuna sveglia.
     */
    public static long digestAt(long dayStart, long alarm) {
        if (alarm >= dayStart + 4 * HOUR && alarm < dayStart + 12 * HOUR) return alarm + 30 * MIN;
        return dayStart + 8 * HOUR;
    }

    /** Dopo mezzogiorno la giornata del mattino non parte più: arriverebbe a giornata iniziata. */
    public static boolean digestStillUseful(long now, long dayStart) { return now < dayStart + 12 * HOUR; }

    /** «Oggi: 2 impegni, 2 task urgenti». null se non c'è niente: allora nessun avviso. */
    public static String digestTitle(int events, int urgent, int tasks) {
        StringBuilder b = new StringBuilder();
        if (events > 0) b.append(events).append(events == 1 ? " impegno" : " impegni");
        if (urgent > 0) {
            if (b.length() > 0) b.append(", ");
            b.append(urgent).append(urgent == 1 ? " task urgente" : " task urgenti");
        } else if (tasks > 0) {
            if (b.length() > 0) b.append(", ");
            b.append(tasks).append(" task");
        }
        return b.length() == 0 ? null : "Oggi: " + b;
    }

    // ---------- 0.33: l'avviso dei task ----------

    /** Le ore rapide dell'avviso di un task, in minuti dal mattino: 9, 13, 15 e 18. */
    public static final int[] TASK_HOURS = {9 * 60, 13 * 60, 15 * 60, 18 * 60};

    /** «Nessuno» o «Alle 9:00». {@code min} < 0 = nessun avviso. */
    public static String taskLabel(int min) {
        if (min < 0) return "Nessuno";
        return "Alle " + (min / 60) + ":" + (min % 60 < 10 ? "0" : "") + (min % 60);
    }

    /** L'ora dell'avviso nel giorno del task (anche nei giorni del cambio d'ora). Il task spostato porta con sé l'avviso. */
    public static long taskAt(long dayStart, int min) {
        java.util.Calendar k = java.util.Calendar.getInstance();
        k.setTimeInMillis(dayStart);
        k.set(java.util.Calendar.HOUR_OF_DAY, min / 60);
        k.set(java.util.Calendar.MINUTE, min % 60);
        k.set(java.util.Calendar.SECOND, 0);
        k.set(java.util.Calendar.MILLISECOND, 0);
        return k.getTimeInMillis();
    }

    /** Un avviso di task perso arriva lo stesso entro due ore; dopo, il task è già nella giornata. */
    public static boolean taskDue(long at, long now) { return at <= now && now - at <= 2 * HOUR; }

    // ---------- 0.33: impegni di più giorni ----------

    /** I giorni di calendario tra due inizi di giorno (regge il cambio d'ora). */
    public static int daysBetween(long fromDay, long toDay) { return (int) Math.round((toDay - fromDay) / (double) DAY); }

    /** «Stesso giorno» o «4 giorni» (i giorni coperti, contando il primo). */
    public static String spanLabel(int extraDays) { return extraDays <= 0 ? "Stesso giorno" : (extraDays + 1) + " giorni"; }
}
