package com.miscelanea.client.movil.chats;

import com.miscelanea.client.movil.ui.Ui;
import com.miscelanea.Miscelanea;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * El aviso de mensaje nuevo: un cartelito que baja desde arriba en la pantalla del juego, con quién escribe y el
 * principio del mensaje. Sale cuando llega un mensaje y no se está mirando ese chat.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT)
public final class AvisoChat {

    private AvisoChat() {}

    private static final int ANCHO = 156, ALTO = 28, DURACION = 100, ENTRADA = 6;

    private static String titulo = "", texto = "";
    /** El icono de la app que avisa ({@code Ui.APP_*}). */
    private static int icono = Ui.APP_CHATS;
    /** Los tics que le quedan a la vista (0 = no hay aviso). */
    private static int tics;

    public static void mostrar(String quien, String que) {
        mostrar(Ui.APP_CHATS, quien, que);
    }

    /** El mismo cartel para otra app del móvil (el banco, cuando llega un Bizum), con su icono. */
    public static void mostrar(int app, String quien, String que) {
        icono = app;
        titulo = quien;
        texto = que;
        // si ya había uno a la vista, el nuevo lo sustituye sin volver a bajar
        tics = tics > ENTRADA && tics <= DURACION - ENTRADA ? DURACION - ENTRADA : DURACION;
    }

    /** Si hay un aviso a la vista. */
    public static boolean visible() {
        return tics > 0;
    }

    @SubscribeEvent
    public static void tic(TickEvent.ClientTickEvent e) {
        if (e.phase == TickEvent.Phase.END && tics > 0 && !Minecraft.getInstance().isPaused()) tics--;
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post e) {
        dibujar(e.getGuiGraphics());
    }

    private static void dibujar(GuiGraphics g) {
        if (tics <= 0 || Minecraft.getInstance().options.hideGui) return;
        int edad = DURACION - tics;
        float fuera = edad < ENTRADA ? 1F - edad / (float) ENTRADA : tics < ENTRADA ? 1F - tics / (float) ENTRADA : 0F;
        int x = (g.guiWidth() - ANCHO) / 2, y = 5 - Math.round(fuera * (ALTO + 6));
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        Ui.redondo(g, x - 1, y - 1, ANCHO + 2, ALTO + 2, 7, 0xFF2E3944);
        Ui.redondo(g, x, y, ANCHO, ALTO, 6, 0xFF151B22);
        Ui.icono(g, icono, x + 2, y + 2);
        Ui.texto(g, Ui.cortar(titulo, ANCHO - 36), x + 31, y + 5, Ui.BLANCO);
        Ui.texto(g, Ui.cortar(texto, ANCHO - 36), x + 31, y + 16, Ui.TEXTO2);
        g.pose().popPose();
    }
}
