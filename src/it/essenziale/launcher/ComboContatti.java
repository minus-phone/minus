package it.essenziale.launcher;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.MetricAffectingSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 0.28 (Evolutiva 025): i Contatti del primo avvio come COMBOBOX (la rubrica è lunga). Un campo «Aggiungi un contatto»;
 * mentre scrivi, sotto, un riquadro di proposte con le lettere trovate in grassetto e, in fondo, «Aggiungi un numero a
 * mano». Il tocco su una proposta aggiunge il contatto e svuota il campo. Sotto il campo, solo gli scelti («SCELTI · n»),
 * ciascuno con ✕ per toglierlo. Rubrica non collegata, negata «per sempre», senza stelle o vuota: le varianti V4.
 * Salva come le Impostazioni (lo stesso Scegli.peopleSet): la stella in rubrica la mette l'activity all'uscita.
 *
 * 0.28.1 (Evolutiva 028): «Contatti e gruppi». Le proposte includono anche i gruppi già visti nelle notifiche (quadrato grigio,
 * «Gruppo» a destra) e gli scelti si riordinano (maniglia ≡ con trascinamento; «Sposta su» e «Sposta giù» per TalkBack).
 * L'ordine si salva ad ogni cambiamento ed è quello della ricerca (SearchActivity.fixedPeople).
 */
final class ComboContatti {

    /** Chi ospita: il permesso Contatti (si chiede o, se Android non lo chiede più, si apre Info app). */
    interface Host {
        void grant();           // «Collega la rubrica ›» / «Apri le impostazioni ›»
        boolean permanent();    // Android non chiede più
    }

    /** Un testo in grassetto (Atkinson Bold) dentro un nome: le lettere trovate. */
    private static final class BoldSpan extends MetricAffectingSpan {
        @Override public void updateMeasureState(android.text.TextPaint p) { p.setTypeface(U.SANS_B); }
        @Override public void updateDrawState(android.text.TextPaint p) { p.setTypeface(U.SANS_B); }
    }

    private final Activity a;
    private final Host host;
    final LinearLayout root;
    private List<Scegli.Item> all = new ArrayList<Scegli.Item>();
    private final Map<String, Scegli.Item> byKey = new HashMap<String, Scegli.Item>();   // chiave = Preferiti.key (persona o gruppo)
    private final List<String> chosen = new ArrayList<String>();                         // nell'ordine della ricerca
    private LinearLayout chosenBox;      // i blocchi degli scelti (solo quelli): l'indice è la posizione
    private int rubrica;                 // contatti veri in rubrica (senza i numeri messi a mano)
    private int groups;                  // gruppi già visti nelle notifiche
    private EditText field;
    private String query = "";

    ComboContatti(Activity a, Host host) {
        this.a = a;
        this.host = host;
        root = U.col(a);
        reload();
    }

    /** Le persone che hanno già la stella in rubrica passano subito tra gli scelti (una volta, nel primo avvio). Quante ne ha messe. */
    static int adoptStars(Activity a) {
        if (!Onboarding.hasContacts(a)) return 0;
        Set<String> on = Scegli.peopleOn(a);
        int n = 0;
        for (Scegli.Item i : Scegli.peopleAll(a)) if (i.starred && !on.contains(i.key)) { Scegli.peopleSet(a, i, true); n++; }
        return n;
    }

    private static String ck(Scegli.Item i) { return Preferiti.key(i.group, i.label); }

    private static final String[] KEYS = {U.K_CONTACTS, U.K_GROUPS, SearchActivity.K_ORDER};

