package mx.tecnm.detectorestafas;

import android.content.Context;
import android.net.Uri;
import android.telecom.Call;
import android.telecom.CallScreeningService;

import java.io.IOException;

/**
 * Se entera de cada llamada entrante antes de que contestes. Android no deja
 * que una app escuche el audio de la llamada, así que solo manda a Haskell el
 * número y si está en tus contactos. Nunca bloquea la llamada.
 */
public class FiltroLlamadas extends CallScreeningService {

    @Override
    public void onScreenCall(Call.Details detalles) {
        respondToCall(detalles, new CallResponse.Builder().build());
        if (detalles.getCallDirection() != Call.Details.DIRECTION_INCOMING) return;
        Uri h = detalles.getHandle();
        String numero = h == null ? "" : h.getSchemeSpecificPart();
        Context app = getApplicationContext();
        Haskell.HILO.execute(() -> revisar(app, numero));
    }

    static void revisar(Context c, String numero) {
        boolean guardado = Telefono.enContactos(c, numero);
        try {
            Haskell.Respuesta r = Haskell.analizar("", numero == null || numero.isEmpty() ? "privado" : numero,
                    guardado, Telefono.miLada(c), null, null);
            if (!r.desconocido) return;
            Telefono.guardarUltimaLlamada(c, numero, r.foranea);
            Historial.agregar(c, "Llamada", Telefono.mostrar(numero), "", r);
            Avisos.llamada(c, numero, r);
        } catch (IOException | RuntimeException e) {
            Avisos.sinMotor(c);
        }
    }
}
