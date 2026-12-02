package it.essenziale.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * 0.29: la copia delle scelte e dei task di −minus (tutto sta in un solo file di preferenze).
 * «Esporta / Importa» (Impostazioni › Altro) scrive e rilegge un file scelto con la finestra di Android: nessun permesso,
 * niente rete. «Prova il primo avvio da zero» (Registro per la beta) mette da parte una copia, fa partire il primo
 * avvio come su un telefono nuovo e alla fine rimette tutto com'era.
 */
final class Copia {
    private Copia() {}

    static final String MARK = "minus-copia", TRIAL_FILE = "prova_primo_avvio.json";
    static final int REQ_EXPORT = 41, REQ_IMPORT = 42;

    /** Tutte le preferenze come testo: {"tipo":"minus-copia","versione":1,"preferenze":{chiave:{t,v}}}. */
    static String export(Context c) throws Exception {
        JSONObject prefs = new JSONObject();
        for (Map.Entry<String, ?> e : U.prefs(c).getAll().entrySet()) {
            Object v = e.getValue();
            JSONObject o = new JSONObject();
            if (v instanceof Boolean) o.put("t", "b");
            else if (v instanceof Integer) o.put("t", "i");
            else if (v instanceof Long) o.put("t", "l");
            else if (v instanceof Float) o.put("t", "f");
            else if (v instanceof Set) {
                o.put("t", "s");
                JSONArray a = new JSONArray();
                for (Object x : (Set<?>) v) a.put(String.valueOf(x));
                o.put("v", a);
                prefs.put(e.getKey(), o);
                continue;
            } else o.put("t", "t");
            o.put("v", v);
            prefs.put(e.getKey(), o);
        }
        JSONObject root = new JSONObject();
        root.put("tipo", MARK);
        root.put("versione", 1);
        root.put("creata", System.currentTimeMillis());
        root.put("preferenze", prefs);
        return root.toString();
    }

    /** Sostituisce tutte le preferenze con quelle della copia. Restituisce quante voci; -1 se il file non è una copia di −minus. */
    static int restore(Context c, String text) {
        try {
            JSONObject root = new JSONObject(text);
            if (!MARK.equals(root.optString("tipo"))) return -1;
            JSONObject prefs = root.getJSONObject("preferenze");
            SharedPreferences.Editor ed = U.prefs(c).edit().clear();
            int n = 0;
            Iterator<String> it = prefs.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject o = prefs.getJSONObject(k);
                String t = o.optString("t");
                if ("b".equals(t)) ed.putBoolean(k, o.getBoolean("v"));
                else if ("i".equals(t)) ed.putInt(k, o.getInt("v"));
                else if ("l".equals(t)) ed.putLong(k, o.getLong("v"));
                else if ("f".equals(t)) ed.putFloat(k, (float) o.getDouble("v"));
                else if ("s".equals(t)) {
                    Set<String> s = new HashSet<String>();
                    JSONArray a = o.getJSONArray("v");
                    for (int i = 0; i < a.length(); i++) s.add(a.getString(i));
                    ed.putStringSet(k, s);
                } else ed.putString(k, o.getString("v"));
                n++;
            }
            ed.commit();
            return n;
        } catch (Exception e) {
            return -1;
        }
    }

    // ---------- Esporta / Importa (finestra dei file di Android) ----------

    static void askExport(Activity a) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "minus-" + new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ITALY).format(new java.util.Date()) + ".json");
        if (!U.start(a, i, REQ_EXPORT)) U.toast(a, "Non trovo dove salvare il file");
    }

    static void askImport(Activity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        if (!U.start(a, i, REQ_IMPORT)) U.toast(a, "Non trovo i file del telefono");
    }

    static boolean write(Context c, android.net.Uri uri) {
        OutputStream out = null;
        try {
            out = c.getContentResolver().openOutputStream(uri);
            out.write(export(c).getBytes("UTF-8"));
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            try { if (out != null) out.close(); } catch (Exception ignored) {}
        }
    }

    static String read(Context c, android.net.Uri uri) {
        try {
            return readAll(c.getContentResolver().openInputStream(uri));
        } catch (Exception e) {
            return null;
        }
    }

    private static String readAll(InputStream in) throws Exception {
        try {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                b.write(buf, 0, n);
                if (b.size() > 5 * 1024 * 1024) throw new Exception("troppo grande");
            }
            return b.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    // ---------- Prova il primo avvio da zero ----------

    static boolean trialActive(Context c) { return new File(c.getFilesDir(), TRIAL_FILE).exists(); }

    /** Mette da parte tutto, svuota e apre il primo avvio come su un telefono nuovo. */
    static void startTrial(Activity a) {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(new File(a.getFilesDir(), TRIAL_FILE));
            out.write(export(a).getBytes("UTF-8"));
            out.getFD().sync();
        } catch (Exception e) {
            U.toast(a, "Non riesco a mettere da parte le tue scelte: la prova non parte");
            return;
        } finally {
            try { if (out != null) out.close(); } catch (Exception ignored) {}
        }
        U.prefs(a).edit().clear().commit();
        a.startActivity(new Intent(a, OnboardingActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** Fine della prova: rimette tutto com'era (anche dopo una chiusura improvvisa). */
    static void endTrial(Context c) {
        File f = new File(c.getFilesDir(), TRIAL_FILE);
        if (!f.exists()) return;
        try {
            String text = readAll(new FileInputStream(f));
            if (restore(c, text) >= 0) f.delete();
        } catch (Exception ignored) {}
        U.applyTheme(c);
    }
}