    /** Rilegge rubrica, gruppi e scelte (dopo il permesso) e ridisegna. Gli scelti sono nell'ordine in cui compaiono in ricerca. */
    void reload() {
        all = new ArrayList<Scegli.Item>(Scegli.peopleAll(a));
        byKey.clear();
        rubrica = 0;
        for (Scegli.Item i : all) { byKey.put(ck(i), i); if (i.id >= 0) rubrica++; }
        List<Scegli.Item> gr = Scegli.groupsAll(a);
        groups = gr.size();
        for (Scegli.Item i : gr) { all.add(i); byKey.put(ck(i), i); }
        chosen.clear();
        for (String[] f : SearchActivity.fixedPeople(a)) {
            boolean g = "g".equals(f[2]);
            String k = Preferiti.key(g, f[0]);
            if (byKey.get(k) == null) { // un preferito che la rubrica non ha (numero a mano): si mostra lo stesso, come in ricerca
                Scegli.Item it = new Scegli.Item();
                it.label = f[0]; it.key = Scegli.low(f[0]); it.group = g;
                byKey.put(k, it);
            }
            if (!chosen.contains(k)) chosen.add(k);
        }
        draw();
    }

    /** L'ordine mostrato è quello salvato (lo legge la ricerca). */
    private void saveOrder() {
        List<String> names = new ArrayList<String>();
        for (String k : chosen) { Scegli.Item it = byKey.get(k); if (it != null) names.add(it.label); }
        SearchActivity.saveOrder(a, names);
    }

    int count() { return chosen.size(); }

    private boolean linked() { return Onboarding.hasContacts(a); }

    private void draw() {
        root.removeAllViews();
        field = null;
        if (!linked()) permBox();
        boolean withField = (linked() && rubrica > 0) || groups > 0;
        if (withField) {
            root.addView(fieldRow(), U.full());
            if (query.trim().length() > 0) root.addView(suggestions(), U.full());
        }
        TextView h = U.label(a, "Preferiti · " + chosen.size());
        h.setPadding(0, U.dp(a, 16), 0, U.dp(a, 4));
        U.heading(h);
        root.addView(h);
        chosenBox = U.col(a);
        root.addView(chosenBox, U.full());
        for (String k : new ArrayList<String>(chosen)) {
            Scegli.Item it = byKey.get(k);
            if (it != null) chosenRow(it, chosenBox);
        }
        if (chosen.isEmpty()) {
            if (linked() && rubrica == 0 && groups == 0) hint("La rubrica è vuota.");
            else if (linked() || groups > 0) hint("Nessun preferito. Scrivi un nome qui sopra.");
        }
        if (!withField) root.addView(addRow(), U.full()); // senza campo: «Aggiungi un numero a mano» sta sotto gli scelti
    }

    private void hint(String t) {
        TextView v = U.text(a, t, 14, U.MUTED, false);
        v.setPadding(0, U.dp(a, 8), 0, U.dp(a, 12));
        root.addView(v);
    }

    // ---------- Rubrica non collegata ----------

