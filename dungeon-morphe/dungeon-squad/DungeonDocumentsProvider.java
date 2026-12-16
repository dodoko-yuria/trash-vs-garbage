package app.trashvsgarbage.extension.dungeonsquad;

import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;
import android.webkit.MimeTypeMap;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;

public final class DungeonDocumentsProvider extends DocumentsProvider {
    // New document IDs deliberately do not reuse any earlier URI grants.
    private static final String TOP = "storage-v2";
    private static final String[] AREAS = {"android_data","android_obb","data","user_de_data"};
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

    private static FileNotFoundException missing(String id) {
        return new FileNotFoundException("Invalid or unavailable document: " + id);
    }
    private static boolean validName(String name) {
        return name != null && !name.isEmpty() && !name.equals(".") && !name.equals("..")
            && name.indexOf('/') < 0 && name.indexOf('\\') < 0 && name.indexOf('\0') < 0;
    }
    private File root(String area) throws FileNotFoundException {
        Context c = getContext();
        File base;
        switch (area) {
            case "android_data":
                File files = c.getExternalFilesDir(null);
                base = files == null ? null : files.getParentFile();
                break;
            case "android_obb": base = c.getObbDir(); break;
            case "data": base = new File(c.getApplicationInfo().dataDir); break;
            case "user_de_data":
                base = Build.VERSION.SDK_INT >= 24
                    ? c.createDeviceProtectedStorageContext().getDataDir() : null;
                break;
            default: throw missing(area);
        }
        if (base == null || !base.getName().equals(c.getPackageName())) throw missing(area);
        try {
            // Accept the OS's volume aliases, but not a redirected package directory.
            File expected = new File(base.getParentFile().getCanonicalFile(), c.getPackageName());
            File canonical = base.getCanonicalFile();
            if (!canonical.equals(expected)) throw missing(area);
            if (!canonical.isDirectory() && !canonical.mkdirs() && !canonical.isDirectory()) throw missing(area);
            return canonical;
        } catch (IOException | SecurityException e) { throw missing(area); }
    }
    private String[] parts(String id) throws FileNotFoundException {
        if (id == null || !id.startsWith(TOP + "/")) throw missing(id);
        String[] parts = id.substring(TOP.length()+1).split("/", -1);
        for (String part : parts) if (!validName(part)) throw missing(id);
        return parts;
    }
    private File resolve(String id) throws FileNotFoundException {
        String[] parts = parts(id);
        File f = root(parts[0]);
        for (int i=1;i<parts.length;i++) {
            f = new File(f, parts[i]);
            try {
                if (!f.getCanonicalFile().equals(f)) throw missing(id);
            } catch (IOException e) { throw missing(id); }
        }
        if (!f.exists() || (!f.isDirectory() && !f.isFile())) throw missing(id);
        return f;
    }
    private boolean areaRoot(String id) throws FileNotFoundException { return parts(id).length == 1; }
    private static String parent(String id) { return id.substring(0,id.lastIndexOf('/')); }
    private static String mime(File f) {
        if (f.isDirectory()) return Document.MIME_TYPE_DIR;
        String name=f.getName(); int i=name.lastIndexOf('.');
        String type=i<0?null:MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(i+1).toLowerCase(Locale.ROOT));
        return type==null?"application/octet-stream":type;
    }
    @Override public Cursor queryRoots(String[] projection) {
        MatrixCursor c=new MatrixCursor(projection==null?ROOT_COLUMNS:projection);
        MatrixCursor.RowBuilder row=c.newRow();
        row.add(Root.COLUMN_ROOT_ID,TOP);
        row.add(Root.COLUMN_DOCUMENT_ID,TOP);
        row.add(Root.COLUMN_TITLE,"Dungeon Squad");
        row.add(Root.COLUMN_SUMMARY,"App storage");
        row.add(Root.COLUMN_FLAGS,Root.FLAG_LOCAL_ONLY | Root.FLAG_SUPPORTS_IS_CHILD);
        row.add(Root.COLUMN_MIME_TYPES,"*/*");
        return c;
    }
    private void addDocument(MatrixCursor c,String id,File f) throws FileNotFoundException {
        boolean top=TOP.equals(id);
        boolean area=!top && areaRoot(id);
        int flags=0;
        if (!top && f.canWrite()) {
            if (f.isDirectory()) flags|=Document.FLAG_DIR_SUPPORTS_CREATE;
            else flags|=Document.FLAG_SUPPORTS_WRITE;
        }
        if (!top && !area && f.getParentFile().canWrite()) {
            flags|=Document.FLAG_SUPPORTS_DELETE | Document.FLAG_SUPPORTS_RENAME;
            if (f.isFile()) flags|=Document.FLAG_SUPPORTS_MOVE;
        }
        if (!top && !area && f.isFile() && f.canRead()) flags|=Document.FLAG_SUPPORTS_COPY;
        MatrixCursor.RowBuilder row=c.newRow();
        row.add(Document.COLUMN_DOCUMENT_ID,id);
        row.add(Document.COLUMN_DISPLAY_NAME,top?"Dungeon Squad":area?parts(id)[0]:f.getName());
        row.add(Document.COLUMN_MIME_TYPE,top?Document.MIME_TYPE_DIR:mime(f));
        row.add(Document.COLUMN_FLAGS,flags);
        row.add(Document.COLUMN_SIZE,top||f.isDirectory()?null:f.length());
        row.add(Document.COLUMN_LAST_MODIFIED,top?0:f.lastModified());
    }
    @Override public Cursor queryDocument(String id,String[] projection) throws FileNotFoundException {
        MatrixCursor c=new MatrixCursor(projection==null?DOC_COLUMNS:projection);
        addDocument(c,id,TOP.equals(id)?null:resolve(id));
        return c;
    }
    @Override public Cursor queryChildDocuments(String id,String[] projection,String sortOrder) throws FileNotFoundException {
        MatrixCursor c=new MatrixCursor(projection==null?DOC_COLUMNS:projection);
        if (TOP.equals(id)) {
            for (String area:AREAS) {
                try { addDocument(c,TOP+"/"+area,root(area)); }
                catch (FileNotFoundException unavailable) { /* unavailable OS storage is not exposed */ }
            }
            return c;
        }
        File dir=resolve(id);
        if (!dir.isDirectory()) throw missing(id);
        File[] children=dir.listFiles();
        if (children==null) throw missing(id);
        Arrays.sort(children, new java.util.Comparator<File>() {
            @Override public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        for (File child:children) {
            if (!validName(child.getName())) continue;
            String childId=id+"/"+child.getName();
            File resolved;
            try { resolved=resolve(childId); }
            catch (FileNotFoundException e) { continue; }
            addDocument(c,childId,resolved);
        }
        return c;
    }
    @Override public boolean isChildDocument(String parentId,String childId) {
        try {
            if (parentId.equals(childId)) return false;
            File child=resolve(childId);
            if (TOP.equals(parentId)) return true;
            File p=resolve(parentId);
            return parts(parentId)[0].equals(parts(childId)[0]) && p.isDirectory()
                && child.getPath().startsWith(p.getPath()+File.separator);
        } catch (FileNotFoundException e) { return false; }
    }
    @Override public ParcelFileDescriptor openDocument(String id,String mode,CancellationSignal cancel)
            throws FileNotFoundException {
        if (cancel!=null) cancel.throwIfCanceled();
        File f=resolve(id);
        if (!f.isFile() || (!"r".equals(mode) && !f.canWrite())) throw missing(id);
        return ParcelFileDescriptor.open(f,ParcelFileDescriptor.parseMode(mode));
    }
    private File target(String parentId,String name) throws FileNotFoundException {
        if (!validName(name)) throw missing(name);
        File dir=resolve(parentId);
        if (!dir.isDirectory() || !dir.canWrite()) throw missing(parentId);
        File dest=new File(dir,name);
        try {
            if (!dest.getCanonicalFile().equals(dest) || dest.exists()) throw missing(name);
        } catch (IOException e) { throw missing(name); }
        return dest;
    }
    @Override public synchronized String createDocument(String parentId,String mime,String name)
            throws FileNotFoundException {
        File dest=target(parentId,name);
        try {
            if (!(Document.MIME_TYPE_DIR.equals(mime)?dest.mkdir():dest.createNewFile())) throw missing(name);
        } catch (IOException e) { throw missing(name); }
        notifyChildren(parentId);
        return parentId+"/"+name;
    }
    @Override public synchronized void deleteDocument(String id) throws FileNotFoundException {
        if (areaRoot(id)) throw missing(id);
        File f=resolve(id);
        // File.delete never recursively deletes an entire save tree.
        if (!f.delete()) throw missing(id);
        notifyChildren(parent(id));
    }
    @Override public synchronized String renameDocument(String id,String name) throws FileNotFoundException {
        if (areaRoot(id)) throw missing(id);
        File f=resolve(id);
        String parentId=parent(id);
        if (f.getName().equals(name)) return id;
        File dest=target(parentId,name);
        if (!f.renameTo(dest)) throw missing(id);
        notifyChildren(parentId);
        return parentId+"/"+name;
    }
    private void copyFile(File from,File to) throws FileNotFoundException {
        boolean created=false;
        try {
            created=to.createNewFile();
            if (!created) throw missing(to.getName());
            try (FileInputStream in=new FileInputStream(from); FileOutputStream out=new FileOutputStream(to)) {
                byte[] buffer=new byte[65536];
                int n;
                while ((n=in.read(buffer))!=-1) out.write(buffer,0,n);
            }
        } catch (IOException e) {
            if (created) to.delete();
            FileNotFoundException failure=missing(to.getName()); failure.initCause(e); throw failure;
        }
    }
    @Override public synchronized String copyDocument(String id,String targetParent) throws FileNotFoundException {
        File f=resolve(id);
        if (!f.isFile()) throw missing(id);
        File dest=target(targetParent,f.getName());
        copyFile(f,dest);
        notifyChildren(targetParent);
        return targetParent+"/"+f.getName();
    }
    @Override public synchronized String moveDocument(String id,String sourceParent,String targetParent)
            throws FileNotFoundException {
        if (areaRoot(id) || !parent(id).equals(sourceParent)) throw missing(id);
        File f=resolve(id);
        if (!f.isFile()) throw missing(id);
        if (sourceParent.equals(targetParent)) return id;
        File dest=target(targetParent,f.getName());
        if (!f.renameTo(dest)) {
            copyFile(f,dest);
            if (!f.delete()) {
                dest.delete();
                throw missing(id);
            }
        }
        notifyChildren(sourceParent); notifyChildren(targetParent);
        return targetParent+"/"+f.getName();
    }
    private void notifyChildren(String parentId) {
        String authority=getContext().getPackageName()+".tvg.dungeon.documents";
        getContext().getContentResolver().notifyChange(
            DocumentsContract.buildChildDocumentsUri(authority,parentId),null);
    }
}
