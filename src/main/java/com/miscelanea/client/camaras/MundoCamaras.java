package com.miscelanea.client.camaras;

import com.miscelanea.Miscelanea;
import com.miscelanea.mixin.LevelRendererAccessor;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.ChunkEvent;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.function.Consumer;

/**
 * El mundo de alrededor de las cámaras que estoy viendo, en este cliente. El juego solo guarda los trozos de alrededor del
 * jugador (y solo prepara para dibujar esos), así que los que manda el servidor para las cámaras se guardan aquí aparte:
 * <ul>
 *   <li>los trozos en sí ({@code ClientChunkCacheMixin} los mete aquí y hace que el mundo los encuentre), y</li>
 *   <li>sus secciones de dibujado, para el dibujado normal del juego (con Embeddium las lleva él).</li>
 * </ul>
 * La idea es la de los marcos de SecurityCraft, que a su vez la toma de Immersive Portals; el código es propio.
 */
public final class MundoCamaras {
    private MundoCamaras() {}

    // ------------------------------------------------------------------ trozos de mundo
    private static final Long2ObjectOpenHashMap<LevelChunk> TROZOS = new Long2ObjectOpenHashMap<>();
    /** Copia para preguntar desde otros hilos (el mapa de arriba solo se toca desde el hilo del juego). */
    private static final Long2ObjectOpenHashMap<LevelChunk> TROZOS_OTROS_HILOS = new Long2ObjectOpenHashMap<>();
    private static volatile boolean hayTrozos;

    /** ¿Hay algún trozo de cámara guardado? (para no hacer nada en el camino normal del juego) */
    public static boolean hay() {
        return hayTrozos;
    }

    public static int cuantos() {
        return TROZOS.size();
    }

    @Nullable
    public static LevelChunk trozo(int x, int z) {
        long k = ChunkPos.asLong(x, z);
        if (Minecraft.getInstance().isSameThread()) return TROZOS.get(k);
        synchronized (TROZOS_OTROS_HILOS) {
            return TROZOS_OTROS_HILOS.get(k);
        }
    }

    private static void guardar(long k, @Nullable LevelChunk c) {
        if (c == null) TROZOS.remove(k);
        else TROZOS.put(k, c);
        synchronized (TROZOS_OTROS_HILOS) {
            if (c == null) TROZOS_OTROS_HILOS.remove(k);
            else TROZOS_OTROS_HILOS.put(k, c);
        }
        hayTrozos = !TROZOS.isEmpty();
    }

    /**
     * Llega un trozo que cae fuera del alcance del jugador: si es de la zona de una cámara que estoy viendo, se guarda aquí.
     * Devuelve el trozo, o null si no es de ninguna cámara (y el juego lo descarta, como siempre).
     */
    @Nullable
    public static LevelChunk recibir(ClientLevel nivel, int x, int z, FriendlyByteBuf datos, CompoundTag etiqueta,
                                     Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> salida) {
        if (!Minecraft.getInstance().isSameThread() || !CamarasCliente.enZona(x, z)) return null;
        long k = ChunkPos.asLong(x, z);
        ChunkPos pos = new ChunkPos(x, z);
        LevelChunk c = TROZOS.get(k);
        if (c == null || c.getLevel() != nivel) {
            c = new LevelChunk(nivel, pos);
            guardar(k, c);
        }
        c.replaceWithPacketData(datos, etiqueta, salida);
        nivel.onChunkLoaded(pos);
        embeddium(nivel, x, z, true);
        MinecraftForge.EVENT_BUS.post(new ChunkEvent.Load(c, false));
        return c;
    }

    /** El juego acaba de cargar ese trozo en su almacén normal (el jugador se ha acercado): la copia de aquí sobra. */
    public static void reemplazado(int x, int z) {
        long k = ChunkPos.asLong(x, z);
        LevelChunk c = TROZOS.get(k);
        if (c == null) return;
        guardar(k, null);
        c.clearAllBlockEntities();
    }

    /** El servidor dice que ya no me manda ese trozo. */
    public static void soltar(ClientLevel nivel, int x, int z) {
        long k = ChunkPos.asLong(x, z);
        LevelChunk c = TROZOS.get(k);
        if (c == null) return;
        guardar(k, null);
        MinecraftForge.EVENT_BUS.post(new ChunkEvent.Unload(c));
        nivel.unload(c);
        embeddium(nivel, x, z, false);
        soltarColumna(x, z);
    }

    /** Al salir del mundo o cambiar de dimensión. */
    public static void limpiar() {
        TROZOS.clear();
        synchronized (TROZOS_OTROS_HILOS) {
            TROZOS_OTROS_HILOS.clear();
        }
        hayTrozos = false;
        soltarSecciones();
        fabrica = null;
    }

