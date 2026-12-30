package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.LruCache;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;

/**
 * 2.54: nombres e íconos de las apps en memoria, para que la caja de apps abra y se deslice sin esperas.
 *
 * Leer el nombre y el ícono de una app obliga a Android a abrir su APK: en las pantallas de gama baja son decenas de
 * milisegundos por app, y antes se repetía con todas cada vez que se abría la caja y otra vez al deslizar. Ahora los
 * nombres se guardan y los íconos se preparan en un hilo aparte, al tamaño justo de la celda, y quedan en una memoria
 * con tope (las pantallas con Android 4.x tienen poca).
 *
 * 2.61: los nombres quedan también guardados en el equipo, porque al encender el carro se leían todos otra vez con la
 * pantalla esperando y en equipos lentos Android llegó a decir «StradaOS no responde» (Play Console). Si es la primera
 * vez y leerlos tarda más de BUDGET, los que faltan se leen aparte y la pantalla se pone al día al terminar.
 */
final class AppCache {

    /** Consigue el ícono de una app (el propio, el del pack o el de siempre). Corre en el hilo de los íconos. */
    interface Maker { Drawable make(ResolveInfo r, boolean light); }

    private static final class Job {
        ResolveInfo r;
        String key;
        int px;
        boolean light;
        WeakReference<ImageView> to;    // null = solo prepararlo
    }

    private final Maker maker;
    private final Resources res;
    private final HashMap<String, String> labels = new HashMap<String, String>();
    private final LruCache<String, Bitmap> icons;
    private final LinkedList<Job> jobs = new LinkedList<Job>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Thread worker;

    /** Lo más que la pantalla espera por nombres que no se conocen (ms, sumados). */
    private static final long BUDGET = 1500;
    static int testDelay;                       // solo la regresión: cuánto tarda en leerse cada nombre
    private final SharedPreferences disk;       // aparte de la configuración: no entra en la copia de seguridad
    private final HashMap<String, String> fresh = new HashMap<String, String>();        // leídos y aún sin guardar
    private final java.util.HashSet<String> old = new java.util.HashSet<String>();      // salieron de lo guardado: se revisan luego
    private final LinkedList<ResolveInfo> late = new LinkedList<ResolveInfo>();         // se leen aparte
    private final Runnable lateDone;
    private boolean slow;
    private long spent, spentAt;

    /** lateDone corre en la pantalla cuando ya se leyeron aparte los nombres que faltaban. */
    AppCache(Context c, Resources res, Maker maker, Runnable lateDone) {
        this.disk = c.getSharedPreferences("app_names", 0);
        this.lateDone = lateDone;
        this.res = res;
        this.maker = maker;
        int max = (int) Math.max(1 << 20, Math.min(12 << 20, Runtime.getRuntime().maxMemory() / 16));
        icons = new LruCache<String, Bitmap>(max) {
            @Override protected int sizeOf(String k, Bitmap b) { return b.getRowBytes() * b.getHeight(); }
        };
    }

    static String comp(ResolveInfo r) { return r.activityInfo.packageName + "/" + r.activityInfo.name; }

    // ── nombres ──

    String label(PackageManager pm, ResolveInfo r) {
        String k = comp(r);
        synchronized (labels) { String l = labels.get(k); if (l != null) return l; }
        String sig = sig(r);
        if (sig != null) {
            String d = disk.getString(k, null);
            if (d != null && d.startsWith(sig + "\n")) {
                String l = d.substring(sig.length() + 1);
                synchronized (labels) { labels.put(k, l); old.add(k); }
                return l;
            }
        }
        boolean main = sig != null && Looper.myLooper() == Looper.getMainLooper();
        long t = SystemClock.elapsedRealtime();
        if (main) synchronized (late) {
            if (!slow && t - spentAt > 10000) spent = 0;
            if (!slow && spent > BUDGET) { slow = true; readLate(pm); }
            if (slow) {
                for (ResolveInfo x : late) if (comp(x).equals(k)) return r.activityInfo.packageName;
                late.add(r);
                late.notifyAll();
                return r.activityInfo.packageName;      // por unos segundos, mientras se lee el nombre
            }
        }
        String l = read(pm, r, k, sig);
        if (main) synchronized (late) { spentAt = SystemClock.elapsedRealtime(); spent += spentAt - t; }
        return l;
    }

