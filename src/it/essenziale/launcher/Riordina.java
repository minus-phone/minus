package it.essenziale.launcher;

import android.content.Context;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;

/**
 * 0.28.1 (Evolutiva 028): riordinare un elenco di righe. Maniglia ≡ a sinistra: si tiene premuto e si trascina, la riga si
 * solleva con un'ombra e le altre scalano. Per TalkBack, sulla riga ci sono le azioni «Sposta su» e «Sposta giù».
 * Il contenitore ha come figli SOLO le righe che si spostano (ognuna è un blocco: riga e filetto); la posizione di un blocco
 * è il suo indice. Non salva niente: dice da dove a dove si è spostata e chi chiama aggiorna i dati e ridisegna.
 */
final class Riordina {
    private Riordina() {}

    interface Moved { void moved(int from, int to); }

    private static final int ID_UP = 0x7f7e0001, ID_DOWN = 0x7f7e0002; // id di azioni proprie (il byte alto non è zero)

    /** Il blocco (riga + filetto) da mettere nel contenitore: la riga è il primo figlio. */
    static LinearLayout block(Context c, View row) {
        LinearLayout box = U.col(c);
        box.addView(row, U.full());
        box.addView(U.divider(c));
        return box;
    }

    /**
     * Rende spostabile il blocco {@code box} (figlio di {@code container}): trascinando {@code handle} e con le azioni di
     * accessibilità sulla riga {@code row}. {@code name} è il nome letto da TalkBack.
     */
    static void enable(final LinearLayout container, final LinearLayout box, final View row, final View handle, final String name, final Moved cb) {
        final Context c = container.getContext();
        handle.setOnTouchListener(new View.OnTouchListener() {
            private float downY;
            private boolean dragging;
            private int from, slot;
            private int[] tops, hs;
            private Runnable arm;
            /** 0.33: i contenitori a cui si toglie il ritaglio durante il trascinamento, con i valori di prima. */
            private final java.util.List<ViewGroup> unclipped = new java.util.ArrayList<ViewGroup>();
            private final java.util.List<boolean[]> was = new java.util.ArrayList<boolean[]>();

            private void unclip(ViewGroup g) {
                unclipped.add(g);
                was.add(new boolean[]{g.getClipChildren(), g.getClipToPadding()});
                g.setClipChildren(false);
                g.setClipToPadding(false);
            }

            /** Rimette il ritaglio: senza, scorrendo, le righe passavano sopra il titolo e il campo di ricerca. */
            private void reclip() {
                for (int i = 0; i < unclipped.size(); i++) {
                    unclipped.get(i).setClipChildren(was.get(i)[0]);
                    unclipped.get(i).setClipToPadding(was.get(i)[1]);
                }
                unclipped.clear();
                was.clear();
            }

            private void begin() {
                int n = container.getChildCount();
                from = container.indexOfChild(box);
                if (from < 0 || n < 2) return;
                tops = new int[n];
                hs = new int[n];
                for (int i = 0; i < n; i++) { View ch = container.getChildAt(i); tops[i] = ch.getTop(); hs[i] = ch.getHeight(); }
                slot = from;
                dragging = true;
                reclip();
                boolean inside = true; // fino alla pagina che scorre, esclusa: la riga sollevata resta dentro la lista
                for (android.view.ViewParent p = container.getParent(); p != null; p = p.getParent()) {
                    p.requestDisallowInterceptTouchEvent(true);
                    if (p instanceof android.widget.ScrollView) inside = false;
                    if (inside && p instanceof ViewGroup) unclip((ViewGroup) p);
                }
                unclip(container);
                handle.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                lift(box, true);
            }

            private void follow(float dy) {
                box.setTranslationY(dy);
                int center = Math.round(tops[from] + hs[from] / 2f + dy);
                int to = Preferiti.slot(center, tops, hs);
                if (to == slot) return;
                slot = to;
                for (int j = 0; j < tops.length; j++) {
                    if (j == from) continue;
                    float shift = 0;
                    if (from < to && j > from && j <= to) shift = -hs[from];
                    else if (from > to && j >= to && j < from) shift = hs[from];
                    container.getChildAt(j).animate().translationY(shift).setDuration(Motion.dur(c, 120)).start();
                }
            }

            private void drop(boolean commit) {
                dragging = false;
                final int to = commit ? slot : from;
                int landing = Preferiti.landingTop(from, to, tops, hs);
                final int f = from;
                box.animate().translationY(landing - tops[f]).setDuration(Motion.dur(c, 120)).withEndAction(new Runnable() {
                    public void run() {
                        lift(box, false);
                        reclip();
                        for (int i = 0; i < container.getChildCount(); i++) { View ch = container.getChildAt(i); ch.animate().cancel(); ch.setTranslationY(0); }
                        if (to != f) cb.moved(f, to);
                    }
                }).start();
            }

            public boolean onTouch(final View v, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = ev.getRawY();
                        dragging = false;
                        arm = new Runnable() { public void run() { begin(); } };
                        v.postDelayed(arm, ViewConfiguration.getLongPressTimeout());
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (dragging) { follow(ev.getRawY() - downY); return true; }
                        if (Math.abs(ev.getRawY() - downY) > ViewConfiguration.get(c).getScaledTouchSlop()) v.removeCallbacks(arm); // un gesto di scorrimento, non un trascinamento
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.removeCallbacks(arm);
                        if (dragging) drop(ev.getActionMasked() == MotionEvent.ACTION_UP);
                        return true;
                }
                return true;
            }
        });
        handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // le azioni stanno sulla riga
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                int k = container.indexOfChild(box), n = container.getChildCount();
                if (Preferiti.canMove(n, k, -1)) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(ID_UP, "Sposta su"));
                if (Preferiti.canMove(n, k, 1)) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(ID_DOWN, "Sposta giù"));
            }

            @Override public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
                if (action != ID_UP && action != ID_DOWN) return super.performAccessibilityAction(host, action, args);
                int k = container.indexOfChild(box), n = container.getChildCount(), d = action == ID_UP ? -1 : 1;
                if (!Preferiti.canMove(n, k, d)) return false;
                cb.moved(k, k + d);
                return true;
            }
        });
    }

    /** Dopo aver ridisegnato: TalkBack legge la nuova posizione e il focus resta sulla riga spostata. */
    static void announce(final LinearLayout container, final int index, final String text) {
        AccessibilityManager am = (AccessibilityManager) container.getContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (am == null || !am.isEnabled()) return;
        container.postDelayed(new Runnable() {
            public void run() {
                if (index < 0 || index >= container.getChildCount()) return;
                View ch = container.getChildAt(index);
                View row = ch instanceof ViewGroup && ((ViewGroup) ch).getChildCount() > 0 ? ((ViewGroup) ch).getChildAt(0) : ch;
                row.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
                container.announceForAccessibility(text);
            }
        }, 200);
    }

    /** La riga sollevata: fondo pieno, angoli tondi, ombra, appena più larga; il filetto sparisce finché è in aria. */
    private static void lift(LinearLayout box, boolean up) {
        Context c = box.getContext();
        View divider = box.getChildAt(box.getChildCount() - 1);
        if (up) {
            box.setBackground(U.box(c, U.SURFACE, 0, 12));
            box.setElevation(U.dp(c, 10));
            box.setScaleX(1.02f);
            box.setScaleY(1.02f);
            if (divider != null && box.getChildCount() > 1) divider.setVisibility(View.INVISIBLE);
        } else {
            box.setBackground(null);
            box.setElevation(0);
            box.setScaleX(1f);
            box.setScaleY(1f);
            if (divider != null && box.getChildCount() > 1) divider.setVisibility(View.VISIBLE);
        }
    }

    /** La maniglia ≡: un'area di 36 × 56 dp con l'icona di 20 dp. */
    static View handle(Context c) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(c);
        android.widget.ImageView ic = Ic.view(c, "ic_maniglia", U.MUTED, 20);
        if (ic != null) f.addView(ic, new android.widget.FrameLayout.LayoutParams(U.dp(c, 20), U.dp(c, 20), android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.LEFT));
        f.setMinimumHeight(U.dp(c, 56));
        return f;
    }
}
