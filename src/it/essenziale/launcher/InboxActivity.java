package it.essenziale.launcher;

import android.app.Activity;
import android.app.PendingIntent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** "Cosa mi sono persa?": In attesa (contato) e Altro (mai contato). */
public class InboxActivity extends BaseActivity implements Store.Listener {

    private int level = Store.WAITING;
    private LinearLayout list;
    private TextView tabWaiting, tabOther, clearAll;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = U.screen(this, "Notifiche");
        // 0.15: ⚙ a destra del titolo, 26: le impostazioni delle notifiche
        View title = root.getChildAt(1);
        root.removeView(title);
        LinearLayout tr = U.row(this);
        tr.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView gear = U.text(this, "⚙", 26, U.INK, false);
        gear.setGravity(Gravity.CENTER);
        gear.setContentDescription("Impostazioni delle notifiche");
        Press.icon(gear, null); // 0.21: icona senza bordo, alone di 56 dp
        gear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new android.content.Intent(InboxActivity.this, SettingsActivity.class)
                        .putExtra("area", SettingsActivity.NOTIF).putExtra("back", "Notifiche"));
            }
        });
        tr.addView(gear, new LinearLayout.LayoutParams(U.dp(this, 48), U.dp(this, 48)));
        root.addView(tr, U.full());

        LinearLayout tabs = U.row(this);
        // 0.29 (design system): due chip, scelto = tonale e in grassetto, l'altro contornato
        tabWaiting = tab("Per te", Store.WAITING);
        tabOther = tab("Altro", Store.OTHER);
        LinearLayout.LayoutParams t1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, U.dp(this, Tokens.TOUCH_MIN));
        t1.rightMargin = U.dp(this, Tokens.SPACE_2);
        tabs.addView(tabWaiting, t1);
        tabs.addView(tabOther, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, U.dp(this, Tokens.TOUCH_MIN)));
        LinearLayout.LayoutParams tlp = U.full();
        tlp.topMargin = U.dp(this, 8);
        tlp.bottomMargin = U.dp(this, 6);
        root.addView(tabs, tlp);

        ScrollView sv = new ScrollView(this);
        list = U.col(this);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        clearAll = U.text(this, "Segna tutto come visto", 15, U.INK, true);
        clearAll.setGravity(Gravity.CENTER);
        clearAll.setMinHeight(U.dp(this, Tokens.BUTTON_H));
        clearAll.setPadding(U.dp(this, 16), 0, U.dp(this, 16), 0);
        M.tonal(clearAll, 26); // 0.29: pulsante tonale a tutta larghezza
        clearAll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Store.clearLevel(InboxActivity.this, level); }
        });
        LinearLayout.LayoutParams calp = U.full();
        calp.topMargin = U.dp(this, Tokens.SPACE_2);
        root.addView(clearAll, calp);
        setContentView(root);
    }

    private TextView tab(String s, final int lvl) {
        TextView t = U.text(this, s, 14, U.INK, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(U.dp(this, 16), 0, U.dp(this, 16), 0);
        t.setSingleLine(true);
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { level = lvl; render(); }
        });
        return t;
    }

    @Override
    protected void onResume() {
        super.onResume();
        Store.addListener(this);
        render();
    }

    @Override
    protected void onPause() {
        Store.removeListener(this);
        super.onPause();
    }

    @Override
    public void onChanged() {
        runOnUiThread(new Runnable() { public void run() { render(); } });
    }

    private void render() {
        int n = Store.count(this, Store.WAITING);
        tabWaiting.setText(n > 0 ? "Per te  " + n : "Per te");
        style(tabWaiting, level == Store.WAITING);
        style(tabOther, level == Store.OTHER);
        list.removeAllViews();
        // 0.15: Altro non si accumula, e la pagina lo dice
        if (level == Store.OTHER) {
            TextView d = U.text(this, "Qui restano 24 ore, poi spariscono da sole.", 13, U.MUTED, false);
            d.setPadding(0, U.dp(this, 4), 0, U.dp(this, 8));
            list.addView(d, U.full());
        } else {
            // 0.16: Per te lo dice anche lui
            TextView d = U.text(this, "Restano qui finché non le segni come viste.", 13, U.MUTED, false);
            d.setPadding(0, U.dp(this, 4), 0, U.dp(this, 8));
            list.addView(d, U.full());
        }
        List<Store.Item> items = Store.load(this);
        // 0.15: un'app nuova (installata dopo −minus) arriva qui, mai in Altro, con una domanda una volta sola
        if (level == Store.WAITING) {
            java.util.Set<String> asked = new java.util.LinkedHashSet<String>();
            for (Store.Item it : items) if (it.level == Store.WAITING && !asked.contains(it.pkg) && U.isFreshApp(this, it.pkg)) {
                asked.add(it.pkg);
                list.addView(askCard(it.pkg, it.app), U.full());
            }
        }
        int shown = 0;
        for (final Store.Item it : items) {
            if (it.level != level) continue;
            shown++;
            list.addView(itemView(it), U.full());
            list.addView(M.rowDivider(this));
        }
        M.groupRows(this, list); // 0.29: le notifiche in un gruppo tonale
        if (shown == 0) {
            TextView e = U.text(this, level == Store.WAITING ? "Niente per te." : "Niente qui.", 16, U.MUTED, false);
            e.setPadding(0, U.dp(this, 24), 0, 0);
            e.setGravity(Gravity.CENTER);
            list.addView(e, U.full());
        }
        clearAll.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
        // 0.16: il suggerimento solo in Per te, finché non hai provato il tocco lungo una volta
        if (shown > 0 && level == Store.WAITING && !U.prefs(this).getBoolean(K_LONG_USED, false)) {
            TextView hint = U.text(this, "Tieni premuto un messaggio di WhatsApp, Telegram o SMS per far passare sempre chi lo ha scritto, o il gruppo.", 13, U.MUTED, false);
            hint.setPadding(0, U.dp(this, 12), 0, U.dp(this, 8));
            list.addView(hint, U.full());
        }
        if (!U.listenerEnabled(this)) {
            TextView w = U.text(this, "Il filtro notifiche non è attivo: si accende dalle impostazioni, con ⚙ in alto.", 14, U.MUTED, false);
            w.setPadding(0, U.dp(this, 16), 0, 0);
            list.addView(w, U.full());
        }
        // 0.16: le impostazioni sono solo nella ⚙ in alto (il link in fondo era doppio)
    }

    static final String K_LONG_USED = "inbox_long_used";

    private void usedLong() { U.prefs(this).edit().putBoolean(K_LONG_USED, true).apply(); }

    /**
     * 0.21: le due linguette (come i chip, alone di 6 dp) hanno ciascuna un solo sfondo, ricolorato: la scelta si cambia
     * senza ricreare il fondo (l'alone di chi è premuto non resta appeso) e la linguetta non scelta torna trasparente,
     * con il testo in INK sul fondo della barra, chiaro o scuro che sia.
     */
    private final java.util.Map<TextView, android.graphics.drawable.GradientDrawable[]> faces = new java.util.HashMap<TextView, android.graphics.drawable.GradientDrawable[]>();

    private void style(TextView t, boolean on) {
        android.graphics.drawable.GradientDrawable[] g = faces.get(t);
        if (g == null) {
            g = new android.graphics.drawable.GradientDrawable[]{U.box(this, 0, 0, 20), U.box(this, 0, 0, 20)};
            faces.put(t, g);
            Press.on(t, g[0], g[1]).ring(20, MotionLogic.ALONE_PICCOLO_DP);
        }
        // 0.29 (design system): chip scelto tonale e in grassetto, l'altro contornato
        g[0].setColor(on ? U.CHIP : 0);
        g[0].setStroke(on ? 0 : Math.max(1, U.dp(this, 1)), U.BORDER);
        g[1].setColor(MotionLogic.mix(U.CHIP, U.INK, 0.08f));
        t.getBackground().invalidateSelf();
        t.setTextColor(U.INK);
        t.setTypeface(on ? U.SANS_B : U.SANS);
        // 0.31: la larghezza si misura sempre col grassetto (il più largo): «Altro» non viene più tagliato
        // e i chip non cambiano misura quando passi da uno all'altro
        android.graphics.Paint p = new android.graphics.Paint(t.getPaint());
        p.setTypeface(U.SANS_B);
        int w = (int) Math.ceil(p.measureText(t.getText().toString())) + t.getPaddingLeft() + t.getPaddingRight() + U.dp(this, 2);
        if (t.getMinWidth() != w) t.setMinWidth(w);
        t.requestLayout();
    }

    /** 0.15: «Nuova app: le sue notifiche?» con le tre scelte. */
    private View askCard(final String pkg, final String app) {
        LinearLayout c = U.col(this);
        c.setPadding(U.dp(this, 14), U.dp(this, 12), U.dp(this, 14), U.dp(this, 12));
        c.setBackground(U.box(this, U.SURFACE, U.INK, 14));
        c.addView(U.text(this, "Nuova app · " + app, 15, U.INK, true));
        TextView q = U.text(this, "Le sue notifiche? Si cambia anche dopo, con ⚙ in alto › Notifiche delle app.", 13, U.MUTED, false);
        q.setPadding(0, U.dp(this, 2), 0, U.dp(this, 8));
        c.addView(q);
        String[][] opts = {{Rules.APP_ALWAYS, "Passa sempre"}, {Rules.APP_WAITING, "In Per te"}, {Rules.APP_OTHER, "In Altro"}};
        LinearLayout row = U.row(this);
        for (final String[] o : opts) {
            TextView t = U.text(this, o[1], 13, U.INK, false);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(U.dp(this, 44));
            t.setPadding(U.dp(this, 10), 0, U.dp(this, 10), 0);
            Press.outlined(t, U.BG, U.BORDER, 22);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Changes.track(InboxActivity.this, app + ": " + o[1].toLowerCase(java.util.Locale.ITALY), new String[]{U.K_APP_CHOICE},
                            new Runnable() { public void run() { U.setAppChoice(InboxActivity.this, pkg, o[0]); } },
                            new Runnable() { public void run() { render(); } });
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = U.dp(this, 6);
            row.addView(t, lp);
        }
        c.addView(row, U.full());
        LinearLayout wrap = U.col(this);
        wrap.setPadding(0, U.dp(this, 4), 0, U.dp(this, 10));
        wrap.addView(c, U.full());
        return wrap;
    }

    private View itemView(final Store.Item it) {
        LinearLayout r = U.row(this);
        r.setPadding(0, U.dp(this, 12), 0, U.dp(this, 12));
        LinearLayout txt = U.col(this);
        String meta = it.app + " · " + U.hhmm(it.time);
        if (it.time < U.startOfDay(0)) meta = it.app + " · " + U.dayLabel(it.time) + " " + U.hhmm(it.time);
        // 0.13 (178c): l'icona della barra di stato al posto del nome dell'app, se c'è
        android.graphics.drawable.Drawable ic = AppIcons.drawable(this, it.pkg, U.MUTED, 14);
        if (ic != null && it.app != null && meta.startsWith(it.app + " · ")) meta = meta.substring(it.app.length() + 3); else ic = null;
        TextView m = U.text(this, meta.toUpperCase(java.util.Locale.ITALY), 12, U.MUTED, true);
        m.setLetterSpacing(0.05f);
        if (ic != null) {
            m.setCompoundDrawablesRelative(ic, null, null, null);
            m.setCompoundDrawablePadding(U.dp(this, 6));
            m.setContentDescription(it.app + ", " + meta);
        }
        txt.addView(m);
        TextView t = U.text(this, TextUtils.isEmpty(it.title) ? it.app : it.title, 16, U.INK, true);
        txt.addView(t);
        if (!TextUtils.isEmpty(it.text)) {
            TextView d = U.text(this, it.text, 14, U.MUTED, false);
            d.setMaxLines(3);
            d.setEllipsize(TextUtils.TruncateAt.END);
            txt.addView(d);
        }
        r.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView seen = U.text(this, "✓", 18, U.INK, false);
        seen.setGravity(Gravity.CENTER);
        seen.setContentDescription("Segna come visto");
        Press.outlined(seen, U.BG, U.BORDER, 22); // 0.21: pulsante tondo con bordo: riempimento e anello di 8 dp
        seen.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Store.remove(InboxActivity.this, it.id); }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(U.dp(this, 44), U.dp(this, 44));
        slp.leftMargin = U.dp(this, 10);
        r.addView(seen, slp);
        Press.row(r); // 0.21: riga senza bordo, si scurisce solo il fondo
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { open(it); }
        });
        // 0.6: da un messaggio di chat si sceglie subito chi far passare sempre
        if (Rules.chatCode(it.pkg) != null && !TextUtils.isEmpty(it.title)) {
            r.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) { usedLong(); Pass.sheet(InboxActivity.this, it.pkg, it.title, new Runnable() { public void run() { render(); } }); return true; }
            });
        } else if (Rules.chatCode(it.pkg) == null) {
            // 0.15: per le altre app si sceglie dove vanno le sue notifiche
            r.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) { usedLong(); AppChoice.ask(InboxActivity.this, it.pkg, it.app, new Runnable() { public void run() { render(); } }); return true; }
            });
        }
        return r;
    }

    /** 0.15: una chiamata persa apre il registro delle chiamate, non i contatti. */
    static boolean missedCall(Store.Item it) {
        boolean dialer = false;
        for (String d : Rules.DIALERS) if (d.equals(it.pkg)) dialer = true;
        String t = ((it.title == null ? "" : it.title) + " " + (it.text == null ? "" : it.text)).toLowerCase(java.util.Locale.ITALY);
        return dialer || t.contains("chiamata persa") || t.contains("chiamate perse") || t.contains("missed call");
    }

    private void open(Store.Item it) {
        boolean ok = false;
        if (missedCall(it)) {
            android.content.Intent log = new android.content.Intent(android.content.Intent.ACTION_VIEW);
            log.setType(android.provider.CallLog.Calls.CONTENT_TYPE);
            log.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(log); Store.remove(this, it.id); return; } catch (Exception ignored) {}
        }
        // 0.16: prima la scorciatoia della conversazione (−minus è la home, può aprirla), poi l'azione della notifica
        ok = Store.startShortcut(this, it.pkg, it.shortcut);
        PendingIntent pi = ok ? null : Store.intent(it.id);
        if (pi != null) {
            try { pi.send(); ok = true; } catch (Exception ignored) {}
        }
        if (!ok) ok = U.launchPkg(this, it.pkg);
        // 0.4: aprire una chat da Notifiche la apre per 12 ore (ti stai scrivendo con quella persona)
        if (ok) Convs.open(this, Rules.chatCode(it.pkg), it.title, null);
        Store.remove(this, it.id);
        if (!ok) U.toast(this, "Non riesco ad aprire " + it.app);
    }
}
