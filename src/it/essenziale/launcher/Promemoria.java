package it.essenziale.launcher;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.os.Build;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 0.32: i promemoria di −minus (Generali › Calendario › Promemoria).
 * <ul>
 * <li>Impegni senza avviso (presi da altri calendari): −minus avvisa lui, con l'anticipo scelto.</li>
 * <li>La tua giornata, al mattino: un solo avviso con impegni e task di oggi, mezz'ora dopo la sveglia.</li>
 * </ul>
 * Gli impegni che hanno un avviso nel calendario li avvisa il calendario: −minus non li ripete.
 * Una sola sveglia di Android alla volta: il prossimo avviso, o al più tra un'ora per vedere gli impegni nuovi.
 * La logica (orari, testi) è in {@link Avvisi}.
 */
final class Promemoria {
    private Promemoria() {}

    static final String K_DEF = "avviso_def", K_SENZA = "avvisi_senza", K_GIORNATA = "avvisi_giornata";
    private static final String K_SENT = "avvisi_inviati", K_DIGEST_DAY = "avvisi_giornata_giorno";
    static final String DEFAULT_CODE = Avvisi.DEFAULT;
    private static final long HOUR = 3600000L;
    private static final int RC_ALARM = 61, RC_OPEN = 62, ID_DIGEST = 6100;

    static String defaultCode(Context c) { return U.prefs(c).getString(K_DEF, DEFAULT_CODE); }
    static boolean senza(Context c) { return U.prefs(c).getBoolean(K_SENZA, true); }
    static boolean giornata(Context c) { return U.prefs(c).getBoolean(K_GIORNATA, true); }

    /** Manda gli avvisi dovuti e prepara il prossimo. Si chiama all'avvio, dopo ogni sveglia e quando cambia qualcosa. */
    static void schedule(Context c) {
        Context a = c.getApplicationContext();
        long now = System.currentTimeMillis();
        long next = now + HOUR; // per vedere gli impegni aggiunti da altre app
        boolean exact = false;
        SharedPreferences p = U.prefs(a);
        Set<String> sent = new HashSet<String>(p.getStringSet(K_SENT, new HashSet<String>()));
        boolean changed = false;

        // Impegni senza avviso
        String code = defaultCode(a);
        if (senza(a) && !Avvisi.NO.equals(code) && U.hasCalendar(a)) {
            for (U.Event e : U.events(a, now - 30 * 60000L, now + 26 * HOUR)) {
                if (e.allDay || e.hasAlarm) continue; // tutto il giorno: c'è la giornata del mattino
                int min = Avvisi.minutes(code, e.begin, false, AddActivity.dayStart(e.begin));
                if (min < 0) continue;
                long at = Avvisi.at(e.begin, min);
                String key = e.eventId + ":" + e.begin;
                if (sent.contains(key)) continue;
                if (Avvisi.due(at, e.begin, now)) {
                    postEvent(a, e, now);
                    sent.add(key);
                    changed = true;
                } else if (at > now && at < next) { next = at; exact = true; }
            }
        }

        // 0.33: i task con un avviso, all'ora scelta del loro giorno (spostato il task, si sposta l'avviso)
        for (Tasks.Task t : Tasks.all(a)) {
            if (t.done || t.remind < 0 || t.due <= 0) continue;
            long at = Avvisi.taskAt(t.due, t.remind);
            String key = "t" + t.id + ":" + at;
            if (sent.contains(key)) continue;
            if (Avvisi.taskDue(at, now)) {
                postTask(a, t);
                sent.add(key);
                changed = true;
            } else if (at > now && at < next) { next = at; exact = true; }
        }

        // La giornata, al mattino
        if (giornata(a)) {
            long today = U.startOfDay(0);
            long alarm = U.nextAlarmTime(a);
            long at = Avvisi.digestAt(today, alarm > 0 ? alarm : 0);
            if (p.getLong(K_DIGEST_DAY, 0) != today && now >= at && Avvisi.digestStillUseful(now, today)) {
                if (postDigest(a, now)) changed = true;
                p.edit().putLong(K_DIGEST_DAY, today).apply();
            }
            long tomorrow = U.startOfDay(1);
            long cand = p.getLong(K_DIGEST_DAY, 0) == today || now >= at ? Avvisi.digestAt(tomorrow, alarm > 0 ? alarm : 0) : at;
            if (cand > now && cand < next) { next = cand; exact = true; }
        }

        if (changed) {
            // si tengono solo gli avvisi delle ultime 48 ore
            List<String> keep = new ArrayList<String>();
            for (String k : sent) {
                try { if (Long.parseLong(k.substring(k.indexOf(':') + 1)) > now - 48 * HOUR) keep.add(k); } catch (Exception ignored) {}
            }
            p.edit().putStringSet(K_SENT, new HashSet<String>(keep)).apply();
        }
        setAlarm(a, next, exact);
    }

