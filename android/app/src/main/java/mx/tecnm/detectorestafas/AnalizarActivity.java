package mx.tecnm.detectorestafas;

import android.app.ActionBar;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Pantalla para revisar un mensaje o lo que te dijeron en una llamada.
 * El texto se manda al motor en Haskell y aquí solo se muestra su respuesta,
 * con los mismos cuatro pasos del programa: normalizar, señales, reglas y riesgo.
 */
public class AnalizarActivity extends Activity {
    static final String EXTRA_TEXTO = "texto";
    static final String EXTRA_DESCONOCIDO = "desconocido";
    static final String EXTRA_FORANEA = "foranea";
    static final String EXTRA_VOZ = "voz";
    private static final int PEDIR_VOZ = 7;

    private EditText texto;
    private CheckBox chkDesconocido, chkForanea;
    private TextView estado;
    private LinearLayout resultado;
    private Button btnCompartir;
    private Haskell.Respuesta ultima;

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        setContentView(R.layout.activity_analizar);
        setTitle("Revisar con Haskell");
        ActionBar barra = getActionBar();
        if (barra != null) barra.setDisplayHomeAsUpEnabled(true);

        texto = findViewById(R.id.txt_mensaje);
        chkDesconocido = findViewById(R.id.chk_desconocido);
        chkForanea = findViewById(R.id.chk_foranea);
        estado = findViewById(R.id.txt_estado);
        resultado = findViewById(R.id.resultado);
        btnCompartir = findViewById(R.id.btn_compartir);

        findViewById(R.id.btn_analizar).setOnClickListener(v -> analizar());
        findViewById(R.id.btn_voz).setOnClickListener(v -> dictar());
        btnCompartir.setOnClickListener(v -> compartir());
        leer(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        leer(intent);
    }

    private void leer(Intent i) {
        if (i == null) return;
        chkDesconocido.setChecked(i.getBooleanExtra(EXTRA_DESCONOCIDO, false));
        chkForanea.setChecked(i.getBooleanExtra(EXTRA_FORANEA, false));
        String t = i.getStringExtra(EXTRA_TEXTO);
        if (t != null) texto.setText(t);
        if (i.getBooleanExtra(EXTRA_VOZ, false)) {
            i.removeExtra(EXTRA_VOZ);
            dictar();
        } else if (t != null && !t.trim().isEmpty()) {
            analizar();
        }
    }

