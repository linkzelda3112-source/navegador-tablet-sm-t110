package javax.microedition.rms;

import com.j2meplay.rt.RuntimeEnv;
import java.io.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** RMS guardado en archivos dentro de la carpeta de datos del juego. */
public class RecordStore {
    public static final int AUTHMODE_PRIVATE = 0, AUTHMODE_ANY = 1;
    private static final Map<String, RecordStore> open = new HashMap<String, RecordStore>();

    private final String name;
    private final TreeMap<Integer, byte[]> records = new TreeMap<Integer, byte[]>();
    private int nextId = 1;
    private int version;
    private long lastModified = System.currentTimeMillis();
    private int openCount;
    private boolean closed;
    private final ArrayList<RecordListener> listeners = new ArrayList<RecordListener>();

    private RecordStore(String name) { this.name = name; }

    private static File fileFor(String name) {
        String safe = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return new File(RuntimeEnv.rmsDir(), safe + ".rms");
    }

    public static synchronized RecordStore openRecordStore(String recordStoreName, boolean createIfNecessary)
            throws RecordStoreException, RecordStoreFullException, RecordStoreNotFoundException {
        if (recordStoreName == null || recordStoreName.length() == 0 || recordStoreName.length() > 32)
            throw new IllegalArgumentException("Nombre de RecordStore invalido");
        RecordStore rs = open.get(recordStoreName);
        if (rs != null) { rs.openCount++; return rs; }
        File f = fileFor(recordStoreName);
        rs = new RecordStore(recordStoreName);
        if (f.exists()) {
            try { rs.load(f); } catch (IOException e) { throw new RecordStoreException("Error al leer: " + e); }
        } else if (createIfNecessary) {
            rs.save();
        } else {
            throw new RecordStoreNotFoundException(recordStoreName);
        }
        rs.openCount = 1;
        open.put(recordStoreName, rs);
        return rs;
    }

    public static RecordStore openRecordStore(String n, boolean create, int authmode, boolean writable)
            throws RecordStoreException { return openRecordStore(n, create); }

    public static RecordStore openRecordStore(String n, String vendor, String suite) throws RecordStoreException {
        return openRecordStore(n, false);
    }

    public static synchronized void deleteRecordStore(String recordStoreName)
            throws RecordStoreException, RecordStoreNotFoundException {
        if (open.containsKey(recordStoreName)) throw new RecordStoreException("RecordStore abierto");
        File f = fileFor(recordStoreName);
        if (!f.exists()) throw new RecordStoreNotFoundException(recordStoreName);
        f.delete();
    }

    public static synchronized String[] listRecordStores() {
        File[] fs = RuntimeEnv.rmsDir().listFiles();
        if (fs == null) return null;
        ArrayList<String> names = new ArrayList<String>();
        for (File f : fs) if (f.getName().endsWith(".rms")) names.add(f.getName().substring(0, f.getName().length() - 4));
        return names.isEmpty() ? null : names.toArray(new String[0]);
    }

