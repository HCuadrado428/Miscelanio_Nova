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

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Puente hasta {@code nova-movil-2} y {@code nova-movil-3}: lo que aún hace el móvil de antes (llamadas, cámara, fotos,
 * Minegram, mapa y cámaras de vigilancia) se enchufa al móvil nuevo sin que este sepa nada de él.
 * <ul>
 *   <li>Cada app vieja sale en el inicio nuevo ({@link AppsViejas}); al tocarla se abre su pantalla de siempre, y al
 *       volver al inicio se vuelve al móvil nuevo.</li>
 *   <li>En la ficha de un contacto de la agenda nueva: llamar, videollamada, compartir la ubicación y su Minegram; en la
 *       cabecera de los chats entre dos, llamar.</li>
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

    private static AppCliente app(com.miscelanea.movil.AppMovil app, int icono, Supplier<Vista> vista) {
        return new AppCliente(app, icono, () -> new Puente(vista));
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
        AppsCliente.registrar(app(AppsViejas.CAMARA, Ui.APP_CAMARA, VistasFotos.Camara::new));
        AppsCliente.registrar(app(AppsViejas.FOTOS, Ui.APP_FOTOS, () -> new VistasFotos.Galeria(null)));
        AppsCliente.registrar(new AppCliente(AppsViejas.MINEGRAM, Ui.APP_MINEGRAM,
                () -> new Puente(() -> MovilCliente.minegram ? new VistasMinegram.Feed() : new VistasApps.Desactivada("app_minegram")),
                () -> MinegramCliente.noVistas));
        AppsCliente.registrar(app(AppsViejas.MAPA, Ui.APP_MAPA, VistasMapa.Mapa::new));
        AppsCliente.registrar(app(AppsViejas.CAMARAS, Ui.APP_CAMARAS, VistasCamaras.Camaras::new));

        // la ficha de un contacto: llamar, videollamada, ubicación y Minegram
        VistaContacto.registrarBoton(new VistaContacto.Boton(Ui.G_TELEFONO, com.miscelanea.client.movil.ui.Ui.ACENTO, "movil.miscelanea.llamar",
                c -> activa(AppsViejas.LLAMADAS), (m, c) -> llamar(c.id(), false)));
        VistaContacto.registrarBoton(new VistaContacto.Boton(Ui.G_VIDEO, com.miscelanea.client.movil.ui.Ui.AZUL, "movil.miscelanea.video",
                c -> activa(AppsViejas.LLAMADAS) && MovilCliente.videoServidor, (m, c) -> llamar(c.id(), true)));
        VistaContacto.registrarBoton(new VistaContacto.Boton(Ui.G_PIN, com.miscelanea.client.movil.ui.Ui.TEXTO, "movil.miscelanea.ubicacion",
                c -> activa(AppsViejas.MAPA) && MovilCliente.ubicacion, (m, c) -> abrir(new VistasMapa.Compartir(List.of(c.id()), c.nombre()))));
        VistaContacto.registrarBoton(new VistaContacto.Boton(Ui.G_FOTO, VistasMinegram.ROSA, "movil.miscelanea.app.minegram",
                c -> activa(AppsViejas.MINEGRAM) && MovilCliente.minegram, (m, c) -> abrir(new VistasMinegram.Perfil(c.id()))));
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
