package it.essenziale.launcher;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.MetricAffectingSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * La ricerca (0.7): un solo accesso a persone, gruppi, app, impegni, azioni e impostazioni.
 * 0.12: tastiera chiusa all'apertura, ✕ in alto a destra. 0.13: Impostazioni come prima voce, sopra i recenti.
 * 0.24 (Evolutiva 020, contenitore B): schermo intero, campo in alto, risultati dall'alto in basso.
 * 0.28 (Evolutiva 027): ricerca compatta. Una colonna semplice: in alto Impostazioni e il campo (con ‹ dentro), sotto una
 * ScrollView normale. Niente intestazione sovrapposta, niente specchio sfocato, niente dissolvenze per riga: si apre in
 * meno di 200 ms. A campo vuoto: App (riga che scorre), Conversazioni aperte, Contatti e gruppi (riga che scorre) e,
 * se non c'è nessun obiettivo, il promemoria «Prova un obiettivo». Scrivendo: le ultime ricerche sotto il campo, poi
 * App in una riga, Contatti e gruppi in righe da 48 dp, Azioni. Regole di ordine e limiti in {@link Cerca}.
 */
public class SearchActivity extends BaseActivity {

    static final String K_PORTATA = "portata";     // pacchetto | nome
    static final String K_RECENT = "recent";       // tipo | valore | etichetta
    static final String K_RECENT_ON = "recent_on";
    static final int MAX_PORTATA = 8;
    static final String K_ORDER = "portata_people"; // 0.8: ordine di chi passa sempre (persone e gruppi)
    static final String K_ACTIVE_ON = "active_on";  // 0.8: conversazioni attive nella ricerca
    static final int MAX_ACTIVE = 3;
    // 0.28 (Evolutiva 027): tutto solo sul telefono, nelle preferenze
    static final String K_CHOSEN = "scelte";                   // chiave | quando (max 50)
    static final String K_QUERIES = "ultime_ricerche";         // testo | chiave | quando (max 20)
    static final String K_ASKED = "chiesto";                   // la domanda «Tastiera sempre aperta?» è già stata fatta
    static final String K_GOALS_HIDDEN = "obiettivi_nascosti_fino"; // «Non ora»: fino a quando (ms)
    private static final int REQ_VOICE = 21;
    private static final String CLAUDE_PKG = "com.anthropic.claude";

    private LinearLayout results;
    private LinearLayout suggestBox;       // le ultime ricerche, sotto il campo
    private View keyStrip;                 // «Tastiera sempre aperta?», in fondo alla finestra (sopra la tastiera)
    private ScrollView scroll;
    private EditText query;
    private View clear;
    private View mic;
    private List<U.AppInfo> apps;
    private Runnable best;                 // ciò che apre Invio; null senza risultati
    private boolean scheduled;             // un solo ridisegno per frame
    private boolean wantKeyboard;          // la tastiera si apre appena la finestra ha il focus
    private boolean programmatic;          // lo scorrimento l'ho fatto io, non il dito
    private String lastQ = "";
    private final Map<String, Runnable> runs = new HashMap<String, Runnable>(); // chiave del risultato → cosa apre (per le ultime ricerche)
    private final android.os.Handler announce = new android.os.Handler();
    // ricerche lente (rubrica, calendario) fuori dal thread principale; le icone in una coda a parte
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService iconIo = Executors.newSingleThreadExecutor();
    private List<U.Event> events;          // impegni dei prossimi 30 giorni, letti una volta
    private List<Hit> rubricaHits = new ArrayList<Hit>();
    private String rubricaAsked = "";
    private List<Hit> numberHits = new ArrayList<Hit>();
    private String numberAsked = "";
    private final Map<String, Set<String>> favNums = new HashMap<String, Set<String>>(); // numeri dei preferiti, riempiti in sottofondo
    private boolean numsReady, numsAsked;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // 0.28 (Evolutiva 027): una colonna: intestazione, ultime ricerche, ScrollView normale, striscia della tastiera
        final LinearLayout root = U.col(this);
        root.setBackgroundColor(U.BG);

