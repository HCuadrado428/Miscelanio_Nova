package com.miscelanea.pociones;

import com.miscelanea.Miscelanea;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Lo único de las pociones que va por un paquete propio (el estado de cada criatura va por los datos sincronizados del
 * juego, ver {@link EstadoPociones}): la onda de una palmada para los que tienen ecolocalización. Del servidor al
 * cliente; el cliente no manda nada. Canal propio ({@code miscelanea:pociones}), como antes, para no tocar la numeración
 * de {@code ModNetwork}.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PocionesRed {

    private PocionesRed() {}

    /** Sube con cada cambio de paquetes: un cliente con otra versión no entra. */
    private static final String PROTOCOLO = "2";

    public static final SimpleChannel CANAL = NetworkRegistry.newSimpleChannel(new ResourceLocation(Miscelanea.MOD_ID, "pociones"),
            () -> PROTOCOLO, PROTOCOLO::equals, PROTOCOLO::equals);

    /** Por dónde sale. Solo se cambia en las pruebas. */
    public static BiConsumer<ServerPlayer, Onda> salida = (j, o) -> {
        if (j.connection != null) CANAL.send(PacketDistributor.PLAYER.with(() -> j), o);
    };

    /** Lo que hace el cliente con una onda (lo pone el cliente al arrancar). */
    public static java.util.function.Consumer<Onda> alRecibir = o -> {};

    @SubscribeEvent
    public static void preparar(FMLCommonSetupEvent e) {
        e.enqueueWork(() -> CANAL.messageBuilder(Onda.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Onda::escribir).decoder(Onda::leer).consumerMainThread(Onda::atender).add());
    }

    /** Una onda en (x, y, z) para ese jugador: fuerte (palmada) o normal. */
    public static void onda(ServerPlayer j, double x, double y, double z, boolean fuerte) {
        salida.accept(j, new Onda(x, y, z, fuerte));
    }

    /** La onda: dónde y si es fuerte. */
    public record Onda(double x, double y, double z, boolean fuerte) {
        void escribir(FriendlyByteBuf b) {
            b.writeDouble(x);
            b.writeDouble(y);
            b.writeDouble(z);
            b.writeBoolean(fuerte);
        }

        static Onda leer(FriendlyByteBuf b) {
            return new Onda(b.readDouble(), b.readDouble(), b.readDouble(), b.readBoolean());
        }

        void atender(Supplier<NetworkEvent.Context> c) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> alRecibir.accept(this));
        }
    }
}
