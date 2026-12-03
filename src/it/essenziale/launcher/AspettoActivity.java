package it.essenziale.launcher;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Impostazioni › Generali › Aspetto (0.10, wireframe 156). */
public class AspettoActivity extends PageActivity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    /** 0.20: la pagina si rifà da sola quando cambia il tema, così «Annulla» resta in basso. */
    private void build() {
        LinearLayout root = U.screen(this, "Aspetto"); // 0.28 (Evolutiva 026): sotto Tema e Testo, la schermata di blocco
        LinearLayout.LayoutParams lp = U.full();
        lp.topMargin = U.dp(this, 6);
        root.addView(Aspetto.preview(this), lp);
        Aspetto.controls(this, root, true, new Runnable() { public void run() { build(); } });
        TextView n = U.text(this, "Ogni scelta ha «Annulla». Niente sfondi né griglie di icone: la home resta testo, per non tornare a una vetrina di app.", 13, U.MUTED, false);
        n.setPadding(0, U.dp(this, 16), 0, 0);
        root.addView(n);
        // 0.28 (Evolutiva 026): con la riga della schermata di blocco la pagina può non starci: scorre
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackgroundColor(U.BG);
        sv.addView(root);
        setContentView(sv);
    }
}
