package it.essenziale.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 0.31: quanto usi app e persone, per mettere prima in Ricerca ciò che usi di più. Pura, senza Android.
 *
 * Ogni uso aggiunge un punto (un messaggio ricevuto ne aggiunge meno); i punti si dimezzano ogni due settimane, così
 * l'ordine segue le abitudini di adesso. Righe salvate: «chiave | punti | quando» (al massimo {@link #MAX}).
 * Chiavi: «a:pacchetto» per le app, «p:nome normalizzato» per persone e gruppi.
 */
public final class Uso {
    private Uso() {}

    public static final long HALF_MS = 14L * 24 * 60 * 60 * 1000;
    public static final int MAX = 300;
    public static final double OPEN = 1.0, MESSAGE = 0.3;

    /** I punti di {@code from} portati a {@code to}: metà ogni due settimane. */
    public static double decay(double points, long from, long to) {
        if (to <= from) return points;
        return points * Math.pow(0.5, (to - from) / (double) HALF_MS);
    }

    private static final class Row { String key; double pts; long t; }

    private static Row parse(String line) {
        if (line == null) return null;
        String[] p = line.split(" \\| ");
        if (p.length < 3) return null;
        try {
            Row r = new Row();
            r.key = p[0].trim(); r.pts = Double.parseDouble(p[1].trim()); r.t = Long.parseLong(p[2].trim());
            return r.key.length() == 0 ? null : r;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String line(Row r) {
        return r.key + " | " + String.format(Locale.ROOT, "%.4f", r.pts) + " | " + r.t;
    }

    /** Un uso in più per {@code key}: le altre righe restano com'erano; oltre {@link #MAX} esce chi vale meno adesso. */
    public static List<String> bump(List<String> lines, String key, double weight, long now) {
        String k = key.replace("|", "/").trim();
        final Map<String, Row> rows = new HashMap<String, Row>();
        for (String s : lines) { Row r = parse(s); if (r != null) rows.put(r.key, r); }
        Row r = rows.get(k);
        if (r == null) { r = new Row(); r.key = k; r.pts = 0; r.t = now; rows.put(k, r); }
        r.pts = decay(r.pts, r.t, now) + weight;
        r.t = Math.max(r.t, now);
        final long at = now;
        List<Row> all = new ArrayList<Row>(rows.values());
        Collections.sort(all, new Comparator<Row>() {
            public int compare(Row a, Row b) {
                int c = Double.compare(decay(b.pts, b.t, at), decay(a.pts, a.t, at));
                return c != 0 ? c : a.key.compareTo(b.key);
            }
        });
        List<String> out = new ArrayList<String>();
        for (Row x : all) { if (out.size() >= MAX) break; out.add(line(x)); }
        return out;
    }

    /** I punti di adesso, chiave per chiave. */
    public static Map<String, Double> scores(List<String> lines, long now) {
        Map<String, Double> m = new HashMap<String, Double>();
        for (String s : lines) {
            Row r = parse(s);
            if (r != null) m.put(r.key, decay(r.pts, r.t, now));
        }
        return m;
    }

    /** Il tempo passato in un'app (dai dati di utilizzo, ultime due settimane) in punti: un'ora ne vale circa tre. */
    public static double minutesPoints(long minutes) {
        if (minutes <= 0) return 0;
        return Math.log(1 + minutes) / Math.log(2) / 2;
    }

    /** La chiave di una persona o di un gruppo, la stessa da ovunque arrivi il nome. */
    public static String personKey(String name) { return "p:" + Cerca.norm(name); }

    public static String appKey(String pkg) { return "a:" + pkg; }

    // ---------- L'ultima app usata con una persona: «nome normalizzato | codice» ----------

    public static String lastApp(List<String> lines, String name) {
        String k = Cerca.norm(name);
        for (String s : lines) {
            int i = s.lastIndexOf(" | ");
            if (i > 0 && s.substring(0, i).trim().equals(k)) return s.substring(i + 3).trim();
        }
        return null;
    }

    public static List<String> setLastApp(List<String> lines, String name, String code) {
        String k = Cerca.norm(name).replace("|", "/");
        List<String> out = new ArrayList<String>();
        out.add(k + " | " + code);
        for (String s : lines) {
            if (out.size() >= MAX) break;
            int i = s.lastIndexOf(" | ");
            if (i > 0 && s.substring(0, i).trim().equals(k)) continue;
            out.add(s);
        }
        return out;
    }

    /** Le app di una persona in ordine fisso (la mano lo impara): WhatsApp, Telegram, chiamata, SMS, mail. */
    public static final String[] ORDER = {"WA", "TG", "TEL", "SMS", "MAIL"};

    public static List<String> fixedOrder(List<String> codes) {
        List<String> out = new ArrayList<String>();
        for (String o : ORDER) if (codes.contains(o)) out.add(o);
        for (String c : codes) if (!out.contains(c)) out.add(c);
        return out;
    }

    /** Con quale app si apre un preferito: l'ultima usata, se c'è ancora; altrimenti la prima nell'ordine fisso. */
    public static String openWith(List<String> codes, String last) {
        if (last != null && codes.contains(last)) return last;
        List<String> f = fixedOrder(codes);
        return f.isEmpty() ? null : f.get(0);
    }
}
