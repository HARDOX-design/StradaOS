package com.stradaos.launcher;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;

/**
 * Abre una app de mapa (Waze, Google Maps u otra) en una ventana libre sobre el hueco del mapa del tema Cristal (2.53).
 * Android 9+ (API 28; en Android 8 la ventana esconde StradaOS). No usa métodos ocultos: agrega el modo de ventana al Bundle de ActivityOptions, que Android lee
 * igual; si la pantalla no lo soporta, lo ignora y la app se abre a pantalla completa.
 */
final class MapWin {
    private MapWin() { }

    /** Formas de pedir la ventana: la de Android, la de Huawei/Honor, la de Oppo/Realme/OnePlus y solo con el tamaño. */
    static final int FREE = 0, HUAWEI = 1, ZOOM = 2, BOUNDS = 3, FORMS = 4;

    static boolean possible() { return Build.VERSION.SDK_INT >= 28; }

    /** El fabricante declara ventanas libres. */
    static boolean feature(Context c) {
        try { return c.getPackageManager().hasSystemFeature("android.software.freeform_window_management"); }
        catch (Throwable e) { return false; }
    }

    /** Opción de desarrollador (1 encendida, 0 apagada, -1 no se pudo leer o nunca se tocó). */
    static int global(Context c, String key) {
        try { return Settings.Global.getInt(c.getContentResolver(), key, -1); }
        catch (Throwable e) { return -1; }
    }

    static boolean testNo;   // solo StradaOS Prueba (gancho ventana:soporta=0): como una pantalla que no declara ventanas libres

    static boolean supported(Context c) {
        return possible() && !testNo && (feature(c) || global(c, "enable_freeform_support") == 1);
    }

    /**
     * Android escucha los toques hasta 30 dp por fuera de una ventana libre para estirarla, así que se traga los que caen ahí.
     * Todo botón de StradaOS debe quedar al menos a esta distancia de la ventana (en la Huawei la pestañita no respondía).
     */
    static final int AIR = 34;

    /**
     * Números de tarea de cada app abierta en ventana. Android no mueve una ventana ya abierta cuando se vuelve a pedir la
     * app con otro tamaño: solo con su número (ActivityManager.moveTaskToFront, permiso REORDER_TASKS). Valen hasta que la
     * pantalla se reinicie. Si el usuario cierra la app, al abrirla otra vez Android le da un número NUEVO y el viejo no hace
     * nada: por eso, siempre que se pudo haber cerrado, se vuelve a averiguar (Main.winSure). Sin eso, la r2 dejaba de mover la
     * ventana (S23 Ultra y Huawei) y de esconderla (S23 Ultra) después de cerrarla una vez (16 dic.).
     * Se guardan rangos «desde-hasta», el más nuevo primero.
     */
    private static SharedPreferences store(Context c) {
        SharedPreferences p = c.getSharedPreferences("mapwin", 0);
        int boot = global(c, "boot_count");
        if (p.getInt("boot", -2) != boot || p.getInt("v", 0) != 2) p.edit().clear().putInt("boot", boot).putInt("v", 2).apply();
        return p;
    }

    /** Para el registro: los números guardados («12-12,9-9»), o vacío. */
    static String tasks(Context c, String pkg) { return pkg == null ? "" : store(c).getString(pkg, ""); }
    static boolean known(Context c, String pkg) { return tasks(c, pkg).length() > 0; }
    static void forget(Context c) { store(c).edit().clear().apply(); }

    private static final int KEEP = 6;

    /**
     * El mismo pedido para todos los números guardados. Los de ventanas cerradas no hacen nada. El más viejo va de último: si la
     * app nunca se cerró y entre las marcas apareció la tarea de otra cosa, la del mapa queda encima.
     */
    private static void each(Context c, String pkg, Bundle b) {
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        for (String r : tasks(c, pkg).split(",")) {
            int i = r.indexOf('-');
            if (i <= 0) continue;
            for (int t = Integer.parseInt(r.substring(0, i)), n = Integer.parseInt(r.substring(i + 1)); t <= n; t++)
                am.moveTaskToFront(t, ActivityManager.MOVE_TASK_NO_USER_ACTION, b);
        }
    }

