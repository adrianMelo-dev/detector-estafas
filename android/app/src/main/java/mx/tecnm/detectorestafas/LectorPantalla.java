package mx.tecnm.detectorestafas;

import android.accessibilityservice.AccessibilityButtonController;
import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Lector de pantalla (servicio de accesibilidad). Sirve para lo que las
 * notificaciones no alcanzan: cuando el chat ya está abierto, WhatsApp no
 * manda notificación.
 *
 * Con el botón de accesibilidad lee los mensajes que se ven en el chat abierto
 * y se los pasa a Haskell. En modo automático revisa cada mensaje nuevo que
 * aparece en un chat abierto. El resultado sale en una franja arriba de la
 * pantalla. Aquí tampoco se decide nada: todo lo responde detector-api.
 */
public class LectorPantalla extends AccessibilityService {

    private static final Set<String> CHATS = new HashSet<>(Arrays.asList(
            "com.whatsapp", "com.whatsapp.w4b",
            "com.google.android.apps.messaging", "com.android.mms", "com.hihonor.mms",
            "com.huawei.message", "com.samsung.android.messaging", "com.oneplus.mms",
            "org.telegram.messenger", "com.facebook.orca"));

    private static final int TINTA = 0xFF17122B;
    private static final long ESPERA_MS = 1200;
    private static final long FRANJA_MS = 15000;