    private String read(PackageManager pm, ResolveInfo r, String k, String sig) {
        if (testDelay > 0) SystemClock.sleep(testDelay);
        String l = String.valueOf(r.loadLabel(pm));
        synchronized (labels) { labels.put(k, l); old.remove(k); if (sig != null) fresh.put(k, sig + "\n" + l); }
        return l;
    }

    /** Cambia si la app se actualizó o si el sistema está en otro idioma; null en los accesos propios, que no se guardan. */
    private static String sig(ResolveInfo r) {
        ApplicationInfo a = r.activityInfo.applicationInfo;
        if (a == null || a.sourceDir == null) return null;
        return a.sourceDir + "|" + a.targetSdkVersion + "|" + Resources.getSystem().getConfiguration().locale;
    }

    private void readLate(final PackageManager pm) {
        Guard.note("nombres de las apps: lentos, se leen aparte");
        new Thread(null, new Runnable() { public void run() {
            while (true) {
                ResolveInfo r;
                synchronized (late) {
                    if (late.isEmpty()) try { late.wait(400); } catch (InterruptedException ignored) { }
                    if (late.isEmpty()) break;
                    r = late.getFirst();
                }
                try { read(pm, r, comp(r), sig(r)); }
                catch (Throwable e) { synchronized (labels) { labels.put(comp(r), r.activityInfo.packageName); } }
                synchronized (late) { late.remove(r); }
            }
            save();
            ui.post(new Runnable() { public void run() {
                synchronized (late) { slow = false; spent = 0; }
                lateDone.run();
            } });
        } }, "StradaNombres", 512 * 1024).start();
    }

    /** Guarda los nombres nuevos para la próxima vez que se encienda. */
    void save() {
        HashMap<String, String> f;
        synchronized (labels) { if (fresh.isEmpty()) return; f = new HashMap<String, String>(fresh); fresh.clear(); }
        SharedPreferences.Editor e = disk.edit();
        for (java.util.Map.Entry<String, String> x : f.entrySet()) e.putString(x.getKey(), x.getValue());
        e.apply();
    }

