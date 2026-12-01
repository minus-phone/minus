package it.essenziale.launcher;

import java.text.Normalizer;
import java.util.Locale;

/**
 * 0.28 (Evolutiva 025): il primo avvio, flusso A (tutti gli obiettivi in fila), come logica pura e testata, senza Android.
 * Dato l'insieme degli obiettivi dice quali schermate ci sono e in che ordine: il contatore «Passo X di N · nome» conta le
 * schermate vere (la prima, «Di cosa hai bisogno?», non si conta; l'ultima, Pronto, sì). Qui stanno anche i testi che si
 * compongono (riepilogo di Pronto) e i piccoli calcoli delle schermate (lettere trovate in grassetto, ora di staccare).
 */
public final class Flusso {
    private Flusso() {}

    /** I passi, nell'ordine in cui compaiono. */
    public static final int GOALS = 0, HOME = 1, APP = 2, PEOPLE = 3, SERV = 4, PERMS = 5, DOOM = 6, SLEEP = 7, READY = 8;

    /** I nomi degli obiettivi (Goals.NAMES li riprende da qui). */
    public static final String N_NOTIF = "Meno interruzioni", N_DOOM = "Meno doomscrolling", N_SLEEP = "Meno interferenze sul sonno";
    public static final String G_PREFERITI = "Preferiti";

    /**
     * Le schermate per gli obiettivi scelti. {@code perms}: vero se manca almeno uno dei due permessi di Android
     * (accesso alle notifiche, Non disturbare): la schermata dei due permessi si vede solo allora.
     */
    public static int[] steps(boolean notif, boolean doom, boolean sleep, boolean perms) {
        int[] tmp = new int[9];
        int n = 0;
        tmp[n++] = GOALS;
        tmp[n++] = HOME;
        tmp[n++] = APP;
        if (notif) {
            tmp[n++] = PEOPLE;
            tmp[n++] = SERV;
            if (perms) tmp[n++] = PERMS;
        }
        if (doom) tmp[n++] = DOOM;
        if (sleep) tmp[n++] = SLEEP;
        tmp[n++] = READY;
        int[] out = new int[n];
        System.arraycopy(tmp, 0, out, 0, n);
        return out;
    }

    /** 0.28.1: i passi con un campo Cerca (Elenco o ComboContatti): con la tastiera aperta il piede si nasconde. */
    public static boolean hasSearch(int step) { return step == APP || step == PEOPLE || step == SERV || step == DOOM; }

    /** 0.28.1: la tastiera è aperta se si mangia più del 15% dell'altezza della finestra. */
    public static boolean keyboardOpen(int windowH, int visibleH) { return windowH > 0 && windowH - visibleH > windowH * 0.15; }

    /** 0.28.1: il piede (‹ e «Avanti») si vede sempre, tranne nei passi con ricerca a tastiera aperta. */
    public static boolean footVisible(boolean searchStep, boolean keyboard) { return !(searchStep && keyboard); }

    /** I passi di un solo obiettivo (dalle Impostazioni o dal promemoria «Prova un obiettivo»): 0 interruzioni, 1 doomscrolling, 2 sonno. */
    public static int[] goalSteps(int goal, boolean perms) {
        if (goal == 0) return perms ? new int[]{PEOPLE, SERV, PERMS} : new int[]{PEOPLE, SERV};
        if (goal == 1) return new int[]{DOOM};
        if (goal == 2) return new int[]{SLEEP};
        return new int[0];
    }

    private static boolean has(int[] steps, int s) {
        for (int x : steps) if (x == s) return true;
        return false;
    }

    /** N di «Passo X di N»: le schermate vere, senza la prima («Di cosa hai bisogno?»). */
    public static int count(int[] steps) {
        return steps.length > 0 && steps[0] == GOALS ? steps.length - 1 : steps.length;
    }

    /** X di «Passo X di N» per il passo in posizione {@code idx} del percorso (0 per la prima schermata, che non si conta). */
    public static int position(int[] steps, int idx) {
        return steps.length > 0 && steps[0] == GOALS ? idx : idx + 1;
    }

    /** «Passo 2 di 8»; l'ultima schermata dice «Fatto», la prima non ha contatore (stringa vuota). */
    public static String counter(int[] steps, int idx) {
        int s = steps[idx];
        if (s == GOALS) return "";
        if (s == READY) return "Fatto";
        return "Passo " + position(steps, idx) + " di " + count(steps);
    }

    /** Il nome del gruppo che sta accanto al contatore (null = nessuno): Preferiti, o il nome dell'obiettivo. */
    public static String group(int[] steps, int step) {
        switch (step) {
            case PEOPLE: case SERV: return G_PREFERITI;
            case APP: return has(steps, PEOPLE) ? G_PREFERITI : null; // senza Meno interruzioni c'è solo App, senza gruppo
            case PERMS: return N_NOTIF;
            case DOOM: return N_DOOM;
            case SLEEP: return N_SLEEP;
            default: return null;
        }
    }

