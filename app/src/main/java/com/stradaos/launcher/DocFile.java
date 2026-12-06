package com.stradaos.launcher;

import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * Un archivo o una carpeta dentro de una carpeta elegida con el selector de Android (versión Play, Android 11+).
 *
 * Se hace pasar por un {@link File} para que la tarjeta de video y «Elegir video» (que trabajan con File: nombre,
 * tamaño, fecha, carpetas) sigan iguales. Su ruta es inventada pero ordenada como una de verdad:
 * «/saf/&lt;clave de la carpeta elegida&gt;/Películas/Viaje/video.mp4», así se puede guardar en los ajustes
 * (video_dir, video_last) y volver a encontrar con {@link #resolve}. Para leerlo se abre con {@link Store#in}
 * (nunca por la ruta). Solo lectura.
 */
final class DocFile extends File {
    static final String PREFIX = "/saf/";

    final Uri tree;
    final String docId;
    private final String name;
    private final boolean dir;
    private final long size, mod;
    private final String path;

    private DocFile(String path, Uri tree, String docId, String name, boolean dir, long size, long mod) {
        super(path);
        this.path = path;
        this.tree = tree;
        this.docId = docId;
        this.name = name;
        this.dir = dir;
        this.size = size;
        this.mod = mod;
    }

    /** Lo ya visto: ruta → documento (para no volver a preguntarle al proveedor por cada carpeta). */
    private static final HashMap<String, DocFile> SEEN = new HashMap<String, DocFile>();

    static boolean isDoc(String p) { return p != null && p.startsWith(PREFIX); }

    /** Clave corta y fija de una carpeta elegida (va en la ruta). */
    static String key(Uri tree) { return Integer.toHexString(tree.toString().hashCode()); }

    static String keyOf(String path) {
        if (!isDoc(path)) return null;
        int e = path.indexOf('/', PREFIX.length());
        return e < 0 ? path.substring(PREFIX.length()) : path.substring(PREFIX.length(), e);
    }

    /** La carpeta elegida misma (su nombre es el que muestra el selector: «Películas», «USB», …). */
    static DocFile root(Uri tree) {
        String path = PREFIX + key(tree);
        synchronized (SEEN) { DocFile d = SEEN.get(path); if (d != null) return d; }
        try {
            String id = DocumentsContract.getTreeDocumentId(tree);
            Uri u = DocumentsContract.buildDocumentUriUsingTree(tree, id);
            String nm = null;
            Cursor c = Store.cr().query(u, Store.COLS, null, null, null);
            try { if (c != null && c.moveToFirst()) nm = c.getString(1); } finally { if (c != null) c.close(); }
            if (nm == null) {
                nm = id;
                int k = nm.lastIndexOf(':');
                if (k >= 0 && k < nm.length() - 1) nm = nm.substring(k + 1);
            }
            DocFile d = new DocFile(path, tree, id, nm, true, 0, 0);
            synchronized (SEEN) { SEEN.put(path, d); }
            return d;
        } catch (Throwable e) {
            // la USB de esa carpeta no está puesta, o el permiso ya no sirve
            return null;
        }
    }

    /** Vuelve a encontrar el documento de una ruta «/saf/…» (bajando carpeta por carpeta desde la elegida). */
    static DocFile resolve(String path) {
        synchronized (SEEN) { DocFile d = SEEN.get(path); if (d != null) return d; }
        Uri t = Store.treeOf(path);
        if (t == null) return null;
        DocFile cur = root(t);
        if (cur == null) return null;
        String rest = path.length() > cur.path.length() ? path.substring(cur.path.length() + 1) : "";
        if (rest.length() == 0) return cur;
        for (String part : rest.split("/")) {
            DocFile next = null;
            DocFile[] kids = cur.children();
            if (kids == null) return null;
            for (DocFile k : kids) if (k.name.equals(part)) { next = k; break; }
            if (next == null) for (DocFile k : kids) if (k.name.equalsIgnoreCase(part)) { next = k; break; }
            if (next == null) return null;
            cur = next;
        }
        return cur;
    }

    Uri uri() { return DocumentsContract.buildDocumentUriUsingTree(tree, docId); }

    /** Lo que hay adentro (pregunta al proveedor cada vez: así se ven los videos nuevos). */
    private DocFile[] children() {
        if (!dir) return null;
        Cursor c = null;
        try {
            c = Store.cr().query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId), Store.COLS, null, null, null);
            if (c == null) return null;
            ArrayList<DocFile> out = new ArrayList<DocFile>();
            while (c.moveToNext()) {
                String id = c.getString(0), nm = c.getString(1), mime = c.getString(2);
                if (id == null || nm == null || nm.length() == 0 || nm.indexOf('/') >= 0) continue;
                boolean d = DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
                long sz = c.isNull(3) ? 0 : c.getLong(3), md = c.isNull(4) ? 0 : c.getLong(4);
                out.add(new DocFile(path + "/" + nm, tree, id, nm, d, sz, md));
            }
            synchronized (SEEN) {
                if (SEEN.size() > 4000) SEEN.clear();
                for (DocFile f : out) SEEN.put(f.path, f);
            }
            return out.toArray(new DocFile[0]);
        } catch (Throwable e) {
            return null;
        } finally { if (c != null) try { c.close(); } catch (Throwable ignored) { } }
    }

    // ── lo que usan la tarjeta de video y «Elegir video» ──

    @Override public String getName() { return name; }
    @Override public String getPath() { return path; }
    @Override public String getAbsolutePath() { return path; }
    @Override public String getCanonicalPath() { return path; }
    @Override public File getAbsoluteFile() { return this; }
    @Override public File getCanonicalFile() { return this; }
    @Override public boolean isDirectory() { return dir; }
    @Override public boolean isFile() { return !dir; }
    @Override public boolean exists() { return true; }
    @Override public boolean canRead() { return true; }
    @Override public boolean canWrite() { return false; }
    @Override public boolean isHidden() { return name.startsWith("."); }
    @Override public long length() { return dir ? 0 : size; }
    @Override public long lastModified() { return mod; }
    @Override public boolean delete() { return false; }
    @Override public boolean mkdir() { return false; }
    @Override public boolean mkdirs() { return false; }

    @Override public String getParent() {
        int k = path.lastIndexOf('/');
        return k > PREFIX.length() ? path.substring(0, k) : null;
    }

    @Override public File getParentFile() {
        String p = getParent();
        return p == null ? null : Store.file(p);
    }

    @Override public File[] listFiles() { return children(); }

    @Override public String[] list() {
        DocFile[] k = children();
        if (k == null) return null;
        String[] n = new String[k.length];
        for (int i = 0; i < k.length; i++) n[i] = k[i].name;
        return n;
    }

    @Override public boolean equals(Object o) { return o instanceof File && path.equals(((File) o).getPath()); }
    @Override public int hashCode() { return path.hashCode() ^ 1234321; }
    @Override public String toString() { return path; }
}