    private void dictar() {
        Intent r = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        r.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        r.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX");
        r.putExtra(RecognizerIntent.EXTRA_PROMPT, "Cuenta lo que te dijeron en la llamada");
        try {
            startActivityForResult(r, PEDIR_VOZ);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Tu teléfono no tiene dictado por voz. Escríbelo en el cuadro.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int codigo, int res, Intent datos) {
        super.onActivityResult(codigo, res, datos);
        if (codigo != PEDIR_VOZ || res != RESULT_OK || datos == null) return;
        ArrayList<String> textos = datos.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (textos != null && !textos.isEmpty()) {
            texto.setText(textos.get(0));
            analizar();
        }
    }

    private void analizar() {
        String t = texto.getText().toString();
        boolean desconocido = chkDesconocido.isChecked();
        boolean foranea = chkForanea.isChecked();
        String lada = Telefono.miLada(this);
        estado.setText("Revisando con el motor en Haskell…");
        resultado.removeAllViews();
        btnCompartir.setVisibility(View.GONE);
        Haskell.HILO.execute(() -> {
            try {
                Haskell.Respuesta r = Haskell.analizar(t, "", false, lada, desconocido, foranea);
                runOnUiThread(() -> mostrar(r));
            } catch (IOException | RuntimeException e) {
                runOnUiThread(() -> estado.setText("No pude conectar con el motor en Haskell. Abre Termux, escribe "
                        + "detector-servidor y vuelve a intentarlo."));
            }
        });
    }

    private void mostrar(Haskell.Respuesta r) {
        ultima = r;
        estado.setText("Resultado calculado por tu programa en Haskell.");
        resultado.removeAllViews();

        TextView nivel = agregar(r.nivelTexto, 34, true, colorNivel(r.nivel));
        nivel.setTypeface(Typeface.DEFAULT_BOLD);
        JSONArray reglas = r.reglas();
        agregar(r.puntaje + (r.puntaje == 1 ? " punto, " : " puntos, ") + reglas.length()
                + (reglas.length() == 1 ? " regla cumplida" : " reglas cumplidas"), 16, false, R.color.texto);
        if (r.modalidad() != null) agregar(r.modalidad(), 16, false, R.color.texto2);

        titulo("Paso 1: normalizar");
        if (r.normalizado.isEmpty()) agregar("No hay texto para revisar.", 15, false, R.color.texto2);
        else mono(r.normalizado);

        titulo("Paso 2: señales de alerta");
        JSONArray senales = r.senales();
        if (senales.length() == 0) agregar("No encontré señales de alerta.", 15, false, R.color.texto2);
        for (int i = 0; i < senales.length(); i++) {
            JSONObject s = senales.optJSONObject(i);
            if (s == null) continue;
            agregar(s.optString("senal") + "  +" + s.optInt("peso"), 15, true, R.color.texto);
            agregar(s.optString("descripcion"), 15, false, R.color.texto);
            JSONArray p = s.optJSONArray("palabras");
            if (p != null && p.length() > 0) {
                List<String> ps = new ArrayList<>();
                for (int j = 0; j < p.length(); j++) ps.add(p.optString(j));
                agregar("Palabras: " + String.join(", ", ps), 14, false, R.color.texto2);
            } else if (s.optString("senal").equals("NumeroDesconocido") || s.optString("senal").equals("LadaForanea")) {
                agregar("Por el número que llamó o escribió", 14, false, R.color.texto2);
            }
        }

        titulo("Paso 3: reglas");
        if (reglas.length() == 0) agregar("No se cumple ninguna regla.", 15, false, R.color.texto2);
        for (int i = 0; i < reglas.length(); i++) {
            JSONObject g = reglas.optJSONObject(i);
            if (g == null) continue;
            agregar(g.optString("nombre") + ": " + g.optString("modalidad"), 15, true, R.color.texto);
            agregar("Por qué: " + g.optString("explicacion"), 15, false, R.color.texto2);
        }

        titulo("Paso 4: riesgo");
        agregar("Puntaje " + r.puntaje + " con " + reglas.length() + (reglas.length() == 1 ? " regla" : " reglas")
                + ": riesgo " + r.nivelTexto.toLowerCase() + ".", 15, false, R.color.texto);

        titulo("Qué hacer");
        List<String> consejos = r.consejos();
        for (int i = 0; i < consejos.size(); i++) agregar((i + 1) + ". " + consejos.get(i), 15, false, R.color.texto);

        titulo("Reporte del programa en Haskell");
        mono(r.reporte.trim());
        btnCompartir.setVisibility(View.VISIBLE);
    }

    private TextView agregar(String s, int sp, boolean negrita, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(getColor(color));
        if (negrita) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(3), 0, 0);
        resultado.addView(t);
        return t;
    }

    private void titulo(String s) {
        TextView t = agregar(s, 19, true, R.color.texto);
        t.setPadding(0, dp(18), 0, dp(2));
    }

    private void mono(String s) {
        TextView t = agregar(s, 13, false, R.color.texto);
        t.setTypeface(Typeface.MONOSPACE);
        t.setBackgroundResource(R.drawable.tarjeta);
        t.setPadding(dp(10), dp(8), dp(10), dp(8));
        t.setTextIsSelectable(true);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static int colorNivel(String nivel) {
        switch (nivel) {
            case "MuyAlto": return R.color.rojo;
            case "Alto": return R.color.naranja;
            case "Medio": return R.color.amarillo_oscuro;
            default: return R.color.verde;
        }
    }

    private void compartir() {
        if (ultima == null) return;
        Intent s = new Intent(Intent.ACTION_SEND);
        s.setType("text/plain");
        s.putExtra(Intent.EXTRA_TEXT, "Revisé este mensaje con el detector de estafas:\n" + ultima.reporte);
        startActivity(Intent.createChooser(s, "Compartir resultado"));
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
