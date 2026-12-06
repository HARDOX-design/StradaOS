package com.stradaos.launcher;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Almacenamiento de la versión de Google Play en Android 11+ (bloque P3).
 *
 * Con targetSdk 36, Android 11+ no deja leer por su ruta los archivos que no son de StradaOS (un .map, una copia
 * .json) y Play no permite los permisos de fotos y videos (READ_MEDIA_IMAGES / READ_MEDIA_VIDEO) a un launcher.
 * Entonces, en esa versión:
 * - los mapas, las copias y los videos de otra carpeta o de una USB se eligen con el selector de Android (SAF) y
 *   StradaOS guarda el permiso de esa carpeta o ese archivo (takePersistableUriPermission);
 * - las fotos (foto del vehículo, fondo de Mirage, íconos) salen del selector de fotos de Android;
 * - StradaOS/ y StradaDiag/ van dentro de Download/ (Android 11+ deja crear archivos ahí sin permisos);
 * - los mapas que descarga van a la carpeta propia de StradaOS (Android/data/…), que se lee sin permisos.
 *
 * Solo se usa con {@link Canal#PLAY}: los llamados van detrás de «Canal.PLAY &&», que el compilador quita de la
 * versión de GitHub (esa sigue leyendo la memoria y las USB como siempre, desde Android 4.1).
 */
final class Store {
    private Store() { }

    static Context app;

    static void init(Context c) { if (app == null && c != null) app = c.getApplicationContext(); }

    /** ¿Los archivos de afuera se eligen con el selector de Android? Versión Play en Android 11+. */
    static boolean saf() { return Canal.PLAY && Build.VERSION.SDK_INT >= 30; }

    /**
     * Dónde van las carpetas StradaOS/ (copias) y StradaDiag/ (diagnóstico): la raíz de la memoria; en la versión Play
     * con Android 11+, Download/ (es la única carpeta a la vista donde una app puede crear archivos sin permisos).
     */
    static File root() {
        if (saf()) return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        return Environment.getExternalStorageDirectory();
    }

    // ───────────────────────── archivos sueltos (el .map) ─────────────────────────

    static boolean isContent(String s) { return s != null && s.startsWith("content:"); }

    /** Abre un archivo por su ruta, por su «content://…» (selector de Android) o por una ruta de carpeta elegida (DocFile). */
    static FileInputStream in(File f) throws IOException {
        if (f instanceof DocFile) return open(((DocFile) f).uri());
        return new FileInputStream(f);
    }

    static FileInputStream open(Uri u) throws IOException {
        ParcelFileDescriptor pfd = ctx().getContentResolver().openFileDescriptor(u, "r");
        if (pfd == null) throw new IOException("sin permiso para leer el archivo");
        return new ParcelFileDescriptor.AutoCloseInputStream(pfd);
    }

    /** Nombre que muestra el selector (p. ej. «colombia.map»); si no se puede leer, el final de la dirección. */
    static String name(Uri u) {
        Cursor c = null;
        try {
            c = ctx().getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        } catch (Throwable ignored) {
        } finally { if (c != null) try { c.close(); } catch (Throwable ignored) { } }
        String s = u.getLastPathSegment();
        if (s == null) return "?";
        int k = s.lastIndexOf('/');
        return k >= 0 ? s.substring(k + 1) : s;
    }

    /** Guarda el permiso para seguir leyendo ese archivo o esa carpeta después de reiniciar. */
    static boolean keep(Uri u) {
        try {
            ctx().getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            return true;
        } catch (Throwable e) {
            Guard.log("Permiso de archivo (SAF): " + e);
            return false;
        }
    }

    /** Suelta el permiso guardado (al dejar de usar un mapa o quitar una carpeta de videos). */
    static void release(Uri u) {
        try { ctx().getContentResolver().releasePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (Throwable ignored) { }
    }

    // ───────────────────────── carpetas elegidas (videos) ─────────────────────────

    private static boolean isTree(Uri u) {
        List<String> seg = u.getPathSegments();
        return seg != null && seg.size() >= 2 && "tree".equals(seg.get(0));
    }

    /** Las carpetas que el usuario eligió con el selector de Android (con permiso guardado), como DocFile. */
    static List<DocFile> trees() {
        ArrayList<DocFile> out = new ArrayList<DocFile>();
        try {
            for (UriPermission p : ctx().getContentResolver().getPersistedUriPermissions()) {
                Uri u = p.getUri();
                if (!p.isReadPermission() || !isTree(u)) continue;
                DocFile r = DocFile.root(u);
                if (r != null) out.add(r);
            }
        } catch (Throwable e) { Guard.log("Carpetas elegidas (SAF): " + e); }
        return out;
    }

    /**
     * ¿La carpeta elegida es de una USB o una tarjeta? En el proveedor de almacenamiento de Android el id empieza por
     * el volumen: «primary:Movies» es la memoria interna y «1A2B-3C4D:Videos» una USB o tarjeta. Otros proveedores
     * (nube, apps) cuentan como carpeta normal.
     */
    static boolean isRemovable(File f) {
        if (!(f instanceof DocFile)) return false;
        Uri t = ((DocFile) f).tree;
        if (t == null || !"com.android.externalstorage.documents".equals(t.getAuthority())) return false;
        String id = ((DocFile) f).docId;
        return id != null && id.indexOf(':') > 0 && !id.startsWith("primary:") && !id.startsWith("home:");
    }

    /** ¿Hay alguna carpeta elegida? (sin preguntarle nada al proveedor: sirve en el hilo de la pantalla) */
    static boolean hasTrees() {
        try {
            for (UriPermission p : ctx().getContentResolver().getPersistedUriPermissions())
                if (p.isReadPermission() && isTree(p.getUri())) return true;
        } catch (Throwable ignored) { }
        return false;
    }

    /** El permiso de la carpeta (tree) a la que pertenece esa ruta de DocFile, o null. */
    static Uri treeOf(String path) {
        String key = DocFile.keyOf(path);
        if (key == null) return null;
        try {
            for (UriPermission p : ctx().getContentResolver().getPersistedUriPermissions())
                if (isTree(p.getUri()) && key.equals(DocFile.key(p.getUri()))) return p.getUri();
        } catch (Throwable ignored) { }
        return null;
    }

    /**
     * La ruta como archivo: si es de una carpeta elegida con el selector («/saf/…»), el DocFile que corresponde (si
     * ya no está, p. ej. se quitó la USB, un File que no existe); si no, un File normal.
     */
    static File file(String path) {
        if (path == null) path = "";
        if (DocFile.isDoc(path)) {
            DocFile d = DocFile.resolve(path);
            if (d != null) return d;
        }
        return new File(path);
    }

    /** Para mostrar: «/saf/1a2b3c/Películas/Viaje» → «USB › Películas › Viaje» (con el nombre de la carpeta elegida). */
    static String pretty(String path) {
        if (!DocFile.isDoc(path)) return path;
        String key = DocFile.keyOf(path);
        String rest = path.length() > DocFile.PREFIX.length() + key.length() ? path.substring(DocFile.PREFIX.length() + key.length() + 1) : "";
        String head = "?";
        Uri t = treeOf(path);
        if (t != null) { DocFile r = DocFile.root(t); if (r != null) head = r.getName(); }
        return rest.length() == 0 ? head : head + " › " + rest.replace("/", " › ");
    }

    // ───────────────────────── selectores ─────────────────────────

    /** Elegir un archivo (el .map, una copia .json) desde la memoria, una USB o la nube. */
    static Intent openDocument(String mime) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(mime);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        start(i, "Download");   // los mapas y las copias casi siempre están en Download
        return i;
    }

    /** Dónde abre el selector la primera vez (Android 8+; después recuerda la última carpeta). */
    private static void start(Intent i, String folder) {
        if (Build.VERSION.SDK_INT >= 26)
            i.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                    Uri.parse("content://com.android.externalstorage.documents/document/primary%3A" + folder));
    }

    /** Elegir una carpeta (la de los videos). */
    static Intent openTree() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        start(i, "Movies");
        return i;
    }

    /**
     * Elegir una foto: el selector de fotos de Android (Android 13+, o 11-12 con Google Play actualizado) y, si no
     * está, el selector de archivos con imágenes. Ninguno pide permisos.
     */
    static Intent pickImage(Context c) {
        Intent i = new Intent("android.provider.action.PICK_IMAGES");
        i.setType("image/*");
        try { if (c.getPackageManager().resolveActivity(i, 0) != null) return i; } catch (Throwable ignored) { }
        return openDocument("image/*");
    }

    private static Context ctx() {
        if (app == null) throw new IllegalStateException("Store sin iniciar");
        return app;
    }

    static ContentResolver cr() { return ctx().getContentResolver(); }

    /** Columnas que se piden de cada documento. */
    static final String[] COLS = {
        DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED
    };
}
