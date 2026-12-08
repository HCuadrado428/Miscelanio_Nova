package com.miscelanea.pruebas;

import com.miscelanea.base.CanalPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

/** Piezas para las pruebas del panel de admins. */
public final class PanelDePrueba {

    private PanelDePrueba() {}

    /**
     * Lo que el servidor manda a un cliente por el canal del panel, leído como en Nova 3: primero la sección, luego el
     * tipo y después los datos.
     */
    public static FriendlyByteBuf comoBuf(CanalPacket.AlCliente m) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        b.writeUtf(m.grupo());
        b.writeUtf(m.tipo());
        b.writeBytes(m.datos());
        return b;
    }
}
