package com.stradaos.launcher;

import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

/**
 * Barras del sistema en Android 11+ (2.21.1). Solo se llama cuando SDK_INT >= 30: en estas versiones la barra de
 * navegación (y la barra de tareas de las pantallas grandes en Android 12L+) se oculta con WindowInsetsController;
 * las banderas viejas de setSystemUiVisibility ya no alcanzan para la barra de tareas.
 */
class Bars {
    /**
     * Versión Play, Android 15+ (targetSdk 35+ obliga el borde a borde): el contenido de la ventana deja el espacio de
     * las barras del sistema que estén a la vista y del recorte de la cámara. Con las barras ocultas el espacio es 0.
     */
    static void edgeToEdge(android.app.Activity a) {
        final android.view.View content = a.findViewById(android.R.id.content);
        if (content == null) return;
        content.setOnApplyWindowInsetsListener(new android.view.View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(android.view.View v, WindowInsets in) {
                android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return in;
            }
        });
        content.requestApplyInsets();
    }

    static void navigation(Window w, boolean hide) {
        WindowInsetsController c = w.getInsetsController();
        if (c == null) return;
        if (hide) {
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.hide(WindowInsets.Type.navigationBars());
        } else {
            c.show(WindowInsets.Type.navigationBars());
        }
    }
}
