package com.miscelanea.client.movil.viejo;

import com.miscelanea.client.movil.AppCliente;
import com.miscelanea.client.movil.AppsCliente;
import com.miscelanea.client.movil.CarasCliente;
import com.miscelanea.client.movil.chats.VistaChat;
import com.miscelanea.client.movil.chats.VistaContacto;
import com.miscelanea.movil.viejo.AppsViejas;
import com.miscelanea.movil.viejo.MovilRed;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Puente hasta {@code nova-movil-3}: lo que aún hace el móvil de antes (las llamadas y videollamadas) se enchufa al móvil
 * nuevo sin que este sepa nada de él.
 * <ul>
 *   <li>La app de las llamadas sale en el inicio nuevo ({@link AppsViejas}); al tocarla se abre su pantalla de siempre, y
 *       al volver al inicio se vuelve al móvil nuevo.</li>
 *   <li>En la ficha de un contacto de la agenda nueva: llamar y videollamada; en la cabecera de los chats entre dos,
 *       llamar.</li>
 *   <li>Con una llamada en marcha, el móvil se abre en ella; y mientras se mira el móvil nuevo, el jugador sujeta el
 *       móvil (la pose de siempre, que ven los demás).</li>
 * </ul>
 * La rama que rehaga cada cosa quita aquí su parte.
 */
public final class PuenteViejo {

    private PuenteViejo() {}

    /** Una vista del móvil nuevo que, al abrirse, cambia a la pantalla de antes con esa app. */
    private static final class Puente extends com.miscelanea.client.movil.Vista {
        private final Supplier<Vista> app;

        Puente(Supplier<Vista> app) {
            this.app = app;
        }

        @Override
        public void alAbrir() {
            MovilCliente.abrir(com.miscelanea.client.movil.MovilCliente.colorDelMovil(), app.get());
        }

        @Override
        public void dibujar(GuiGraphics g, int mx, int my, float parcial) {}
    }

    /** Abre la pantalla de antes en esa vista (desde una vista del móvil nuevo). */
    private static void abrir(Vista v) {
        MovilCliente.abrir(com.miscelanea.client.movil.MovilCliente.colorDelMovil(), v);
    }

    /** Llama (o hace una videollamada) a esa persona y enseña la pantalla de la llamada. */
    private static void llamar(UUID quien, boolean video) {
        if (VistasTelefono.faltaVoz() != null) {
            MovilCliente.aviso(net.minecraft.network.chat.Component.literal(VistasTelefono.faltaVoz()));
            return;
        }
        MovilCliente.llamar(quien, video);
        abrir(new VistasTelefono.Llamada());
    }

    public static void registrar() {
        AppsCliente.registrar(new AppCliente(AppsViejas.LLAMADAS, Ui.APP_LLAMAR, () -> new Puente(VistasTelefono.Telefono::new), MovilCliente::perdidas));

        // la ficha de un contacto: llamar y videollamada
        VistaContacto.registrarBoton(new VistaContacto.Boton(Ui.G_TELEFONO, com.miscelanea.client.movil.ui.Ui.ACENTO, "movil.miscelanea.llamar",
                c -> activa(AppsViejas.LLAMADAS), (m, c) -> llamar(c.id(), false)));
        VistaContacto.registrarBoton(new VistaContacto.Boton(Ui.G_VIDEO, com.miscelanea.client.movil.ui.Ui.AZUL, "movil.miscelanea.video",
                c -> activa(AppsViejas.LLAMADAS) && MovilCliente.videoServidor, (m, c) -> llamar(c.id(), true)));
        // en la cabecera de los chats entre dos: llamar
        VistaChat.registrarBotonPrivado(new VistaChat.BotonCabecera(Ui.G_TELEFONO, r -> activa(AppsViejas.LLAMADAS) && r.activo(),
                (m, r) -> llamar(r.quien(), false)));

        // con una llamada en marcha, el móvil se abre en ella
        com.miscelanea.client.movil.MovilCliente.desvio(color -> {
            if (MovilCliente.llEstado == MovilRed.LL_FIN) return null;
            MovilCliente.colorAbierto = color;
            return new com.miscelanea.client.movil.viejo.MovilScreen(new VistasTelefono.Llamada());
        });
        // mientras se mira el móvil nuevo, se sujeta el móvil (la pose de siempre); al guardarlo, como estuviera la llamada
        com.miscelanea.client.movil.MovilCliente.mientrasAbierto(() -> MovilCliente.pose(MovilRed.POSE_MIRAR));
        com.miscelanea.client.movil.MovilCliente.alCerrar(MovilCliente::cerrado);
        // sin foto de la cara mientras se sujeta el móvil
        CarasCliente.ocupado = () -> Minecraft.getInstance().player != null && MovilCliente.poseDe(Minecraft.getInstance().player) != MovilRed.POSE_NADA;
    }

    private static boolean activa(com.miscelanea.movil.AppMovil app) {
        return com.miscelanea.client.movil.MovilCliente.APPS_ACTIVAS.contains(app.id());
    }
}
