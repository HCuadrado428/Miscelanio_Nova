package com.miscelanea.movil;

import com.miscelanea.Miscelanea;
import com.miscelanea.base.CanalPacket;
import com.miscelanea.movil.red.MovilRed;
import com.miscelanea.network.ModNetwork;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * La pose de mirar el móvil (de Miscelánea, ahora por el canal del móvil nuevo): mientras alguien tiene el móvil abierto,
 * los que le ven le ven con el brazo levantado y el móvil delante de la cara. El cliente dice {@code pose/poner} (0 o 1);
 * el servidor se lo cuenta solo a quien ve a ese jugador ({@code pose/pose}: id de la entidad y la pose), y a quien
 * empieza a verle después. Sin móvil no hay pose: se quita sola en el repaso de cada segundo.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class PoseMovil {

    private PoseMovil() {}

    public static final String GRUPO = "pose";
    public static final int NADA = 0, MIRAR = 1;

    private static final Map<UUID, Integer> POSES = new HashMap<>();

    public static void registrar() {
        MovilRed.alRecibir(GRUPO, "poner", (j, b) -> poner(j, b.readByte()));
    }

    /** La pose de ese jugador ahora. */
    public static int de(UUID quien) {
        return POSES.getOrDefault(quien, NADA);
    }

    /** Ese jugador cambia de pose. @return si ha cambiado */
    public static boolean poner(ServerPlayer j, int modo) {
        if (modo != NADA && modo != MIRAR) return false;
        if (modo == MIRAR && !Movil.tieneMovil(j)) return false;
        Integer antes = modo == NADA ? POSES.remove(j.getUUID()) : POSES.put(j.getUUID(), modo);
        if ((antes == null ? NADA : antes) == modo) return false;
        contar(j, modo, PacketDistributor.TRACKING_ENTITY.with(() -> j));
        return true;
    }

    /** Se lo cuenta a quien toque (los que le ven, o uno que acaba de empezar a verle). */
    private static void contar(ServerPlayer j, int modo, PacketDistributor.PacketTarget a) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        b.writeVarInt(j.getId());
        b.writeByte(modo);
        byte[] datos = new byte[b.readableBytes()];
        b.readBytes(datos);
        ModNetwork.CHANNEL.send(a, new CanalPacket.AlCliente(MovilRed.CANAL.id, GRUPO, "pose", datos));
    }

    @SubscribeEvent
    public static void empiezaAVer(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof ServerPlayer otro && e.getEntity() instanceof ServerPlayer yo && de(otro.getUUID()) != NADA)
            contar(otro, de(otro.getUUID()), PacketDistributor.PLAYER.with(() -> yo));
    }

    @SubscribeEvent
    public static void tic(TickEvent.ServerTickEvent e) {
        MinecraftServer s = e.getServer();
        if (e.phase != TickEvent.Phase.END || s == null || POSES.isEmpty() || s.getTickCount() % 20 != 7) return;
        for (UUID u : POSES.keySet().toArray(new UUID[0])) {
            ServerPlayer j = s.getPlayerList().getPlayer(u);
            if (j == null) POSES.remove(u);
            else if (!Movil.tieneMovil(j)) poner(j, NADA);
        }
    }

    @SubscribeEvent
    public static void sale(PlayerEvent.PlayerLoggedOutEvent e) {
        POSES.remove(e.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void parado(ServerStoppedEvent e) {
        POSES.clear();
    }
}