    private void permBox() {
        LinearLayout c = U.col(a);
        c.setPadding(U.dp(a, 16), U.dp(a, 14), U.dp(a, 16), U.dp(a, 8));
        c.setBackground(U.box(a, U.BG, U.INK, 16));
        c.addView(U.text(a, "La rubrica non è collegata", 15, U.INK, true));
        boolean forever = host.permanent();
        TextView d = U.text(a, forever ? "Android non lo chiede più: si attiva dalle impostazioni di " + U.NAME + "." : "Senza rubrica non posso proporti nessuno.", 13, U.MUTED, false);
        d.setPadding(0, U.dp(a, 4), 0, U.dp(a, 2));
        c.addView(d);
        TextView grant = U.text(a, forever ? "Apri le impostazioni ›" : "Collega la rubrica ›", 15, U.INK, false);
        grant.setPaintFlags(grant.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        grant.setMinHeight(U.dp(a, 48));
        grant.setGravity(Gravity.CENTER_VERTICAL);
        M.textButton(grant);
        grant.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { host.grant(); } });
        c.addView(grant, U.wrap());
        root.addView(c, U.full());
    }

    // ---------- Il campo ----------

    private View fieldRow() {
        final LinearLayout box = U.row(a);
        box.setPadding(U.dp(a, 16), 0, U.dp(a, 6), 0);
        ImageView mag = Ic.view(a, "ic_cerca", U.MUTED, 20);
        if (mag != null) box.addView(mag, new LinearLayout.LayoutParams(U.dp(a, 20), U.dp(a, 20)));
        field = new EditText(a);
        field.setHint("Aggiungi un contatto o un gruppo");
        field.setHintTextColor(U.HINT);
        field.setTextColor(U.INK);
        field.setTextSize(15 * U.textScale);
        field.setTypeface(U.SANS);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        field.setBackground(null);
        field.setMinHeight(U.dp(a, 48));
        field.setPadding(U.dp(a, 12), U.dp(a, 10), 0, U.dp(a, 10));
        field.setContentDescription("Aggiungi un contatto o un gruppo");
        field.setText(query);
        field.setSelection(query.length());
        box.setBackground(U.box(a, U.SURFACE, query.length() > 0 ? U.INK : U.BORDER, 24));
        final ImageView clear = Ic.view(a, "ic_chiudi", U.INK, 20);
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable e) {
                String now = e.toString();
                if (now.equals(query)) return;
                boolean wasEmpty = query.trim().length() == 0;
                query = now;
                if (clear != null) clear.setVisibility(now.length() > 0 ? View.VISIBLE : View.GONE);
                box.setBackground(U.box(a, U.SURFACE, now.length() > 0 ? U.INK : U.BORDER, 24));
                refreshSuggestions();
                if (wasEmpty && now.trim().length() > 0) scrollToField();
            }
        });
        field.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int id, android.view.KeyEvent ev) { hideKeyboard(); return true; }
        });
        box.addView(field, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (clear != null) {
            clear.setVisibility(query.length() > 0 ? View.VISIBLE : View.GONE);
            clear.setContentDescription("Svuota il campo");
            clear.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            clear.setPadding(U.dp(a, 12), U.dp(a, 12), U.dp(a, 12), U.dp(a, 12));
            PressB.icon(clear);
            clear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { clearField(); } });
            box.addView(clear, new LinearLayout.LayoutParams(U.dp(a, 44), U.dp(a, 44)));
        }
        return box;
    }

    private void scrollToField() {
        if (field == null) return;
        field.postDelayed(new Runnable() {
            public void run() {
                View p = field == null ? null : (View) field.getParent();
                if (p == null) return;
                android.view.ViewParent sv = p.getParent();
                while (sv != null && !(sv instanceof android.widget.ScrollView)) sv = sv.getParent();
                if (sv == null) return;
                int[] xy = new int[2], sxy = new int[2];
                p.getLocationInWindow(xy);
                ((View) sv).getLocationInWindow(sxy);
                ((android.widget.ScrollView) sv).smoothScrollBy(0, xy[1] - sxy[1] - U.dp(a, 16));
            }
        }, 250);
    }

    private void hideKeyboard() {
        if (field == null) return;
        InputMethodManager im = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(field.getWindowToken(), 0);
    }

    private void clearField() {
        query = "";
        if (field != null) field.setText("");
        draw();
        hideKeyboard();
    }

    // ---------- Proposte ----------

    private LinearLayout sugg;

    /** Ridisegna solo il riquadro delle proposte: il campo resta com'è, con la tastiera aperta. */
    private void refreshSuggestions() {
        if (sugg != null && sugg.getParent() == root) root.removeView(sugg);
        sugg = null;
        if (query.trim().length() == 0) return;
        int at = 0;
        for (int i = 0; i < root.getChildCount(); i++) if (root.getChildAt(i) == (field == null ? null : field.getParent())) at = i + 1;
        View s = suggestions();
        root.addView(s, at, U.full());
    }

    private View suggestions() {
        sugg = U.col(a);
        sugg.setBackground(U.box(a, U.SURFACE, U.BORDER, 14));
        sugg.setPadding(U.dp(a, 4), U.dp(a, 4), U.dp(a, 4), U.dp(a, 4));
        final String q = query.trim();
        List<Scegli.Item> hits = matches(q);
        for (final Scegli.Item it : hits) {
            LinearLayout r = U.row(a);
            r.setMinimumHeight(U.dp(a, 52));
            r.setPadding(U.dp(a, 10), 0, U.dp(a, 10), 0);
            PressB.row(r);
            View badge = it.group ? U.groupBadge(a, 36) : U.initial(a, it.label, false, 36); // i gruppi: quadrato grigio
            r.addView(badge, new LinearLayout.LayoutParams(U.dp(a, 36), U.dp(a, 36)));
            TextView t = U.text(a, "", 15, U.INK, false);
            SpannableString sp = new SpannableString(it.label);
            int[] m = Flusso.matchRange(it.label, q);
            if (m != null) sp.setSpan(new BoldSpan(), m[0], m[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            t.setText(sp);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(U.dp(a, 12), 0, 0, 0);
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (it.group) r.addView(U.text(a, "Gruppo", 13, U.MUTED, false), U.wrap());
            r.setContentDescription(it.label + (it.group ? ", gruppo" : "") + ", aggiungi");
            r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { add(it); } });
            sugg.addView(r, U.full());
            sugg.addView(U.divider(a));
        }
        if (hits.isEmpty()) {
            TextView none = U.text(a, "Nessun contatto o gruppo con questo nome", 14, U.MUTED, false);
            none.setMinHeight(U.dp(a, 48));
            none.setGravity(Gravity.CENTER_VERTICAL);
            none.setPadding(U.dp(a, 10), 0, U.dp(a, 10), 0);
            sugg.addView(none, U.full());
            sugg.addView(U.divider(a));
        }
        sugg.addView(addRow(), U.full());
        return sugg;
    }

    /** Le persone e i gruppi che corrispondono a ciò che si scrive, non ancora scelti: al massimo 5, prima chi inizia così. */
    private List<Scegli.Item> matches(final String q) {
        List<Preferiti.Cand> pool = new ArrayList<Preferiti.Cand>();
        for (Scegli.Item i : all) pool.add(new Preferiti.Cand(ck(i), i.label, i.group));
        List<Scegli.Item> out = new ArrayList<Scegli.Item>();
        for (Preferiti.Cand c : Preferiti.suggest(pool, new java.util.HashSet<String>(chosen), q, 5)) out.add(byKey.get(c.key));
        return out;
    }

    private void set(Scegli.Item it, boolean on) {
        if (it.group) Scegli.groupsSet(a, it, on); else Scegli.peopleSet(a, it, on);
    }

    private void add(Scegli.Item it) {
        Changes.record(a, "Preferiti: aggiunto " + it.label, KEYS);
        set(it, true);
        String k = ck(it);
        if (!chosen.contains(k)) chosen.add(k);
        saveOrder();
        query = "";
        draw();
        hideKeyboard();
    }

    private void remove(Scegli.Item it) {
        Changes.record(a, "Preferiti: tolto " + it.label, KEYS);
        set(it, false);
        chosen.remove(ck(it));
        saveOrder();
        draw();
    }

    /** La riga in posizione {@code from} passa in {@code to}: si salva, si ridisegna, TalkBack legge la nuova posizione. */
    private void move(int from, int to) {
        List<String> order = Preferiti.move(chosen, from, to);
        if (order.equals(chosen)) return;
        Scegli.Item it = byKey.get(order.get(to));
        Changes.record(a, "Preferiti: spostato " + (it == null ? "" : it.label), KEYS);
        chosen.clear();
        chosen.addAll(order);
        saveOrder();
        draw();
        if (chosenBox != null && it != null) Riordina.announce(chosenBox, to, Preferiti.position(it.label, to, order.size()));
    }

    // ---------- Righe ----------

    private void chosenRow(final Scegli.Item it, final LinearLayout into) {
        LinearLayout r = U.row(a);
        r.setMinimumHeight(U.dp(a, 56));
        View handle = Riordina.handle(a);
        r.addView(handle, new LinearLayout.LayoutParams(U.dp(a, 36), ViewGroup.LayoutParams.MATCH_PARENT));
        View badge = it.group ? U.groupBadge(a, 36) : U.initial(a, it.label, false, 36);
        r.addView(badge, new LinearLayout.LayoutParams(U.dp(a, 36), U.dp(a, 36)));
        LinearLayout tx = U.col(a);
        tx.setPadding(U.dp(a, 12), U.dp(a, 4), U.dp(a, 8), U.dp(a, 4));
        TextView t = U.text(a, it.label, 15, U.INK, false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tx.addView(t);
        if (it.group) tx.addView(U.text(a, "Gruppo", 13, U.MUTED, false));
        r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView x = Ic.view(a, "ic_chiudi", U.INK, 20);
        if (x != null) {
            x.setContentDescription("Togli " + it.label);
            x.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            x.setPadding(U.dp(a, 12), U.dp(a, 12), U.dp(a, 12), U.dp(a, 12));
            PressB.icon(x);
            x.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { remove(it); } });
            r.addView(x, new LinearLayout.LayoutParams(U.dp(a, 48), U.dp(a, 48)));
        }
        r.setFocusable(true);
        r.setContentDescription(it.label + (it.group ? ", gruppo" : ""));
        LinearLayout box = Riordina.block(a, r);
        into.addView(box, U.full());
        Riordina.enable(into, box, r, handle, it.label, new Riordina.Moved() {
            public void moved(int from, int to) { move(from, to); }
        });
    }

    private View addRow() {
        LinearLayout r = U.row(a);
        r.setMinimumHeight(U.dp(a, 52));
        r.setPadding(U.dp(a, 10), 0, U.dp(a, 10), 0);
        PressB.row(r);
        ImageView plus = Ic.view(a, "ic_aggiungi", U.INK, 20);
        LinearLayout circle = U.row(a);
        circle.setGravity(Gravity.CENTER);
        circle.setBackground(U.box(a, 0, U.INK, 18));
        if (plus != null) circle.addView(plus, new LinearLayout.LayoutParams(U.dp(a, 18), U.dp(a, 18)));
        r.addView(circle, new LinearLayout.LayoutParams(U.dp(a, 36), U.dp(a, 36)));
        TextView t = U.text(a, "Aggiungi un numero a mano", 15, U.INK, false);
        t.setPadding(U.dp(a, 12), 0, 0, 0);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.setContentDescription("Aggiungi un numero a mano");
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { byHand(); } });
        return r;
    }

    /** «Aggiungi un numero»: nome e numero (D4_amano). */
    private void byHand() {
        LinearLayout c = U.col(a);
        c.setPadding(U.dp(a, 24), U.dp(a, 4), U.dp(a, 24), 0);
        c.addView(U.text(a, "Nome", 13, U.MUTED, false));
        final EditText name = new EditText(a);
        name.setHint("Studio dott. Rossi");
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.setContentDescription("Nome");
        String typed = query.trim();
        if (typed.length() > 0 && !Cerca.isPhoneQuery(typed)) name.setText(typed);
        c.addView(name, U.full());
        TextView nl = U.text(a, "Numero", 13, U.MUTED, false);
        nl.setPadding(0, U.dp(a, 12), 0, 0);
        c.addView(nl);
        final EditText num = new EditText(a);
        num.setHint("Esempio: 02 1234 5678");
        num.setSingleLine(true);
        num.setInputType(InputType.TYPE_CLASS_PHONE);
        num.setContentDescription("Numero");
        if (typed.length() > 0 && Cerca.isPhoneQuery(typed)) num.setText(typed);
        c.addView(num, U.full());
        U.show(U.dlg(a).setTitle("Aggiungi un numero").setView(c)
                .setPositiveButton("Aggiungi", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        String n = name.getText().toString().trim(), p = num.getText().toString().trim();
                        if (n.length() == 0) n = p;
                        if (n.length() == 0) { U.toast(a, "Scrivi un nome o un numero"); return; }
                        Scegli.Item it = new Scegli.Item();
                        it.label = n;
                        it.key = Scegli.low(n);
                        it.number = p;
                        Changes.record(a, "Preferiti: aggiunto " + n, KEYS);
                        Scegli.peopleSet(a, it, true);
                        byKey.put(ck(it), it);
                        all.add(it);
                        if (!chosen.contains(ck(it))) chosen.add(ck(it));
                        saveOrder();
                        query = "";
                        draw();
                        hideKeyboard();
                    }
                })
                .setNegativeButton("Annulla", null));
    }
}