    private static void setAlarm(Context a, long at, boolean exact) {
        AlarmManager am = (AlarmManager) a.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = PendingIntent.getBroadcast(a, RC_ALARM, new Intent(a, Receiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            if (exact && (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Exception e) {
            am.set(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    // ---------- Le notifiche ----------

    private static final String CH = "promemoria";

    private static Notification.Builder builder(Context a) {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) a.getSystemService(Context.NOTIFICATION_SERVICE);
            android.app.NotificationChannel ch = new android.app.NotificationChannel(CH, "Promemoria", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Impegni senza avviso, avvisi dei task e la tua giornata, al mattino");
            nm.createNotificationChannel(ch);
            b = new Notification.Builder(a, CH);
        } else b = new Notification.Builder(a);
        int ic = a.getResources().getIdentifier("ic_calendario", "drawable", Ic.res(a));
        b.setSmallIcon(ic != 0 ? Icon.createWithResource(a, ic) : Icon.createWithResource("android", android.R.drawable.ic_menu_today));
        Intent home = new Intent(a, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        b.setContentIntent(PendingIntent.getActivity(a, RC_OPEN, home, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        b.setAutoCancel(true);
        return b;
    }

    /** L'avviso di un impegno: «Pediatra» · «10:00 – 11:00 · tra 30 minuti». Categoria evento: passa anche in sera. */
    private static void postEvent(Context a, U.Event e, long now) {
        String when = Notte.hhmm(minOfDay(e.begin)) + " – " + Notte.hhmm(minOfDay(e.end)) + " · " + Avvisi.relative(e.begin, now, U.startOfDay(0));
        Notification n = builder(a)
                .setContentTitle(e.title)
                .setContentText(when)
                .setCategory(Notification.CATEGORY_EVENT)
                .setPriority(Notification.PRIORITY_HIGH)
                .setDefaults(Notification.DEFAULT_ALL)
                .setWhen(e.begin)
                .build();
        notify(a, (int) (e.eventId * 31 + (e.begin / 60000L)), n);
    }

    /** 0.33: l'avviso di un task: «! Chiamare la scuola» · «Da fare oggi». Passa anche in sera, come gli impegni. */
    private static void postTask(Context a, Tasks.Task t) {
        Notification n = builder(a)
                .setContentTitle((t.urgent ? "! " : "") + t.title)
                .setContentText(t.note != null && t.note.length() > 0 ? "Da fare oggi · " + t.note : "Da fare oggi")
                .setCategory(Notification.CATEGORY_EVENT)
                .setPriority(Notification.PRIORITY_HIGH)
                .setDefaults(Notification.DEFAULT_ALL)
                .build();
        notify(a, 7000 + (t.id.hashCode() & 0xfffff), n);
    }

    /** La giornata: «Oggi: 2 impegni, 2 task urgenti», sotto le righe. Senza suono: è il mattino, la vedi quando vuoi. */
    private static boolean postDigest(Context a, long now) {
        List<U.Event> ev = new ArrayList<U.Event>();
        for (U.Event e : U.events(a, U.startOfDay(0), U.startOfDay(1))) if (e.allDay || e.end > now) ev.add(e);
        List<Tasks.Task> tasks = Tasks.forToday(a, false, false);
        int urgent = 0;
        for (Tasks.Task t : tasks) if (t.urgent) urgent++;
        String title = Avvisi.digestTitle(ev.size(), urgent, tasks.size());
        if (title == null) return false;
        StringBuilder body = new StringBuilder();
        for (U.Event e : ev) body.append(e.allDay ? "Tutto il giorno · " : Notte.hhmm(minOfDay(e.begin)) + " ").append(e.title).append('\n');
        for (Tasks.Task t : tasks) if (t.urgent) body.append("! ").append(t.title).append('\n');
        for (Tasks.Task t : tasks) if (!t.urgent) body.append(t.title).append('\n');
        String text = body.toString().trim();
        Notification n = builder(a)
                .setContentTitle(title)
                .setContentText(text.replace("\n", " · "))
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setPriority(Notification.PRIORITY_DEFAULT)
                .setDefaults(0)
                .setSound(null)
                .setVibrate(null)
                .build();
        notify(a, ID_DIGEST, n);
        return true;
    }

    private static void notify(Context a, int id, Notification n) {
        try {
            NotificationManager nm = (NotificationManager) a.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify("promemoria", id, n);
        } catch (Exception ignored) {}
    }

    private static int minOfDay(long t) {
        java.util.Calendar k = java.util.Calendar.getInstance();
        k.setTimeInMillis(t);
        return k.get(java.util.Calendar.HOUR_OF_DAY) * 60 + k.get(java.util.Calendar.MINUTE);
    }

    /** La sveglia di Android, il riavvio, il cambio d'ora e i calendari cambiati da altre app. */
    public static final class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            final PendingResult r = goAsync();
            final Context a = c.getApplicationContext();
            new Thread(new Runnable() {
                public void run() {
                    try { schedule(a); } finally { r.finish(); }
                }
            }).start();
        }
    }
}
