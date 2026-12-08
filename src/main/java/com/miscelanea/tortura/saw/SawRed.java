package com.miscelanea.tortura.saw;

import com.miscelanea.Miscelanea;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Canal de red propio de los juegos de Jigsaw ("miscelanea:saw"): no mueve la numeración de ModNetwork ni de los demás canales. */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SawRed {
    private static final String PROTOCOLO = "1";

    public static final SimpleChannel CANAL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Miscelanea.MOD_ID, "saw"),
            () -> PROTOCOLO, PROTOCOLO::equals, PROTOCOLO::equals);

    private SawRed() {}

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent e) {
        e.enqueueWork(() -> {
            int id = 0;
            CANAL.messageBuilder(SawEstadoPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                    .encoder(SawEstadoPacket::encode).decoder(SawEstadoPacket::new).consumerMainThread(SawEstadoPacket::handle).add();
            CANAL.messageBuilder(SawManosPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                    .encoder(SawManosPacket::encode).decoder(SawManosPacket::new).consumerMainThread(com.miscelanea.base.FiltroRed.filtrar(SawManosPacket::handle)).add();
        });
    }

    public static void a(ServerPlayer p, Object msg) {
        if (p.connection != null) CANAL.send(PacketDistributor.PLAYER.with(() -> p), msg);
    }

    /** A quien ve a la entidad y a ella misma. */
    public static void alrededor(LivingEntity e, Object msg) {
        CANAL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> e), msg);
    }
}
