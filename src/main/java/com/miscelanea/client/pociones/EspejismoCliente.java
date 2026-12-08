package com.miscelanea.client.pociones;

import com.miscelanea.Miscelanea;
import com.miscelanea.pociones.EstadoPociones;
import com.miscelanea.pociones.Pociones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Espejismo en el cliente: a quién se parece cada jugador, según el estado que manda el servidor. La piel, el modelo y
 * la capa salen de la entrada del imitado en la lista de jugadores (la que usa el tabulador; {@code EspejismoPielMixin});
 * el nombre de encima de la cabeza (sin etiqueta de rango), de la misma. Uno mismo en primera persona no cambia (sus
 * manos siguen siendo suyas).
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT)
public final class EspejismoCliente {

    private EspejismoCliente() {}

    /** La entrada del jugador al que imita, o null si no imita a nadie (o no se conoce). */
    public static PlayerInfo imitado(AbstractClientPlayer j) {
        UUID otro = EstadoPociones.espejo(j);
        if (otro == null || !EstadoPociones.tiene(j, Pociones.ESPEJISMO)) return null;
        Minecraft mc = Minecraft.getInstance();
        if (j == mc.player && mc.options.getCameraType().isFirstPerson()) return null;
        ClientPacketListener c = mc.getConnection();
        return c == null ? null : c.getPlayerInfo(otro);
    }

    /**
     * Con qué nombre se busca la puntuación de debajo del nombre ({@code EspejismoPuntuacionMixin}): la del imitado si
     * imita a alguien (si no, la puntuación le delataría); si no, la suya.
     */
    public static String nombrePuntuacion(AbstractClientPlayer j, String suyo) {
        PlayerInfo otro = imitado(j);
        return otro == null ? suyo : otro.getProfile().getName();
    }

    /** El nombre que se le ve encima de la cabeza: el del imitado, sin etiqueta de rango (no se copia el rango). */
    @SubscribeEvent
    public static void nombre(RenderNameTagEvent e) {
        if (!(e.getEntity() instanceof AbstractClientPlayer j)) return;
        PlayerInfo otro = imitado(j);
        if (otro != null) e.setContent(Component.literal(otro.getProfile().getName()));
    }
}
