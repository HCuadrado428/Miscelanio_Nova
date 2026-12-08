package com.miscelanea.movil.linterna;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.base.DatosGuardados;
import com.miscelanea.movil.AppMovil;
import com.miscelanea.movil.Apps;
import com.miscelanea.movil.Movil;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.datos.DatosMovil;
import com.miscelanea.movil.red.MovilRed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * La app Linterna, que alumbra de verdad (traída de Nova 3): mientras un jugador la tiene encendida (y lleva el móvil),
 * el servidor pone hasta dos bloques de luz invisibles ({@link LuzBlock}): uno fuerte hacia donde da el haz y otro más
 * flojo junto al jugador. Se recolocan unas 5 veces por segundo. Los demás ven el haz ({@code haz}, lo dibuja el cliente).
 *
 * <p>Reglas para no dejar basura ni romper nada:
 * <ul>
 *   <li>solo se pone luz en bloques de aire: nunca se sustituye otra cosa;</li>
 *   <li>la luz del haz se queda un bloque antes de lo que toca, para dejar libre el hueco donde se ponen las cosas
 *       (un bloque, fuego, agua); si ahí hay algo (hierba, nieve), se echa un poco más atrás;</li>
 *   <li>se quitan al apagarla, al quedarse sin móvil, al salir, morir, cambiar de dimensión y al parar el servidor;</li>
 *   <li>no hay ningún registro que pueda quedarse viejo: una luz de estas en un chunk que se carga y que no es de
 *       ninguna linterna encendida es un resto de un cierre brusco, y se quita.</li>
 * </ul>
 * La linterna de antes ponía {@code minecraft:light} y las apuntaba en {@code miscelanea_linterna.dat}: las que se
 * quedaron puestas se quitan una vez, al cargarse su chunk ({@link #lucesViejas}); el archivo viejo solo se lee.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class Linterna {

    private Linterna() {}

    public static final AppMovil APP = Apps.registrar(new AppMovil("linterna", 20));

    public static final String ALCANCE = "movil.linterna.alcance";
    /** Cada cuántos tics se recolocan las luces, y cada cuántos se reintenta quitar las que no se pudo. */
    private static final int CADA = 4, CADA_REPASO = 100;
    private static final int LUZ_HAZ = 15, LUZ_CERCA = 9;
    /** Cuánto se separa la luz del haz de lo que toca, y cuántos bloques más puede retroceder si hay algo en medio. */
    private static final double SEPARACION = 1.01D;
    private static final int RETROCESOS = 4;
    /** Cuántos tics dura la luz del flash de la cámara, y cada cuántos se puede volver a disparar. */
    private static final int FLASH_TICS = 8, FLASH_ESPERA = 10;

    private static final Set<UUID> ENCENDIDAS = new HashSet<>();
    /** Las luces que quiere tener ahora cada jugador, y con qué fuerza. */
    private static final Map<UUID, Map<GlobalPos, Integer>> PUESTAS = new HashMap<>();
    /** Las luces del flash que hay puestas y en qué tic se quitan. */
    private static final Map<GlobalPos, Long> FLASH = new HashMap<>();
    private static final Map<UUID, Long> ULTIMO_FLASH = new HashMap<>();
    /** Chunks recién cargados en los que hay luces: hay que mirar si alguna es huérfana. */
    private static final ConcurrentLinkedDeque<GlobalPos> POR_LIMPIAR = new ConcurrentLinkedDeque<>();
    /** Luces que no se pudieron quitar porque su chunk no estaba disponible: se reintenta de vez en cuando. */
    private static final Set<GlobalPos> PENDIENTES = new HashSet<>();

    /** Las {@code minecraft:light} que dejó puestas la linterna de antes y aún no se han quitado (por chunk). */
    private static final Map<GlobalPos, Set<BlockPos>> VIEJAS = new HashMap<>();
    private static MinecraftServer viejasDe;

    public static void definir(ForgeConfigSpec.Builder b) {
        ConfigServidor.definirEntero(b, ALCANCE, 12, 2, 32, "Linterna del móvil: hasta cuántos bloques llega el haz.");
    }

    public static void registrar() {
        MovilRed.alRecibir(APP.id(), "poner", (j, datos) -> cambiar(j, datos.readBoolean()));
    }

    private static LuzBlock luz() {
        return MovilRegistro.LUZ.get();
    }

    // ------------------------------------------------------------------ eventos

    @SubscribeEvent
    public static void tic(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.getServer() == null) return;
        MinecraftServer servidor = e.getServer();
        if (servidor.getTickCount() % CADA == 0)
            for (UUID id : new ArrayList<>(ENCENDIDAS)) {
                ServerPlayer j = servidor.getPlayerList().getPlayer(id);
                if (j != null) revisar(j);
                else apagarSinJugador(servidor, id);
            }
        if (!FLASH.isEmpty()) quitarFlashes(servidor, false);
        if (!POR_LIMPIAR.isEmpty() || servidor.getTickCount() % CADA_REPASO == 0) limpiarPendientes(servidor);
    }

    @SubscribeEvent
    public static void chunk(ChunkEvent.Load e) {
        if (e.getLevel() instanceof ServerLevel l && e.getChunk() instanceof LevelChunk c) alCargarChunk(l, c);
    }

    @SubscribeEvent
    public static void sale(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer j) alSalir(j);
    }

    @SubscribeEvent
    public static void muere(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer j) alMorir(j);
    }

    @SubscribeEvent
    public static void cambiaDeMundo(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer j) revisar(j);
    }

    @SubscribeEvent
    public static void loVe(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof ServerPlayer otro && e.getEntity() instanceof ServerPlayer yo && encendida(otro.getUUID()))
            MovilRed.enviar(yo, APP.id(), "haz", b -> {
                b.writeVarInt(otro.getId());
                b.writeBoolean(true);
            });
    }

    @SubscribeEvent
    public static void arranca(ServerStartedEvent e) {
        leerViejas(e.getServer());
    }

    @SubscribeEvent
    public static void para(ServerStoppingEvent e) {
        apagarTodas(e.getServer());
        VIEJAS.clear();
        viejasDe = null;
    }

    /** Al salir del servidor: se apaga y no queda ninguna luz. */
    public static void alSalir(ServerPlayer j) {
        cambiar(j, false);
        ULTIMO_FLASH.remove(j.getUUID());
    }

    public static void alMorir(ServerPlayer j) {
        cambiar(j, false);
    }

    // ------------------------------------------------------------------ encender y apagar

    public static boolean encendida(UUID jugador) {
        return ENCENDIDAS.contains(jugador);
    }

    /** Enciende o apaga la linterna de ese jugador. Sin móvil (o retenido, o muerto, o de espectador) no se enciende. */
    public static void cambiar(ServerPlayer j, boolean encender) {
        boolean antes = encendida(j.getUUID());
        if (encender && puede(j)) {
            ENCENDIDAS.add(j.getUUID());
            iluminar(j);
        } else {
            ENCENDIDAS.remove(j.getUUID());
            quitarLuces(j.server, j.getUUID());
        }
        boolean ahora = encendida(j.getUUID());
        if (antes != ahora || encender != ahora) MovilRed.enviar(j, APP.id(), "estado", b -> b.writeBoolean(ahora));
        if (antes != ahora && !j.hasDisconnected()) avisarHaz(j, ahora);
    }

    /** Los que andan cerca (y él mismo) se enteran de si lleva el haz encendido, para dibujarlo. */
    private static void avisarHaz(ServerPlayer j, boolean encendido) {
        for (ServerPlayer o : j.serverLevel().players())
            if (o == j || o.distanceToSqr(j) < 128 * 128)
                MovilRed.enviar(o, APP.id(), "haz", b -> {
                    b.writeVarInt(j.getId());
                    b.writeBoolean(encendido);
                });
    }

    private static void apagarSinJugador(MinecraftServer servidor, UUID id) {
        ENCENDIDAS.remove(id);
        quitarLuces(servidor, id);
    }

    private static boolean puede(ServerPlayer j) {
        return Movil.tieneMovil(j) && !MovilRed.retenido.test(j) && j.isAlive() && !j.isSpectator() && !j.hasDisconnected() && Apps.activa(APP.id());
    }

    /** Lo que se hace con cada linterna encendida unas veces por segundo: seguir al jugador o apagarse si ya no toca. */
    public static void revisar(ServerPlayer j) {
        if (!encendida(j.getUUID())) return;
        if (puede(j)) iluminar(j);
        else cambiar(j, false);
    }

    /** Apaga todas las linternas y quita sus luces y las del flash (al parar el servidor, antes de guardar el mundo). */
    public static void apagarTodas(MinecraftServer servidor) {
        for (UUID id : new ArrayList<>(PUESTAS.keySet())) quitarLuces(servidor, id);
        ENCENDIDAS.clear();
        quitarFlashes(servidor, true);
        limpiarPendientes(servidor);
        POR_LIMPIAR.clear();
        PENDIENTES.clear();
        ULTIMO_FLASH.clear();
    }

    /** Dónde va la luz del haz de ese jugador, o null si no hay hueco. */
    private static BlockPos dondeDaElHaz(ServerPlayer j) {
        ServerLevel l = j.serverLevel();
        Vec3 ojos = j.getEyePosition(), direccion = j.getLookAngle();
        Vec3 fin = ojos.add(direccion.scale(ConfigServidor.entero(ALCANCE)));
        BlockHitResult golpe = l.clip(new ClipContext(ojos, fin, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, j));
        boolean toca = golpe.getType() == HitResult.Type.BLOCK;
        Vec3 punto = toca ? golpe.getLocation() : fin;
        double recorrido = punto.distanceTo(ojos);
        for (int k = 0; k < RETROCESOS; k++) {
            double atras = (toca ? SEPARACION : 0.0D) + k;
            if (atras >= recorrido) break;
            BlockPos p = BlockPos.containing(punto.subtract(direccion.scale(atras)));
            BlockState s = l.getBlockState(p);
            if (s.isAir() || s.is(luz())) return p;
        }
        return null;
    }

    /** Pone las luces de ese jugador donde tocan ahora y quita las que ya no. */
    public static void iluminar(ServerPlayer j) {
        ServerLevel l = j.serverLevel();
        ResourceKey<Level> dimension = l.dimension();
        Map<GlobalPos, Integer> quiero = new LinkedHashMap<>();
        quiero.put(GlobalPos.of(dimension, BlockPos.containing(j.getEyePosition())), LUZ_CERCA);
        BlockPos haz = dondeDaElHaz(j);
        // si el haz da justo donde está el jugador, gana la luz fuerte
        if (haz != null) quiero.put(GlobalPos.of(dimension, haz), LUZ_HAZ);

        Map<GlobalPos, Integer> tengo = PUESTAS.computeIfAbsent(j.getUUID(), u -> new HashMap<>());
        // fuera las que ya no tocan (o las que cambian de fuerza)
        for (GlobalPos p : new ArrayList<>(tengo.keySet()))
            if (!tengo.get(p).equals(quiero.get(p))) {
                tengo.remove(p);
                quitarLuz(j.server, p);
            }
        // y dentro las nuevas, solo donde hay aire. Se mira el mundo cada vez: si algo se llevó la luz, se repone
        quiero.forEach((p, fuerza) -> {
            if (!l.isLoaded(p.pos()) || l.isOutsideBuildHeight(p.pos())) return;
            BlockState s = l.getBlockState(p.pos());
            if (s.isAir()) l.setBlock(p.pos(), luz().defaultBlockState().setValue(LuzBlock.FUERZA, fuerza), 2 | 16);
            else if (!s.is(luz())) return;
            tengo.put(p, fuerza);
        });
    }

    private static void quitarLuces(MinecraftServer servidor, UUID jugador) {
        Map<GlobalPos, Integer> tengo = PUESTAS.remove(jugador);
        if (tengo == null) return;
        for (GlobalPos p : tengo.keySet()) quitarLuz(servidor, p);
    }

    /** Si alguna linterna encendida (o un flash) quiere una luz en ese sitio. */
    private static boolean esDeAlguien(GlobalPos p) {
        if (FLASH.containsKey(p)) return true;
        for (Map<GlobalPos, Integer> suyas : PUESTAS.values())
            if (suyas.containsKey(p)) return true;
        return false;
    }

    /**
     * Quita la luz de ese sitio, si la hay y ya no es de nadie. Si su chunk no está disponible ahora mismo, se apunta
     * para reintentarlo (y, en cualquier caso, se quitará cuando el chunk vuelva a cargarse).
     */
    private static void quitarLuz(MinecraftServer servidor, GlobalPos p) {
        if (esDeAlguien(p)) return;
        ServerLevel l = servidor.getLevel(p.dimension());
        if (l == null) return;
        if (l.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(p.pos().getX()), SectionPos.blockToSectionCoord(p.pos().getZ())) == null) {
            PENDIENTES.add(p);
            return;
        }
        PENDIENTES.remove(p);
        if (l.getBlockState(p.pos()).is(luz())) l.setBlock(p.pos(), Blocks.AIR.defaultBlockState(), 2 | 16);
    }

    // ------------------------------------------------------------------ el flash de la cámara

    /**
     * El flash de la cámara: luz al máximo un instante delante del jugador y junto a él (con las mismas reglas: solo en
     * aire, y se quita solo). Es el gancho que usa la cámara.
     *
     * @return si ha saltado (no, sin móvil o si acaba de saltar)
     */
    public static boolean destello(ServerPlayer j) {
        if (!Movil.tieneMovil(j) || MovilRed.retenido.test(j)) return false;
        long ahora = j.server.getTickCount();
        Long ultimo = ULTIMO_FLASH.get(j.getUUID());
        if (ultimo != null && ahora - ultimo < FLASH_ESPERA) return false;
        ULTIMO_FLASH.put(j.getUUID(), ahora);
        ServerLevel l = j.serverLevel();
        Vec3 ojos = j.getEyePosition(), direccion = j.getLookAngle();
        for (double d : new double[]{0.9D, 3.5D}) {
            BlockPos p = BlockPos.containing(ojos.add(direccion.scale(d)));
            GlobalPos g = GlobalPos.of(l.dimension(), p);
            if (FLASH.containsKey(g) || !l.isLoaded(p) || l.isOutsideBuildHeight(p) || !l.getBlockState(p).isAir()) continue;
            l.setBlock(p, luz().defaultBlockState().setValue(LuzBlock.FUERZA, 15), 2 | 16);
            FLASH.put(g, ahora + FLASH_TICS);
        }
        return true;
    }

    private static void quitarFlashes(MinecraftServer servidor, boolean todas) {
        long ahora = servidor.getTickCount();
        for (Iterator<Map.Entry<GlobalPos, Long>> it = FLASH.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<GlobalPos, Long> e = it.next();
            if (!todas && ahora < e.getValue()) continue;
            it.remove();
            quitarLuz(servidor, e.getKey());
        }
    }

    // ------------------------------------------------------------------ restos

    /** Si en ese chunk hay alguna luz de linterna (mirando solo la paleta de cada sección: es barato). */
    public static boolean tieneLuces(LevelChunk chunk) {
        for (LevelChunkSection seccion : chunk.getSections())
            if (!seccion.hasOnlyAir() && seccion.maybeHas(s -> s.is(luz()))) return true;
        return false;
    }

    /** Al cargarse un chunk: si trae luces de linterna (o de la linterna de antes), se apunta para repasarlo al final del tic. */
    public static void alCargarChunk(ServerLevel l, LevelChunk chunk) {
        if (!MovilRegistro.LUZ.isPresent()) return;
        GlobalPos donde = GlobalPos.of(l.dimension(), chunk.getPos().getWorldPosition());
        if (tieneLuces(chunk) || hayViejas(donde)) POR_LIMPIAR.add(donde);
    }

    private static boolean hayViejas(GlobalPos chunk) {
        synchronized (VIEJAS) {
            return VIEJAS.containsKey(chunk);
        }
    }

    /** Repasa los chunks apuntados y las luces que no se pudieron quitar en su momento. */
    public static void limpiarPendientes(MinecraftServer servidor) {
        for (int i = POR_LIMPIAR.size(); i > 0; i--) {
            GlobalPos c = POR_LIMPIAR.poll();
            if (c == null) break;
            ServerLevel l = servidor.getLevel(c.dimension());
            if (l == null) continue;
            limpiarChunk(l, new ChunkPos(c.pos()));
            limpiarViejas(servidor, l, c);
        }
        for (GlobalPos p : new ArrayList<>(PENDIENTES)) {
            if (esDeAlguien(p)) PENDIENTES.remove(p);
            else quitarLuz(servidor, p);
        }
    }

    /** Quita las luces de linterna de ese chunk que no son de ninguna linterna encendida. */
    private static void limpiarChunk(ServerLevel l, ChunkPos donde) {
        LevelChunk chunk = l.getChunkSource().getChunkNow(donde.x, donde.z);
        if (chunk == null) return;
        LevelChunkSection[] secciones = chunk.getSections();
        for (int i = 0; i < secciones.length; i++) {
            LevelChunkSection seccion = secciones[i];
            if (seccion.hasOnlyAir() || !seccion.maybeHas(s -> s.is(luz()))) continue;
            int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int x = 0; x < 16; x++)
                for (int y = 0; y < 16; y++)
                    for (int z = 0; z < 16; z++) {
                        if (!seccion.getBlockState(x, y, z).is(luz())) continue;
                        BlockPos p = new BlockPos(donde.getMinBlockX() + x, y0 + y, donde.getMinBlockZ() + z);
                        if (!esDeAlguien(GlobalPos.of(l.dimension(), p))) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
                    }
        }
    }

    // ------------------------------------------------------------------ las luces de la linterna de antes

    /**
     * Lee una vez las luces que la linterna de antes apuntó en {@code data/miscelanea_linterna.dat} (sin tocar el
     * archivo) y deja la lista en los datos del móvil nuevo; cada una se quita (si sigue siendo una
     * {@code minecraft:light}) cuando se carga su chunk, y sale de la lista.
     */
    public static void leerViejas(MinecraftServer servidor) {
        synchronized (VIEJAS) {
            VIEJAS.clear();
            viejasDe = servidor;
        }
        DatosMovil d = DatosMovil.de(servidor);
        CompoundTag mio = d.general(APP.id());
        if (!mio.getBoolean("viejas_leidas")) {
            ListTag lista = new ListTag();
            Path archivo = DatosGuardados.archivo(servidor, "miscelanea_linterna");
            if (Files.isRegularFile(archivo)) {
                try {
                    ListTag luces = NbtIo.readCompressed(archivo.toFile()).getCompound("data").getList("luces", Tag.TAG_COMPOUND);
                    for (int i = 0; i < luces.size(); i++) lista.add(luces.getCompound(i).copy());
                } catch (Exception e) {
                    Miscelanea.LOGGER.warn("[Móvil] No se ha podido leer {}: las luces que dejó la linterna de antes no se quitarán solas", archivo, e);
                }
            }
            mio.putBoolean("viejas_leidas", true);
            mio.put("viejas", lista);
            d.cambiado();
        }
        ListTag lista = mio.getList("viejas", Tag.TAG_COMPOUND);
        synchronized (VIEJAS) {
            for (int i = 0; i < lista.size(); i++) {
                GlobalPos p = viejaDe(lista.getCompound(i));
                if (p == null) continue;
                GlobalPos chunk = GlobalPos.of(p.dimension(), new ChunkPos(p.pos()).getWorldPosition());
                VIEJAS.computeIfAbsent(chunk, c -> new HashSet<>()).add(p.pos());
            }
        }
        // las de los chunks que ya están cargados (los del sitio de aparición)
        for (GlobalPos chunk : new ArrayList<>(VIEJAS.keySet())) POR_LIMPIAR.add(chunk);
    }

    private static GlobalPos viejaDe(CompoundTag t) {
        ResourceLocation dim = ResourceLocation.tryParse(t.getString("d"));
        if (dim == null) return null;
        return GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(t.getLong("p")));
    }

    /** Cuántas luces de la linterna de antes quedan por quitar. */
    public static int viejasPendientes() {
        synchronized (VIEJAS) {
            int n = 0;
            for (Set<BlockPos> s : VIEJAS.values()) n += s.size();
            return n;
        }
    }

    private static void limpiarViejas(MinecraftServer servidor, ServerLevel l, GlobalPos chunk) {
        Set<BlockPos> aqui;
        synchronized (VIEJAS) {
            if (viejasDe != servidor) return;
            aqui = VIEJAS.remove(chunk);
        }
        if (aqui == null) return;
        if (l.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(chunk.pos().getX()), SectionPos.blockToSectionCoord(chunk.pos().getZ())) == null) {
            synchronized (VIEJAS) {
                VIEJAS.put(chunk, aqui);
            }
            return;
        }
        int quitadas = 0;
        for (BlockPos p : aqui) {
            BlockState s = l.getBlockState(p);
            // si le ha entrado agua, se deja el agua
            if (s.is(Blocks.LIGHT)) {
                l.setBlock(p, s.getFluidState().createLegacyBlock(), 3);
                quitadas++;
            }
        }
        // fuera de la lista guardada las de este chunk: ya no se vuelven a mirar
        DatosMovil d = DatosMovil.de(servidor);
        ListTag lista = d.general(APP.id()).getList("viejas", Tag.TAG_COMPOUND);
        lista.removeIf(t -> {
            GlobalPos p = viejaDe((CompoundTag) t);
            return p != null && p.dimension().equals(chunk.dimension()) && aqui.contains(p.pos());
        });
        d.general(APP.id()).put("viejas", lista);
        d.cambiado();
        if (quitadas > 0) Miscelanea.LOGGER.info("[Móvil] Quitadas {} luces que dejó puestas la linterna de antes", quitadas);
    }
}
