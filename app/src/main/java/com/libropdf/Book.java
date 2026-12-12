package com.libropdf;

import java.io.File;

/** Un libro de la biblioteca (un PDF en el almacenamiento). */
public class Book {
    public final File file;
    public final String key;
    public final String title;
    public final long size;
    public final long mtime;

    public Book(File f) {
        this.file = f;
        this.key = f.getAbsolutePath();
        this.size = f.length();
        this.mtime = f.lastModified();
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        this.title = n.replace('_', ' ').replace('-', ' ').trim();
    }
}
