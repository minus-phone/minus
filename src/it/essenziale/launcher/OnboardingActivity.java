package it.essenziale.launcher;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Configurazione guidata per obiettivi (0.14, wireframe 180–194). 0.28 (Evolutiva 025): flusso A, tutti gli obiettivi in
 * fila. «Di cosa hai bisogno?», poi La tua home, App, e per ogni obiettivo scelto i suoi passi (Contatti e Servizi, i due
 * permessi, App da inibire, Quando dormi), poi Pronto. Il contatore «Passo X di N» conta le schermate vere
 * ({@link Flusso}). I permessi di Android si chiedono una volta, nel passo che li usa; ciò che si salta o si nega finisce
 * in «Da completare», dentro Pronto.
 *
 * Extra: "goal" (dalle Impostazioni e dal promemoria «Prova un obiettivo»: solo i passi di quell'obiettivo, poi lo accende),
 * "only" (un solo passo, per esempio Quando dormi), "again" (Rifai la configurazione: da «Di cosa hai bisogno?» con le scelte di oggi).
 */
public class OnboardingActivity extends PageActivity {

    // 0.28: i passi sono quelli di Flusso (la numerazione cambia: «only» porta il numero del passo)
    static final int GOALS = Flusso.GOALS, HOME = Flusso.HOME, APP = Flusso.APP, PEOPLE = Flusso.PEOPLE, SERV = Flusso.SERV,
            PERMS = Flusso.PERMS, DOOM = Flusso.DOOM, SLEEP = Flusso.SLEEP, READY = Flusso.READY;

    // 0.29 (Evolutiva 029): i passi nuovi, dalla logica pura di Avvio
    static final int QUANTO = Avvio.QUANTO, PREFS = Avvio.PREFS, USAGE = Avvio.USAGE, PILL = Avvio.PILL;
    static final String K_LEVEL = "onb_livello", K_RESUME = "onb_resume", K_RESUME_IDX = "onb_resume_idx";

    private static final int REQ_CAL = 4, REQ_CONTACTS = 3;

    /** I sottotitoli brevi di «Di cosa hai bisogno?» (E025 · A1). */
    private static final String[] A1_SUBS = {"Ti raggiungono solo i preferiti.", "Prima di aprire certe app, una pausa.", "La sera il telefono si fa da parte."};

    private int[] path = {GOALS};
    private int idx = 0;
    private String onlyGoal;        // dalle Impostazioni: «Accendi»
    private boolean onlyStep;       // dalle Impostazioni: un solo passo
    private boolean again;          // Rifai la configurazione
    private final GuidaPerm guide = new GuidaPerm(); // 0.24: la guida «Android blocca questo permesso»
    private boolean splash = false, hadSplash = false; // 0.15 · 179: logo e promessa, solo al primo avvio
    private LinearLayout root, body, foot;
    private LogoView logo; // 0.13: una sola istanza, così l'animazione non riparte
    private final Set<String> chosenGoals = new LinkedHashSet<String>();
    private boolean simple = false;            // 0.29: «Per ora, solo un telefono più semplice», scelta come le altre
    private int level = Avvio.LEGGERO;         // 0.29: «Quanto vuoi staccare?»
    private int savedLevel = -1;               // il livello di prima (Rifai)
    private int sleepMinutes = -1;             // 0.29: «Ore di sonno» della sera

    // stato dei passi
    private boolean askedHome = false, askedCal = false;
    private int homeStage = 0;         // 1: aspetto la risposta della home di Android; 2: quella del calendario
    private boolean calOn = true;      // «Mostra i tuoi impegni»
    private boolean calSub = false;    // dopo il permesso: «I tuoi calendari» (D2)
    private boolean adoptPending = false;
    private List<String[]> portataCand;   // {pacchetto, nome, tipo}
    private List<String[]> portataSel;    // {pacchetto, nome}
    private Elenco elPortata, elServ, elDoom;
    private Set<String> servInitial;
    private final java.util.Map<String, Integer> doomLevel = new java.util.HashMap<String, Integer>();
    private ComboContatti combo;
    private boolean pillOn = true, overlayDenied = false, usageDenied = false;
    private boolean permsTried = false;
    private String altText = null;
    static final String K_CALLS = "onb_chiamate"; // 0.24: «Chiamate»: squillano solo chi conta (acceso di default)

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        running = true;
        Scegli.resetSession();
        onlyGoal = getIntent().getStringExtra("goal");
        int only = getIntent().getIntExtra("only", -1);
        again = getIntent().getBooleanExtra("again", false);
        if (onlyGoal != null) {
            chosenGoals.add(onlyGoal);
            path = goalSteps(onlyGoal);
        } else if (only >= 0) {
            onlyStep = true;
            path = new int[]{only};
        } else {
            // 0.28: nessun obiettivo preselezionato; rifatta, le scelte di oggi sono già spuntate (R1)
            if (U.prefs(this).contains(Onboarding.K_GOALS)) { for (String g : Goals.ALL) if (Goals.on(this, g)) chosenGoals.add(g); }
            else splash = hadSplash = true;
            savedLevel = U.prefs(this).getInt(K_LEVEL, -1);
            if (savedLevel >= 0) level = again ? savedLevel : savedLevel;
            // 0.29: una configurazione interrotta riparte dal passo esatto, con le scelte già fatte
            if (!again && U.prefs(this).contains(K_RESUME)) {
                int[] old = Avvio.load(U.prefs(this).getString(K_RESUME, ""));
                if (old.length > 1) {
                    splash = hadSplash = false;
                    path = buildPath();
                    idx = Math.max(1, Avvio.resumeIndex(old, U.prefs(this).getInt(K_RESUME_IDX, 1), path));
                }
            }
        }
        root = U.col(this);
        root.setBackgroundColor(U.BG);
        root.setPadding(0, U.dp(this, 16), 0, 0);
        ScrollView sv = new ScrollView(this);
        scroll = sv;
        body = U.col(this);
        body.setPadding(U.dp(this, 20), 0, U.dp(this, 20), U.dp(this, 12));
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        foot = U.col(this);
        // 0.24: il piede ha il fondo della pagina e un filo in alto: ciò che scorre non si vede mai sotto i pulsanti
        foot.setBackgroundColor(U.BG);
        foot.setPadding(U.dp(this, 20), 0, U.dp(this, 20), U.dp(this, 12));
        foot.setClipChildren(false);
        foot.setClipToPadding(false);
        root.setClipChildren(false);
        root.setClipToPadding(false);
        root.addView(foot, U.full());
        setContentView(root);
        // 0.28.1: con la tastiera aperta, nei passi con ricerca i pulsanti in basso si nascondono
        root.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            public void onGlobalLayout() {
                android.graphics.Rect r = new android.graphics.Rect();
                root.getWindowVisibleDisplayFrame(r);
                boolean kb = Flusso.keyboardOpen(root.getRootView().getHeight(), r.bottom - r.top);
                if (kb != keyboard) { keyboard = kb; footShow(); }
            }
        });
        prepare(); // dalle Impostazioni si parte già dal passo dell'obiettivo
    }

    @Override
    protected void onResume() {
        super.onResume();
        watching = null; // 0.13.5: sei tornata, non serve più riportarti qui
        if (guide.visible()) {
            // 0.24 (Evolutiva 018): la guida si accorge da sola del ritorno da Android; la catena NON riparte da qui
            int ev = guide.resume(U.listenerEnabled(this));
            if (ev == GuidaPerm.EV_OK) watcher.postDelayed(advanceGuide, GuidaPerm.ADVANCE_MS); // «Fatto, si continua» e dopo circa 1 s si va avanti
            render();
            return;
        }
        if (chain != null) { runChain(); return; } // 0.14: il permesso successivo, o il passo dopo
        if (homeStage == 1) { homeStage = 0; homeAfterHome(); return; } // 0.28: tornata dalle impostazioni Home di Android (prima di Android 10)
        if (homeStage == 2) return;                                     // aspetto il dialogo del calendario
        if (!splash && step() == READY) applySilenceNow();
        render(); // al ritorno dalle impostazioni di Android il passo mostra lo stato aggiornato
    }

    /** Passato circa un secondo dal via libera: la guida si chiude e la catena prosegue (Non disturbare), o si torna al passo. */
    private final Runnable advanceGuide = new Runnable() {
        public void run() {
            if (!guide.finish()) return;
            if (chain != null) runChain(); else render();
        }
    };

    /** 0.24: «Salta» e «Indietro» chiudono davvero la guida: niente istruzioni sotto il passo dopo, niente catena rimasta viva. */
    private void clearGuide() {
        guide.clear();
        chain = null;
        chainDone = null;
        watching = null;
        watcher.removeCallbacksAndMessages(null);
    }

    /** 0.13.5: aperta e non finita. La home la riporta davanti invece di ricominciare da capo. */
    static boolean running;

    static void bringBack(android.app.Activity from) {
        Intent i = new Intent(from, OnboardingActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        from.startActivity(i);
    }

    @Override
    public void finish() {
        running = false; // prima che la home riprenda, sennò la riporterebbe davanti
        if (Copia.trialActive(this)) Copia.endTrial(this); // 0.29: fine della prova da zero, torna tutto com'era
        super.finish();
    }

    /** La stella in rubrica ai preferiti; non durante «Prova il primo avvio da zero» (la rubrica non si tocca). */
    private void star() { if (!Copia.trialActive(this)) Stars.starAlways(this); }

    @Override
    protected void onDestroy() {
        running = false;
        watcher.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == Onboarding.REQ_HOME && homeStage == 1) { homeStage = 0; homeAfterHome(); return; } // 0.28: la finestra «app Home» è tornata
        render(); // 0.13.5: dalla finestra «app Home» si torna qui
    }

    // ---------- 0.13.5: ritorno automatico dalle impostazioni di Android ----------

    interface Check { boolean ok(); }

    private Check watching;
    private final android.os.Handler watcher = new android.os.Handler();

    /**
     * Apre una pagina di Android e, appena il permesso risulta concesso, riporta alla configurazione:
     * niente più «torna con Indietro». Se Android non lo permette, resta il ritorno con Indietro.
     */
    private void openAndWatch(Runnable open, final Check c) {
        watching = c;
        final long until = System.currentTimeMillis() + 3 * 60 * 1000L;
        open.run();
        watcher.removeCallbacksAndMessages(null);
        watcher.postDelayed(new Runnable() {
            public void run() {
                if (watching != c || System.currentTimeMillis() > until) return;
                boolean ok = false;
                try { ok = c.ok(); } catch (Exception ignored) {}
                if (ok) {
                    watching = null;
                    Intent i = new Intent(OnboardingActivity.this, OnboardingActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    try { startActivity(i); } catch (Exception ignored) {}
                } else watcher.postDelayed(this, 600);
            }
        }, 800);
    }

    // ---------- 0.14: i permessi chiesti con Avanti, uno dopo l'altro ----------

    static final class Perm {
        final String key; final Check ok; final Runnable open;
        Perm(String key, Check ok, Runnable open) { this.key = key; this.ok = ok; this.open = open; }
    }

    private List<Perm> chain;
    private Runnable chainDone;
    private final Set<String> asked = new java.util.HashSet<String>();

    /** Chiede, uno alla volta, i permessi che mancano; poi va avanti. Chi torna senza concederlo prosegue. */
    private void askThen(List<Perm> perms, Runnable then) {
        chain = perms;
        chainDone = then;
        runChain();
    }

    private void runChain() {
        if (chain == null) return;
        for (final Perm p : chain) {
            boolean ok = false;
            try { ok = p.ok.ok(); } catch (Exception ignored) {}
            // 0.24: tornata senza il permesso delle notifiche, con l'app da APK (interruttore grigio): resta la guida, e la catena
            // NON passa a Non disturbare finché le notifiche non sono accese o la guida non è chiusa («Salta», «Indietro»)
            int what = GuidaPerm.chain(ok, asked.contains(p.key), "notifiche".equals(p.key) && maybeRestricted(), false);
            if (what == GuidaPerm.NEXT) continue;
            if (what == GuidaPerm.GUIDE) {
                if (!guide.visible()) guide.open();
                showStep();
                return;
            }
            asked.add(p.key);
            openAndWatch(p.open, p.ok);
            return;
        }
        Runnable r = chainDone;
        chain = null;
        chainDone = null;
        if (r != null) r.run(); else render();
    }

    private Perm listenerPerm() {
        return new Perm("notifiche", new Check() { public boolean ok() { return U.listenerEnabled(OnboardingActivity.this); } },
                new Runnable() { public void run() { Onboarding.openListenerSettings(OnboardingActivity.this); } });
    }

    private Perm policyPerm() {
        return new Perm("silenzio", new Check() { public boolean ok() { return Onboarding.policy(OnboardingActivity.this); } },
                new Runnable() { public void run() { Onboarding.openPolicySettings(OnboardingActivity.this); } });
    }

    private Perm usagePerm() {
        return new Perm("utilizzo", new Check() { public boolean ok() { return Pill.usageGranted(OnboardingActivity.this); } },
                new Runnable() { public void run() { Pill.openUsageSettings(OnboardingActivity.this); } });
    }

    private Perm overlayPerm() {
        return new Perm("sopra", new Check() { public boolean ok() { return Pill.canDraw(OnboardingActivity.this); } },
                new Runnable() { public void run() { Pill.openOverlaySettings(OnboardingActivity.this); } });
    }

    /** Su Android 13+ le app installate fuori dal Play Store hanno l'interruttore delle notifiche grigio. */
    private boolean maybeRestricted() {
        if (Build.VERSION.SDK_INT < 33) return false;
        try {
            String inst = getPackageManager().getInstallerPackageName(getPackageName());
            return !"com.android.vending".equals(inst);
        } catch (Exception e) { return true; }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == REQ_CAL && homeStage == 2) { // 0.28: il calendario chiesto da «La tua home»
            homeStage = 0;
            if (U.hasCalendar(this)) homeAfterCal(); else render(); // negato: V2_home_nocal, si resta qui
            return;
        }
        if (code == REQ_CONTACTS) {
            maybeAdoptStars();
            if (combo != null) combo.reload();
        }
        render();
    }

    @Override
    public void onBackPressed() { back(); }

    private int step() { return path[Math.min(idx, path.length - 1)]; }

    private ScrollView scroll;
    private TextView stepTitle; // il titolo del passo mostrato: lì va il focus di TalkBack quando il passo cambia

    /**
     * 0.20 (Evolutiva 016): un passo nuovo (Avanti, Indietro, Salta) parte sempre dall'alto, senza animazione, e il
     * focus di TalkBack va al titolo del passo. Gli aggiornamenti dello stesso passo (render) non spostano niente.
     */
    private void showStep() {
        saveResume();
        if (scroll != null) scroll.scrollTo(0, 0);
        render();
        if (scroll != null) scroll.scrollTo(0, 0); // render rifà il contenuto: ancora in cima
        final View f = stepTitle != null ? stepTitle : body;
        f.post(new Runnable() {
            public void run() {
                if (scroll != null) scroll.scrollTo(0, 0);
                f.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
                android.view.accessibility.AccessibilityManager am = (android.view.accessibility.AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
                if (am != null && am.isEnabled()) f.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            }
        });
    }

    // ---------- Percorso ----------

    private static int goalIndex(String g) {
        for (int i = 0; i < Goals.ALL.length; i++) if (Goals.ALL[i].equals(g)) return i;
        return -1;
    }

    /** I passi di un solo obiettivo (dalle Impostazioni e dal promemoria «Prova un obiettivo»). */
    private int[] goalSteps(String g) { return Flusso.goalSteps(goalIndex(g), Onboarding.permsMissing(this)); }

    /** Il percorso intero per gli obiettivi scelti: lo ricalcola con i permessi com'è adesso (la schermata dei due permessi, solo se ne manca uno). */
    private int[] buildPath() {
        // 0.29 (Evolutiva 029): il percorso dipende anche dal livello; Notifiche (PERMS) si toglie in next() se i permessi ci sono
        return Avvio.steps(chosenGoals.contains(Goals.NOTIF), chosenGoals.contains(Goals.DOOM), chosenGoals.contains(Goals.SLEEP),
                level == Avvio.DA_TE ? Avvio.CONFIGURA : level, Pill.usageGranted(this), Pill.canDraw(this));
    }

    /** 0.29: dove ripartire se la configurazione si interrompe (a ogni passo mostrato). */
    private void saveResume() {
        if (onlyGoal != null || onlyStep || again || splash || idx < 1) return; // Rifai abbandonato: la configurazione c'è già
        U.prefs(this).edit().putString(K_RESUME, Avvio.save(path)).putInt(K_RESUME_IDX, idx).apply();
    }

    static void clearResume(android.content.Context c) {
        U.prefs(c).edit().remove(K_RESUME).remove(K_RESUME_IDX).apply();
    }

    /** 0.29: la configurazione è a metà (per la scheda in home e «riprendi» nella ricerca). */
    static boolean halfway(android.content.Context c) { return U.prefs(c).contains(K_RESUME); }

    /** «15 di 19», per la scheda in home. */
    static String halfwayProgress(android.content.Context c) {
        int[] p = Avvio.load(U.prefs(c).getString(K_RESUME, ""));
        return p.length == 0 ? "" : Avvio.progress(p, U.prefs(c).getInt(K_RESUME_IDX, 1));
    }

    /** «Finisci dopo»: la home funziona già; il resto si riprende dalla scheda in home o da «riprendi» nella ricerca. */
    private void finishLater() {
        saveResume();
        applySilenceNow();
        U.prefs(this).edit().putInt(K_LEVEL, level).apply();
        Onboarding.finish(this, "obiettivi");
        finish();
    }

    private static int indexOf(int[] a, int s) {
        for (int i = 0; i < a.length; i++) if (a[i] == s) return i;
        return -1;
    }

    private static int[] without(int[] a, int s) {
        int[] out = new int[a.length - 1];
        int n = 0;
        for (int x : a) if (x != s) out[n++] = x;
        return out;
    }

    private void next() {
        calSub = false;
        usageDenied = false;
        int s = step();
        if (s == PEOPLE) star(); // 0.24: chi conta prende la stella in rubrica
        if (onlyStep) { finish(); return; }
        if (idx >= path.length - 1) { endFlow(); return; }
        if (s == QUANTO && onlyGoal == null) {
            U.prefs(this).edit().putInt(K_LEVEL, level).apply();
            path = buildPath();
            idx = indexOf(path, QUANTO);
            boolean contacts = Avvio.needsContacts(chosenGoals.contains(Goals.NOTIF), chosenGoals.contains(Goals.SLEEP), level == Avvio.DA_TE ? Avvio.CONFIGURA : level);
            if (contacts && !Onboarding.hasContacts(this)) askContactsOnce(); // subito dopo il livello
        }
        int pi = indexOf(path, PERMS);
        if (onlyGoal == null && (pi < 0 || idx < pi)) {
            // prima dei due permessi il percorso si rifà: se nel frattempo li hai dati da Android, la schermata non c'è più
            int[] np = buildPath();
            int at = indexOf(np, s);
            if (at >= 0) { path = np; idx = at; }
        }
        idx++;
        if (idx < path.length && path[idx] == PERMS && !Onboarding.permsMissing(this)) {
            path = without(path, PERMS); // dati tutti e due: la schermata non si vede e non si conta
            if (idx >= path.length) { endFlow(); return; }
        }
        prepare();
        showStep();
    }

    /** Fine dei passi: dalle Impostazioni l'obiettivo si accende e si torna lì; il percorso intero finisce in Pronto, che chiude da sé. */
    private void endFlow() {
        if (onlyGoal != null) {
            Goals.set(this, onlyGoal, true);
            Changes.record(this, Goals.name(onlyGoal) + " acceso", new String[]{Onboarding.K_GOALS});
        }
        finish();
    }

    private void back() {
        // 0.24: la guida si chiude del tutto (niente catena che riparte e apre Non disturbare)
        if (guide.visible()) { clearGuide(); showStep(); return; }
        if (calSub) { calSub = false; showStep(); return; }
        usageDenied = false;
        if (idx == 0 && hadSplash && !splash) { splash = true; showStep(); return; } // da A1 si torna allo splash
        if (idx == 0) { finish(); return; }
        if (step() == PEOPLE) star();
        idx--;
        showStep();
    }

    private void skip() {
        clearGuide(); // 0.24: «Salta» azzera la guida e la catena dei permessi, sempre
        int s = step();
        // 0.28: «Salta» va avanti senza salvare il passo, che resta in «Da completare»
        if (s == APP) Onboarding.seen(this, "portata_saltata");
        if (s == SERV) Onboarding.seen(this, "servizi_saltato");
        if (s == DOOM) Onboarding.seen(this, "doom_saltato");
        next();
    }

    /** Dove ci si ferma «Salta»: solo dove il design lo mostra (App, Servizi, App da inibire). */
    private boolean canSkip(int s) { return !onlyStep && (s == APP || s == SERV || s == DOOM); }

    /**
     * Prima di mostrare un passo, ciò che serve: il permesso Contatti si chiede appena si apre «Contatti» (una volta).
     */
    private void prepare() {
        int s = step();
        if (s == PREFS) {
            adoptPending = !U.prefs(this).contains(U.K_CONTACTS);
            maybeAdoptStars();
            if (portataSel == null) loadPortata();
        }
        if (s == PEOPLE) {
            adoptPending = !U.prefs(this).contains(U.K_CONTACTS); // gli scelti partono dalle stelle in rubrica, solo la prima volta
            askContactsOnce();
            maybeAdoptStars();
        }
        if (s == APP || s == SERV || s == DOOM) {
            Elenco e = s == APP ? elPortata : s == SERV ? elServ : elDoom;
            if (e != null) e.clearQuery();
        }
    }

    private void maybeAdoptStars() {
        if (adoptPending && Onboarding.hasContacts(this)) {
            adoptPending = false;
            Changes.record(this, "Preferiti dalla rubrica", new String[]{U.K_CONTACTS});
            ComboContatti.adoptStars(this);
        }
    }

    /** Il permesso Contatti (lettura e modifica, per la stella), una volta, aprendo «Contatti». */
    private void askContactsOnce() {
        if (!Onboarding.hasContacts(this)) {
            U.prefs(this).edit().putBoolean("asked_" + android.Manifest.permission.READ_CONTACTS, true).apply();
            requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.WRITE_CONTACTS}, REQ_CONTACTS);
        } else if (!Stars.canWrite(this) && !U.prefs(this).getBoolean("asked_" + android.Manifest.permission.WRITE_CONTACTS, false)) {
            U.prefs(this).edit().putBoolean("asked_" + android.Manifest.permission.WRITE_CONTACTS, true).apply();
            requestPermissions(new String[]{android.Manifest.permission.WRITE_CONTACTS}, REQ_CONTACTS);
        }
    }

    /** «Collega la rubrica ›»: il dialogo di Android se si può ancora chiedere, altrimenti Info app. */
    private void grantContacts() {
        if (contactsForever()) { Onboarding.openAppInfo(this); return; }
        U.prefs(this).edit().putBoolean("asked_" + android.Manifest.permission.READ_CONTACTS, true).apply();
        requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.WRITE_CONTACTS}, REQ_CONTACTS);
    }

    /** Negato due volte: Android non chiede più (V4_persempre). */
    private boolean contactsForever() {
        return !Onboarding.hasContacts(this) && U.prefs(this).getBoolean("asked_" + android.Manifest.permission.READ_CONTACTS, false)
                && !shouldShowRequestPermissionRationale(android.Manifest.permission.READ_CONTACTS);
    }

    static boolean isVideo(U.AppInfo a) {
        return Proposte.isVideo(a.label, a.pkg, a.category);
    }

    // ---------------------------------------------------------------------

    private boolean keyboard = false; // 0.28.1: la tastiera è aperta

    /** 0.28.1: il piede (‹ e «Avanti») si nasconde con la tastiera aperta, nei passi con ricerca. */
    private void footShow() {
        boolean search = !splash && !guide.visible() && Flusso.hasSearch(step());
        foot.setVisibility(Flusso.footVisible(search, keyboard) ? View.VISIBLE : View.GONE);
    }

    private void render() {
        footShow();
        stepTitle = null;
        body.removeAllViews();
        foot.removeAllViews();
        footDivider();
        if (splash) { splash(); return; }
        if (guide.visible()) { header(); restrictedGuide(); return; }
        int s = step();
        if (s != GOALS) header();
        switch (s) {
            case GOALS: goals(); break;
            case HOME: if (calSub) calendars(); else home(); break;
            case APP: app(); break;
            case PEOPLE: people(); break;
            case SERV: serv(); break;
            case PERMS: perms(); break;
            case DOOM: doom(); break;
            case SLEEP: sleep(); break;
            case QUANTO: quanto(); break;
            case PREFS: prefs(); break;
            case USAGE: usage(); break;
            case PILL: pillStep(); break;
            default: ready();
        }
    }

    /** «Salta»: sempre in alto a destra, dove il design lo mostra. */
    private TextView skipLink() {
        TextView skip = U.text(this, "Salta", 13, U.MUTED, false);
        skip.setPaintFlags(skip.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        skip.setGravity(Gravity.CENTER);
        skip.setMinHeight(U.dp(this, 48));
        skip.setMinWidth(U.dp(this, 64));
        skip.setPadding(U.dp(this, 12), U.dp(this, 8), U.dp(this, 12), U.dp(this, 8));
        skip.setContentDescription("Salta");
        M.textButton(skip); // 0.30 (design system): pulsante testo
        return skip;
    }

    /**
     * 0.28 (Evolutiva 025): «Passo 2 di 8 · Preferiti» (il nome in grassetto), «Salta» a destra dove c'è, la barra a segmenti
     * (tanti quanti i passi) e, nel gruppo Preferiti, il sottocontatore «1 di 3 · App». Pronto dice «Fatto».
     */
    private void header() {
        if (onlyGoal == null && !onlyStep) { header029(); return; }
        // 0.31: dalle Impostazioni la freccia sta in alto, come in tutte le pagine di Impostazioni (non più ‹ nel piede)
        android.widget.ImageView up = Ic.view(this, "ic_indietro", U.INK, 24);
        if (up != null) {
            int bp = U.dp(this, (Tokens.TOUCH_MIN - 24) / 2f);
            up.setPadding(bp, bp, bp, bp);
            up.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            up.setContentDescription(idx == 0 ? "Torna a Impostazioni" : "Indietro");
            up.setClickable(true);
            up.setFocusable(true);
            Press.icon(up, null);
            up.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { back(); } });
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(U.dp(this, Tokens.TOUCH_MIN), U.dp(this, Tokens.TOUCH_MIN));
            ulp.leftMargin = -U.dp(this, 12);
            ulp.bottomMargin = U.dp(this, 4);
            body.addView(up, ulp);
        }
        int s = step();
        String group = Flusso.group(path, s);
        LinearLayout h = U.row(this);
        h.setMinimumHeight(U.dp(this, 40));
        TextView t = U.text(this, "", 13, U.MUTED, false);
        String text;
        boolean single = onlyStep || (onlyGoal != null && path.length == 1); // un solo passo: il nome dell'obiettivo, senza «Passo 1 di 1»
        if (single) text = "<b>" + android.text.Html.escapeHtml(group == null ? Flusso.stepName(s) : group) + "</b>";
        else {
            text = android.text.Html.escapeHtml(Flusso.counter(path, idx));
            if (group != null) text += " · <b>" + android.text.Html.escapeHtml(group) + "</b>";
        }
        t.setText(android.text.Html.fromHtml(text));
        h.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (canSkip(s)) {
            TextView skip = skipLink();
            skip.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { skip(); } });
            h.addView(skip);
        }
        body.addView(h, U.full());
        if (single) { body.addView(new View(this), new LinearLayout.LayoutParams(1, U.dp(this, 10))); return; }
        int total = Math.max(1, Flusso.count(path)), pos = s == READY ? total : Math.max(1, Flusso.position(path, idx));
        LinearLayout bar = U.row(this);
        for (int i = 0; i < total; i++) {
            View seg = new View(this);
            seg.setBackground(U.box(this, i < pos ? U.INK : U.TRACK_OFF, 0, 2));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, U.dp(this, 3), 1f);
            if (i < total - 1) lp.rightMargin = U.dp(this, 3);
            bar.addView(seg, lp);
        }
        LinearLayout.LayoutParams blp = U.full();
        blp.bottomMargin = U.dp(this, 14);
        body.addView(bar, blp);
        int[] sp = Flusso.subPos(path, s);
        if (sp != null) {
            LinearLayout r = U.row(this);
            r.setPadding(0, 0, 0, U.dp(this, 8));
            for (int i = 1; i <= sp[1]; i++) {
                View d = new View(this);
                d.setBackground(U.box(this, i <= sp[0] ? U.INK : U.TRACK_OFF, 0, 2));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(U.dp(this, 20), U.dp(this, 3));
                lp.rightMargin = U.dp(this, 4);
                r.addView(d, lp);
            }
            TextView st = U.text(this, Flusso.subCounter(path, s), 13, U.MUTED, false);
            st.setPadding(U.dp(this, 8), 0, 0, 0);
            r.addView(st);
            r.setContentDescription(Flusso.subCounter(path, s));
            body.addView(r, U.full());
        }
    }

    /** 0.29 (Evolutiva 029): una barra continua che dice quanto manca e, dal passo 3, «Finisci dopo». */
    private void header029() {
        int total = Math.max(1, Avvio.count(path)), pos = step() == READY ? total : Math.max(1, Flusso.position(path, idx));
        LinearLayout h = U.row(this);
        h.setMinimumHeight(U.dp(this, Tokens.TOUCH_MIN));
        android.widget.FrameLayout track = new android.widget.FrameLayout(this);
        track.setBackground(U.box(this, U.LINE, 0, 2));
        View fill = new View(this);
        fill.setBackground(U.box(this, U.INK, 0, 2));
        track.addView(fill, new android.widget.FrameLayout.LayoutParams(0, U.dp(this, 4)));
        final View ff = fill;
        final float frac = pos / (float) total;
        track.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                int w = Math.round((r - l) * frac);
                if (ff.getLayoutParams().width != w) { ff.getLayoutParams().width = w; ff.requestLayout(); }
            }
        });
        track.setContentDescription("Passo " + pos + " di " + total);
        track.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        h.addView(track, new LinearLayout.LayoutParams(0, U.dp(this, 4), 1f));
        if (Avvio.canFinishLater(path, idx) && !again) {
            TextView later = skipLink();
            later.setText("Finisci dopo");
            later.setContentDescription("Finisci dopo: la home funziona già, il resto lo riprendi quando vuoi");
            later.setTextColor(U.INK);
            later.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finishLater(); } });
            h.addView(later);
        } else if (canSkip(step())) {
            TextView skip = skipLink();
            skip.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { skip(); } });
            h.addView(skip);
        }
        LinearLayout.LayoutParams hlp = U.full();
        hlp.bottomMargin = U.dp(this, 16);
        body.addView(h, hlp);
    }

    private void title(String s) {
        TextView t = U.title(this, s, 28, U.INK);
        t.setPadding(0, U.dp(this, 4), 0, U.dp(this, 8));
        if (stepTitle == null) stepTitle = t;
        body.addView(t);
    }

    private void sub(String s) {
        TextView t = U.text(this, s, 15, U.MUTED, false);
        t.setPadding(0, 0, 0, U.dp(this, 14));
        body.addView(t);
    }

    private void note(String s) {
        TextView t = U.text(this, s, 13, U.MUTED, false);
        t.setPadding(U.dp(this, 4), U.dp(this, 6), 0, U.dp(this, 10));
        foot.addView(t);
    }

    /** 0.28.1: la nota dei passi con ricerca scorre sotto la lista, insieme al contenuto (non resta fissa in basso). */
    private void noteBody(String s) {
        TextView t = U.text(this, s, 13, U.MUTED, false);
        t.setPadding(U.dp(this, 4), U.dp(this, 6), 0, U.dp(this, 10));
        body.addView(t);
    }

    /** Il filo sottile in cima al piede (0.24). */
    private void footDivider() {
        View d = new View(this);
        d.setBackgroundColor(U.LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, U.dp(this, 1)));
        lp.leftMargin = -U.dp(this, 20);
        lp.rightMargin = -U.dp(this, 20);
        lp.bottomMargin = U.dp(this, 10);
        foot.addView(d, lp);
    }

    private void primary(String s, final Runnable r) { primary(s, r, true); }

    /**
     * 0.24: il piede di tutte le schermate, una riga: «‹» (circa un quarto, «Indietro») a sinistra e il pulsante pieno
     * (circa tre quarti) a destra. Altezze di 52 dp; il piede ha il fondo della pagina e un filo in alto.
     */
    private void primary(String s, final Runnable r, boolean withBack) {
        if (withBack && onlyGoal == null && !onlyStep) footRow("‹", "Indietro", new Runnable() { public void run() { back(); } }, 26, 1f, s, r, true);
        else footRow(null, null, null, 0, 0, s, r, true);
    }

    /** Il piede con un pulsante a sinistra (‹ o «Annulla») e il pulsante pieno; {@code enabled} falso = grigio, non si tocca. */
    private void footRow(String left, String leftDesc, final Runnable leftAction, float leftSp, float leftWeight, String s, final Runnable r, boolean enabled) {
        LinearLayout row = U.row(this);
        if (left != null) {
            View b;
            android.widget.ImageView ic = "‹".equals(left) ? Ic.view(this, "ic_indietro", U.INK, 24) : null;
            if (ic != null) { // 0.29: «Indietro» è l'icona, non il carattere
                ic.setScaleType(android.widget.ImageView.ScaleType.CENTER);
                b = ic;
            } else {
                TextView bt = U.text(this, left, leftSp, U.INK, true);
                bt.setGravity(Gravity.CENTER);
                bt.setMinHeight(U.dp(this, Tokens.BUTTON_H));
                bt.setIncludeFontPadding(false);
                b = bt;
            }
            b.setContentDescription(leftDesc);
            M.tonal(b, 26); // 0.29: il secondario è tonale
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { leftAction.run(); } });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, U.dp(this, 52), leftWeight);
            blp.rightMargin = U.dp(this, 10);
            row.addView(b, blp);
        }
        TextView t = U.text(this, s, 16, enabled ? U.BG : U.MUTED, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(U.dp(this, 52));
        if (enabled) {
            Press.primary(t, U.INK, 26);
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        } else {
            t.setBackground(U.box(this, U.LINE, 0, 26));
            t.setContentDescription(s + ", non disponibile");
        }
        row.addView(t, new LinearLayout.LayoutParams(0, U.dp(this, 52), left == null ? 4f : 4f - leftWeight));
        foot.addView(row, U.full());
    }

    /** Riga con titolo, sottotitolo e, a destra, un interruttore o un testo. */
    private void line(String title, String subtitle, Boolean toggle, String right, final Runnable r) { lineIn(body, true, title, subtitle, toggle, right, r); }

    private void lineIn(LinearLayout into, boolean divider, String title, String subtitle, Boolean toggle, String right, final Runnable r) {
        LinearLayout row = U.row(this);
        row.setMinimumHeight(U.dp(this, 56));
        row.setPadding(0, U.dp(this, 6), 0, U.dp(this, 6));
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, title, 15, U.INK, Boolean.TRUE.equals(toggle))); // 0.16: grassetto se acceso
        if (subtitle != null) tx.addView(U.text(this, subtitle, 13, U.MUTED, false));
        row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (toggle != null) row.addView(U.toggle(this, toggle, "onb:" + title), new LinearLayout.LayoutParams(U.dp(this, 52), U.dp(this, 32))); // 0.21: il pallino scorre
        else if (right != null) {
            TextView rt = U.text(this, right, 14, U.INK, false);
            rt.setPadding(U.dp(this, 10), 0, 0, 0);
            row.addView(rt);
        }
        final boolean isToggle = toggle != null;
        if (r != null) {
            PressB.row(row); // 0.21: riga senza bordo: si scurisce il fondo (le righe senza azione non si premono)
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (isToggle) Motion.scatto(v); r.run(); } });
        }
        if (toggle != null) row.setContentDescription(title + (toggle ? ", acceso" : ", spento"));
        into.addView(row, U.full());
        if (divider) into.addView(U.divider(this));
    }

    /** Una riga con il titolo a sinistra e, a destra, un valore o un link sottolineato («Concedi ›», «Riprova», «7:00»). */
    private void valueRow(LinearLayout into, String title, String subtitle, boolean bold, String value, String desc, final Runnable r) {
        LinearLayout row = U.row(this);
        row.setMinimumHeight(U.dp(this, 56));
        row.setPadding(0, U.dp(this, 6), 0, U.dp(this, 6));
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, title, 15, U.INK, bold));
        if (subtitle != null) tx.addView(U.text(this, subtitle, 13, U.MUTED, false));
        row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (value != null) {
            // 0.30 (ListRow del design system): l'azione in grassetto, senza sottolineatura, e la freccia vera in coda
            boolean opens = value.trim().endsWith("›");
            TextView v = U.text(this, M.noArrow(value), 15, U.INK, r != null);
            v.setPadding(U.dp(this, 10), 0, 0, 0);
            row.addView(v);
            if (opens) {
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(U.dp(this, 24), U.dp(this, 24));
                clp.leftMargin = U.dp(this, 4);
                row.addView(M.chevron(this), clp);
            }
        }
        if (r != null) {
            PressB.row(row);
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        }
        row.setContentDescription(desc != null ? desc : title + (value != null ? ", " + value : ""));
        into.addView(row, U.full());
        into.addView(U.divider(this));
    }

    private void link(String s, final Runnable r) {
        TextView t = U.text(this, s, 15, U.INK, false);
        t.setPaintFlags(t.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        t.setMinHeight(U.dp(this, 48));
        t.setGravity(Gravity.CENTER_VERTICAL);
        M.textButton(t); // 0.30 (design system): pulsante testo, senza sottolineatura né ›
        t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        body.addView(t, U.wrap());
    }

    /** Una scelta a due righe in un dialogo, col nome e sotto, più piccolo e grigio, ciò che vuol dire. */
    private CharSequence twoLines(String name, String small) {
        android.text.SpannableString s = new android.text.SpannableString(name + "\n" + small);
        s.setSpan(new android.text.style.RelativeSizeSpan(0.8f), name.length() + 1, s.length(), 0);
        s.setSpan(new android.text.style.ForegroundColorSpan(U.MUTED), name.length() + 1, s.length(), 0);
        return s;
    }

    // ---------- E025 · A1 · Di cosa hai bisogno? ----------

    private void goals() {
        title("Cosa vuoi cambiare?");
        TextView st = U.text(this, again ? "Le scelte di oggi sono già fatte: cambia solo quello che vuoi." : "Scegli quello che ti pesa: anche più di uno.", 15, U.MUTED, false);
        st.setPadding(0, 0, 0, U.dp(this, 14));
        body.addView(st);
        for (int i = 0; i < Goals.ALL.length; i++) {
            final String g = Goals.ALL[i];
            final boolean on = chosenGoals.contains(g);
            goalCard(Goals.NAMES[i], A1_SUBS[i], on, new Runnable() {
                public void run() { if (on) chosenGoals.remove(g); else { chosenGoals.add(g); simple = false; } render(); }
            });
        }
        // 0.29: la quarta scelta si seleziona come le altre ed esclude gli obiettivi
        body.addView(U.label(this, "Oppure"));
        goalCard("Per ora, solo un telefono più semplice", "La tua home e le app preferite, niente obiettivi.", simple, new Runnable() {
            public void run() { simple = !simple; if (simple) chosenGoals.clear(); render(); }
        });
        final boolean none = chosenGoals.isEmpty() && !simple;
        String go = none ? "Scegli almeno una cosa" : "Avanti";
        Runnable doStart = new Runnable() { public void run() { start(); } };
        if (again) footRow("Annulla", "Annulla", new Runnable() { public void run() { finish(); } }, 16, 1.35f, go, doStart, !none);
        else footRow(null, null, null, 0, 0, go, doStart, !none);
    }

    /** La scheda di un obiettivo: la casella a sinistra, il nome in grassetto e una riga sotto. */
    private void goalCard(String title, String subtitle, boolean on, final Runnable r) {
        LinearLayout c = U.row(this);
        c.setMinimumHeight(U.dp(this, Tokens.ROW_2));
        c.setPadding(U.dp(this, 16), U.dp(this, 14), U.dp(this, 16), U.dp(this, 14));
        PressB.card(c, again && !on ? U.CHIP : U.SURFACE, on ? U.INK : U.LINE, Tokens.RADIUS_LG); // 0.29: come le schede di livello
        TextView mark = U.text(this, on ? "✓" : "", 13, U.BG, true);
        mark.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable mb = U.box(this, on ? U.INK : U.SURFACE, 0, 6);
        mb.setStroke(U.dp(this, 2), on ? U.INK : U.BORDER);
        mark.setBackground(mb);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(U.dp(this, 22), U.dp(this, 22));
        mlp.rightMargin = U.dp(this, 14);
        mlp.gravity = Gravity.TOP;
        c.setGravity(Gravity.TOP);
        c.addView(mark, mlp);
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, title, 16, U.INK, true));
        TextView st = U.text(this, subtitle, 14, U.MUTED, false);
        st.setPadding(0, U.dp(this, 2), 0, 0);
        tx.addView(st);
        c.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.setContentDescription(title + ", " + subtitle + (on ? ", scelto" : ", non scelto"));
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        LinearLayout.LayoutParams lp = U.full();
        lp.bottomMargin = U.dp(this, 10);
        body.addView(c, lp);
    }

    /** Dopo «Di cosa hai bisogno?»: gli obiettivi si salvano, il percorso si costruisce, si parte da «La tua home». */
    private void start() {
        StringBuilder b = new StringBuilder();
        for (String g : Goals.ALL) if (chosenGoals.contains(g)) { if (b.length() > 0) b.append(","); b.append(g); }
        android.content.SharedPreferences p = U.prefs(this);
        boolean hadKey = p.contains(Onboarding.K_GOALS);
        boolean sleepWasOn = Goals.on(this, Goals.SLEEP) && Night.on(this) && hadKey;
        boolean notifWasOn = hadKey && Goals.on(this, Goals.NOTIF);
        // Di notte resta acceso solo se c'era già e lo scegli ancora; chi lo sceglie adesso lo accende alla fine di «Quando dormi»
        p.edit().putString(Onboarding.K_GOALS, b.toString()).putBoolean(Night.K_ON, chosenGoals.contains(Goals.SLEEP) && sleepWasOn).apply();
        if (notifWasOn && !chosenGoals.contains(Goals.NOTIF) && Onboarding.policy(this)) FilterService.applySilence(this, false); // Rifai: un obiettivo spento
        path = buildPath();
        idx = 1;
        prepare();
        showStep();
    }

    // ---------- 0.29 · E029 · 3 · Quanto vuoi staccare? ----------

    private void quanto() {
        title("Quanto vuoi staccare?");
        sub("Lo cambi quando vuoi, da Impostazioni.");
        boolean n = chosenGoals.contains(Goals.NOTIF), d = chosenGoals.contains(Goals.DOOM), z = chosenGoals.contains(Goals.SLEEP);
        List<String> lg = new ArrayList<String>(), dc = new ArrayList<String>();
        if (d) { lg.add("Una pausa di 8 secondi prima delle app che ti catturano di più"); dc.add("Pausa e «per cosa?» prima di social e video, e il tempo sopra queste app"); }
        if (n) { lg.add("Le notifiche restano come sono"); dc.add("Ti raggiungono subito solo i preferiti"); }
        if (z) { lg.add("Mezz'ora prima di dormire, la home passa alla sera"); dc.add("Mezz'ora prima di dormire la sera; di notte solo i preferiti"); }
        boolean contacts = Avvio.needsContacts(n, z, Avvio.DECISO) && !Onboarding.hasContacts(this);
        levelCard(Avvio.LEGGERO, "il minimo", lg, null);
        levelCard(Avvio.DECISO, "più silenzio", dc, contacts ? "Subito dopo ti chiediamo la rubrica, per trovare i tuoi preferiti." : null);
        List<String> cf = new ArrayList<String>();
        cf.add("Scegli tu app, preferiti, orari e livello della pausa");
        if (again && savedLevel == Avvio.DA_TE) levelCard(Avvio.DA_TE, "le tue scelte", java.util.Collections.singletonList("Come l'hai configurato a mano"), null);
        levelCard(Avvio.CONFIGURA, "3–5 passi in più", cf, null);
        primary("Avanti", new Runnable() { public void run() { next(); } });
    }

    /** Una scheda di livello: il radio, il nome, cosa cambia in concreto; scelta = bordo pieno e testo a pieno inchiostro. */
    private void levelCard(final int lv, String tag, List<String> points, String note) {
        final boolean on = level == lv;
        LinearLayout c = U.col(this);
        c.setPadding(U.dp(this, 16), U.dp(this, 14), U.dp(this, 16), U.dp(this, 14));
        PressB.card(c, U.SURFACE, on ? U.INK : U.LINE, Tokens.RADIUS_LG);
        LinearLayout top = U.row(this);
        View radio = new View(this);
        radio.setBackground(U.box(this, U.SURFACE, U.BORDER, 999));
        if (on) {
            android.widget.FrameLayout fr = new android.widget.FrameLayout(this);
            fr.setBackground(U.box(this, U.SURFACE, U.INK, 999));
            View dot = new View(this);
            dot.setBackground(U.box(this, U.INK, 0, 999));
            android.widget.FrameLayout.LayoutParams dl = new android.widget.FrameLayout.LayoutParams(U.dp(this, 10), U.dp(this, 10), Gravity.CENTER);
            fr.addView(dot, dl);
            radio = fr;
        }
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(U.dp(this, 20), U.dp(this, 20));
        rl.rightMargin = U.dp(this, 16);
        top.addView(radio, rl);
        top.addView(U.text(this, Avvio.LIVELLI[lv], on ? 17 : 16, U.INK, on), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(U.text(this, tag, 13, U.MUTED, false));
        c.addView(top);
        StringBuilder desc = new StringBuilder(Avvio.LIVELLI[lv] + ", " + tag);
        for (String pt : points) {
            TextView t = U.text(this, pt, 14, on ? U.INK : U.MUTED, false);
            t.setPadding(U.dp(this, 36), U.dp(this, 6), 0, 0);
            c.addView(t);
            desc.append(". ").append(pt);
        }
        if (note != null) {
            TextView t = U.text(this, note, 13, U.MUTED, false);
            t.setPadding(U.dp(this, 36), U.dp(this, 10), 0, 0);
            c.addView(t);
            desc.append(". ").append(note);
        }
        c.setContentDescription(desc + (on ? ", scelto" : ", non scelto"));
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (level == lv) return;
                if (Avvio.confirmChange(level, lv)) {
                    U.show(U.dlg(OnboardingActivity.this).setTitle("Passare a " + Avvio.LIVELLI[lv] + "?")
                            .setMessage("Le scelte fatte a mano tornano quelle del livello.")
                            .setPositiveButton("Passa", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { level = lv; render(); } })
                            .setNegativeButton("Annulla", null));
                    return;
                }
                level = lv;
                render();
            }
        });
        LinearLayout.LayoutParams lp = U.full();
        lp.bottomMargin = U.dp(this, 12);
        body.addView(c, lp);
    }

    // ---------- 0.29 · E029 · 4 · Imposta i tuoi preferiti ----------

    private void prefs() {
        title("Imposta i tuoi preferiti");
        sub("Li ritrovi in cima alla ricerca. Cambiali quando vuoi.");
        if (portataSel == null) loadPortata();
        sectionWithChange("App preferite", new Runnable() {
            public void run() { startActivity(new Intent(OnboardingActivity.this, AppPreferiteActivity.class).putExtra("back", "Preferiti")); }
        });
        List<String> apps = new ArrayList<String>();
        for (String[] a : (U.prefs(this).contains(SearchActivity.K_PORTATA) ? SearchActivity.portata(this) : portataSel)) apps.add(a[1]);
        if (apps.isEmpty()) body.addView(U.text(this, "Nessuna ancora", 15, U.MUTED, false));
        else {
            ViewGroup fl = M.flow(this);
            for (String x : apps) fl.addView(M.chip(this, x, true));
            body.addView(fl, U.full());
        }
        TextView ns = U.text(this, "Niente social: li apri cercandoli, con la pausa.", 13, U.MUTED, false);
        ns.setPadding(0, U.dp(this, 6), 0, 0);
        body.addView(ns);
        sectionWithChange("Ti raggiungono sempre", new Runnable() {
            public void run() { startActivity(new Intent(OnboardingActivity.this, ContattiGruppiActivity.class).putExtra("back", "Preferiti")); }
        });
        if (!Onboarding.hasContacts(this)) {
            valueRow(body, "Senza rubrica non possiamo proporti nessuno", null, false, "Riprova ›", "Senza rubrica non possiamo proporti nessuno. Riprova", new Runnable() {
                public void run() { grantContacts(); }
            });
        } else {
            List<String> people = new ArrayList<String>(Scegli.peopleOn(this));
            if (people.isEmpty()) body.addView(U.text(this, "Nessuno ancora: tocca «Cambia»", 15, U.MUTED, false));
            else {
                // 0.29 (design system): l'iniziale in un cerchio tonale, il nome sotto
                ViewGroup fl = M.flow(this);
                int k = 0;
                for (String name : people) {
                    if (k++ == 8) break;
                    LinearLayout cell = U.col(this);
                    cell.setGravity(Gravity.CENTER_HORIZONTAL);
                    cell.addView(U.initial(this, name, false, 40), new LinearLayout.LayoutParams(U.dp(this, 40), U.dp(this, 40)));
                    TextView nm = U.text(this, name.length() > 9 ? name.substring(0, 8) + "…" : name, 13, U.INK, false);
                    nm.setGravity(Gravity.CENTER);
                    cell.addView(nm);
                    cell.setMinimumWidth(U.dp(this, 56));
                    cell.setContentDescription(name);
                    fl.addView(cell);
                }
                body.addView(fl, U.full());
                if (people.size() > 8) body.addView(U.text(this, "e altri " + (people.size() - 8), 13, U.MUTED, false));
            }
        }
        primary("Avanti", new Runnable() {
            public void run() {
                if (!U.prefs(OnboardingActivity.this).contains(SearchActivity.K_PORTATA)) SearchActivity.savePortata(OnboardingActivity.this, portataSel);
                star();
                Onboarding.seen(OnboardingActivity.this, "portata");
                next();
            }
        });
    }

    private void sectionWithChange(String label, final Runnable change) {
        LinearLayout r = U.row(this);
        r.setPadding(0, U.dp(this, 18), 0, U.dp(this, 4));
        r.addView(U.label(this, label), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView c = U.text(this, "Cambia ›", 14, U.INK, true);
        c.setMinHeight(U.dp(this, Tokens.TOUCH_MIN));
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setContentDescription("Cambia " + label);
        M.textButton(c);
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { change.run(); } });
        r.addView(c);
        body.addView(r, U.full());
    }

    // ---------- 0.29 · E029 · 6 · Dati di utilizzo ----------

    private void usage() {
        title("Per scegliere quali app limitare");
        sub(U.NAME + " guarda come e quanto usi ogni app. I dati restano sul telefono.");
        noteBody("Ti proponiamo le app che ti catturano di più: aperture, sessioni brevi, uso dopo lo sblocco e di notte.");
        footRow("Non ora", "Non ora", new Runnable() { public void run() { usageDenied = true; next(); } }, 16, 1.35f, "Concedi", new Runnable() {
            public void run() {
                List<Perm> p = new ArrayList<Perm>();
                p.add(usagePerm());
                askThen(p, new Runnable() { public void run() { next(); } });
            }
        }, true);
    }

    // ---------- 0.29 · E029 · 7 · Il tempo, sopra queste app (solo Deciso) ----------

    private void pillStep() {
        title("Il tempo, sopra queste app");
        sub("Una piccola pillola ti dice da quanto sei dentro. Serve un permesso.");
        TextView prev = U.text(this, "18 min · Instagram", 14, U.BG, true);
        prev.setGravity(Gravity.CENTER);
        prev.setPadding(U.dp(this, 16), U.dp(this, 8), U.dp(this, 16), U.dp(this, 8));
        prev.setBackground(U.box(this, U.INK, 0, 999));
        prev.setContentDescription("Anteprima della pillola: 18 minuti su Instagram");
        LinearLayout.LayoutParams pl = U.wrap();
        pl.gravity = Gravity.CENTER_HORIZONTAL;
        pl.topMargin = U.dp(this, 16);
        body.addView(prev, pl);
        footRow("Non ora", "Non ora", new Runnable() {
            public void run() { U.prefs(OnboardingActivity.this).edit().putBoolean(Pill.K_ON, false).apply(); next(); }
        }, 16, 1.35f, "Concedi", new Runnable() {
            public void run() {
                List<Perm> p = new ArrayList<Perm>();
                p.add(overlayPerm());
                askThen(p, new Runnable() {
                    public void run() {
                        U.prefs(OnboardingActivity.this).edit().putBoolean(Pill.K_ON, Pill.canDraw(OnboardingActivity.this)).apply();
                        next();
                    }
                });
            }
        }, true);
    }

    // ---------- E025 · A2 · La tua home ----------

    private void home() {
        title("La tua home");
        sub("Al posto delle icone, la tua giornata e una ricerca.");
        body.addView(homeMock(), U.full());
        final boolean hasCal = U.hasCalendar(this);
        final boolean calDenied = !hasCal && askedCal;
        boolean on = calOn && !calDenied;
        String calText = hasCal || (calOn && !calDenied) ? "Dal calendario del telefono" : "Senza il calendario, in home solo i task";
        if (calDenied) {
            // V2_home_nocal: negato, non in grassetto, «Concedi ›»
            valueRow(body, "Mostra i tuoi impegni", calText, false, "Concedi ›", "Mostra i tuoi impegni, senza il calendario. Concedi", new Runnable() {
                public void run() { grantCalendar(); }
            });
        } else {
            line("Mostra i tuoi impegni", calText, on, null, new Runnable() {
                public void run() { calOn = !calOn; render(); }
            });
        }
        final boolean lock = U.prefs(this).getBoolean(U.K_LOCK, true);
        // V2_noblocco: spenta, non in grassetto e «Resta la schermata di blocco di Android»
        line("Schermata di blocco " + U.NAME, lock ? "Ora, impegni e sveglia senza sbloccare" : "Resta la schermata di blocco di Android", lock, null, new Runnable() {
            public void run() { U.prefs(OnboardingActivity.this).edit().putBoolean(U.K_LOCK, !lock).apply(); render(); }
        });
        boolean needHome = !Onboarding.isDefaultHome(this) && !askedHome, needCal = calOn && !hasCal && !askedCal;
        String n = needHome && needCal ? "Poi Android chiede di usare " + U.NAME + " come home e di leggere il calendario."
                : needCal ? U.NAME + " è già la tua home. Poi Android chiede di leggere il calendario."
                : needHome ? "Poi Android chiede di usare " + U.NAME + " come home."
                : Onboarding.isDefaultHome(this) ? U.NAME + " è già la tua home." : null;
        if (n != null) note(n);
        primary("Avanti", new Runnable() { public void run() { homeNext(); } });
    }

    /** L'anteprima della home: ciò che prende il posto delle icone (esempio, non i tuoi dati). */
    private View homeMock() {
        LinearLayout c = U.col(this);
        c.setPadding(U.dp(this, 14), U.dp(this, 18), U.dp(this, 14), U.dp(this, 14));
        c.setBackground(U.box(this, U.BG, U.LINE, 18));
        LinearLayout top = U.row(this);
        top.setGravity(Gravity.BOTTOM);
        TextView oggi = U.title(this, "Oggi", 22, U.INK);
        top.addView(oggi);
        TextView sett = U.text(this, " / Settimana", 11, U.MUTED, false);
        sett.setTypeface(U.SERIF);
        top.addView(sett);
        c.addView(top);
        TextView date = U.text(this, new java.text.SimpleDateFormat("EEE d MMM", Locale.ITALY).format(new java.util.Date()), 11, U.MUTED, false);
        date.setTypeface(U.SERIF);
        date.setPadding(0, U.dp(this, 6), 0, U.dp(this, 6));
        c.addView(date);
        String[][] ev = {{"10:00", "Riunione team XD"}, {"20:00", "Cena da mamma e papà"}};
        for (String[] e : ev) {
            LinearLayout r = U.row(this);
            r.setPadding(0, U.dp(this, 3), 0, U.dp(this, 3));
            TextView h = U.text(this, e[0], 11, U.INK, false);
            h.setTypeface(U.SERIF);
            r.addView(h, new LinearLayout.LayoutParams(U.dp(this, 48), ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView t = U.text(this, e[1], 11, U.INK, false);
            t.setTypeface(U.SERIF);
            r.addView(t);
            c.addView(r);
        }
        TextView task = U.label(this, "Task");
        task.setTextSize(9 * U.textScale);
        task.setPadding(0, U.dp(this, 10), 0, U.dp(this, 4));
        c.addView(task);
        LinearLayout tr = U.row(this);
        tr.addView(U.checkbox(this, false, U.INK), new LinearLayout.LayoutParams(U.dp(this, 14), U.dp(this, 14)));
        TextView tt = U.text(this, "Fare la spesa", 11, U.INK, false);
        tt.setTypeface(U.SERIF);
        tt.setPadding(U.dp(this, 8), 0, 0, 0);
        tr.addView(tt);
        c.addView(tr);
        LinearLayout bar = U.row(this);
        bar.setPadding(0, U.dp(this, 18), 0, 0);
        View circle = new View(this);
        circle.setBackground(U.box(this, 0, U.BORDER, 18));
        bar.addView(circle, new LinearLayout.LayoutParams(U.dp(this, 36), U.dp(this, 36)));
        TextView cerca = U.text(this, "Cerca o chiedi", 11, U.HINT, false);
        cerca.setTypeface(U.SERIF);
        cerca.setGravity(Gravity.CENTER_VERTICAL);
        cerca.setPadding(U.dp(this, 14), 0, 0, 0);
        cerca.setBackground(U.box(this, 0, U.BORDER, 18));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, U.dp(this, 36), 1f);
        clp.leftMargin = U.dp(this, 8);
        bar.addView(cerca, clp);
        c.addView(bar);
        c.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LinearLayout.LayoutParams lp = U.full();
        lp.bottomMargin = U.dp(this, 10);
        c.setLayoutParams(lp);
        return c;
    }

    /** Avanti: la home di Android, poi il calendario (se acceso), poi «I tuoi calendari». Ogni permesso si chiede una volta. */
    private void homeNext() {
        if (!Onboarding.isDefaultHome(this) && !askedHome) {
            askedHome = true;
            homeStage = 1;
            Onboarding.openHomeSettings(this); // da Android 10 il dialogo «Imposta come app Home»; prima, le impostazioni Home
            return;
        }
        homeAfterHome();
    }

    private void homeAfterHome() {
        if (calOn && !U.hasCalendar(this) && !askedCal) {
            askedCal = true;
            homeStage = 2;
            requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR}, REQ_CAL);
            return;
        }
        homeAfterCal();
    }

    private void homeAfterCal() {
        homeStage = 0;
        U.prefs(this).edit().putBoolean(Onboarding.K_CAL_OFF, !calOn).apply();
        if (calOn && U.hasCalendar(this)) { calSub = true; showStep(); } // D2: quali calendari mostrare
        else next();
    }

    /** «Concedi ›» accanto a «Mostra i tuoi impegni»: il dialogo di Android o, se non lo chiede più, Info app. */
    private void grantCalendar() {
        if (!shouldShowRequestPermissionRationale(android.Manifest.permission.READ_CALENDAR) && askedCal) { Onboarding.openAppInfo(this); return; }
        homeStage = 2;
        requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR}, REQ_CAL);
    }

    // ---------- E025 · D2 · I tuoi calendari (dopo il permesso) ----------

    private void calendars() {
        title("I tuoi calendari");
        sub("Quelli spuntati compaiono in home.");
        final List<U.CalRow> rows = U.allCalendars(this);
        final Set<Long> shown = U.shownCalendars(this);
        int n = 0;
        for (U.CalRow r : rows) if (shown.isEmpty() || shown.contains(r.id)) n++;
        TextView h = U.label(this, "Mostrati · " + n);
        U.heading(h);
        body.addView(h);
        for (final U.CalRow r : rows) {
            final boolean on = shown.isEmpty() || shown.contains(r.id);
            U.Cal k = new U.Cal();
            k.type = r.type == null ? "" : r.type;
            k.account = r.account == null ? "" : r.account;
            String type = U.calType(this, k);
            LinearLayout row = U.row(this);
            row.setMinimumHeight(U.dp(this, 56));
            PressB.Face face = PressB.row(row);
            LinearLayout tx = U.col(this);
            tx.addView(U.text(this, r.name, 16, U.INK, false));
            if (type.length() > 0) tx.addView(U.text(this, type, 13, U.MUTED, false));
            row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final TaskBox cb = PressB.box(this, on);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(U.dp(this, 20), U.dp(this, 20));
            clp.leftMargin = U.dp(this, 8);
            row.addView(cb, clp);
            PressB.boxHalo(face, cb);
            row.setContentDescription(r.name + (type.length() > 0 ? ", " + type : "") + (on ? ", mostrato" : ", nascosto"));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    PressB.checkThen(v, cb, !on, new Runnable() {
                        public void run() {
                            Changes.track(OnboardingActivity.this, r.name + (on ? ": nascosto" : ": mostrato"), new String[]{U.K_CAL_SEL}, new Runnable() { public void run() {
                                Set<Long> s = U.shownCalendars(OnboardingActivity.this);
                                if (s.isEmpty()) for (U.CalRow x : rows) s.add(x.id); // mai scelti: parto da tutti quelli che si vedono
                                if (on) s.remove(r.id);
                                else {
                                    s.add(r.id);
                                    if (!r.sync && U.canWriteCalendar(OnboardingActivity.this)) U.setSync(OnboardingActivity.this, r.id, true);
                                }
                                U.setShownCalendars(OnboardingActivity.this, s);
                            } }, new Runnable() { public void run() { render(); } });
                        }
                    });
                }
            });
            body.addView(row, U.full());
            body.addView(U.divider(this));
        }
        // «I nuovi impegni vanno in»: un dialogo di Android con i pallini (D2_nuovi)
        final List<U.Cal> writable = U.writableCalendars(this);
        if (!writable.isEmpty()) {
            long cur = U.prefs(this).getLong("last_cal", -1);
            String name = null;
            for (U.Cal k : writable) if (k.id == cur) name = k.name;
            if (name == null) { U.Cal k = writable.get(0); U.setDefaultCalendar(this, k.id, k.name); name = k.name; } // di base, il primo (Google)
            LinearLayout row = U.row(this);
            row.setMinimumHeight(U.dp(this, 56));
            PressB.row(row);
            TextView l = U.text(this, "I nuovi impegni vanno in", 15, U.INK, false);
            row.addView(l);
            TextView v = U.text(this, name, 15, U.INK, false);
            v.setPaintFlags(v.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            v.setGravity(Gravity.END);
            v.setPadding(U.dp(this, 16), 0, 0, 0);
            row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setContentDescription("I nuovi impegni vanno in " + name + ". Tocca per cambiare");
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { pickNewCalendar(writable); } });
            body.addView(row, U.full());
            body.addView(U.divider(this));
        }
        primary("Avanti", new Runnable() { public void run() { calSub = false; next(); } });
    }

    private void pickNewCalendar(final List<U.Cal> cals) {
        CharSequence[] names = new CharSequence[cals.size()];
        int checked = -1;
        long cur = U.prefs(this).getLong("last_cal", -1);
        for (int i = 0; i < cals.size(); i++) {
            U.Cal k = cals.get(i);
            String type = U.calType(this, k);
            names[i] = type.length() > 0 ? twoLines(k.name, type) : k.name;
            if (k.id == cur) checked = i;
        }
        U.show(U.dlg(this).setTitle("Calendario")
                .setSingleChoiceItems(names, checked, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        d.dismiss();
                        final U.Cal k = cals.get(w);
                        Changes.track(OnboardingActivity.this, "Nuovi impegni in " + k.name, new String[]{"last_cal", "last_cal_name"},
                                new Runnable() { public void run() { U.setDefaultCalendar(OnboardingActivity.this, k.id, k.name); } },
                                new Runnable() { public void run() { render(); } });
                    }
                })
                .setNegativeButton("Annulla", null));
    }

    // ---------- E025 · A3 · App (A portata) ----------

    private void loadPortata() {
        portataCand = new ArrayList<String[]>();
        portataSel = new ArrayList<String[]>();
        java.util.Set<String> seen = new java.util.HashSet<String>();
        boolean saved = U.prefs(this).contains(SearchActivity.K_PORTATA); // rifatta: solo le tue scelte, le proposte non tornano
        for (String[] a : SearchActivity.portata(this)) { portataSel.add(new String[]{a[0], a[1]}); seen.add(a[0]); }
        for (U.AppInfo a : U.sortedApps(this)) {
            String k = kind(a);
            if (k == null) continue;
            portataCand.add(new String[]{a.pkg, a.label, k});
            if (!saved && !seen.contains(a.pkg) && portataSel.size() < SearchActivity.MAX_PORTATA) { portataSel.add(new String[]{a.pkg, a.label}); seen.add(a.pkg); }
        }
    }

    /** Le app del telefono tranne −minus stesso, dalla A alla Z. */
    private List<U.AppInfo> otherApps() {
        List<U.AppInfo> out = new ArrayList<U.AppInfo>();
        for (U.AppInfo a : U.sortedApps(this)) if (!getPackageName().equals(a.pkg)) out.add(a);
        return out;
    }

    private void app() {
        title("App");
        sub("Scegli le app che vuoi vedere per prime");
        if (elPortata == null) {
            if (portataSel == null) loadPortata();
            Set<String> init = new LinkedHashSet<String>();
            for (String[] p : portataSel) init.add(p[0]);
            elPortata = new Elenco(this, otherApps(), init, true, SearchActivity.MAX_PORTATA,
                    "Nessuna proposta: scegli qui sotto, fino a " + SearchActivity.MAX_PORTATA + ".", null, null, true); // 0.28.1: «Scelte · n di 8» con la maniglia ≡, come in App preferite
        }
        body.addView(elPortata.root, U.full());
        primary("Avanti", new Runnable() {
            public void run() {
                List<String[]> sel = new ArrayList<String[]>();
                for (String pkg : elPortata.chosen()) sel.add(new String[]{pkg, U.appLabel(OnboardingActivity.this, pkg)});
                Changes.record(OnboardingActivity.this, "A portata scelte nella configurazione guidata", new String[]{SearchActivity.K_PORTATA});
                SearchActivity.savePortata(OnboardingActivity.this, sel);
                Onboarding.seen(OnboardingActivity.this, "portata");
                Onboarding.unseen(OnboardingActivity.this, "portata_saltata");
                next();
            }
        });
    }

    // ---------- E025 · A4 · Contatti (combobox) ----------

    private void people() {
        title("Contatti");
        sub("Scegli chi deve poterti raggiungere sempre.");
        if (combo == null) combo = new ComboContatti(this, new ComboContatti.Host() {
            public void grant() { grantContacts(); }
            public boolean permanent() { return contactsForever(); }
        });
        else combo.reload(); // il permesso può essere cambiato (Info app)
        body.addView(combo.root, U.full());
        noteBody(Onboarding.hasContacts(this) ? "I gruppi si aggiungono dopo, quando scrivono." : "Puoi andare avanti: i preferiti si scelgono anche dopo.");
        primary("Avanti", new Runnable() { public void run() { next(); } });
    }

    // ---------- E025 · A5 · Servizi ----------

    private void serv() {
        title("Servizi");
        sub("Banca, SPID e codici ti raggiungono sempre");
        if (elServ == null) {
            servInitial = new LinkedHashSet<String>();
            for (U.AppInfo a : ServiziActivity.installed(this)) servInitial.add(a.pkg);
            elServ = new Elenco(this, otherApps(), servInitial, true, 0, "Nessuna app di banca o SPID trovata.", null, null);
        }
        body.addView(elServ.root, U.full());
        primary("Avanti", new Runnable() {
            public void run() {
                Set<String> now = elServ.chosen();
                Changes.record(OnboardingActivity.this, "Servizi scelti nella configurazione guidata", new String[]{U.K_SERVICES});
                for (U.AppInfo a : otherApps()) {
                    boolean want = now.contains(a.pkg), was = servInitial.contains(a.pkg);
                    if (want != was) ServiziActivity.set(OnboardingActivity.this, a.pkg, want);
                }
                servInitial = new LinkedHashSet<String>(now); // un secondo passaggio (‹ e poi Avanti) parte da qui
                Onboarding.unseen(OnboardingActivity.this, "servizi_saltato");
                next();
            }
        });
    }

    // ---------- E025 · A6 · Due permessi di Android ----------

    private void perms() {
        title("Per far passare solo chi conta");
        sub(U.NAME + " lascia passare i preferiti; il resto ti aspetta in Notifiche. Si danno una volta, si tolgono da Android.");
        // 0.29 (E029): cosa toccare nella pagina che si apre
        LinearLayout pv = U.col(this);
        pv.setPadding(U.dp(this, 16), U.dp(this, 12), U.dp(this, 16), U.dp(this, 12));
        pv.setBackground(U.box(this, U.SURFACE, 0, Tokens.RADIUS_LG));
        pv.addView(U.label(this, "Nella pagina che si apre"));
        LinearLayout pr = U.row(this);
        pr.setMinimumHeight(U.dp(this, 48));
        pr.addView(U.text(this, "Accendi " + U.NAME, 16, U.INK, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pr.addView(U.toggle(this, true), new LinearLayout.LayoutParams(U.dp(this, 52), U.dp(this, 32)));
        pv.addView(pr);
        pv.setContentDescription("Nella pagina che si apre, accendi " + U.NAME);
        body.addView(pv, U.full());
        List<String> sv = new ArrayList<String>();
        for (U.AppInfo x : ServiziActivity.installed(this)) sv.add(x.label);
        if (!sv.isEmpty()) {
            body.addView(U.label(this, "Passano sempre anche"));
            ViewGroup fl = M.flow(this);
            for (String x : sv) fl.addView(M.chip(this, x, true));
            body.addView(fl, U.full());
            TextView sn = U.text(this, "Banca, identità e codici di accesso non si fermano mai.", 13, U.MUTED, false);
            sn.setPadding(0, U.dp(this, 8), 0, U.dp(this, 8));
            body.addView(sn);
        }
        final boolean n = U.listenerEnabled(this), d = Onboarding.policy(this);
        boolean nDenied = !n && permsTried && asked.contains("notifiche"), dDenied = !d && permsTried && asked.contains("silenzio");
        permRow("Accesso alle notifiche", nDenied ? "Senza, arriva tutto." : "Per far aspettare tutto il resto.", n, nDenied, "notifiche");
        permRow("Non disturbare", dDenied ? "Senza, squillano tutti." : "Per far squillare solo i preferiti.", d, dDenied, "silenzio");
        if (maybeRestricted() && !n) {
            View gap = new View(this);
            body.addView(gap, new LinearLayout.LayoutParams(1, U.dp(this, 10)));
            link("L'interruttore di Android è grigio e non si attiva?", new Runnable() { public void run() { guide.open(); showStep(); } });
        }
        if (nDenied || dDenied) {
            note("Lo ritrovi in Pronto e in Impostazioni.");
            primary("Avanti senza", new Runnable() { public void run() { applySilenceNow(); next(); } });
        } else {
            primary(n && d ? "Avanti" : "Concedi", new Runnable() {
                public void run() {
                    List<Perm> p = new ArrayList<Perm>();
                    if (!U.listenerEnabled(OnboardingActivity.this)) p.add(listenerPerm());
                    if (!Onboarding.policy(OnboardingActivity.this)) p.add(policyPerm());
                    permsTried = true;
                    askThen(p, new Runnable() { public void run() { afterPerms(); } });
                }
            });
        }
    }

    /** Finita la catena: se hai dato tutti e due si va avanti da soli (V6_due), altrimenti la schermata dice cosa manca. */
    private void afterPerms() {
        applySilenceNow();
        if (!Onboarding.permsMissing(this)) next(); else render();
    }

    private void permRow(String title, String subtitle, boolean granted, boolean denied, final String key) {
        LinearLayout row = U.row(this);
        row.setMinimumHeight(U.dp(this, 64));
        row.setPadding(0, U.dp(this, 8), 0, U.dp(this, 8));
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, title, 16, U.INK, true));
        tx.addView(U.text(this, subtitle, 13, U.MUTED, false));
        row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (granted) {
            TextView g = U.text(this, "concesso ✓", 14, U.MUTED, false);
            row.addView(g);
        } else if (denied) {
            TextView r = U.text(this, "Riprova", 15, U.INK, false);
            r.setPaintFlags(r.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            r.setMinHeight(U.dp(this, 48));
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(U.dp(this, 12), 0, 0, 0);
            M.textButton(r); // 0.30 (design system): pulsante testo
            r.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    asked.remove(key);
                    List<Perm> p = new ArrayList<Perm>();
                    p.add("notifiche".equals(key) ? listenerPerm() : policyPerm());
                    askThen(p, new Runnable() { public void run() { afterPerms(); } });
                }
            });
            row.addView(r);
        }
        row.setContentDescription(title + ". " + subtitle + (granted ? ". Concesso" : ""));
        body.addView(row, U.full());
        body.addView(U.divider(this));
    }

    /** Il silenzio di Android per «Chiamate»: appena Non disturbare è concesso (qui o da Pronto) e c'è Meno interruzioni. */
    private void applySilenceNow() {
        if (!chosenGoals.contains(Goals.NOTIF) && !Goals.on(this, Goals.NOTIF)) return;
        boolean calls = U.prefs(this).getBoolean(K_CALLS, true);
        if (calls && Onboarding.policy(this) && !U.prefs(this).getBoolean(U.K_SILENCE, false) && FilterService.applySilence(this, true))
            U.prefs(this).edit().putBoolean(U.K_SILENCE, true).apply();
    }

    // ---------- E025 · A7 · App da inibire (Meno doomscrolling) ----------

    private void doom() {
        title("Scegli le app da inibire");
        sub("Nessun limite di tempo: una pausa per riflettere prima di aprirle.");
        if (usageDenied) {
            // V7_noutilizzo: senza l'accesso ai dati di utilizzo, la schermata dice solo questo
            LinearLayout c = U.col(this);
            c.setPadding(U.dp(this, 16), U.dp(this, 14), U.dp(this, 16), U.dp(this, 8));
            c.setBackground(U.box(this, U.BG, U.INK, 16));
            c.addView(U.text(this, "Serve l'accesso ai dati di utilizzo", 15, U.INK, true));
            TextView d = U.text(this, "Senza, la pausa scatta solo se apri l'app dalla ricerca.", 13, U.MUTED, false);
            d.setPadding(0, U.dp(this, 4), 0, U.dp(this, 2));
            c.addView(d);
            TextView retry = U.text(this, "Riprova ›", 15, U.INK, false);
            retry.setPaintFlags(retry.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            retry.setMinHeight(U.dp(this, 48));
            retry.setGravity(Gravity.CENTER_VERTICAL);
            M.textButton(retry);
            retry.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    asked.remove("utilizzo");
                    List<Perm> p = new ArrayList<Perm>();
                    p.add(usagePerm());
                    askThen(p, new Runnable() { public void run() { afterUsage(); } });
                }
            });
            c.addView(retry, U.wrap());
            body.addView(c, U.full());
            note("Lo ritrovi in Pronto e in Impostazioni.");
            primary("Avanti senza", new Runnable() { public void run() { next(); } });
            return;
        }
        if (elDoom == null) {
            Set<String> init = new LinkedHashSet<String>();
            List<U.AppInfo> apps = otherApps();
            if (U.prefs(this).contains(U.K_PAUSE)) {
                Set<String> paused = U.pausedPkgs(this);
                for (U.AppInfo a : apps) if (paused.contains(a.pkg)) init.add(a.pkg);
            } else if (Pill.usageGranted(this)) {
                // 0.29 (Evolutiva 029): le proposte vengono dai segnali d'uso; sotto il nome, il segnale più forte
                for (Avvio.Uso u : Avvio.proposals(UsoApp.read(this, apps), level == Avvio.DA_TE ? Avvio.CONFIGURA : level)) {
                    init.add(u.pkg);
                    reasons.put(u.pkg, Avvio.reason(u));
                }
            } else {
                List<Proposte.Cand> cs = new ArrayList<Proposte.Cand>();
                for (U.AppInfo a : apps) {
                    boolean social = U.isSocial(a.pkg), video = isVideo(a);
                    String r = Proposte.reasonApp(social, video);
                    if (r != null) cs.add(new Proposte.Cand(a.pkg, a.label, r, Proposte.scoreApp(social, video)));
                }
                for (Proposte.Cand c : Proposte.top(cs, Proposte.MAX)) init.add(c.key);
            }
            for (String pkg : init) { int lv = Scope.dayLevel(this, pkg); doomLevel.put(pkg, lv == Scopo.SCOPE ? Scopo.SCOPE : Avvio.pauseLevel(level)); }
            pillOn = U.prefs(this).contains(Pill.K_ON) ? U.prefs(this).getBoolean(Pill.K_ON, false) : true; // il design lo mostra acceso
            elDoom = new Elenco(this, apps, init, true, 0, "Nessun social trovato sul telefono. Scegli qui sotto, o vai avanti.", new Elenco.Sub() {
                public String text(String pkg) { return levelText(levelOf(pkg)); }
                public void tap(String pkg, String label, Runnable refresh) { pickLevel(pkg, label, refresh); }
            }, null);
            elDoom.reasons = reasons;
            if (!reasons.isEmpty()) elDoom.chosenLabel = Avvio.proposalsLabel(init.size()); // «Proposte (7)» da 6 in su
        }
        body.addView(pauseDemo(), U.full());
        body.addView(elDoom.root, U.full());
        // 0.29: la pillola del tempo ha il suo passo (solo con Deciso)
        if (!Pill.usageGranted(this)) noteBody("Senza i dati di utilizzo le proposte sono per categoria. La pausa vale aprendo le app da " + U.NAME + ".");
        primary("Avanti", new Runnable() { public void run() { doomNext(); } });
    }

    private final java.util.Map<String, String> reasons = new java.util.HashMap<String, String>();

    /** 0.29 (E029): la mini-demo della pausa, sempre scura come la pausa vera; per TalkBack è un'immagine. */
    private View pauseDemo() {
        LinearLayout wrap = U.row(this);
        wrap.setGravity(Gravity.CENTER);
        wrap.setPadding(0, U.dp(this, 8), 0, U.dp(this, 12));
        LinearLayout ph = U.col(this);
        ph.setGravity(Gravity.CENTER_HORIZONTAL);
        ph.setPadding(U.dp(this, 16), U.dp(this, 12), U.dp(this, 16), U.dp(this, 12));
        ph.setBackground(U.box(this, U.DARK, 0, 16));
        TextView t = U.title(this, "Respira", 14, U.ON_DARK);
        ph.addView(t);
        TextView n = U.title(this, "8", 22, U.ON_DARK);
        n.setGravity(Gravity.CENTER);
        n.setBackground(U.box(this, U.DARK, U.ON_DARK, 999));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(U.dp(this, 44), U.dp(this, 44));
        nl.topMargin = U.dp(this, 6);
        nl.bottomMargin = U.dp(this, 6);
        ph.addView(n, nl);
        ph.addView(U.text(this, "Per cosa la apri?", 13, U.ON_DARK_MUTED, false));
        wrap.addView(ph, new LinearLayout.LayoutParams(U.dp(this, 120), ViewGroup.LayoutParams.WRAP_CONTENT));
        wrap.setContentDescription("Anteprima della pausa: un respiro di 8 secondi e la domanda «per cosa la apri?». Vale aprendo le app da " + U.NAME + ".");
        wrap.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        for (int i = 0; i < ph.getChildCount(); i++) ph.getChildAt(i).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return wrap;
    }

    private int levelOf(String pkg) {
        Integer v = doomLevel.get(pkg);
        return v == null ? Avvio.pauseLevel(level) : v;
    }

    private static String levelText(int lv) { return lv == Scopo.SCOPE ? "pausa e scopo" : "pausa"; }

    /** Il tocco su «pausa»: due scelte con i pallini (V7_livello). */
    private void pickLevel(final String pkg, String label, final Runnable refresh) {
        CharSequence[] items = {twoLines("Pausa", "Qualche secondo per ripensarci"), twoLines("Pausa e scopo", "Scrivi per cosa la apri e per quanto")};
        U.show(U.dlg(this).setTitle("Prima di aprire " + label)
                .setSingleChoiceItems(items, levelOf(pkg) == Scopo.SCOPE ? 1 : 0, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        d.dismiss();
                        doomLevel.put(pkg, w == 1 ? Scopo.SCOPE : Scopo.PAUSE);
                        refresh.run();
                    }
                }).setNegativeButton("Annulla", null));
    }

    /** Avanti: si salvano le app e i livelli, poi «sopra le altre app» (se la pillola è accesa), poi i dati di utilizzo. */
    private void doomNext() {
        Set<String> now = elDoom.chosen();
        Changes.record(this, "App inibite scelte nella configurazione guidata", new String[]{U.K_PAUSE, Scope.K_LEVEL, Pill.K_ON, Sblocco.K_ON});
        Set<String> was = new java.util.HashSet<String>(U.pausedPkgs(this));
        for (String pkg : was) if (!now.contains(pkg) && !getPackageName().equals(pkg)) Scope.setLevel(this, pkg, Scopo.NONE);
        for (String pkg : now) Scope.setLevel(this, pkg, levelOf(pkg));
        if (!U.prefs(this).contains(U.K_PAUSE)) U.setPaused(this, getPackageName(), false); // anche senza app scelte, la scelta è fatta: niente predefiniti
        // «Quando lo sblocchi senza motivo»: acceso con l'obiettivo (E025, escono i passi dedicati)
        if (!U.prefs(this).contains(Sblocco.K_ON)) U.prefs(this).edit().putBoolean(Sblocco.K_ON, true).apply();
        // 0.29: la pillola dipende dal livello; con Deciso il suo passo chiede «sopra le altre app» se manca
        int lv = level == Avvio.DA_TE ? Avvio.CONFIGURA : level;
        if (!U.prefs(this).contains(Pill.K_ON) || !again) U.prefs(this).edit().putBoolean(Pill.K_ON, Avvio.pill(lv) && Pill.canDraw(this)).apply();
        Onboarding.unseen(this, "doom_saltato");
        next();
    }

    /** Tornata da «sopra le altre app»: negato, la pillola si spegne e la schermata lo dice (V7_nooverlay); si resta qui. */
    private void afterOverlay() {
        if (pillOn && !Pill.canDraw(this)) {
            pillOn = false;
            overlayDenied = true;
            U.prefs(this).edit().putBoolean(Pill.K_ON, false).apply();
            render();
            return;
        }
        if (Pill.canDraw(this)) { overlayDenied = false; pillOn = true; U.prefs(this).edit().putBoolean(Pill.K_ON, true).apply(); }
        if (usageDenied) { render(); return; }
        doomUsage();
    }

    private void doomUsage() {
        if (!elDoom.chosen().isEmpty() && !Pill.usageGranted(this) && !asked.contains("utilizzo")) {
            List<Perm> p = new ArrayList<Perm>();
            p.add(usagePerm());
            askThen(p, new Runnable() { public void run() { afterUsage(); } });
            return;
        }
        if (!elDoom.chosen().isEmpty() && !Pill.usageGranted(this)) { usageDenied = true; render(); return; }
        next();
    }

    private void afterUsage() {
        if (Pill.usageGranted(this) || elDoom.chosen().isEmpty()) { usageDenied = false; next(); return; }
        usageDenied = true; // V7_noutilizzo
        render();
    }

    // ---------- E025 · A8 · Quando dormi ----------

    private void sleep() {
        title("La tua sera");
        sub("Dalla tua sveglia contiamo all'indietro.");
        final android.content.SharedPreferences p = U.prefs(this);
        if (!p.contains(Night.K_WAKE)) {
            int a = Night.alarmMin(this);
            if (a >= 0) p.edit().putInt(Night.K_WAKE, a).apply();
        }
        boolean noAlarm = !p.contains(Night.K_WAKE);
        if (sleepMinutes < 0) sleepMinutes = Night.sleepMin(this);
        final int wake = Night.wakeMin(this);
        valueRow(body, noAlarm ? "A che ora ti svegli di solito?" : "Sveglia di domani", null, false, Notte.hhmm(wake),
                "Sveglia, " + Notte.hhmm(wake) + ". Tocca per cambiare", new Runnable() {
            public void run() {
                timeDialog("Sveglia", wake, new TimeSet() { public void set(int min) { p.edit().putInt(Night.K_WAKE, min).apply(); } });
            }
        });
        // «Ore di sonno»: − e + di mezz'ora; gli orari sotto si ricalcolano subito
        LinearLayout r = U.row(this);
        r.setMinimumHeight(U.dp(this, Tokens.ROW_1));
        r.addView(U.text(this, "Ore di sonno", 16, U.INK, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(stepper("−", "Meno mezz'ora", -1));
        TextView v = U.title(this, (sleepMinutes / 60) + " h" + (sleepMinutes % 60 == 0 ? "" : " " + sleepMinutes % 60), 16, U.INK);
        v.setGravity(Gravity.CENTER);
        v.setMinWidth(U.dp(this, 64));
        v.setContentDescription("Ore di sonno: " + Avvio.durata(sleepMinutes));
        r.addView(v);
        r.addView(stepper("+", "Più mezz'ora", 1));
        body.addView(r, U.full());
        body.addView(U.divider(this));
        int lv = level == Avvio.DA_TE ? Avvio.CONFIGURA : level;
        int[] ev = Avvio.evening(wake, sleepMinutes);
        boolean fav = Avvio.nightOnlyFavorites(lv);
        LinearLayout plan = U.col(this);
        plan.setPadding(U.dp(this, 16), U.dp(this, 8), U.dp(this, 16), U.dp(this, 8));
        plan.setBackground(U.box(this, U.SURFACE, 0, Tokens.RADIUS_LG));
        planRow(plan, ev[0], "La home passa alla sera");
        if (fav) planRow(plan, ev[1], "Ora di dormire: ti raggiungono solo i preferiti");
        planRow(plan, ev[2], "Suona la sveglia");
        planRow(plan, ev[3], fav ? "Torna tutto, dopo mezz'ora di calma" : "La home torna al giorno");
        LinearLayout.LayoutParams plp = U.full();
        plp.topMargin = U.dp(this, 12);
        body.addView(plan, plp);
        if (!fav) note("Con Leggero di notte arriva tutto. Lo cambi da Impostazioni.");
        primary("Avanti", new Runnable() { public void run() { sleepNext(); } });
    }

    private TextView stepper(String sign, String desc, final int dir) {
        TextView b = U.text(this, sign, 18, U.INK, false);
        b.setGravity(Gravity.CENTER);
        b.setContentDescription(desc);
        android.graphics.drawable.GradientDrawable og = new android.graphics.drawable.GradientDrawable();
        og.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        og.setColor(android.graphics.Color.TRANSPARENT);
        og.setStroke(Math.max(1, U.dp(this, 1)), U.BORDER);
        Press.circle(b, og);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { sleepMinutes = Avvio.sleepStep(sleepMinutes, dir); render(); }
        });
        b.setLayoutParams(new LinearLayout.LayoutParams(U.dp(this, Tokens.TOUCH_MIN), U.dp(this, Tokens.TOUCH_MIN)));
        return b;
    }

    private void planRow(LinearLayout into, int min, String text) {
        LinearLayout r = U.row(this);
        r.setMinimumHeight(U.dp(this, 36));
        TextView t = U.title(this, Notte.hhmm(min), 15, U.INK);
        t.setMinWidth(U.dp(this, 56));
        r.addView(t);
        r.addView(U.text(this, text, 14, U.INK, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.setContentDescription(Notte.hhmm(min) + ", " + text);
        into.addView(r, U.full());
    }

    interface TimeSet { void set(int min); }

    /** L'orologio di Android (D8_ora): segue il 12 o 24 ore del telefono. */
    private void timeDialog(String title, int min, final TimeSet done) {
        android.app.TimePickerDialog d = new android.app.TimePickerDialog(this, new android.app.TimePickerDialog.OnTimeSetListener() {
            public void onTimeSet(android.widget.TimePicker v, int h, int m) { done.set(h * 60 + m); render(); }
        }, min / 60, min % 60, android.text.format.DateFormat.is24HourFormat(this));
        d.setTitle(title);
        d.show();
    }

    private static String reachLabel(String r) { return Night.REACH_NONE.equals(r) ? "nessuno" : Night.REACH_ALL.equals(r) ? "tutti" : "i preferiti"; }

    /** «Di notte ti raggiungono»: i preferiti, nessuno, tutti (D8_notte). */
    private void pickReach() {
        final String[] keys = {Night.REACH_FAV, Night.REACH_NONE, Night.REACH_ALL};
        CharSequence[] items = {twoLines("I preferiti", "E chi richiama entro 15 minuti"), twoLines("Nessuno", "Solo le sveglie"), twoLines("Tutti", "Come di giorno")};
        int cur = 0;
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(Night.reach(this))) cur = i;
        U.show(U.dlg(this).setTitle("Di notte ti raggiungono")
                .setSingleChoiceItems(items, cur, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        d.dismiss();
                        U.prefs(OnboardingActivity.this).edit().putString(Night.K_REACH, keys[w]).apply();
                        render();
                    }
                }).setNegativeButton("Annulla", null));
    }

    /** Avanti: si salva (orari, prova di una settimana, la tua alternativa), poi Non disturbare se manca e non lasci passare tutti. */
    private void sleepNext() {
        android.content.SharedPreferences p = U.prefs(this);
        // 0.29: ore di sonno scelte qui; la home passa alla sera mezz'ora prima di dormire; di notte i preferiti (o tutti, con Leggero)
        int lv0 = level == Avvio.DA_TE ? Avvio.CONFIGURA : level;
        p.edit().putInt(Night.K_SLEEP, sleepMinutes < 0 ? Night.sleepMin(this) : sleepMinutes).putInt(Night.K_LEAD, 30)
                .putString(Night.K_REACH, Avvio.nightOnlyFavorites(lv0) ? Night.REACH_FAV : Night.REACH_ALL).apply();
        String alt = altText == null ? "" : altText.trim();
        Changes.record(this, "Ora di staccare: " + Notte.hhmm(Night.offMin(this)), new String[]{Night.K_WAKE, Night.K_SLEEP, Night.K_LEAD, Night.K_MODE, Night.K_REACH, Night.K_ALT, Night.K_ON, Night.K_TRIAL});
        p.edit().putString(Night.K_MODE, Notte.SCHED).apply();
        if (alt.length() > 0) p.edit().putString(Night.K_ALT, alt).apply();
        if (!(p.contains(Night.K_TRIAL) && Night.on(this))) Night.startTrial(this); // la prova di una settimana parte una volta sola
        List<Perm> ps = new ArrayList<Perm>();
        // 0.29: Non disturbare qui solo se non c'era il passo Notifiche (e mai con Leggero)
        boolean dndHere = Avvio.dndInSleep(chosenGoals.contains(Goals.NOTIF), lv0) || indexOf(path, PERMS) < 0;
        if (dndHere && !Night.REACH_ALL.equals(Night.reach(this)) && !Onboarding.policy(this) && !asked.contains("silenzio")) ps.add(policyPerm());
        if (ps.isEmpty()) { next(); return; }
        askThen(ps, new Runnable() {
            public void run() {
                if (!Onboarding.policy(OnboardingActivity.this)) { render(); return; } // V8_nodnd: si resta qui, con «Concedi ›»; Avanti va oltre
                next();
            }
        });
    }

    // ---------- E025 · A9 · Pronto ----------

    private void ready() {
        title("Da adesso");
        sub("Ecco cosa cambia, già oggi.");
        int lv = level == Avvio.DA_TE ? Avvio.CONFIGURA : level;
        boolean any = false;
        if (chosenGoals.contains(Goals.DOOM)) {
            List<String> names = new ArrayList<String>();
            if (U.prefs(this).contains(U.K_PAUSE)) for (String pkg : U.pausedPkgs(this)) if (!getPackageName().equals(pkg)) names.add(U.appLabel(this, pkg));
            if (!names.isEmpty()) { summaryRow(listNames(names, 3) + (names.size() == 1 ? " ti chiede" : " ti chiedono") + " un respiro", null, true); any = true; }
        }
        if (chosenGoals.contains(Goals.NOTIF)) {
            if (Avvio.notifPaused(lv)) summaryRow("Le notifiche restano come sono", null, true);
            else {
                List<String> people = new ArrayList<String>(Scegli.peopleOn(this));
                summaryRow(people.isEmpty() ? "Il resto ti aspetta in Notifiche" : "Ti raggiungono subito " + listNames(people, 2), null, true);
            }
            any = true;
        }
        if (chosenGoals.contains(Goals.SLEEP)) {
            int[] ev = Avvio.evening(Night.wakeMin(this), Night.sleepMin(this));
            summaryRow("Dalle " + Notte.hhmm(ev[0]) + " la sera" + (Avvio.nightOnlyFavorites(lv) ? ", di notte solo i preferiti" : " in home"), null, true);
            any = true;
        }
        if (!any) summaryRow("La tua home e le tue app preferite, senza obiettivi. Si accendono quando vuoi da Impostazioni.", null, true);
        List<String[]> todo = Onboarding.todo(this);
        if (!todo.isEmpty()) {
            body.addView(U.label(this, "Quando vuoi"));
            int n = 0;
            for (final String[] t : todo) {
                if (n++ == 3) break; // al massimo 3 righe
                boolean choose = "portata".equals(t[0]) || "servizi".equals(t[0]) || "doomapps".equals(t[0]);
                final String key = t[0];
                valueRow(body, todoName(key, t[1]), null, false, choose ? "Scegli ›" : "Concedi ›", todoName(key, t[1]) + ". " + (choose ? "Scegli" : "Concedi"), new Runnable() {
                    public void run() { Onboarding.fix(OnboardingActivity.this, key); }
                });
            }
        }
        noteBody("Cambi tutto da Impostazioni. E se vuoi smettere, la home di prima torna con un tocco.");
        primary("Vai alla home", new Runnable() {
            public void run() {
                applySilenceNow();
                U.prefs(OnboardingActivity.this).edit().putInt(K_LEVEL, level).apply();
                clearResume(OnboardingActivity.this);
                Onboarding.finish(OnboardingActivity.this, "obiettivi");
                finish();
            }
        }, false);
    }

    /** «Instagram, TikTok e YouTube», «Mamma, Filippo e altri 3». */
    static String listNames(List<String> n, int max) {
        if (n.isEmpty()) return "";
        if (n.size() == 1) return n.get(0);
        if (n.size() <= max) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < n.size(); i++) b.append(i == 0 ? "" : i == n.size() - 1 ? " e " : ", ").append(n.get(i));
            return b.toString();
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < max; i++) b.append(i == 0 ? "" : ", ").append(n.get(i));
        return b + " e altri " + (n.size() - max);
    }

    private static String todoName(String key, String name) {
        if ("utilizzo".equals(key)) return "Dati di utilizzo";
        if ("sopra".equals(key)) return "Mostra sopra le altre app";
        if ("silenzio".equals(key)) return "Non disturbare";
        return name;
    }

    /** Una riga di Pronto: la casella piena (tutto a posto) o vuota (manca la scelta), il nome in grassetto e una riga. */
    private void summaryRow(String title, String text, boolean ok) {
        LinearLayout row = U.row(this);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, U.dp(this, 10), 0, U.dp(this, 14));
        TextView mark = U.text(this, ok ? "✓" : "", 12, U.BG, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(U.box(this, ok ? U.INK : U.SURFACE, U.INK, 4));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(U.dp(this, 20), U.dp(this, 20));
        mlp.rightMargin = U.dp(this, 12);
        mlp.topMargin = U.dp(this, 2);
        row.addView(mark, mlp);
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, title, 16, U.INK, text != null));
        if (text != null) tx.addView(U.text(this, text, 13, U.MUTED, false));
        row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setContentDescription(title + (text == null ? "" : ". " + text) + (ok ? "" : ". Da completare"));
        body.addView(row, U.full());
        body.addView(U.divider(this));
    }

    // ---------- 184 · A portata ----------

    static final String[] SHOP_HINTS = {"amazon", "vinted", "zalando", "ebay", "subito", "too good", "ikea", "shein", "temu", "glovo",
            "deliveroo", "just eat", "esselunga", "carrefour", "coop", "widilo", "decathlon", "lidl"};
    static final String[] MONEY_HINTS = {"bnl", "ing", "intesa", "unicredit", "fineco", "revolut", "n26", "satispay", "paypal", "trade republic",
            "scalable", "hype", "bper", "poste", "banco", "banca", "mediolanum", "widiba", "credem", "illimity", "buddybank", "wise"};
    static final String[] CONV_HINTS = {"gmail", "outlook", "posta", "mail", "signal", "messenger", "slack", "teams"};

    static int suggest(String label) {
        String l = " " + label.toLowerCase(Locale.ITALY) + " ";
        for (String h : MONEY_HINTS) if (l.contains(" " + h)) return 1;
        for (String h : SHOP_HINTS) if (l.contains(h)) return 0;
        for (String h : CONV_HINTS) if (l.contains(h)) return 2;
        return 3;
    }

    static final String[] DAILY_HINTS = {"maps", "trenitalia", "italo", "atm", "moovit", "trainline", "flixbus", "uber", "free now", "bolt"};

    /** Tipo per la proposta: pagamenti e banca, spesa, viaggi; null = non proposta. Mai i social. */
    static String kind(U.AppInfo a) {
        if (U.isSocial(a.pkg)) return null;
        String l = " " + a.label.toLowerCase(Locale.ITALY) + " ";
        if (suggest(a.label) == 1) return l.contains("satispay") || l.contains("paypal") ? "pagamenti" : "banca";
        for (String h : new String[]{"esselunga", "carrefour", "coop", "lidl", "glovo", "deliveroo", "just eat", "too good"}) if (l.contains(h)) return "spesa";
        for (String h : DAILY_HINTS) if (l.contains(" " + h)) return h.equals("maps") ? "" : "viaggi";
        for (String h : new String[]{"whatsapp", "fotocamera", "camera", "spotify"}) if (l.contains(h)) return "";
        return null;
    }


    // ---------- 179 · Splash: logo e promessa ----------

    private void splash() {
        View top = new View(this);
        body.addView(top, new LinearLayout.LayoutParams(1, getResources().getDisplayMetrics().heightPixels / 5));
        if (logo == null) logo = new LogoView(this, U.INK, true); // una sola istanza: l'animazione non riparte
        if (logo.getParent() != null) ((ViewGroup) logo.getParent()).removeView(logo);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(U.dp(this, 96), U.dp(this, 96));
        llp.gravity = Gravity.CENTER_HORIZONTAL;
        llp.bottomMargin = U.dp(this, 10);
        body.addView(logo, llp);
        TextView name = U.title(this, U.NAME, 44, U.INK);
        name.setTypeface(U.SERIF_I);
        name.setGravity(Gravity.CENTER);
        lineHeight(name, 48); // 0.26: interlinea 48 (era 52)
        body.addView(name, U.full());
        TextView promise = U.text(this, "", 20, U.INK, true); // 0.26: 20 px (era 22), interlinea 24, 4 px sopra
        promise.setText(android.text.Html.fromHtml("Il tuo smartphone. Ma <i>" + U.NAME + "</i>."));
        promise.setGravity(Gravity.CENTER);
        lineHeight(promise, 24);
        promise.setPadding(0, U.dp(this, 4), 0, 0);
        body.addView(promise, U.full());
        LinearLayout.LayoutParams mlp = U.full();
        mlp.topMargin = U.dp(this, 12);
        body.addView(menoLoop(), mlp);
        TextView free = U.text(this, "Gratis e open source · nessun dato esce dal telefono", 13, U.MUTED, false);
        free.setGravity(Gravity.CENTER);
        free.setPadding(0, 0, 0, U.dp(this, 10));
        foot.addView(free, U.full());
        primary("Inizia", new Runnable() { public void run() { splash = false; showStep(); } }, false);
    }

    /** 0.26: interlinea esatta in dp (il jar di compilazione è l'API 23, niente setLineHeight). */
    private void lineHeight(TextView t, int dp) {
        t.setIncludeFontPadding(false);
        int natural = t.getPaint().getFontMetricsInt(null);
        t.setLineSpacing(U.dp(this, dp) - natural, 1f);
    }

    private static final String[] MENO = {"Meno interruzioni", "Meno doomscrolling", "Meno interferenze col tuo sonno"};
    private static final int MENO_HOLD = 3000, MENO_FADE = 540;

    /**
     * 0.26 (C46): sotto la promessa i tre «Meno…», uno per volta, in loop. Literata corsivo 500 a 20, #5f5f5a.
     * Ogni frase resta 3 s; il cambio è una dissolvenza incrociata di 540 ms (ease in-out) con 8 dp di spostamento,
     * così lo spazio non resta mai vuoto. Con «Rimuovi animazioni» resta ferma la prima frase.
     */
    private View menoLoop() {
        final android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        final TextView[] tv = new TextView[2];
        for (int i = 0; i < 2; i++) {
            TextView t = U.text(this, MENO[0], 20, 0xFF5F5F5A, false);
            t.setTypeface(U.SERIF_I);
            t.setGravity(Gravity.CENTER);
            t.setIncludeFontPadding(false);
            t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (i == 1) t.setAlpha(0f);
            tv[i] = t;
            box.addView(t, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        box.setContentDescription(MENO[0] + ", " + MENO[1] + ", " + MENO[2]);
        if (Motion.reduced(this)) return box;
        final float dy = U.dp(this, 8);
        final int[] at = {0};
        final Runnable[] next = new Runnable[1];
        next[0] = new Runnable() {
            public void run() {
                if (!box.isAttachedToWindow() || isFinishing()) return;
                TextView out = tv[at[0] % 2], in = tv[(at[0] + 1) % 2];
                at[0]++;
                in.setText(MENO[at[0] % MENO.length]);
                in.setTranslationY(dy);
                in.setAlpha(0f);
                out.animate().alpha(0f).translationY(-dy).setDuration(MENO_FADE).setInterpolator(Motion.DECELERA).start();
                in.animate().alpha(1f).translationY(0f).setDuration(MENO_FADE).setInterpolator(Motion.DECELERA).start();
                box.postDelayed(next[0], MENO_HOLD + MENO_FADE);
            }
        };
        box.postDelayed(next[0], MENO_HOLD);
        return box;
    }


    /**
     * 0.24 (Evolutiva 018): Android 13+, app installata fuori dal Play Store: i tre tocchi per sbloccare l'accesso alle notifiche,
     * su una schermata sola. Al ritorno da Android si accorge da sola: acceso, «Fatto, si continua» e dopo circa 1 s si va avanti;
     * ancora bloccato, «Non è ancora acceso» e «Riprova». «Salta» e ‹ chiudono la guida del tutto.
     */
    private void restrictedGuide() {
        final int ph = guide.phase;
        title(ph == GuidaPerm.OK ? "Android ha dato il via libera" : "Android blocca questo permesso");
        sub(ph == GuidaPerm.OK ? "L'accesso alle notifiche è acceso."
                : ph == GuidaPerm.STILL ? "Succede alle app installate fuori dal Play Store, e riguarda l'accesso alle notifiche."
                : "Succede alle app installate fuori dal Play Store, e riguarda l'accesso alle notifiche. Si sblocca una volta sola, poi torni qui.");
        if (ph == GuidaPerm.STILL) {
            LinearLayout info = U.row(this);
            info.setPadding(0, 0, 0, U.dp(this, 10));
            info.addView(U.text(this, "ⓘ", 18, U.INK, false));
            TextView m = U.text(this, "Non è ancora acceso. Manca il passo " + guide.missing() + ".", 15, U.INK, true);
            m.setPadding(U.dp(this, 10), 0, 0, 0);
            info.addView(m, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            info.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            body.addView(info, U.full());
        }
        // 0.16: il menu ⋮ compare solo dopo aver provato ad accendere l'interruttore grigio almeno una volta da questa installazione
        final String[] steps = {
                "Tocca «Prova ad accenderlo». Nell'elenco tocca −minus anche se è grigio, poi «OK».",
                "Apri «Info app». In alto a destra tocca ⋮, poi «Consenti impostazioni con restrizioni». Su alcuni telefoni la voce è in fondo alla pagina.",
                "Conferma con PIN o impronta e torna qui: l'interruttore si accende."};
        for (int i = 0; i < steps.length; i++) {
            boolean done = ph == GuidaPerm.OK || i < guide.step;
            boolean cur = ph != GuidaPerm.OK && i == guide.step;
            LinearLayout r = U.row(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(U.dp(this, 10), U.dp(this, 12), U.dp(this, 10), U.dp(this, 12));
            if (cur) r.setBackground(U.box(this, U.BG, U.INK, 14));
            TextView n = U.text(this, done ? "✓" : String.valueOf(i + 1), 14, done ? U.BG : U.INK, true);
            n.setGravity(Gravity.CENTER);
            n.setBackground(U.box(this, done || cur ? U.INK : U.BG, U.INK, 14));
            if (cur) n.setTextColor(U.BG);
            r.addView(n, new LinearLayout.LayoutParams(U.dp(this, 28), U.dp(this, 28)));
            TextView t = U.text(this, steps[i], cur ? 16 : 15, cur ? U.INK : U.MUTED, false);
            t.setPadding(U.dp(this, 14), 0, 0, 0);
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.setContentDescription("Passo " + (i + 1) + ": " + steps[i] + (done ? ". Fatto" : cur ? ". Tocca a te" : ""));
            LinearLayout.LayoutParams lp = U.full();
            lp.bottomMargin = U.dp(this, 6);
            body.addView(r, lp);
        }
        if (ph == GuidaPerm.OK) {
            // il via libera: il segno disegnato, «Fatto, si continua», e dopo circa 1 s si va avanti da soli
            final View check = new View(this) {
                @Override protected void onDraw(android.graphics.Canvas c) {
                    float w = getWidth(), h = getHeight(), r = Math.min(w, h) / 2f - 2f;
                    android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(U.dp(OnboardingActivity.this, 2));
                    p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                    p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
                    p.setColor(U.INK);
                    c.drawCircle(w / 2f, h / 2f, r, p);
                    android.graphics.Path path = new android.graphics.Path();
                    path.moveTo(w * 0.30f, h * 0.52f);
                    path.lineTo(w * 0.45f, h * 0.66f);
                    path.lineTo(w * 0.72f, h * 0.36f);
                    c.drawPath(path, p);
                }
            };
            check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(U.dp(this, 68), U.dp(this, 68));
            clp.gravity = Gravity.CENTER_HORIZONTAL;
            clp.topMargin = U.dp(this, 28);
            body.addView(check, clp);
            TextView fatto = U.title(this, "Fatto, si continua", 20, U.INK);
            fatto.setGravity(Gravity.CENTER);
            fatto.setPadding(0, U.dp(this, 14), 0, 0);
            fatto.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            body.addView(fatto, U.full());
            return; // niente piede: si prosegue da soli
        }
        final boolean[] open = {ph == GuidaPerm.STILL};
        final LinearLayout help = U.col(this);
        help.setPadding(U.dp(this, 14), U.dp(this, 12), U.dp(this, 14), U.dp(this, 12));
        help.setBackground(U.box(this, U.SURFACE, U.LINE, 14));
        help.addView(U.text(this, "Il ⋮ non c'è? Ripeti il passo 1 e chiudi il messaggio di Android toccando «OK», non con il gesto indietro del telefono. "
                + "Se ancora manca, riavvia il telefono e riprova. Con il Play Store questo passaggio non serve.", 13, U.INK, false));
        TextView gesto = U.text(this, "Per tornare in −minus da Android usa il gesto «indietro» del telefono. Il tasto ‹ qui sotto torna al passo prima.", 13, U.MUTED, false);
        gesto.setPadding(0, U.dp(this, 8), 0, 0);
        help.addView(gesto);
        help.setVisibility(open[0] ? View.VISIBLE : View.GONE);
        final TextView nf = U.text(this, "Non funziona?", 15, U.INK, false);
        nf.setPaintFlags(nf.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        nf.setMinHeight(U.dp(this, 48));
        nf.setGravity(Gravity.CENTER_VERTICAL);
        M.textButton(nf); // 0.30 (design system): pulsante testo
        nf.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { open[0] = !open[0]; help.setVisibility(open[0] ? View.VISIBLE : View.GONE); }
        });
        body.addView(nf, U.wrap());
        body.addView(help, U.full());
        primary(guide.button(), new Runnable() {
            public void run() {
                final int k = guide.step;
                if (k == 1) { guide.leave(); Onboarding.openAppInfo(OnboardingActivity.this); return; }
                guide.leave();
                openAndWatch(new Runnable() { public void run() { Onboarding.openListenerSettings(OnboardingActivity.this); } },
                        new Check() { public boolean ok() { return U.listenerEnabled(OnboardingActivity.this); } });
            }
        });
    }

}
