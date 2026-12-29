package com.stradaos.launcher;

import java.io.File;

/**
 * Pone un archivo ya completo en el lugar de otro. Lo normal es que renameTo reemplace al anterior de una vez, pero en algunas
 * memorias USB falla si ya existe: entonces se aparta el anterior, se intenta otra vez y, si tampoco se puede, vuelve a su lugar.
 */
final class ReplaceFile {
    private ReplaceFile() { }

    /** Cómo se llama el anterior mientras está apartado: un nombre que nadie le pondría a mano a un archivo suyo. */
    static final String ASIDE = ".anterior.tmp";

    private static File aside(File dest) { return new File(dest.getPath() + ASIDE); }

    /**
     * true = «next» quedó en «dest». false = no se pudo y «next» sigue donde estaba; «dest» también, salvo que la memoria no haya
     * dejado devolverlo: entonces queda apartado y {@link #recover} lo devuelve después.
     */
    static synchronized boolean replace(File next, File dest) {
        File old = aside(dest);
        recover(dest);
        if (next.renameTo(dest)) { old.delete(); return true; }
        if (!dest.exists() || old.exists() && !old.delete() || !dest.renameTo(old)) return false;
        if (next.renameTo(dest)) { old.delete(); return true; }
        if (!old.renameTo(dest)) Guard.log("No se pudo devolver " + dest + ": quedó en " + old);
        return false;
    }

    /** Si se fue la luz a mitad de un reemplazo, el anterior quedó apartado y es lo único que hay: se devuelve a su lugar. */
    static synchronized void recover(File dest) {
        File old = aside(dest);
        if (!dest.exists() && old.exists()) old.renameTo(dest);
    }

    /** Lo mismo con todos los de una carpeta que empiecen y terminen así. */
    static void recover(File dir, String prefix, String ext) {
        String[] names = dir.list();
        if (names != null) for (String n : names)
            if (n.startsWith(prefix) && n.endsWith(ext + ASIDE)) recover(new File(dir, n.substring(0, n.length() - ASIDE.length())));
    }
}
