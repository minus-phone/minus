package it.essenziale.launcher;

import android.app.Activity;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 0.28 (Evolutiva 025): UN SOLO modo di scegliere le app nel primo avvio (A portata, Servizi, App che rapiscono):
 * «Cerca»; «SCELTI · n» con le proposte già spuntate; «TUTTI, dalla A alla Z» (il resto), con la casella a destra.
 * Mentre scrivi, «RISULTATI · n». Le scelte restano in memoria (si salvano con Avanti, «Salta» non salva niente) e
 * tornando indietro con ‹ restano dove sono. Sotto il nome si può mettere una riga che si tocca (il livello: «pausa»).
 */
final class Elenco {

    /** La riga sotto il nome (il livello di un'app scelta) e che cosa fa il tocco. */
    interface Sub {
        String text(String pkg);                 // null o vuoto: niente
        void tap(String pkg, String label, Runnable refresh);
    }

    interface Listener { void changed(); }

    private final Activity a;
    private final List<U.AppInfo> all;
    private final boolean female;
    private final int max;                       // 0 = senza limite
    private final LinkedHashSet<String> chosen;
    private final String emptyText;
    private final Sub sub;
    private final Listener listener;
    final LinearLayout root;
    private final LinearLayout field, list;
    private final EditText q;
    private final ImageView mag;

