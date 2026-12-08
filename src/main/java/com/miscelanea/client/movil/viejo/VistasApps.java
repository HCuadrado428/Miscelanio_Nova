package com.miscelanea.client.movil.viejo;

import com.miscelanea.Miscelanea;
import com.miscelanea.movil.MovilRegistro;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/**
 * Lo que queda de las apps sencillas del móvil de antes: el fondo y el aviso de app desactivada. El inicio, el reloj, la
 * linterna y los ajustes son ya los del móvil nuevo ({@code com.miscelanea.client.movil}).
 */
public final class VistasApps {
    private VistasApps() {}

    public static final int FONDOS = 4;

    public static ResourceLocation fondoTex(int i) {
        return new ResourceLocation(Miscelanea.MOD_ID, "textures/gui/movil/fondo_" + Math.floorMod(i, FONDOS) + ".png");
    }

    public static void interruptor(GuiGraphics g, int x, int y, boolean on) {
        Ui.redondo(g, x, y, 20, 11, 5, on ? Ui.ACENTO : 0xFF3A434D);
        Ui.circulo(g, on ? x + 14 : x + 5, y + 5, 4, 0xFFFFFFFF);
    }

    /** Una app que el servidor tiene desactivada. */
    public static final class Desactivada extends Vista {
        private final String app;

        public Desactivada(String app) {
            this.app = app;
        }

        @Override
        public void dibujar(GuiGraphics g, int mx, int my, float pt) {
            fondo(g);
            Ui.centrado(g, t("app_desactivada"), W / 2, H / 2 - 4, Ui.TEXTO2);
            cabecera(g, t(app), mx, my);
        }

        @Override
        public boolean clic(double x, double y) {
            return clicAtras(x, y);
        }
    }
}
