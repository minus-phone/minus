package it.essenziale.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 0.29 (Evolutiva 029): il primo avvio con i tre livelli («Quanto vuoi staccare?»), come logica pura e testata.
 * Decide quali passi ci sono, cosa accende ogni livello, quali app proporre da inibire, gli orari della sera e da
 * quale passo riprendere una configurazione interrotta. Le schermate stanno in OnboardingActivity.
 */
public final class Avvio {
    private Avvio() {}

    // ---------- I livelli ----------
    public static final int LEGGERO = 0, DECISO = 1, CONFIGURA = 2, DA_TE = 3;
    public static final String[] LIVELLI = {"Leggero", "Deciso", "Configura da solo", "Configurato da te"};

    // ---------- I passi (si aggiungono a quelli di Flusso) ----------
    public static final int GOALS = Flusso.GOALS, HOME = Flusso.HOME, APP = Flusso.APP, PEOPLE = Flusso.PEOPLE,
            NOTIF = Flusso.PERMS, DOOM = Flusso.DOOM, SLEEP = Flusso.SLEEP, READY = Flusso.READY;
    public static final int QUANTO = 9, PREFS = 10, USAGE = 11, PILL = 12;

    /**
     * Le schermate del flusso, nell'ordine. Con nessun obiettivo: home, app preferite, pronto. Altrimenti dopo la home
     * «Quanto vuoi staccare?» e i passi degli obiettivi scelti. {@code usageGranted}: dati di utilizzo già concessi
     * (la schermata che li chiede si salta); {@code overlayGranted}: «sopra le altre app» già concesso.
     */
    public static int[] steps(boolean notif, boolean doom, boolean sleep, int level, boolean usageGranted, boolean overlayGranted) {
        List<Integer> s = new ArrayList<Integer>();
        s.add(GOALS);
        s.add(HOME);
        if (!notif && !doom && !sleep) {
            s.add(APP);
            s.add(READY);
            return toArray(s);
        }
        s.add(QUANTO);
        boolean contacts = needsContacts(notif, sleep, level);
        if (level == CONFIGURA) {
            s.add(APP);
            if (contacts) s.add(PEOPLE);
        } else if (contacts) {
            s.add(PREFS);
        } else {
            s.add(APP);
        }
        if (notif && level != LEGGERO) s.add(NOTIF);
        if (doom) {
            if (!usageGranted) s.add(USAGE);
            s.add(DOOM);
            if (level == DECISO && !overlayGranted) s.add(PILL);
        }
        if (sleep) s.add(SLEEP);
        s.add(READY);
        return toArray(s);
    }

    /** La rubrica serve per i preferiti: con Meno interruzioni, o con il sonno, ma non con Leggero. */
    public static boolean needsContacts(boolean notif, boolean sleep, int level) {
        return level != LEGGERO && (notif || sleep);
    }

    /** «Non disturbare» si chiede una volta: nel passo Notifiche se c'è, altrimenti nella sera (mai con Leggero). */
    public static boolean dndInSleep(boolean notif, int level) {
        return level != LEGGERO && !notif;
    }

    /** Il contatore: le schermate di −minus, senza la prima («Cosa vuoi cambiare?»). */
    public static int count(int[] steps) { return Flusso.count(steps); }

    /** «Finisci dopo» dal passo 3 in poi (dopo «La tua home»). */
    public static boolean canFinishLater(int[] steps, int idx) { return idx >= 2 && idx < steps.length - 1; }

    // ---------- Cosa accende ogni livello ----------
    /** Livello della pausa per le app proposte: Leggero solo la pausa, gli altri pausa e scopo. */
    public static int pauseLevel(int level) { return level == LEGGERO ? Scopo.PAUSE : Scopo.SCOPE; }

    /** La pillola del tempo: solo con Deciso (con Configura si accende poi da Impostazioni). */
    public static boolean pill(int level) { return level == DECISO; }

    /** Con Leggero Meno interruzioni resta acceso ma in pausa: le notifiche passano tutte. */
    public static boolean notifPaused(int level) { return level == LEGGERO; }

    /** Di notte passano solo i preferiti (Deciso e Configura); con Leggero arriva tutto. */
    public static boolean nightOnlyFavorites(int level) { return level != LEGGERO; }

    /** Quante app propone Leggero: le 3 più usate. Gli altri livelli: tutte quelle oltre la soglia. */
    public static int maxProposals(int level) { return level == LEGGERO ? 3 : Integer.MAX_VALUE; }

    /** Rifai: dopo un cambio a mano il livello è «Configurato da te»; passare a un livello chiede conferma. */
    public static boolean confirmChange(int saved, int chosen) { return saved == DA_TE && chosen != DA_TE; }

    // ---------- App da inibire: proposte per segnali ----------
    /** I segnali d'uso di un'app negli ultimi 7 giorni (medie al giorno). */
    public static final class Uso {
        public final String pkg, label;
        public final boolean socialOrVideo;
        public final double opensPerDay, shortPerDay, afterUnlockPerDay, minutesPerDay;
        public final int lateNights; // notti su 7 con uso dopo l'ora di dormire
        public Uso(String pkg, String label, boolean socialOrVideo, double opensPerDay, double shortPerDay,
                   double afterUnlockPerDay, int lateNights, double minutesPerDay) {
            this.pkg = pkg; this.label = label; this.socialOrVideo = socialOrVideo; this.opensPerDay = opensPerDay;
            this.shortPerDay = shortPerDay; this.afterUnlockPerDay = afterUnlockPerDay; this.lateNights = lateNights;
            this.minutesPerDay = minutesPerDay;
        }
    }

