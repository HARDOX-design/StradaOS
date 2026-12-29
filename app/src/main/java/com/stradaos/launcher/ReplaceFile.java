package com.stradaos.launcher;

import java.io.File;

/**
 * Pone un archivo ya completo en el lugar de otro. Lo normal es que renameTo reemplace al anterior de una vez, pero en algunas
 * memorias USB falla si ya existe: entonces se aparta el anterior, se intenta otra vez y, si tampoco se puede, vuelve a su lugar.
 */
final class ReplaceFile {
    private ReplaceFile() { }

    /** true = «next» quedó en «dest». false = «dest» sigue como estaba y «next» también. */
    static boolean replace(File next, File dest) {
        File old = new File(dest.getPath() + ".old");
        // se fue la luz justo a mitad de un reemplazo: lo apartado es lo único que hay
        if (!dest.exists() && old.exists()) old.renameTo(dest);
        if (next.renameTo(dest)) { old.delete(); return true; }
        if (!dest.exists() || old.exists() && !old.delete() || !dest.renameTo(old)) return false;
        if (next.renameTo(dest)) { old.delete(); return true; }
        if (!old.renameTo(dest)) Guard.log("No se pudo devolver " + dest + ": quedó en " + old);
        return false;
    }
}
