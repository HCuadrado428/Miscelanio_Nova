package com.miscelanea.client.movil.apps;

import com.miscelanea.client.movil.AppCliente;
import com.miscelanea.client.movil.AppsCliente;
import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.client.movil.ui.Ui;
import com.miscelanea.movil.apps.Ajustes;
import com.miscelanea.movil.apps.Reloj;
import com.miscelanea.movil.linterna.Linterna;

/** Las apps que vienen con el móvil, en el cliente. Una app nueva se registra igual desde su propio sistema. */
public final class AppsBase {

    private AppsBase() {}

    public static void registrar() {
        AppsCliente.registrar(new AppCliente(Reloj.APP, Ui.APP_RELOJ, VistaReloj::new));
        AppsCliente.registrar(new AppCliente(Linterna.APP, Ui.APP_LINTERNA, VistaLinterna::new));
        AppsCliente.registrar(new AppCliente(Ajustes.APP, Ui.APP_AJUSTES, VistaAjustes::new));

        MovilCliente.alRecibir(Linterna.APP.id(), "estado", b -> VistaLinterna.encendida = b.readBoolean());
        MovilCliente.alRecibir(Linterna.APP.id(), "haz", b -> {
            int quien = b.readVarInt();
            if (b.readBoolean()) LinternaHaz.HACES.add(quien);
            else LinternaHaz.HACES.remove(quien);
        });
        MovilCliente.alSalir(() -> {
            VistaLinterna.encendida = false;
            LinternaHaz.HACES.clear();
        });
    }
}