    private final Handler principal = new Handler(Looper.getMainLooper());
    private final LinkedHashSet<Integer> vistos = new LinkedHashSet<>();
    private final Runnable revisarAuto = this::revisarAuto;
    private final Runnable quitar = this::quitarFranja;
    private AccessibilityButtonController.AccessibilityButtonCallback boton;
    private WindowManager ventanas;
    private View franja;
    private Typeface titulos;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        ventanas = getSystemService(WindowManager.class);
        try {
            titulos = Typeface.createFromAsset(getAssets(), "ui/fonts/ArchivoBlack-Regular.ttf");
        } catch (RuntimeException e) {
            titulos = Typeface.DEFAULT_BOLD;
        }
        boton = new AccessibilityButtonController.AccessibilityButtonCallback() {
            @Override
            public void onClicked(AccessibilityButtonController controlador) {
                revisarAhora();
            }
        };
        getAccessibilityButtonController().registerAccessibilityButtonCallback(boton, principal);
    }

    @Override
    public boolean onUnbind(Intent i) {
        if (boton != null) getAccessibilityButtonController().unregisterAccessibilityButtonCallback(boton);
        principal.removeCallbacksAndMessages(null);
        quitarFranja();
        return super.onUnbind(i);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        CharSequence p = e.getPackageName();
        if (p == null || !CHATS.contains(p.toString())) return;
        if (!Telefono.autoPantalla(this)) return;
        // WhatsApp manda muchos eventos seguidos; se espera a que se calme.
        principal.removeCallbacks(revisarAuto);
        principal.postDelayed(revisarAuto, ESPERA_MS);
    }

    @Override
    public void onInterrupt() {
        principal.removeCallbacks(revisarAuto);
    }

    // ---------------- leer el chat ----------------

    private static final class Chat {
        String app = "";
        String quien = "";
        final List<String> mensajes = new ArrayList<>();
    }

    private Chat leerChat() {
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        if (raiz == null) return null;
        Chat chat = new Chat();
        chat.app = texto(raiz.getPackageName());
        if (chat.app.startsWith("com.whatsapp")) {
            for (AccessibilityNodeInfo n : raiz.findAccessibilityNodeInfosByViewId(chat.app + ":id/message_text")) {
                agregar(chat.mensajes, n.getText());
            }
            List<AccessibilityNodeInfo> t = raiz.findAccessibilityNodeInfosByViewId(chat.app + ":id/conversation_contact_name");
            if (!t.isEmpty()) chat.quien = texto(t.get(0).getText());
        }
        if (chat.mensajes.isEmpty()) recorrer(raiz, chat.mensajes, 0, new int[]{0});
        return chat;
    }

    /** Respaldo si la app no tiene los identificadores de WhatsApp: junta los textos largos que se ven. */
    private static void recorrer(AccessibilityNodeInfo n, List<String> salida, int nivel, int[] contados) {
        if (n == null || nivel > 40 || contados[0]++ > 600) return;
        if (!n.isEditable() && n.isVisibleToUser()) agregar(salida, n.getText());
        for (int i = 0; i < n.getChildCount(); i++) recorrer(n.getChild(i), salida, nivel + 1, contados);
    }

    private static void agregar(List<String> salida, CharSequence cs) {
        String t = texto(cs);
        if (t.length() >= 12) salida.add(t);
    }

    private static String texto(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    /** Botón de accesibilidad: revisa los últimos mensajes que se ven en pantalla. */
    private void revisarAhora() {
        Chat chat = leerChat();
        if (chat == null || chat.mensajes.isEmpty()) {
            mostrarFranja(0xFFFFD23F, "Abre un chat", "No encontré mensajes en la pantalla. Abre la conversación y vuelve a tocar el botón.", null);
            return;
        }
        List<String> m = chat.mensajes;
        String texto = String.join("\n", m.subList(Math.max(0, m.size() - 8), m.size()));
        mostrarFranja(0xFF6A4CFF, "λ Haskell está revisando…", "Leí " + Math.min(8, m.size()) + " mensajes de la pantalla.", null);
        analizar(chat, texto, true);
    }

    /** Modo automático: revisa el último mensaje del chat abierto si es nuevo. */
    private void revisarAuto() {
        Chat chat = leerChat();
        if (chat == null || chat.mensajes.isEmpty() || !CHATS.contains(chat.app)) return;
        String ultimo = chat.mensajes.get(chat.mensajes.size() - 1);
        int huella = (chat.app + "|" + chat.quien + "|" + ultimo).hashCode();
        synchronized (vistos) {
            if (!vistos.add(huella)) return;
            if (vistos.size() > 300) vistos.remove(vistos.iterator().next());
        }
        analizar(chat, ultimo, false);
    }

    private void analizar(Chat chat, String texto, boolean manual) {
        Context c = getApplicationContext();
        String origen = "Pantalla · " + LectorMensajes.nombreApp(chat.app);
        Haskell.HILO.execute(() -> {
            boolean guardado = Telefono.enContactos(c, chat.quien);
            try {
                Haskell.Respuesta r = Haskell.analizar(texto, chat.quien, guardado, Telefono.miLada(c), null, null);
                if (r.rango() >= 2) Historial.agregar(c, origen, chat.quien, texto, r);
                if (manual || r.rango() >= 3) principal.post(() -> mostrarResultado(r, texto));
            } catch (IOException | RuntimeException e) {
                if (manual) {
                    principal.post(() -> mostrarFranja(0xFFFF3B5C, "Motor apagado",
                            "Haskell no contesta. Prende detector-api y vuelve a intentar.", null));
                } else {
                    Avisos.sinMotor(c);
                }
            }
        });
    }

    // ---------------- franja arriba de la pantalla ----------------

    private void mostrarResultado(Haskell.Respuesta r, String texto) {
        int color;
        switch (r.rango()) {
            case 4: color = 0xFFFF3B5C; break;
            case 3: color = 0xFFFF8A1F; break;
            case 2: color = 0xFFFFD23F; break;
            default: color = 0xFF19C2A0; break;
        }
        String tipo = r.modalidad();
        String detalle = (tipo != null ? tipo + "." : r.rango() == 0 ? "Haskell no encontró señales de estafa." : "Tiene señales de alerta, pero ninguna regla se cumple.")
                + " " + r.puntaje + (r.puntaje == 1 ? " punto." : " puntos.");
        Intent ver = Avisos.abrirAnalisis(this, texto, r.desconocido, r.foranea, false);
        mostrarFranja(color, "Riesgo " + r.nivelTexto, detalle, ver);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private void mostrarFranja(int fondo, String titulo, String detalle, Intent ver) {
        quitarFranja();
        if (ventanas == null) return;
        boolean oscuro = fondo == 0xFFFF3B5C || fondo == 0xFF6A4CFF;
        int letra = oscuro ? Color.WHITE : TINTA;

        GradientDrawable sombra = new GradientDrawable();
        sombra.setColor(TINTA);
        sombra.setCornerRadius(dp(20));
        GradientDrawable cara = new GradientDrawable();
        cara.setColor(fondo);
        cara.setCornerRadius(dp(20));
        cara.setStroke(dp(3), TINTA);
        LayerDrawable caja = new LayerDrawable(new android.graphics.drawable.Drawable[]{sombra, cara});
        caja.setLayerInset(0, dp(5), dp(5), 0, 0);
        caja.setLayerInset(1, 0, 0, dp(5), dp(5));

        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setBackground(caja);
        v.setPadding(dp(18), dp(14), dp(23), dp(19));

        TextView marca = new TextView(this);
        marca.setText("λ Detector de estafas · Haskell");
        marca.setTextColor(letra);
        marca.setAlpha(0.8f);
        marca.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        marca.setTypeface(Typeface.DEFAULT_BOLD);
        v.addView(marca);

        TextView t = new TextView(this);
        t.setText(titulo);
        t.setTextColor(letra);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23);
        t.setTypeface(titulos);
        t.setPadding(0, dp(2), 0, dp(2));
        v.addView(t);

        TextView d = new TextView(this);
        d.setText(detalle);
        d.setTextColor(letra);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        v.addView(d);

        LinearLayout botones = new LinearLayout(this);
        botones.setOrientation(LinearLayout.HORIZONTAL);
        botones.setPadding(0, dp(12), 0, 0);
        if (ver != null) {
            botones.addView(botonFranja("Ver por qué", Color.WHITE, TINTA, x -> {
                quitarFranja();
                startActivity(ver);
            }));
        }
        botones.addView(botonFranja("Cerrar", Color.TRANSPARENT, letra, x -> quitarFranja()));
        v.addView(botones);

        LinearLayout marco = new LinearLayout(this);
        marco.setPadding(dp(12), dp(34), dp(12), 0);
        marco.addView(v, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP;
        try {
            ventanas.addView(marco, lp);
            franja = marco;
            principal.postDelayed(quitar, FRANJA_MS);
        } catch (RuntimeException e) {
            franja = null;
        }
    }

    private TextView botonFranja(String texto, int relleno, int letra, View.OnClickListener accion) {
        TextView b = new TextView(this);
        b.setText(texto);
        b.setTextColor(letra);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(44));
        b.setPadding(dp(18), 0, dp(18), 0);
        GradientDrawable f = new GradientDrawable();
        f.setColor(relleno);
        f.setCornerRadius(dp(22));
        f.setStroke(dp(2.5f), letra == Color.WHITE ? Color.WHITE : TINTA);
        b.setBackground(f);
        b.setOnClickListener(accion);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(10));
        b.setLayoutParams(lp);
        return b;
    }

    private void quitarFranja() {
        principal.removeCallbacks(quitar);
        if (franja != null && ventanas != null) {
            try {
                ventanas.removeView(franja);
            } catch (RuntimeException ignorada) {
                // ya no estaba
            }
        }
        franja = null;
    }
}