    Elenco(Activity a, List<U.AppInfo> all, Set<String> initial, boolean female, int max, String emptyText, Sub sub, Listener listener) {
        this.a = a;
        this.all = all;
        this.female = female;
        this.max = max;
        this.chosen = new LinkedHashSet<String>(initial);
        this.emptyText = emptyText;
        this.sub = sub;
        this.listener = listener;
        root = U.col(a);
        field = U.row(a);
        field.setPadding(U.dp(a, 16), 0, U.dp(a, 16), 0);
        mag = Ic.view(a, "ic_cerca", U.MUTED, 20);
        if (mag != null) field.addView(mag, new LinearLayout.LayoutParams(U.dp(a, 20), U.dp(a, 20)));
        q = new EditText(a);
        q.setHint("Cerca");
        q.setHintTextColor(U.HINT);
        q.setTextColor(U.INK);
        q.setTextSize(15 * U.textScale);
        q.setTypeface(U.SANS);
        q.setSingleLine(true);
        q.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        q.setBackground(null);
        q.setMinHeight(U.dp(a, 48));
        q.setPadding(U.dp(a, 12), U.dp(a, 10), 0, U.dp(a, 10));
        q.setContentDescription("Cerca");
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable e) { refresh(); }
        });
        field.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams flp = U.full();
        flp.topMargin = U.dp(a, 4);
        root.addView(field, flp);
        list = U.col(a);
        root.addView(list, U.full());
        refresh();
    }

    LinkedHashSet<String> chosen() { return new LinkedHashSet<String>(chosen); }

    int size() { return chosen.size(); }

    void clearQuery() { q.setText(""); }

    private boolean full() { return max > 0 && chosen.size() >= max; }

    void refresh() {
        String query = q.getText().toString().trim();
        field.setBackground(U.box(a, U.SURFACE, query.length() > 0 ? U.INK : U.BORDER, 24));
        list.removeAllViews();
        if (query.length() > 0) {
            final String qq = query;
            List<U.AppInfo> hits = new ArrayList<U.AppInfo>();
            for (U.AppInfo x : all) if (Cerca.score(x.label, qq) > 0) hits.add(x);
            Collections.sort(hits, new Comparator<U.AppInfo>() {
                public int compare(U.AppInfo x, U.AppInfo y) { return Cerca.score(y.label, qq) - Cerca.score(x.label, qq); }
            });
            heading("Risultati · " + hits.size());
            if (full()) hintFull();
            if (hits.isEmpty()) hint("Nessuna app con questo nome.");
            int n = 0;
            for (U.AppInfo x : hits) { if (n++ >= 60) break; row(x); }
            return;
        }
        List<U.AppInfo> on = new ArrayList<U.AppInfo>(), rest = new ArrayList<U.AppInfo>();
        for (String k : chosen) for (U.AppInfo x : all) if (x.pkg.equals(k)) { on.add(x); break; }
        for (U.AppInfo x : all) if (!chosen.contains(x.pkg)) rest.add(x);
        heading((female ? "Scelte" : "Scelti") + " · " + on.size());
        if (full()) hintFull();
        if (on.isEmpty() && emptyText != null) hint(emptyText);
        for (U.AppInfo x : on) row(x);
        if (!rest.isEmpty()) {
            heading(female ? "Tutte, dalla A alla Z" : "Tutti, dalla A alla Z");
            int n = 0;
            for (U.AppInfo x : rest) {
                if (n++ >= 300) { hint("Cerca per trovare le altre."); break; }
                row(x);
            }
        }
    }

    private void heading(String t) {
        TextView h = U.label(a, t);
        h.setPadding(0, U.dp(a, 16), 0, U.dp(a, 4));
        U.heading(h);
        list.addView(h);
    }

    private void hint(String t) {
        TextView h = U.text(a, t, 14, U.MUTED, false);
        h.setPadding(0, U.dp(a, 8), 0, U.dp(a, 12));
        list.addView(h);
    }

    private void hintFull() {
        TextView t = U.text(a, "Togline una per aggiungerne un'altra.", 13, U.INK, false);
        t.setPadding(0, U.dp(a, 2), 0, U.dp(a, 4));
        list.addView(t);
    }

    private void row(final U.AppInfo it) {
        final boolean now = chosen.contains(it.pkg);
        final boolean disabled = !now && full();
        LinearLayout r = U.row(a);
        r.setMinimumHeight(U.dp(a, 56));
        final PressB.Face face = disabled ? null : PressB.row(r);
        r.addView(AppIcons.view(a, it.pkg, 28), AppIcons.lp(a, 28));
        LinearLayout tx = U.col(a);
        tx.setPadding(U.dp(a, 12), U.dp(a, 6), U.dp(a, 8), U.dp(a, 6));
        TextView t = U.text(a, it.label, 15, disabled ? U.MUTED : U.INK, false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tx.addView(t);
        String s = now && sub != null ? sub.text(it.pkg) : null;
        if (s != null && s.length() > 0) {
            TextView st = U.text(a, s, 13, U.MUTED, false);
            st.setPaintFlags(st.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            st.setPadding(0, U.dp(a, 2), U.dp(a, 24), U.dp(a, 2));
            st.setMinHeight(U.dp(a, 28));
            st.setContentDescription(it.label + ": " + s + ". Tocca per cambiare");
            PressB.link(st);
            st.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { sub.tap(it.pkg, it.label, new Runnable() { public void run() { refresh(); if (listener != null) listener.changed(); } }); }
            });
            tx.addView(st, U.wrap());
        }
        r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TaskBox cb = disabled ? null : PressB.box(a, now);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(U.dp(a, 20), U.dp(a, 20));
        clp.leftMargin = U.dp(a, 8);
        if (disabled) r.addView(U.checkbox(a, now, U.MUTED), new LinearLayout.LayoutParams(U.dp(a, 22), U.dp(a, 22)));
        else { r.addView(cb, clp); PressB.boxHalo(face, cb); }
        r.setContentDescription(it.label + (s != null && s.length() > 0 ? ", " + s : "") + (now ? ", scelto" : disabled ? ", non disponibile: sono già " + max : ", non scelto"));
        if (!disabled) r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                PressB.checkThen(v, cb, !now, new Runnable() {
                    public void run() {
                        if (now) chosen.remove(it.pkg); else chosen.add(it.pkg);
                        refresh();
                        if (listener != null) listener.changed();
                    }
                });
            }
        });
        list.addView(r, U.full());
        list.addView(U.divider(a));
    }
}
