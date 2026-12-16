package app.trashvsgarbage.extension.dungeonsquad;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;
import android.webkit.MimeTypeMap;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

public final class DungeonDocumentsProvider extends DocumentsProvider {
    private static final String MODS = "mods";
    private static final String GAME = "game";
    private static final String[] ROOT_COLUMNS = {
        Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE,
        Root.COLUMN_SUMMARY, Root.COLUMN_FLAGS, Root.COLUMN_MIME_TYPES
    };
    private static final String[] DOC_COLUMNS = {
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS, Document.COLUMN_SIZE,
        Document.COLUMN_LAST_MODIFIED
    };
    @Override public boolean onCreate() { return true; }

    private File root(String id) throws FileNotFoundException {
        File base;
        if (MODS.equals(id)) {
            try {
                base = new File(getContext().getFilesDir().getCanonicalFile(), "tvg-dungeon-squad");
                if (!base.getCanonicalFile().equals(base)) throw missing(id);
                if (!base.isDirectory() && !base.mkdirs() && !base.isDirectory()) throw missing(id);
                for (String name : new String[]{"Localization", "Fonts", "Backups"}) {
                    File dir = new File(base, name);
                    if (!dir.getCanonicalFile().equals(dir)) throw missing(name);
                    if (!dir.isDirectory() && !dir.mkdir() && !dir.isDirectory()) throw missing(name);
                }
            } catch (IOException e) { throw missing(id); }
        } else if (GAME.equals(id)) {
            base = getContext().getExternalFilesDir(null);
            if (base == null || !base.isDirectory()) throw missing(id);
        } else throw missing(id);
        try {
            File canonical = base.getCanonicalFile();
            if (MODS.equals(id) && !canonical.equals(
                    new File(getContext().getFilesDir().getCanonicalFile(), "tvg-dungeon-squad")))
                throw missing(id);
            return canonical;
        } catch (IOException e) { throw missing(id); }
    }

