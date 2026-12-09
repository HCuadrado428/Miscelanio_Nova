package com.miscelanea.client.movil.fotos;

import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.movil.fotos.Fotos;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * El fogonazo del flash de otro que te hace una foto de frente (lo decide el servidor, {@code movil.fotos.Flash}): la
 * pantalla se pone blanca del todo un instante y se va apagando, como en la cámara de Miscelánea.
 */
public final class Deslumbre {

    private Deslumbre() {}

    /** Lo que dura el blanco del todo y lo que tarda en irse (ms). */
    public static final long BLANCO_MS = 120L, DURA_MS = 900L;

    private static long cuando;
    private static float fuerza;
    /** Cuántos fogonazos han llegado (para la prueba en el juego). */
    public static int recibidos;

    static void registrar() {
        MovilCliente.alRecibir(Fotos.CAMARA.id(), "deslumbrar", b -> deslumbrar(b.readFloat()));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, RenderGuiEvent.Post.class, e -> dibujar(e.getGuiGraphics()));
        MovilCliente.alSalir(() -> cuando = 0);
    }

    /** Llega un fogonazo (también lo usa la prueba en el juego). */
    public static void deslumbrar(float f) {
        if (Float.isNaN(f)) return;
        cuando = Util.getMillis();
        fuerza = Math.max(0.1F, Math.min(1F, f));
        recibidos++;
    }

    /** Lo opaco que está ahora el blanco (0 a 1). */
    public static float ahora() {
        long t = Util.getMillis() - cuando;
        if (cuando == 0 || t >= DURA_MS) return 0;
        return t < BLANCO_MS ? fuerza : fuerza * (1 - (t - BLANCO_MS) / (float) (DURA_MS - BLANCO_MS));
    }

    private static void dibujar(GuiGraphics g) {
        float a = ahora();
        if (a <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        int al = (int) (Math.max(0, Math.min(1, a)) * 245);
        g.fill(0, 0, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), (al << 24) | 0xFFFFF4);
    }
}
