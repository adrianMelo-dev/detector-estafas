package mx.tecnm.detectorestafas;

import android.Manifest;
import android.app.ActionBar;
import android.app.Activity;
import android.app.NotificationManager;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.List;

/** Pantalla principal: estado del motor en Haskell, permisos, accesos rápidos y últimos avisos. */
public class MainActivity extends Activity {
    private static final int PEDIR_ROL = 1;
    private static final int PEDIR_CONTACTOS = 2;
    private static final int PEDIR_NOTIFICACIONES = 3;

    /** Mensaje del falso sobrino (Ejemplos.hs), para probar un aviso en la presentación. */
    private static final String FALSO_SOBRINO = "Hola tía, adivina quién soy. Cambié de número, guarda este. "
            + "Oye, me urge un favor, ¿me prestas 2 mil? Te los regreso el lunes, te paso la cuenta para la transferencia.";

    private TextView estMotor, estLlamadas, estMensajes, estContactos, estAvisos, vacio;
    private Button btnLlamadas, btnMensajes, btnContactos, btnAvisos;
    private LinearLayout lista;

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        setContentView(R.layout.activity_main);
        ActionBar barra = getActionBar();
        if (barra != null) barra.hide();
        Avisos.crearCanales(this);

        estMotor = findViewById(R.id.est_motor);
        estLlamadas = findViewById(R.id.est_llamadas);
        estMensajes = findViewById(R.id.est_mensajes);
        estContactos = findViewById(R.id.est_contactos);
        estAvisos = findViewById(R.id.est_avisos);
        btnLlamadas = findViewById(R.id.btn_llamadas);
        btnMensajes = findViewById(R.id.btn_mensajes);
        btnContactos = findViewById(R.id.btn_contactos);
        btnAvisos = findViewById(R.id.btn_avisos);
        lista = findViewById(R.id.lista_avisos);
        vacio = findViewById(R.id.sin_avisos);

