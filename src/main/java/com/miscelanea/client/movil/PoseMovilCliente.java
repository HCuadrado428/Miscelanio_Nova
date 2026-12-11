package com.miscelanea.client.movil;

import com.miscelanea.movil.PoseMovil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.HashMap;
import java.util.Map;

/**
 * La pose de mirar el móvil en el cliente ({@link PoseMovil}): la mía la pido mientras tengo el móvil abierto y la quito
 * al guardarlo; la de los demás me la cuenta el servidor. La usan {@link AnimMovil} y {@link MovilManoLayer}.
 */
public final class PoseMovilCliente {

    private PoseMovilCliente() {}

    private static int mia;
    /** La de los demás, por id de entidad. */
    private static final Map<Integer, Integer> DEMAS = new HashMap<>();

    static void registrar() {
        MovilCliente.alRecibir(PoseMovil.GRUPO, "pose", b -> {
            int id = b.readVarInt(), modo = b.readByte();
            if (modo == PoseMovil.NADA) DEMAS.remove(id);
            else DEMAS.put(id, modo);
        });
        MovilCliente.mientrasAbierto(() -> poner(PoseMovil.MIRAR));
        MovilCliente.alCerrar(() -> poner(PoseMovil.NADA));
        MovilCliente.alSalir(() -> {
            DEMAS.clear();
            mia = PoseMovil.NADA;
        });
        // sin foto de la cara (la de CPM) mientras se sujeta el móvil
        CarasCliente.ocupado = () -> mia != PoseMovil.NADA;
    }

    /** Pide mi pose (solo si cambia). */
    public static void poner(int modo) {
        if (modo == mia) return;
        mia = modo;
        MovilCliente.accion(PoseMovil.GRUPO, "poner", b -> b.writeByte(modo));
    }

    /** La pose de ese jugador ({@link PoseMovil#NADA} o {@link PoseMovil#MIRAR}). */
    public static int de(AbstractClientPlayer p) {
        if (CarasCliente.dibujandoCara) return PoseMovil.NADA;
        if (p == Minecraft.getInstance().player) return mia;
        return DEMAS.getOrDefault(p.getId(), PoseMovil.NADA);
    }
}
