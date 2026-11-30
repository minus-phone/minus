package it.essenziale.launcher;

/**
 * 0.27 (Evolutiva 024): come si descrive il tipo di un calendario (sotto il nome, nella scelta del calendario e sotto
 * la riga «Calendario» del modulo): solo il tipo, mai l'e-mail dell'account. Logica pura, coperta dal test.
 */
public final class Calendari {
    private Calendari() {}

    public static final String GOOGLE_TYPE = "com.google", LOCAL_TYPE = "LOCAL";

    /**
     * «Google Calendar» per gli account Google, «Sul telefono» per quelli locali, altrimenti il nome dell'app
     * dell'account ({@code appLabel}, se si è trovato), altrimenti niente (stringa vuota).
     */
    public static String typeLabel(String type, String appLabel) {
        if (GOOGLE_TYPE.equals(type)) return "Google Calendar";
        if (LOCAL_TYPE.equals(type)) return "Sul telefono";
        return appLabel == null ? "" : appLabel.trim();
    }

    /** Nome e, se c'è, il tipo su una seconda riga: «Famiglia\nGoogle Calendar». */
    public static String twoLines(String name, String type) {
        return type == null || type.length() == 0 ? name : name + "\n" + type;
    }

    // ---- 0.28: calendari condivisi che non si sincronizzano ----

    /** 0.28: pausa minima tra due richieste di sincronizzazione (2 minuti). */
    public static final long SYNC_PAUSA_MS = 2L * 60 * 1000;

    /** 0.28: vero se si può chiedere una nuova sincronizzazione ({@code ultima} = 0 se mai chiesta; orologio tornato indietro conta come dovuta). */
    public static boolean syncDovuta(long ultima, long ora) {
        return ultima <= 0 || ora < ultima || ora - ultima >= SYNC_PAUSA_MS;
    }

    /**
     * 0.28: i calendari da mostrare. Parte dalla scelta ({@code scelti}); un id presente ora e mai visto prima
     * ({@code visti}) entra tra i mostrati. Un id già visto che non è tra i scelti è stato nascosto a mano: resta nascosto.
     * Senza elenco dei visti ({@code visti == null}, primo avvio dopo l'aggiornamento) nulla si aggiunge.
     */
    public static java.util.Set<Long> mostrati(java.util.Set<Long> scelti, java.util.Set<Long> visti, java.util.Set<Long> presenti) {
        java.util.Set<Long> out = new java.util.LinkedHashSet<Long>();
        if (scelti != null) out.addAll(scelti);
        if (visti == null || presenti == null) return out;
        for (Long id : presenti) if (!visti.contains(id)) out.add(id);
        return out;
    }

    /** 0.28: i visti dopo l'aggiornamento: quelli di prima più tutti i presenti. */
    public static java.util.Set<Long> vistiDopo(java.util.Set<Long> visti, java.util.Set<Long> presenti) {
        java.util.Set<Long> out = new java.util.LinkedHashSet<Long>();
        if (visti != null) out.addAll(visti);
        if (presenti != null) out.addAll(presenti);
        return out;
    }

    /** 0.28: «3,7,12» in insieme di id (voci non numeriche scartate); null se la stringa è null. */
    public static java.util.Set<Long> parseIds(String s) {
        if (s == null) return null;
        java.util.Set<Long> out = new java.util.LinkedHashSet<Long>();
        for (String t : s.split(",")) { try { out.add(Long.parseLong(t.trim())); } catch (Exception ignored) {} }
        return out;
    }

    public static String joinIds(java.util.Set<Long> ids) {
        StringBuilder b = new StringBuilder();
        for (Long id : ids) { if (b.length() > 0) b.append(","); b.append(id); }
        return b.toString();
    }
}
