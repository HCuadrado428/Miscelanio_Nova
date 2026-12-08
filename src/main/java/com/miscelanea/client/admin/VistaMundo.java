package com.miscelanea.client.admin;

import com.miscelanea.admin.Mundo;
import com.miscelanea.admin.Panel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** La sección Mundo, como una pantalla de opciones: botones para la hora (en dos columnas) y para el clima. */
public class VistaMundo extends VistaPanel {

    private static final int COLUMNA = 310, CLIMAS = 3;

    private final Button[] climas = new Button[CLIMAS];

    private int cx() {
        return x + (w - columna()) / 2;
    }

    private int columna() {
        return Math.min(w, COLUMNA);
    }

    private int yHoras() {
        return y + 20;
    }

    private int yClimas() {
        return yHoras() + 2 * (BOTON + HUECO) + 20;
    }

    /** La hora del día como en un reloj ("07:05"): el tic 0 del día son las seis de la mañana. */
    public static String hora(long tiempoDelDia) {
        long t = Math.floorMod(tiempoDelDia + 6000L, 24000L);
        int minuto = (int) (t * 1440L / 24000L);
        return String.format("%02d:%02d", minuto / 60, minuto % 60);
    }

    /** El clima que hace ahora, como lo cuentan los botones. */
    private static int climaAhora() {
        ClientLevel l = Minecraft.getInstance().level;
        return l == null ? -1 : l.isThundering() ? Mundo.TORMENTA : l.isRaining() ? Mundo.LLUVIA : Mundo.DESPEJADO;
    }

    @Override
    protected void iniciar() {
        int cx = cx(), cw = columna(), mitad = (cw - HUECO) / 2;
        for (int i = 0; i < Mundo.HORAS.length; i++) {
            int cual = i;
            Component texto = Component.translatable("panel.miscelanea.mundo.hora" + i).append(" (" + hora(Mundo.HORAS[i]) + ")");
            boton(cx + (i % 2) * (mitad + HUECO), yHoras() + (i / 2) * (BOTON + HUECO), i % 2 == 0 ? mitad : cw - mitad - HUECO, texto, null,
                    b -> PanelCliente.accion(Panel.MUNDO, "hora", buf -> buf.writeVarInt(cual)));
        }
        int tercio = (cw - 2 * HUECO) / 3;
        for (int i = 0; i < CLIMAS; i++) {
            int cual = i;
            climas[i] = boton(cx + i * (tercio + HUECO), yClimas(), i == CLIMAS - 1 ? cw - 2 * (tercio + HUECO) : tercio,
                    Component.translatable("panel.miscelanea.mundo.clima" + i), "panel.miscelanea.mundo.clima" + i + ".ayuda",
                    b -> PanelCliente.accion(Panel.MUNDO, "clima", buf -> buf.writeVarInt(cual)));
        }
    }

    @Override
    public void dibujar(GuiGraphics g, int mx, int my) {
        // el clima que hace ya, apagado (como la sección elegida arriba)
        int clima = climaAhora();
        for (int i = 0; i < CLIMAS; i++)
            if (climas[i] != null) climas[i].active = i != clima;

        ClientLevel l = Minecraft.getInstance().level;
        String hora = l == null ? "" : hora(l.getDayTime());
        PanelUi.rotuloCentrado(g, new ItemStack(Items.CLOCK), I18n.get("panel.miscelanea.mundo.hora") + " · " + I18n.get("panel.miscelanea.mundo.ahora", hora),
                x + w / 2, yHoras() - 14);
        ItemStack icono = new ItemStack(clima == Mundo.TORMENTA ? Items.LIGHTNING_ROD : clima == Mundo.LLUVIA ? Items.WATER_BUCKET : Items.SUNFLOWER);
        String ahora = clima < 0 ? "" : " · " + I18n.get("panel.miscelanea.mundo.ahora", I18n.get("panel.miscelanea.mundo.clima" + clima));
        PanelUi.rotuloCentrado(g, icono, I18n.get("panel.miscelanea.mundo.clima") + ahora, x + w / 2, yClimas() - 14);
        PanelUi.centrado(g, I18n.get("panel.miscelanea.mundo.nota"), x + w / 2, yClimas() + BOTON + 12, w, PanelUi.APAGADO);
    }
}