    /** Soglie (da tarare in beta). */
    public static final double FORTE_APERTURE = 15;
    public static final int FORTE_NOTTI = 3;

    /**
     * Si propone? Social e video se usati negli ultimi 7 giorni; le altre app solo con un segnale forte
     * (15+ aperture al giorno, o uso dopo l'ora di dormire in 3 notti su 7).
     */
    public static boolean propose(Uso u) {
        boolean used = u.opensPerDay > 0 || u.minutesPerDay > 0;
        if (u.socialOrVideo) return used;
        return u.opensPerDay >= FORTE_APERTURE || u.lateNights >= FORTE_NOTTI;
    }

    /** Un punteggio che pesa più segnali, non solo il tempo. */
    public static double score(Uso u) {
        return u.opensPerDay * 2 + u.shortPerDay * 3 + u.afterUnlockPerDay * 4 + u.lateNights * 6 + u.minutesPerDay / 5;
    }

    /** Il segnale più forte, da mostrare sotto il nome. */
    public static String reason(Uso u) {
        // una scala, dal segnale più legato al gesto automatico al più generico
        if (u.afterUnlockPerDay >= 5 || (u.opensPerDay > 0 && u.afterUnlockPerDay / u.opensPerDay >= 0.25))
            return Math.round(u.opensPerDay) + " aperture al giorno · la apri appena sblocchi";
        if (u.lateNights >= FORTE_NOTTI) return "spesso dopo l'ora di dormire";
        if (u.shortPerDay >= 5) return "tante aperture brevi, " + Math.round(u.opensPerDay) + " al giorno";
        if (u.minutesPerDay >= 30) return durata(u.minutesPerDay) + " al giorno";
        return Math.round(u.opensPerDay) + " aperture al giorno";
    }

    /** 100 → «1 h 40 min», 40 → «40 min». */
    public static String durata(double minutes) {
        long m = Math.round(minutes);
        if (m < 60) return m + " min";
        return (m / 60) + " h" + (m % 60 == 0 ? "" : " " + (m % 60) + " min");
    }

    /** Le proposte, dalla più forte; Leggero ne tiene 3. */
    public static List<Uso> proposals(List<Uso> all, int level) {
        List<Uso> out = new ArrayList<Uso>();
        for (Uso u : all) if (propose(u)) out.add(u);
        Collections.sort(out, new Comparator<Uso>() {
            public int compare(Uso a, Uso b) { return Double.compare(score(b), score(a)); }
        });
        int max = maxProposals(level);
        return out.size() > max ? new ArrayList<Uso>(out.subList(0, max)) : out;
    }

    /** «PROPOSTE (n)» solo da 6 in su. */
    public static String proposalsLabel(int n) { return n >= 6 ? "Proposte (" + n + ")" : "Proposte"; }

    // ---------- La tua sera ----------
    public static final int SONNO_BASE = 450, SONNO_PASSO = 30, SONNO_MIN = 300, SONNO_MAX = 600;

    /** − e + cambiano di mezz'ora, tra 5 e 10 ore. */
    public static int sleepStep(int sleepMin, int dir) {
        return Math.max(SONNO_MIN, Math.min(SONNO_MAX, sleepMin + dir * SONNO_PASSO));
    }

    /**
     * Gli orari della sera, in minuti dalla mezzanotte: {home alla sera, ora di dormire, sveglia, torna tutto}.
     * Mezz'ora prima di dormire la home passa alla sera; mezz'ora dopo la sveglia torna tutto.
     */
    public static int[] evening(int wakeMin, int sleepMin) {
        int bed = Notte.bedMin(wakeMin, sleepMin);
        return new int[]{mod(bed - 30), bed, wakeMin, mod(wakeMin + 30)};
    }

    private static int mod(int m) { return ((m % 1440) + 1440) % 1440; }

    // ---------- Ripresa ----------
    /**
     * Da quale schermata riprendere: lo stesso passo salvato, se c'è ancora nel percorso di oggi; altrimenti il primo
     * passo che viene dopo (per posizione nel vecchio percorso); mai prima di «La tua home».
     */
    public static int resumeIndex(int[] oldPath, int oldIdx, int[] newPath) {
        if (oldPath == null || newPath == null || newPath.length == 0) return 0;
        oldIdx = Math.max(0, Math.min(oldIdx, oldPath.length - 1));
        for (int i = oldIdx; i < oldPath.length; i++) {
            int at = indexOf(newPath, oldPath[i]);
            if (at >= 0) return at;
        }
        return newPath.length - 1;
    }

    /** «15 di 19» per la scheda in home e la ricerca. */
    public static String progress(int[] steps, int idx) {
        int total = count(steps);
        int pos = steps.length > 0 && steps[0] == GOALS ? idx : idx + 1;
        return Math.max(1, Math.min(pos, total)) + " di " + total;
    }

    /** Percorso salvato come testo «0,1,9,10» e ritorno. */
    public static String save(int[] steps) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < steps.length; i++) { if (i > 0) b.append(','); b.append(steps[i]); }
        return b.toString();
    }

    public static int[] load(String s) {
        if (s == null || s.trim().length() == 0) return new int[0];
        String[] p = s.split(",");
        int[] out = new int[p.length];
        try {
            for (int i = 0; i < p.length; i++) out[i] = Integer.parseInt(p[i].trim());
        } catch (NumberFormatException e) {
            return new int[0];
        }
        return out;
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return -1;
    }

    private static int[] toArray(List<Integer> l) {
        int[] out = new int[l.size()];
        for (int i = 0; i < out.length; i++) out[i] = l.get(i);
        return out;
    }
}
