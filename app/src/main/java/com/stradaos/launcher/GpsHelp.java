package com.stradaos.launcher;

import android.location.Location;
import android.os.SystemClock;

/**
 * 2.63 (#195 y varios en redes: «el mapa y el velocímetro no leen el GPS de mi pantalla, pero Google Maps sí»).
 *
 * {@link #fill}: hay GPS de pantalla que mandan la posición sin la velocidad (o siempre en 0) y sin el rumbo. Google Maps los saca
 * de lo que se movió el carro; StradaOS mostraba 0 km/h y la flecha quieta. Aquí se calculan igual, SOLO cuando el GPS no los da:
 * una lectura que ya trae velocidad pasa tal cual.
 */
final class GpsHelp {
    private GpsHelp() { }

    private static Location last;
    private static long lastAt, realAt;
    private static float speed, bearing = Float.NaN;
    private static int zeros;
    /** Para el diagnóstico: de dónde sale la velocidad. */
    static String source = "todavía no hay";
    static int filled;

    static void reset() { last = null; zeros = 0; speed = 0; bearing = Float.NaN; realAt = 0; }

    static Location fill(Location l) {
        long now = SystemClock.elapsedRealtime();
        boolean says = l.hasSpeed(), moving = says && l.getSpeed() > 0;
        if (moving) { realAt = now; zeros = 0; }
        float dt = last == null ? 0 : (now - lastAt) / 1000f;
        if (last == null || dt > 12) { keep(l, now); speed = 0; if (says) source = "la del GPS"; return l; }
        if (dt < 0.7f) { if (filled > 0 && !moving && realAt == 0) put(l); return l; }
        float d = last.distanceTo(l), v = d / dt;
        boolean good = (!l.hasAccuracy() || l.getAccuracy() <= 40) && v < 75;
        if (good) {
            if (d < 2 || v < 1) v = 0;
            speed = speed <= 0 || v == 0 && speed < 2 ? v : speed * 0.45f + v * 0.55f;
            if (speed >= 2.5f && d >= 3) bearing = (last.bearingTo(l) + 360) % 360;
        }
        keep(l, now);
        if (moving) { source = "la del GPS"; return l; }
        if (says) {
            // dice 0: se le cree, salvo que el carro lleve varias lecturas avanzando y este GPS nunca haya dado una velocidad
            if (speed >= 4) zeros++; else if (speed == 0) zeros = 0;
            if (realAt != 0 || zeros < 4) { source = "la del GPS"; return l; }
        }
        put(l);
        return l;
    }

    private static void keep(Location l, long now) { last = new Location(l); lastAt = now; }

    private static void put(Location l) {
        filled++;
        source = "calculada (el GPS de la pantalla no la da)";
        l.setSpeed(speed);
        if (!l.hasBearing() && !Float.isNaN(bearing)) l.setBearing(bearing);
    }
}
