package com.miscelanea.admin;

import com.miscelanea.admin.eventos.carrera.Competiciones;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * El panel de admins (lo que viene de Nova 3): el registro de lo suyo (el cofre del tesoro) y, al preparar el mod, las
 * acciones de sus secciones. Se llama desde el constructor de {@code Miscelanea}. Las claves de configuración van en
 * {@link PanelConfig}; lo de cliente, en {@code client.admin.PanelCliente}.
 */
public final class PanelRegistro {

    private PanelRegistro() {}

    public static void registrar(IEventBus modBus) {
        Competiciones.registrarBloques(modBus);
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(Panel::registrar));
    }
}
