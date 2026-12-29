package it.essenziale.launcher;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Impostazioni (0.14, wireframe 198–203): la tua home e la tua giornata, poi un'area per ogni
 * obiettivo con il suo interruttore, la tua alternativa e i permessi. Stessi nomi dell'onboarding.
 * Spariscono Attivazione, App, Tempo e uso, e i contenitori.
 * La stessa schermata mostra la radice o, con l'extra "area", una sola area.
 */
public class SettingsActivity extends PageActivity {

    static final int MAIN = -1, HOME = 0, DAY = 1, NOTIF = 2, DOOM = 3, SLEEP = 4, PERMS = 5, TODO = 6, MORE = 7;
    static final int SETUP = PERMS; // chi apriva Attivazione ora apre Permessi
    // 0.28 (Evolutiva 026): HOME è ora «Generali» (stesso numero d'area, per i link di Cerca); «Meno notifiche» è «Meno interruzioni»
    static final String[] TITLES = {"Generali", "La tua giornata", "Meno interruzioni", "Meno doomscrolling", "Meno interferenze sul sonno",
            "Permessi", "Da completare", "Altro"};

    private int area = MAIN;
    private LinearLayout body;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Goals.migrate(this);
        area = getIntent().getIntExtra("area", MAIN);
        if (area >= TITLES.length) area = MAIN;
        if (area == DAY) area = HOME; // 0.18 (Evolutiva 011): La tua giornata è dentro La tua home
        if (area == PERMS) area = TODO; // 0.18: Permessi tolta, i permessi mancanti sono in Da completare
        LinearLayout root = U.screen(this, area == MAIN ? "Impostazioni" : TITLES[area]);
        ScrollView sv = new ScrollView(this);
        body = U.col(this);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) { render(); }

    private void render() {
        body.removeAllViews();
        switch (area) {
            case HOME: home(); break;
            case DAY: day(); break;
            case NOTIF: notif(); break;
            case DOOM: doom(); break;
            case SLEEP: sleep(); break;
            case TODO: todo(); break;
            case MORE: more(); break;
            default: main();
        }
        M.groupRows(this, body); // 0.29: le righe in gruppi tonali arrotondati
    }

    // ---------- 198 · Radice ----------

    private void main() {
        // 0.28 (Evolutiva 026): «Da completare · N» in cima, solo se manca qualcosa; poi Generali, I tuoi obiettivi, Aiuto
        List<String[]> td = Onboarding.todo(this);
        if (Impost.todoVisible(td.size())) todoBox(td);
        open("Generali", Impost.GENERALI_SUB, HOME);
        // 0.31: accanto a «I tuoi obiettivi», il livello scelto nella configurazione (Leggero, Deciso, Configurato da te)
        LinearLayout gh = U.row(this);
        gh.setGravity(Gravity.BOTTOM);
        TextView gl = U.label(this, "I tuoi obiettivi");
        gh.addView(gl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        int lv = U.prefs(this).getInt(OnboardingActivity.K_LEVEL, -1);
        if (lv >= 0) {
            String ln = Avvio.LIVELLI[lv == Avvio.CONFIGURA ? Avvio.DA_TE : Math.min(lv, Avvio.DA_TE)];
            TextView lt = U.text(this, "", 13, U.MUTED, false);
            android.text.SpannableString ls = new android.text.SpannableString("Livello " + ln);
            ls.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 8, ls.length(), 0);
            ls.setSpan(new android.text.style.ForegroundColorSpan(U.INK), 8, ls.length(), 0);
            lt.setText(ls);
            lt.setPadding(U.dp(this, 8), 0, 0, gl.getPaddingBottom());
            gh.addView(lt);
        }
        body.addView(gh, U.full());
        int favs = Scegli.count(this, Scegli.PEOPLE) + Scegli.count(this, Scegli.GROUPS);
        open("Meno interruzioni", Impost.notifSub(Goals.on(this, Goals.NOTIF), favs), NOTIF);
        open(Goals.NAMES[1], Impost.doomSub(Goals.on(this, Goals.DOOM), U.pausedPkgs(this).size()), DOOM);
        open(Goals.NAMES[2], Impost.sleepSub(Goals.on(this, Goals.SLEEP) && Night.on(this), Notte.hhmm(Night.offMin(this))), SLEEP);
        body.addView(U.label(this, "Aiuto"));
        nav("Segnala un problema", null, new Intent(this, BugActivity.class), "›");
        open("Altro", "Modifiche recenti, registro per la beta, cosa vede −minus", MORE);
        row("Rifai la configurazione", "Dall'inizio, con le scelte di oggi già fatte", "›", new Runnable() { public void run() { confirmAgain(); } });
        // 0.18 (Evolutiva 011): in fondo versione, aggiornamenti e informativa
        String v = "?";
        try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) {}
        LinearLayout foot = U.row(this);
        foot.setPadding(0, U.dp(this, 28), 0, 0);
        TextView ver = U.text(this, "", 13, U.MUTED, false);
        android.text.SpannableString vs = new android.text.SpannableString("−minus · versione " + v);
        vs.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.ITALIC), 0, 6, 0);
        ver.setText(vs);
        foot.addView(ver, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        foot.addView(link("Controlla aggiornamenti", RELEASES));
        body.addView(foot, U.full());
        LinearLayout lp = U.row(this);
        lp.setPadding(0, 0, 0, U.dp(this, 24));
        lp.addView(link("Informativa sulla privacy ↗", PRIVACY));
        body.addView(lp, U.full());
    }

    /** 0.28 (Evolutiva 026): il riquadro «Da completare · N», bordo INK e raggio 14 dp, sopra Generali. */
    private void todoBox(List<String[]> td) {
        List<String> names = new java.util.ArrayList<String>();
        for (String[] x : td) names.add(x[1]);
        LinearLayout r = U.row(this);
        r.setMinimumHeight(U.dp(this, 64));
        r.setPadding(U.dp(this, 14), U.dp(this, 10), U.dp(this, 14), U.dp(this, 10));
        PressB.card(r, U.BG, U.INK, 14);
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, Impost.todoTitle(td.size()), 16, U.INK, true));
        tx.addView(U.text(this, Impost.todoSub(names), 13, U.MUTED, false));
        r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(U.dp(this, 24), U.dp(this, 24));
        alp.leftMargin = U.dp(this, 8);
        r.addView(M.chevron(this), alp); // 0.30: la freccia vera
        r.setContentDescription(Impost.todoTitle(td.size()) + ", " + Impost.todoSub(names));
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startActivity(areaIntent(TODO)); } });
        LinearLayout.LayoutParams lp = U.full();
        lp.topMargin = U.dp(this, 6);
        lp.bottomMargin = U.dp(this, 4);
        body.addView(r, lp);
    }

    /** 0.28 (Evolutiva 026): «Rifai la configurazione» chiede conferma; «Rifai» apre l'onboarding con again=true, come prima. */
    private void confirmAgain() {
        U.dlg(this).setTitle("Rifare la configurazione?")
                .setMessage("Riparti dal primo passo con le scelte di oggi già fatte. I permessi già dati non te li richiede.")
                .setPositiveButton("Rifai", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        Intent i = new Intent(SettingsActivity.this, OnboardingActivity.class);
                        i.putExtra("again", true);
                        startActivity(i);
                    }
                }).setNegativeButton("Annulla", null).show();
    }

    static final String RELEASES = "https://github.com/minus-phone/minus/releases/latest",
            PRIVACY = "https://github.com/minus-phone/minus/blob/main/PRIVACY.md";

    private TextView link(String text, final String url) {
        TextView t = U.text(this, text, 14, U.INK, false);
        t.setPaintFlags(t.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        t.setMinHeight(U.dp(this, 44));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setContentDescription(text.replace(" ↗", "") + ", link");
        M.textButton(t); // 0.30 (design system): pulsante testo
        t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { web(url); } });
        return t;
    }

    private void web(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))); }
        catch (Exception e) { U.toast(this, "Non trovo un browser"); }
    }

    private void open(String title, String sub, int a) {
        nav(title, sub, areaIntent(a), "›");
    }

    private Intent areaIntent(int a) {
        Intent i = new Intent(this, SettingsActivity.class);
        i.putExtra("area", a);
        i.putExtra("back", area == MAIN ? "Impostazioni" : TITLES[area]);
        return i;
    }

    /** 0.28 (Evolutiva 026): «LA TUA ALTERNATIVA» con la riga «Invece di scrollare» e, se c'è, la nota sotto. */
    private void alternative(String noteText) {
        body.addView(U.label(this, "La tua alternativa"));
        row("Invece di scrollare", U.prefs(this).getString(Night.K_ALT, "Da scrivere"), "›", new Runnable() { public void run() { editAlternative(); } });
        if (noteText != null) note(noteText);
    }

    private void editAlternative() {
        final android.widget.EditText e = new android.widget.EditText(this);
        e.setText(U.prefs(this).getString(Night.K_ALT, ""));
        e.setHint("Esempio: Leggere qualche pagina");
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        f.setPadding(U.dp(this, 20), U.dp(this, 8), U.dp(this, 20), 0);
        f.addView(e);
        U.dlg(this).setTitle("Cosa preferisci fare invece di scorrere?").setView(f)
                .setPositiveButton("Salva", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        final String v = e.getText().toString().trim();
                        if (v.length() == 0) return;
                        Changes.track(SettingsActivity.this, "La tua alternativa: " + v, new String[]{Night.K_ALT},
                                new Runnable() { public void run() { U.prefs(SettingsActivity.this).edit().putString(Night.K_ALT, v).commit(); } },
                                new Runnable() { public void run() { render(); } });
                    }
                }).setNegativeButton("Annulla", null).show();
    }

    // ---------- Generali ----------

    private void home() {
        // 0.28 (Evolutiva 026): «La tua home» è «Generali»: Aspetto (con la schermata di blocco), Calendario, App preferite,
        // tastiera, comandi vocali. L'interruttore della schermata di blocco sta ora in Aspetto
        SharedPreferences pf = U.prefs(this);
        String th = U.theme(this);
        String thName = U.THEME_DARK.equals(th) ? "scuro" : U.THEME_AUTO.equals(th) ? "automatico" : "chiaro";
        nav("Aspetto", Impost.aspettoSub(thName, pf.getBoolean(U.K_TEXT_BIG, false), pf.getBoolean(U.K_LOCK, true)), to(AspettoActivity.class), "›");
        if (!U.hasCalendar(this)) row("Calendario", "Non collegato · senza, la home mostra solo i task e la sveglia", "Concedi ›", new Runnable() {
            public void run() { Onboarding.fix(SettingsActivity.this, "calendario"); }
        });
        else {
            int shown = U.shownCalendars(this).size();
            String def = pf.getString("last_cal_name", null);
            nav("Calendario", (shown > 0 ? shown + " mostrati" : "Tutti quelli sincronizzati") + (def != null ? " · nuovi impegni in " + def : ""), to(CalendarsActivity.class), "›");
        }
        nav("App preferite", Impost.portataSub(SearchActivity.portata(this).size()), to(AppPreferiteActivity.class), "›");
        // 0.28.1 (Evolutiva 028): i due interruttori che stavano nella vecchia pagina «A portata»
        prefToggle("Conversazioni aperte nella ricerca", "Avviate da te o con una tua risposta (12 ore), aperte da una notifica (2 ore): le 3 più recenti", SearchActivity.K_ACTIVE_ON, true,
                "Conversazioni aperte visibili", "Conversazioni aperte nascoste");
        prefToggle("Ricerche recenti", "Solo ciò che hai scritto o chiesto a voce, nelle ultime 2 ore; mai le app con la pausa", SearchActivity.K_RECENT_ON, true,
                "Ricerche recenti visibili", "Ricerche recenti nascoste");
        prefToggle("Apri sempre la tastiera", "Nella ricerca", U.K_KEYBOARD, false,
                "Tastiera aperta subito nella ricerca", "Tastiera chiusa all'apertura della ricerca");
        nav("Comandi vocali", "Cosa puoi dire dalla home", to(VoiceHelpActivity.class), "›");
    }

    private void day() { home(); }

    // ---------- Interruttore dell'obiettivo ----------

    /** In cima a ogni obiettivo: l'interruttore che accende o spegne tutto insieme, con Annulla. */
    private boolean goalHeader(final String g, String desc) {
        final boolean on = Goals.on(this, g) && (!Goals.SLEEP.equals(g) || Night.on(this));
        toggle(on ? "Acceso" : "Spento", desc, on, "goal:" + g, new Runnable() {
            public void run() {
                if (!on && !configured(g)) { accendi(g); return; }
                Changes.track(SettingsActivity.this, Goals.name(g) + (on ? " spento" : " acceso"), new String[]{Onboarding.K_GOALS, Night.K_ON},
                        new Runnable() { public void run() { Goals.set(SettingsActivity.this, g, !on); } },
                        new Runnable() { public void run() { render(); if (on && Goals.NOTIF.equals(g)) offerUnstar(); } });
            }
        });
        return on;
    }

    /** Già passato dai suoi passi? Altrimenti «Accendi» li apre. */
    private boolean configured(String g) {
        if (Goals.DOOM.equals(g)) return !U.pausedPkgs(this).isEmpty();
        if (Goals.SLEEP.equals(g)) return Notte.SCHED.equals(Night.mode(this)) || U.prefs(this).contains(Night.K_TRIAL);
        return true;
    }

    private void accendi(String g) {
        startActivity(new Intent(this, OnboardingActivity.class).putExtra("goal", g));
    }

    /** Spento «Meno notifiche»: la stella resta, con la proposta di toglierla (200). */
    private void offerUnstar() {
        final int n = Stars.mineCount(this);
        if (n == 0) return;
        U.dlg(this).setTitle("Togliere anche le stelle?")
                .setMessage("−minus aveva messo la stella in rubrica a " + n + (n == 1 ? " persona" : " persone") + ". Restano preferite anche per Android, finché non le togli.")
                .setPositiveButton("Toglile", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) { U.toast(SettingsActivity.this, "Stelle tolte: " + Stars.unstarMine(SettingsActivity.this)); }
                }).setNegativeButton("Lasciale", null).show();
    }

    /** 201: spento, l'obiettivo si presenta invece di mostrare interruttori vuoti. */
    private void intro(final String g, String what, String time) {
        intro(Goals.SUBS[java.util.Arrays.asList(Goals.ALL).indexOf(g)]);
        LinearLayout c = U.col(this);
        c.setPadding(U.dp(this, 16), U.dp(this, 12), U.dp(this, 16), U.dp(this, 12));
        c.setBackground(U.box(this, U.SURFACE, U.LINE, 14));
        c.addView(U.text(this, "Cosa fa, se lo accendi", 15, U.INK, false));
        c.addView(U.text(this, what, 13, U.MUTED, false));
        c.addView(U.text(this, time, 13, U.MUTED, false));
        LinearLayout.LayoutParams lp = U.full();
        lp.topMargin = U.dp(this, 8);
        lp.bottomMargin = U.dp(this, 16);
        body.addView(c, lp);
        TextView b = button("Accendi");
        b.setTextColor(U.BG);
        Press.primary(b, U.INK, 26);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (configured(g)) {
                    Changes.track(SettingsActivity.this, Goals.name(g) + " acceso", new String[]{Onboarding.K_GOALS, Night.K_ON},
                            new Runnable() { public void run() { Goals.set(SettingsActivity.this, g, true); } },
                            new Runnable() { public void run() { render(); } });
                } else accendi(g);
            }
        });
        body.addView(b, U.full());
    }

    // ---------- 200 · Meno notifiche ----------

    private void notif() {
        if (!Goals.on(this, Goals.NOTIF)) {
            intro(Goals.NOTIF, "Ti avvisano solo i preferiti, i servizi e le chiamate ripetute. Il resto aspetta in Notifiche, senza suoni.", "Due schermate e due permessi di Android.");
            return;
        }
        goalHeader(Goals.NOTIF, "Ti raggiungono solo i preferiti. Spegnendolo, le notifiche tornano quelle di Android");
        // 0.18 (Evolutiva 009): COME TI AVVISA con «Contatti e gruppi», poi APP e BARRA DI STATO.
        body.addView(U.label(this, "Come ti avvisa"));
        final boolean open = U.prefs(this).getBoolean(U.K_OPEN_ON, true);
        toggle("Conversazioni aperte", "Se rispondi a qualcuno, ti avvisa per 12 ore. Gruppi 1 ora, mai di notte", open, new Runnable() {
            public void run() {
                Changes.track(SettingsActivity.this, open ? "Conversazioni aperte spente" : "Conversazioni aperte attive", new String[]{U.K_OPEN_ON},
                        new Runnable() { public void run() { U.prefs(SettingsActivity.this).edit().putBoolean(U.K_OPEN_ON, !open).commit(); } },
                        new Runnable() { public void run() { render(); } });
            }
        });
        final boolean policy = Onboarding.policy(this);
        final boolean silenceOn = U.prefs(this).getBoolean(U.K_SILENCE, false) && policy;
        row("Chiamate", !policy ? "Squillano solo i preferiti · Non disturbare da concedere" : silenceOn ? "Squillano solo i preferiti e le chiamate ripetute · tocca per far squillare tutti"
                : "Squillano tutti · tocca per far squillare solo i preferiti", !policy ? "Concedi ›" : silenceOn ? "✓" : "Spento", new Runnable() {
            public void run() {
                if (!policy) { Onboarding.openPolicySettings(SettingsActivity.this); return; }
                boolean next = !silenceOn;
                if (FilterService.applySilence(SettingsActivity.this, next)) U.prefs(SettingsActivity.this).edit().putBoolean(U.K_SILENCE, next).apply();
                render();
            }
        });
        // 0.26 (Evolutiva 021): un nome solo, «Preferiti»: una riga che apre «Contatti e gruppi» (tab Contatti)
        body.addView(U.label(this, "Preferiti"));
        // 0.28 (Evolutiva 026): una sola intestazione «Preferiti»; la riga porta il nome della lista, «Contatti e gruppi»
        nav("Contatti e gruppi", "Chiamate e messaggi passano sempre", peopleIntent(this, TITLES[NOTIF]),
                Proposte.count(Scegli.count(this, Scegli.PEOPLE) + Scegli.count(this, Scegli.GROUPS), false) + " ›");
        body.addView(U.label(this, "App"));
        nav("Servizi", "Banca, SPID, app IO: codici e accessi", selector(Scegli.SERVICES), Scegli.countText(this, Scegli.SERVICES) + " ›");
        nav("Notifiche delle app", "Per ogni app: passa sempre, in Per te o in Altro", selector(Scegli.APPNOTIF), Scegli.countText(this, Scegli.APPNOTIF) + " ›");
        body.addView(U.label(this, "Barra di stato"));
        int sticky = Sticky.recent(this).size();
        nav("Icone fisse nella barra", sticky == 0 ? "Nessuna negli ultimi 7 giorni" : sticky + " app negli ultimi 7 giorni · rendile silenziose", to(StickyActivity.class), "›");
        // 0.28 (Evolutiva 026): tolto il rimando «Sblocchi senza scopo» (sta in Meno doomscrolling)
        note("Contatti e gruppi si cambiano anche da Notifiche, tenendo premuto.");
    }

    // ---------- 201 · Meno doomscrolling ----------

    private void doom() {
        if (!Goals.on(this, Goals.DOOM)) {
            intro(Goals.DOOM, "Una pausa prima di Instagram, TikTok e le altre app che scegli. Il tempo nelle app inibite in home e, se vuoi, sopra di loro. E una domanda quando lo sblocchi senza motivo.",
                    "Tre schermate, circa un minuto.");
            return;
        }
        goalHeader(Goals.DOOM, "Spegnendolo, le app si aprono senza pausa e non ti chiede più niente allo sblocco; le scelte restano");
        // 0.18 (Evolutiva 010): PRIMA DI APRIRE e QUANDO LO SBLOCCHI
        body.addView(U.label(this, "Prima di aprire"));
        nav("App inibite", U.pausedPkgs(this).size() + " app · " + Scope.scopePkgs(this).size() + " con pausa e scopo", selector(Scegli.DOOM), "›");
        pauseLength();
        body.addView(U.label(this, "Quando lo sblocchi"));
        // 0.18 (Evolutiva 012): conta solo il tempo nelle app frenate; senza accesso ai dati di utilizzo non conta
        if (Session.on(this) && !Pill.usageGranted(this))
            row("Tempo nelle app inibite", "Serve l'accesso ai dati di utilizzo per sapere quale app hai davanti", "Concedi ›", new Runnable() { public void run() { Pill.openUsageSettings(SettingsActivity.this); } });
        else nav("Tempo nelle app inibite", Session.on(this) ? "Avvisami dopo " + Session.threshold(this) + " min · si ferma nelle altre app" : "Spento", to(SessionActivity.class), "›");
        final boolean pill = U.prefs(this).getBoolean(Pill.K_ON, false);
        final boolean draw = Pill.canDraw(this);
        toggle("Anche sopra le app inibite", pill && !draw ? "Manca il permesso «Mostra sopra altre app» · tocca per darlo" : !Pill.usageGranted(this) ? "Spenta finché manca l'accesso ai dati di utilizzo" : "La pillola «18 min» dentro Instagram, solo oltre la soglia", pill, new Runnable() {
            public void run() {
                if (pill && !draw) { Pill.openOverlaySettings(SettingsActivity.this); return; }
                Changes.track(SettingsActivity.this, pill ? "Pillola del tempo spenta" : "Pillola del tempo accesa", new String[]{Pill.K_ON},
                        new Runnable() { public void run() { U.prefs(SettingsActivity.this).edit().putBoolean(Pill.K_ON, !pill).commit(); } },
                        new Runnable() { public void run() { render(); if (!pill && !Pill.canDraw(SettingsActivity.this)) Pill.openOverlaySettings(SettingsActivity.this); } });
            }
        });
        final boolean unlock = U.prefs(this).getBoolean(Sblocco.K_ON, false);
        toggle("Sblocchi senza scopo", "Al terzo sblocco in 10 minuti senza aprire niente ti chiede per cosa l'hai preso. Al massimo 3 volte al giorno, mai di notte", unlock, new Runnable() {
            public void run() {
                Changes.track(SettingsActivity.this, unlock ? "Domanda sugli sblocchi senza scopo spenta" : "Domanda sugli sblocchi senza scopo accesa", new String[]{Sblocco.K_ON},
                        new Runnable() { public void run() { U.prefs(SettingsActivity.this).edit().putBoolean(Sblocco.K_ON, !unlock).commit(); } },
                        new Runnable() { public void run() { render(); } });
            }
        });
        // 0.28 (Evolutiva 026): «La tua alternativa» sta qui, finché doomscrolling è acceso
        if (Impost.alternativeInDoom(Goals.on(this, Goals.DOOM))) alternative("Te la ricorda la pausa quando rispondi «Mi annoiavo», e di notte allo sblocco.");
        body.addView(U.label(this, "Altro"));
        row("Hai un timer su −minus in Benessere digitale?", "Android conta anche la home: toglilo da lì", "↗", new Runnable() {
            public void run() { Session.openWellbeing(SettingsActivity.this); }
        });
        note("−minus vede quanto tempo passi in ogni app e quando sblocchi il telefono, mai cosa fai dentro. Nessun dato d'uso esce dal telefono.");
    }

    // ---------- 202 · Meno interferenze sul sonno ----------

    private void sleep() {
        if (!(Goals.on(this, Goals.SLEEP) && Night.on(this))) {
            intro(Goals.SLEEP, "Dall'ora di staccare la home va in grigio e mostra domani; di notte uno sblocco mostra solo l'ora e la sveglia, e le app scelte restano frenate.",
                    "Due schermate, una settimana di prova.");
            return;
        }
        goalHeader(Goals.SLEEP, "Spegnendolo, la sera e la notte tornano come il resto del giorno");
        Intent q = new Intent(this, OnboardingActivity.class).putExtra("only", OnboardingActivity.SLEEP);
        // 0.16: una riga sola: sveglia e ora di staccare si scelgono insieme
        nav("Quando dormi", "Sveglia " + Notte.hhmm(Night.wakeMin(this)) + " · staccare alle " + Notte.hhmm(Night.offMin(this)), q, "›");
        int preMin = ((Night.offMin(this) - Serale.PREWARN_MIN) % 1440 + 1440) % 1440;
        nav("Avviso e consiglio della sera", (Sera.prewarnOn(this) ? "Preavviso alle " + Notte.hhmm(preMin) : "Senza preavviso")
                + (Sera.tipOn(this) ? " · consiglio della settimana" : ""), to(SeraActivity.class), "›");
        prefToggle("Modalità sera", "Grigio e domani in home", Night.K_EVENING, true, "Modalità sera accesa", "Modalità sera spenta");
        nav("Chi ti raggiunge di notte", Onboarding.alwaysCount(this) + " persone che contano", to(PeopleActivity.class), "›");
        StringBuilder na = new StringBuilder();
        for (String pk : Night.nightApps(this)) { if (na.length() > 0) na.append(", "); na.append(U.appLabel(this, pk)); }
        nav("App frenate di notte", na.length() == 0 ? "Nessuna" : na.toString(), selector(Scegli.NIGHT), "›");
        prefToggle("Mattino tranquillo", "Fino a " + Notte.MORNING_MIN + " minuti dopo la sveglia", Night.K_MORNING, true, "Mattino tranquillo acceso", "Mattino tranquillo spento");
        // 0.28 (Evolutiva 026): se doomscrolling è spento, «La tua alternativa» sta qui
        if (Impost.alternativeInSleep(Goals.on(this, Goals.DOOM), Goals.on(this, Goals.SLEEP) && Night.on(this))) alternative(null);
        row("Scala di grigi di Android", "Apri Modalità Riposo · orari " + Notte.hhmm(Night.offMin(this)) + " – " + Notte.hhmm(Night.wakeMin(this)), "↗", new Runnable() {
            public void run() { Session.openWellbeing(SettingsActivity.this); }
        });
        nav("Rapporto della settimana", "Com'è andata la prova", to(NightReportActivity.class), "›");
        note("Se cambi la sveglia, ricordati di aggiornare anche gli orari della Modalità Riposo di Android.");
    }

    static String hours(int min) {
        return min % 60 == 0 ? String.valueOf(min / 60) : (min / 60) + "½";
    }

    // 0.18: la pagina «Permessi» non c'è più: quelli che mancano sono in Da completare, gli altri si tolgono da Android

    // ---------- Da completare ----------

    private void todo() {
        List<String[]> t = Onboarding.todo(this);
        if (t.isEmpty()) { intro("Niente da completare: −minus ha tutto quello che serve agli obiettivi accesi."); return; }
        intro("Ogni schermata saltata e ogni permesso mancante, della base e degli obiettivi accesi.");
        for (final String[] x : t)
            row(x[1], x[2] == null ? "Configurazione" : Goals.name(x[2]), "Fai ora ›", new Runnable() { public void run() { Onboarding.fix(SettingsActivity.this, x[0]); } });
    }

    // ---------- Altro ----------

    private void more() {
        // 0.28 (Evolutiva 026): «Da completare», «Segnala un problema» e «Rifai la configurazione» sono nella radice
        nav("Modifiche recenti", "Le ultime scelte, per tornare indietro", new Intent(this, ChangesActivity.class), "›");
        nav("Registro per la beta", Beta.on(this) ? "Acceso · " + Registro.days(Beta.log(this)) + " giorni · " + Beta.code(this) : "Spento · solo per chi partecipa alla beta",
                new Intent(this, BetaActivity.class), "›");
        row("Cosa vede −minus", "Le ultime notifiche di chat arrivate e dove sono finite", "›", new Runnable() { public void run() { showLog(); } });
        // 0.29: una copia di task e scelte in un file, senza rete né permessi
        row("Esporta task e scelte", "In un file sul telefono, per tenerne una copia", "›", new Runnable() { public void run() { Copia.askExport(SettingsActivity.this); } });
        row("Importa una copia", "Sostituisce task e scelte di oggi", "›", new Runnable() { public void run() { Copia.askImport(SettingsActivity.this); } });
        body.addView(new View(this), new LinearLayout.LayoutParams(1, U.dp(this, 90)));
    }

    @Override
    protected void onActivityResult(int req, int res, android.content.Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final android.net.Uri uri = data.getData();
        if (req == Copia.REQ_EXPORT) {
            U.toast(this, Copia.write(this, uri) ? "Copia salvata" : "La copia non si è salvata: riprova");
        } else if (req == Copia.REQ_IMPORT) {
            final String text = Copia.read(this, uri);
            if (text == null) { U.toast(this, "Non riesco a leggere il file"); return; }
            U.show(U.dlg(this).setTitle("Importare questa copia?")
                    .setMessage("Task e scelte di oggi vengono sostituiti da quelli del file.")
                    .setPositiveButton("Importa", new android.content.DialogInterface.OnClickListener() {
                        public void onClick(android.content.DialogInterface d, int w) {
                            int n = Copia.restore(SettingsActivity.this, text);
                            if (n < 0) { U.toast(SettingsActivity.this, "Questo file non è una copia di −minus"); return; }
                            U.applyTheme(SettingsActivity.this);
                            U.toast(SettingsActivity.this, "Copia importata");
                            recreate();
                        }
                    })
                    .setNegativeButton("Annulla", null));
        }
    }

    /** 0.6.2: per capire se una chat arriva a Essenziale (se non c'è qui, Android o l'app non la notificano). 0.16: senza la riga del barometro. */
    private void showLog() { showLog(""); }

    private void showLog(String head) {
        StringBuilder b = new StringBuilder(head);
        b.append("Icone delle app salvate: ").append(AppIcons.count(this)).append(" (arrivano con la prima notifica di ogni app).\n\n");
        for (String[] r : U.rows(U.prefs(this).getString(FilterService.K_LOG, ""))) {
            if (r.length < 5) continue;
            long t = 0;
            try { t = Long.parseLong(r[0]); } catch (Exception ignored) {}
            b.append(Changes.when(t)).append("  ·  ").append(r[1]).append("\n").append(r[2]).append(" (").append(r[3]).append(") → ").append(r[4]).append("\n\n");
        }
        if (b.length() == 0) b.append(U.listenerEnabled(this) ? "Ancora nessuna notifica di chat da quando hai aggiornato." : "L'accesso alle notifiche è spento: −minus non vede niente.");
        b.append("Se una chat non compare qui, la notifica non arriva proprio: è disattivata o silenziata in WhatsApp o Telegram, o nelle impostazioni di Android.");
        U.dlg(this).setTitle(U.brand("Cosa vede −minus")).setMessage(b.toString()).setPositiveButton("Ok", null).show();
    }

    /** 0.18: «4 contatti e 1 gruppo passano sempre · 2 aperte ora»: lo stato di adesso. */
    private String contactsSummary() {
        int people = Onboarding.alwaysCount(this), groups = 0;
        for (String[] g : U.rows(U.prefs(this).getString(U.K_GROUPS, ""))) if (g.length >= 2 && "sempre".equals(g[1])) groups++;
        int open = Convs.openMap(this).size();
        StringBuilder b = new StringBuilder();
        if (people + groups == 0) b.append("Nessun preferito");
        else {
            if (people > 0) b.append(people).append(people == 1 ? " contatto" : " contatti");
            if (groups > 0) b.append(people > 0 ? " e " : "").append(groups).append(groups == 1 ? " gruppo" : " gruppi");
            b.append(people + groups == 1 ? " preferito" : " preferiti");
        }
        if (open > 0) b.append(" · ").append(open).append(open == 1 ? " aperta ora" : " aperte ora");
        return b.toString();
    }

    /** 0.7: la lista di persone e gruppi (era Conversazioni). 0.18 (Evolutiva 009): «Contatti e gruppi», con i tab. */
    static Intent peopleIntent(android.content.Context c, String back) {
        return ContattiGruppiActivity.intent(c, back); // 0.28.1 (Evolutiva 028): una pagina sola, uguale da Impostazioni, dalla ricerca e dal primo avvio
    }

    // ---------- Pezzi ----------

    private Intent selector(int kind) {
        return SelectorActivity.intent(this, kind, area >= 0 ? TITLES[area] : null);
    }

    private Intent to(Class<?> c) {
        Intent i = new Intent(this, c);
        if (area >= 0) i.putExtra("back", TITLES[area]);
        return i;
    }

    private void intro(String s) {
        TextView t = U.text(this, s, 14, U.MUTED, false);
        t.setPadding(0, 0, 0, U.dp(this, 6));
        body.addView(t);
    }

    private void note(String s) {
        TextView t = U.text(this, s, 13, U.MUTED, false);
        t.setPadding(0, U.dp(this, 14), 0, U.dp(this, 12));
        body.addView(t);
    }

    private TextView button(String s) {
        TextView t = U.text(this, s, 15, U.INK, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(U.dp(this, 48));
        PressB.pill(t, U.BG, U.BORDER, 24); // 0.21: pillola con il bordo tenue, anello di 8 dp
        return t;
    }

    private void nav(String title, String sub, final Intent target, String right) {
        row(title, sub, right, new Runnable() { public void run() { startActivity(target); } });
    }

    private void row(String title, String sub, String right, final Runnable action) {
        LinearLayout r = U.row(this);
        // 0.30 (ListRow del design system): 56 dp a una linea, 72 a due; in coda il valore in ink-muted e la freccia vera
        r.setMinimumHeight(U.dp(this, sub == null ? 56 : 72));
        r.setPadding(0, U.dp(this, 8), 0, U.dp(this, 8));
        PressB.row(r); // 0.21: fondo più scuro, almeno 240 ms (nel tema scuro, il colore pieno dei riquadri)
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, title, 16, U.INK, false));
        if (sub != null) tx.addView(U.text(this, sub, 14, U.MUTED, false));
        r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) {
            boolean opens = right.trim().endsWith("›");
            String value = M.noArrow(right).trim();
            // un'azione da fare («Attiva», «Concedi», «Fai ora») resta in grassetto ink; un valore è in ink-muted
            boolean act = opens && (value.equals("Attiva") || value.equals("Concedi") || value.equals("Fai ora"));
            if (value.length() > 0) {
                TextView rt = U.text(this, value, 15, act ? U.INK : U.MUTED, act);
                rt.setPadding(U.dp(this, 8), 0, 0, 0);
                r.addView(rt);
            }
            if (opens) {
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(U.dp(this, 24), U.dp(this, 24));
                clp.leftMargin = U.dp(this, value.length() > 0 ? 4 : 8);
                r.addView(M.chevron(this), clp);
            }
        }
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { action.run(); } });
        body.addView(r, U.full());
        body.addView(M.rowDivider(this));
    }

    /** 0.12: interruttore legato a una preferenza, con «Annulla». */
    private void prefToggle(String title, String sub, final String key, boolean def, final String onMsg, final String offMsg) {
        final boolean on = U.prefs(this).getBoolean(key, def);
        toggle(title, sub, on, "pref:" + key, new Runnable() {
            public void run() {
                Changes.track(SettingsActivity.this, on ? offMsg : onMsg, new String[]{key},
                        new Runnable() { public void run() { U.prefs(SettingsActivity.this).edit().putBoolean(key, !on).commit(); } },
                        new Runnable() { public void run() { render(); } });
            }
        });
    }

    /** 0.12: durata della pausa, 4, 6 o 8 secondi. */
    private void pauseLength() {
        LinearLayout r = U.col(this);
        r.setPadding(0, U.dp(this, 10), 0, U.dp(this, 12));
        r.addView(U.text(this, "Durata della pausa", 16, U.INK, false));
        r.addView(U.text(this, "Prima di aprire un'app con la pausa. Pausa e scopo non ha attesa: chiede solo per cosa", 13, U.MUTED, false));
        final int cur = U.pauseSeconds(this);
        LinearLayout seg = U.row(this);
        seg.setBackground(U.box(this, U.SURFACE, U.BORDER, 10));
        seg.setPadding(U.dp(this, 1), U.dp(this, 1), U.dp(this, 1), U.dp(this, 1));
        for (final int sec : new int[]{4, 6, 8}) {
            boolean sel = sec == cur;
            TextView t = U.text(this, sec + " secondi", 13, sel ? U.BG : U.INK, false);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(U.dp(this, 44));
            if (sel) M.chipOn(t, 9); else PressB.tabOff(t, U.SURFACE, 9); // 0.21: la scheda non scelta resta leggibile (testo INK) anche sullo scuro
            t.setContentDescription("Pausa di " + sec + " secondi" + (sel ? ", scelta" : ""));
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (sec == cur) return;
                    Changes.track(SettingsActivity.this, "Pausa di " + sec + " secondi", new String[]{U.K_PAUSE_SEC},
                            new Runnable() { public void run() { U.prefs(SettingsActivity.this).edit().putInt(U.K_PAUSE_SEC, sec).commit(); } },
                            new Runnable() { public void run() { render(); } });
                }
            });
            seg.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams lp = U.full();
        lp.topMargin = U.dp(this, 8);
        r.addView(seg, lp);
        body.addView(r, U.full());
        body.addView(M.rowDivider(this));
    }

    private void toggle(String title, String sub, boolean on, final Runnable action) { toggle(title, sub, on, title, action); }

    /** key: chi è questo interruttore, uguale prima e dopo il cambio (serve a far scorrere il pallino quando la pagina si ridisegna). */
    private void toggle(String title, String sub, boolean on, String key, final Runnable action) {
        LinearLayout r = U.row(this);
        r.setMinimumHeight(U.dp(this, 64));
        r.setPadding(0, U.dp(this, 8), 0, U.dp(this, 8));
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, title, 16, U.INK, on)); // 0.16: grassetto se acceso
        if (sub != null) tx.addView(U.text(this, sub, 13, U.MUTED, false));
        r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(U.toggle(this, on, "settings:" + key), new LinearLayout.LayoutParams(U.dp(this, 52), U.dp(this, 32)));
        r.setContentDescription(title + ", interruttore, " + (on ? "acceso" : "spento"));
        PressB.row(r); // 0.20: tutta la riga prende lo stato premuto; 0.21: almeno 240 ms
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Motion.scatto(v); action.run(); } }); // lo stesso scatto, acceso o spento
        body.addView(r, U.full());
        body.addView(M.rowDivider(this));
    }

    private void perm(String title, String sub, boolean done, final Runnable action) {
        row(title, sub, done ? "✓" : "Attiva ›", done ? new Runnable() { public void run() {} } : action);
    }
}
