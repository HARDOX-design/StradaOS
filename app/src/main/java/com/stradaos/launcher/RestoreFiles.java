package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Set;

/** Preparar todos los archivos antes de sustituir los originales. Mantener los anteriores hasta confirmar las preferencias. */
final class RestoreFiles {
    private RestoreFiles() { }

    static boolean save(Context c, byte[] photo, Map<String, byte[]> icons,
            SharedPreferences prefs, SharedPreferences.Editor edit, Map<String, ?> before) throws IOException {
        synchronized (AppIcons.class) {
            File dir = c.getFilesDir();
            File work = new File(dir, ".restore-" + System.nanoTime());
            if (!work.mkdir()) throw new IOException("No se pudo preparar la copia");
            File currentPhoto = new File(dir, CarPhoto.FILE), currentIcons = AppIcons.dir(c);
            File nextPhoto = new File(work, "photo"), nextIcons = new File(work, "icons");
            File prevPhoto = new File(work, "old-photo"), prevIcons = new File(work, "old-icons");
            boolean photoMoved = false, iconsMoved = false, saving = false, done = false;
            try {
                if (photo != null) {
                    if (currentPhoto.exists() && !currentPhoto.isFile()) throw new IOException("Foto inválida");
                    write(nextPhoto, photo);
                }
                if (icons != null) {
                    if (!nextIcons.mkdir() || currentIcons.exists() && !currentIcons.isDirectory()) throw new IOException("Carpeta de íconos inválida");
                    for (Map.Entry<String, byte[]> item : icons.entrySet()) {
                        String name = item.getKey();
                        if (!name.endsWith(".png") || name.startsWith(".") || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0)
                            throw new IOException("Nombre de ícono inválido");
                        write(new File(nextIcons, name), item.getValue());
                    }
                }
                if (photo != null) {
                    if (currentPhoto.exists()) move(currentPhoto, prevPhoto);
                    move(nextPhoto, currentPhoto);
                    photoMoved = true;
                }
                if (icons != null) {
                    if (currentIcons.exists()) move(currentIcons, prevIcons);
                    move(nextIcons, currentIcons);
                    iconsMoved = true;
                }
                saving = true;
                done = edit.commit();
                return done;
            } finally {
                if (done) {
                    remove(prevPhoto);
                    remove(prevIcons);
                } else {
                    // Si el soporte falla también al deshacer, conservar el original en la carpeta de trabajo.
                    rollback(currentIcons, prevIcons, nextIcons, iconsMoved);
                    rollback(currentPhoto, prevPhoto, nextPhoto, photoMoved);
                    if (saving) restorePreferences(prefs, before);
                }
                remove(nextPhoto);
                remove(nextIcons);
                work.delete();
                if (icons != null) AppIcons.reload();
            }
        }
    }

    private static void rollback(File current, File previous, File next, boolean installed) {
        if (installed && !current.renameTo(next)) { Guard.log("No se pudo retirar " + current); return; }
        if (previous.exists() && !previous.renameTo(current)) Guard.log("Copia anterior en " + previous);
    }

    private static void write(File target, byte[] data) throws IOException {
        if (data.length == 0) throw new IOException("Imagen vacía");
        FileOutputStream out = new FileOutputStream(target);
        try { out.write(data); out.getFD().sync(); } finally { out.close(); }
        if (target.length() != data.length) throw new IOException("Imagen incompleta");
    }

    private static void move(File from, File to) throws IOException {
        if (!from.renameTo(to)) throw new IOException("No se pudo guardar " + to);
    }

    private static void remove(File f) {
        File[] children = f.isDirectory() ? f.listFiles() : null;
        if (children != null) for (File child : children) child.delete();
        f.delete();
    }

    // commit() puede haber cambiado la memoria aun si falló la escritura.
    @SuppressWarnings("unchecked")
    private static void restorePreferences(SharedPreferences prefs, Map<String, ?> before) {
        SharedPreferences.Editor back = prefs.edit();
        for (String k : prefs.getAll().keySet()) if (!Backup.skip(k) && !before.containsKey(k)) back.remove(k);
        for (Map.Entry<String, ?> item : before.entrySet()) {
            String k = item.getKey();
            if (Backup.skip(k)) continue;
            Object v = item.getValue();
            if (v instanceof String) back.putString(k, (String) v);
            else if (v instanceof Integer) back.putInt(k, (Integer) v);
            else if (v instanceof Long) back.putLong(k, (Long) v);
            else if (v instanceof Float) back.putFloat(k, (Float) v);
            else if (v instanceof Boolean) back.putBoolean(k, (Boolean) v);
            else if (v instanceof Set) back.putStringSet(k, (Set<String>) v);
        }
        if (!back.commit()) Guard.log("No se pudo guardar el estado anterior");
    }
}
