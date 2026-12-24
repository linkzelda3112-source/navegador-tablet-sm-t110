package com.modojuego;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.telecom.Call;
import android.telecom.CallScreeningService;

/**
 * Rechaza llamadas entrantes en modo juego. Dejan pasar: contactos favoritos y
 * quien insista (segunda llamada en menos de 3 minutos).
 */
public class LlamadasService extends CallScreeningService {
    private static final long INSISTE_MS = 3 * 60 * 1000;

    @Override
    public void onScreenCall(Call.Details d) {
        CallResponse.Builder r = new CallResponse.Builder();
        if (d.getCallDirection() == Call.Details.DIRECTION_INCOMING && Datos.activo(this)
                && Datos.prefs(this).getBoolean("bloquear", true)) {
            String numero = d.getHandle() == null ? "" : d.getHandle().getSchemeSpecificPart();
            if (!favorito(numero) && !insiste(numero)) {
                r.setDisallowCall(true).setRejectCall(true);
            }
        }
        respondToCall(d, r.build());
    }

    private boolean insiste(String numero) {
        if (numero.isEmpty()) return false;
        SharedPreferences p = Datos.prefs(this);
        long ahora = System.currentTimeMillis();
        boolean si = numero.equals(p.getString("ultimoNumero", ""))
                && ahora - p.getLong("ultimaHora", 0) < INSISTE_MS;
        p.edit().putString("ultimoNumero", numero).putLong("ultimaHora", ahora).apply();
        return si;
    }

    private boolean favorito(String numero) {
        if (numero.isEmpty() || checkSelfPermission(Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) return false;
        Uri u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(numero));
        try (Cursor c = getContentResolver().query(u,
                new String[]{ContactsContract.PhoneLookup.STARRED}, null, null, null)) {
            while (c != null && c.moveToNext()) {
                if (c.getInt(0) == 1) return true;
            }
        }
        return false;
    }
}
