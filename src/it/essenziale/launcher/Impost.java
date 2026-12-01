package it.essenziale.launcher;

import java.util.List;

/**
 * 0.28 (Evolutiva 026): i testi di Impostazioni (sottotitoli di Generali, degli obiettivi e di Aspetto) e la regola della
 * riga «Da completare». Logica pura, senza Android, coperta dal test.
 */
public final class Impost {
    private Impost() {}

    public static final String GENERALI_SUB = "Aspetto, calendario, app preferite, tastiera, comandi vocali";
    public static final String LOCK_ON_SUB = "Ora, impegni, sveglia, attività in corso";
    public static final String LOCK_OFF_SUB = "Resta la schermata di blocco di Android";

    /** 0.28.1: i temi (U li riprende da qui, così la regola del tema predefinito si prova senza Android). */
    public static final String TEMA_CHIARO = "chiaro", TEMA_SCURO = "scuro", TEMA_AUTO = "automatico";

    /**
     * 0.28.1: il tema di chi non ne ha ancora scelto uno. Una nuova installazione parte da «Automatico» (segue il sistema);
     * chi aggiorna e non l'aveva mai toccato resta sul chiaro, come prima. Chi ha scelto un tema lo tiene (non passa di qui).
     */
    public static String defaultTheme(boolean newInstall) { return newInstall ? TEMA_AUTO : TEMA_CHIARO; }

    /** La riga «Da completare» c'è solo se manca qualcosa. */
    public static boolean todoVisible(int n) { return n > 0; }

    public static String todoTitle(int n) { return "Da completare · " + n; }

    /** I primi due elementi, separati da virgola: «Dati di utilizzo, App a portata». Con nessuno, stringa vuota. */
    public static String todoSub(List<String> names) {
        if (names == null || names.isEmpty()) return "";
        String a = names.get(0);
        return names.size() == 1 ? a : a + ", " + names.get(1);
    }

    /** «Acceso · 13 preferiti» oppure «Spento». */
    public static String notifSub(boolean on, int favorites) {
        return on ? "Acceso · " + favorites + (favorites == 1 ? " preferito" : " preferiti") : "Spento";
    }

    /** «Acceso · pausa su 3 app» oppure «Spento». */
    public static String doomSub(boolean on, int apps) {
        return on ? "Acceso · pausa su " + apps + " app" : "Spento";
    }

    /** «Acceso · dalle 22:30» oppure «Spento». */
    public static String sleepSub(boolean on, String hhmm) {
        return on ? "Acceso · dalle " + hhmm : "Spento";
    }

    /**
     * «Tema chiaro · testo normale · schermata di blocco −minus». Il tema è quello vero (chiaro, scuro, automatico);
     * la schermata di blocco compare solo se è accesa.
     */
    public static String aspettoSub(String themeName, boolean bigText, boolean lockOn) {
        return "Tema " + themeName.toLowerCase(java.util.Locale.ITALY) + " · testo " + (bigText ? "grande" : "normale")
                + (lockOn ? " · schermata di blocco −minus" : "");
    }

    public static String portataSub(int apps) { return apps + " app"; }

    public static String lockSub(boolean on) { return on ? LOCK_ON_SUB : LOCK_OFF_SUB; }

    /** «La tua alternativa» sta in Meno doomscrolling; se questo è spento, nel sonno (che qui è già acceso). */
    public static boolean alternativeInDoom(boolean doomOn) { return doomOn; }

    public static boolean alternativeInSleep(boolean doomOn, boolean sleepOn) { return !doomOn && sleepOn; }
}
