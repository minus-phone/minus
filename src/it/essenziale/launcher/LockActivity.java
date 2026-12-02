package it.essenziale.launcher;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * La schermata di blocco di Essenziale: si mostra sopra quella di sistema.
 * La sicurezza resta di Android: "Sblocca" chiede impronta o PIN di sistema.
 */
public class LockActivity extends Activity {

    private static final int MAX_ROWS = 4;

    private TextView clock, date, notif, notifN, alarm;
    private android.widget.ImageView torchBtn;
    private android.graphics.drawable.GradientDrawable torchBg;
    private LinearLayout dateChips; // 0.25: «tutto il giorno», a tutta larghezza sotto la data (una riga per evento)
    private LinearLayout notifRow;
    private LinearLayout next, todo, live;
    private String liveSig = "";
    private final Handler handler = new Handler();
    private boolean torchOn = false;
    private String torchId;

    private final Runnable tick = new Runnable() {
        public void run() { refresh(); handler.postDelayed(this, 30000); }
    };

    private final BroadcastReceiver unlocked = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) { finish(); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        getWindow().setStatusBarColor(U.DARK);
        getWindow().setNavigationBarColor(U.DARK);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        LinearLayout root = U.col(this);
        root.setBackgroundColor(U.DARK);
        root.setPadding(U.dp(this, 28), U.dp(this, 36), U.dp(this, 28), U.dp(this, 20));

        // E001: ora e data a sinistra, «Notifiche» con il numero in alto a destra, come in home
        LinearLayout top = U.row(this);
        top.setGravity(Gravity.TOP);
        LinearLayout tl = U.col(this);
        clock = U.text(this, "", 56, U.ON_DARK, false);
        clock.setTypeface(U.SERIF);
        tl.addView(clock);
        date = U.text(this, "", 16, U.ON_DARK_MUTED, false);
        tl.addView(date, U.full());
        top.addView(tl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        notifRow = U.row(this);
        notifRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        notifRow.setMinimumHeight(U.dp(this, 48));
        notifRow.setPadding(U.dp(this, 8), U.dp(this, 10), 0, 0);
        notif = U.text(this, "Notifiche", 15, U.ON_DARK, false);
        notifRow.addView(notif);
        notifN = U.badge(this, U.ON_DARK, 0xFF3A3935);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, U.dp(this, 22));
        nlp.leftMargin = U.dp(this, 8);
        notifRow.addView(notifN, nlp);
        Press.linkOnDark(notifRow); // 0.21: link di testo su fondo scuro fisso
        notifRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { unlockThen(new Intent(LockActivity.this, InboxActivity.class)); }
        });
        top.addView(notifRow);
        root.addView(top, U.full());
        // 0.25: gli eventi di tutto il giorno stanno sotto la data, uno per riga, larghi quanto lo schermo (prima, accanto alla data, si tagliavano)
        dateChips = U.col(this);
        dateChips.setPadding(0, U.dp(this, 8), 0, 0);
        dateChips.setVisibility(View.GONE);
        root.addView(dateChips, U.full());
        // 0.5.1: prossima sveglia entro 24 ore, sotto la data
        alarm = U.text(this, "", 15, U.ON_DARK_MUTED, false);
        alarm.setPadding(0, U.dp(this, 6), 0, 0);
        alarm.setMinHeight(U.dp(this, 44));
        alarm.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(alarm);

        // 0.29: niente linea sotto la data; «Prossimi» e «Task» stanno in due schede (superficie scura, raggio lg)
        // E019 (0.24): «In corso» sopra «Prossimi», le attività avviate da te, com'è la scheda dell'app
        live = U.col(this);
        root.addView(live, U.full());
        next = U.col(this);
        LinearLayout.LayoutParams nl = U.full();
        nl.topMargin = U.dp(this, Tokens.SPACE_4);
        root.addView(next, nl);
        todo = U.col(this);
        LinearLayout.LayoutParams tdl = U.full();
        tdl.topMargin = U.dp(this, Tokens.SPACE_3);
        root.addView(todo, tdl);


        View spacer = new View(this);
        root.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));

        // Torcia · Sblocca · Fotocamera
        LinearLayout actions = U.row(this);
        // 0.21: torcia e fotocamera sono icone (tratto 1,5 su 24, ON_DARK), bersaglio 48 dp, alone di 56 dp chiaro da premute
        torchBg = U.box(this, 0xFF34332F, 0, 24);
        torchBtn = iconButton("ic_torcia", "Torcia, spenta", torchBg);
        torchBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { toggleTorch(); } });
        LinearLayout.LayoutParams tbl = new LinearLayout.LayoutParams(U.dp(this, 48), U.dp(this, 48));
        tbl.setMargins(U.dp(this, 8), U.dp(this, 8), U.dp(this, 8), U.dp(this, 8));
        actions.addView(torchBtn, tbl);
        TextView unlock = U.text(this, "Sblocca", 15, U.ON_DARK, true);
        unlock.setGravity(Gravity.CENTER);
        unlock.setMinHeight(U.dp(this, 64));
        Press.rowOnDark(unlock); // 0.21: borderless, solo il fondo si schiarisce
        unlock.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { unlockThen((Intent) null); } });
        actions.addView(unlock, new LinearLayout.LayoutParams(0, U.dp(this, 64), 1f));
        android.widget.ImageView cam = iconButton("ic_fotocamera", "Fotocamera", U.box(this, 0xFF34332F, 0, 24));
        cam.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { camera(); } });
        LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(U.dp(this, 48), U.dp(this, 48));
        cbl.setMargins(U.dp(this, 8), U.dp(this, 8), U.dp(this, 8), U.dp(this, 8));
        actions.addView(cam, cbl);
        root.addView(actions, U.full());

        TextView sos = U.text(this, "Emergenza", 14, U.ON_DARK, true);
        sos.setGravity(Gravity.CENTER);
        sos.setPadding(U.dp(this, 20), 0, U.dp(this, 20), 0);
        sos.setMinHeight(U.dp(this, 44));
        Press.outlinedOnDark(sos, U.DARK, 0xFF62625C, 22); // 0.21: pillola con bordo, riempimento chiaro e alone di 8 dp
        sos.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { emergency(); } });
        LinearLayout.LayoutParams slp = U.wrap();
        slp.gravity = Gravity.CENTER_HORIZONTAL;
        slp.topMargin = U.dp(this, 14);
        root.addView(sos, slp);

        setContentView(root);

        IntentFilter f = new IntentFilter(Intent.ACTION_USER_PRESENT);
        registerReceiver(unlocked, f);
        findTorch();
    }

    /** Pulsante tondo con un'icona (res/drawable), tinta ON_DARK, descrizione per TalkBack e alone di 56 dp da premuto. */
    private android.widget.ImageView iconButton(String name, String desc, android.graphics.drawable.Drawable bg) {
        android.widget.ImageView v = Ic.view(this, name, U.ON_DARK, 24);
        if (v == null) v = new android.widget.ImageView(this);
        v.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        v.setPadding(U.dp(this, 12), U.dp(this, 12), U.dp(this, 12), U.dp(this, 12));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        v.setContentDescription(desc);
        v.setClickable(true);
        Press.iconOnDark(v, bg);
        return v;
    }

    @Override
    protected void onResume() {
        super.onResume();
        Pill.resumed(this);
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (km != null && !km.isKeyguardLocked()) { finish(); return; }
        handler.removeCallbacks(tick);
        handler.post(tick);
        Live.listen(new Runnable() { public void run() { refreshLive(); } });
    }

    @Override
    protected void onPause() {
        Live.listen(null);
        handler.removeCallbacks(tick);
        super.onPause();
        Pill.pausedActivity(this);
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(unlocked); } catch (Exception ignored) {}
        if (torchOn) setTorch(false);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() { /* resta qui finché non sblocchi */ }

    /** E019: le attività in corso (al massimo 2). Si ridisegna solo se sono cambiate; sparisce con la notifica. */
    private void refreshLive() {
        List<android.service.notification.StatusBarNotification> l = new java.util.ArrayList<android.service.notification.StatusBarNotification>();
        if (Live.on(this) && U.listenerEnabled(this)) {
            try { l = Live.pick(this); } catch (Throwable ignored) {}
        }
        String sig = Live.signature(l);
        if (sig.equals(liveSig) && (live.getChildCount() > 0) == !l.isEmpty()) return;
        liveSig = sig;
        live.removeAllViews();
        if (l.isEmpty()) return;
        live.addView(darkLabel("In corso"));
        for (final android.service.notification.StatusBarNotification s : l) {
            live.addView(Live.card(this, s, new View.OnClickListener() {
                public void onClick(View v) { unlockThen(s.getNotification().contentIntent); }
            }));
        }
    }

    private void refresh() {
        refreshLive();
        clock.setText(U.hhmm(System.currentTimeMillis()));
        String d = new java.text.SimpleDateFormat("EEEE d MMMM", Locale.ITALY).format(new java.util.Date());
        date.setText(d.substring(0, 1).toUpperCase(Locale.ITALY) + d.substring(1));
        // 0.6: sveglia di oggi nelle 2 ore prima; dalle 19 quella di domani, o «Nessuna sveglia per domani»
        String al = Quando.lockAlarm(U.hourNow(), System.currentTimeMillis(), U.nextAlarmTime(this), U.startOfDay(1), U.startOfDay(2));
        // 0.13: la sveglia di domani (o la sua assenza) sta sulla riga di Domani, come in home
        String alTomorrow = null;
        if (al != null && !al.startsWith("Sveglia oggi")) { alTomorrow = al.replace("Sveglia domani", "Sveglia"); al = null; }
        // 0.13.1: come in home, la sveglia di oggi resta visibile finché non suona, non solo nelle 2 ore prima
        if (al == null) { String t = Quando.todayAlarm(System.currentTimeMillis(), U.nextAlarmTime(this), U.startOfDay(1)); if (t != null) al = t.replace("Sveglia", "Sveglia oggi"); }
        alarm.setText(al == null ? "" : al);
        alarm.setVisibility(al == null ? View.GONE : View.VISIBLE);
        U.alarmIcon(alarm, al != null, U.ON_DARK);
        alarm.setTextColor(U.ON_DARK);

        next.removeAllViews();
        // 0.12.4: stessa regola della home. Oggi: impegni non finiti, anche quelli di tutto il giorno;
        // Domani compare dalle 17, o prima se oggi non resta niente (né impegni né cose da fare)
        long now = System.currentTimeMillis();
        List<U.Event> ev = new java.util.ArrayList<U.Event>();
        List<U.Event> all = U.events(this, U.startOfDay(0), U.startOfDay(1));
        for (U.Event e : all) if (!e.allDay && e.end >= now) ev.add(e);
        dateChips.removeAllViews();
        View chips = U.allDayChips(this, all, U.ON_DARK, 0xFF34332F, false);
        if (chips != null) dateChips.addView(chips, U.full());
        dateChips.setVisibility(chips != null ? View.VISIBLE : View.GONE);
        List<Tasks.Task> tasks = Tasks.forToday(this, false, false);
        boolean todayEmpty = ev.isEmpty() && tasks.isEmpty();
        if (!ev.isEmpty()) next.addView(darkLabel("Prossimi"));
        else if (todayEmpty) {
            next.addView(darkLabel("Oggi"));
            next.addView(U.text(this, "Niente più in programma", 16, U.ON_DARK_MUTED, false));
        }
        boolean nextMarked = false;
        int shown = 0;
        for (int i = 0; i < ev.size() && i < MAX_ROWS; i++) {
            final U.Event e = ev.get(i);
            boolean strong = !nextMarked;
            if (strong) nextMarked = true;
            next.addView(eventRow(e, strong));
            shown++;
        }
        if (ev.size() > MAX_ROWS) next.addView(more(ev.size() - MAX_ROWS));
        if (Quando.showTomorrow(U.hourNow(), todayEmpty)) {
            List<U.Event> tomAll = U.events(this, U.startOfDay(1), U.startOfDay(2)), tom = new java.util.ArrayList<U.Event>();
            for (U.Event e : tomAll) if (!e.allDay) tom.add(e);
            int room = Math.max(2, MAX_ROWS - shown);
            if (next.getChildCount() > 0) next.addView(sep(), sepLp()); // 0.25: un separatore prima di Domani
            next.addView(MainActivity.dayRow(this, "Domani · " + U.dayLabel(U.startOfDay(1)), alTomorrow, U.ON_DARK_MUTED, U.ON_DARK,
                    null), U.full());
            // 0.25: come oggi, gli eventi di tutto il giorno vanno sotto la riga di Domani, sopra quelli con l'ora
            View tomChips = U.allDayChips(this, tomAll, U.ON_DARK, 0xFF34332F, false);
            if (tomChips != null) next.addView(tomChips, U.full());
            if (tomAll.isEmpty()) next.addView(U.text(this, "Niente in programma", 16, U.ON_DARK_MUTED, false));
            for (int i = 0; i < tom.size() && i < room; i++) next.addView(eventRow(tom.get(i), false));
            if (tom.size() > room) next.addView(more(tom.size() - room));
        }

        // E001: sul blocco i task non si leggono. «TASK» porta due numeri: i task di oggi e, col «!»,
        // gli urgenti dei prossimi 7 giorni. Un tocco chiede lo sblocco e apre la home sui task
        todo.removeAllViews();
        int[] k = Tasks.counts(this);
        if (k[0] > 0 || k[1] > 0) {
            LinearLayout tr = U.row(this);
            tr.setMinimumHeight(U.dp(this, 44));
            TextView tl = darkLabel("Task");
            tl.setPadding(0, 0, U.dp(this, 10), 0);
            tr.addView(tl);
            if (k[0] > 0) {
                TextView a = U.badge(this, U.ON_DARK, 0xFF3A3935);
                a.setText(String.valueOf(k[0]));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, U.dp(this, 22));
                lp.rightMargin = U.dp(this, 8);
                tr.addView(a, lp);
            }
            if (k[1] > 0) {
                TextView b = U.badge(this, U.ON_DARK, 0xFF3A3935);
                android.text.SpannableString bs = new android.text.SpannableString("! " + k[1]);
                bs.setSpan(new android.text.style.ForegroundColorSpan(0xFFF2766B), 0, 1, 0);
                bs.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, 1, 0);
                b.setText(bs);
                tr.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, U.dp(this, 22)));
            }
            Press.rowOnDark(tr);
            tr.setContentDescription("Task: " + k[0] + " oggi" + (k[1] > 0 ? ", " + k[1] + " urgenti questa settimana" : "") + ". Sblocca e apri la home sui task");
            tr.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { unlockThen(new Intent(LockActivity.this, MainActivity.class).putExtra("tasks", true)); }
            });
            todo.addView(tr, U.full());
        }

        card(next);
        card(todo);

        int n = U.listenerEnabled(this) ? Store.count(this, Store.WAITING) : 0;
        notifRow.setVisibility(U.listenerEnabled(this) && Goals.on(this, Goals.NOTIF) ? View.VISIBLE : View.GONE); // 0.27: solo con «Meno notifiche»
        notifN.setText(String.valueOf(n));
        notifN.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
        notifRow.setContentDescription(n == 0 ? "Notifiche" : "Notifiche, " + n + " per te");
    }

    private View eventRow(final U.Event e, boolean strong) {
        View r = row(U.hhmm(e.begin), e.title, null, strong);
        if (e.editable() && e.eventId >= 0) {
            Press.rowOnDark(r);
            r.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { unlockThen(U.editIntent(LockActivity.this, e)); }
            });
        }
        return r;
    }

    private TextView darkLabel(String s) {
        TextView t = U.text(this, s.toUpperCase(Locale.ITALY), 12, U.ON_DARK_MUTED, false);
        t.setLetterSpacing(0.08f);
        t.setPadding(0, U.dp(this, 14), 0, U.dp(this, 4));
        return t;
    }

    private View row(String left, String title, String right, boolean strong) {
        LinearLayout r = U.row(this);
        r.setPadding(0, U.dp(this, 3), 0, U.dp(this, 3));
        r.setMinimumHeight(U.dp(this, 36));
        TextView l = U.text(this, left, 15, U.ON_DARK, strong);
        l.setTypeface(strong ? U.SERIF_M : U.SERIF);
        l.setMinWidth(U.dp(this, 64));
        r.addView(l);
        TextView t = U.text(this, title, 16, strong ? U.ON_DARK : 0xFFD0D0CA, strong);
        t.setTypeface(strong ? U.SERIF_M : U.SERIF); // 0.18 (Evolutiva 008): titoli in Literata
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!TextUtils.isEmpty(right)) {
            boolean late = "scaduto".equals(right);
            r.addView(U.text(this, right, 12, late ? 0xFFE8B08A : U.ON_DARK_MUTED, late));
        }
        return r;
    }

    private TextView more(int n) {
        TextView t = U.text(this, "+" + n + (n == 1 ? " altro" : " altri"), 13, U.ON_DARK_MUTED, false);
        t.setPadding(U.dp(this, 64), U.dp(this, 2), 0, 0);
        return t;
    }

    // ---------- Azioni ----------

    /** E019: come sopra, ma apre ciò che l'app ha previsto per un tocco sulla notifica (se c'è). */
    private void unlockThen(android.app.PendingIntent pi) {
        if (pi != null) {
            try { pi.send(); } catch (Exception ignored) {} // come una schermata normale: compare dopo lo sblocco
        }
        dismissKeyguard();
    }

    /** Chiede lo sblocco di sistema; poi, se indicato, apre una schermata. */
    private void unlockThen(final Intent after) {
        if (after != null) {
            // Una schermata normale aperta da qui compare subito dopo lo sblocco
            after.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            U.start(this, after);
        }
        dismissKeyguard();
    }

    private void dismissKeyguard() {
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        boolean asked = false;
        try {
            // Android 8+: KeyguardManager.requestDismissKeyguard(activity, null)
            java.lang.reflect.Method m = KeyguardManager.class.getMethod("requestDismissKeyguard",
                    Activity.class, Class.forName("android.app.KeyguardManager$KeyguardDismissCallback"));
            m.invoke(km, this, null);
            asked = true;
        } catch (Throwable ignored) {}
        if (!asked) finish(); // mostra la schermata di sistema, che chiede impronta o PIN
    }

    private void camera() {
        Intent i = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE);
        if (!U.start(this, i)) U.start(this, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
    }

    private void emergency() {
        Intent i = new Intent("com.android.phone.EmergencyDialer.DIAL");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!U.start(this, i)) U.start(this, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")));
    }

    private void findTorch() {
        try {
            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer facing = cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
                if (flash != null && flash && facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) { torchId = id; break; }
            }
        } catch (Exception ignored) {}
        if (torchId == null) torchBtn.setVisibility(View.INVISIBLE);
    }

    private void toggleTorch() { setTorch(!torchOn); }

    private void setTorch(boolean on) {
        if (torchId == null) return;
        try {
            ((CameraManager) getSystemService(CAMERA_SERVICE)).setTorchMode(torchId, on);
            torchOn = on;
            torchBtn.setColorFilter(on ? U.DARK : U.ON_DARK, android.graphics.PorterDuff.Mode.SRC_IN);
            torchBg.setColor(on ? U.ON_DARK : 0xFF34332F);
            torchBtn.invalidate();
            torchBtn.setContentDescription(on ? "Torcia, accesa" : "Torcia, spenta");
        } catch (Exception e) {
            U.toast(this, "Torcia non disponibile");
        }
    }

    /** Da chiamare all'accensione dello schermo. */
    static void showIfLocked(Context c) {
        if (!U.prefs(c).getBoolean(U.K_LOCK, true)) return;
        KeyguardManager km = (KeyguardManager) c.getSystemService(KEYGUARD_SERVICE);
        if (km == null || !km.isKeyguardLocked()) return;
        Intent i = new Intent(c, LockActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        U.start(c, i);
    }

    /** 0.29: una scheda sul fondo scuro, solo se ha qualcosa dentro. */
    private void card(LinearLayout c) {
        if (c.getChildCount() == 0) {
            c.setBackground(null);
            c.setPadding(0, 0, 0, 0);
            c.setVisibility(View.GONE);
            return;
        }
        c.setVisibility(View.VISIBLE);
        c.setBackground(U.box(this, 0xFF252523, 0, Tokens.RADIUS_LG));
        int h = U.dp(this, Tokens.SPACE_4);
        c.setPadding(h, c == todo ? U.dp(this, 4) : 0, h, U.dp(this, c == todo ? 4 : 12));
    }

    /** 0.25: separatore sottile sul fondo scuro (prima di Domani, dentro la scheda). */
    private View sep() {
        View v = new View(this);
        v.setBackgroundColor(0xFF33322F);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    private LinearLayout.LayoutParams sepLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, U.dp(this, 1));
        lp.topMargin = U.dp(this, 14);
        lp.bottomMargin = U.dp(this, 6);
        return lp;
    }
}
