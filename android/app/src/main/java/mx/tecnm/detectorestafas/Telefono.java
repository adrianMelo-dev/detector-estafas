package mx.tecnm.detectorestafas;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;

/** Contactos, tu lada y la última llamada. Aquí no se decide nada sobre estafas. */
final class Telefono {
    private Telefono() { }

    static final String PREFS = "detector";
    private static final String LADA = "mi_lada";
    private static final String LADA_INICIAL = "954";

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String miLada(Context c) {
        return prefs(c).getString(LADA, LADA_INICIAL);
    }

    static void guardarLada(Context c, String lada) {
        prefs(c).edit().putString(LADA, lada).apply();
    }

    /** ¿El lector de pantalla revisa solo los chats abiertos? */
    static boolean autoPantalla(Context c) {
        return prefs(c).getBoolean("auto_pantalla", true);
    }

    static void guardarAutoPantalla(Context c, boolean activo) {
        prefs(c).edit().putBoolean("auto_pantalla", activo).apply();
    }

    static boolean puedeLeerContactos(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
    }

    /** ¿El número está en tus contactos? Sin permiso de contactos regresa false. */
    static boolean enContactos(Context c, String numero) {
        if (numero == null || numero.replaceAll("[^0-9]", "").length() < 5 || !puedeLeerContactos(c)) return false;
        Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(numero));
        try (Cursor cur = c.getContentResolver().query(uri, new String[]{ContactsContract.PhoneLookup._ID}, null, null, null)) {
            return cur != null && cur.moveToFirst();
        } catch (RuntimeException e) {
            return false;
        }
    }

    static String mostrar(String numero) {
        return numero == null || numero.trim().isEmpty() ? "Número privado" : numero.trim();
    }

    static void guardarUltimaLlamada(Context c, String numero, boolean foranea) {
        prefs(c).edit()
                .putString("ultima_numero", numero == null ? "" : numero)
                .putBoolean("ultima_foranea", foranea)
                .putLong("ultima_hora", System.currentTimeMillis())
                .apply();
    }

    /** ¿Hubo una llamada de número desconocido en la última media hora? */
    static boolean llamadaReciente(Context c) {
        return System.currentTimeMillis() - prefs(c).getLong("ultima_hora", 0) < 30 * 60 * 1000L;
    }

    static boolean ultimaForanea(Context c) {
        return prefs(c).getBoolean("ultima_foranea", false);
    }
}
