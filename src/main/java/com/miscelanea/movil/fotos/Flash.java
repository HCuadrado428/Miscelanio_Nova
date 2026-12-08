package com.miscelanea.movil.fotos;

import com.miscelanea.ConfigServidor;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.linterna.Linterna;
import com.miscelanea.movil.red.MovilRed;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * El flash de la cámara (lo que Miscelánea tenía y Nova 3 no): al hacer una foto con el flash, el servidor pone luz de
 * verdad un instante delante del jugador ({@link Linterna#destello}, con el bloque de luz de la linterna, que se quita
 * solo) y, si {@code movil.camara.flash_deslumbra}, a los que estén delante mirándole les llega un fogonazo
 * ({@code camara/deslumbrar}, con la fuerza) que les tapa la pantalla de blanco un momento.
 *
 * <p>El cliente solo pide {@code camara/flash} (sin datos). Lo demás lo decide el servidor: el ritmo (el de la
 * linterna: un flash cada medio segundo como mucho), quién está delante, a qué distancia, si le está mirando y si hay
 * algo en medio. Los que están en vanish no deslumbran a nadie que no pueda verlos.
 */
public final class Flash {

    private Flash() {}

    public static final String DESLUMBRA = "movil.camara.flash_deslumbra";
    /** Hasta dónde llega el fogonazo (bloques). */
    public static final double ALCANCE = 20.0D;

    /** Entre quién se busca a los deslumbrados. Solo se cambia en las pruebas (los jugadores de mentira no están en el mundo). */
    public static Function<ServerPlayer, Collection<ServerPlayer>> candidatos = j -> j.serverLevel().players();

    static void definir(ForgeConfigSpec.Builder b) {
        ConfigServidor.definirBool(b, DESLUMBRA, true, "Cámara: el flash deslumbra un momento a los que estén delante mirando a la cámara (y da luz un instante).");
    }

    static void registrar() {
        MovilRed.alRecibir(Fotos.CAMARA.id(), "flash", (j, b) -> disparar(j));
    }

    /**
     * Ese jugador dispara el flash: luz un instante, el chasquido y el fogonazo a los que le miren de frente.
     *
     * @return a quién ha deslumbrado (vacío si el flash no ha salido: demasiado seguido, o sin sitio para la luz)
     */
    public static List<ServerPlayer> disparar(ServerPlayer j) {
        List<ServerPlayer> deslumbrados = new ArrayList<>();
        if (!Linterna.destello(j)) return deslumbrados;
        j.level().playSound(null, j.getX(), j.getY(), j.getZ(), MovilRegistro.OBTURADOR.get(), SoundSource.PLAYERS, 0.25F, 1.8F);
        if (!ConfigServidor.bool(DESLUMBRA)) return deslumbrados;
        ServerLevel l = j.serverLevel();
        Vec3 ojo = j.getEyePosition(), dir = j.getLookAngle();
        for (ServerPlayer o : candidatos.apply(j)) {
            if (o == j || o.getUUID().equals(j.getUUID()) || o.level() != l || !Agenda.verConectado.test(o, j.getUUID())) continue;
            float fuerza = fuerza(ojo, dir, o.getEyePosition(), o.getLookAngle());
            if (fuerza <= 0.1F) continue;
            if (l.clip(new ClipContext(ojo, o.getEyePosition(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, j)).getType() != HitResult.Type.MISS)
                continue;
            deslumbrados.add(o);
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