        // 0.29: il campo a pillola da 56 dp con ‹ dentro e, fuori a destra, il pulsante Impostazioni da 48 dp
        LinearLayout bar = U.row(this);
        bar.setPadding(U.dp(this, 12), U.dp(this, 12), U.dp(this, 4), 0);
        final ImageView set = iconButton("ic_impostazioni", "Impostazioni", U.INK, 24, Tokens.TOUCH_MIN);
        set.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(SearchActivity.this, SettingsActivity.class).putExtra("back", "Cerca")); }
        });
        LinearLayout field = U.row(this);
        M.tonal(field, 28); // 0.29: superficie tonale, senza contorno
        field.setPadding(U.dp(this, 6), U.dp(this, 6), U.dp(this, 6), U.dp(this, 6));
        ImageView back = iconButton("ic_indietro", "Indietro, chiude la ricerca", U.INK, 24, 44);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        field.addView(back, new LinearLayout.LayoutParams(U.dp(this, 44), U.dp(this, 44)));
        query = new EditText(this);
        query.setHint("Cerca o chiedi");
        query.setHintTextColor(U.MUTED); // 0.29: su surface-2 il segnaposto è ink-muted (ink-hint non arriva a 4,5:1)
        query.setTextColor(U.INK);
        query.setTextSize(16);
        query.setTypeface(U.SANS);
        query.setBackground(null);
        query.setPadding(U.dp(this, 4), 0, 0, 0);
        query.setGravity(Gravity.CENTER_VERTICAL);
        query.setSingleLine(true);
        query.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        query.setImeOptions(EditorInfo.IME_ACTION_GO);
        query.setId(View.generateViewId());
        field.addView(query, new LinearLayout.LayoutParams(0, U.dp(this, 44), 1f));
        ImageView cl = iconButton("ic_chiudi", "Cancella la ricerca", U.INK, 20, 44);
        cl.setVisibility(View.GONE);
        cl.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { query.setText(""); } });
        clear = cl;
        field.addView(clear, new LinearLayout.LayoutParams(U.dp(this, 44), U.dp(this, 44)));
        MicView mic = new MicView(this, true); // 0.19 (Evolutiva 014): microfono a contorno, 44 x 44 come in home
        this.mic = mic; // 0.29: con del testo la ✕ prende il suo posto
        mic.setContentDescription("Microfono, comando vocale");
        mic.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { voice(); } });
        field.addView(mic, new LinearLayout.LayoutParams(U.dp(this, 44), U.dp(this, 44)));
        bar.addView(field, new LinearLayout.LayoutParams(0, U.dp(this, 56), 1f));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(U.dp(this, Tokens.TOUCH_MIN), U.dp(this, Tokens.TOUCH_MIN));
        slp.leftMargin = U.dp(this, 4);
        bar.addView(set, slp);
        root.addView(bar, U.full());
        // TalkBack: il campo viene letto per primo
        back.setAccessibilityTraversalAfter(query.getId());

        // le ultime ricerche: un riquadro sotto il campo, solo mentre si scrive
        suggestBox = U.col(this);
        suggestBox.setBackground(U.box(this, U.SURFACE, U.LINE, 16));
        suggestBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams sblp = U.full();
        sblp.leftMargin = U.dp(this, 12);
        sblp.rightMargin = U.dp(this, 12);
        sblp.topMargin = U.dp(this, 8);
        root.addView(suggestBox, sblp);

        // una ScrollView normale (0.28: niente padding pari all'intestazione, niente specchio)
        scroll = new ScrollView(this) {
            @Override public boolean onInterceptTouchEvent(MotionEvent e) {
                boolean r = super.onInterceptTouchEvent(e);
                if (r && e.getActionMasked() == MotionEvent.ACTION_MOVE) hideKeyboard(); // la tastiera si chiude scorrendo
                return r;
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        results = U.col(this);
        results.setPadding(0, 0, 0, U.dp(this, 24));
        scroll.addView(results, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // la prima volta: «Tastiera sempre aperta?». Scelta: la striscia sta in fondo alla colonna e la finestra è adjustResize
        // (manifest), quindi la colonna finisce sopra la tastiera e la striscia con lei; così non dipende dall'altezza della tastiera
        boolean asked = U.prefs(this).getBoolean(K_ASKED, false) || U.prefs(this).contains(U.K_KEYBOARD); // chi l'aveva già scelta in Impostazioni non ha niente da rispondere
        keyStrip = keyboardStrip();
        keyStrip.setVisibility(asked ? View.GONE : View.VISIBLE);
        root.addView(keyStrip, U.full());
        setContentView(root);

        query.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { render(); }
        });
        query.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int id, KeyEvent e) { if (best != null) best.run(); return true; }
        });
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        // la tastiera: la prima volta si apre (con la domanda sopra); poi vale «Apri sempre la tastiera»
        wantKeyboard = !asked || U.prefs(this).getBoolean(U.K_KEYBOARD, false);
        if (getIntent().getBooleanExtra("voice", false)) { wantKeyboard = false; voice(); }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && wantKeyboard) {
            wantKeyboard = false;
            query.requestFocus();
            query.post(new Runnable() {
                public void run() {
                    if (isFinishing()) return;
                    android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(query, 0);
                }
            });
        }
    }

    /** 0.28 (Evolutiva 027): «Tastiera sempre aperta?» con «No» e «Sì». La risposta è l'interruttore «Apri sempre la tastiera». */
    private View keyboardStrip() {
        LinearLayout s = U.row(this);
        s.setBackgroundColor(U.CHIP);
        s.setPadding(U.dp(this, 22), U.dp(this, 6), U.dp(this, 12), U.dp(this, 6));
        TextView q = U.text(this, "Tastiera sempre aperta?", 15, U.INK, false);
        s.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        s.addView(answerButton("No", false), answerLp());
        s.addView(answerButton("Sì", true), answerLp());
        s.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        return s;
    }

    private LinearLayout.LayoutParams answerLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, U.dp(this, 36));
        lp.leftMargin = U.dp(this, 10);
        return lp;
    }

    private TextView answerButton(final String label, final boolean yes) {
        TextView t = U.text(this, label, 15, yes ? U.BG : U.INK, yes);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(U.dp(this, 62));
        t.setPadding(U.dp(this, 16), 0, U.dp(this, 16), 0);
        if (yes) Press.primary(t, U.INK, 18); else Press.outlined(t, android.graphics.Color.TRANSPARENT, U.BORDER, 18);
        t.setClickable(true);
        t.setFocusable(true);
        t.setContentDescription(yes ? "Sì, apri sempre la tastiera" : "No, la tastiera non si apre da sola");
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                U.prefs(SearchActivity.this).edit().putBoolean(U.K_KEYBOARD, yes).putBoolean(K_ASKED, true).apply();
                keyStrip.setVisibility(View.GONE);
                Motion.scatto(v);
                Motion.say(query, yes ? "La tastiera si aprirà sempre. Si cambia in Impostazioni" : "La tastiera non si aprirà da sola. Si cambia in Impostazioni");
            }
        });
        return t;
    }

    /** Un'icona della direzione A che si tocca: riquadro di {@code boxDp}, icona di {@code sizeDp}, alone da premuta. */
    private ImageView iconButton(String name, String desc, int color, int sizeDp, int boxDp) {
        ImageView v = Ic.view(this, name, color, sizeDp);
        if (v == null) v = new ImageView(this);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = U.dp(this, (boxDp - sizeDp) / 2f);
        v.setPadding(pad, pad, pad, pad);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        v.setContentDescription(desc);
        v.setClickable(true);
        v.setFocusable(true);
        Press.icon(v, null);
        return v;
    }

    private void hideKeyboard() {
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && query != null) imm.hideSoftInputFromWindow(query.getWindowToken(), 0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 0.28: il contenuto a campo vuoto si costruisce subito, con i dati in memoria (AppCache); se l'elenco delle app non
        // c'è ancora si legge in sottofondo e si disegna appena arriva. Le icone si caricano senza bloccare (iconIo).
        apps = AppCache.peek();
        loadEvents();
        if (apps != null) renderNow();
        else io.execute(new Runnable() {
            public void run() {
                final List<U.AppInfo> l = AppCache.get(SearchActivity.this);
                runOnUiThread(new Runnable() { public void run() { if (!isFinishing()) { apps = l; renderNow(); } } });
            }
        });
    }

    /** 0.28: esce con la tastiera che si chiude e, al massimo, una dissolvenza RAPIDO (nessuna con «Rimuovi animazioni»). */
    @Override
    public void finish() {
        hideKeyboard();
        super.finish();
        Motion.closeSearch(this);
    }

    @Override
    protected void onDestroy() {
        announce.removeCallbacksAndMessages(null);
        io.shutdownNow();
        iconIo.shutdownNow();
        super.onDestroy();
    }

    // ---------- Ricerche lente, fuori dal thread principale ----------

    /** Gli impegni dei prossimi 30 giorni si leggono una volta (e a ogni ritorno); poi si filtrano a ogni lettera senza interrogare il calendario. */
    private void loadEvents() {
        if (!U.hasCalendar(this)) { events = null; return; }
        final long from = System.currentTimeMillis() - 3600000L, to = U.startOfDay(30);
        io.execute(new Runnable() {
            public void run() {
                final List<U.Event> list = U.events(SearchActivity.this, from, to);
                runOnUiThread(new Runnable() { public void run() { if (isFinishing()) return; events = list; render(); } });
            }
        });
    }

    /** Rubrica per nome: una richiesta alla volta; arriva dopo le persone di −minus e le app, che si vedono subito. */
    private void askRubrica(final String q) {
        if (q.equals(rubricaAsked) || !Onboarding.hasContacts(this) || Cerca.norm(q).length() < 2) return;
        rubricaAsked = q;
        io.execute(new Runnable() {
            public void run() {
                final List<Hit> found = rubrica(q);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing()) return;
                        rubricaHits = found;
                        render();
                    }
                });
            }
        });
    }

    /** Rubrica per numero: i contatti il cui numero contiene le cifre scritte. */
    private void askNumbers(final String digits) {
        if (digits.equals(numberAsked) || !Onboarding.hasContacts(this)) return;
        numberAsked = digits;
        io.execute(new Runnable() {
            public void run() {
                final List<Hit> found = numberContacts(digits);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing()) return;
                        numberHits = found;
                        render();
                    }
                });
            }
        });
    }



    // ---------- Ridisegno: una volta per frame, ricostruito da capo (poche righe, tutto in memoria) ----------

    private final Runnable renderRun = new Runnable() { public void run() { scheduled = false; renderNow(); } };

    private void render() {
        if (scheduled || results == null) return;
        scheduled = true;
        results.postOnAnimation(renderRun);
    }

    private void renderNow() {
        if (results == null) return;
        if (apps == null) { apps = AppCache.peek(); if (apps == null) return; } // arriva da onResume appena l'elenco è pronto
        String q = query.getText().toString().trim();
        // ✕ del campo: c'è solo quando c'è testo
        boolean typed = query.getText().length() > 0;
        clear.setVisibility(typed ? View.VISIBLE : View.GONE);
        if (mic != null) mic.setVisibility(typed ? View.GONE : View.VISIBLE); // 0.29: la ✕ al posto del microfono
        // lo scorrimento si azzera solo se il testo diventa vuoto o cambia la prima lettera
        if (Cerca.resetsScroll(lastQ, q)) { programmatic = true; scroll.scrollTo(0, 0); programmatic = false; }
        lastQ = q;
        best = null;
        hitsNow = 0;
        bestLabel = null;
        runs.clear();
        results.removeAllViews();
        if (q.length() == 0) buildEmpty(); else buildTyped(q);
        updateSuggest(q);
        // un solo annuncio, 600 ms dopo l'ultimo cambiamento, mai uno a tasto
        announce.removeCallbacksAndMessages(null);
        if (q.length() > 0) {
            final String say = Cerca.announcement(bestLabel, hitsNow);
            announce.postDelayed(new Runnable() { public void run() { Motion.say(results, say); } }, 600);
        }
    }

    private int hitsNow;
    private String bestLabel;

    // ---------- Il modello: righe e tessere ----------

    private static final int L_APP = 0, L_PERSON = 1, L_ICON = 2;
    private static final int T_APP = 0, T_PERSON = 1, T_GROUP = 2, T_EDIT = 3;

    private static final class Item {
        int lead;
        String key, title, sub, q, pkg, cls, icon, desc, dupSub;
        boolean personRow;
        boolean first; // 0.28.1: il primo risultato (quello di Invio), evidenziato di qualunque tipo
        /** 0.26 (Evolutiva 021): un gruppo (badge quadrato con l'icona), le app con cui si apre (codici WA, TG, SMS, TEL) e lo stato «○ fino alle…». */
        boolean isGroup;
        List<String> codes;
        String status;
        Runnable run;
        Runnable statusRun; // 0.28.1 (Evolutiva 028): tocco su «○ fino alle…» o pressione lunga: Preferito / In Per te / In Altro

        static Item row(String key, int lead, String title) { Item i = new Item(); i.key = key; i.lead = lead; i.title = title; return i; }
    }

    /** 0.28 (Evolutiva 027): una tessera delle righe che scorrono di lato: icona o cerchio da 44 dp e l'etichetta sotto. */
    private TextView lastHead; // 0.31: l'intestazione dell'ultima sezione, per l'avviso durante il riordino

    private static final class Tile {
        int kind;
        String label, q, pkg, cls, desc;
        boolean first; // 0.28.1: il primo risultato, evidenziato
        Runnable run;
    }

    private Item iconRow(String key, String icon, String title, Runnable run) {
        Item i = Item.row(key, L_ICON, title);
        i.icon = icon; i.run = run;
        return i;
    }

    private Item personItem(String key, String name, String sub, Runnable run) {
        Item i = Item.row(key, L_PERSON, name);
        i.sub = sub; i.run = run; i.personRow = true;
        return i;
    }

    /**
     * 0.26 (Evolutiva 021): persona o gruppo con le icone delle app sotto il nome al posto di «Gruppo» o «WhatsApp e Telegram».
     * Senza app note resta il testo di prima (per un gruppo «Gruppo»).
     */
    private static void channels(Item it, boolean group, List<String> codes) {
        it.isGroup = group;
        if (codes != null && !codes.isEmpty()) { it.codes = codes; if ("Gruppo".equals(it.sub)) it.sub = null; }
        else if (group && it.sub == null) it.sub = "Gruppo";
    }

    /** 0.26 (Evolutiva 021): le app con cui si apre ogni persona o gruppo noto (nome normalizzato → codici). */
    private Map<String, List<String>> channelCodes() {
        Map<String, List<String>> m = new HashMap<String, List<String>>();
        for (Rules.Conv c : Convs.load(this)) {
            if (c.code == null) continue;
            List<String> l = new ArrayList<String>();
            l.add(c.code);
            String k = Cerca.norm(Rules.groupName(c.name));
            if (!m.containsKey(k)) m.put(k, l);
        }
        for (Rules.Person p : Rules.people(U.cfg(this, U.K_CONTACTS, U.DEF_CONTACTS)))
            m.put(Cerca.norm(p.name), new ArrayList<String>(p.apps.isEmpty() ? java.util.Collections.singletonList("WA") : p.apps));
        return m;
    }

    /** 0.26 (Evolutiva 021): «○ fino alle 21:01», lo stato di una conversazione aperta con chi non è tra i preferiti. */
    private static String openStatus(long until) { return Pass.OPEN + "fino alle " + U.hhmm(until); }

    private Item appItem(final U.AppInfo a, Set<String> paused, final boolean tap) {
        Item i = Item.row("a:" + a.pkg, L_APP, a.label);
        i.pkg = a.pkg; i.cls = a.cls;
        if (paused.contains(a.pkg)) i.sub = "si apre dopo " + U.pauseSeconds(this) + " secondi";
        i.run = new Runnable() { public void run() { tapped = tap; openApp(a.pkg, a.label); } };
        return i;
    }

    private Tile tileOf(Item it) {
        Tile t = new Tile();
        t.kind = T_APP;
        t.label = it.title; t.q = it.q; t.pkg = it.pkg; t.cls = it.cls; t.run = it.run;
        t.desc = it.title + (it.sub != null ? ", " + it.sub : "");
        t.first = it.first;
        if (t.first) t.desc = Cerca.firstDesc(t.desc);
        return t;
    }

    // ---------- Campo vuoto: App, Conversazioni aperte, Contatti e gruppi, promemoria obiettivi ----------

    private void buildEmpty() {
        Set<String> paused = U.pausedPkgs(this);
        long now = System.currentTimeMillis();
        Map<String, U.AppInfo> byPkg = new HashMap<String, U.AppInfo>();
        for (U.AppInfo a : apps) byPkg.put(a.pkg, a);

        // APP: solo quelle «A portata» (le preferite scelte), nell'ordine scelto; in fondo «Modifica».
        // 0.28.1: le app aperte dalla ricerca non entrano più in questa riga: restano solo nelle ultime ricerche
        List<Tile> appTiles = new ArrayList<Tile>();
        List<String> portataPkgs = new ArrayList<String>();
        for (String[] r : portataFrom(this, apps)) portataPkgs.add(r[0]);
        for (String pkg : Cerca.appRow(portataPkgs, byPkg.keySet())) appTiles.add(tileOf(appItem(byPkg.get(pkg), paused, true)));
        Runnable editApps = new Runnable() { public void run() { startActivity(new Intent(SearchActivity.this, AppPreferiteActivity.class).putExtra("back", "Cerca")); } };
        addHead("App");
        if (appTiles.isEmpty()) addEmptyLine(Cerca.VUOTO_APP, editApps);
        else { appTiles.add(editTile("Modifica", "Modifica le app preferite", editApps)); addStrip(appTiles, R_APPS); }

        // CONVERSAZIONI APERTE: chi non è tra i preferiti, con «○ fino alle…»; la sezione sparisce se non ce ne sono
        final List<String[]> fixed = fixedPeople(this);
        Set<String> favs = new HashSet<String>();
        for (String[] f : fixed) favs.add(Cerca.norm(f[0]));
        List<Rules.Conv> open = new ArrayList<Rules.Conv>();
        if (U.prefs(this).getBoolean(K_ACTIVE_ON, true)) {
            Map<String, Rules.Conv> byKey = new HashMap<String, Rules.Conv>();
            for (Rules.Conv c : Convs.load(this)) {
                if (!(c.isOpen(now) && c.listed(now)) || Rules.isCallTitle(c.name)) continue;
                String k = Cerca.norm(Rules.groupName(c.name));
                if (favs.contains(k)) continue;
                Rules.Conv o = byKey.get(k);
                if (o == null || c.until > o.until) byKey.put(k, c);
            }
            if (!byKey.isEmpty()) {
                // lo stesso preferito con un altro nome (stesso numero): si controlla in sottofondo, la prima volta
                if (numsReady) { for (java.util.Iterator<Rules.Conv> it = byKey.values().iterator(); it.hasNext(); ) if (fixedMatch(it.next(), fixed, favNums) != null) it.remove(); }
                else prepareFavNums(fixed);
                open.addAll(byKey.values());
            }
        }
        Collections.sort(open, new Comparator<Rules.Conv>() {
            public int compare(Rules.Conv a, Rules.Conv b) { return Long.compare(Rules.touched(b), Rules.touched(a)); }
        });
        if (open.size() > MAX_ACTIVE) open = new ArrayList<Rules.Conv>(open.subList(0, MAX_ACTIVE));
        if (!open.isEmpty()) {
            Set<String> groups = groupNames();
            Map<String, List<String>> codesOf = channelCodes();
            addHead("Conversazioni aperte");
            for (final Rules.Conv c : open) {
                final String name = Rules.groupName(c.name);
                String k = Cerca.norm(name);
                Item it = personItem("p:" + k, name, null, new Runnable() { public void run() { openConversation(name, c.code, c.group); } });
                List<String> cc = codesOf.get(k);
                if (cc == null && c.code != null) cc = new ArrayList<String>(Collections.singletonList(c.code));
                channels(it, c.group || groups.contains(k), cc);
                it.status = openStatus(c.until);
                final boolean isGroup = c.group || groups.contains(k);
                final String code = c.code;
                it.statusRun = new Runnable() {
                    public void run() { Pass.sheetOpen(SearchActivity.this, code, name, isGroup, new Runnable() { public void run() { render(); } }); }
                };
                results.addView(new RowView(it));
            }
        }

        // CONTATTI E GRUPPI: i preferiti nell'ordine scelto, cerchi (i gruppi un quadrato); in fondo «Modifica» (Preferiti)
        Runnable editPeople = new Runnable() { public void run() { startActivity(SettingsActivity.peopleIntent(SearchActivity.this, "Cerca")); } };
        if (fixed.isEmpty()) {
            addHead("Contatti"); // come nella scheda E027_vuoti
            addEmptyLine(Cerca.VUOTO_CONTATTI, editPeople);
        } else {
            addHead("Contatti e gruppi");
            List<Tile> pt = new ArrayList<Tile>();
            for (final String[] f : fixed) {
                Tile t = new Tile();
                t.kind = "g".equals(f[2]) ? T_GROUP : T_PERSON;
                t.label = f[0];
                t.desc = f[0] + ("g".equals(f[2]) ? ", gruppo" : "");
                t.run = new Runnable() { public void run() { openFixed(f); } };
                pt.add(t);
            }
            pt.add(editTile("Modifica", "Modifica i contatti preferiti", editPeople));
            addStrip(pt, R_PEOPLE);
        }

        if (goalsReminder()) addGoalsBox();
    }

    private Tile editTile(String label, String desc, Runnable run) {
        Tile t = new Tile();
        t.kind = T_EDIT; t.label = label; t.desc = desc; t.run = run;
        return t;
    }

    /** I numeri dei preferiti si leggono dalla rubrica una volta, fuori dal thread principale; poi si ridisegna. */
    private void prepareFavNums(final List<String[]> fixed) {
        if (numsAsked) return;
        numsAsked = true;
        io.execute(new Runnable() {
            public void run() {
                final Map<String, Set<String>> m = new HashMap<String, Set<String>>();
                for (Rules.Person p : Rules.people(U.cfg(SearchActivity.this, U.K_CONTACTS, U.DEF_CONTACTS))) {
                    for (String[] f : fixed) if (!"g".equals(f[2]) && p.name.equals(f[0])) m.put(f[0], new HashSet<String>(Nums.forPerson(SearchActivity.this, p)));
                }
                for (String[] f : fixed) if (!m.containsKey(f[0])) m.put(f[0], new HashSet<String>());
                runOnUiThread(new Runnable() { public void run() { if (isFinishing()) return; favNums.putAll(m); numsReady = true; render(); } });
            }
        });
    }

    /** 0.28 (Evolutiva 027): il promemoria c'è solo senza obiettivi attivi, a onboarding finito, e se «Non ora» non l'ha nascosto. */
    private boolean goalsReminder() {
        if (Onboarding.firstRun(this) || Goals.count(this) != 0) return false;
        return !Cerca.goalsHidden(System.currentTimeMillis(), U.prefs(this).getLong(K_GOALS_HIDDEN, 0));
    }

    private static final String[] GOAL_NAMES = {"Meno interruzioni", "Meno doomscrolling", "Meno interferenze sul sonno"};

    private void addGoalsBox() {
        final Context c = this;
        LinearLayout box = U.col(c);
        GradientDrawable g = new GradientDrawable();
        g.setColor(U.SURFACE);
        g.setCornerRadius(U.dp(c, 14));
        g.setStroke(Math.max(1, U.dp(c, 1)), U.INK);
        box.setBackground(g);
        box.setPadding(U.dp(c, 16), U.dp(c, 8), U.dp(c, 16), U.dp(c, 4));
        LinearLayout head = U.row(c);
        TextView title = U.text(c, "PROVA UN OBIETTIVO", 12, U.MUTED, true);
        title.setLetterSpacing(0.08f);
        U.heading(title);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView later = U.text(c, "", 13, U.INK, false);
        Pass.asLink(later, "Non ora");
        later.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        later.setMinHeight(U.dp(c, 44));
        later.setPadding(U.dp(c, 12), 0, 0, 0);
        later.setClickable(true);
        later.setFocusable(true);
        later.setContentDescription("Non ora, nascondi il promemoria per 30 giorni");
        M.textButton(later); // 0.30 (design system): pulsante testo
        later.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                U.prefs(SearchActivity.this).edit().putLong(K_GOALS_HIDDEN, Cerca.goalsHiddenUntil(System.currentTimeMillis())).apply();
                Motion.scatto(v);
                renderNow();
            }
        });
        head.addView(later, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(head, U.full());
        for (int i = 0; i < GOAL_NAMES.length; i++) {
            if (i > 0) box.addView(U.divider(c));
            final String goal = Goals.ALL[i];
            LinearLayout r = U.row(c);
            r.setMinimumHeight(U.dp(c, 48));
            TextView t = U.text(c, "", 16, U.INK, false);
            SpannableString s = new SpannableString(GOAL_NAMES[i] + " · 1 minuto");
            s.setSpan(new Bold(), 0, GOAL_NAMES[i].length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            t.setText(s);
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(M.chevron(c), new LinearLayout.LayoutParams(U.dp(c, 24), U.dp(c, 24))); // 0.30: la freccia vera
            r.setClickable(true);
            r.setFocusable(true);
            r.setContentDescription(GOAL_NAMES[i] + ", 1 minuto");
            Press.row(r);
            // lo stesso contratto di Impostazioni: i passi di quell'obiettivo, poi lo accende
            r.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { startActivity(new Intent(SearchActivity.this, OnboardingActivity.class).putExtra("goal", goal)); }
            });
            box.addView(r, U.full());
        }
        LinearLayout.LayoutParams lp = U.full();
        lp.leftMargin = U.dp(c, 12);
        lp.rightMargin = U.dp(c, 12);
        lp.topMargin = U.dp(c, 24);
        results.addView(box, lp);
    }

    /** I nomi (normalizzati) dei gruppi che −minus conosce. */
    private Set<String> groupNames() {
        Set<String> out = new HashSet<String>();
        for (Rules.Conv c : Convs.load(this)) if (c.group) out.add(Cerca.norm(Rules.groupName(c.name)));
        for (String[] r : U.rows(U.prefs(this).getString(U.K_GROUPS, ""))) if (r.length > 0) out.add(Cerca.norm(Rules.groupName(r[0])));
        return out;
    }

    /** Apre una conversazione aperta: come persona o gruppo noto, altrimenti dalla notifica vista. */
    private void openConversation(String name, String code, boolean group) {
        for (Hit h : peopleLocal(name)) if (Cerca.norm(h.name).equals(Cerca.norm(name))) { openHit(h); return; }
        Hit h = new Hit();
        h.name = name; h.code = code; h.group = group;
        openHit(h);
    }

    // ---------- Le viste: titoli, righe, tessere, stati vuoti ----------

    private void addHead(String title) {
        TextView label = U.text(this, title.toUpperCase(Locale.ITALY), 12, U.MUTED, true);
        label.setLetterSpacing(0.12f);
        label.setContentDescription(title);
        label.setPadding(U.dp(this, 22), U.dp(this, 18), U.dp(this, 22), U.dp(this, 4));
        U.heading(label);
        results.addView(label, U.full());
        lastHead = label;
    }

    private void addNote(String text) {
        TextView t = U.text(this, text, 15, U.MUTED, false);
        t.setPadding(U.dp(this, 22), U.dp(this, 12), U.dp(this, 22), U.dp(this, 4));
        results.addView(t, U.full());
    }

    /** Stato vuoto di una sezione: il testo e «Aggiungi ›» sottolineato, che porta alla pagina di «Modifica». */
    private void addEmptyLine(String text, final Runnable choose) {
        LinearLayout r = U.row(this);
        r.setMinimumHeight(U.dp(this, 48));
        r.setPadding(U.dp(this, 22), U.dp(this, 4), U.dp(this, 22), U.dp(this, 4));
        r.addView(U.text(this, text, 15, U.MUTED, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView link = U.text(this, "", 15, U.INK, false);
        Pass.asLink(link, Cerca.AGGIUNGI); // 0.28.1: era «Scegli ›"
        link.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        link.setMinHeight(U.dp(this, 44));
        link.setPadding(U.dp(this, 12), 0, 0, 0);
        link.setClickable(true);
        link.setFocusable(true);
        link.setContentDescription("Aggiungi");
        M.textButton(link); // 0.30 (design system): pulsante testo
        link.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { choose.run(); } });
        r.addView(link, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        results.addView(r, U.full());
    }

    /**
     * Una riga che scorre di lato: la larghezza di ogni tessera è tale che si vedono 5 elementi interi e il sesto tagliato
     * a metà, così si capisce che continua (non c'è un numero fisso di elementi).
     */
    private void addStrip(List<Tile> tiles) { addStrip(tiles, 0); }

    static final int R_APPS = 1, R_PEOPLE = 2; // 0.31: le due righe dei preferiti si riordinano
    private static final int A_LEFT = 0x7f5a0001, A_RIGHT = 0x7f5a0002;

    private void addStrip(List<Tile> tiles, final int reorder) {
        int pad = U.dp(this, 12);
        final int cell = Math.round((getResources().getDisplayMetrics().widthPixels - pad) / 5.5f);
        final HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        final LinearLayout row = U.row(this);
        row.setPadding(pad, 0, pad, 0);
        final Map<View, String> keys = new HashMap<View, String>();
        final TextView head = lastHead;
        for (Tile t : tiles) {
            View v = tileView(t, cell);
            row.addView(v, new LinearLayout.LayoutParams(cell, ViewGroup.LayoutParams.WRAP_CONTENT));
            String key = t.kind == T_APP ? t.pkg : (t.kind == T_PERSON || t.kind == T_GROUP) ? t.label : null;
            if (reorder != 0 && key != null) {
                keys.put(v, key);
                reorderable(v, row, hs, head, keys, reorder, cell);
            }
        }
        if (reorder != 0) row.setOnDragListener(new View.OnDragListener() {
            public boolean onDrag(View r, android.view.DragEvent e) { return onStripDrag(e, row, hs, head, keys, reorder, cell); }
        });
        hs.addView(row, new HorizontalScrollView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        results.addView(hs, U.full());
    }

    // ---------- 0.31: riordino con pressione lunga e trascinamento ----------

    private List<String> stripOrder(LinearLayout row, Map<View, String> keys) {
        List<String> out = new ArrayList<String>();
        for (int i = 0; i < row.getChildCount(); i++) { String k = keys.get(row.getChildAt(i)); if (k != null) out.add(k); }
        return out;
    }

    private List<String> dragStart; // l'ordine prima del trascinamento

    private void reorderable(final View v, final LinearLayout row, final HorizontalScrollView hs, final TextView head,
                             final Map<View, String> keys, final int kind, final int cell) {
        v.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View x) {
                if (query.getText().length() > 0) return false; // durante una ricerca i risultati hanno il loro ordine
                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                dragStart = stripOrder(row, keys);
                View.DragShadowBuilder sh = new View.DragShadowBuilder(v) {
                    @Override public void onProvideShadowMetrics(android.graphics.Point size, android.graphics.Point touch) {
                        super.onProvideShadowMetrics(size, touch);
                        if (!Motion.reduced(SearchActivity.this)) { size.set(Math.round(size.x * 1.1f), Math.round(size.y * 1.1f)); touch.set(size.x / 2, size.y / 2); }
                    }
                    @Override public void onDrawShadow(android.graphics.Canvas c) {
                        if (!Motion.reduced(SearchActivity.this)) c.scale(1.1f, 1.1f);
                        super.onDrawShadow(c);
                    }
                };
                @SuppressWarnings("deprecation") boolean ok = v.startDrag(android.content.ClipData.newPlainText("", ""), sh, v, 0);
                if (!ok) return false;
                ghost(v, true);
                if (head != null) head.setText(head.getContentDescription().toString().toUpperCase(Locale.ITALY) + " · TRASCINA PER CAMBIARE POSTO");
                return true;
            }
        });
        // TalkBack: «Sposta a sinistra» e «Sposta a destra», senza trascinare
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View h, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(h, info);
                int i = row.indexOfChild(h), n = stripOrder(row, keys).size();
                if (i > 0) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(A_LEFT, "Sposta a sinistra"));
                if (i < n - 1) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(A_RIGHT, "Sposta a destra"));
            }
            @Override public boolean performAccessibilityAction(View h, int action, Bundle args) {
                if (action != A_LEFT && action != A_RIGHT) return super.performAccessibilityAction(h, action, args);
                List<String> before = stripOrder(row, keys);
                int i = row.indexOfChild(h), to = action == A_LEFT ? i - 1 : i + 1;
                if (to < 0 || to >= before.size()) return true;
                saveStrip(kind, before, Cerca.move(before, i, to));
                return true;
            }
        });
    }

    /** Il posto libero: l'icona sparisce, resta un contorno tratteggiato. */
    private void ghost(View v, boolean on) {
        LinearLayout col = (LinearLayout) v;
        View icon = col.getChildAt(0), lab = col.getChildAt(1);
        if (on) {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(U.dp(this, 12));
            g.setStroke(Math.max(1, U.dp(this, 2)), U.BORDER, U.dp(this, 4), U.dp(this, 3));
            icon.setAlpha(0f);
            lab.setAlpha(0f);
            col.setForeground(new android.graphics.drawable.InsetDrawable(g, U.dp(this, 7), U.dp(this, 8), U.dp(this, 7), col.getHeight() - U.dp(this, 8) - U.dp(this, 44)));
        } else {
            icon.setAlpha(1f);
            lab.setAlpha(1f);
            col.setForeground(null);
        }
    }

    private boolean onStripDrag(android.view.DragEvent e, LinearLayout row, HorizontalScrollView hs, TextView head,
                                Map<View, String> keys, int kind, int cell) {
        Object st = e.getLocalState();
        if (!(st instanceof View) || ((View) st).getParent() != row) return false; // solo nella sua riga
        View v = (View) st;
        switch (e.getAction()) {
            case android.view.DragEvent.ACTION_DRAG_STARTED: return true;
            case android.view.DragEvent.ACTION_DRAG_LOCATION: {
                int n = stripOrder(row, keys).size();
                int to = Cerca.dropIndex(e.getX() - row.getPaddingLeft(), cell, n);
                int from = row.indexOfChild(v);
                if (to != from) {
                    android.transition.TransitionManager.beginDelayedTransition(row, Motion.reduced(this) ? new android.transition.Fade() : new android.transition.ChangeBounds().setDuration(Motion.RAPIDO));
                    row.removeView(v);
                    row.addView(v, to);
                }
                // vicino ai bordi la riga scorre da sola
                float x = e.getX() - hs.getScrollX();
                if (x < cell * 0.6f) hs.smoothScrollBy(-cell / 2, 0);
                else if (x > hs.getWidth() - cell * 0.6f) hs.smoothScrollBy(cell / 2, 0);
                return true;
            }
            case android.view.DragEvent.ACTION_DROP: return true;
            case android.view.DragEvent.ACTION_DRAG_ENDED: {
                ghost(v, false);
                if (head != null) head.setText(head.getContentDescription().toString().toUpperCase(Locale.ITALY));
                List<String> after = stripOrder(row, keys);
                List<String> before = dragStart;
                dragStart = null;
                if (before != null && !before.equals(after)) saveStrip(kind, before, after);
                return true;
            }
        }
        return true;
    }

    /** Salva il nuovo ordine (lo stesso di Impostazioni), con «Annulla» e in Modifiche recenti. */
    private void saveStrip(final int kind, List<String> before, final List<String> after) {
        final Context c = this;
        String desc = kind == R_APPS ? "Ordine delle app cambiato" : "Ordine dei contatti cambiato";
        Changes.track(this, desc, new String[]{kind == R_APPS ? K_PORTATA : K_ORDER}, new Runnable() {
            public void run() {
                if (kind == R_PEOPLE) { saveOrder(c, after); return; }
                List<U.AppInfo> all = apps != null ? apps : AppCache.peek();
                if (all == null) return;
                List<String[]> cur = portataFrom(c, all);
                List<String[]> out = new ArrayList<String[]>();
                for (String pkg : after) for (String[] r : cur) if (r[0].equals(pkg)) { out.add(r); break; }
                for (String[] r : cur) if (!after.contains(r[0])) out.add(r); // le app non mostrate restano in fondo
                savePortata(c, out);
            }
        }, new Runnable() { public void run() { render(); } });
    }

    private View tileView(final Tile t, int cell) {
        final Context c = this;
        LinearLayout v = U.col(c);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setPadding(U.dp(c, 2), U.dp(c, 8), U.dp(c, 2), U.dp(c, 6));
        View icon;
        if (t.kind == T_APP) {
            final ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View vw, Outline o) { o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), U.dp(c, 12)); }
            });
            iv.setClipToOutline(true);
            iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            Drawable d = AppCache.peekIcon(c, t.pkg, t.cls);
            if (d != null) iv.setImageDrawable(d);
            else { // senza bloccare: un riquadro grigio, l'icona arriva da sola
                iv.setBackground(U.box(c, U.CHIP, 0, 12));
                final String pkg = t.pkg, cls = t.cls;
                iv.setTag(pkg);
                iconIo.execute(new Runnable() {
                    public void run() {
                        final Drawable ic = AppCache.icon(c, pkg, cls);
                        if (ic == null) return;
                        runOnUiThread(new Runnable() { public void run() { if (!isFinishing() && pkg.equals(iv.getTag())) { iv.setImageDrawable(ic); iv.setBackground(null); } } });
                    }
                });
            }
            icon = iv;
        } else if (t.kind == T_GROUP) icon = U.groupBadge(c, 44);
        else if (t.kind == T_PERSON) icon = U.initial(c, t.label, false, 44);
        else { // «Modifica»: un cerchio con la matita
            FrameLayout f = new FrameLayout(c);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(android.graphics.Color.TRANSPARENT);
            g.setStroke(Math.max(1, U.dp(c, 1)), U.INK);
            f.setBackground(g);
            ImageView pen = Ic.view(c, "ic_matita", U.INK, 22);
            if (pen != null) f.addView(pen, new FrameLayout.LayoutParams(U.dp(c, 22), U.dp(c, 22), Gravity.CENTER));
            f.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            icon = f;
        }
        v.addView(icon, new LinearLayout.LayoutParams(U.dp(c, 44), U.dp(c, 44)));
        TextView lab = U.text(c, "", 13, U.INK, false);
        SpannableString s = new SpannableString(t.label);
        int[] m = t.q == null ? null : Cerca.match(t.label, t.q);
        if (m != null) s.setSpan(new Bold(), m[0], m[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        lab.setText(s);
        lab.setSingleLine(true);
        lab.setEllipsize(TextUtils.TruncateAt.END);
        lab.setGravity(Gravity.CENTER);
        lab.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = U.dp(c, 5);
        v.addView(lab, llp);
        v.setClickable(true);
        v.setFocusable(true);
        v.setContentDescription(t.desc != null ? t.desc : t.label);
        if (t.first) Press.rowBest(v).ring(12, MotionLogic.ALONE_PICCOLO_DP); // 0.28.1: sfondo grigio arrotondato
        else Press.ringOnly(v, 12, MotionLogic.ALONE_PICCOLO_DP);
        v.setOnClickListener(new View.OnClickListener() { public void onClick(View vw) { if (t.run != null) t.run.run(); } });
        return v;
    }

    /** Il pezzo scritto, in grassetto (Atkinson bold, il corsivo e il resto restano com'è). */
    private static final class Bold extends MetricAffectingSpan {
        @Override public void updateDrawState(TextPaint p) { p.setTypeface(U.SANS_B); }
        @Override public void updateMeasureState(TextPaint p) { p.setTypeface(U.SANS_B); }
    }

    /**
     * Una riga compatta (da 48 dp): elemento di tipo da 32 dp (cerchio con l'iniziale, quadrato dei gruppi, icona a linea),
     * titolo da 16 con la parte scritta in grassetto, sotto le icone delle app o il testo muto da 13, a destra lo stato
     * «○ fino alle…». Margini 10, intervallo 12.
     */
    private final class RowView extends LinearLayout {
        RowView(Item it) {
            super(SearchActivity.this);
            final Context c = SearchActivity.this;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(U.dp(c, 48));
            setPadding(U.dp(c, 12), U.dp(c, 4), U.dp(c, 12), U.dp(c, 4));
            FrameLayout lead = new FrameLayout(c);
            View bv = null;
            if (it.lead == L_PERSON && it.isGroup) {
                bv = U.groupBadge(c, 32); // 0.26 (Evolutiva 021): i gruppi, quadrato grigio con l'icona
                lead.addView(bv, new FrameLayout.LayoutParams(U.dp(c, 32), U.dp(c, 32)));
            } else if (it.lead == L_PERSON) {
                bv = U.initial(c, it.title, false, 32); // le persone, un cerchio con l'iniziale
                lead.addView(bv, new FrameLayout.LayoutParams(U.dp(c, 32), U.dp(c, 32)));
            } else {
                ImageView ic = Ic.view(c, it.icon, U.INK, 24);
                if (ic != null) {
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(U.dp(c, 24), U.dp(c, 24));
                    lp.gravity = Gravity.CENTER;
                    lead.addView(ic, lp);
                }
            }
            lead.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(lead, new LinearLayout.LayoutParams(U.dp(c, 32), U.dp(c, 32)));
            LinearLayout tx = U.col(c);
            tx.setGravity(Gravity.CENTER_VERTICAL);
            tx.setPadding(U.dp(c, 12), 0, U.dp(c, 6), 0);
            TextView title = U.text(c, "", 16, U.INK, false);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            SpannableString s = new SpannableString(it.title);
            int[] m = it.q == null ? null : Cerca.match(it.title, it.q);
            if (m != null) s.setSpan(new Bold(), m[0], m[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            title.setText(s);
            tx.addView(title);
            // 0.26 (Evolutiva 021): sotto il nome le icone delle app (il nome dell'app se l'icona non c'è); il testo muto solo se serve
            if (it.codes != null && !it.codes.isEmpty()) {
                LinearLayout icons = U.row(c);
                icons.setPadding(0, U.dp(c, 2), 0, 0);
                for (String code : it.codes) {
                    View b = AppIcons.badge(c, AppIcons.pkgOfCode(c, code), Rules.appName(code), U.MUTED);
                    b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    if (icons.getChildCount() == 0) b.setPadding(0, 0, b.getPaddingRight(), 0);
                    icons.addView(b, b.getLayoutParams() != null ? b.getLayoutParams() : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, U.dp(c, 18)));
                }
                tx.addView(icons);
            }
            if (it.sub != null && it.sub.length() > 0) {
                TextView sub = U.text(c, it.sub, 13, U.MUTED, false);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                tx.addView(sub);
            }
            addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (it.status != null) {
                TextView status = U.text(c, "", 13, U.INK, false); // 0.26: «○ fino alle 21:01», come in Contatti e gruppi
                Pass.asLink(status, it.status);
                status.setPadding(U.dp(c, 8), 0, 0, 0);
                if (it.statusRun != null) { // il tocco sullo stato apre lo stesso dialogo delle Notifiche
                    final Runnable sr = it.statusRun;
                    status.setMinHeight(U.dp(c, 44));
                    status.setGravity(Gravity.CENTER_VERTICAL);
                    status.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    status.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { sr.run(); } });
                }
                addView(status, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            StringBuilder dd = new StringBuilder(it.title);
            if (it.isGroup) dd.append(", gruppo");
            if (it.codes != null) for (String code : it.codes) dd.append(", ").append(Rules.appName(code));
            if (it.sub != null && it.sub.length() > 0) dd.append(", ").append(it.sub);
            if (it.status != null) dd.append(", ").append(Pass.spoken(it.status));
            setContentDescription(it.desc != null ? it.desc : it.first ? Cerca.firstDesc(dd.toString()) : dd.toString());
            if (it.first) Press.rowBest(this); else Press.row(this); // 0.28.1: il primo risultato ha il riquadro grigio
            setClickable(true);
            setFocusable(true);
            final Runnable action = it.run;
            setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (action != null) action.run(); } });
            if (it.statusRun != null) {
                final Runnable sr = it.statusRun;
                setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { sr.run(); return true; } });
                setAccessibilityDelegate(new View.AccessibilityDelegate() {
                    @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(host, info);
                        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "Preferito, In Per te o In Altro"));
                    }
                });
            }
            LinearLayout.LayoutParams lp = U.full();
            lp.leftMargin = U.dp(c, 10);
            lp.rightMargin = U.dp(c, 10);
            setLayoutParams(lp);
        }
    }

    // ---------- Ultime ricerche (sotto il campo, mentre si scrive) ----------

    private void updateSuggest(String q) {
        suggestBox.removeAllViews();
        List<String[]> sg = q.length() == 0 || !U.prefs(this).getBoolean(K_RECENT_ON, true) ? new ArrayList<String[]>() : Cerca.suggest(readLines(this, K_QUERIES), q, Cerca.MAX_ULTIME);
        if (sg.isEmpty()) { suggestBox.setVisibility(View.GONE); return; }
        suggestBox.setPadding(0, U.dp(this, 4), 0, U.dp(this, 4));
        for (String[] s : sg) suggestBox.addView(suggestRow(s[0], s[1], q), U.full());
        suggestBox.setVisibility(View.VISIBLE);
    }

    /** Riga da 44 dp: orologio, il testo con la parte scritta in grassetto, ↖ a destra. Tocco = esegue; ↖ = solo nel campo; pressione lunga = toglie. */
    private View suggestRow(final String text, final String key, final String typed) {
        final Context c = this;
        LinearLayout r = U.row(c);
        r.setMinimumHeight(U.dp(c, 44));
        r.setPadding(U.dp(c, 16), 0, 0, 0);
        ImageView clock = Ic.view(c, "ic_orologio", U.MUTED, 20);
        if (clock != null) r.addView(clock, new LinearLayout.LayoutParams(U.dp(c, 20), U.dp(c, 20)));
        TextView t = U.text(c, "", 17, U.INK, false);
        SpannableString s = new SpannableString(text);
        int[] m = Cerca.match(text, typed);
        if (m != null) s.setSpan(new Bold(), m[0], m[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        t.setText(s);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(U.dp(c, 16), 0, U.dp(c, 8), 0);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView up = iconButton("ic_riporta", "Scrivi «" + text + "» nel campo", U.MUTED, 20, 44);
        up.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { fill(text); } });
        r.addView(up, new LinearLayout.LayoutParams(U.dp(c, 44), U.dp(c, 44)));
        r.setClickable(true);
        r.setFocusable(true);
        r.setContentDescription("Ricerca passata: " + text);
        Press.row(r);
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { runPast(text, key); } });
        r.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { dropPast(text); return true; }
        });
        r.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "Togli la ricerca"));
            }
        });
        return r;
    }

    /** ↖: solo il testo nel campo (il cursore in fondo, la tastiera resta com'è). */
    private void fill(String text) {
        query.setText(text);
        query.setSelection(query.getText().length());
        query.requestFocus();
    }

    /**
     * Tocco su una ricerca passata: la esegue. Scelta: mette il testo nel campo e apre lo stesso risultato che si era aperto
     * allora (se c'è ancora), altrimenti il primo risultato (quello di Invio); senza risultati mostra la ricerca.
     */
    private void runPast(String text, String key) {
        fill(text);
        renderNow();
        Runnable r = key != null && key.length() > 0 ? runs.get(key) : null;
        if (r == null) r = best;
        if (r != null) r.run();
    }

    private void dropPast(String text) {
        U.prefs(this).edit().putString(K_QUERIES, U.lines(Cerca.removeQuery(readLines(this, K_QUERIES), text))).apply();
        updateSuggest(lastQ);
        Motion.scatto(suggestBox);
        Motion.say(suggestBox, "Ricerca tolta");
    }

    // ---------- Preferenze solo sul telefono: scelte, ultime ricerche, app aperte ----------

    static List<String> readLines(Context c, String key) {
        List<String> out = new ArrayList<String>();
        for (String s : U.prefs(c).getString(key, "").split("\n")) if (s.trim().length() > 0) out.add(s.trim());
        return out;
    }

    /** Un elemento scelto dopo una ricerca: conta per l'ordine (prima i più recenti), al massimo 50. */
    private void noteChoice(String key) {
        U.prefs(this).edit().putString(K_CHOSEN, U.lines(Cerca.pushChoice(readLines(this, K_CHOSEN), key, System.currentTimeMillis()))).apply();
    }

    /** Una ricerca da cui si è aperto un risultato: si ricorda sul telefono, al massimo 20 (non i numeri). */
    private void noteQuery(String q, String key) {
        if (q.length() < 2 || Cerca.phoneSearch(q) != null || !U.prefs(this).getBoolean(K_RECENT_ON, true)) return;
        U.prefs(this).edit().putString(K_QUERIES, U.lines(Cerca.pushQuery(readLines(this, K_QUERIES), q, key, System.currentTimeMillis()))).apply();
    }

    private void picked(String q, String key) {
        noteChoice(key);
        noteQuery(q, key);
    }

    /** La persona o il gruppo di «chi passa sempre» che è la stessa di questa conversazione (stesso nome o stesso numero). */
    private String[] fixedMatch(Rules.Conv c, List<String[]> fixed, Map<String, Set<String>> nums) {
        String n = Cerca.norm(Rules.groupName(c.name));
        for (String[] f : fixed) if (Cerca.norm(f[0]).equals(n)) return f;
        if (c.group) return null;
        Set<String> cn = Nums.forConv(this, c.name);
        if (cn.isEmpty()) return null;
        for (String[] f : fixed) {
            if ("g".equals(f[2])) continue;
            Set<String> fn = nums.get(f[0]);
            if (fn == null) {
                fn = new HashSet<String>();
                for (Rules.Person p : Rules.people(U.cfg(this, U.K_CONTACTS, U.DEF_CONTACTS))) if (p.name.equals(f[0])) fn.addAll(Nums.forPerson(this, p));
                nums.put(f[0], fn);
            }
            if (!Collections.disjoint(fn, cn)) return f;
        }
        return null;
    }

    /** Una persona o un gruppo di «chi passa sempre»: si apre come dalla tessera di prima. */
    private void openFixed(String[] f) {
        boolean group = "g".equals(f[2]);
        if (!group) for (Rules.Person p : Rules.people(U.cfg(this, U.K_CONTACTS, U.DEF_CONTACTS)))
            if (Cerca.norm(p.name).equals(Cerca.norm(f[0]))) { openPerson(p); return; }
        Hit h = new Hit();
        h.name = f[0]; h.code = f[1]; h.group = group;
        openHit(h);
    }

    /** L'icona dell'app così com'è (colori veri), dallo stesso pacchetto; null se non si trova. */
    private Drawable appIcon(String pkg, String cls) {
        return AppCache.icon(this, pkg, cls); // 0.25: in memoria tra un'apertura e l'altra
    }

    /** 0.8: chi passa sempre, persone e gruppi insieme, nell'ordine scelto in A portata: {nome, codice app, "g" se gruppo}. */
    static List<String[]> fixedPeople(Context c) {
        java.util.Map<String, String[]> byName = new java.util.LinkedHashMap<String, String[]>();
        for (Rules.Person p : Rules.people(U.cfg(c, U.K_CONTACTS, U.DEF_CONTACTS)))
            if (p.section.equalsIgnoreCase("Sempre")) byName.put(p.name, new String[]{p.name, p.apps.isEmpty() ? "WA" : p.apps.get(0), ""});
        java.util.Map<String, String> codes = new java.util.HashMap<String, String>();
        for (Rules.Conv cv : Convs.load(c)) if (cv.group) codes.put(Cerca.norm(Rules.groupName(cv.name)), cv.code);
        for (String[] r : U.rows(U.prefs(c).getString(U.K_GROUPS, ""))) {
            if (r.length < 2 || !Rules.groupAlways(r[1].trim())) continue;
            String name = Rules.groupName(r[0]);
            String code = codes.get(Cerca.norm(name));
            byName.put(name, new String[]{name, code == null ? "WA" : code, "g"});
        }
        List<String> order = new ArrayList<String>();
        for (String[] r : U.rows(U.prefs(c).getString(K_ORDER, ""))) if (r.length > 0) order.add(r[0]);
        List<String[]> out = new ArrayList<String[]>();
        for (String n : Cerca.ordered(new ArrayList<String>(byName.keySet()), order)) out.add(byName.get(n));
        return out;
    }

    static void saveOrder(Context c, List<String> names) {
        StringBuilder b = new StringBuilder();
        for (String n : names) b.append(n.replace("|", "/")).append("\n");
        U.prefs(c).edit().putString(K_ORDER, b.toString()).commit();
    }


    // ---------- Mentre scrivi ----------

    private static class Hit {
        int rank;
        String name, code, number, apps;
        boolean group, strong, fav;
        List<String> codes;
        Rules.Person person;
        long contactId = -1;
        long until, last;
    }

    private void buildTyped(final String q) {
        // 0.28 (Evolutiva 027): le righe si aggiungono direttamente; le scelte (a:, p:, ev:, s:) ricordano la ricerca e l'elemento aperto
        if (apps == null) apps = AppCache.get(this);
        Map<String, Item> ent = new HashMap<String, Item>();
        List<Cerca.Cand> cands = new ArrayList<Cerca.Cand>();
        long now = System.currentTimeMillis();
        final String phone = Cerca.phoneSearch(q);
        final String typed = q.trim();

        if (phone != null) {
            numberCandidates(typed, phone, ent, cands);
        } else {
            askRubrica(q);
            // persone e gruppi: quelli di −minus subito, la rubrica quando arriva
            List<Hit> people = peopleLocal(q);
            Set<String> seen = new HashSet<String>();
            for (Hit h : people) seen.add(Cerca.norm(h.name));
            for (Hit r : rubricaHits) {
                String k = Cerca.norm(r.name);
                if (seen.contains(k) || !(Cerca.score(r.name, q) > 0 || r.name.toLowerCase(Locale.ITALY).contains(q.toLowerCase(Locale.ITALY)))) continue;
                r.rank = Math.max(1, Cerca.rank(r.name, q, false));
                people.add(r);
                seen.add(k);
            }
            for (final Hit h : people) {
                String key = "p:" + Cerca.norm(h.name);
                Item it = personItem(key, h.name, null, new Runnable() { public void run() { openHit(h); } });
                channels(it, h.group, h.codes);
                if (h.until > now && !h.fav) it.status = openStatus(h.until); // 0.26 (Evolutiva 021): «○ fino alle…», non più «aperta fino alle…» sotto il nome
                it.q = q;
                it.dupSub = h.contactId >= 0 ? "in rubrica" : it.codes == null ? h.apps : null;
                ent.put(key, it);
                cands.add(new Cerca.Cand(key, Cerca.PERSONA, h.name, h.rank).recent(h.last));
            }
        }
        // app
        Set<String> paused = U.pausedPkgs(this);
        Set<String> pref = new HashSet<String>();
        for (String[] a : portata(this)) pref.add(a[0]);
        for (U.AppInfo a : apps) {
            int s = Cerca.rank(a.label, q, pref.contains(a.pkg));
            if (s == 0) continue;
            Item it = appItem(a, paused, false);
            it.q = q;
            ent.put(it.key, it);
            cands.add(new Cerca.Cand(it.key, Cerca.APP, a.label, s));
        }
        // impegni dei prossimi 30 giorni
        if (events != null && q.length() >= 2) {
            for (final U.Event e : events) {
                int s = Cerca.score(e.title, q);
                if (s == 0) continue;
                String when = (e.begin < U.startOfDay(1) ? "oggi" : e.begin < U.startOfDay(2) ? "domani" : U.dayLabel(e.begin).toLowerCase(Locale.ITALY))
                        + (e.allDay ? "" : " · " + U.hhmm(e.begin));
                String key = "ev:" + e.eventId + ":" + e.instBegin;
                if (ent.containsKey(key)) continue;
                Item it = iconRow(key, "ic_calendario", e.title, new Runnable() { public void run() { U.openEvent(SearchActivity.this, e); } });
                it.sub = when; it.q = q;
                ent.put(key, it);
                cands.add(new Cerca.Cand(key, Cerca.IMPEGNO, e.title, s * 10).recent(-(e.begin / 1000L)));
            }
        }
        // azioni
        VoiceParser.Cmd c = VoiceParser.parse(q, VoiceActivity.names(this), java.util.Calendar.getInstance());
        if (!VoiceParser.ASK.equals(c.type)) {
            Item it = iconRow("x:esegui", "ic_microfono", "Esegui «" + q + "»", new Runnable() { public void run() { command(q); } });
            ent.put(it.key, it);
            cands.add(new Cerca.Cand(it.key, Cerca.AZIONE, it.title, 0).order(0));
        }
        if (phone == null) {
            final String cap = q.substring(0, 1).toUpperCase(Locale.ITALY) + q.substring(1);
            Item it = iconRow("x:aggiungi", "ic_aggiungi", "Aggiungi «" + cap + "»", new Runnable() {
                public void run() {
                    Intent i = new Intent(SearchActivity.this, AddActivity.class);
                    i.putExtra("title", cap);
                    i.putExtra("day", U.startOfDay(Quando.addDayOffset(U.hourNow())));
                    startActivity(i);
                }
            });
            it.sub = "Task o impegno"; // 0.28 (Evolutiva 027): come nella scheda E027_ma
            ent.put(it.key, it);
            cands.add(new Cerca.Cand(it.key, Cerca.AZIONE, it.title, 0).order(1).needsHit());
        }
        // impostazioni di −minus
        for (Cerca.Cand s : Cerca.settingCands(q)) {
            final String dest = Cerca.SETTINGS[s.order][2];
            if ("resume".equals(dest) && !OnboardingActivity.halfway(this)) continue; // 0.29: «Riprendi» solo con la configurazione a metà
            Item it = iconRow(s.key, "ic_impostazioni", s.label, new Runnable() { public void run() { openSetting(dest); } });
            it.q = q;
            ent.put(it.key, it);
            cands.add(s);
        }
        // Chiedi, sempre per ultimo (tre righe solo se non c'è altro)
        if (phone == null) {
            Item it = iconRow("q:chiedi", "ic_info", "Chiedi «" + q + "» all'assistente", new Runnable() { public void run() { ask(q); } });
            ent.put(it.key, it);
            cands.add(new Cerca.Cand(it.key, Cerca.CHIEDI, it.title, 0).order(0));
            Item w = iconRow("q:web", "ic_cerca", "Cerca sul web", new Runnable() { public void run() { web(q); } });
            ent.put(w.key, w);
            cands.add(new Cerca.Cand(w.key, Cerca.CHIEDI, w.title, 0).order(1));
            Item st = iconRow("q:store", "ic_cerca", "Cerca nel Play Store", new Runnable() { public void run() { store(q); } });
            ent.put(st.key, st);
            cands.add(new Cerca.Cand(st.key, Cerca.CHIEDI, st.title, 0).order(2));
        }

        // le scelte: aprire un risultato ricorda l'elemento (per l'ordine) e la ricerca (per le «ultime ricerche»)
        for (Map.Entry<String, Item> e : ent.entrySet()) {
            final String k = e.getKey();
            final Item it = e.getValue();
            if ((k.startsWith("a:") || k.startsWith("p:") || k.startsWith("ev:") || k.startsWith("s:")) && it.run != null) {
                final Runnable orig = it.run;
                it.run = new Runnable() { public void run() { picked(q, k); orig.run(); } };
            }
            if (it.run != null) runs.put(k, it.run);
        }
        Cerca.Plan plan = Cerca.layout(cands, Cerca.choices(readLines(this, K_CHOSEN)));
        hitsNow = plan.hits();
        // nessun risultato: nessuna preselezione (Invio non fa niente) e una frase che lo dice
        if (!plan.anything && phone == null) addNote("Niente con «" + q + "».");
        if (plan.first != null) {
            Item b = ent.get(plan.first.key);
            best = b.run;
            bestLabel = b.title;
            b.first = true; // 0.28.1: evidenziato anche se è un'app
            b.desc = Cerca.firstDesc(b.desc); // con una descrizione già scritta; altrimenti la compongono la riga e la tessera
        }
        // due «Marco» in elenco: la riga muta dice quale è quale
        Map<String, Integer> names = new HashMap<String, Integer>();
        List<Item> people = new ArrayList<Item>();
        for (Cerca.Cand cd : plan.groups.get(Cerca.PERSONA)) people.add(ent.get(cd.key));
        for (Item p : people) { String k = Cerca.norm(p.title); Integer n = names.get(k); names.put(k, n == null ? 1 : n + 1); }
        for (Item p : people) if (p.sub == null && names.get(Cerca.norm(p.title)) > 1 && p.dupSub != null && p.dupSub.length() > 0) p.sub = p.dupSub;
        // App in una riga che scorre; Contatti e gruppi, Impegni, Impostazioni in righe da 48 dp; Azioni (con «Chiedi») in fondo
        List<Cerca.Cand> ga = plan.groups.get(Cerca.APP);
        if (!ga.isEmpty()) {
            addHead("App");
            List<Tile> tiles = new ArrayList<Tile>();
            for (Cerca.Cand cd : ga) tiles.add(tileOf(ent.get(cd.key)));
            addStrip(tiles);
        }
        int[] rowGroups = {Cerca.PERSONA, Cerca.IMPEGNO, Cerca.IMPOSTAZIONE};
        for (int k : rowGroups) {
            List<Cerca.Cand> g = plan.groups.get(k);
            if (g.isEmpty()) continue;
            addHead(Cerca.TITOLI[k]);
            LinearLayout card = groupCard();
            for (Cerca.Cand cd : g) card.addView(new RowView(ent.get(cd.key)), U.full());
        }
        List<Cerca.Cand> az = plan.groups.get(Cerca.AZIONE), ch = plan.groups.get(Cerca.CHIEDI);
        if (az.isEmpty() && ch.isEmpty()) return;
        if (plan.anything) addHead("Azioni");
        LinearLayout card = groupCard();
        for (Cerca.Cand cd : az) card.addView(new RowView(ent.get(cd.key)), U.full());
        for (Cerca.Cand cd : ch) card.addView(new RowView(ent.get(cd.key)), U.full());
    }

    /** 0.29: ogni gruppo di risultati in una scheda di superficie (raggio lg), come le Impostazioni. */
    private LinearLayout groupCard() {
        LinearLayout g = U.col(this);
        g.setBackground(U.box(this, U.SURFACE, 0, Tokens.RADIUS_LG));
        g.setPadding(U.dp(this, 4), U.dp(this, 4), U.dp(this, 4), U.dp(this, 4));
        LinearLayout.LayoutParams lp = U.full();
        lp.leftMargin = U.dp(this, Tokens.SPACE_3);
        lp.rightMargin = U.dp(this, Tokens.SPACE_3);
        results.addView(g, lp);
        return g;
    }

    /** Con un numero scritto (da 3 cifre): Migliore è il contatto unico o «Chiama»; poi i contatti con quel numero; Azioni: WhatsApp, Aggiungi ai contatti. */
    private void numberCandidates(final String typed, String digits, Map<String, Item> ent, List<Cerca.Cand> cands) {
        askNumbers(digits);
        List<Hit> found = new ArrayList<Hit>();
        for (Hit h : numberHits) if (Cerca.numberMatches(h.number, digits)) found.add(h);
        boolean unique = found.size() == 1;
        for (final Hit h : found) {
            String key = "c:" + h.contactId;
            Item it = personItem(key, h.name, h.number, new Runnable() { public void run() { openHit(h); } });
            ent.put(key, it);
            cands.add(new Cerca.Cand(key, Cerca.PERSONA, h.name, unique ? 100 : 50));
        }
        if (!unique) {
            Item call = iconRow("x:chiama", "ic_telefono", "Chiama " + typed, new Runnable() { public void run() { Telefono.dial(SearchActivity.this, typed); } });
            call.desc = "Chiama " + typed + ". Si apre il tastierino di Android con il numero già scritto";
            ent.put(call.key, call);
            cands.add(new Cerca.Cand(call.key, Cerca.AZIONE, call.title, 100).canBest());
        }
        if (Telefono.hasWhatsApp(this)) {
            Item wa = iconRow("x:wa", "ic_chat", "Scrivi su WhatsApp", new Runnable() { public void run() { Telefono.whatsapp(SearchActivity.this, typed); } });
            wa.desc = "Scrivi su WhatsApp. Apre la chat con questo numero";
            ent.put(wa.key, wa);
            cands.add(new Cerca.Cand(wa.key, Cerca.AZIONE, wa.title, 0).order(0));
        }
        Item add = iconRow("x:addc", "ic_contatti", "Aggiungi ai contatti", new Runnable() { public void run() { Telefono.newContact(SearchActivity.this, typed); } });
        add.desc = "Aggiungi ai contatti. Si apre la rubrica di Android con il numero già scritto";
        ent.put(add.key, add);
        cands.add(new Cerca.Cand(add.key, Cerca.AZIONE, add.title, 0).order(1));
    }

    /** Quando hai aperto per l'ultima volta app e persone cercate (dai «cercati di recente»), per lo spareggio. */

    /** Persone e gruppi che −minus conosce (chi passa sempre, i frequenti, le conversazioni viste), senza la rubrica. */
    private List<Hit> peopleLocal(String q) {
        List<Hit> out = new ArrayList<Hit>();
        Set<String> seen = new HashSet<String>();
        Map<String, String> rules = U.groupRules(this);
        Map<String, Rules.Conv> conv = new HashMap<String, Rules.Conv>();
        long now = System.currentTimeMillis();
        for (Rules.Conv c : Convs.load(this)) {
            String k = Cerca.norm(Rules.groupName(c.name));
            Rules.Conv o = conv.get(k);
            if (o == null || c.until > o.until || c.last > o.last) conv.put(k, c);
        }
        for (Rules.Person p : Rules.people(U.cfg(this, U.K_CONTACTS, U.DEF_CONTACTS))) {
            Rules.Conv c = conv.get(Cerca.norm(p.name));
            boolean always = p.section.equalsIgnoreCase("Sempre");
            int s = Cerca.rank(p.name, q, always || (c != null && c.isOpen(now)));
            if (s == 0) continue;
            Hit h = new Hit();
            h.rank = s; h.name = p.name; h.person = p; h.strong = always;
            h.code = p.apps.isEmpty() ? "WA" : p.apps.get(0);
            h.apps = names(p.apps);
            h.fav = always;
            h.codes = new ArrayList<String>(p.apps.isEmpty() ? java.util.Collections.singletonList("WA") : p.apps);
            if (c != null) { h.until = c.isOpen(now) ? c.until : 0; h.last = Rules.touched(c); }
            out.add(h); seen.add(Cerca.norm(p.name));
        }
        for (Rules.Conv c : conv.values()) {
            String k = Cerca.norm(Rules.groupName(c.name));
            if (seen.contains(k)) continue;
            String rule = c.group ? rules.get(Rules.groupName(c.name).toLowerCase(Locale.ITALY)) : null;
            int s = Cerca.rank(c.name, q, Rules.groupAlways(rule) || c.isOpen(now));
            if (s == 0) continue;
            Hit h = new Hit();
            h.rank = s; h.name = Rules.groupName(c.name); h.code = c.code; h.group = c.group;
            h.apps = Rules.appName(c.code);
            h.fav = Rules.groupAlways(rule);
            if (c.code != null) h.codes = new ArrayList<String>(java.util.Collections.singletonList(c.code));
            h.until = c.isOpen(now) ? c.until : 0; h.last = Rules.touched(c);
            out.add(h); seen.add(k);
        }
        return out;
    }

    private static String names(List<String> codes) {
        StringBuilder b = new StringBuilder();
        for (String c : codes) { if (b.length() > 0) b.append(" e "); b.append(Rules.appName(c)); }
        return b.toString();
    }

    /** La rubrica per nome (fino a 12). Si chiama fuori dal thread principale, tranne che da un recente. */
    private List<Hit> rubrica(String q) {
        List<Hit> out = new ArrayList<Hit>();
        if (!Onboarding.hasContacts(this) || Cerca.norm(q).length() < 2) return out;
        Cursor cur = null;
        try {
            cur = getContentResolver().query(ContactsContract.Contacts.CONTENT_URI,
                    new String[]{ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME},
                    ContactsContract.Contacts.DISPLAY_NAME + " LIKE ?", new String[]{"%" + q + "%"}, ContactsContract.Contacts.DISPLAY_NAME + " ASC");
            Set<String> seen = new HashSet<String>();
            while (cur != null && cur.moveToNext() && out.size() < 12) {
                String name = cur.getString(1);
                if (name == null || !seen.add(Cerca.norm(name))) continue;
                Hit h = new Hit();
                h.rank = Math.max(1, Cerca.rank(name, q, false));
                h.name = name; h.contactId = cur.getLong(0);
                out.add(h);
            }
        } catch (Exception ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return out;
    }

    /** I contatti il cui numero contiene le cifre scritte (fino a 12). */
    private List<Hit> numberContacts(String digits) {
        List<Hit> out = new ArrayList<Hit>();
        Cursor cur = null;
        try {
            cur = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER},
                    null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
            Set<Long> seen = new HashSet<Long>();
            while (cur != null && cur.moveToNext() && out.size() < 12) {
                long id = cur.getLong(0);
                String name = cur.getString(1), num = cur.getString(2);
                if (name == null || seen.contains(id) || !Cerca.numberMatches(num, digits)) continue;
                seen.add(id);
                Hit h = new Hit();
                h.name = name; h.contactId = id; h.number = num;
                out.add(h);
            }
        } catch (Exception ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return out;
    }

    /** Per un recente: persone di −minus e rubrica, nello stesso ordine di prima (qui si può aspettare: è un tocco). */
    private List<Hit> peopleHits(String q) {
        List<Hit> out = peopleLocal(q);
        Set<String> seen = new HashSet<String>();
        for (Hit h : out) seen.add(Cerca.norm(h.name));
        for (Hit r : rubrica(q)) if (seen.add(Cerca.norm(r.name))) out.add(r);
        return out;
    }


    static String pkgOf(String code) {
        if ("TG".equals(code)) return "org.telegram.messenger";
        if ("SMS".equals(code)) return "com.google.android.apps.messaging";
        return "com.whatsapp";
    }

    // ---------- Aprire ----------

    private void openHit(Hit h) {
        if (h.person != null) { openPerson(h.person); return; }
        if (h.contactId >= 0) { openContact(h.name, h.contactId); return; }
        // conversazione o gruppo visti nelle notifiche
        boolean ok = Convs.openChat(this, h.code, h.name);
        if (!ok && !h.group) ok = U.openChatFromContacts(this, h.name, h.code);
        if (!ok) {
            ok = U.launchPkg(this, U.chatPkg(this, h.code));
            if (ok && h.group) U.toast(this, "Cerca «" + h.name + "» nell'app: −minus apre il gruppo direttamente dal prossimo messaggio");
        }
        if (ok) { Motion.scatto(query); Convs.started(this, h.code, h.name, h.group); remember("person", h.name, h.name); }
        else U.toast(this, "Non riesco ad aprire questa conversazione");
    }

    /** 0.29: l'app non si sceglie più una volta per tutte: ogni volta la scelta tra le app di chat che ha in rubrica, la chiamata e l'SMS. */
    private void openPerson(final Rules.Person p) {
        String num = p.target;
        if (num == null || num.replaceAll("[^0-9]", "").length() < 6) { String b = numberByName(p.name); if (b != null) num = b; }
        final String target = num;
        final List<String> codes = U.detectedChatApps(this, p.name);
        if (target != null && target.replaceAll("[^0-9]", "").length() >= 6) { if (!codes.contains("TEL")) codes.add("TEL"); if (!codes.contains("SMS")) codes.add("SMS"); }
        if (codes.isEmpty()) codes.addAll(p.apps.isEmpty() ? java.util.Collections.singletonList("WA") : p.apps);
        if (codes.size() == 1) { openWith(p.name, codes.get(0), target); return; }
        final String[] names = new String[codes.size()];
        for (int i = 0; i < names.length; i++) names[i] = Rules.appName(codes.get(i));
        U.dlg(this).setTitle(p.name).setItems(names, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { openWith(p.name, codes.get(w), target); }
        }).show();
    }

    /** Una persona trovata in rubrica: le app con cui è registrata, più la chiamata. */
    private void openContact(final String name, long id) {
        final String num = numberOf(id);
        final List<String> codes = U.detectedChatApps(this, name);
        if (num != null && num.length() > 0) { if (!codes.contains("TEL")) codes.add("TEL"); if (!codes.contains("SMS")) codes.add("SMS"); }
        if (codes.isEmpty()) { U.toast(this, "Nessun numero o app di chat per " + name); return; }
        final String[] labels = new String[codes.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = Rules.appName(codes.get(i));
        U.dlg(this).setTitle(name).setItems(labels, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { openWith(name, codes.get(w), num); }
        }).show();
    }

    private void openWith(String name, String app, String target) {
        boolean ok = false;
        if ("WA".equals(app) || "TG".equals(app)) ok = Convs.openChat(this, app, name) || U.openChatFromContacts(this, name, app);
        if (!ok) {
            String t = target;
            if (t == null || t.replaceAll("[^0-9]", "").length() < 6 && !"TG".equals(app)) { String n = numberByName(name); if (n != null) t = n; }
            ok = ListActivity.contact(this, app, t, null);
        }
        if (ok) {
            Motion.scatto(query);
            if (!"TEL".equals(app) && !"MAIL".equals(app)) Convs.started(this, app, name, false);
            remember("person", name, name);
        }
    }

    private void openApp(String pkg, String label) {
        U.AppInfo a = null;
        if (apps == null) apps = AppCache.get(this);
        for (U.AppInfo x : apps) if (x.pkg.equals(pkg)) { a = x; break; }
        if (a == null) { U.toast(this, label + " non è installata"); return; }
        if (U.open(this, a)) { Motion.scatto(query); remember("app", a.pkg, a.label); logOpen(tapped); } // 0.20: aprire un risultato dà lo scatto
        tapped = false;
    }

    /** 0.12: registro locale, solo conteggi: app aperte con un tocco «a portata» o scrivendone il nome. */
    static final String K_OPEN_TAP = "open_tap", K_OPEN_TYPED = "open_typed";
    private boolean tapped;

    private void logOpen(boolean tap) {
        String k = tap ? K_OPEN_TAP : K_OPEN_TYPED;
        U.prefs(this).edit().putInt(k, U.prefs(this).getInt(k, 0) + 1).apply();
    }

    void openSetting(String dest) {
        Intent i;
        if (dest.startsWith("area:")) {
            i = new Intent(this, SettingsActivity.class);
            i.putExtra("area", Integer.parseInt(dest.substring(5)));
            i.putExtra("back", "Cerca");
        } else if ("resume".equals(dest)) i = new Intent(this, OnboardingActivity.class); // 0.29: riparte dal passo esatto
        else if ("again".equals(dest)) i = new Intent(this, OnboardingActivity.class).putExtra("again", true);
        else if ("people".equals(dest)) i = SettingsActivity.peopleIntent(this, "Cerca");
        else if ("groups".equals(dest)) i = SettingsActivity.peopleIntent(this, "Cerca").putExtra("tab", 1);
        else if ("servizi".equals(dest)) i = SelectorActivity.intent(this, Scegli.SERVICES, null);
        else if ("waiting".equals(dest)) { i = new Intent(this, ContainerActivity.class); i.putExtra("tab", ContainerActivity.TAB_WAITING); }
        else if ("portata".equals(dest)) i = new Intent(this, AppPreferiteActivity.class);
        else if ("pause".equals(dest)) i = SelectorActivity.intent(this, Scegli.DOOM, null);
        else if ("session".equals(dest)) i = new Intent(this, SessionActivity.class);
        else if ("calendars".equals(dest)) i = new Intent(this, CalendarsActivity.class);
        else if ("voice".equals(dest)) i = new Intent(this, VoiceHelpActivity.class);
        else if ("changes".equals(dest)) i = new Intent(this, ChangesActivity.class);
        else if ("sticky".equals(dest)) i = new Intent(this, StickyActivity.class);
        else if ("bug".equals(dest)) i = new Intent(this, BugActivity.class);
        else if ("night".equals(dest)) i = SelectorActivity.intent(this, Scegli.NIGHT, null);
        else if ("aspetto".equals(dest)) i = new Intent(this, AspettoActivity.class);
        else if ("wellbeing".equals(dest)) { Session.openWellbeing(this); return; }
        else if ("alarms".equals(dest)) { U.openAlarms(this); return; }
        else return;
        if (!i.hasExtra("back")) i.putExtra("back", "Cerca");
        startActivity(i);
    }

    /** 0.15: tra i cercati di recente va solo ciò che hai scritto nel campo; quello che tocchi negli elenchi è già a portata. */
    private void remember(String kind, String value, String label) {
        boolean typed = query != null && query.getText().toString().trim().length() > 0;
        if (typed) remember(this, kind, value, label);
    }

    /** Anche i comandi vocali lo usano: ciò che chiedi a voce conta come cercato. */
    static void remember(Context c, String kind, String value, String label) {
        List<String> old = new ArrayList<String>();
        for (String[] r : recents(c)) old.add(r[0] + " | " + r[1] + " | " + r[2] + (r.length > 3 ? " | " + r[3] : ""));
        List<String> now = Cerca.pushRecent(old, kind + " | " + value.replace("|", "/") + " | " + label.replace("|", "/") + " | " + System.currentTimeMillis());
        U.prefs(c).edit().putString(K_RECENT, U.lines(now)).apply();
    }

    static List<String[]> recents(Context c) {
        return U.rows(U.prefs(c).getString(K_RECENT, ""));
    }

    // ---------- A portata ----------

    /** Le app a portata: quelle scelte; la prima volta Maps e le app di Shop e Movimenti installate. */
    static List<String[]> portata(Context c) { return portataFrom(c, U.sortedApps(c)); }

    /** 0.28 (Evolutiva 027): come {@link #portata} ma sulle app già in memoria (AppCache), senza rileggerle da Android. */
    static List<String[]> portataFrom(Context c, List<U.AppInfo> all) {
        List<String[]> out = new ArrayList<String[]>();
        String raw = U.prefs(c).getString(K_PORTATA, null);
        if (raw != null) {
            for (String[] r : U.rows(raw)) if (r.length >= 2) for (U.AppInfo a : all) if (a.pkg.equals(r[0])) { out.add(new String[]{a.pkg, a.label}); break; }
            return out;
        }
        List<String> names = new ArrayList<String>();
        names.add("Maps");
        for (String[] r : U.rows(U.cfg(c, U.K_SHOP, U.DEF_SHOP))) names.add(r[r.length - 1].replace("!", "").trim());
        for (String[] r : U.rows(U.cfg(c, U.K_MONEY, U.DEF_MONEY))) names.add(r[r.length - 1].trim());
        Set<String> seen = new java.util.HashSet<String>();
        for (String n : names) {
            if (out.size() >= MAX_PORTATA) break;
            for (U.AppInfo a : all) {
                if (Cerca.score(a.label, n) >= 2 && seen.add(a.pkg)) { out.add(new String[]{a.pkg, a.label}); break; }
            }
        }
        return out;
    }

    static void savePortata(Context c, List<String[]> list) {
        StringBuilder b = new StringBuilder("# pacchetto | nome\n");
        for (String[] a : list) b.append(a[0]).append(" | ").append(a[1].replace("|", "/")).append("\n");
        U.prefs(c).edit().putString(K_PORTATA, b.toString()).commit();
    }

    // ---------- Altro ----------

    private String numberOf(long contactId) {
        Cursor cur = null;
        try {
            cur = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.TYPE},
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?", new String[]{String.valueOf(contactId)}, null);
            String any = null;
            while (cur != null && cur.moveToNext()) {
                if (cur.getInt(1) == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE) return cur.getString(0);
                if (any == null) any = cur.getString(0);
            }
            return any;
        } catch (Exception e) {
            return null;
        } finally {
            if (cur != null) cur.close();
        }
    }

    private String numberByName(String name) {
        if (!Onboarding.hasContacts(this)) return null;
        Cursor cur = null;
        try {
            cur = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " = ?", new String[]{name}, null);
            return cur != null && cur.moveToFirst() ? cur.getString(0) : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (cur != null) cur.close();
        }
    }

    private void ask(String q) {
        Motion.scatto(query);
        if (U.installed(this, CLAUDE_PKG)) {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, q);
            i.setPackage(CLAUDE_PKG);
            if (U.start(this, i)) return;
            if (U.launchPkg(this, CLAUDE_PKG)) return;
        }
        web(q);
    }

    private void web(String q) {
        Motion.scatto(query);
        Intent s = new Intent(Intent.ACTION_WEB_SEARCH);
        s.putExtra(android.app.SearchManager.QUERY, q);
        if (!U.start(this, s) && !U.start(this, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)))))
            U.toast(this, "Nessun browser disponibile");
    }

    private void store(String q) {
        if (!U.start(this, new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(q)))))
            U.start(this, new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=" + Uri.encode(q) + "&c=apps")));
    }

    private void command(String said) {
        Intent i = new Intent(this, VoiceActivity.class);
        i.putExtra("said", said);
        startActivity(i);
    }

    private void voice() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Di' un comando, ad esempio «Chiama mamma»");
        try { startActivityForResult(i, REQ_VOICE); } catch (Exception e) { U.toast(this, "Riconoscimento vocale non disponibile"); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_VOICE && res == RESULT_OK && data != null) {
            ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) command(r.get(0));
        }
    }
}

