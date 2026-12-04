package com.widrop.app;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Uygulama genelinde paylaşılan durum: paylaşılan dosyalar, alınan dosyalar, mesajlar. */
public final class Store {

    public static final class SharedFile {
        public final int id;
        public final Uri uri;
        public final String name;
        public final long size;
        public final String mime;
        public final File cacheCopy; // paylaş menüsünden gelen dosyaların kopyası (varsa)

        SharedFile(int id, Uri uri, String name, long size, String mime, File cacheCopy) {
            this.id = id; this.uri = uri; this.name = name; this.size = size; this.mime = mime;
            this.cacheCopy = cacheCopy;
        }
    }

    public static final class Received {
        public final String name;
        public final long size;
        public final Uri uri; // Android 10+ için açılabilir MediaStore adresi, aksi halde null
        public final String location;
        public final long time;

        Received(String name, long size, Uri uri, String location) {
            this.name = name; this.size = size; this.uri = uri; this.location = location;
            this.time = System.currentTimeMillis();
        }
    }

    public static final class Message {
        public final int id;
        public final String from;
        public final String text;
        public final long time;

        Message(int id, String from, String text) {
            this.id = id; this.from = from; this.text = text; this.time = System.currentTimeMillis();
        }
    }

    private static final Store INSTANCE = new Store();
    public static Store get() { return INSTANCE; }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    private final List<SharedFile> files = new ArrayList<>();
    private final List<Received> received = new ArrayList<>();
    private final List<Message> messages = new ArrayList<>();
    private int nextFileId = 1;
    private int nextMsgId = 1;

    private volatile String url;      // sunucu çalışıyorsa bağlantı adresi
    private volatile String activity; // "Alınıyor: foto.jpg %40" gibi anlık durum

    private Store() {}

    // ---- dinleyiciler ----
    public void addListener(Runnable r) { listeners.add(r); }
    public void removeListener(Runnable r) { listeners.remove(r); }
    private void changed() {
        main.post(() -> { for (Runnable r : listeners) r.run(); });
    }

    // ---- sunucu durumu ----
    public String getUrl() { return url; }
    public void setUrl(String u) { url = u; changed(); }
    public String getActivity() { return activity; }
    public void setActivity(String a) { activity = a; changed(); }

    // ---- paylaşılan dosyalar ----
    public synchronized SharedFile addFile(Uri uri, String name, long size, String mime, File cacheCopy) {
        SharedFile f = new SharedFile(nextFileId++, uri, name, size, mime, cacheCopy);
        files.add(f);
        changed();
        return f;
    }

    public synchronized void removeFile(int id) {
        for (int i = 0; i < files.size(); i++) {
            SharedFile f = files.get(i);
            if (f.id == id) {
                files.remove(i);
                if (f.cacheCopy != null) //noinspection ResultOfMethodCallIgnored
                    f.cacheCopy.delete();
                break;
            }
        }
        changed();
    }

    public synchronized SharedFile findFile(int id) {
        for (SharedFile f : files) if (f.id == id) return f;
        return null;
    }

    public synchronized List<SharedFile> getFiles() { return new ArrayList<>(files); }

    // ---- alınan dosyalar ----
    public synchronized void addReceived(String name, long size, Uri uri, String location) {
        received.add(0, new Received(name, size, uri, location));
        changed();
    }

    public synchronized List<Received> getReceived() { return new ArrayList<>(received); }

    // ---- mesajlar ----
    public synchronized Message addMessage(String from, String text) {
        Message m = new Message(nextMsgId++, from, text);
        messages.add(m);
        if (messages.size() > 500) messages.remove(0);
        changed();
        return m;
    }

    public synchronized List<Message> getMessagesSince(int sinceId) {
        List<Message> out = new ArrayList<>();
        for (Message m : messages) if (m.id > sinceId) out.add(m);
        return out;
    }
}
