package mx.tecnm.detectorestafas;

import android.app.Notification;
import android.content.Context;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Lee las notificaciones de WhatsApp y de las apps de SMS y le pasa cada
 * mensaje a Haskell. Si Haskell responde riesgo ALTO o MUY ALTO, avisa.
 * El texto solo viaja a 127.0.0.1 (el servidor en Termux de este teléfono).
 */
public class LectorMensajes extends NotificationListenerService {

    private static final Set<String> APPS = new HashSet<>(Arrays.asList(
            "com.whatsapp", "com.whatsapp.w4b",
            "com.google.android.apps.messaging", "com.android.mms", "com.hihonor.mms",
            "com.huawei.message", "com.samsung.android.messaging", "com.oneplus.mms",
            "org.telegram.messenger", "com.facebook.orca"));

    /** Para no mandar dos veces el mismo mensaje (WhatsApp actualiza sus notificaciones). */
    private static final LinkedHashSet<Integer> VISTOS = new LinkedHashSet<>();

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            revisar(sbn);
        } catch (RuntimeException e) {
            // Una notificación rara no debe tumbar el servicio.
        }
    }

    private void revisar(StatusBarNotification sbn) {
        String app = sbn.getPackageName();
        if (app == null || app.equals(getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n == null || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || sbn.isOngoing()) return;
        if (!APPS.contains(app) && !Notification.CATEGORY_MESSAGE.equals(n.category)) return;

        Bundle ex = n.extras;
        if (ex == null) return;
        String quien = texto(ex.getCharSequence(Notification.EXTRA_TITLE));
        String mensaje = "";
        Parcelable[] mensajes = ex.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (mensajes != null && mensajes.length > 0 && mensajes[mensajes.length - 1] instanceof Bundle) {
            Bundle ultimo = (Bundle) mensajes[mensajes.length - 1];
            mensaje = texto(ultimo.getCharSequence("text"));
            String remitente = texto(ultimo.getCharSequence("sender"));
            if (!remitente.isEmpty()) quien = remitente;
        }
        if (mensaje.isEmpty()) mensaje = texto(ex.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (mensaje.isEmpty()) mensaje = texto(ex.getCharSequence(Notification.EXTRA_TEXT));
        if (mensaje.length() < 12) return;

        int huella = (app + "|" + quien + "|" + mensaje).hashCode();
        synchronized (VISTOS) {
            if (!VISTOS.add(huella)) return;
            if (VISTOS.size() > 200) VISTOS.remove(VISTOS.iterator().next());
        }

        Context c = getApplicationContext();
        String origen = nombreApp(app);
        String remitente = quien;
        String texto = mensaje;
        Haskell.HILO.execute(() -> preguntarAHaskell(c, origen, remitente, texto));
    }

    static void preguntarAHaskell(Context c, String origen, String quien, String texto) {
        boolean guardado = Telefono.enContactos(c, quien);
        try {
            Haskell.Respuesta r = Haskell.analizar(texto, quien, guardado, Telefono.miLada(c), null, null);
            if (r.rango() < 2) return;  // sin señales o riesgo bajo: no se guarda nada
            Historial.agregar(c, origen, quien, texto, r);
            if (r.rango() >= 3) Avisos.mensaje(c, origen, quien, texto, r);
        } catch (IOException | RuntimeException e) {
            Avisos.sinMotor(c);
        }
    }

    private static String texto(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    static String nombreApp(String paquete) {
        switch (paquete) {
            case "com.whatsapp": return "WhatsApp";
            case "com.whatsapp.w4b": return "WhatsApp Business";
            case "org.telegram.messenger": return "Telegram";
            case "com.facebook.orca": return "Messenger";
            default: return "SMS";
        }
    }
}
