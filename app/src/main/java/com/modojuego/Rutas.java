package com.modojuego;

import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;

/** Convierte lo que devuelve el selector de archivos en una ruta real (los núcleos la necesitan). */
final class Rutas {
    static String de(Uri uri) {
        if (!"com.android.externalstorage.documents".equals(uri.getAuthority())
                && !"com.android.providers.downloads.documents".equals(uri.getAuthority())) return null;
        String id = DocumentsContract.getDocumentId(uri);
        if (id.startsWith("raw:")) return id.substring(4);
        int dos = id.indexOf(':');
        if (dos < 0 || !"com.android.externalstorage.documents".equals(uri.getAuthority())) return null;
        String volumen = id.substring(0, dos), resto = id.substring(dos + 1);
        if (volumen.equals("primary")) {
            return Environment.getExternalStorageDirectory() + "/" + resto;
        }
        if (volumen.equals("home")) {
            return Environment.getExternalStorageDirectory() + "/Documents/" + resto;
        }
        return "/storage/" + volumen + "/" + resto;
    }
}