    /** Con calma y aparte: revisa que los nombres guardados sigan siendo los de cada app y olvida los de apps que ya no están. */
    void verify(final PackageManager pm, List<ResolveInfo> list) {
        final List<ResolveInfo> l = new java.util.ArrayList<ResolveInfo>(list);
        new Thread(null, new Runnable() { public void run() {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                java.util.HashSet<String> all = new java.util.HashSet<String>();
                for (ResolveInfo r : l) {
                    String k = comp(r);
                    all.add(k);
                    boolean check;
                    synchronized (labels) { check = old.contains(k); }
                    if (check) { read(pm, r, k, sig(r)); Thread.sleep(30); }
                }
                SharedPreferences.Editor e = null;
                for (String k : disk.getAll().keySet()) if (!all.contains(k)) (e == null ? e = disk.edit() : e).remove(k);
                if (e != null) e.apply();
                save();
            } catch (Throwable e) { Guard.note("nombres de las apps: " + e); }
        } }, "StradaNombres", 512 * 1024).start();
    }

    /** Solo la regresión: como recién encendido (disco = también se olvida lo guardado, como la primera vez). */
    void testForget(boolean all) {
        synchronized (labels) { labels.clear(); old.clear(); fresh.clear(); }
        if (all) disk.edit().clear().commit();
        synchronized (late) { slow = false; spent = 0; }
    }

    boolean waiting() { synchronized (late) { return slow; } }

    /** Una app se instaló, se actualizó o se quitó (null = todas, por ejemplo al cambiar el idioma del sistema). */
    void forget(String pkg) {
        if (pkg != null) {
            SharedPreferences.Editor e = null;
            for (String k : disk.getAll().keySet()) if (k.startsWith(pkg + "/")) (e == null ? e = disk.edit() : e).remove(k);
            if (e != null) e.apply();
        }
        synchronized (labels) {
            if (pkg == null) labels.clear();
            else for (String k : new java.util.ArrayList<String>(labels.keySet())) if (k.startsWith(pkg + "/")) labels.remove(k);
        }
        if (pkg == null) { icons.evictAll(); return; }
        for (String k : icons.snapshot().keySet()) if (k.startsWith(pkg + "/")) icons.remove(k);
    }

    /** Poca memoria: los íconos se sueltan (se vuelven a preparar cuando hagan falta). */
    void trim() { icons.evictAll(); }

    // ── íconos ──

    private static String key(ResolveInfo r, int px, boolean light, String tag) { return comp(r) + "|" + px + "|" + light + "|" + tag; }

    /**
     * Pone el ícono en «to»: al instante si ya está en memoria; si no, queda vacío y aparece apenas esté listo. «tag»
     * cambia cuando cambian los íconos (otro pack, un ícono propio), para no mostrar uno viejo.
     */
    void show(ImageView to, ResolveInfo r, int px, boolean light, String tag) {
        String k = key(r, px, light, tag);
        if (k.equals(to.getTag()) && to.getDrawable() != null) return;
        to.setTag(k);
        Bitmap b = icons.get(k);
        if (b != null) { to.setImageDrawable(new BitmapDrawable(res, b)); return; }
        to.setImageDrawable(null);
        add(r, k, px, light, to);
    }

    /** Deja listos los íconos de la lista, con calma, para la primera vez que se abra la caja. */
    void warm(List<ResolveInfo> list, int px, boolean light, String tag) {
        for (ResolveInfo r : list) {
            String k = key(r, px, light, tag);
            if (icons.get(k) == null) add(r, k, px, light, null);
        }
    }

    private void add(ResolveInfo r, String k, int px, boolean light, ImageView to) {
        Job j = new Job();
        j.r = r; j.key = k; j.px = Math.max(1, px); j.light = light;
        j.to = to != null ? new WeakReference<ImageView>(to) : null;
        synchronized (jobs) {
            // lo que se está viendo va primero; lo preparado con calma, al final
            if (to != null) jobs.addFirst(j); else jobs.addLast(j);
            if (worker == null) {
                worker = new Thread(null, new Runnable() { public void run() { work(); } }, "StradaIconos", 512 * 1024);
                worker.setDaemon(true);
                worker.start();
            }
            jobs.notifyAll();
        }
    }

    private void work() {
        while (true) {
            final Job j;
            synchronized (jobs) {
                if (jobs.isEmpty()) try { jobs.wait(30000); } catch (InterruptedException ignored) { }
                if (jobs.isEmpty()) { worker = null; return; }       // sin trabajo: el hilo no se queda
                j = jobs.removeFirst();
            }
            final ImageView to = j.to != null ? j.to.get() : null;
            if (j.to != null && (to == null || !j.key.equals(to.getTag()))) continue;   // la celda ya muestra otra app
            try { Process.setThreadPriority(to != null ? Process.THREAD_PRIORITY_DEFAULT + Process.THREAD_PRIORITY_LESS_FAVORABLE : Process.THREAD_PRIORITY_BACKGROUND); }
            catch (Throwable ignored) { }
            Bitmap b = icons.get(j.key);
            if (b == null) {
                try { b = draw(maker.make(j.r, j.light), j.px); }
                catch (OutOfMemoryError e) { icons.evictAll(); }
                catch (Throwable e) { Guard.note("ícono de " + j.key + ": " + e); }
                if (b != null) icons.put(j.key, b);
            }
            if (to == null) continue;
            final Bitmap fb = b;
            ui.post(new Runnable() { public void run() {
                if (!j.key.equals(to.getTag())) return;
                if (fb != null) to.setImageDrawable(new BitmapDrawable(res, fb));
                else to.setImageResource(android.R.drawable.sym_def_app_icon);
            } });
        }
    }

    /** El ícono dibujado a px × px, centrado y sin deformar (como lo ponía ImageView). */
    private Bitmap draw(Drawable d, int px) {
        if (d == null) return null;
        // copia propia: el del pack o el de la barra puede estar dibujándose en la pantalla en este momento
        Drawable.ConstantState cs = d.getConstantState();
        if (cs != null) d = cs.newDrawable(res);
        int iw = d.getIntrinsicWidth(), ih = d.getIntrinsicHeight(), w = px, h = px;
        if (iw > 0 && ih > 0) {
            float k = Math.min(px / (float) iw, px / (float) ih);
            w = Math.max(1, Math.round(iw * k));
            h = Math.max(1, Math.round(ih * k));
        }
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        d.setFilterBitmap(true);
        int x = (px - w) / 2, y = (px - h) / 2;
        d.setBounds(x, y, x + w, y + h);
        d.draw(new Canvas(b));
        return b;
    }
}
