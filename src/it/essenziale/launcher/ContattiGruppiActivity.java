package it.essenziale.launcher;

import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 0.28.1 (Evolutiva 028): «Contatti e gruppi», una pagina sola. Si apre da Meno interruzioni › Preferiti e dal «Modifica» della
 * riga dei contatti nella ricerca. È la stessa {@link ComboContatti} del primo avvio, con le proposte anche per i gruppi già
 * visti nelle notifiche e gli scelti riordinabili: l'ordine salvato è quello con cui compaiono nella ricerca.
 */
public class ContattiGruppiActivity extends PageActivity {

    private static final int REQ_CONTACTS = 41;

    private ComboContatti combo;
    private boolean first = true;

    static Intent intent(android.content.Context c, String back) {
        Intent i = new Intent(c, ContattiGruppiActivity.class);
        if (back != null) i.putExtra("back", back);
        return i;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = U.screen(this, "Contatti e gruppi");
        TextView intro = U.text(this, "Ti raggiungono sempre. Nella ricerca compaiono in quest'ordine.", 14, U.MUTED, false);
        intro.setPadding(0, 0, 0, U.dp(this, 10));
        root.addView(intro);
        ScrollView sv = new ScrollView(this);
        LinearLayout body = U.col(this);
        sv.addView(body);
        combo = new ComboContatti(this, new ComboContatti.Host() {
            public void grant() {
                Onboarding.askOrInfo(ContattiGruppiActivity.this, new String[]{android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.WRITE_CONTACTS}, REQ_CONTACTS);
            }
            public boolean permanent() {
                return !Onboarding.hasContacts(ContattiGruppiActivity.this)
                        && U.prefs(ContattiGruppiActivity.this).getBoolean("asked_" + android.Manifest.permission.READ_CONTACTS, false)
                        && !shouldShowRequestPermissionRationale(android.Manifest.permission.READ_CONTACTS);
            }
        });
        body.addView(combo.root, U.full());
        body.addView(new android.view.View(this), new LinearLayout.LayoutParams(1, U.dp(this, 40)));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (first) { first = false; return; }
        combo.reload(); // tornata da Android: il permesso o i dati possono essere cambiati
    }

    @Override
    protected void onPause() {
        super.onPause();
        Stars.starAlways(this); // chi conta prende la stella in rubrica, come nel primo avvio
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (combo != null) combo.reload();
    }
}
