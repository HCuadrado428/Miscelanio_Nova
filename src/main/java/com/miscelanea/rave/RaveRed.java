package com.miscelanea.rave;

import com.miscelanea.Miscelanea;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Canal propio de la rave ({@code miscelanea:rave}): las órdenes de la pantalla de la mesa de DJ (todo se valida aquí). */
public final class RaveRed {
    private RaveRed() {}

    private static final String PROTOCOLO = "3";
    public static final SimpleChannel CANAL = NetworkRegistry.newSimpleChannel(new ResourceLocation(Miscelanea.MOD_ID, "rave"),
            () -> PROTOCOLO, PROTOCOLO::equals, PROTOCOLO::equals);

    public static final int DJ_PONER = 0, DJ_PARAR = 1, DJ_VOLUMEN = 2, DJ_BUCLE = 3, DJ_LUCES_ON = 4, DJ_LUCES_OFF = 5, DJ_EMITIR = 6,
            DJ_COLA_ANADIR = 7, DJ_COLA_QUITAR = 8, DJ_COLA_PONER = 9, DJ_COLA_VACIAR = 10;
    /** Tamaño máximo de un trozo de audio Opus del DJ (20 ms suelen ser 60 a 300 bytes). */
    public static final int MAX_AUDIO = 1500;

    /** Una orden de la mesa de DJ: posición, acción, texto (la pista) y número (volumen, bucle). */
    public record Dj(BlockPos pos, int accion, String texto, int numero) {
        void encode(FriendlyByteBuf b) {
            b.writeBlockPos(pos);
            b.writeByte(accion);
            b.writeUtf(texto, 200);
            b.writeVarInt(numero);
        }

        static Dj decode(FriendlyByteBuf b) {
            return new Dj(b.readBlockPos(), b.readUnsignedByte(), b.readUtf(200), b.readVarInt());
        }

        static void handle(Dj m, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            ServerPlayer p = c.getSender();
            c.enqueueWork(() -> {
                if (p == null || p.distanceToSqr(m.pos.getX() + 0.5, m.pos.getY() + 0.5, m.pos.getZ() + 0.5) > 100) return;
                if (p.level().getBlockEntity(m.pos) instanceof MesaDjBlockEntity mesa) mesa.orden(p, m.accion, m.texto, m.numero);
            });
            c.setPacketHandled(true);
        }
    }

    /** 20 ms del audio del ordenador del DJ, en Opus, para la mesa que está emitiendo. */
    public record Audio(BlockPos pos, byte[] opus) {
        void encode(FriendlyByteBuf b) {
            b.writeBlockPos(pos);
            b.writeByteArray(opus);
        }

        static Audio decode(FriendlyByteBuf b) {
            return new Audio(b.readBlockPos(), b.readByteArray(MAX_AUDIO));
        }

        static void handle(Audio m, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            ServerPlayer p = c.getSender();
            c.enqueueWork(() -> {
                if (p == null || m.opus.length == 0) return;
                if (p.level().getBlockEntity(m.pos) instanceof MesaDjBlockEntity mesa && p.getUUID().equals(mesa.emisor())) AudioDj.recibir(p, mesa, m.opus);
            });
            c.setPacketHandled(true);
        }
    }

    /**
     * Pantalla de vídeo: poner un vídeo de mi galería del móvil (su id; vacío = quitarlo) en la pantalla cuyo origen es
     * pos. Solo vale un vídeo mío (de la galería nueva, {@code movil.fotos}): los vídeos cortos del móvil de antes ya no se
     * pueden poner.
     */
    public record PonerVideo(BlockPos pos, String video) {
        void encode(FriendlyByteBuf b) {
            b.writeBlockPos(pos);
            b.writeUtf(video, com.miscelanea.movil.fotos.Fotos.LARGO_ID);
        }

        static PonerVideo decode(FriendlyByteBuf b) {
            return new PonerVideo(b.readBlockPos(), b.readUtf(com.miscelanea.movil.fotos.Fotos.LARGO_ID));
        }

        static void handle(PonerVideo m, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            ServerPlayer p = c.getSender();
            c.enqueueWork(() -> {
                if (p != null) ponerVideo(p, m.pos, m.video);
            });
            c.setPacketHandled(true);
        }
    }

