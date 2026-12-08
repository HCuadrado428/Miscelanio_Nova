package com.miscelanea.client.pociones;

import com.miscelanea.Miscelanea;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Las pociones en el cliente: solo dibujan, con el estado que reparte el servidor (tamaño, burbuja, espejismo,
 * fantasma, camaleón, huellas) y los efectos propios (ecolocalización, pantalla, controles). Cada clase se engancha sola
 * a sus eventos; aquí, lo que hay que hacer una vez al arrancar.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PocionesClienteMod {

    private PocionesClienteMod() {}

    @SubscribeEvent
    public static void preparar(FMLClientSetupEvent e) {
        EcoCliente.registrar();
    }

    /** Por debajo del HUD (la barra y lo demás se siguen viendo): la viñeta de la sed de sangre y el grano de la niebla. */
    @SubscribeEvent
    public static void capas(net.minecraftforge.client.event.RegisterGuiOverlaysEvent e) {
        e.registerBelowAll("pociones_sangre", SangreCliente::hud);
        e.registerBelowAll("pociones_niebla", NieblaCliente::hud);
    }
}
