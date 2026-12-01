package mx.tecnm.detectorestafas;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;

/**
 * La app es una sola pantalla web (assets/ui) dentro de un WebView.
 * Esa pantalla no analiza nada: le pide a esta clase que llame al motor en
 * Haskell (Haskell.java → detector-api) y dibuja el JSON que Haskell responde.
 */
public class MainActivity extends Activity {
    static final String EXTRA_TEXTO = "texto";
    static final String EXTRA_DESCONOCIDO = "desconocido";
    static final String EXTRA_FORANEA = "foranea";
    static final String EXTRA_VOZ = "voz";
    static final String EXTRA_ANALIZAR = "analizar";

    private static final int PEDIR_ROL = 1;
    private static final int PEDIR_CONTACTOS = 2;
    private static final int PEDIR_NOTIFICACIONES = 3;
    private static final int DICTAR = 4;

    /** Mensaje del falso sobrino (Ejemplos.hs), para probar un aviso en la presentación. */
    private static final String FALSO_SOBRINO = "Hola tía, adivina quién soy. Cambié de número, guarda este. "
            + "Oye, me urge un favor, ¿me prestas 2 mil? Te los regreso el lunes, te paso la cuenta para la transferencia.";

    private WebView web;
    private boolean cargada;
    private String pendiente;

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        Avisos.crearCanales(this);
        getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        web = new WebView(this);
        web.setBackgroundColor(Color.WHITE);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);      // los assets se siguen leyendo
        s.setAllowContentAccess(false);
        web.addJavascriptInterface(new Puente(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return true;  // la app no navega a ningún otro lado
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                cargada = true;
                if (pendiente != null) {
                    js("window.desdeAndroid(" + pendiente + ")");
                    pendiente = null;
                }
            }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/ui/index.html");
        if (guardado == null) recibir(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        recibir(i);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (cargada) js("window.alVolver && window.alVolver()");
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.atras ? window.atras() : false", v -> {
            if (!"true".equals(v)) MainActivity.super.onBackPressed();
        });
    }

    /** Texto que llega de una notificación, de "Compartir" o de "Revisar estafa" al seleccionar texto. */
    private void recibir(Intent i) {
        if (i == null) return;
        String accion = i.getAction();
        JSONObject d = new JSONObject();
        try {
            if (Intent.ACTION_SEND.equals(accion) || Intent.ACTION_PROCESS_TEXT.equals(accion)) {
                CharSequence t = i.getCharSequenceExtra(Intent.ACTION_SEND.equals(accion) ? Intent.EXTRA_TEXT : Intent.EXTRA_PROCESS_TEXT);
                if (t == null || t.toString().trim().isEmpty()) return;
                d.put("texto", t.toString().trim());
                d.put("analizar", true);
            } else if (i.hasExtra(EXTRA_TEXTO) || i.hasExtra(EXTRA_VOZ)) {
                String t = i.getStringExtra(EXTRA_TEXTO);
                if (t != null) d.put("texto", t);
                d.put("desconocido", i.getBooleanExtra(EXTRA_DESCONOCIDO, false));
                d.put("foranea", i.getBooleanExtra(EXTRA_FORANEA, false));
                d.put("voz", i.getBooleanExtra(EXTRA_VOZ, false));
                d.put("analizar", i.getBooleanExtra(EXTRA_ANALIZAR, false));
            } else {
                return;
            }
        } catch (JSONException e) {
            return;
        }
        setIntent(new Intent(this, MainActivity.class));  // que no se repita al girar la pantalla
        if (cargada) js("window.desdeAndroid(" + d + ")");
        else pendiente = d.toString();
    }

    private void js(String codigo) {
        runOnUiThread(() -> web.evaluateJavascript(codigo, null));
    }

    private void responder(String id, String json) {
        js("window.__cb(" + JSONObject.quote(id) + "," + JSONObject.quote(json) + ")");
    }

    private static String error(Exception e) {
        JSONObject o = new JSONObject();
        try {
            o.put("error", e.getMessage() == null ? "sin motor" : e.getMessage());
        } catch (JSONException ignorada) {
            return "{\"error\":\"sin motor\"}";
        }
        return o.toString();
    }

    // ---------------- permisos ----------------

    private boolean tieneRol() {
        RoleManager rm = getSystemService(RoleManager.class);
        return rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
    }

    private boolean lectorMensajes() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        return nm != null && nm.isNotificationListenerAccessGranted(new ComponentName(this, LectorMensajes.class));
    }

    private boolean puedeAvisar() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        return nm != null && nm.areNotificationsEnabled()
                && (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED);
    }

    /** ¿Está prendido el lector de pantalla en Ajustes > Accesibilidad? */
    private boolean lectorPantalla() {
        String activos = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (activos == null) return false;
        ComponentName mio = new ComponentName(this, LectorPantalla.class);
        for (String s : activos.split(":")) {
            ComponentName c = ComponentName.unflattenFromString(s);
            if (mio.equals(c)) return true;
        }
        return false;
    }

    private void activar(String que) {
        switch (que) {
            case "llamadas": {
                RoleManager rm = getSystemService(RoleManager.class);
                if (rm == null || !rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                    aviso("Tu teléfono no deja que otras apps revisen llamadas.");
                } else {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), PEDIR_ROL);
                }
                break;
            }
            case "mensajes":
                abrir(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Busca \"Detector de estafas\" y actívalo.");
                break;
            case "contactos":
                requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, PEDIR_CONTACTOS);
                break;
            case "avisos":
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PEDIR_NOTIFICACIONES);
                } else {
                    abrir(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()), null);
                }
                break;
            case "pantalla":
                abrir(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                        "Entra a Apps descargadas, elige \"Detector de estafas\" y actívalo. Si sale bloqueado, ve a Info de la app, menú ⋮, Permitir ajustes restringidos.");
                break;
            case "bateria":
                abrir(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                        "Busca \"Detector de estafas\" y también Termux, y elige que no se optimicen.");
                break;
            default:
                break;
        }
    }

    private void abrir(Intent i, String ayuda) {
        try {
            startActivity(i);
            if (ayuda != null) aviso(ayuda);
        } catch (ActivityNotFoundException e) {
            aviso("No encontré ese ajuste en tu teléfono.");
        }
    }

    private void aviso(String texto) {
        Toast.makeText(this, texto, Toast.LENGTH_LONG).show();
    }

    private void dictar() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Cuenta lo que te dijeron");
        try {
            startActivityForResult(i, DICTAR);
        } catch (ActivityNotFoundException e) {
            aviso("Tu teléfono no tiene dictado por voz. Escribe lo que te dijeron.");
        }
    }

    private void abrirTermux() {
        Intent i = getPackageManager().getLaunchIntentForPackage("com.termux");
        if (i == null) aviso("No encontré Termux. Instálalo con los pasos del LEEME.");
        else startActivity(i);
    }

    /** Color de la barra de arriba; íconos oscuros si el color es claro. */
    private void barra(String color) {
        int c;
        try {
            c = Color.parseColor(color);
        } catch (IllegalArgumentException e) {
            return;
        }
        getWindow().setStatusBarColor(c);
        double luz = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
        View decor = getWindow().getDecorView();
        int f = decor.getSystemUiVisibility();
        f = luz > 0.6 ? f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        decor.setSystemUiVisibility(f);
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent datos) {
        super.onActivityResult(codigo, resultado, datos);
        if (codigo == DICTAR) {
            ArrayList<String> r = datos == null ? null : datos.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (resultado == RESULT_OK && r != null && !r.isEmpty()) js("window.alDictar(" + JSONObject.quote(r.get(0)) + ")");
            return;
        }
        if (codigo == PEDIR_ROL && resultado == RESULT_OK && !Telefono.puedeLeerContactos(this)) {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, PEDIR_CONTACTOS);
        }
        if (cargada) js("window.alVolver && window.alVolver()");
    }

    @Override
    public void onRequestPermissionsResult(int codigo, String[] permisos, int[] resultados) {
        super.onRequestPermissionsResult(codigo, permisos, resultados);
        if (cargada) js("window.alVolver && window.alVolver()");
    }

    /** Lo que la pantalla web puede pedirle a Android. Los métodos corren fuera del hilo de la pantalla. */
    final class Puente {
        private final Context c = getApplicationContext();

        @JavascriptInterface
        public String estado() {
            JSONObject o = new JSONObject();
            try {
                o.put("llamadas", tieneRol());
                o.put("mensajes", lectorMensajes());
                o.put("pantalla", lectorPantalla());
                o.put("contactos", Telefono.puedeLeerContactos(c));
                o.put("avisos", puedeAvisar());
                o.put("lada", Telefono.miLada(c));
                o.put("auto", Telefono.autoPantalla(c));
                o.put("reciente", Telefono.llamadaReciente(c));
                o.put("recienteForanea", Telefono.ultimaForanea(c));
            } catch (JSONException | RuntimeException e) {
                return "{}";
            }
            return o.toString();
        }

        @JavascriptInterface
        public void motor(String id) {
            Haskell.HILO.execute(() -> {
                JSONObject e = Haskell.estado();
                responder(id, e == null ? "{\"ok\":false}" : e.toString());
            });
        }

        @JavascriptInterface
        public void analizar(String id, String texto, boolean desconocido, boolean foranea) {
            String lada = Telefono.miLada(c);
            Haskell.HILO.execute(() -> {
                try {
                    Haskell.Respuesta r = Haskell.analizar(texto, desconocido ? "privado" : "", !desconocido, lada, desconocido, foranea);
                    responder(id, r.json.toString());
                } catch (IOException | RuntimeException e) {
                    responder(id, error(e));
                }
            });
        }

        /** Manda a Haskell el mensaje del falso sobrino como si llegara por WhatsApp. */
        @JavascriptInterface
        public void probarAviso(String id) {
            String quien = "+52 55 1234 5678";
            String lada = Telefono.miLada(c);
            Haskell.HILO.execute(() -> {
                try {
                    Haskell.Respuesta r = Haskell.analizar(FALSO_SOBRINO, quien, false, lada, null, null);
                    Historial.agregar(c, "WhatsApp (prueba)", quien, FALSO_SOBRINO, r);
                    Avisos.mensaje(c, "WhatsApp (prueba)", quien, FALSO_SOBRINO, r);
                    responder(id, r.json.toString());
                } catch (IOException | RuntimeException e) {
                    responder(id, error(e));
                }
            });
        }

        @JavascriptInterface
        public String historial() {
            return Historial.crudo(c);
        }

        @JavascriptInterface
        public void borrarHistorial() {
            Historial.borrar(c);
        }

        @JavascriptInterface
        public void activar(String que) {
            runOnUiThread(() -> MainActivity.this.activar(que));
        }

        @JavascriptInterface
        public void dictar() {
            runOnUiThread(MainActivity.this::dictar);
        }

        @JavascriptInterface
        public String pegar() {
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            ClipData d = cm == null ? null : cm.getPrimaryClip();
            if (d == null || d.getItemCount() == 0) return "";
            CharSequence t = d.getItemAt(0).coerceToText(c);
            return t == null ? "" : t.toString();
        }

        @JavascriptInterface
        public void compartir(String texto) {
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto);
            runOnUiThread(() -> startActivity(Intent.createChooser(i, "Compartir resultado")));
        }

        @JavascriptInterface
        public void guardarLada(String lada) {
            Telefono.guardarLada(c, lada);
        }

        @JavascriptInterface
        public void autoPantalla(boolean activo) {
            Telefono.guardarAutoPantalla(c, activo);
        }

        @JavascriptInterface
        public void abrirTermux() {
            runOnUiThread(MainActivity.this::abrirTermux);
        }

        @JavascriptInterface
        public void barra(String color) {
            runOnUiThread(() -> MainActivity.this.barra(color));
        }
    }
}