    /**
     * Ese jugador pone (o quita, con "") un vídeo en la pantalla de pos: tiene que estar cerca y el vídeo tiene que ser
     * suyo, de su galería nueva. Las pruebas lo llaman directamente. @return si ha cambiado la pantalla
     */
    public static boolean ponerVideo(ServerPlayer p, BlockPos pos, String video) {
        if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 32 * 32 || !p.level().hasChunkAt(pos)) return false;
        if (!(p.level().getBlockEntity(pos) instanceof PantallaVideoBlockEntity be)) return false;
        if (video.isEmpty()) {
            be.poner(null, "");
            return true;
        }
        var f = com.miscelanea.movil.fotos.Fotos.idValido(video) ? com.miscelanea.movil.fotos.DatosFotos.de(p.server).foto(video) : null;
        if (f == null || !f.video() || !f.dueno.equals(p.getUUID())) return false;
        be.poner(p.getUUID(), f.id);
        return true;
    }

    /** Hasta dónde se manda el vídeo de una pantalla (y se sigue mandando mientras baja). */
    public static final double DISTANCIA_VIDEO = 160.0D;

    /**
     * Alguien de cerca pide el vídeo de la pantalla de pos. Mientras baja se vuelve a mirar que la pantalla siga con ese
     * vídeo, que siga en la galería y que quien lo pide siga cerca y en ese mundo. Las pruebas lo llaman directamente.
     */
    public static void pedirVideo(ServerPlayer p, BlockPos pos) {
        if (!cerca(p, p.level(), pos) || !p.level().hasChunkAt(pos)) return;
        if (!(p.level().getBlockEntity(pos) instanceof PantallaVideoBlockEntity be) || be.dueno() == null || be.video().isEmpty()) return;
        var f = com.miscelanea.movil.fotos.DatosFotos.de(p.server).foto(be.video());
        if (f == null || !f.video() || !f.dueno.equals(be.dueno())) {
            com.miscelanea.movil.red.MovilRed.enviar(p, com.miscelanea.movil.fotos.Fotos.APP.id(), "no_hay", b -> b.writeUtf(be.video(), com.miscelanea.movil.fotos.Fotos.LARGO_ID));
            return;
        }
        BlockPos donde = pos.immutable();
        net.minecraft.world.level.Level mundo = p.level();
        com.miscelanea.movil.fotos.Videos.mandar(p, f, () -> cerca(p, mundo, donde) && mundo.getBlockEntity(donde) instanceof PantallaVideoBlockEntity b2
                && f.id.equals(b2.video()) && com.miscelanea.movil.fotos.DatosFotos.de(p.server).foto(f.id) == f);
    }

    private static boolean cerca(ServerPlayer p, net.minecraft.world.level.Level mundo, BlockPos pos) {
        return !p.hasDisconnected() && p.level() == mundo
                && p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= DISTANCIA_VIDEO * DISTANCIA_VIDEO;
    }

    /**
     * El cliente pide el vídeo que enseña la pantalla de pos: si sigue ahí (y en la galería de su dueño), sale leído del
     * disco a trozos por la red del móvil ({@code Videos.mandar}), como cuando se ve en un chat; lo ve cualquiera que esté
     * cerca, lleve o no móvil.
     */
    public record PedirVideo(BlockPos pos) {
        void encode(FriendlyByteBuf b) {
            b.writeBlockPos(pos);
        }

        static PedirVideo decode(FriendlyByteBuf b) {
            return new PedirVideo(b.readBlockPos());
        }

        static void handle(PedirVideo m, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            ServerPlayer p = c.getSender();
            c.enqueueWork(() -> {
                if (p != null) pedirVideo(p, m.pos);
            });
            c.setPacketHandled(true);
        }
    }

    /** Orden del panel o del mando de luces. */
    public record Luces(boolean mando, BlockPos pos, int accion, int valor) {
        void encode(FriendlyByteBuf b) {
            b.writeBoolean(mando);
            b.writeBlockPos(pos);
            b.writeByte(accion);
            b.writeVarInt(valor);
        }

        static Luces decode(FriendlyByteBuf b) {
            return new Luces(b.readBoolean(), b.readBlockPos(), b.readUnsignedByte(), b.readVarInt());
        }

        static void handle(Luces m, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            ServerPlayer p = c.getSender();
            c.enqueueWork(() -> {
                if (p != null && m.valor >= 0 && m.valor < 16) PanelLuces.orden(p, m.mando, m.pos, m.accion, m.valor);
            });
            c.setPacketHandled(true);
        }
    }

    /** Servidor → cliente: la pulsera y el collar de neón que lleva un jugador (color, o -1). */
    public record Puesto(int entidad, int pulsera, int collar) {
        void encode(FriendlyByteBuf b) {
            b.writeVarInt(entidad);
            b.writeByte(pulsera);
            b.writeByte(collar);
        }

        static Puesto decode(FriendlyByteBuf b) {
            return new Puesto(b.readVarInt(), b.readByte(), b.readByte());
        }

        static void handle(Puesto m, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () ->
                    com.miscelanea.client.rave.AccesoriosCliente.recibir(m.entidad, m.pulsera, m.collar)));
            c.setPacketHandled(true);
        }
    }

    /** Quitarse la pulsera o el collar con la mano vacía (no lleva datos: el servidor mira qué lleva puesto quien lo manda). */
    public record QuitarAccesorio() {
        void encode(FriendlyByteBuf b) {}

        static QuitarAccesorio decode(FriendlyByteBuf b) {
            return new QuitarAccesorio();
        }

        static void handle(QuitarAccesorio m, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            ServerPlayer p = c.getSender();
            c.enqueueWork(() -> {
                if (p != null && p.isAlive() && !p.isSpectator() && p.isShiftKeyDown()) Accesorios.quitarAMano(p);
            });
            c.setPacketHandled(true);
        }
    }

    static void registrar() {
        CANAL.messageBuilder(Dj.class, 0, NetworkDirection.PLAY_TO_SERVER).encoder(Dj::encode).decoder(Dj::decode).consumerMainThread(com.miscelanea.base.FiltroRed.filtrar(Dj::handle)).add();
        CANAL.messageBuilder(Audio.class, 1, NetworkDirection.PLAY_TO_SERVER).encoder(Audio::encode).decoder(Audio::decode).consumerMainThread(com.miscelanea.base.FiltroRed.filtrar(Audio::handle)).add();
        CANAL.messageBuilder(PonerVideo.class, 2, NetworkDirection.PLAY_TO_SERVER).encoder(PonerVideo::encode).decoder(PonerVideo::decode).consumerMainThread(com.miscelanea.base.FiltroRed.filtrar(PonerVideo::handle)).add();
        CANAL.messageBuilder(PedirVideo.class, 3, NetworkDirection.PLAY_TO_SERVER).encoder(PedirVideo::encode).decoder(PedirVideo::decode).consumerMainThread(com.miscelanea.base.FiltroRed.filtrar(PedirVideo::handle)).add();
        CANAL.messageBuilder(Luces.class, 5, NetworkDirection.PLAY_TO_SERVER).encoder(Luces::encode).decoder(Luces::decode).consumerMainThread(com.miscelanea.base.FiltroRed.filtrar(Luces::handle)).add();
        CANAL.messageBuilder(Puesto.class, 6, NetworkDirection.PLAY_TO_CLIENT).encoder(Puesto::encode).decoder(Puesto::decode).consumerMainThread(Puesto::handle).add();
        CANAL.messageBuilder(QuitarAccesorio.class, 7, NetworkDirection.PLAY_TO_SERVER).encoder(QuitarAccesorio::encode).decoder(QuitarAccesorio::decode)
                .consumerMainThread(com.miscelanea.base.FiltroRed.filtrar(QuitarAccesorio::handle)).add();
    }

    /** Desde el cliente: quitarme la pulsera o el collar con la mano vacía. */
    public static void quitarAccesorio() {
        CANAL.sendToServer(new QuitarAccesorio());
    }

    /** Desde el cliente: un trozo de audio del ordenador del DJ. */
    public static void audio(BlockPos pos, byte[] opus) {
        CANAL.sendToServer(new Audio(pos, opus));
    }

    /** Desde el cliente. */
    public static void dj(BlockPos pos, int accion, String texto, int numero) {
        CANAL.sendToServer(new Dj(pos, accion, texto, numero));
    }
}