    /** I passi del gruppo Preferiti presenti nel percorso, in ordine (App solo se ci sono anche i Contatti). */
    private static int[] preferiti(int[] steps) {
        int n = 0;
        int[] tmp = new int[3];
        if (has(steps, PEOPLE) && has(steps, APP)) tmp[n++] = APP;
        if (has(steps, PEOPLE)) tmp[n++] = PEOPLE;
        if (has(steps, SERV)) tmp[n++] = SERV;
        int[] out = new int[n];
        System.arraycopy(tmp, 0, out, 0, n);
        return out;
    }

    /** Il sottocontatore del gruppo Preferiti: «1 di 3 · App», «2 di 3 · Contatti», «3 di 3 · Servizi»; null fuori dal gruppo. */
    public static String subCounter(int[] steps, int step) {
        int[] g = preferiti(steps);
        for (int i = 0; i < g.length; i++) if (g[i] == step) return (i + 1) + " di " + g.length + " · " + stepName(step);
        return null;
    }

    /** Posizione (da 1) e totale del sottocontatore; null fuori dal gruppo. */
    public static int[] subPos(int[] steps, int step) {
        int[] g = preferiti(steps);
        for (int i = 0; i < g.length; i++) if (g[i] == step) return new int[]{i + 1, g.length};
        return null;
    }

    /** Il titolo del passo. */
    public static String stepName(int step) {
        switch (step) {
            case HOME: return "La tua home";
            case APP: return "App";
            case PEOPLE: return "Contatti";
            case SERV: return "Servizi";
            case PERMS: return "Due permessi di Android";
            case DOOM: return "App da inibire";
            case SLEEP: return "Quando dormi";
            case READY: return "Pronto";
            default: return "Di cosa hai bisogno?";
        }
    }

    // ---------- Testi di Pronto ----------

    static String plural(int n, String one, String many) { return n + " " + (n == 1 ? one : many); }

    /** «2 preferiti, 3 servizi. Il resto aspetta in Notifiche.» I servizi saltati (-1) non si nominano. */
    public static String summaryNotif(int people, int services) {
        StringBuilder b = new StringBuilder();
        if (people > 0) b.append(plural(people, "preferito", "preferiti"));
        if (services > 0) { if (b.length() > 0) b.append(", "); b.append(plural(services, "servizio", "servizi")); }
        if (b.length() > 0) b.append(". ");
        return b + "Il resto aspetta in Notifiche.";
    }

    /** «Pausa su 3 app, pillola accesa.» */
    public static String summaryDoom(int apps, boolean pill) {
        if (apps <= 0) return "Nessuna app scelta.";
        return "Pausa su " + plural(apps, "app", "app") + (pill ? ", pillola accesa." : ".");
    }

    /** «Dalle 22:30. Prima settimana di prova.» */
    public static String summarySleep(int offMin) {
        return "Dalle " + Notte.hhmm(offMin) + ". Prima settimana di prova.";
    }

    // ---------- Ora di staccare ----------

    /**
     * Si sceglie l'ora di staccare; −minus la ricava da sveglia, ore di sonno e anticipo. Cambia l'anticipo se l'ora scelta
     * cade tra 0 e 120 minuti prima di andare a dormire; altrimenti tiene l'anticipo e sposta le ore di sonno.
     * Restituisce {ore di sonno, anticipo} in minuti.
     */
    public static int[] offToParams(int wake, int sleep, int lead, int off) {
        int bed = Notte.bedMin(wake, sleep);
        int newLead = (((bed - off) % 1440) + 1440) % 1440;
        if (newLead <= 120) return new int[]{sleep, newLead};
        int newSleep = (((wake - lead - off) % 1440) + 1440) % 1440;
        if (newSleep < 180) newSleep = 180; // meno di 3 ore di sonno non hanno senso: si ferma lì
        return new int[]{newSleep, lead};
    }

    // ---------- Lettere trovate ----------

    private static String fold(char c) {
        return Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ITALY);
    }

    /**
     * Dove cade nel nome ciò che si è scritto, per metterlo in grassetto: {inizio, fine} (fine esclusa), o null.
     * Senza accenti e senza maiuscole; vale prima l'inizio di una parola, poi un punto qualunque.
     */
    public static int[] matchRange(String label, String query) {
        if (label == null || query == null) return null;
        String q = Cerca.norm(query);
        if (q.length() == 0) return null;
        StringBuilder folded = new StringBuilder();
        int[] origin = new int[label.length() * 3 + 1];
        for (int i = 0; i < label.length(); i++) {
            String f = fold(label.charAt(i));
            for (int k = 0; k < f.length(); k++) { origin[folded.length()] = i; folded.append(f.charAt(k)); }
        }
        String f = folded.toString();
        int at = -1;
        for (int i = f.indexOf(q); i >= 0; i = f.indexOf(q, i + 1)) {
            if (i == 0 || !Character.isLetterOrDigit(f.charAt(i - 1))) { at = i; break; } // inizio di parola
            if (at < 0) at = i;
        }
        if (at < 0) return null;
        int start = origin[at], end = origin[at + q.length() - 1] + 1;
        return new int[]{start, end};
    }
}
