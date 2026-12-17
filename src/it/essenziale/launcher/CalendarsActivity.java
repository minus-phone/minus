package it.essenziale.launcher;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Quali calendari mostrare (e sincronizzare) in Essenziale, e dove vanno i nuovi impegni. */
public class CalendarsActivity extends PageActivity {

    private LinearLayout list;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = U.screen(this, "Calendari");
        TextView intro = U.text(this, "Scegli quali calendari mostrare e sincronizzare. Gli altri restano negli account, ma non compaiono in −minus.", 14, U.MUTED, false);
        intro.setPadding(0, U.dp(this, 4), 0, U.dp(this, 6));
        root.addView(intro);
        ScrollView sv = new ScrollView(this);
        list = U.col(this);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        if (!U.hasCalendar(this) || !U.canWriteCalendar(this))
            requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR}, 40);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) { render(); }

    static String accountLabel(U.CalRow r) {
        String t = r.type == null ? "" : r.type;
        String a = r.account == null ? "" : r.account;
        if (t.equals("com.google")) return "Google · " + a;
        if (t.equals("LOCAL")) return "Sul telefono";
        if (t.contains("exchange") || t.contains("outlook") || t.contains("microsoft")) return "Lavoro · " + a;
        if (t.contains("ics") || t.contains("subscri")) return "Abbonamenti · " + a;
        return a.length() > 0 ? a : t;
    }

    private void render() {
        list.removeAllViews();
        if (!U.hasCalendar(this)) {
            list.addView(U.text(this, "Serve il permesso di leggere il calendario.", 15, U.INK, false));
            return;
        }
        List<U.CalRow> cals = U.allCalendars(this);
        final Set<Long> shown = U.shownCalendars(this);
        String account = null;
        for (final U.CalRow r : cals) {
            String acc = accountLabel(r);
            if (!acc.equals(account)) { account = acc; list.addView(U.label(this, acc)); }
            final boolean on = shown.contains(r.id);
            LinearLayout row = U.row(this);
            row.setMinimumHeight(U.dp(this, 54));
            PressB.row(row); // 0.21: riga senza bordo: si scurisce il fondo (almeno 240 ms)
            LinearLayout tx = U.col(this);
            tx.addView(U.text(this, r.name, 16, U.INK, false));
            String note = r.access >= android.provider.CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR ? "" : "Solo lettura";
            if (!r.sync) note = (note.length() > 0 ? note + " · " : "") + "Non sincronizzato";
            if (note.length() > 0) tx.addView(U.text(this, note, 13, U.MUTED, false));
            row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(U.toggle(this, on, "cal:" + r.id), new LinearLayout.LayoutParams(U.dp(this, 52), U.dp(this, 32))); // 0.21: lo stesso interruttore di Impostazioni: il pallino scorre
            row.setContentDescription(r.name + (on ? ", mostrato" : ", nascosto"));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Motion.scatto(v);
                    Changes.track(CalendarsActivity.this, r.name + (on ? ": nascosto" : ": mostrato"), new String[]{U.K_CAL_SEL}, new Runnable() { public void run() {
                        if (on) shown.remove(r.id);
                        else {
                            shown.add(r.id);
                            if (!r.sync && U.canWriteCalendar(CalendarsActivity.this)) U.setSync(CalendarsActivity.this, r.id, true);
                        }
                        U.setShownCalendars(CalendarsActivity.this, shown);
                    } }, new Runnable() { public void run() { render(); } });
                }
            });
            list.addView(row, U.full());
            list.addView(U.divider(this));
        }
        if (cals.isEmpty()) list.addView(U.text(this, "Nessun calendario sul telefono. Aggiungi un account Google in Impostazioni di Android › Account.", 15, U.INK, false));

        // Calendario per i nuovi impegni. 0.15: scelta in pagina, non in un popup; anche «solo in −minus»
        list.addView(U.label(this, "I nuovi impegni vanno in"));
        if (!U.canWriteCalendar(this)) {
            TextView ask = U.text(this, "Per aggiungere impegni serve il permesso di modificare il calendario ›", 15, U.INK, false);
            ask.setMinHeight(U.dp(this, 48));
            ask.setGravity(android.view.Gravity.CENTER_VERTICAL);
            PressB.row(ask); M.rowLink(ask);
            ask.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                requestPermissions(new String[]{android.Manifest.permission.WRITE_CALENDAR, android.Manifest.permission.READ_CALENDAR}, 41);
            } });
            list.addView(ask, U.full());
        } else {
            final long cur = U.prefs(this).getLong("last_cal", -1);
            for (final U.Cal k : U.writableCalendars(this)) {
                if (U.isMinusCal(k)) continue;
                defaultRow(k.name, k.google() ? "Google · si vede anche in Google Calendar" : U.calNote(k), cur == k.id, k.id);
            }
            long mine = U.minusCalendar(this, false);
            defaultRow("Nessuno: restano in −minus", "Su questo telefono, senza andare in Google Calendar", cur >= 0 && cur == mine, -2);
        }
        // 0.32: promemoria
        list.addView(U.label(this, "Promemoria"));
        final String code = Promemoria.defaultCode(this);
        LinearLayout ar = U.row(this);
        ar.setMinimumHeight(U.dp(this, 56));
        PressB.row(ar);
        LinearLayout atx = U.col(this);
        atx.addView(U.text(this, "Avviso per i nuovi impegni", 15, U.INK, false));
        atx.addView(U.text(this, Avvisi.label(code) + " · lo cambi anche impegno per impegno", 13, U.MUTED, false));
        ar.addView(atx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ar.addView(M.chevron(this));
        ar.setContentDescription("Avviso per i nuovi impegni: " + Avvisi.label(code));
        ar.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pickDefault(code); } });
        list.addView(ar, U.full());
        list.addView(U.divider(this));
        toggleRow("Anche gli impegni senza avviso", Avvisi.NO.equals(code) ? "Con «Nessuno» qui sopra non avvisa"
                : "Quelli presi da altri calendari: ti avvisa −minus, " + Avvisi.label(code).toLowerCase(java.util.Locale.ITALY),
                Promemoria.K_SENZA, Promemoria.senza(this));
        toggleRow("La tua giornata, al mattino", "Un solo avviso con impegni e task di oggi, mezz'ora dopo la sveglia (senza sveglia alle 8)",
                Promemoria.K_GIORNATA, Promemoria.giornata(this));
        TextView pn = U.text(this, "Gli avvisi degli impegni stanno nel calendario: arrivano anche se −minus è chiuso, e li vedi sugli altri dispositivi. In sera passano.", 13, U.MUTED, false);
        pn.setPadding(0, U.dp(this, 10), 0, 0);
        list.addView(pn);

        TextView n = U.text(this, "Il calendario iCloud condiviso col partner arriva tramite l'account Google o con un'app di sincronizzazione.", 13, U.MUTED, false);
        n.setPadding(0, U.dp(this, 10), 0, U.dp(this, 20));
        list.addView(n);
    }

    /** 0.32: l'anticipo di base per i nuovi impegni (e per quelli senza avviso). */
    private void pickDefault(String cur) {
        final String[] codes = Avvisi.codes(false);
        String[] names = new String[codes.length];
        int sel = -1;
        for (int i = 0; i < codes.length; i++) { names[i] = Avvisi.label(codes[i]); if (codes[i].equals(cur)) sel = i; }
        U.dlg(this).setTitle("Avviso per i nuovi impegni")
                .setSingleChoiceItems(names, sel, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, final int w) {
                        d.dismiss();
                        Changes.track(CalendarsActivity.this, "Avviso per i nuovi impegni: " + Avvisi.label(codes[w]).toLowerCase(java.util.Locale.ITALY),
                                new String[]{Promemoria.K_DEF}, new Runnable() { public void run() {
                                    U.prefs(CalendarsActivity.this).edit().putString(Promemoria.K_DEF, codes[w]).apply();
                                } }, new Runnable() { public void run() { Promemoria.schedule(CalendarsActivity.this); render(); } });
                    }
                })
                .setNegativeButton("Annulla", null)
                .show();
    }

    /** 0.32: una riga con titolo, sottotitolo e interruttore (il pallino scorre). */
    private void toggleRow(final String title, String sub, final String key, final boolean on) {
        LinearLayout r = U.row(this);
        r.setMinimumHeight(U.dp(this, 72));
        PressB.row(r);
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, title, 15, U.INK, on));
        tx.addView(U.text(this, sub, 13, U.MUTED, false));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.rightMargin = U.dp(this, 12);
        r.addView(tx, tlp);
        r.addView(U.toggle(this, on, "prom:" + key), new LinearLayout.LayoutParams(U.dp(this, 52), U.dp(this, 32)));
        r.setContentDescription(title + (on ? ", acceso" : ", spento"));
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Motion.scatto(v);
                Changes.track(CalendarsActivity.this, title + (on ? ": spento" : ": acceso"), new String[]{key}, new Runnable() { public void run() {
                    U.prefs(CalendarsActivity.this).edit().putBoolean(key, !on).apply();
                } }, new Runnable() { public void run() { Promemoria.schedule(CalendarsActivity.this); render(); } });
            }
        });
        list.addView(r, U.full());
        list.addView(U.divider(this));
    }

    /** Una riga a scelta singola; id -2 = il calendario di −minus, creato se manca. */
    private void defaultRow(final String name, String sub, boolean on, final long id) {
        LinearLayout r = U.row(this);
        r.setMinimumHeight(U.dp(this, 56));
        PressB.row(r);
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, name, 15, U.INK, false));
        tx.addView(U.text(this, sub, 13, U.MUTED, false));
        r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView dot = U.text(this, on ? "●" : "○", 18, U.INK, false);
        r.addView(dot);
        r.setContentDescription(name + (on ? ", scelto" : ""));
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Changes.track(CalendarsActivity.this, "Nuovi impegni in " + name, new String[]{"last_cal", "last_cal_name"}, new Runnable() { public void run() {
                    long k = id == -2 ? U.minusCalendar(CalendarsActivity.this, true) : id;
                    if (k >= 0) U.setDefaultCalendar(CalendarsActivity.this, k, id == -2 ? U.NAME : name);
                } }, new Runnable() { public void run() { render(); } });
            }
        });
        list.addView(r, U.full());
        list.addView(U.divider(this));
    }
}