    private void load(File f) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)));
        try {
            nextId = in.readInt();
            version = in.readInt();
            lastModified = in.readLong();
            int n = in.readInt();
            for (int i = 0; i < n; i++) {
                int id = in.readInt();
                int len = in.readInt();
                byte[] b = new byte[len];
                in.readFully(b);
                records.put(id, b);
            }
        } finally { in.close(); }
    }

    private void save() throws RecordStoreException {
        File f = fileFor(name);
        File tmp = new File(f.getPath() + ".tmp");
        try {
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)));
            try {
                out.writeInt(nextId);
                out.writeInt(version);
                out.writeLong(lastModified);
                out.writeInt(records.size());
                for (Map.Entry<Integer, byte[]> e : records.entrySet()) {
                    out.writeInt(e.getKey());
                    out.writeInt(e.getValue().length);
                    out.write(e.getValue());
                }
            } finally { out.close(); }
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
        } catch (IOException e) {
            throw new RecordStoreException("Error al guardar: " + e);
        }
    }

    private void ensureOpen() throws RecordStoreNotOpenException {
        if (closed) throw new RecordStoreNotOpenException();
    }

    public synchronized void closeRecordStore() throws RecordStoreNotOpenException, RecordStoreException {
        ensureOpen();
        synchronized (RecordStore.class) {
            if (--openCount <= 0) { closed = true; open.remove(name); }
        }
    }

    public String getName() throws RecordStoreNotOpenException { ensureOpen(); return name; }
    public synchronized int getVersion() throws RecordStoreNotOpenException { ensureOpen(); return version; }
    public synchronized int getNumRecords() throws RecordStoreNotOpenException { ensureOpen(); return records.size(); }

    public synchronized int getSize() throws RecordStoreNotOpenException {
        ensureOpen();
        int s = 0;
        for (byte[] b : records.values()) s += b.length;
        return s;
    }

    public int getSizeAvailable() throws RecordStoreNotOpenException { ensureOpen(); return 8 * 1024 * 1024; }
    public synchronized long getLastModified() throws RecordStoreNotOpenException { ensureOpen(); return lastModified; }
    public synchronized int getNextRecordID() throws RecordStoreNotOpenException, RecordStoreException { ensureOpen(); return nextId; }

    public synchronized int addRecord(byte[] data, int offset, int numBytes) throws RecordStoreNotOpenException, RecordStoreException, RecordStoreFullException {
        ensureOpen();
        byte[] copy = new byte[data == null ? 0 : numBytes];
        if (data != null) System.arraycopy(data, offset, copy, 0, numBytes);
        int id = nextId++;
        records.put(id, copy);
        touch();
        for (RecordListener l : new ArrayList<RecordListener>(listeners)) l.recordAdded(this, id);
        return id;
    }

    public synchronized void deleteRecord(int recordId) throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        ensureOpen();
        if (records.remove(recordId) == null) throw new InvalidRecordIDException("ID " + recordId);
        touch();
        for (RecordListener l : new ArrayList<RecordListener>(listeners)) l.recordDeleted(this, recordId);
    }

    public synchronized int getRecordSize(int recordId) throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        ensureOpen();
        byte[] b = records.get(recordId);
        if (b == null) throw new InvalidRecordIDException("ID " + recordId);
        return b.length;
    }

    public synchronized int getRecord(int recordId, byte[] buffer, int offset) throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        ensureOpen();
        byte[] b = records.get(recordId);
        if (b == null) throw new InvalidRecordIDException("ID " + recordId);
        if (buffer.length - offset < b.length) throw new ArrayIndexOutOfBoundsException();
        System.arraycopy(b, 0, buffer, offset, b.length);
        return b.length;
    }

    public synchronized byte[] getRecord(int recordId) throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        ensureOpen();
        byte[] b = records.get(recordId);
        if (b == null) throw new InvalidRecordIDException("ID " + recordId);
        return b.clone();
    }

    public synchronized void setRecord(int recordId, byte[] newData, int offset, int numBytes) throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException, RecordStoreFullException {
        ensureOpen();
        if (!records.containsKey(recordId)) throw new InvalidRecordIDException("ID " + recordId);
        byte[] copy = new byte[newData == null ? 0 : numBytes];
        if (newData != null) System.arraycopy(newData, offset, copy, 0, numBytes);
        records.put(recordId, copy);
        touch();
        for (RecordListener l : new ArrayList<RecordListener>(listeners)) l.recordChanged(this, recordId);
    }

    private void touch() throws RecordStoreException {
        version++;
        lastModified = System.currentTimeMillis();
        save();
    }

    public void addRecordListener(RecordListener l) { synchronized (listeners) { if (!listeners.contains(l)) listeners.add(l); } }
    public void removeRecordListener(RecordListener l) { synchronized (listeners) { listeners.remove(l); } }

    public synchronized RecordEnumeration enumerateRecords(RecordFilter filter, RecordComparator comparator, boolean keepUpdated) throws RecordStoreNotOpenException {
        ensureOpen();
        return new Enum(this, filter, comparator);
    }

    private static final class Enum implements RecordEnumeration {
        private final RecordStore rs;
        private final RecordFilter filter;
        private final RecordComparator comparator;
        private ArrayList<Integer> ids = new ArrayList<Integer>();
        private int pos;
        private boolean destroyed;

        Enum(RecordStore rs, RecordFilter f, RecordComparator c) { this.rs = rs; filter = f; comparator = c; rebuild(); }

        public synchronized void rebuild() {
            ids = new ArrayList<Integer>();
            final Map<Integer, byte[]> snapshot;
            synchronized (rs) { snapshot = new TreeMap<Integer, byte[]>(rs.records); }
            for (Map.Entry<Integer, byte[]> e : snapshot.entrySet())
                if (filter == null || filter.matches(e.getValue().clone())) ids.add(e.getKey());
            if (comparator != null) {
                Collections.sort(ids, new java.util.Comparator<Integer>() {
                    public int compare(Integer a, Integer b) { return comparator.compare(snapshot.get(a), snapshot.get(b)); }
                });
            }
            pos = 0;
        }
        public int numRecords() { return ids.size(); }
        public byte[] nextRecord() throws RecordStoreException { return rs.getRecord(nextRecordId()); }
        public int nextRecordId() throws InvalidRecordIDException {
            if (pos >= ids.size()) throw new InvalidRecordIDException();
            return ids.get(pos++);
        }
        public byte[] previousRecord() throws RecordStoreException { return rs.getRecord(previousRecordId()); }
        public int previousRecordId() throws InvalidRecordIDException {
            if (pos <= 0) throw new InvalidRecordIDException();
            return ids.get(--pos);
        }
        public boolean hasNextElement() { return pos < ids.size(); }
        public boolean hasPreviousElement() { return pos > 0; }
        public void reset() { pos = 0; }
        public void keepUpdated(boolean k) {}
        public boolean isKeptUpdated() { return false; }
        public void destroy() { destroyed = true; ids.clear(); }
    }
}
