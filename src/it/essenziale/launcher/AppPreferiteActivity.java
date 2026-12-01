package it.essenziale.launcher;

import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 0.28.1 (Evolutiva 028): «App preferite», una pagina sola. Si apre da Generali › App preferite, dal «Modifica» della riga APP
 * nella ricerca e da «Da completare». È lo stesso {@link Elenco} del primo avvio (Cerca, «Scelte · n di 8», «Tutte, dalla A
 * alla Z», casella a destra), con la maniglia ≡ per riordinare: l'ordine salvato è quello con cui le app compaiono nella ricerca.
 * Si salva ad ogni cambiamento.
 */
public class AppPreferiteActivity extends PageActivity {

    private Elenco elenco;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = U.screen(this, "App preferite");
        TextView intro = U.text(this, "Sono le prime che vedi nella ricerca, in quest'ordine.", 14, U.MUTED, false);
        intro.setPadding(0, 0, 0, U.dp(this, 6));
        root.addView(intro);
        ScrollView sv = new ScrollView(this);
        LinearLayout body = U.col(this);
        sv.addView(body);
        Set<String> init = new LinkedHashSet<String>();
        for (String[] p : SearchActivity.portata(this)) init.add(p[0]);
        List<U.AppInfo> apps = new ArrayList<U.AppInfo>();
        for (U.AppInfo x : U.sortedApps(this)) if (!getPackageName().equals(x.pkg)) apps.add(x);
        elenco = new Elenco(this, apps, init, true, SearchActivity.MAX_PORTATA,
                "Nessuna app preferita: scegline fino a " + SearchActivity.MAX_PORTATA + " qui sotto.", null, new Elenco.Listener() {
            public void changed() { save(); }
        }, true);
        body.addView(elenco.root, U.full());
        body.addView(new android.view.View(this), new LinearLayout.LayoutParams(1, U.dp(this, 40)));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    /** Salva le scelte nell'ordine mostrato (e lo ricorda in «Modifiche recenti»). */
    private void save() {
        List<String[]> sel = new ArrayList<String[]>();
        for (String pkg : elenco.chosen()) sel.add(new String[]{pkg, U.appLabel(this, pkg)});
        Changes.record(this, "App preferite: " + elenco.lastDesc(), new String[]{SearchActivity.K_PORTATA});
        SearchActivity.savePortata(this, sel);
    }
}
