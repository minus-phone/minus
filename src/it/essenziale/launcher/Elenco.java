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
    private final boolean reorder;               // 0.28.1 (Evolutiva 028): maniglia ≡ sulle scelte, per riordinarle
    private String lastDesc = "";                // l'ultima modifica, a parole (per «Modifiche recenti»)
    private LinearLayout chosenBox;              // i blocchi delle scelte spostabili (solo quelli)
    final LinearLayout root;
    private final LinearLayout field, list;
    private final EditText q;
    private final ImageView mag;

    Elenco(Activity a, List<U.AppInfo> all, Set<String> initial, boolean female, int max, String emptyText, Sub sub, Listener listener) {
        this(a, all, initial, female, max, emptyText, sub, listener, false);
    }

    Elenco(Activity a, List<U.AppInfo> all, Set<String> initial, boolean female, int max, String emptyText, Sub sub, Listener listener, boolean reorder) {
        this.reorder = reorder;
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
        field.addView(M.clearButton(a, q), M.touchSquare(a)); // 0.29: la ✕ quando c'è del testo
        LinearLayout.LayoutParams flp = U.full();
        flp.topMargin = U.dp(a, 4);
        root.addView(field, flp);
        list = U.col(a);
        root.addView(list, U.full());
        refresh();
    }

    LinkedHashSet<String> chosen() { return new LinkedHashSet<String>(chosen); }

    /** L'ultima modifica a parole: «Telegram aggiunta», «Maps tolta», «Claude spostata». */
    String lastDesc() { return lastDesc; }

    int size() { return chosen.size(); }

    void clearQuery() { q.setText(""); }

    /** 0.29: intestazione delle scelte al posto di «Scelte · n» (es. «Proposte (7)»); null = quella di sempre. */
    String chosenLabel;
    /** 0.29: una riga sotto il nome (es. il segnale d'uso più forte), per pacchetto. */
    java.util.Map<String, String> reasons;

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
        heading(chosenLabel != null ? chosenLabel : Preferiti.count(female, on.size(), max));
        if (full() && !reorder) hintFull();
        if (on.isEmpty() && emptyText != null) hint(emptyText);
        if (reorder && !on.isEmpty()) {
            chosenBox = U.col(a);
            list.addView(chosenBox, U.full());
            for (int k = 0; k < on.size(); k++) row(on.get(k), k, on.size());
        } else {
            chosenBox = null;
            for (U.AppInfo x : on) row(x);
        }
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

    private void row(final U.AppInfo it) { row(it, -1, 0); }

    /** {@code pos} ≥ 0: una scelta spostabile (maniglia ≡, azioni «Sposta su» e «Sposta giù»), in posizione pos di n. */
    private void row(final U.AppInfo it, final int pos, final int n) {
        final boolean now = chosen.contains(it.pkg);
        final boolean disabled = !now && full();
        LinearLayout r = U.row(a);
        r.setMinimumHeight(U.dp(a, 56));
        final PressB.Face face = disabled ? null : PressB.row(r);
        final View handle = pos >= 0 ? Riordina.handle(a) : null;
        if (handle != null) r.addView(handle, new LinearLayout.LayoutParams(U.dp(a, 36), ViewGroup.LayoutParams.MATCH_PARENT));
        r.addView(AppIcons.view(a, it.pkg, 28), AppIcons.lp(a, 28));
        LinearLayout tx = U.col(a);
        tx.setPadding(U.dp(a, 12), U.dp(a, 6), U.dp(a, 8), U.dp(a, 6));
        TextView t = U.text(a, it.label, 15, disabled ? U.MUTED : U.INK, false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tx.addView(t);
        String why = now && reasons != null ? reasons.get(it.pkg) : null;
        if (why != null) tx.addView(U.text(a, why, 13, U.MUTED, false)); // 0.29: il segnale d'uso più forte
        String s = now && sub != null ? sub.text(it.pkg) : null;
        if (s != null && s.length() > 0) {
            // 0.29 (design system): il livello è un chip tonale che si tocca
            TextView st = U.text(a, s + "  ▾", 13, U.INK, false);
            st.setGravity(android.view.Gravity.CENTER_VERTICAL);
            st.setPadding(U.dp(a, 12), 0, U.dp(a, 12), 0);
            st.setMinHeight(U.dp(a, 32));
            PressB.pill(st, U.CHIP, 0, 16);
            LinearLayout.LayoutParams slp = U.wrap();
            slp.topMargin = U.dp(a, 6);
            st.setLayoutParams(slp);
            st.setContentDescription(it.label + ": " + s + ". Tocca per cambiare");
            PressB.link(st);
            st.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { sub.tap(it.pkg, it.label, new Runnable() { public void run() { refresh(); if (listener != null) listener.changed(); } }); }
            });
            tx.addView(st);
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
                        lastDesc = it.label + (now ? (female ? " tolta" : " tolto") : (female ? " aggiunta" : " aggiunto"));
                        refresh();
                        if (listener != null) listener.changed();
                    }
                });
            }
        });
        if (pos >= 0 && chosenBox != null) {
            final LinearLayout box = Riordina.block(a, r);
            chosenBox.addView(box, U.full());
            Riordina.enable(chosenBox, box, r, handle, it.label, new Riordina.Moved() {
                public void moved(int from, int to) { moveChosen(from, to); }
            });
            return;
        }
        list.addView(r, U.full());
        list.addView(U.divider(a));
    }

    /** La scelta in posizione {@code from} passa in {@code to}: si ridisegna, TalkBack legge la nuova posizione, chi ascolta salva. */
    private void moveChosen(int from, int to) {
        List<String> order = Preferiti.move(new ArrayList<String>(chosen), from, to);
        if (order.equals(new ArrayList<String>(chosen))) return;
        String pkg = order.get(to);
        chosen.clear();
        chosen.addAll(order);
        lastDesc = U.appLabel(a, pkg) + (female ? " spostata" : " spostato");
        refresh();
        if (chosenBox != null) Riordina.announce(chosenBox, to, Preferiti.position(U.appLabel(a, pkg), to, order.size()));
        if (listener != null) listener.changed();
    }
}
