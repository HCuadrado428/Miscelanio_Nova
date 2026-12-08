package com.miscelanea.pociones;

import com.miscelanea.ConfigServidor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Lo que hacen en el servidor las pociones de la tanda 3 que se traen de Nova 3 (rarezas, rol y pantalla; miedo,
 * sedante y estática se quedan las de Miscelánea). Lo llama {@link TicPociones} en cada tic de cada criatura. La
 * mayoría solo se dibujan (y solo en el cliente de quien la toma o de quien la ve): aquí se decide lo que cambia el
 * juego.
 * <ul>
 *   <li><b>Fantasma</b>: los monstruos no lo eligen como objetivo (salvo si les ha pegado). Esconderlo es cosa del
 *       cliente de los demás, con la marca que se reparte.</li>
 *   <li><b>Imán</b>: atrae los objetos sueltos cercanos que ve (no la experiencia: el juego ya la atrae sola), pero no
 *       los de otro jugador (los que tiró, los que son para él, los que soltó al morir) ni los que están más cerca de
 *       otro jugador. Agachado no atrae. Coste acotado: mira como mucho {@link #MAX_CANDIDATOS_IMAN} objetos, mueve
 *       {@link #MAX_IMAN}, mira si los ve cada {@link #VISTA_IMAN} tics y solo manda el paquete de movimiento si
 *       cambia.</li>
 *   <li><b>Visión térmica y camaleón</b>: ventajas de PvP con tope de duración (configurable); la de distancia de la
 *       térmica es {@link #RADIO_TERMICA}.</li>
 * </ul>
 */
public final class Rarezas {

    private Rarezas() {}

    /** Visión térmica: hasta dónde se ve a los seres vivos a través de las paredes. */
    public static final double RADIO_TERMICA = 24.0D;
    /** Imán: radio de la normal y de la fuerte, y cuántos objetos como mucho mueve a la vez. */
    public static final double RADIO_IMAN = 6.0D, RADIO_IMAN_FUERTE = 10.0D;
    public static final int MAX_IMAN = 48;
    /** Imán: cuántos objetos sueltos se miran como mucho en cada vuelta. */
    public static final int MAX_CANDIDATOS_IMAN = 64;
    /** Imán: cuántos objetos se miraron en la última vuelta (para las pruebas). */
    public static int imanMirados;
    /** Imán: cada cuántos tics se vuelve a mirar si ve un objeto. */
    public static final int VISTA_IMAN = 10;
    static void tic(LivingEntity e, ServerLevel nivel, DatosPociones datos) {
        tope(e, Pociones.VISION_TERMICA, Pociones.MAX_TERMICA);
        tope(e, Pociones.CAMALEON, Pociones.MAX_CAMALEON);
        if (TicPociones.tiene(e, Pociones.IMAN)) iman(e, nivel);
    }

    // ------------------------------------------------------------------ topes de duración

    /**
     * Si dura más de lo que deja la configuración (o es infinita), se recorta a eso. Se cambia solo la duración (se pasa
     * por su NBT): lo demás, también el efecto más flojo que tenga escondido debajo, se queda como estaba.
     */
    private static void tope(LivingEntity e, Pocion p, String clave) {
        MobEffectInstance i = e.getEffect(p.efecto());
        if (i == null) return;
        int max = ConfigServidor.entero(clave) * Pociones.SEGUNDO;
        if (!i.isInfiniteDuration() && i.getDuration() <= max) return;
        CompoundTag t = i.save(new CompoundTag());
        t.putInt("Duration", max);
        MobEffectInstance recortada = MobEffectInstance.load(t);
        if (recortada != null) e.forceAddEffect(recortada, null);
    }

    // ------------------------------------------------------------------ fantasma

    /** Fantasma: un monstruo no le fija como objetivo, salvo que le haya pegado él. */
    public static boolean fantasmaParaMobs(Mob m, LivingEntity objetivo) {
        return TicPociones.tiene(objetivo, Pociones.FANTASMA) && m.getLastHurtByMob() != objetivo;
    }

    // ------------------------------------------------------------------ imán

    private static void iman(LivingEntity e, ServerLevel nivel) {
        if ((e.tickCount + e.getId()) % 2 != 0 || e.isSpectator() || e.isShiftKeyDown() || !e.isAlive()) return;
        MobEffectInstance i = e.getEffect(Pociones.IMAN.efecto());
        double r = i != null && i.getAmplifier() > 0 ? RADIO_IMAN_FUERTE : RADIO_IMAN;
        Vec3 centro = e.position().add(0.0D, e.getBbHeight() * 0.5D, 0.0D);
        // como mucho MAX_CANDIDATOS_IMAN: con un montón de objetos en el suelo, el coste no crece
        List<ItemEntity> objetos = new ArrayList<>();
        nivel.getEntities(EntityTypeTest.forClass(ItemEntity.class), new AABB(centro, centro).inflate(r),
                o -> o.isAlive() && !o.hasPickUpDelay(), objetos, MAX_CANDIDATOS_IMAN);
        imanMirados = objetos.size();
        if (objetos.isEmpty()) return;
        // los demás jugadores que pueden estar más cerca de algún objeto que él
        List<Player> otros = new ArrayList<>();
        for (ServerPlayer j : TicPociones.Cercanos.jugadores.apply(e))
            if (j != e && j.level() == nivel && TicPociones.cuenta(j) && j.distanceToSqr(centro) <= 4.0D * r * r) otros.add(j);
        long ahora = nivel.getGameTime();
        int n = 0;
        for (ItemEntity o : objetos) {
            if (n >= MAX_IMAN) break;
            Vec3 dif = centro.subtract(o.position());
            double d = dif.length();
            if (d > r || d < 0.6D || deOtro(e, o, nivel) || masCercaDeOtro(e, o, otros) || !loVe(e, o, ahora)) continue;
            n++;
            // hacia el centro, más deprisa cuanto más cerca, y como mucho medio bloque por tic
            Vec3 antes = o.getDeltaMovement();
            Vec3 v = antes.scale(0.6D).add(dif.scale((0.18D + 0.6D / (d + 1.0D)) / d));
            if (v.lengthSqr() > 0.25D) v = v.normalize().scale(0.5D);
            o.setDeltaMovement(v);
            // el paquete de movimiento, solo si no iba ya hacia él (los clientes lo siguen moviendo solos)
            if (!yaVa(antes, v, dif.scale(1.0D / d))) o.hurtMarked = true;
        }
    }

    /** Si es de otro: lo tiró otro jugador, es para otro o lo soltó otro al morir. */
    static boolean deOtro(LivingEntity e, ItemEntity o, ServerLevel nivel) {
        ObjetoSuelto s = (ObjetoSuelto) o;
        return ajeno(e, s.miscelanea$lanzador(), nivel) || ajeno(e, s.miscelanea$para(), nivel) || ajeno(e, s.miscelanea$deMuerto(), nivel);
    }

    /**
     * Si ese id es de otro que cuenta como dueño: un jugador (esté o no conectado). Lo que tira un aldeano, un zorro o un
     * delfín (que el juego también apunta) no es de nadie.
     */
    private static boolean ajeno(LivingEntity e, UUID id, ServerLevel nivel) {
        if (id == null || id.equals(e.getUUID())) return false;
        Entity quien = nivel.getEntity(id);
        return quien == null || quien instanceof Player;
    }

    private static boolean masCercaDeOtro(LivingEntity e, ItemEntity o, List<Player> otros) {
        if (otros.isEmpty()) return false;
        double suya = e.distanceToSqr(o);
        for (Player j : otros) if (j.distanceToSqr(o) < suya) return true;
        return false;
    }

    /** Si lo ve: se mira cada {@link #VISTA_IMAN} tics (o si lo mira otro) y se guarda en el objeto. */
    private static boolean loVe(LivingEntity e, ItemEntity o, long ahora) {
        ObjetoSuelto s = (ObjetoSuelto) o;
        if (s.miscelanea$vistoPor() != e.getId() || ahora - s.miscelanea$vistoEn() >= VISTA_IMAN) s.miscelanea$visto(ahora, e.getId(), e.hasLineOfSight(o));
        return s.miscelanea$visto();
    }

    /** Si ya iba casi igual de deprisa hacia él y sin irse de lado. */
    private static boolean yaVa(Vec3 antes, Vec3 ahora, Vec3 hacia) {
        double vAntes = antes.dot(hacia), vAhora = ahora.dot(hacia);
        return vAntes > 0.0D && vAntes >= 0.8D * vAhora && antes.subtract(hacia.scale(vAntes)).lengthSqr() < 0.01D;
    }
}