    private static FileNotFoundException missing(String id) {
        return new FileNotFoundException("Invalid or unavailable document: " + id);
    }
    private static String rootId(String id) {
        int slash = id.indexOf('/');
        return slash < 0 ? id : id.substring(0, slash);
    }
    private static boolean validName(String name) {
        return name != null && !name.isEmpty() && !name.equals(".") && !name.equals("..")
            && name.indexOf('/') < 0 && name.indexOf('\\') < 0 && name.indexOf('\0') < 0;
    }
    private File resolve(String id) throws FileNotFoundException {
        String rid = rootId(id);
        File base = root(rid);
        File f = base;
        if (!id.equals(rid)) {
            for (String name : id.substring(rid.length()+1).split("/", -1)) {
                if (!validName(name)) throw missing(id);
                f = new File(f, name);
                try {
                    if (!f.getCanonicalFile().equals(f)) throw missing(id);
                } catch (IOException e) { throw missing(id); }
            }
        }
        if (!f.exists() || (!f.isDirectory() && !f.isFile())) throw missing(id);
        return f;
    }
    private static boolean writable(String id) {
        return id.startsWith(MODS + "/");
    }
    private static String mime(File f) {
        if (f.isDirectory()) return Document.MIME_TYPE_DIR;
        String name = f.getName();
        int i = name.lastIndexOf('.');
        String type = i < 0 ? null : MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(name.substring(i + 1).toLowerCase(Locale.ROOT));
        return type == null ? "application/octet-stream" : type;
    }
    private void addRoot(MatrixCursor cursor, String id, String title, String summary) {
        try { root(id); } catch (FileNotFoundException e) { return; }
        MatrixCursor.RowBuilder row = cursor.newRow();
        row.add(Root.COLUMN_ROOT_ID, id);
        row.add(Root.COLUMN_DOCUMENT_ID, id);
        row.add(Root.COLUMN_TITLE, title);
        row.add(Root.COLUMN_SUMMARY, summary);
        row.add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY | Root.FLAG_SUPPORTS_IS_CHILD);
        row.add(Root.COLUMN_MIME_TYPES, "*/*");
    }
    @Override public Cursor queryRoots(String[] projection) {
        MatrixCursor c = new MatrixCursor(projection == null ? ROOT_COLUMNS : projection);
        addRoot(c, MODS, "Dungeon Squad — Mods", "Localization, Fonts, Backups");
        addRoot(c, GAME, "Dungeon Squad — Game files", "Read-only");
        return c;
    }
    private void addDocument(MatrixCursor c, String id, File f) {
        int flags = 0;
        if (writable(id)) {
            if (f.isDirectory()) flags |= Document.FLAG_DIR_SUPPORTS_CREATE;
            else flags |= Document.FLAG_SUPPORTS_WRITE | Document.FLAG_SUPPORTS_DELETE;
        }
        MatrixCursor.RowBuilder row = c.newRow();
        row.add(Document.COLUMN_DOCUMENT_ID, id);
        row.add(Document.COLUMN_DISPLAY_NAME, id.equals(MODS) ? "Mods" :
            id.equals(GAME) ? "Game files" : f.getName());
        row.add(Document.COLUMN_MIME_TYPE, mime(f));
        row.add(Document.COLUMN_FLAGS, flags);
        row.add(Document.COLUMN_SIZE, f.isDirectory() ? null : f.length());
        row.add(Document.COLUMN_LAST_MODIFIED, f.lastModified());
    }
    @Override public Cursor queryDocument(String id, String[] projection) throws FileNotFoundException {
        MatrixCursor c = new MatrixCursor(projection == null ? DOC_COLUMNS : projection);
        addDocument(c, id, resolve(id));
        return c;
    }
    @Override public Cursor queryChildDocuments(String id, String[] projection, String sortOrder)
            throws FileNotFoundException {
        File dir = resolve(id);
        if (!dir.isDirectory()) throw missing(id);
        File[] children = dir.listFiles();
        if (children == null) throw missing(id);
        Arrays.sort(children, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        MatrixCursor c = new MatrixCursor(projection == null ? DOC_COLUMNS : projection);
        for (File child : children) {
            if (!validName(child.getName())) continue;
            String childId = id + "/" + child.getName();
            File resolved;
            try { resolved = resolve(childId); } catch (FileNotFoundException e) { continue; }
            addDocument(c, childId, resolved);
        }
        return c;
    }
    @Override public boolean isChildDocument(String parent, String child) {
        try {
            File p = resolve(parent), c = resolve(child);
            return rootId(parent).equals(rootId(child)) && p.isDirectory()
                && c.getPath().startsWith(p.getPath() + File.separator);
        } catch (FileNotFoundException e) { return false; }
    }
    @Override public ParcelFileDescriptor openDocument(String id, String mode, CancellationSignal cancel)
            throws FileNotFoundException {
        if (cancel != null) cancel.throwIfCanceled();
        File file = resolve(id);
        if (!file.isFile() || (!writable(id) && !"r".equals(mode))) throw missing(id);
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode));
    }
    @Override public String createDocument(String parent, String mime, String name)
            throws FileNotFoundException {
        File dir = resolve(parent);
        if (!writable(parent) || !dir.isDirectory() || !validName(name)) throw missing(parent);
        File target = new File(dir, name);
        try {
            if (!target.getCanonicalFile().equals(target)) throw missing(name);
            boolean created = Document.MIME_TYPE_DIR.equals(mime) ? target.mkdir() : target.createNewFile();
            if (!created) throw missing(name);
        } catch (IOException e) { throw missing(name); }
        notifyChildren(parent);
        return parent + "/" + name;
    }
    @Override public void deleteDocument(String id) throws FileNotFoundException {
        File file = resolve(id);
        if (!writable(id) || !file.isFile() || !file.delete()) throw missing(id);
        notifyChildren(id.substring(0, id.lastIndexOf('/')));
    }
    private void notifyChildren(String parent) {
        String authority = getContext().getPackageName() + ".tvg.dungeon.documents";
        getContext().getContentResolver().notifyChange(
            DocumentsContract.buildChildDocumentsUri(authority, parent), null);
    }
}
