package com.miscelanea.movil.fotos;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.linterna.Linterna;
import com.miscelanea.movil.red.MovilRed;
import net.minecraft.Util;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * El flash de la cámara (lo que Miscelánea tenía y Nova 3 no): al hacer una foto con el flash, el servidor pone luz de
 * verdad un instante delante del jugador ({@link Linterna#destello}, con el bloque de luz de la linterna, que se quita
 * solo) y, si {@code movil.camara.flash_deslumbra}, a los que estén delante mirándole les llega un fogonazo
 * ({@code camara/deslumbrar}, con la fuerza) que les tapa la pantalla de blanco un momento.
 *
 * <p><b>No es un arma.</b> El cliente pide {@code camara/flash} (sin datos) justo antes de hacer la foto, para que la luz
 * salga en ella. La luz sale enseguida (con el ritmo de la linterna: un flash cada medio segundo como mucho), pero el
 * fogonazo solo sale cuando llega de verdad la foto de ese flash (su subida entera, como mucho {@link #MS_ESPERA_FOTO}
 * ms después: {@link #alLlegarFoto}), o al empezar un vídeo con flash ({@code camara/grabando}: un fogonazo por vídeo).
 * Un flash sin foto no deslumbra a nadie. Además, a cada víctima le llega como mucho un fogonazo cada
 * {@link #MS_ENTRE_DESLUMBRES} ms, con el PvP apagado no deslumbra a ningún jugador, y lo demás lo decide el servidor:
 * quién está delante, a qué distancia, si le está mirando y si hay algo en medio. Los que están en vanish no deslumbran
 * a nadie que no pueda verlos.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class Flash {

    private Flash() {}

    public static final String DESLUMBRA = "movil.camara.flash_deslumbra";
    /** Hasta dónde llega el fogonazo (bloques). */
    public static final double ALCANCE = 20.0D;
    /** Lo que puede tardar en llegar la foto de un flash; y lo que pasa, como poco, entre dos fogonazos a la misma víctima. */
    public static final long MS_ESPERA_FOTO = 4_000L, MS_ENTRE_DESLUMBRES = 3_000L;

    /** Entre quién se busca a los deslumbrados. Solo se cambia en las pruebas (los jugadores de mentira no están en el mundo). */
    public static Function<ServerPlayer, Collection<ServerPlayer>> candidatos = j -> j.serverLevel().players();
    /** La hora (ms). Solo se cambia en las pruebas. */
    public static LongSupplier ahora = Util::getMillis;

    /** Flashes que esperan su foto: jugador → cuándo. */
    private static final Map<UUID, Long> ESPERANDO_FOTO = new HashMap<>();
    /** Vídeos en marcha: jugador → hasta cuándo vale (lo más que puede durar un vídeo, con margen). */
    private static final Map<UUID, Long> GRABANDO = new HashMap<>();
    /** Los que ya han dado el fogonazo del vídeo que graban. */
    private static final Set<UUID> FLASH_DEL_VIDEO = new HashSet<>();
    /** Víctima → cuándo le llegó el último fogonazo. */
    private static final Map<UUID, Long> DESLUMBRADOS = new HashMap<>();

    static void definir(ForgeConfigSpec.Builder b) {
        ConfigServidor.definirBool(b, DESLUMBRA, true, "Cámara: el flash deslumbra un momento a los que estén delante mirando a la cámara (y da luz un instante). Solo al hacer una foto de verdad o al empezar un vídeo, como mucho una vez cada 3 s a cada uno, y nunca a jugadores con el PvP apagado.");
    }

    static void registrar() {
        MovilRed.alRecibir(Fotos.CAMARA.id(), "flash", (j, b) -> pedir(j));
        MovilRed.alRecibir(Fotos.CAMARA.id(), "grabando", (j, b) -> grabando(j, b.readBoolean()));
    }

    @SubscribeEvent
    public static void sale(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID u = e.getEntity().getUUID();
        ESPERANDO_FOTO.remove(u);
        GRABANDO.remove(u);
        FLASH_DEL_VIDEO.remove(u);
        DESLUMBRADOS.remove(u);
    }

    @SubscribeEvent
    public static void parado(ServerStoppedEvent e) {
        reiniciar();
    }

    /** Se olvida de todo (al parar y en las pruebas). */
    public static void reiniciar() {
        ESPERANDO_FOTO.clear();
        GRABANDO.clear();
        FLASH_DEL_VIDEO.clear();
        DESLUMBRADOS.clear();
    }

    /**
     * Ese jugador pide el flash: luz un instante y el chasquido. El fogonazo sale ya si está grabando un vídeo (el
     * primero de ese vídeo); si no, se queda esperando a que llegue su foto.
     */
    public static void pedir(ServerPlayer j) {
        if (!Linterna.destello(j)) return;
        j.level().playSound(null, j.getX(), j.getY(), j.getZ(), MovilRegistro.OBTURADOR.get(), SoundSource.PLAYERS, 0.25F, 1.8F);
        UUID u = j.getUUID();
        if (grabando(u)) {
            if (FLASH_DEL_VIDEO.add(u)) deslumbrar(j);
            return;
        }
        ESPERANDO_FOTO.put(u, ahora.getAsLong());
    }

    /** Ha llegado entera una foto de ese jugador: si su flash la estaba esperando, sale el fogonazo. */
    public static List<ServerPlayer> alLlegarFoto(ServerPlayer j) {
        Long cuando = ESPERANDO_FOTO.remove(j.getUUID());
        if (cuando == null || ahora.getAsLong() - cuando > MS_ESPERA_FOTO) return List.of();
        return deslumbrar(j);
    }

    /** Si ese jugador está grabando un vídeo ahora (según lo que ha dicho, y como mucho lo que puede durar uno). */
    public static boolean grabando(UUID u) {
        Long hasta = GRABANDO.get(u);
        if (hasta == null) return false;
        if (ahora.getAsLong() <= hasta) return true;
        GRABANDO.remove(u);
        FLASH_DEL_VIDEO.remove(u);
        return false;
    }

    /** Ese jugador empieza o deja de grabar un vídeo (lo dice su cámara). Sin vídeos en el servidor, no cuenta. */
    public static void grabando(ServerPlayer j, boolean empieza) {
        UUID u = j.getUUID();
        if (!empieza) {
            GRABANDO.remove(u);
            FLASH_DEL_VIDEO.remove(u);
            return;
        }
        if (grabando(u) || Videos.porJugador() <= 0) return;
        GRABANDO.put(u, ahora.getAsLong() + Videos.maxSegundos() * 1000L + 2_000L);
        FLASH_DEL_VIDEO.remove(u);
    }

    /**
     * El fogonazo del flash de ese jugador a los que le miren de frente (si deslumbra, el PvP está puesto y a cada uno no
     * le ha llegado otro hace nada).
     *
     * @return a quién ha deslumbrado
     */
    public static List<ServerPlayer> deslumbrar(ServerPlayer j) {
        List<ServerPlayer> deslumbrados = new ArrayList<>();
        if (!ConfigServidor.bool(DESLUMBRA) || !j.server.isPvpAllowed()) return deslumbrados;
        ServerLevel l = j.serverLevel();
        Vec3 ojo = j.getEyePosition(), dir = j.getLookAngle();
        long t = ahora.getAsLong();
        for (ServerPlayer o : candidatos.apply(j)) {
            if (o == j || o.getUUID().equals(j.getUUID()) || o.level() != l || !Agenda.verConectado.test(o, j.getUUID())) continue;
            Long antes = DESLUMBRADOS.get(o.getUUID());
            if (antes != null && t - antes < MS_ENTRE_DESLUMBRES) continue;
            float fuerza = fuerza(ojo, dir, o.getEyePosition(), o.getLookAngle());
            if (fuerza <= 0.1F) continue;
            if (l.clip(new ClipContext(ojo, o.getEyePosition(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, j)).getType() != HitResult.Type.MISS)
                continue;
            deslumbrados.add(o);
            DESLUMBRADOS.put(o.getUUID(), t);
            MovilRed.enviar(o, Fotos.CAMARA.id(), "deslumbrar", b -> b.writeFloat(fuerza));
            com.miscelanea.logros.LogrosMiscelanea.dar(j, "flash");
        }
        return deslumbrados;
    }

    /**
     * Lo fuerte que le llega el flash (0 a 1) a quien tiene los ojos en {@code otro} y mira hacia {@code mira}, si la
     * cámara está en {@code ojo} y apunta hacia {@code dir}: más cuanto más cerca, más de frente le apunta y más mira él a
     * la cámara. 0 si está detrás, de espaldas o demasiado lejos.
     */
    public static float fuerza(Vec3 ojo, Vec3 dir, Vec3 otro, Vec3 mira) {
        Vec3 a = otro.subtract(ojo);
        double dist = a.length();
        if (dist > ALCANCE || dist < 0.1) return 0;
        Vec3 an = a.normalize();
        double delante = dir.dot(an), leMira = mira.dot(an.scale(-1));
        if (delante < 0.55 || leMira < 0.3) return 0;
        return (float) Math.min(1, (1.2 - dist / ALCANCE) * delante * leMira * 1.4);
    }
}
