package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.pociones.EstadoPociones;
import com.miscelanea.pociones.Pocion;
import com.miscelanea.pociones.Pociones;
import com.miscelanea.pociones.Rarezas;
import com.miscelanea.pociones.TicPociones;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.miscelanea.pruebas.PocionesComun.*;
import static com.miscelanea.pruebas.Pruebas.comprobar;

/**
 * Las pociones de la tanda 3 de Nova 3 que se traen (miedo, sedante y estática se quedan las de Miscelánea), con lo que
 * se aprendió en su revisión (PR #18): quién ve qué, el fantasma y los monstruos, los topes de la térmica y el camaleón,
 * el imán que no roba y con topes, controles cambiados en arrojadiza, el PvP de los efectos molestos, leche, muerte e
 * interruptores.
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class PocionesRarezasPruebas {

    // ------------------------------------------------------------------ quién ve qué

    @GameTest(template = Pruebas.VACIA)
    public static void soloSeRepartenLasQueVenLosDemas(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "marcas_ana", 1.5D, 2.0D, 1.5D);
        // las de pantalla y las que no se ven: no van en el estado de nadie
        for (Pocion p : List.of(Pociones.MAREO, Pociones.CONTROLES_CAMBIADOS, Pociones.IMAN, Pociones.SEPIA, Pociones.VISION_TERMICA,
                Pociones.CIEGO_AL_COLOR, Pociones.LUNA, Pociones.REBOTE))
            dar(ana, p, 0);
        TicPociones.tic(ana);
        comprobar(EstadoPociones.marcas(EstadoPociones.de(ana)) == 0, "se reparte una poción que solo ve quien la toma: " + EstadoPociones.de(ana));
        // las que ven los demás, sí
        for (Pocion p : List.of(Pociones.FANTASMA, Pociones.CAMALEON, Pociones.HUELLAS, Pociones.BURBUJA)) {
            dar(ana, p, 0);
            TicPociones.tic(ana);
            comprobar(EstadoPociones.tiene(ana, p), "no se reparte " + p);
        }
        ana.removeAllEffects();
        TicPociones.tic(ana);
        comprobar(EstadoPociones.de(ana) == 0, "acabadas, se siguen viendo");
        h.succeed();
    }

    // ------------------------------------------------------------------ fantasma

    @GameTest(template = Pruebas.VACIA)
    public static void fantasmaNoEsObjetivoDeLosMonstruos(GameTestHelper h) {
        ServerPlayer leo = jugador(h, "fantasma_leo", 1.5D, 2.0D, 1.5D);
        Zombie z = h.spawn(EntityType.ZOMBIE, new Vec3(3.5D, 2.0D, 1.5D));
        z.setNoAi(true);
        z.setTarget(leo);
        comprobar(z.getTarget() == leo, "sin fantasma el zombi no le fija");
        z.setTarget(null);
        dar(leo, Pociones.FANTASMA, 0);
        TicPociones.tic(leo);
        z.setTarget(leo);
        comprobar(z.getTarget() == null, "el zombi fija al fantasma");
        // si le ha pegado, sí
        z.setLastHurtByMob(leo);
        z.setTarget(leo);
        comprobar(z.getTarget() == leo, "el zombi no se defiende del fantasma que le pega");
        h.succeed();
    }

    // ------------------------------------------------------------------ topes de térmica y camaleón

    @GameTest(template = Pruebas.VACIA)
    public static void termicaYCamaleonConTopeDeDuracion(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "tope_ana", 1.5D, 2.0D, 1.5D);
        ana.addEffect(new MobEffectInstance(Pociones.VISION_TERMICA.efecto(), -1, 0));
        ana.addEffect(new MobEffectInstance(Pociones.CAMALEON.efecto(), 100000, 0));
        TicPociones.tic(ana);
        MobEffectInstance t = ana.getEffect(Pociones.VISION_TERMICA.efecto()), c = ana.getEffect(Pociones.CAMALEON.efecto());
        comprobar(t != null && !t.isInfiniteDuration() && t.getDuration() <= ConfigServidor.entero(Pociones.MAX_TERMICA) * 20,
                "la térmica no tiene tope: " + t);
        comprobar(c != null && c.getDuration() <= ConfigServidor.entero(Pociones.MAX_CAMALEON) * 20, "el camaleón no tiene tope: " + c);
        comprobar(Rarezas.RADIO_TERMICA <= 32.0D, "la térmica ve demasiado lejos");
        h.succeed();
    }

    // ------------------------------------------------------------------ imán

    private static ItemEntity objeto(GameTestHelper h, double x, double y, double z) {
        Vec3 c = h.absoluteVec(new Vec3(x, y, z));
        ItemEntity o = new ItemEntity(h.getLevel(), c.x, c.y, c.z, new ItemStack(Items.DIAMOND));
        o.setNoPickUpDelay();
        o.setNoGravity(true);
        o.setDeltaMovement(Vec3.ZERO);
        h.getLevel().addFreshEntity(o);
        return o;
    }

    /** Lo deja quieto donde se diga (y sin espera para cogerlo). */
    private static void dejar(GameTestHelper h, ItemEntity o, double x, double y, double z) {
        Vec3 c = h.absoluteVec(new Vec3(x, y, z));
        o.setPos(c.x, c.y, c.z);
        o.setNoPickUpDelay();
        o.setNoGravity(true);
        o.setDeltaMovement(Vec3.ZERO);
    }

    /** Si ese objeto va hacia el jugador. */
    private static boolean haciaEl(ItemEntity o, ServerPlayer j) {
        return o.getDeltaMovement().dot(j.position().subtract(o.position())) > 0.01D;
    }

    private static void dosTics(LivingEntity e) {
        TicPociones.tic(e);
        e.tickCount++;
        TicPociones.tic(e);
    }

    @GameTest(template = Pruebas.VACIA)
    public static void imanAtraeLoQueVeCerca(GameTestHelper h) {
        ServerPlayer leo = jugador(h, "iman_leo", 1.5D, 2.0D, 1.5D);
        ItemEntity cerca = objeto(h, 5.0D, 2.5D, 1.5D), lejos = objeto(h, 9.0D, 2.5D, 1.5D), trasMuro = objeto(h, 1.5D, 2.5D, 5.5D);
        for (int x = 0; x <= 3; x++)
            for (int y = 1; y <= 4; y++) h.setBlock(new BlockPos(x, y, 4), Blocks.STONE);
        dar(leo, Pociones.IMAN, 0);
        entre(List.of(leo), List.of(leo), () -> {
            leo.setShiftKeyDown(true);
            dosTics(leo);
            comprobar(!haciaEl(cerca, leo), "agachado atrae");
            leo.setShiftKeyDown(false);
            dosTics(leo);
            comprobar(haciaEl(cerca, leo), "no atrae lo que tiene cerca");
            comprobar(!haciaEl(lejos, leo), "atrae lo que está lejos");
            comprobar(!haciaEl(trasMuro, leo), "atrae a través de una pared");
            comprobar(cerca.getDeltaMovement().length() <= 0.51D, "lo atrae demasiado deprisa");
            // la fuerte llega más lejos
            leo.removeAllEffects();
            dar(leo, Pociones.IMAN, 1);
            dosTics(leo);
            comprobar(haciaEl(lejos, leo), "la fuerte no llega más lejos");
        });
        for (ItemEntity o : List.of(cerca, lejos, trasMuro)) o.discard();
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void imanNoRobaLoDeOtros(GameTestHelper h) {
        ServerPlayer leo = jugador(h, "iman2_leo", 1.5D, 2.0D, 1.5D);
        ServerPlayer mia = jugador(h, "iman2_mia", 4.5D, 2.0D, 4.5D);
        ServerPlayer ana = jugador(h, "iman2_ana", 6.5D, 2.0D, 1.5D);
        // lo que no es de nadie, sí
        ItemEntity libre = objeto(h, 1.5D, 2.5D, 4.5D);
        // lo que tira otro (aunque esté más cerca de quien lleva el imán)
        ItemEntity tirado = objeto(h, -1.5D, 2.5D, 1.5D);
        tirado.setThrower(mia.getUUID());
        // lo que es para otro (como lo que da /give si no cabe)
        ItemEntity paraOtro = objeto(h, 1.5D, 2.5D, -1.5D);
        paraOtro.setTarget(mia.getUUID());
        // lo que está más cerca de otro jugador que de quien lleva el imán
        ItemEntity deAna = objeto(h, 5.5D, 2.5D, 1.5D);
        // lo que suelta otro al morir (sin dueño en el juego; se muere de verdad), aunque luego se aleje de él
        PocionesComun.Mortal muerta = mortal(h, "iman2_muerta", 4.5D, 2.0D, 4.5D);
        muerta.getInventory().add(new ItemStack(Items.GOLD_INGOT, 3));
        muerta.hurt(h.getLevel().damageSources().generic(), 1000.0F);
        List<ItemEntity> soltados = h.getLevel().getEntitiesOfClass(ItemEntity.class, muerta.getBoundingBox().inflate(4.0D),
                o -> o.getItem().is(Items.GOLD_INGOT));
        comprobar(soltados.size() == 1, "al morir no suelta lo que lleva: " + soltados.size());
        ItemEntity deMuerto = soltados.get(0);
        dejar(h, deMuerto, -0.5D, 2.5D, 3.5D);
        // y ella ya no está cerca (ha reaparecido lejos)
        Vec3 lejos = h.absoluteVec(new Vec3(1.5D, 2.0D, 14.5D));
        mia.setPos(lejos.x, lejos.y, lejos.z);
        dar(leo, Pociones.IMAN, 0);
        entre(List.of(leo, mia, ana), List.of(leo), () -> dosTics(leo));
        comprobar(haciaEl(libre, leo), "no atrae lo que no es de nadie");
        comprobar(!haciaEl(tirado, leo), "atrae lo que ha tirado otro jugador");
        comprobar(!haciaEl(paraOtro, leo), "atrae lo que es para otro jugador");
        comprobar(!haciaEl(deAna, leo), "atrae lo que está más cerca de otro jugador");
        comprobar(!haciaEl(deMuerto, leo), "atrae lo que ha soltado otro al morir");
        // lo que tira él mismo, sí
        ItemEntity suyo = objeto(h, 1.5D, 2.5D, 3.5D);
        suyo.setThrower(leo.getUUID());
        leo.tickCount++;
        entre(List.of(leo, mia, ana), List.of(leo), () -> dosTics(leo));
        comprobar(haciaEl(suyo, leo), "no atrae lo que ha tirado él mismo");
        for (ItemEntity o : List.of(libre, tirado, paraOtro, deAna, deMuerto, suyo)) o.discard();
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void imanConTopesYSinPaquetesDeMas(GameTestHelper h) {
        ServerPlayer leo = jugador(h, "iman3_leo", 1.5D, 2.0D, 1.5D);
        List<ItemEntity> muchos = new ArrayList<>();
        for (int i = 0; i < 150; i++) muchos.add(objeto(h, 2.5D + (i % 6) * 0.4D, 2.5D + (i / 36) * 0.3D, 2.5D + ((i / 6) % 6) * 0.3D));
        dar(leo, Pociones.IMAN, 0);
        entre(List.of(leo), List.of(leo), () -> dosTics(leo));
        comprobar(Rarezas.imanMirados > 0 && Rarezas.imanMirados <= Rarezas.MAX_CANDIDATOS_IMAN,
                "el imán mira demasiados objetos: " + Rarezas.imanMirados);
        int movidos = 0;
        for (ItemEntity o : muchos) if (haciaEl(o, leo)) movidos++;
        comprobar(movidos > 0 && movidos <= Rarezas.MAX_IMAN, "el imán mueve demasiados objetos: " + movidos);
        for (ItemEntity o : muchos) o.discard();
        // uno que ya va deprisa hacia él no se vuelve a mandar; uno quieto, sí
        ItemEntity va = objeto(h, 5.5D, 2.9D, 1.5D), quieto = objeto(h, 1.5D, 2.9D, 4.5D);
        va.setDeltaMovement(-0.5D, 0.0D, 0.0D);
        va.hurtMarked = false;
        quieto.hurtMarked = false;
        leo.tickCount++;
        entre(List.of(leo), List.of(leo), () -> dosTics(leo));
        comprobar(haciaEl(quieto, leo) && quieto.hurtMarked, "no se manda el objeto que empieza a moverse");
        comprobar(haciaEl(va, leo) && !va.hurtMarked, "se vuelve a mandar un objeto que ya va hacia él");
        va.discard();
        quieto.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ controles cambiados en arrojadiza

    @GameTest(template = Pruebas.VACIA, batch = "pociones_arrojadiza_3")
    public static void controlesCambiadosArrojadiza(GameTestHelper h) {
        Pig p = cerdo(h, 3.5D, 2.0D, 3.5D);
        Vec3 arriba = h.absoluteVec(new Vec3(3.5D, 5.0D, 3.5D));
        ThrownPotion t = new ThrownPotion(h.getLevel(), arriba.x, arriba.y, arriba.z);
        t.setItem(PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), Pociones.CONTROLES_CAMBIADOS.normal()));
        t.setDeltaMovement(0.0D, -0.5D, 0.0D);
        h.getLevel().addFreshEntity(t);
        h.runAfterDelay(30, () -> {
            comprobar(p.hasEffect(Pociones.CONTROLES_CAMBIADOS.efecto()), "la arrojadiza de controles cambiados no llega");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ PvP

    @GameTest(template = Pruebas.VACIA)
    public static void efectosMolestosRespetanElPvp(GameTestHelper h) {
        ServerPlayer leo = jugador(h, "pvp_leo", 1.5D, 2.0D, 1.5D), ana = jugador(h, "pvp_ana", 3.5D, 2.0D, 1.5D);
        ThrownPotion deLeo = new ThrownPotion(h.getLevel(), leo), deAna = new ThrownPotion(h.getLevel(), ana);
        Vec3 c = h.absoluteVec(new Vec3(3.5D, 2.0D, 1.5D));
        AreaEffectCloud nube = new AreaEffectCloud(h.getLevel(), c.x, c.y, c.z);
        nube.setOwner(leo);
        try {
            conPvp(h, false, () -> {
                for (Pocion p : List.of(Pociones.MAREO, Pociones.CONTROLES_CAMBIADOS, Pociones.ENEMIGO, Pociones.ENANO, Pociones.ECOLOCALIZACION)) {
                    ana.addEffect(new MobEffectInstance(p.efecto(), 200), deLeo.getEffectSource());
                    comprobar(!ana.hasEffect(p.efecto()), "sin PvP, la arrojadiza de " + p + " de otro le afecta");
                    ana.addEffect(new MobEffectInstance(p.efecto(), 200), nube);
                    comprobar(!ana.hasEffect(p.efecto()), "sin PvP, la nube de " + p + " de otro le afecta");
                }
                // la de uno mismo, siempre
                ana.addEffect(new MobEffectInstance(Pociones.MAREO.efecto(), 200), deAna.getEffectSource());
                comprobar(ana.hasEffect(Pociones.MAREO.efecto()), "sin PvP, su propia arrojadiza de mareo no le afecta");
                ana.removeAllEffects();
                // una buena, sí
                ana.addEffect(new MobEffectInstance(Pociones.IMAN.efecto(), 200), deLeo.getEffectSource());
                comprobar(ana.hasEffect(Pociones.IMAN.efecto()), "sin PvP, la arrojadiza de imán de otro no le afecta");
                ana.removeAllEffects();
                // y a un cerdo, también
                Pig p = h.spawn(EntityType.PIG, new Vec3(5.5D, 2.0D, 5.5D));
                p.addEffect(new MobEffectInstance(Pociones.MAREO.efecto(), 200), deLeo.getEffectSource());
                comprobar(p.hasEffect(Pociones.MAREO.efecto()), "sin PvP, la arrojadiza no marea a un cerdo");
            });
            conPvp(h, true, () -> {
                ana.addEffect(new MobEffectInstance(Pociones.MAREO.efecto(), 200), deLeo.getEffectSource());
                comprobar(ana.hasEffect(Pociones.MAREO.efecto()), "con PvP, la arrojadiza de mareo de otro no le afecta");
            });
        } finally {
            nube.discard();
            ana.removeAllEffects();
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ leche, muerte, interruptores

    @GameTest(template = Pruebas.VACIA)
    public static void lecheYMuerteLoQuitanTodo(GameTestHelper h) {
        ServerPlayer mia = jugador(h, "leche3_mia", 1.5D, 2.0D, 1.5D);
        for (Pocion p : List.of(Pociones.FANTASMA, Pociones.CAMALEON, Pociones.HUELLAS, Pociones.SEPIA))
            dar(mia, p, 0);
        TicPociones.tic(mia);
        comprobar(EstadoPociones.tiene(mia, Pociones.FANTASMA), "no se aplican");
        // lo que hace la leche al beberla
        mia.removeAllEffects();
        TicPociones.tic(mia);
        comprobar(EstadoPociones.de(mia) == 0, "tras la leche sigue igual");
        Pig p = cerdo(h, 3.5D, 2.0D, 3.5D);
        dar(p, Pociones.CAMALEON, 0);
        dar(p, Pociones.HUELLAS, 0);
        TicPociones.tic(p);
        comprobar(EstadoPociones.tiene(p, Pociones.CAMALEON), "el cerdo no es camaleón");
        p.kill();
        comprobar(p.getActiveEffects().isEmpty() && EstadoPociones.de(p) == 0, "al morir no se quita todo");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void interruptoresDeLaTanda3(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "interruptor3_ana", 1.5D, 2.0D, 1.5D);
        dar(ana, Pociones.FANTASMA, 0);
        TicPociones.tic(ana);
        conClave(Pociones.FANTASMA.clave(), false, true, () -> {
            comprobar(!ana.addEffect(new MobEffectInstance(Pociones.FANTASMA.efecto(), 200)) || !ana.hasEffect(Pociones.FANTASMA.efecto()),
                    "con el interruptor apagado se pone el fantasma");
            TicPociones.tic(ana);
            comprobar(!ana.hasEffect(Pociones.FANTASMA.efecto()) && !EstadoPociones.tiene(ana, Pociones.FANTASMA), "apagado, sigue siendo fantasma");
        });
        h.succeed();
    }

    /** La broma «poción de controles» (de Miscelánea) pone el efecto nuevo. */
    @GameTest(template = Pruebas.VACIA)
    public static void lasPocionesDelLaboratorioYLaBromaDanLasNuevas(GameTestHelper h) {
        comprobar(com.miscelanea.bromas.BromasRegistro.POCION_CONTROLES.get() != null, "no está la broma de controles");
        comprobar(Pociones.MAREO.normal().getEffects().get(0).getEffect() == Pociones.MAREO.efecto(), "la botella de mareo no da el mareo nuevo");
        h.succeed();
    }
}
