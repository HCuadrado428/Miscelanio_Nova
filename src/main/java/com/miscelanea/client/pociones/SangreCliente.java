package com.miscelanea.client.pociones;

import com.miscelanea.pociones.Pociones;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * Sed de sangre (el berserk de Doom) en el cliente de quien la lleva, como en Miscelánea: la pantalla teñida de rojo que
 * late con el corazón (un velo rojo leve y una viñeta roja que se cierra con cada latido; por fuera, otra casi granate).
 * Late a ~75 por minuto, nunca más de 2 veces por segundo y nunca llega a cero: sin destellos. El golpe de música al
 * ponerse lo toca el servidor ({@code PocionesEventos}).
 */
public final class SangreCliente {

    private SangreCliente() {}

    /** Si se dibuja ahora (para la prueba en el juego). */
    public static boolean activa() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && !p.isSpectator() && p.hasEffect(Pociones.SED_DE_SANGRE.efecto());
    }

    public static void hud(ForgeGui gui, GuiGraphics g, float pt, int w, int h) {
        if (!activa()) return;
        LocalPlayer p = Minecraft.getInstance().player;
        float t = p.tickCount + pt;
        // latido doble (bum-bum)
        float fase = (t % 16.0F) / 16.0F;
        float latido = Math.max(0.0F, Mth.sin(fase * Mth.PI * 2.0F)) * 0.7F + Math.max(0.0F, Mth.sin((fase - 0.22F) * Mth.PI * 2.0F)) * 0.3F;
        float k = 0.16F + 0.14F * latido;
        RenderSystem.enableBlend();
        g.fill(0, 0, w, h, (Math.round(k * 0.6F * 255) << 24) | 0x8A0006);
        RenderSystem.disableBlend();
        Vineta.dibujar(g, w, h, 0x9A0408, 0.55F + 0.35F * latido, 1.02F - 0.05F * latido);
        Vineta.dibujar(g, w, h, 0x2A0002, 0.45F + 0.2F * latido, 1.22F);
    }
}