    /**
     * Android numera las tareas en orden. Se crea una tarea propia vacía (no se ve), se anota su número y se quita. Una marca
     * antes de abrir la app y otra después encierran el número de la tarea nueva.
     */
    static int mark(Activity a) {
        long t0 = android.os.SystemClock.uptimeMillis();
        try {
            ActivityManager am = (ActivityManager) a.getSystemService(Context.ACTIVITY_SERVICE);
            android.util.Size z = am.getAppTaskThumbnailSize();
            Intent i = new Intent(Intent.ACTION_VIEW).setClass(a, MapMark.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
            int id = am.addAppTask(a, i, null, Bitmap.createBitmap(Math.max(1, z.getWidth()), Math.max(1, z.getHeight()), Bitmap.Config.ARGB_8888));
            for (ActivityManager.AppTask t : am.getAppTasks()) {
                ActivityManager.RecentTaskInfo ti = t.getTaskInfo();
                if (ti != null && ti.persistentId == id && id != a.getTaskId()) t.finishAndRemoveTask();
            }
            markMs = android.os.SystemClock.uptimeMillis() - t0;
            return id;
        } catch (Throwable e) { lastError = String.valueOf(e); return -1; }
    }
    static String lastError;
    private static long markMs;

    /** Con la marca de antes de abrir: si entre las dos hubo tareas nuevas, esas son las de la app (1). 0 si ya estaba abierta, -1 si no se supo. */
    static int learn(Activity a, String pkg, int before) {
        int after = mark(a);
        android.util.Log.i("StradaVentana", "marcas " + before + " y " + after + (after <= 0 ? " " + lastError : "") + " (" + markMs + " ms)");
        if (before <= 0 || after <= before || after > before + 4) return -1;
        if (after == before + 1) return 0;
        StringBuilder s = new StringBuilder().append(before + 1).append('-').append(after - 1);
        int n = 1;
        for (String r : tasks(a, pkg).split(",")) if (r.length() > 0 && n++ < KEEP) s.append(',').append(r);
        store(a).edit().putString(pkg, s.toString()).apply();
        return 1;
    }

    /** Lleva la ventana ya abierta a ese hueco. Sin su número (se abrió por fuera de StradaOS) Android no la mueve. */
    static String move(Context c, String pkg, Rect r, int form) {
        return known(c, pkg) ? place(c, pkg, r, form) : open(c, pkg, r, form);
    }

    /**
     * Trae StradaOS al frente: la ventana de la app queda escondida detrás, sin cerrarse. Se usa al cambiar de app y SIEMPRE
     * antes de mostrar un diálogo o menú de StradaOS (Android pinta la ventana por encima de ellos); al cerrarlo, move() la devuelve.
     */
    static void cover(Activity a) {
        try { ((ActivityManager) a.getSystemService(Context.ACTIVITY_SERVICE)).moveTaskToFront(a.getTaskId(), ActivityManager.MOVE_TASK_NO_USER_ACTION); }
        catch (Throwable ignored) { }
    }

    /**
     * La pasa a pantalla completa, para que StradaOS la pueda tapar (cover, enseguida) donde las ventanas libres flotan siempre
     * encima. Medido el 16 dic. en Android 12, 14 y 16 con la ventana siempre encima: con su número, los dos pedidos seguidos y
     * SIN animación propia (makeCustomAnimation lo estropea en Android 16) cambia de un cuadro al otro, sin destello.
     * start: pidiendo la app otra vez, que es la forma que queda si no se sabe su número (en Android 12 y 14 no la cambia).
     */
    static String full(Activity a, String pkg, boolean start) {
        try {
            android.graphics.Point z = new android.graphics.Point();
            a.getWindowManager().getDefaultDisplay().getRealSize(z);
            Bundle b = options(FREE, new Rect(0, 0, z.x, z.y));
            b.putInt("android.activity.windowingMode", 1);
            if (start || !known(a, pkg)) {
                Intent i = a.getPackageManager().getLaunchIntentForPackage(pkg);
                if (i == null) return "no instalada";
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
                a.startActivity(i, b);
                return null;
            }
            each(a, pkg, b);
            return null;
        } catch (Throwable e) { return String.valueOf(e); }
    }

    /**
     * Último recurso para esconderla donde flota siempre encima y no acepta pasar a pantalla completa: se saca por la esquina de
     * abajo a la derecha. Mover la ventana con su número sí funciona en Samsung. Android deja a la vista una puntica (48 x 32 dp).
     */
    static String corner(Activity a, String pkg, int form) {
        if (!known(a, pkg)) return "sin número";
        android.graphics.Point z = new android.graphics.Point();
        a.getWindowManager().getDefaultDisplay().getRealSize(z);
        return place(a, pkg, new Rect(z.x - 1, z.y - 1, z.x - 1 + z.x / 2, z.y - 1 + z.y / 2), form);
    }

    private static String place(Context c, String pkg, Rect r, int form) {
        try {
            each(c, pkg, options(form, r));
            return null;
        } catch (Throwable e) { return String.valueOf(e); }
    }

    /** Barras del sistema (aunque estén ocultas): al abrir la ventana salen, y Android la corre hacia abajo si las pisa. */
    static Rect bars(View v) {
        Rect o = new Rect();
        if (Build.VERSION.SDK_INT < 23) return o;
        WindowInsets w = v.getRootWindowInsets();
        if (w == null) return o;
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets i = w.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars());
            o.set(i.left, i.top, i.right, i.bottom);
        } else o.set(w.getStableInsetLeft(), w.getStableInsetTop(), w.getStableInsetRight(), w.getStableInsetBottom());
        return o;
    }

    static Bundle options(int form, Rect r) {
        ActivityOptions o = ActivityOptions.makeBasic();
        o.setLaunchBounds(r);
        Bundle b = o.toBundle();
        if (b == null) b = new Bundle();
        if (form == BOUNDS) return b;
        b.putInt("android.activity.windowingMode", form == HUAWEI ? 102 : form == ZOOM ? 100 : 5);
        return b;
    }

    /** Abre la app en ese hueco de la pantalla, o la acomoda ahí si ya estaba abierta. Devuelve null o el error. */
    static String open(Context c, String pkg, Rect r, int form) {
        try {
            PackageManager pm = c.getPackageManager();
            Intent i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) return "no instalada";
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            c.startActivity(i, options(form, r));
            // Si ya estaba abierta (quizá a pantalla completa), startActivity no la pasa a ventana: se hace con su número
            return known(c, pkg) ? place(c, pkg, r, form) : null;
        } catch (Throwable e) { return String.valueOf(e); }
    }
}
