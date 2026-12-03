package it.essenziale.launcher;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.view.ViewGroup;
import android.widget.LinearLayout;

/**
 * 0.29: i componenti del design system «−minus» (nativo raffinato) costruiti in Java, senza librerie.
 * Ogni misura viene da {@link Tokens}: niente numeri a mano. Le schede dei componenti sono nel design system.
 */
final class M {
    private M() {}

    /** Un dp dai token. */
    static int dp(Context c, int tokenDp) { return U.dp(c, tokenDp); }

    /**
     * La ✕ dei campi di ricerca (correzione 0.29): compare solo con del testo, area di tocco 48 dp, svuota il campo e
     * lascia la tastiera aperta. TalkBack: «Cancella la ricerca».
     */
    static ImageView clearButton(final Activity a, final EditText field) {
        ImageView x = Ic.view(a, "ic_chiudi", U.INK, 20);
        if (x == null) x = new ImageView(a);
        int pad = U.dp(a, (Tokens.TOUCH_MIN - 20) / 2f);
        x.setPadding(pad, pad, pad, pad);
        x.setScaleType(ImageView.ScaleType.FIT_CENTER);
        x.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        x.setContentDescription("Cancella la ricerca");
        x.setClickable(true);
        x.setFocusable(true);
        Press.icon(x, null);
        x.setVisibility(field.getText().length() > 0 ? View.VISIBLE : View.GONE);
        final ImageView fx = x;
        x.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                field.setText("");
                field.requestFocus();
                InputMethodManager im = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (im != null) im.showSoftInput(field, 0);
            }
        });
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable e) { fx.setVisibility(e.length() > 0 ? View.VISIBLE : View.GONE); }
        });
        return x;
    }

    /** Parametri per la ✕ in una riga: un quadrato da 48 dp. */
    static LinearLayout.LayoutParams touchSquare(Context c) {
        return new LinearLayout.LayoutParams(U.dp(c, Tokens.TOUCH_MIN), U.dp(c, Tokens.TOUCH_MIN));
    }

    /**
     * La ResumeCard (design system): in cima alla home, riporta a qualcosa lasciato a metà. Superficie surface-2, raggio
     * radius-lg, etichetta, una frase, la barra di avanzamento facoltativa, un pulsante primario piccolo e un pulsante
     * testo. Niente ✕: la seconda azione ha sempre un nome. I pezzi si trovano per tag: over, text, prog, go, later.
     */
    static LinearLayout resumeCard(Activity a) {
        LinearLayout c = U.col(a);
        c.setPadding(U.dp(a, Tokens.SPACE_4), U.dp(a, Tokens.SPACE_4), U.dp(a, Tokens.SPACE_4), U.dp(a, Tokens.SPACE_2));
        c.setBackground(U.box(a, U.CHIP, 0, Tokens.RADIUS_LG));
        android.widget.TextView over = U.label(a, "");
        over.setPadding(0, 0, 0, U.dp(a, 4));
        over.setTag("over");
        c.addView(over);
        android.widget.TextView text = U.text(a, "", Tokens.BODY_SP, U.INK, false);
        text.setTag("text");
        c.addView(text);
        android.widget.FrameLayout track = new android.widget.FrameLayout(a);
        track.setTag("prog");
        track.setBackground(U.box(a, U.SURFACE, 0, 2));
        View fill = new View(a);
        fill.setBackground(U.box(a, U.INK, 0, 2));
        track.addView(fill, new android.widget.FrameLayout.LayoutParams(0, U.dp(a, 4)));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, U.dp(a, 4));
        tl.topMargin = U.dp(a, Tokens.SPACE_3);
        c.addView(track, tl);
        LinearLayout row = U.row(a);
        android.widget.TextView go = U.text(a, "", 14, U.BG, true);
        go.setTag("go");
        go.setGravity(android.view.Gravity.CENTER);
        go.setMinHeight(U.dp(a, 40));
        go.setPadding(U.dp(a, Tokens.SPACE_4), 0, U.dp(a, Tokens.SPACE_4), 0);
        Press.primary(go, U.INK, 20);
        LinearLayout.LayoutParams gl = U.wrap();
        gl.topMargin = U.dp(a, Tokens.SPACE_3);
        gl.bottomMargin = U.dp(a, 4);
        row.addView(go, gl);
        android.widget.TextView later = U.text(a, "", 14, U.INK, true);
        later.setTag("later");
        later.setGravity(android.view.Gravity.CENTER);
        later.setMinHeight(U.dp(a, Tokens.TOUCH_MIN));
        later.setPadding(U.dp(a, Tokens.SPACE_4), 0, U.dp(a, Tokens.SPACE_4), 0);
        PressB.link(later);
        LinearLayout.LayoutParams ll = U.wrap();
        ll.topMargin = U.dp(a, Tokens.SPACE_2);
        row.addView(later, ll);
        c.addView(row);
        return c;
    }

    /** Riempie la ResumeCard; {@code progress} tra 0 e 1, o negativo per nasconderla. */
    static void fillResume(LinearLayout card, String over, CharSequence text, float progress, String go, String later) {
        ((android.widget.TextView) card.findViewWithTag("over")).setText(over.toUpperCase(java.util.Locale.ITALY));
        ((android.widget.TextView) card.findViewWithTag("text")).setText(text);
        final android.widget.FrameLayout track = (android.widget.FrameLayout) card.findViewWithTag("prog");
        track.setVisibility(progress < 0 ? View.GONE : View.VISIBLE);
        if (progress >= 0) {
            final float f = Math.min(1f, progress);
            track.post(new Runnable() {
                public void run() {
                    View fill = track.getChildAt(0);
                    fill.getLayoutParams().width = Math.round(track.getWidth() * f);
                    fill.requestLayout();
                }
            });
        }
        ((android.widget.TextView) card.findViewWithTag("go")).setText(go);
        android.widget.TextView l = (android.widget.TextView) card.findViewWithTag("later");
        l.setText(later);
        l.setVisibility(later == null ? View.GONE : View.VISIBLE);
        card.setContentDescription(over + ". " + text);
    }

    /** Il divisore tra due righe di un gruppo: si riconosce dal tag, così {@link #groupRows} sa dove stanno le righe. */
    static View rowDivider(Context c) {
        View d = U.divider(c);
        d.setTag("m-div");
        return d;
    }

    /**
     * 0.29: le righe di una pagina (ognuna seguita da {@link #rowDivider}) diventano gruppi su surface-1 con raggio
     * radius-lg, padding 16 e divisori rientrati, come nelle impostazioni di Android. Il resto resta com'è.
     */
    static void groupRows(Context c, LinearLayout body) {
        int n = body.getChildCount();
        java.util.List<View> kids = new java.util.ArrayList<View>();
        for (int i = 0; i < n; i++) kids.add(body.getChildAt(i));
        java.util.List<View> out = new java.util.ArrayList<View>();
        int i = 0;
        while (i < kids.size()) {
            if (i + 1 < kids.size() && "m-div".equals(kids.get(i + 1).getTag()) && !"m-div".equals(kids.get(i).getTag())) {
                LinearLayout g = U.col(c);
                g.setBackground(U.box(c, U.SURFACE, 0, Tokens.RADIUS_LG));
                g.setPadding(U.dp(c, Tokens.SPACE_4), U.dp(c, 4), U.dp(c, Tokens.SPACE_4), U.dp(c, 4));
                boolean first = true;
                while (i + 1 < kids.size() && "m-div".equals(kids.get(i + 1).getTag()) && !"m-div".equals(kids.get(i).getTag())) {
                    if (!first) g.addView(U.divider(c), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, U.dp(c, 1))));
                    View row = kids.get(i);
                    body.removeView(row);
                    g.addView(row, U.full());
                    first = false;
                    i += 2;
                }
                LinearLayout.LayoutParams lp = U.full();
                lp.leftMargin = -U.dp(c, 4);
                lp.rightMargin = -U.dp(c, 4);
                lp.topMargin = U.dp(c, Tokens.SPACE_2);
                lp.bottomMargin = U.dp(c, Tokens.SPACE_2);
                g.setLayoutParams(lp);
                out.add(g);
            } else {
                out.add(kids.get(i));
                i++;
            }
        }
        body.removeAllViews();
        for (View v : out) {
            if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v);
            if ("m-div".equals(v.getTag())) continue; // un divisore senza riga
            body.addView(v);
        }
    }

    /** Chip (design system): alto 36, raggio pieno; tonale (surface-2) o contornato. */
    static android.widget.TextView chip(Context c, CharSequence text, boolean tonal) {
        android.widget.TextView t = U.text(c, "", 14, U.INK, false);
        t.setText(text);
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        t.setMinHeight(U.dp(c, 36));
        t.setPadding(U.dp(c, 14), 0, U.dp(c, 14), 0);
        t.setBackground(U.box(c, tonal ? U.CHIP : U.BG, tonal ? 0 : U.BORDER, 18));
        return t;
    }

    /** Una riga di chip che va a capo (spazio 8 dp tra chip e tra righe). */
    static ViewGroup flow(Context c) { return new Flow(c, U.dp(c, Tokens.SPACE_2)); }

    static final class Flow extends ViewGroup {
        private final int gap;
        Flow(Context c, int gap) { super(c); this.gap = gap; }

        @Override
        protected void onMeasure(int ws, int hs) {
            int max = MeasureSpec.getSize(ws) - getPaddingLeft() - getPaddingRight();
            int x = 0, y = 0, line = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (v.getVisibility() == GONE) continue;
                v.measure(MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                if (x > 0 && x + v.getMeasuredWidth() > max) { x = 0; y += line + gap; line = 0; }
                x += v.getMeasuredWidth() + gap;
                line = Math.max(line, v.getMeasuredHeight());
            }
            setMeasuredDimension(MeasureSpec.getSize(ws), y + line + getPaddingTop() + getPaddingBottom());
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int max = r - l - getPaddingLeft() - getPaddingRight();
            int x = 0, y = 0, line = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (v.getVisibility() == GONE) continue;
                if (x > 0 && x + v.getMeasuredWidth() > max) { x = 0; y += line + gap; line = 0; }
                v.layout(getPaddingLeft() + x, getPaddingTop() + y, getPaddingLeft() + x + v.getMeasuredWidth(), getPaddingTop() + y + v.getMeasuredHeight());
                x += v.getMeasuredWidth() + gap;
                line = Math.max(line, v.getMeasuredHeight());
            }
        }
    }

    /** 0.30: il fondo tonale (surface-2) dei pulsanti, chip scelti e barre di ricerca; premuto, il 12% verso l'inchiostro. */
    static Press.Fade tonal(View v, float radiusDp) { return Press.box(v, U.CHIP, 0, radiusDp, Press.premuto(U.CHIP, U.INK)); }

    /** Chip o scheda scelta (design system): tonale, testo ink in grassetto. Imposta anche il testo, così resta leggibile. */
    static void chipOn(View v, float radiusDp) {
        tonal(v, radiusDp);
        if (v instanceof android.widget.TextView) {
            ((android.widget.TextView) v).setTextColor(U.INK);
            ((android.widget.TextView) v).setTypeface(U.SANS_B);
        }
    }

    /**
     * 0.30 IconButton (design system): 48×48, icona 24 a tratto, sempre con l'etichetta per TalkBack.
     * Semplice (fondo trasparente) o tonale (surface-2). Premuto: un cerchio d'inchiostro dentro i 48 dp.
     */
    static ImageView iconButton(Context c, String icon, String label, boolean tonal) {
        ImageView v = Ic.view(c, icon, U.INK, 24);
        if (v == null) v = new ImageView(c);
        int p = U.dp(c, (Tokens.TOUCH_MIN - 24) / 2f);
        v.setPadding(p, p, p, p);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        v.setContentDescription(label);
        v.setClickable(true);
        v.setFocusable(true);
        if (tonal) tonal(v, 24); else Press.icon(v, null);
        return v;
    }

    static LinearLayout.LayoutParams square48(Context c) { return new LinearLayout.LayoutParams(U.dp(c, Tokens.TOUCH_MIN), U.dp(c, Tokens.TOUCH_MIN)); }

    /** Toglie la freccia a carattere in coda («Riprova ›» → «Riprova»): nel design system la freccia non si scrive. */
    static String noArrow(CharSequence s) {
        String t = s == null ? "" : s.toString();
        return t.replaceAll("\\s*›\\s*$", "");
    }

    /**
     * 0.30 Pulsante testo (design system): le azioni leggere e i vecchi link «… ›». Etichetta 16 grassetto in ink,
     * alto 48, padding 12, senza sottolineatura né freccia; premuto, lo strato d'inchiostro al 10% con raggio pieno.
     */
    static android.widget.TextView textButton(android.widget.TextView t) {
        t.setText(noArrow(t.getText()));
        t.setPaintFlags(t.getPaintFlags() & ~android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, Tokens.LABEL_SP * U.textScale);
        t.setTypeface(U.SANS_B);
        t.setTextColor(U.INK);
        t.setMinHeight(U.dp(t.getContext(), Tokens.TOUCH_MIN));
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        t.setPadding(U.dp(t.getContext(), 12), 0, U.dp(t.getContext(), 12), 0);
        Press.box(t, 0, 0, 24, Press.strato());
        return t;
    }

    static android.widget.TextView textButton(Context c, CharSequence label) { return textButton(U.text(c, label.toString(), 16, U.INK, true)); }

    /** Freccia di coda delle righe che aprono una pagina: icona 24 in ink-muted, non letta da TalkBack. */
    static ImageView chevron(Context c) {
        ImageView v = Ic.view(c, "ic_avanti", U.MUTED, 24);
        if (v == null) v = new ImageView(c);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    /**
     * 0.30: una riga che apre una pagina («Tutte le app», «Anteprima della pausa»): il testo senza «›» e, in coda,
     * la freccia vera in ink-muted. Il premuto resta quello della riga.
     */
    static android.widget.TextView rowLink(android.widget.TextView t) {
        t.setText(noArrow(t.getText()));
        t.setPaintFlags(t.getPaintFlags() & ~android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        android.graphics.drawable.Drawable d = Ic.drawable(t.getContext(), "ic_avanti", U.MUTED, 24);
        t.setCompoundDrawables(null, null, d, null);
        t.setCompoundDrawablePadding(U.dp(t.getContext(), 8));
        return t;
    }
}
