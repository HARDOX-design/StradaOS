package com.stradaos.launcher;

/**
 * Versión de Google Play (se compila con -Pplay): las actualizaciones llegan por Play, sin Ko-fi/Sponsors ni códigos
 * de desbloqueo (Play no deja dirigir a otros pagos), y los temas de pago se compran con el cobro de Google.
 * La de GitHub usa src/github/java/…/Canal.java. PLAY es una constante: el compilador quita el código del otro canal.
 */
final class Canal {
    private Canal() { }

    static final boolean PLAY = true;
}