    // ------------------------------------------------------------------ Embeddium (si está): avisarle de los trozos
    private static boolean embBuscado;
    private static Method embDeNivel, embAlta, embBaja;

    private static void embeddium(ClientLevel nivel, int x, int z, boolean alta) {
        if (!CamarasCliente.EMBEDDIUM) return;
        try {
            if (!embBuscado) {
                embBuscado = true;
                Class<?> titular = Class.forName("me.jellysquid.mods.sodium.client.render.chunk.map.ChunkTrackerHolder");
                Class<?> rastreador = Class.forName("me.jellysquid.mods.sodium.client.render.chunk.map.ChunkTracker");
                embDeNivel = titular.getMethod("get", ClientLevel.class);
                embAlta = rastreador.getMethod("onChunkStatusAdded", int.class, int.class, int.class);
                embBaja = rastreador.getMethod("onChunkStatusRemoved", int.class, int.class, int.class);
            }
            if (embDeNivel == null || embAlta == null || embBaja == null) return;
            Object r = embDeNivel.invoke(null, nivel);
            (alta ? embAlta : embBaja).invoke(r, x, z, 1);      // 1 = tiene los bloques (la luz la apunta Embeddium solo)
        } catch (Throwable t) {
            if (embDeNivel != null || embAlta == null) Miscelanea.LOGGER.warn("[Cámaras] No se pudo avisar a Embeddium de un trozo de cámara: {}", t.toString());
            embDeNivel = null;
        }
    }

    // ------------------------------------------------------------------ secciones de dibujado (sin Embeddium)
    private static final Long2ObjectOpenHashMap<ChunkRenderDispatcher.RenderChunk> SECCIONES = new Long2ObjectOpenHashMap<>();
    @Nullable
    private static ChunkRenderDispatcher fabrica;
    /** Cambia cada vez que el juego rehace su dibujado (F3+A, cambiar la distancia...): lo que tuvieran las señales ya no vale. */
    static int generacion;

    public static boolean haySecciones() {
        return !SECCIONES.isEmpty();
    }

    /** Antes de dibujar: si el juego ha rehecho su dibujado, las secciones de aquí eran del anterior y se tiran. */
    static void comprobarFabrica(Minecraft mc) {
        ChunkRenderDispatcher d = ((LevelRendererAccessor) mc.levelRenderer).miscelanea$fabrica();
        if (d == fabrica) return;
        soltarSecciones();
        fabrica = d;
        generacion++;
    }

    /** La sección de dibujado de esas coordenadas de sección (se crea si hace falta), o null si cae fuera del mundo. */
    @Nullable
    static ChunkRenderDispatcher.RenderChunk seccion(int sx, int sy, int sz, boolean crear) {
        ClientLevel l = Minecraft.getInstance().level;
        if (l == null || fabrica == null || sy < l.getMinSection() || sy >= l.getMaxSection()) return null;
        long k = SectionPos.asLong(sx, sy, sz);
        ChunkRenderDispatcher.RenderChunk s = SECCIONES.get(k);
        if (s == null && crear) {
            s = fabrica.new RenderChunk(0, sx << 4, sy << 4, sz << 4);
            SECCIONES.put(k, s);
        }
        return s;
    }

    /** ¿Está ya preparada para dibujarse la sección de ese bloque? (para que se dibujen las entidades que hay en ella) */
    public static boolean compilada(BlockPos p) {
        ChunkRenderDispatcher.RenderChunk s = SECCIONES.get(SectionPos.asLong(p.getX() >> 4, p.getY() >> 4, p.getZ() >> 4));
        return s != null && s.getCompiledChunk() != ChunkRenderDispatcher.CompiledChunk.UNCOMPILED;
    }

    /** Ha cambiado algo en esa sección (un bloque, la luz...): hay que volver a prepararla. */
    public static void sucia(int sx, int sy, int sz, boolean porElJugador) {
        ChunkRenderDispatcher.RenderChunk s = SECCIONES.get(SectionPos.asLong(sx, sy, sz));
        if (s != null) s.setDirty(porElJugador);
    }

    private static void soltarColumna(int x, int z) {
        ClientLevel l = Minecraft.getInstance().level;
        if (l == null || SECCIONES.isEmpty()) return;
        for (int y = l.getMinSection(); y < l.getMaxSection(); y++) {
            ChunkRenderDispatcher.RenderChunk s = SECCIONES.remove(SectionPos.asLong(x, y, z));
            if (s != null) s.releaseBuffers();
        }
        generacion++;      // las señales tenían apuntadas esas secciones: que vuelvan a buscar
    }

    private static void soltarSecciones() {
        for (ChunkRenderDispatcher.RenderChunk s : SECCIONES.values()) s.releaseBuffers();
        SECCIONES.clear();
    }
}
