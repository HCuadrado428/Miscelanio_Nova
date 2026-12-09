package com.miscelanea.client;

import com.miscelanea.Miscelanea;
import com.miscelanea.admin.Etiquetas;
import com.miscelanea.client.pociones.VistaPociones;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * La parte de cliente de {@code Enchufes}: el vanish de los admins (lo que el servidor le ha dicho a este cliente en
 * {@link Etiquetas}) en lo que dibujan las pociones. Quien ve el vanish ve los nombres del fantasma y el camaleón; para
 * quien no lo ve, la visión térmica, las huellas y la niebla contagiada no delatan a quien está en vanish.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class EnchufesCliente {

    private EnchufesCliente() {}

    @SubscribeEvent
    public static void preparar(FMLClientSetupEvent e) {
        enchufar();
        // nova-panel-2: las secciones Moderar, Móvil y Reportes del panel y la app Ayuda del móvil
        e.enqueueWork(() -> {
            com.miscelanea.client.admin.moderar.ModeracionCliente.registrar();
            com.miscelanea.client.admin.reportes.ReportesCliente.registrar();
        });
    }

    private static boolean hecho;

    public static synchronized void enchufar() {
        if (hecho) return;
        hecho = true;
        VistaPociones.veVanish = () -> Etiquetas.clienteVeVanish;
        VistaPociones.ocultaPorVanish = EnchufesCliente::ocultaPorVanish;
    }

    /** Si para este cliente esa entidad es alguien en vanish que no tiene que ver. */
    public static boolean ocultaPorVanish(Entity e) {
        return e instanceof Player && !Etiquetas.clienteVeVanish && Etiquetas.CLIENTE_VANISH.contains(e.getUUID());
    }
}
