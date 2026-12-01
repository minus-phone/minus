package it.essenziale.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 0.28.1 (Evolutiva 028): la logica pura dei preferiti da riordinare, senza Android, per poterla provare: spostare un
 * elemento su o giù (maniglia ≡ e azioni «Sposta su» / «Sposta giù»), dove cade un elemento trascinato, le proposte
 * della combobox «Contatti e gruppi» (persone e gruppi insieme) e le scritte dei contatori.
 */
final class Preferiti {
    private Preferiti() {}

    /** Un elemento proponibile: persona o gruppo, con una chiave che non confonde un gruppo e una persona con lo stesso nome. */
    static final class Cand {
        final String key, label;
        final boolean group;
        Cand(String key, String label, boolean group) { this.key = key; this.label = label; this.group = group; }
    }

    // ---------- Ordine ----------

    /** Sposta l'elemento in posizione {@code from} in posizione {@code to} (gli altri scalano); fuori dai limiti non cambia niente. */
    static <T> List<T> move(List<T> l, int from, int to) {
        List<T> out = new ArrayList<T>(l);
        if (from < 0 || from >= out.size() || to < 0 || to >= out.size() || from == to) return out;
        out.add(to, out.remove(from));
        return out;
    }

    /** «Sposta su» (delta −1) e «Sposta giù» (+1). */
    static <T> List<T> moveBy(List<T> l, int k, int delta) { return move(l, k, k + delta); }

    /** Si può spostare di {@code delta} posti l'elemento k di una lista di n? (il primo non va su, l'ultimo non va giù) */
    static boolean canMove(int n, int k, int delta) { return k >= 0 && k < n && k + delta >= 0 && k + delta < n; }

    /**
     * Dove cade una riga trascinata: la posizione (da 0) la cui fascia contiene il centro della riga. Sopra la prima è 0,
     * sotto l'ultima è l'ultima. {@code tops} e {@code heights} sono le fasce di tutte le righe, dall'alto.
     */
    static int slot(int center, int[] tops, int[] heights) {
        int n = tops.length;
        if (n == 0) return 0;
        if (center < tops[0]) return 0;
        for (int j = 0; j < n; j++) if (center < tops[j] + heights[j]) return j;
        return n - 1;
    }

    /** Dove va la cima della riga trascinata da {@code from} a {@code to}, perché le altre scalino senza buchi né sovrapposizioni. */
    static int landingTop(int from, int to, int[] tops, int[] heights) {
        if (to <= from) return tops[to];
        return tops[to] + heights[to] - heights[from];
    }

    // ---------- Proposte ----------

    /**
     * Le proposte mentre si scrive: persone e gruppi insieme, non ancora scelti, quelli che iniziano così prima, al massimo
     * {@code max}. I gruppi ci sono come le persone (quelli già visti nelle notifiche).
     */
    static List<Cand> suggest(List<Cand> pool, Set<String> chosenKeys, final String q, int max) {
        List<Cand> out = new ArrayList<Cand>();
        for (Cand c : pool) if (!chosenKeys.contains(c.key) && Cerca.score(c.label, q) > 0) out.add(c);
        Collections.sort(out, new Comparator<Cand>() {
            public int compare(Cand x, Cand y) { return Cerca.score(y.label, q) - Cerca.score(x.label, q); } // stabile: a parità, l'ordine di partenza
        });
        return out.size() > max ? new ArrayList<Cand>(out.subList(0, max)) : out;
    }

    /** La chiave dentro la combobox: persone e gruppi non si confondono anche se si chiamano uguale. */
    static String key(boolean group, String name) { return (group ? "g:" : "p:") + Cerca.norm(name); }

    // ---------- Scritte ----------

    /** «Scelte · 3» o, con un massimo, «Scelte · 3 di 8» (al maschile «Scelti»). */
    static String count(boolean female, int n, int max) {
        return (female ? "Scelte" : "Scelti") + " · " + n + (max > 0 ? " di " + max : "");
    }

    /** Dopo «Sposta su»/«Sposta giù», ciò che dice TalkBack: «Telegram, posizione 2 di 8». */
    static String position(String name, int k, int n) { return name + ", posizione " + (k + 1) + " di " + n; }

    /** Il nome in minuscolo senza accenti, per confrontare un nome salvato con uno mostrato. */
    static String same(String s) { return Cerca.norm(s).toLowerCase(Locale.ITALY); }
}
