package mx.tecnm.detectorestafas;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cliente del motor en Haskell (Servidor.hs), que corre en Termux en este
 * mismo teléfono y escucha en 127.0.0.1:8077.
 *
 * La app no decide nada: le manda a Haskell el texto, el número y si está
 * en tus contactos, y muestra lo que Haskell responde (señales, reglas,
 * puntaje, nivel de riesgo y consejos).
 */
final class Haskell {
    private Haskell() { }

    static final String SERVIDOR = "http://127.0.0.1:8077";

    /** Las consultas a Haskell nunca van en el hilo de la pantalla. */
    static final ExecutorService HILO = Executors.newSingleThreadExecutor();

    /** Respuesta de POST /analizar, tal como la arma Api.hs. */
    static final class Respuesta {
        final JSONObject json;
        final String nivel;
        final String nivelTexto;
        final int puntaje;
        final boolean desconocido;
        final boolean foranea;
        final String lada;
        final String normalizado;
        final String reporte;

        Respuesta(JSONObject j) {
            json = j;
            nivel = j.optString("nivel");
            nivelTexto = j.optString("nivelTexto");
            puntaje = j.optInt("puntaje");
            desconocido = j.optBoolean("desconocido");
            foranea = j.optBoolean("foranea");
            lada = j.optString("lada");
            normalizado = j.optString("normalizado");
            reporte = j.optString("reporte");
        }

        /** 0 = sin señales, 1 = bajo, 2 = medio, 3 = alto, 4 = muy alto. */
        int rango() {
            switch (nivel) {
                case "MuyAlto": return 4;
                case "Alto": return 3;
                case "Medio": return 2;
                case "Bajo": return 1;
                default: return 0;
            }
        }

        JSONArray senales() {
            JSONArray a = json.optJSONArray("senales");
            return a == null ? new JSONArray() : a;
        }

        JSONArray reglas() {
            JSONArray a = json.optJSONArray("reglas");
            return a == null ? new JSONArray() : a;
        }

        List<String> consejos() {
            List<String> l = new ArrayList<>();
            JSONArray a = json.optJSONArray("consejos");
            if (a != null) for (int i = 0; i < a.length(); i++) l.add(a.optString(i));
            return l;
        }

        /** La modalidad de la primera regla que se cumplió, o null. */
        String modalidad() {
            JSONObject r = reglas().optJSONObject(0);
            return r == null ? null : r.optString("modalidad");
        }
    }

    /**
     * Pide a Haskell que analice. desconocido y foranea pueden ser null:
     * entonces Haskell los decide a partir del remitente y de tu lada.
     */
    static Respuesta analizar(String texto, String remitente, boolean guardado, String miLada,
                              Boolean desconocido, Boolean foranea) throws IOException {
        StringBuilder f = new StringBuilder();
        campo(f, "texto", texto);
        campo(f, "remitente", remitente);
        campo(f, "guardado", guardado ? "1" : "0");
        campo(f, "milada", miLada);
        if (desconocido != null) campo(f, "desconocido", desconocido ? "1" : "0");
        if (foranea != null) campo(f, "foranea", foranea ? "1" : "0");
        String cuerpo = pedir("POST", "/analizar", f.toString());
        try {
            return new Respuesta(new JSONObject(cuerpo));
        } catch (JSONException e) {
            throw new IOException("El servidor respondió algo que no es JSON", e);
        }
    }

    /** GET /estado tal como lo responde Servidor.hs, o null si el servidor no contesta. */
    static JSONObject estado() {
        try {
            return new JSONObject(pedir("GET", "/estado", null));
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    /** ¿Está prendido el servidor en Termux? */
    static boolean vivo() {
        try {
            return pedir("GET", "/estado", null).contains("Haskell");
        } catch (IOException e) {
            return false;
        }
    }

    private static void campo(StringBuilder f, String clave, String valor) throws IOException {
        if (f.length() > 0) f.append('&');
        f.append(clave).append('=').append(URLEncoder.encode(valor == null ? "" : valor, "UTF-8"));
    }

    private static String pedir(String metodo, String ruta, String cuerpo) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(SERVIDOR + ruta).openConnection();
        try {
            c.setConnectTimeout(1500);
            c.setReadTimeout(6000);
            c.setRequestMethod(metodo);
            c.setUseCaches(false);
            if (cuerpo != null) {
                byte[] datos = cuerpo.getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                c.setFixedLengthStreamingMode(datos.length);
                try (OutputStream o = c.getOutputStream()) {
                    o.write(datos);
                }
            }
            int codigo = c.getResponseCode();
            if (codigo >= 400) throw new IOException("El servidor respondió " + codigo);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
                return new String(b.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            c.disconnect();
        }
    }
}
