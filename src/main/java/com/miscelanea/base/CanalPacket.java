package com.miscelanea.base;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Los dos paquetes de todos los {@link Canal}es (se registran una vez en {@code ModNetwork}). Llevan el canal, el grupo,
 * la acción o el tipo y los datos ya escritos.
 */
public final class CanalPacket {

    private CanalPacket() {}

    /**
     * Cliente → servidor: una acción. Si lo que llega no se puede leer (nombres demasiado largos, datos de más) queda
     * {@link #valido() no válido} y se tira sin más, sin echar al jugador.
     */
    public record AlServidor(String canal, String grupo, String accion, byte[] datos) {

        public boolean valido() {
            return canal != null && grupo != null && accion != null && datos != null;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeUtf(canal, Canal.MAX_NOMBRE);
            b.writeUtf(grupo, Canal.MAX_NOMBRE);
            b.writeUtf(accion, Canal.MAX_NOMBRE);
            b.writeBytes(datos);
        }

        public static AlServidor decode(FriendlyByteBuf b) {
            try {
                String c = b.readUtf(Canal.MAX_NOMBRE), g = b.readUtf(Canal.MAX_NOMBRE), a = b.readUtf(Canal.MAX_NOMBRE);
                if (b.readableBytes() > Canal.MAX_BYTES) {
                    b.skipBytes(b.readableBytes());
                    return new AlServidor(null, null, null, null);
                }
                byte[] d = new byte[b.readableBytes()];
                b.readBytes(d);
                return new AlServidor(c, g, a, d);
            } catch (RuntimeException e) {
                b.skipBytes(b.readableBytes());
                return new AlServidor(null, null, null, null);
            }
        }

        public static void handle(AlServidor m, Supplier<NetworkEvent.Context> ctx) {
            // consumerMainThread: ya estamos en el hilo del servidor
            Canal.recibir(ctx.get().getSender(), m);
        }
    }

    /** Servidor → cliente: un estado de un grupo. */
    public record AlCliente(String canal, String grupo, String tipo, byte[] datos) {

        public void encode(FriendlyByteBuf b) {
            b.writeUtf(canal, Canal.MAX_NOMBRE);
            b.writeUtf(grupo, Canal.MAX_NOMBRE);
            b.writeUtf(tipo, Canal.MAX_NOMBRE);
            b.writeBytes(datos);
        }

        public static AlCliente decode(FriendlyByteBuf b) {
            String c = b.readUtf(Canal.MAX_NOMBRE), g = b.readUtf(Canal.MAX_NOMBRE), t = b.readUtf(Canal.MAX_NOMBRE);
            byte[] d = new byte[b.readableBytes()];
            b.readBytes(d);
            return new AlCliente(c, g, t, d);
        }

        public static void handle(AlCliente m, Supplier<NetworkEvent.Context> ctx) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.miscelanea.client.base.CanalCliente.recibir(m));
        }
    }
}
