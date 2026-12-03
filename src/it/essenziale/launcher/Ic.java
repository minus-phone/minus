package it.essenziale.launcher;

import android.content.Context;
import android.graphics.PorterDuff;
import android.view.View;
import android.widget.ImageView;

/**
 * Evolutiva 016, fase 2 · le icone della direzione A (tratto di 1,5 su una griglia di 24) che vivono in res/drawable.
 * Si risolvono per nome (non c'è R.java) e si tingono con i colori del tema.
 */
final class Ic {
    private Ic() {}

    /** 0.29: il pacchetto delle risorse resta questo anche nella build «−minus prova», che cambia solo quello dell'app. */
    /**
     * 0.31 (Gradle): il pacchetto delle risorse è quello dell'app installata («…launcher» o «…launcher.prova»).
     * Con build.sh restava sempre «it.essenziale.launcher», per questo la 0.29 lo scriveva fisso.
     */
    static String res(Context c) { return c.getPackageName(); }

    /** L'icona {@code name} (es. «ic_notte») di {@code sizeDp}, nel colore dato; null se la risorsa non c'è. */
    static ImageView view(Context c, String name, int color, int sizeDp) {
        int id = c.getResources().getIdentifier(name, "drawable", res(c));
        if (id == 0) return null;
        ImageView v = new ImageView(c);
        v.setImageResource(id);
        v.setColorFilter(color, PorterDuff.Mode.SRC_IN);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // decorazione: lo stato lo dice il testo
        v.setMinimumWidth(U.dp(c, sizeDp));
        v.setMinimumHeight(U.dp(c, sizeDp));
        return v;
    }

    /** 0.30: l'icona come Drawable già colorato e dimensionato (per le icone in coda a un testo); null se manca. */
    static android.graphics.drawable.Drawable drawable(Context c, String name, int color, int sizeDp) {
        int id = c.getResources().getIdentifier(name, "drawable", res(c));
        if (id == 0) return null;
        android.graphics.drawable.Drawable d = c.getResources().getDrawable(id).mutate();
        d.setColorFilter(color, PorterDuff.Mode.SRC_IN);
        int px = U.dp(c, sizeDp);
        d.setBounds(0, 0, px, px);
        return d;
    }
}
