package com.miscelanea.client.movil;

import com.miscelanea.Miscelanea;
import com.miscelanea.client.banco.BancoCliente;
import com.miscelanea.client.movil.apps.AppsBase;
import com.miscelanea.client.movil.chats.ChatsCliente;
import com.miscelanea.client.movil.viejo.AnimMovil;
import com.miscelanea.client.movil.viejo.MovilManoLayer;
import com.miscelanea.client.movil.viejo.PuenteViejo;
import com.miscelanea.movil.MovilItem;
import com.miscelanea.movil.MovilRegistro;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Registros de cliente del móvil (bus del mod): la tecla, el color de la carcasa, la capa de la mano, la pose de
 * playerAnimator y lo que atiende cada app del móvil nuevo (y el puente con el de antes).
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MovilClienteMod {
    private MovilClienteMod() {}

    @SubscribeEvent
    public static void teclas(RegisterKeyMappingsEvent e) {
        e.register(MovilCliente.TECLA);
    }

    @SubscribeEvent
    public static void colores(RegisterColorHandlersEvent.Item e) {
        e.register((s, tinte) -> tinte == 0 ? 0xFF000000 | MovilItem.color(s) : -1, MovilRegistro.MOVIL.get());
    }

    @SubscribeEvent
    public static void capas(EntityRenderersEvent.AddLayers e) {
        for (String skin : e.getSkins()) {
            LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> r = e.getSkin(skin);
            if (r != null) r.addLayer(new MovilManoLayer(r));
            // el palo selfie (y el móvil en su punta) de quien se hace un selfie con palo
            if (r instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer pr) r.addLayer(com.miscelanea.client.movil.fotos.PaloSelfieCliente.capa(pr));
        }
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        // por encima de las de combate (1200) y por debajo de la ocarina (1350): el hueco que dejó el Pip-Boy
        dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                new ResourceLocation(Miscelanea.MOD_ID, "movil"), 1300, AnimMovil::new);
        e.enqueueWork(() -> {
            MovilCliente.registrar();
            CarasCliente.registrar();
            AppsBase.registrar();
            ChatsCliente.registrar();
            BancoCliente.registrar();
            com.miscelanea.client.movil.fotos.FotosCliente.registrar();
            com.miscelanea.client.movil.minegram.MinegramCliente.registrar();
            com.miscelanea.client.movil.mapa.MapaCliente.registrar();
            com.miscelanea.client.movil.voz.NotasVozCliente.registrar();
            com.miscelanea.client.movil.camaras.VistaCamaras.registrar();
            com.miscelanea.client.movil.marco.MarcoCliente.registrar();
            PuenteViejo.registrar();
        });
    }
}
