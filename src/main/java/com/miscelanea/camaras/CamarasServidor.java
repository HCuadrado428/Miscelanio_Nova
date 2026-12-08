package com.miscelanea.camaras;

import com.miscelanea.Miscelanea;
import com.miscelanea.mixin.ChunkMapAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.world.ForgeChunkManager;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.commons.lang3.mutable.MutableObject;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * La señal de las cámaras, al estilo de los marcos de SecurityCraft: mientras un jugador mira un canal, el servidor mantiene
 * cargada la zona de esa cámara y le manda a ese jugador sus trozos de mundo, sus cambios de bloques y sus entidades, como si
 * estuviera allí. Es su propio ordenador el que dibuja lo que ve la cámara (a color y con la fluidez del juego), así que ya
 * no hace falta que haya otro jugador cerca de la cámara. Solo vale para cámaras de la dimensión en la que está quien mira.
 *
 * <p>Las piezas que tocan el reparto de trozos del juego están en {@code ChunkMapMixin} y {@code TrackedEntityMixin}.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class CamarasServidor {
    private CamarasServidor() {}

    /** Cuánto dura una señal desde la última vez que el jugador dijo que la miraba (la tele en automático va rotando canales). */
    private static final int VIDA = 20 * 30;

    /** Cámaras cargadas ahora mismo en el servidor. */
    private static final List<VigilanciaBlockEntity> CAMARAS = new ArrayList<>();

    private record Ver(Set<Integer> canales, long hasta) {}

    /** Quién mira qué canales (el cliente lo repite cada medio segundo; caduca a los 3 s). */
    private static final Map<UUID, Ver> VIENDO = new HashMap<>();

    /** Una cámara que un jugador está viendo: dónde está y hasta qué distancia (en chunks) se le manda el mundo. */
    private static final class Senal {
        final int canal, cx, cz, radio;
        final ResourceKey<Level> dim;
        final BlockPos pos;
        long hasta;
        /** La cámara ya está cargada y se sabe hacia dónde mira. */
        boolean lista;
        double ox, oy, oz;
        float yaw, pitch;

        Senal(int canal, ResourceKey<Level> dim, BlockPos pos, int radio) {
            this.canal = canal;
            this.dim = dim;
            this.pos = pos;
            this.radio = radio;
            cx = pos.getX() >> 4;
            cz = pos.getZ() >> 4;
        }

        boolean cubre(int x, int z) {
            return Math.abs(x - cx) <= radio && Math.abs(z - cz) <= radio;
        }
    }

    /** Las señales de cada jugador. */
    private static final Map<UUID, List<Senal>> SENALES = new HashMap<>();
    /** Cuántos jugadores miran cada cámara (su zona se mantiene cargada mientras sea más de cero). */
    private static final Map<GlobalPos, Integer> MIRADAS = new HashMap<>();
    private static volatile boolean haySenales;
    private static long tick;

    // ------------------------------------------------------------------ cámaras cargadas
    static void alta(VigilanciaBlockEntity be) {
        if (!CAMARAS.contains(be)) CAMARAS.add(be);
    }

    static void baja(VigilanciaBlockEntity be) {
        CAMARAS.remove(be);
    }

    /** Número de cámaras cargadas (para las pruebas). */
    public static int camaras() {
        return CAMARAS.size();
    }

    /** Señales que tiene abiertas ese jugador (para las pruebas). */
    public static int senales(UUID jugador) {
        List<Senal> l = SENALES.get(jugador);
        return l == null ? 0 : l.size();
    }

    /** Chunks que el servidor mantiene cargados ahora para las cámaras (para las pruebas). */
    public static int zonasCargadas() {
        return MIRADAS.size();
    }

    // ------------------------------------------------------------------ lo que preguntan los mixins
    /** ¿Hay alguna señal abierta? (para no hacer nada en el camino normal del juego) */
    public static boolean hay() {
        return haySenales;
    }

    /** ¿Ve ese jugador, por alguna cámara, el chunk (x, z) de esa dimensión? */
    public static boolean cubre(ServerPlayer p, ResourceKey<Level> dim, int x, int z) {
        List<Senal> l = SENALES.get(p.getUUID());
        if (l == null) return false;
        for (Senal s : l) if (s.dim == dim && s.cubre(x, z)) return true;
        return false;
    }

    /** ¿Está esa entidad en la zona de alguna cámara que mira ese jugador? */
    public static boolean veEntidad(ServerPlayer p, Entity e) {
        return haySenales && e.level() == p.level() && cubre(p, e.level().dimension(), e.chunkPosition().x, e.chunkPosition().z);
    }

    /** Jugadores que ven ese chunk por una cámara (además de los que lo tienen a la vista de verdad). */
    public static void mirones(ServerLevel l, ChunkPos pos, Consumer<ServerPlayer> salida) {
        ResourceKey<Level> dim = l.dimension();
        for (Map.Entry<UUID, List<Senal>> e : SENALES.entrySet()) {
            boolean ve = false;
            for (Senal s : e.getValue())
                if (s.dim == dim && s.cubre(pos.x, pos.z)) {
                    ve = true;
                    break;
                }
            if (!ve) continue;
            ServerPlayer p = l.getServer().getPlayerList().getPlayer(e.getKey());
            if (p != null && p.level() == l) salida.accept(p);
        }
    }

    /**
     * El jugador se ha movido a otra sección: los trozos de sus cámaras que tenía a la vista y ya no, su juego los ha soltado
     * (solo guarda los de alrededor del jugador), así que se le mandan otra vez para que los guarde como "de cámara".
     */
    public static void alMoverse(ServerLevel l, ServerPlayer p, int antesX, int antesZ, int ahoraX, int ahoraZ, int vista) {
        List<Senal> mias = SENALES.get(p.getUUID());
        if (mias == null || (antesX == ahoraX && antesZ == ahoraZ)) return;
        ChunkMapAccessor reparto = (ChunkMapAccessor) l.getChunkSource().chunkMap;
        Set<Long> hechos = new HashSet<>();
        for (Senal s : mias) {
            if (s.dim != l.dimension()) continue;
            for (int x = s.cx - s.radio; x <= s.cx + s.radio; x++)
                for (int z = s.cz - s.radio; z <= s.cz + s.radio; z++)
                    if (ChunkMap.isChunkInRange(x, z, antesX, antesZ, vista) && !ChunkMap.isChunkInRange(x, z, ahoraX, ahoraZ, vista) && hechos.add(ChunkPos.asLong(x, z)))
                        reparto.miscelanea$seguir(p, new ChunkPos(x, z), new MutableObject<>(), false, true);
        }
    }

    // ------------------------------------------------------------------ quién puede mirar
    /** Hasta dónde puede estar una tele o un monitor para que valga mirar cámaras con ella (bloques). */
    public static final int DISTANCIA_PANTALLA = 32;

    /**
     * Si ese jugador puede mirar cámaras ahora: con la app Cámaras del móvil (lo lleva encima, la app está activa y no se
     * lo han retenido ni bloqueado) o con una tele o un monitor a menos de {@link #DISTANCIA_PANTALLA} bloques. Lo que
     * diga un cliente sin una cosa ni otra no se atiende.
     */
    public static boolean puedeMirar(ServerPlayer p) {
        String app = com.miscelanea.movil.camaras.AppCamaras.APP.id();
        var canal = com.miscelanea.movil.red.MovilRed.CANAL;
        if (canal.puede.test(p, app) && !canal.bloqueado.test(p) && !com.miscelanea.movil.red.MovilRed.retenido.test(p)) return true;
        return pantallaCerca(p);
    }

    /** Si hay una tele o un monitor (en un trozo ya cargado) a menos de {@link #DISTANCIA_PANTALLA} bloques de ese jugador. */
    public static boolean pantallaCerca(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        int cx = p.blockPosition().getX() >> 4, cz = p.blockPosition().getZ() >> 4, r = (DISTANCIA_PANTALLA >> 4) + 1;
        double max = (double) DISTANCIA_PANTALLA * DISTANCIA_PANTALLA;
        for (int x = cx - r; x <= cx + r; x++)
            for (int z = cz - r; z <= cz + r; z++) {
                var chunk = l.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var be : chunk.getBlockEntities().values())
                    if ((be instanceof TeleBlockEntity || be instanceof MonitorBlockEntity)
                            && p.distanceToSqr(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + 0.5, be.getBlockPos().getZ() + 0.5) <= max)
                        return true;
            }
        return false;
    }

    /** Los canales que ese jugador dice que mira ahora (vacío si ninguno). Para las pruebas. */
    public static Set<Integer> mira(UUID jugador) {
        Ver v = VIENDO.get(jugador);
        return v == null ? Set.of() : Set.copyOf(v.canales());
    }

    // ------------------------------------------------------------------ paquetes del cliente
    /** Lo que llega de un cliente (las pruebas lo llaman directamente, como si llegara). */
    public static void recibir(ServerPlayer p, int tipo, FriendlyByteBuf b) {
        try {
            switch (tipo) {
                case CamarasRed.C_VER -> {
                    // sin app ni pantalla cerca no se mira nada (y lo que mirara se deja de mirar)
                    if (!puedeMirar(p)) {
                        if (VIENDO.remove(p.getUUID()) != null) revisar(p);
                        return;
                    }
                    // como mucho las cámaras que se pueden ver a la vez, y la lista (el canal 0)
                    int n = Math.min(CamarasConfig.maxPorJugador() + 1, b.readVarInt());
                    Set<Integer> c = new HashSet<>();
                    for (int i = 0; i < n; i++) {
                        int canal = b.readVarInt();
                        if (canal >= 0 && canal <= 99) c.add(canal);
                    }
                    if (c.isEmpty()) VIENDO.remove(p.getUUID());
                    else {
                        VIENDO.put(p.getUUID(), new Ver(c, tick + 70));
                        if (c.contains(0)) enviarLista(p);
                    }
                    revisar(p);
                }
                case CamarasRed.C_CANAL -> {
                    BlockPos pos = b.readBlockPos();
                    int canal = b.readVarInt();
                    if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 400 || canal < 0 || canal > 99) return;
                    if (p.level().getBlockEntity(pos) instanceof TeleBlockEntity tv) tv.canal(canal);
                }
                default -> {
                }
            }
        } catch (Exception ignored) {
            // un paquete mal formado no debe romper nada
        }
    }

    // ------------------------------------------------------------------ cada medio segundo
    @SubscribeEvent
    public static void servidor(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        tick++;
        if (tick % 10 != 0) return;
        MinecraftServer s = e.getServer();
        Set<UUID> ids = new HashSet<>(VIENDO.keySet());
        ids.addAll(SENALES.keySet());
        for (UUID id : ids) {
            ServerPlayer p = s.getPlayerList().getPlayer(id);
            if (p == null) olvidar(s, id);
            else {
                // quien ya no puede mirar (ha guardado el móvil, se ha alejado de la tele) deja de mirar
                if (VIENDO.containsKey(id) && !puedeMirar(p)) VIENDO.remove(id);
                revisar(p);
            }
        }
        if (tick % 40 == 0)
            for (Map.Entry<UUID, Ver> en : VIENDO.entrySet()) {
                if (!en.getValue().canales().contains(0)) continue;
                ServerPlayer p = s.getPlayerList().getPlayer(en.getKey());
                if (p != null) enviarLista(p);
            }
    }

    @SubscribeEvent
    public static void salir(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity().getServer() != null) olvidar(e.getEntity().getServer(), e.getEntity().getUUID());
    }

    /** Al cambiar de dimensión su juego tira todo el mundo que tenía: las señales se cierran y se abren las de la nueva. */
    @SubscribeEvent
    public static void cambiaDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && p.getServer() != null) {
            List<Senal> mias = SENALES.remove(p.getUUID());
            if (mias != null) {
                for (Senal s : mias) soltarZona(p.getServer(), s);
                enviarSenales(p, List.of());
            }
            haySenales = !SENALES.isEmpty();
        }
    }

    @SubscribeEvent
    public static void parado(ServerStoppedEvent e) {
        CAMARAS.clear();
        VIENDO.clear();
        SENALES.clear();
        MIRADAS.clear();
        haySenales = false;
        tick = 0;
    }

    /** El jugador se ha ido: sus zonas dejan de contar (a su juego ya no hay nada que decirle). */
    private static void olvidar(MinecraftServer s, UUID id) {
        VIENDO.remove(id);
        List<Senal> mias = SENALES.remove(id);
        if (mias != null) for (Senal x : mias) soltarZona(s, x);
        haySenales = !SENALES.isEmpty();
    }

    @Nullable
    private static Senal de(List<Senal> l, int canal) {
        for (Senal s : l) if (s.canal == canal) return s;
        return null;
    }

    /** Pone las señales del jugador como tienen que estar según lo que dice que mira. */
    private static void revisar(ServerPlayer p) {
        UUID id = p.getUUID();
        ServerLevel l = p.serverLevel();
        Ver v = VIENDO.get(id);
        if (v != null && v.hasta() < tick) {
            VIENDO.remove(id);
            v = null;
        }
        Set<Integer> quiere = new HashSet<>();
        if (v != null && CamarasConfig.activado()) for (int c : v.canales()) if (c > 0) quiere.add(c);
        List<Senal> mias = SENALES.get(id);
        if (mias == null) {
            if (quiere.isEmpty()) return;
            mias = new ArrayList<>();
            SENALES.put(id, mias);
        }
        CamarasGuardadas g = CamarasGuardadas.de(l);
        boolean cambio = false;
        List<Senal> nuevas = new ArrayList<>(), acabadas = new ArrayList<>();
        // las que ya no valen: caducadas, de otra dimensión o cuya cámara ya no está o ha cambiado de canal
        for (Iterator<Senal> it = mias.iterator(); it.hasNext(); ) {
            Senal s = it.next();
            if (s.hasta < tick && !quiere.contains(s.canal) || s.dim != l.dimension() || g.canal(s.pos) != s.canal || !CamarasConfig.activado()) {
                it.remove();
                acabadas.add(s);
            }
        }
        // las que mira: se renuevan o se abren
        int max = CamarasConfig.maxPorJugador();
        for (int c : quiere) {
            Senal s = de(mias, c);
            if (s == null) {
                BlockPos pos = g.buscar(c, p.blockPosition());
                if (pos == null) continue;      // no hay cámara de ese canal en esta dimensión
                if (mias.size() >= max) {
                    // sitio para la nueva: se cierra la que lleva más tiempo sin mirarse (si no es una de las que mira ahora)
                    Senal vieja = null;
                    for (Senal x : mias) if (!quiere.contains(x.canal) && (vieja == null || x.hasta < vieja.hasta)) vieja = x;
                    if (vieja == null) continue;
                    mias.remove(vieja);
                    acabadas.add(vieja);
                }
                s = new Senal(c, l.dimension(), pos.immutable(), CamarasConfig.radio());
                mias.add(s);
                nuevas.add(s);
            }
            s.hasta = tick + VIDA;
        }
        // hacia dónde mira cada cámara (hay que esperar a que su zona esté cargada)
        for (Senal s : mias) {
            if (s.lista || !l.isLoaded(s.pos) || !(l.getBlockEntity(s.pos) instanceof VigilanciaBlockEntity cam)) continue;
            Vec3 o = cam.ojo();
            s.ox = o.x;
            s.oy = o.y;
            s.oz = o.z;
            s.yaw = cam.yaw();
            s.pitch = cam.pitch();
            s.lista = true;
            cambio = true;
        }
        if (mias.isEmpty()) SENALES.remove(id);
        haySenales = !SENALES.isEmpty();
        if (!cambio && nuevas.isEmpty() && acabadas.isEmpty()) return;
        // primero se le dice qué cámaras ve (su juego tiene que saberlo antes de que le lleguen los trozos) y luego se le mandan
        for (Senal s : nuevas) cargarZona(l, s);
        enviarSenales(p, mias);
        ChunkMapAccessor reparto = (ChunkMapAccessor) l.getChunkSource().chunkMap;
        int vista = reparto.miscelanea$vista(), px = p.getLastSectionPos().x(), pz = p.getLastSectionPos().z();
        for (Senal s : nuevas)
            for (int x = s.cx - s.radio; x <= s.cx + s.radio; x++)
                for (int z = s.cz - s.radio; z <= s.cz + s.radio; z++)
                    if (!ChunkMap.isChunkInRange(x, z, px, pz, vista)) reparto.miscelanea$seguir(p, new ChunkPos(x, z), new MutableObject<>(), false, true);
        for (Senal s : acabadas) {
            if (s.dim == l.dimension())
                for (int x = s.cx - s.radio; x <= s.cx + s.radio; x++)
                    for (int z = s.cz - s.radio; z <= s.cz + s.radio; z++)
                        if (!ChunkMap.isChunkInRange(x, z, px, pz, vista) && !cubre(p, s.dim, x, z))
                            reparto.miscelanea$seguir(p, new ChunkPos(x, z), new MutableObject<>(), true, false);
            soltarZona(l.getServer(), s);
        }
        // y las entidades de esas zonas: se ven o se dejan de ver
        for (Object seguida : reparto.miscelanea$entidades().values())
            if (seguida instanceof SeguimientoCamara sc) sc.miscelanea$revisar(p);
    }

    /** Lo implementa el seguimiento de cada entidad (TrackedEntityMixin): vuelve a decidir si ese jugador la ve. */
    public interface SeguimientoCamara {
        void miscelanea$revisar(ServerPlayer p);
    }

    /** Mantiene cargada la zona de la cámara mientras alguien la mire. */
    private static void cargarZona(ServerLevel l, Senal s) {
        GlobalPos k = GlobalPos.of(s.dim, s.pos);
        if (MIRADAS.merge(k, 1, Integer::sum) != 1) return;
        for (int x = s.cx - s.radio; x <= s.cx + s.radio; x++)
            for (int z = s.cz - s.radio; z <= s.cz + s.radio; z++)
                ForgeChunkManager.forceChunk(l, Miscelanea.MOD_ID, s.pos, x, z, true, false);
    }

    private static void soltarZona(MinecraftServer srv, Senal s) {
        GlobalPos k = GlobalPos.of(s.dim, s.pos);
        Integer n = MIRADAS.get(k);
        if (n == null) return;
        if (n > 1) {
            MIRADAS.put(k, n - 1);
            return;
        }
        MIRADAS.remove(k);
        ServerLevel l = srv.getLevel(s.dim);
        if (l == null) return;
        // (con el radio más grande que admite la configuración, por si lo han cambiado mientras se miraba)
        for (int x = s.cx - 8; x <= s.cx + 8; x++)
            for (int z = s.cz - 8; z <= s.cz + 8; z++)
                ForgeChunkManager.forceChunk(l, Miscelanea.MOD_ID, s.pos, x, z, false, false);
    }

    /** Le dice al jugador qué cámaras está viendo: dónde están, hacia dónde miran y hasta dónde le llega el mundo. */
    private static void enviarSenales(ServerPlayer p, List<Senal> l) {
        List<Senal> copia = new ArrayList<>(l);
        CamarasRed.aJugador(p, CamarasRed.S_SENALES, b -> {
            b.writeVarInt(copia.size());
            for (Senal s : copia) {
                b.writeVarInt(s.canal);
                b.writeBlockPos(s.pos);
                b.writeByte(s.radio);
                b.writeBoolean(s.lista);
                b.writeDouble(s.ox);
                b.writeDouble(s.oy);
                b.writeDouble(s.oz);
                b.writeFloat(s.yaw);
                b.writeFloat(s.pitch);
            }
        });
    }

    /** Los canales que tienen cámara en la dimensión del jugador y su nombre (para la tele en automático y para el rótulo). */
    private static void enviarLista(ServerPlayer p) {
        Map<Integer, String> l = CamarasGuardadas.de(p.serverLevel()).lista();
        CamarasRed.aJugador(p, CamarasRed.S_LISTA, b -> {
            b.writeVarInt(l.size());
            for (Map.Entry<Integer, String> e : l.entrySet()) {
                b.writeVarInt(e.getKey());
                b.writeUtf(e.getValue(), 32);
            }
        });
    }
}
