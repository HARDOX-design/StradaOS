package com.stradaos.launcher;

/**
 * Versión de GitHub (también F-Droid): se actualiza sola desde GitHub, tiene Ko-fi/Sponsors y desbloquea los temas
 * de pago con el código de la donación. La de Google Play usa src/play/java/…/Canal.java (se compila con -Pplay).
 * PLAY es una constante: el compilador quita el código del otro canal.
 */
final class Canal {
    private Canal() { }

    static final boolean PLAY = false;
}
