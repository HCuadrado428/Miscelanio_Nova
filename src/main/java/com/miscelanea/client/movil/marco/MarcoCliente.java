package com.miscelanea.client.movil.marco;

import com.miscelanea.client.base.CanalCliente;
import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.client.movil.fotos.FotosCliente;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Las fotos de los marcos en el cliente: el marco que se dibuja apunta aquí qué foto enseña y dónde está
 * ({@link #visto}); cuando la caché de fotos ({@link FotosCliente}) necesita la miniatura de una de ellas, se pide por
 * el canal de los marcos con la posición del marco (así se ve sin móvil y sin ser su dueño; el servidor mira que en esa
 * posición haya un marco con esa foto).
 */
public final class MarcoCliente {

    private MarcoCliente() {}

    /** Las fotos de los marcos que se han dibujado hace poco, con la posición de uno de ellos. */
    private static final Map<String, BlockPos> VISTAS = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BlockPos> e) {
            return size() > 128;
        }
    };
    private static final Map<String, Long> CUANDO = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> e) {
            return size() > 128;
        }
    };

    public static void registrar() {
        FotosCliente.pedirAparte = FotosCliente.pedirAparte.or(MarcoCliente::pedir);
        MovilCliente.alSalir(() -> {
            VISTAS.clear();
            CUANDO.clear();
        });
    }

    /** Un marco con esa foto se está dibujando en esa posición. */
    static void visto(String id, BlockPos pos) {
        VISTAS.put(id, pos.immutable());
        CUANDO.put(id, Util.getMillis());
    }

    /** Si esa foto es de un marco, su miniatura se pide por el canal de los marcos. @return si se ha pedido así */
    private static boolean pedir(String id, String tipo) {
        BlockPos pos = VISTAS.get(id);
        Long cuando = CUANDO.get(id);
        if (pos == null || cuando == null || Util.getMillis() - cuando > 2000L || !tipo.equals("m:")) return false;
        CanalCliente.accion("marco", "marco", "foto", b -> b.writeBlockPos(pos));
        return true;
    }
}
