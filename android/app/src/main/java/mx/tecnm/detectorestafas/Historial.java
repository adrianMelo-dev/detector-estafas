package mx.tecnm.detectorestafas;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Últimos avisos, con el resultado que dio Haskell. Se guardan solo en el teléfono. */
final class Historial {
    private Historial() { }

    private static final String CLAVE = "historial";
    private static final int MAXIMO = 30;

    static final class Aviso {
        long hora;
        String origen;
        String quien;
        String texto;
        String nivel;
        String nivelTexto;
        int puntaje;
        boolean desconocido;
        boolean foranea;
        String modalidad;
    }

    static synchronized void agregar(Context c, String origen, String quien, String texto, Haskell.Respuesta r) {
        JSONArray viejo = leerArreglo(c);
        JSONArray nuevo = new JSONArray();
        try {
            JSONObject o = new JSONObject();
            o.put("hora", System.currentTimeMillis());
            o.put("origen", origen);
            o.put("quien", quien == null ? "" : quien);
            o.put("texto", texto == null ? "" : texto);
            o.put("nivel", r.nivel);
            o.put("nivelTexto", r.nivelTexto);
            o.put("puntaje", r.puntaje);
            o.put("desconocido", r.desconocido);
            o.put("foranea", r.foranea);
            String m = r.modalidad();
            o.put("modalidad", m == null ? "" : m);
            nuevo.put(o);
            for (int i = 0; i < viejo.length() && nuevo.length() < MAXIMO; i++) nuevo.put(viejo.get(i));
        } catch (JSONException e) {
            return;
        }
        Telefono.prefs(c).edit().putString(CLAVE, nuevo.toString()).apply();
    }

    static List<Aviso> leer(Context c) {
        List<Aviso> lista = new ArrayList<>();
        JSONArray a = leerArreglo(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            Aviso v = new Aviso();
            v.hora = o.optLong("hora");
            v.origen = o.optString("origen");
            v.quien = o.optString("quien");
            v.texto = o.optString("texto");
            v.nivel = o.optString("nivel");
            v.nivelTexto = o.optString("nivelTexto");
            v.puntaje = o.optInt("puntaje");
            v.desconocido = o.optBoolean("desconocido");
            v.foranea = o.optBoolean("foranea");
            v.modalidad = o.optString("modalidad");
            lista.add(v);
        }
        return lista;
    }

    /** El historial como arreglo JSON, para la pantalla. */
    static String crudo(Context c) {
        return leerArreglo(c).toString();
    }

    static void borrar(Context c) {
        Telefono.prefs(c).edit().remove(CLAVE).apply();
    }

    private static JSONArray leerArreglo(Context c) {
        try {
            return new JSONArray(Telefono.prefs(c).getString(CLAVE, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }
}
