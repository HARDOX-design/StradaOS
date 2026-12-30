package com.stradaos.launcher;

import android.app.Activity;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.play.core.review.ReviewInfo;
import com.google.android.play.core.review.ReviewManager;
import com.google.android.play.core.review.ReviewManagerFactory;

/**
 * 2.62: la ventana de calificación de Google Play (In-App Review). Google decide si la muestra (tiene un tope por persona) y no
 * dice si calificaron. Si la pantalla no tiene Play Store o no hay internet, no pasa nada.
 */
final class Stars {
    private Stars() { }

    static void ask(final Activity a) {
        try {
            final ReviewManager m = ReviewManagerFactory.create(a);
            m.requestReviewFlow().addOnCompleteListener(new OnCompleteListener<ReviewInfo>() {
                @Override public void onComplete(Task<ReviewInfo> t) {
                    try {
                        if (t.isSuccessful() && !a.isFinishing() && a.hasWindowFocus()) m.launchReviewFlow(a, t.getResult());
                        else Guard.log("calificación: Google no respondió");
                    } catch (Throwable e) { Guard.log("calificación: " + e); }
                }
            });
        } catch (Throwable e) { Guard.log("calificación: " + e); }
    }
}
