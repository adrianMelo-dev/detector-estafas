package mx.tecnm.detectorestafas;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.util.List;

/** Notificaciones. El contenido sale de la respuesta de Haskell. */
final class Avisos {
    private Avisos() { }

    static final String CANAL_LLAMADAS = "llamadas";
    static final String CANAL_MENSAJES = "mensajes";
    static final String CANAL_MOTOR = "motor";
    private static final int ID_LLAMADA = 1;
    private static final int ID_MOTOR = 2;

    static void crearCanales(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel llamadas = new NotificationChannel(CANAL_LLAMADAS, "Llamadas de números desconocidos", NotificationManager.IMPORTANCE_HIGH);
        llamadas.setDescription("Aviso cuando te llama un número que no tienes guardado.");
        NotificationChannel mensajes = new NotificationChannel(CANAL_MENSAJES, "Mensajes sospechosos", NotificationManager.IMPORTANCE_HIGH);
        mensajes.setDescription("Aviso cuando un mensaje de WhatsApp o SMS parece estafa.");
        NotificationChannel motor = new NotificationChannel(CANAL_MOTOR, "Motor en Haskell", NotificationManager.IMPORTANCE_DEFAULT);
        motor.setDescription("Aviso cuando el servidor en Termux está apagado.");
        nm.createNotificationChannel(llamadas);
        nm.createNotificationChannel(mensajes);
        nm.createNotificationChannel(motor);
    }

    /** Abre la app en la pantalla de revisar. Con texto, Haskell lo analiza de una vez. */
    static Intent abrirAnalisis(Context c, String texto, boolean desconocido, boolean foranea, boolean voz) {
        Intent i = new Intent(c, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (texto != null) i.putExtra(MainActivity.EXTRA_TEXTO, texto);
        i.putExtra(MainActivity.EXTRA_DESCONOCIDO, desconocido);
        i.putExtra(MainActivity.EXTRA_FORANEA, foranea);
        i.putExtra(MainActivity.EXTRA_VOZ, voz);
        i.putExtra(MainActivity.EXTRA_ANALIZAR, texto != null && !voz);
        return i;
    }

    private static PendingIntent pendiente(Context c, int codigo, Intent i) {
        return PendingIntent.getActivity(c, codigo, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void publicar(Context c, int id, Notification n) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(id, n);
    }

    /** Aviso mientras suena una llamada que Haskell marcó como de número desconocido. */
    static void llamada(Context c, String numero, Haskell.Respuesta r) {
        crearCanales(c);
        String detalle = Telefono.mostrar(numero)
                + ("otro país".equals(r.lada) ? ", de otro país"
                : r.foranea ? ", lada " + r.lada + " (otra ciudad)"
                : ", no lo tienes guardado");
        String cuerpo = detalle + ". Riesgo " + r.nivelTexto.toLowerCase() + " (" + r.puntaje + " puntos)."
                + "\nSi te piden dinero, datos de tu tarjeta o un código, cuelga y verifica por tu cuenta."
                + "\nAl colgar, toca aquí y cuenta lo que te dijeron para que Haskell lo revise.";
        Notification n = new Notification.Builder(c, CANAL_LLAMADAS)
                .setSmallIcon(R.drawable.ic_aviso)
                .setColor(c.getColor(R.color.violeta))
                .setContentTitle("Ojo: llamada de número desconocido")
                .setContentText(detalle)
                .setStyle(new Notification.BigTextStyle().bigText(cuerpo))
                .setAutoCancel(true)
                .setContentIntent(pendiente(c, 100, abrirAnalisis(c, null, true, r.foranea, true)))
                .build();
        publicar(c, ID_LLAMADA, n);
    }

    /** Aviso cuando Haskell da riesgo ALTO o MUY ALTO para un mensaje. */
    static void mensaje(Context c, String origen, String quien, String texto, Haskell.Respuesta r) {
        crearCanales(c);
        String tipo = r.modalidad();
        List<String> consejos = r.consejos();
        String titulo = "Posible estafa: riesgo " + r.nivelTexto.toLowerCase();
        String linea = (tipo != null ? tipo : "Mensaje con señales de estafa") + ". " + origen
                + (quien != null && !quien.isEmpty() ? ", de " + quien : "") + ".";
        String cuerpo = linea + "\n" + (consejos.isEmpty() ? "" : consejos.get(0)) + "\nToca para ver por qué.";
        int id = (origen + quien + texto).hashCode();
        Notification n = new Notification.Builder(c, CANAL_MENSAJES)
                .setSmallIcon(R.drawable.ic_aviso)
                .setColor(c.getColor(r.rango() >= 4 ? R.color.rojo : R.color.naranja))
                .setContentTitle(titulo)
                .setContentText(linea)
                .setStyle(new Notification.BigTextStyle().bigText(cuerpo))
                .setAutoCancel(true)
                .setContentIntent(pendiente(c, id, abrirAnalisis(c, texto, r.desconocido, r.foranea, false)))
                .build();
        publicar(c, id, n);
    }

    /** El servidor en Termux no contesta. Avisa como máximo una vez cada 10 minutos. */
    static void sinMotor(Context c) {
        long ahora = System.currentTimeMillis();
        if (ahora - Telefono.prefs(c).getLong("aviso_motor", 0) < 10 * 60 * 1000L) return;
        Telefono.prefs(c).edit().putLong("aviso_motor", ahora).apply();
        crearCanales(c);
        Intent abrir = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Notification n = new Notification.Builder(c, CANAL_MOTOR)
                .setSmallIcon(R.drawable.ic_aviso)
                .setColor(c.getColor(R.color.violeta))
                .setContentTitle("El motor en Haskell está apagado")
                .setContentText("Abre Termux y escribe: detector-servidor")
                .setAutoCancel(true)
                .setContentIntent(pendiente(c, 200, abrir))
                .build();
        publicar(c, ID_MOTOR, n);
    }
}
