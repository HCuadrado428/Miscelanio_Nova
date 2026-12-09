package com.miscelanea.client.movil.apps;

import com.miscelanea.Miscelanea;
import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.client.movil.Vista;
import com.miscelanea.client.movil.VistaInicio;
import com.miscelanea.client.movil.ui.Ui;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.apps.Ajustes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.ModList;

/**
 * La app Ajustes: el fondo de pantalla, el tono de llamada y el modo silencio (el tono de cada contacto se pone en su
 * ficha de la agenda), que guarda el servidor; y si los vídeos llevan el sonido del micro, que es de este ordenador
 * ({@link com.miscelanea.client.movil.OpcionesMovil}).
 */
public class VistaAjustes extends Vista {

    private static final int MINI_W = 26, MINI_H = 45, MINI_Y = ARRIBA + 20, TONO_Y = MINI_Y + MINI_H + 12, SILENCIO_Y = TONO_Y + 22, VIDEO_Y = SILENCIO_Y + 22;
    private static final String VERSION = ModList.get().getModContainerById(Miscelanea.MOD_ID)
            .map(m -> m.getModInfo().getVersion().toString()).orElse("?");

    /** El glifo del altavoz y el del micro. */
    private static final int G_ALTAVOZ = 41, G_MICRO = 27;

    private SoundInstance muestra;

    @Override
    public Component titulo() {
        return Component.translatable("movil.miscelanea.app.ajustes");
    }

    @Override
    public void alCerrar() {
        if (muestra != null) Minecraft.getInstance().getSoundManager().stop(muestra);
    }

    private static int miniX(int i) {
        return 8 + i * 30;
    }

    private static CompoundTag datos() {
        return MovilCliente.datos(Ajustes.APP.id());
    }

    private static void fila(GuiGraphics g, int y, boolean encima, int glifo, String texto, int ancho, int color) {
        Ui.redondo(g, 6, y, W - 12, 18, 4, encima ? 0xFF2A343E : Ui.TARJETA);
        Ui.glifo(g, glifo, 11, y + 5, Ui.TEXTO2);
        Ui.texto(g, Ui.cortar(texto, ancho), 23, y + 5, color);
    }

    @Override
    public void dibujar(GuiGraphics g, int mx, int my, float parcial) {
        Ui.texto(g, I18n.get("movil.miscelanea.ajustes.fondo"), 8, ARRIBA + 6, Ui.TEXTO2);
        int elegido = VistaInicio.fondoElegido();
        for (int i = 0; i < Ajustes.FONDOS; i++) {
            int x = miniX(i);
            boolean encima = Ui.dentro(mx, my, x, MINI_Y, MINI_W, MINI_H);
            if (i == elegido) Ui.redondo(g, x - 2, MINI_Y - 2, MINI_W + 4, MINI_H + 4, 3, Ui.ACENTO);
            else if (encima) Ui.redondo(g, x - 1, MINI_Y - 1, MINI_W + 2, MINI_H + 2, 2, Ui.TEXTO2);
            VistaInicio.dibujarFondo(g, i, x, MINI_Y, MINI_W, MINI_H);
        }

        // la campana dice que es el tono de llamada: el nombre del tono (que puede ser largo) se queda con todo el ancho
        String tono = I18n.get("movil.miscelanea.ajustes.tono" + Math.floorMod(datos().getInt(Ajustes.TONO), Ajustes.TONOS));
        fila(g, TONO_Y, Ui.dentro(mx, my, 6, TONO_Y, W - 12, 18), Ui.G_CAMPANA, tono, W - 34, Ui.AZUL);

        boolean silencio = datos().getBoolean(Ajustes.SILENCIO);
        fila(g, SILENCIO_Y, Ui.dentro(mx, my, 6, SILENCIO_Y, W - 12, 18), G_ALTAVOZ, I18n.get("movil.miscelanea.ajustes.silencio"), W - 60, Ui.TEXTO);
        Ui.interruptor(g, W - 34, SILENCIO_Y + 3, silencio);
        // los vídeos con el sonido del micro (es de este ordenador, no del servidor)
        boolean conSonido = com.miscelanea.client.movil.OpcionesMovil.videoConSonido();
        fila(g, VIDEO_Y, Ui.dentro(mx, my, 6, VIDEO_Y, W - 12, 18), G_MICRO, I18n.get("movil.miscelanea.ajustes.video_sonido"), W - 60, Ui.TEXTO);
        Ui.interruptor(g, W - 34, VIDEO_Y + 3, conSonido);
        Ui.miniCentrado(g, Ui.cortarMini(I18n.get(silencio ? "movil.miscelanea.ajustes.silencio_si" : "movil.miscelanea.ajustes.silencio_no"), W - 12),
                W / 2, VIDEO_Y + 23, Ui.TEXTO2);
        Ui.miniCentrado(g, Ui.cortarMini(I18n.get("movil.miscelanea.ajustes.tono_contacto"), W - 12), W / 2, VIDEO_Y + 33, Ui.TEXTO2);
        Ui.miniCentrado(g, Ui.cortarMini(I18n.get(conSonido ? "movil.miscelanea.ajustes.video_sonido_si" : "movil.miscelanea.ajustes.video_sonido_no"), W - 12),
                W / 2, VIDEO_Y + 43, Ui.TEXTO2);

        Ui.miniCentrado(g, "MISCELANEA · " + VERSION, W / 2, H - ABAJO - 12, 0xFF59636D);
    }

    @Override
    public boolean clic(double mx, double my, int boton) {
        for (int i = 0; i < Ajustes.FONDOS; i++)
            if (Ui.dentro(mx, my, miniX(i) - 2, MINI_Y - 2, MINI_W + 4, MINI_H + 4)) {
                final int cual = i;
                Ui.clic();
                MovilCliente.accion(Ajustes.APP.id(), "fondo", b -> b.writeVarInt(cual));
                return true;
            }
        if (Ui.dentro(mx, my, 6, TONO_Y, W - 12, 18)) {
            int nuevo = Math.floorMod(datos().getInt(Ajustes.TONO) + 1, Ajustes.TONOS);
            MovilCliente.accion(Ajustes.APP.id(), "tono", b -> b.writeVarInt(nuevo));
            var sm = Minecraft.getInstance().getSoundManager();
            if (muestra != null) sm.stop(muestra);
            muestra = SimpleSoundInstance.forUI(MovilRegistro.TONO[nuevo].get(), 1.0F, 0.8F);
            sm.play(muestra);
            return true;
        }
        if (Ui.dentro(mx, my, 6, SILENCIO_Y, W - 12, 18)) {
            Ui.clic();
            boolean quiero = !datos().getBoolean(Ajustes.SILENCIO);
            MovilCliente.accion(Ajustes.APP.id(), "silencio", b -> b.writeBoolean(quiero));
            return true;
        }
        if (Ui.dentro(mx, my, 6, VIDEO_Y, W - 12, 18)) {
            Ui.clic();
            com.miscelanea.client.movil.OpcionesMovil.ponerVideoConSonido(!com.miscelanea.client.movil.OpcionesMovil.videoConSonido());
            return true;
        }
        return false;
    }
}