        findViewById(R.id.btn_motor).setOnClickListener(v -> abrirTermux());
        btnLlamadas.setOnClickListener(v -> activarLlamadas());
        btnMensajes.setOnClickListener(v -> abrir(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                "Busca \"Detector de estafas\" y actívalo."));
        btnContactos.setOnClickListener(v -> requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, PEDIR_CONTACTOS));
        btnAvisos.setOnClickListener(v -> activarAvisos());
        findViewById(R.id.btn_bateria).setOnClickListener(v -> abrir(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                "Busca \"Detector de estafas\" y también Termux, y elige que no se optimicen."));

        findViewById(R.id.btn_revisar).setOnClickListener(v -> startActivity(new Intent(this, AnalizarActivity.class)));
        findViewById(R.id.btn_dictar).setOnClickListener(v -> {
            boolean reciente = Telefono.llamadaReciente(this);
            startActivity(Avisos.abrirAnalisis(this, null, reciente, reciente && Telefono.ultimaForanea(this), true));
        });
        findViewById(R.id.btn_probar).setOnClickListener(v -> probarAviso());
        findViewById(R.id.btn_borrar).setOnClickListener(v -> {
            Historial.borrar(this);
            pintarHistorial();
        });

        EditText lada = findViewById(R.id.txt_lada);
        lada.setText(Telefono.miLada(this));
        lada.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                String d = s.toString().replaceAll("[^0-9]", "");
                if (d.length() == 2 || d.length() == 3) Telefono.guardarLada(MainActivity.this, d);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        actualizar();
    }

    private void actualizar() {
        RoleManager rm = getSystemService(RoleManager.class);
        boolean rol = rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
        NotificationManager nm = getSystemService(NotificationManager.class);
        boolean lector = nm != null && nm.isNotificationListenerAccessGranted(new ComponentName(this, LectorMensajes.class));
        boolean contactos = Telefono.puedeLeerContactos(this);
        boolean avisos = nm != null && nm.areNotificationsEnabled()
                && (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED);
        estado(estLlamadas, btnLlamadas, rol);
        estado(estMensajes, btnMensajes, lector);
        estado(estContactos, btnContactos, contactos);
        estado(estAvisos, btnAvisos, avisos);
        pintarHistorial();

        estMotor.setText("Revisando…");
        estMotor.setTextColor(getColor(R.color.texto2));
        Haskell.HILO.execute(() -> {
            boolean vivo = Haskell.vivo();
            runOnUiThread(() -> {
                estMotor.setText(vivo ? "Conectado: Haskell está respondiendo" : "Apagado: abre Termux y escribe detector-servidor");
                estMotor.setTextColor(getColor(vivo ? R.color.verde : R.color.rojo));
            });
        });
    }

    private void estado(TextView t, Button b, boolean activo) {
        t.setText(activo ? "Activo" : "Apagado");
        t.setTextColor(getColor(activo ? R.color.verde : R.color.rojo));
        b.setText(activo ? "Listo" : "Activar");
        b.setEnabled(!activo);
    }

    private void abrirTermux() {
        Intent i = getPackageManager().getLaunchIntentForPackage("com.termux");
        if (i == null) Toast.makeText(this, "No encontré Termux. Instálalo con los pasos del LEEME.", Toast.LENGTH_LONG).show();
        else startActivity(i);
    }

    private void activarLlamadas() {
        RoleManager rm = getSystemService(RoleManager.class);
        if (rm == null || !rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            Toast.makeText(this, "Tu teléfono no deja que otras apps revisen llamadas.", Toast.LENGTH_LONG).show();
            return;
        }
        startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), PEDIR_ROL);
    }

    private void activarAvisos() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PEDIR_NOTIFICACIONES);
        } else {
            abrir(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()), null);
        }
    }

    private void abrir(Intent i, String ayuda) {
        try {
            startActivity(i);
            if (ayuda != null) Toast.makeText(this, ayuda, Toast.LENGTH_LONG).show();
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No encontré ese ajuste en tu teléfono.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent datos) {
        super.onActivityResult(codigo, resultado, datos);
        if (codigo == PEDIR_ROL && resultado == RESULT_OK && !Telefono.puedeLeerContactos(this)) {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, PEDIR_CONTACTOS);
        }
        actualizar();
    }

    @Override
    public void onRequestPermissionsResult(int codigo, String[] permisos, int[] resultados) {
        super.onRequestPermissionsResult(codigo, permisos, resultados);
        actualizar();
    }

    /** Manda a Haskell el mensaje del falso sobrino como si llegara por WhatsApp. */
    private void probarAviso() {
        Context c = getApplicationContext();
        String quien = "+52 55 1234 5678";
        String lada = Telefono.miLada(this);
        Toast.makeText(this, "Preguntando a Haskell…", Toast.LENGTH_SHORT).show();
        Haskell.HILO.execute(() -> {
            try {
                Haskell.Respuesta r = Haskell.analizar(FALSO_SOBRINO, quien, false, lada, null, null);
                Historial.agregar(c, "WhatsApp (prueba)", quien, FALSO_SOBRINO, r);
                Avisos.mensaje(c, "WhatsApp (prueba)", quien, FALSO_SOBRINO, r);
                runOnUiThread(() -> {
                    pintarHistorial();
                    Toast.makeText(this, "Haskell respondió " + r.nivelTexto + ". Revisa tus notificaciones.", Toast.LENGTH_LONG).show();
                });
            } catch (IOException | RuntimeException e) {
                runOnUiThread(() -> Toast.makeText(this, "El motor en Haskell está apagado. Abre Termux y escribe detector-servidor.",
                        Toast.LENGTH_LONG).show());
            }
        });
    }

    private void pintarHistorial() {
        lista.removeAllViews();
        List<Historial.Aviso> avisos = Historial.leer(this);
        vacio.setVisibility(avisos.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inf = getLayoutInflater();
        for (Historial.Aviso a : avisos) {
            View fila = inf.inflate(R.layout.fila_aviso, lista, false);
            TextView nivel = fila.findViewById(R.id.fila_nivel);
            TextView titulo = fila.findViewById(R.id.fila_titulo);
            TextView texto = fila.findViewById(R.id.fila_texto);
            nivel.setText(a.nivelTexto + "  " + a.puntaje + (a.puntaje == 1 ? " punto" : " puntos"));
            nivel.setTextColor(getColor(colorNivel(a.nivel)));
            String cuando = DateUtils.getRelativeTimeSpanString(a.hora, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
            titulo.setText(a.origen + (a.quien.isEmpty() ? "" : ", " + a.quien) + " (" + cuando + ")");
            boolean esLlamada = "Llamada".equals(a.origen);
            String detalle = esLlamada ? "Toca para contar lo que te dijeron y revisarlo."
                    : (a.modalidad.isEmpty() ? "" : a.modalidad + ". ") + recortar(a.texto, 110);
            texto.setText(detalle);
            fila.setOnClickListener(v -> startActivity(
                    Avisos.abrirAnalisis(this, esLlamada ? null : a.texto, a.desconocido, a.foranea, esLlamada)));
            lista.addView(fila);
        }
    }

    private static int colorNivel(String nivel) {
        switch (nivel) {
            case "MuyAlto": return R.color.rojo;
            case "Alto": return R.color.naranja;
            case "Medio": return R.color.amarillo_oscuro;
            default: return R.color.verde;
        }
    }

    private static String recortar(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n).trim() + "…";
    }
}
