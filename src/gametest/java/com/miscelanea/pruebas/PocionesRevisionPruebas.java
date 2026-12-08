package com.miscelanea.pruebas;

import com.miscelanea.Miscelanea;
import com.miscelanea.pociones.Espejismos;
import com.miscelanea.pociones.EstadoPociones;
import com.miscelanea.pociones.Pociones;
import com.miscelanea.pociones.Tamanos;
import com.miscelanea.pociones.TicPociones;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import static com.miscelanea.pruebas.PocionesComun.*;
import static com.miscelanea.pruebas.Pruebas.comprobar;

/**
 * Lo que Nova 3 aprendió en la revisión de la tanda 1 (PR #13): crecer no atraviesa paredes ni lleva a sitios
 * peligrosos, monturas a escala, reconectar y cambiar de dimensión mantienen el tamaño, el pisotón necesita una caída de
 * verdad, cupido respeta el PvP y se resiste agachado, la sed de sangre tiene tope contra jugadores, el espejismo nunca
 * imita a un admin y rebote y luna no echan del servidor por volar.
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class PocionesRevisionPruebas {

    private static Pig quieto(GameTestHelper h, double x, double y, double z) {
        Pig p = cerdo(h, x, y, z);
        p.setNoAi(true);
        return p;
    }

    /** Un hueco de 1×alto×1 cerrado por piedra por todos lados (con suelo y techo). */
    private static void celda(GameTestHelper h, BlockPos c, int alto) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                for (int dy = -1; dy <= alto; dy++)
                    if (dx != 0 || dz != 0 || dy < 0 || dy == alto) h.setBlock(c.offset(dx, dy, dz), Blocks.STONE);
    }

    private static double horizontal(Vec3 v) {
        return Math.sqrt(v.x * v.x + v.z * v.z);
    }

    // ------------------------------------------------------------------ tamaño: sin atravesar paredes

    /** Un gigante encerrado en una celda con sitio de sobra al otro lado de la pared no aparece fuera. */
    @GameTest(template = Pruebas.VACIA)
    public static void giganteNoAtraviesaParedes(GameTestHelper h) {
        BlockPos c = new BlockPos(3, 2, 3);
        celda(h, c, 2);
        ServerPlayer ana = jugador(h, "pared_ana", 3.5D, 2.0D, 3.5D);
        Vec3 antes = ana.position();
        dar(ana, Pociones.GIGANTE, 0);
        TicPociones.tic(ana);
        comprobar(casi(ana.getBbHeight(), 1.8D), "crece sin caber: " + ana.getBbHeight());
        comprobar(ana.position().distanceTo(antes) < 0.01D, "atraviesa la pared: de " + antes + " a " + ana.position());
        h.succeed();
    }

    /** Con sitio al lado pero lleno de lava, no se le lleva ahí. */
    @GameTest(template = Pruebas.VACIA)
    public static void giganteNoVaASitiosPeligrosos(GameTestHelper h) {
        for (int x = 0; x <= 7; x++)
            for (int z = 0; z <= 6; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                h.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
            }
        for (int x = 0; x <= 7; x++)
            for (int z = 0; z <= 6; z++)
                for (int y = 2; y <= 3; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
        h.setBlock(new BlockPos(1, 2, 3), Blocks.AIR);
        for (int x = 2; x <= 6; x++)
            for (int z = 1; z <= 5; z++) {
                h.setBlock(new BlockPos(x, 2, z), Blocks.LAVA);
                h.setBlock(new BlockPos(x, 3, z), Blocks.AIR);
            }
        h.setBlock(new BlockPos(1, 3, 3), Blocks.STONE);
        Pig p = quieto(h, 1.5D, 2.0D, 3.5D);
        Vec3 antes = p.position();
        dar(p, Pociones.GIGANTE, 0);
        TicPociones.tic(p);
        comprobar(casi(p.getBbHeight(), 0.9D) && p.position().distanceTo(antes) < 0.01D, "le lleva a la lava: " + p.position() + " " + p.getBbHeight());
        p.discard();
        h.succeed();
    }

    /** Una arrojadiza de gigante sobre un cerdo encerrado: tampoco aparece fuera de la celda. */
    @GameTest(template = Pruebas.VACIA, batch = "pociones_arrojadiza")
    public static void arrojadizaSobreMobEncerrado(GameTestHelper h) {
        BlockPos c = new BlockPos(3, 2, 3);
        celda(h, c, 1);
        h.setBlock(c.above(), Blocks.GLASS);
        Pig p = quieto(h, 3.5D, 2.0D, 3.5D);
        Vec3 antes = p.position();
        Vec3 arriba = h.absoluteVec(new Vec3(3.5D, 5.0D, 3.5D));
        ThrownPotion t = new ThrownPotion(h.getLevel(), arriba.x, arriba.y, arriba.z);
        t.setItem(PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), Pociones.GIGANTE.normal()));
        t.setDeltaMovement(0.0D, -0.5D, 0.0D);
        h.getLevel().addFreshEntity(t);
        h.runAfterDelay(30, () -> {
            comprobar(p.hasEffect(Pociones.GIGANTE.efecto()), "la arrojadiza no le llega");
            comprobar(casi(p.getBbHeight(), 0.9D), "crece sin caber: " + p.getBbHeight());
            comprobar(p.position().distanceTo(antes) < 0.01D, "atraviesa la pared: de " + antes + " a " + p.position());
            h.succeed();
        });
    }

    /** Las criaturas que no escalan su caja (el soporte de armadura) no cambian de tamaño. */
    @GameTest(template = Pruebas.VACIA)
    public static void soporteDeArmaduraSinTamano(GameTestHelper h) {
        ArmorStand s = h.spawn(EntityType.ARMOR_STAND, new Vec3(2.5D, 2.0D, 2.5D));
        float alto = s.getBbHeight();
        dar(s, Pociones.GIGANTE, 0);
        TicPociones.tic(s);
        comprobar(EstadoPociones.pasos(EstadoPociones.de(s)) == 0 && Tamanos.escala(s) == 1.0F, "el soporte de armadura dice ser gigante");
        comprobar(casi(s.getBbHeight(), alto), "el soporte cambia de caja");
        h.succeed();
    }

    /** El jinete de una montura gigante va a la altura de su lomo, y el de un jinete enano, a escala (modo propio). */
    @GameTest(template = Pruebas.VACIA)
    public static void monturaAEscala(GameTestHelper h) {
        conModo(Tamanos.Modo.PROPIO, () -> {
            Pig montura = quieto(h, 3.5D, 2.0D, 3.5D), jinete = quieto(h, 3.5D, 3.0D, 3.5D);
            comprobar(jinete.startRiding(montura, true), "no se puede montar");
            montura.positionRider(jinete);
            double normal = jinete.getY() - montura.getY(), enganche = montura.getPassengersRidingOffset();
            dar(montura, Pociones.GIGANTE, 0);
            TicPociones.tic(montura);
            montura.positionRider(jinete);
            double gigante = jinete.getY() - montura.getY();
            // el enganche de la montura se dobla; el del jinete (normal) no cambia
            comprobar(Math.abs(gigante - (normal + enganche)) < 0.03D, "el jinete del gigante no va a escala: " + normal + " → " + gigante);
            jinete.stopRiding();

            Zombie z = h.spawn(EntityType.ZOMBIE, new Vec3(3.5D, 3.0D, 3.5D));
            z.setNoAi(true);
            z.setBaby(false);
            comprobar(z.startRiding(montura, true), "el zombi no se puede montar");
            montura.positionRider(z);
            double zNormal = z.getY() - montura.getY();
            double desfase = zNormal - enganche * 2;
            dar(z, Pociones.ENANO, 0);
            TicPociones.tic(z);
            montura.positionRider(z);
            double zEnano = z.getY() - montura.getY();
            comprobar(Math.abs(zEnano - (enganche * 2 + desfase * 0.5D)) < 0.03D, "el jinete enano no se engancha a escala: " + zNormal + " → " + zEnano);
            z.discard();
            jinete.discard();
            montura.discard();
        });
        h.succeed();
    }

    // ------------------------------------------------------------------ reconectar y cambiar de dimensión (en los dos modos)

    private static void reconectar(GameTestHelper h, String sufijo) {
        ServerPlayer ana = vulnerable(h, "reconecta_ana" + sufijo, 2.5D, 2.0D, 2.5D);
        dar(ana, Pociones.GIGANTE, 0);
        TicPociones.tic(ana);
        comprobar(casi(ana.getBbHeight(), 3.6D), "no crece");
        CompoundTag guardado = ana.saveWithoutId(new CompoundTag());
        // al volver a entrar, el juego crea un jugador nuevo y le carga lo guardado
        ServerPlayer vuelve = new Vulnerable(h.getLevel(), perfil("v_reconecta_ana" + sufijo));
        vuelve.load(guardado);
        comprobar(vuelve.hasEffect(Pociones.GIGANTE.efecto()), "al volver no tiene la poción");
        comprobar(casi(vuelve.getBbHeight(), 3.6D), "al volver no es gigante: " + vuelve.getBbHeight());
        TicPociones.tic(vuelve);
        comprobar(casi(vuelve.getBbHeight(), 3.6D) && EstadoPociones.pasos(EstadoPociones.de(vuelve)) == 1, "al volver encoge en el primer tic");
        // y el enano igual
        ServerPlayer bea = vulnerable(h, "reconecta_bea" + sufijo, 4.5D, 2.0D, 2.5D);
        dar(bea, Pociones.ENANO, 1);
        TicPociones.tic(bea);
        ServerPlayer vuelveBea = new Vulnerable(h.getLevel(), perfil("v_reconecta_bea" + sufijo));
        vuelveBea.load(bea.saveWithoutId(new CompoundTag()));
        TicPociones.tic(vuelveBea);
        comprobar(casi(vuelveBea.getBbHeight(), 0.6D), "la enana al volver no es enana: " + vuelveBea.getBbHeight());
        for (ServerPlayer j : List.of(ana, vuelve, bea, vuelveBea)) {
            j.removeAllEffects();
            TicPociones.tic(j);
        }
    }

    @GameTest(template = Pruebas.VACIA)
    public static void alReconectarSigueGigante(GameTestHelper h) {
        reconectar(h, "");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void alReconectarSigueGigantePropio(GameTestHelper h) {
        conModo(Tamanos.Modo.PROPIO, () -> reconectar(h, "_propio"));
        h.succeed();
    }

    private static void nether(GameTestHelper h) {
        Pig p = cerdo(h, 2.5D, 2.0D, 2.5D);
        dar(p, Pociones.GIGANTE, 0);
        TicPociones.tic(p);
        comprobar(casi(p.getBbHeight(), 1.8D), "no crece");
        ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
        comprobar(nether != null, "no hay nether");
        // lo mismo que hace el juego al cambiar de dimensión a una criatura: una nueva en el otro mundo con lo suyo copiado
        Pig q = EntityType.PIG.create(nether);
        q.restoreFrom(p);
        q.moveTo(8.0D, 140.0D, 8.0D, 0.0F, 0.0F);
        comprobar(q.hasEffect(Pociones.GIGANTE.efecto()) && casi(q.getBbHeight(), 1.8D), "en el nether no es gigante: " + q.getBbHeight());
        TicPociones.tic(q);
        comprobar(casi(q.getBbHeight(), 1.8D), "en el nether encoge");
        p.discard();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void alCambiarDeDimensionSigueGigante(GameTestHelper h) {
        nether(h);
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void alCambiarDeDimensionSigueGigantePropio(GameTestHelper h) {
        conModo(Tamanos.Modo.PROPIO, () -> nether(h));
        h.succeed();
    }

    // ------------------------------------------------------------------ pisotón

    @GameTest(template = Pruebas.VACIA)
    public static void pisotonSoloDeAlturaYConEspera(GameTestHelper h) {
        ServerPlayer gigante = jugador(h, "pisa_gigante", 2.5D, 2.0D, 2.5D);
        Pig p = quieto(h, 2.5D, 2.0D, 4.5D);
        dar(gigante, Pociones.GIGANTE, 1);
        TicPociones.tic(gigante);
        comprobar(casi(gigante.getBbHeight(), 5.4D), "no crece al triple");
        entre(List.of(gigante, p), () -> {
            // un salto normal de un gigante ×3 cae unos 3,75 bloques
            gigante.causeFallDamage(3.8F, 1.0F, h.getLevel().damageSources().fall());
            comprobar(p.getHealth() >= p.getMaxHealth(), "un salto normal pisa: " + p.getHealth());
            gigante.causeFallDamage(10.0F, 1.0F, h.getLevel().damageSources().fall());
            comprobar(p.getHealth() < p.getMaxHealth(), "de altura no pisa");
            float vida = p.getHealth();
            p.invulnerableTime = 0;
            gigante.causeFallDamage(10.0F, 1.0F, h.getLevel().damageSources().fall());
            comprobar(p.getHealth() == vida, "sin espera entre pisotones");
        });
        gigante.removeAllEffects();
        TicPociones.tic(gigante);
        h.succeed();
    }

    // ------------------------------------------------------------------ cupido

    @GameTest(template = Pruebas.VACIA)
    public static void cupidoRespetaElPvp(GameTestHelper h) {
        ServerPlayer a = vulnerable(h, "cupido_a", 1.5D, 2.0D, 1.5D), b = vulnerable(h, "cupido_b", 9.5D, 2.0D, 1.5D);
        conPvp(h, false, () -> {
            dar(a, Pociones.CUPIDO, 0);
            dar(b, Pociones.CUPIDO, 0);
            entre(List.of(a, b), () -> {
                TicPociones.tic(a);
                TicPociones.tic(b);
            });
            comprobar(a.getDeltaMovement().lengthSqr() < 1.0E-6D && b.getDeltaMovement().lengthSqr() < 1.0E-6D, "sin PvP, cupido arrastra a otro jugador");
        });
        conPvp(h, true, () -> {
            colocar(h, a, 1.5D, 2.0D, 1.5D);
            colocar(h, b, 9.5D, 2.0D, 1.5D);
            dar(a, Pociones.CUPIDO, 0);
            dar(b, Pociones.CUPIDO, 0);
            entre(List.of(a, b), () -> {
                TicPociones.tic(a);
                TicPociones.tic(b);
            });
            comprobar(a.getDeltaMovement().x > 0.01D, "con PvP, cupido no atrae");
        });
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void cupidoAgachadoSeResisteYConTope(GameTestHelper h) {
        ServerPlayer a = vulnerable(h, "cupido_agachado", 1.5D, 2.0D, 1.5D), b = vulnerable(h, "cupido_pie", 9.5D, 2.0D, 1.5D);
        ServerPlayer c = vulnerable(h, "cupido_lejos_c", 1.5D, 2.0D, 6.0D), d = vulnerable(h, "cupido_lejos_d", 29.5D, 2.0D, 6.0D);
        conPvp(h, true, () -> {
            for (ServerPlayer j : List.of(a, b, c, d)) dar(j, Pociones.CUPIDO, 0);
            a.setShiftKeyDown(true);
            entre(List.of(a, b), () -> {
                TicPociones.tic(a);
                TicPociones.tic(b);
            });
            comprobar(a.getDeltaMovement().x > 0.0D && a.getDeltaMovement().x < b.getDeltaMovement().x * -0.3D,
                    "agachado no se resiste: " + a.getDeltaMovement() + " " + b.getDeltaMovement());
            // agachado se puede alejar despacio
            a.setDeltaMovement(-0.03D, 0.0D, 0.0D);
            entre(List.of(a, b), () -> TicPociones.tic(a));
            comprobar(a.getDeltaMovement().x < 0.0D, "agachado no se puede alejar nada: " + a.getDeltaMovement());
            // de lejos, el tirón entre jugadores tiene tope aunque se acumule
            entre(List.of(c, d), () -> {
                for (int i = 0; i < 30; i++) TicPociones.tic(c);
            });
            comprobar(horizontal(c.getDeltaMovement()) <= TicPociones.VELOCIDAD_JUGADOR + 1.0E-3D, "el tirón entre jugadores no tiene tope: " + c.getDeltaMovement());
        });
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void cupidoNoQuitaLaCaidaYBuscaDeVezEnCuando(GameTestHelper h) {
        Pig a = quieto(h, 1.5D, 2.0D, 1.5D), b = quieto(h, 9.5D, 2.0D, 1.5D), lejos = quieto(h, 1.5D, 2.0D, 6.0D), otro = quieto(h, 21.5D, 2.0D, 6.0D);
        for (Pig p : List.of(a, b, lejos, otro)) dar(p, Pociones.CUPIDO, 0);
        a.fallDistance = 5.0F;
        entre(List.of(a, b), () -> TicPociones.tic(a));
        comprobar(a.fallDistance == 5.0F, "cupido quita la distancia de caída");
        comprobar(a.getDeltaMovement().x > 0.01D, "no atrae");
        // la pareja se guarda: en el tic siguiente no hace falta buscarla
        a.setDeltaMovement(Vec3.ZERO);
        entre(List.of(), () -> TicPociones.tic(a));
        comprobar(a.getDeltaMovement().x > 0.01D, "no guarda la pareja entre búsquedas");
        // entre criaturas que no son jugadores, solo hasta 16 bloques
        entre(List.of(lejos, otro), () -> TicPociones.tic(lejos));
        comprobar(lejos.getDeltaMovement().lengthSqr() < 1.0E-6D, "un cerdo atrae a otro a 20 bloques");
        h.succeed();
    }

    // ------------------------------------------------------------------ sed de sangre

    @GameTest(template = Pruebas.VACIA)
    public static void sedDeSangreConTopeContraJugadores(GameTestHelper h) {
        ServerPlayer berserk = jugador(h, "sed2_berserk", 1.5D, 2.0D, 1.5D);
        ServerPlayer victima = vulnerable(h, "sed2_victima", 2.5D, 2.0D, 1.5D);
        ServerPlayer otra = vulnerable(h, "sed2_otra", 2.5D, 2.0D, 4.5D);
        conPvp(h, true, () -> conClave(Pociones.TOPE_SED, 2, 10, () -> {
            dar(berserk, Pociones.SED_DE_SANGRE, 0);
            victima.hurt(h.getLevel().damageSources().playerAttack(berserk), 1.0F);
            comprobar(horizontal(victima.getDeltaMovement()) <= 1.05D, "el empujón a un jugador no tiene tope: " + victima.getDeltaMovement());
            // un zombi con sed de sangre: el ataque de más contra un jugador también con tope
            Zombie z = h.spawn(EntityType.ZOMBIE, new Vec3(2.5D, 2.0D, 3.5D));
            z.setNoAi(true);
            dar(z, Pociones.SED_DE_SANGRE, 0);
            float base = 3.0F * 1.5F;
            z.doHurtTarget(otra);
            comprobar(otra.getHealth() >= 20.0F - base - 2.0F - 0.01F, "el zombi sediento no tiene tope contra jugadores: le queda " + otra.getHealth());
        }));
        h.succeed();
    }

    // ------------------------------------------------------------------ espejismo

    @GameTest(template = Pruebas.VACIA)
    public static void espejismoNoImitaAAdminsYDejaAlVanish(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "espejo2_ana", 1.5D, 2.0D, 1.5D), op = jugador(h, "espejo2_op", 2.5D, 2.0D, 1.5D),
                cris = jugador(h, "espejo2_cris", 3.5D, 2.0D, 1.5D);
        Function<MinecraftServer, Collection<ServerPlayer>> antes = Espejismos.conectados;
        Predicate<ServerPlayer> esAdmin = Pociones.esAdmin, vanish = Pociones.enVanish;
        List<ServerPlayer> conectados = new ArrayList<>(List.of(ana, op));
        List<ServerPlayer> enVanish = new ArrayList<>();
        Espejismos.conectados = x -> conectados;
        Pociones.esAdmin = j -> j == op;
        Pociones.enVanish = enVanish::contains;
        try {
            dar(ana, Pociones.ESPEJISMO, 0);
            TicPociones.tic(ana);
            comprobar(EstadoPociones.espejo(ana) == null, "se disfraza de un op");
            conectados.add(cris);
            for (int i = 0; i < Espejismos.REVISAR + 2; i++) TicPociones.tic(ana);
            comprobar(cris.getUUID().equals(EstadoPociones.espejo(ana)), "no imita al otro conectado");
            // cris entra en vanish: se deja de imitar en el mismo tic
            enVanish.add(cris);
            TicPociones.tic(ana);
            comprobar(EstadoPociones.espejo(ana) == null, "sigue imitando a quien ha entrado en vanish");
            ana.removeAllEffects();
            TicPociones.tic(ana);
        } finally {
            Espejismos.conectados = antes;
            Pociones.esAdmin = esAdmin;
            Pociones.enVanish = vanish;
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ volar con rebote, luna y burbuja

    private static boolean sinBloques(ServerPlayer j) {
        try {
            java.lang.reflect.Method m = ServerGamePacketListenerImpl.class.getDeclaredMethod("noBlocksAround", Entity.class);
            m.setAccessible(true);
            return (Boolean) m.invoke(j.connection, j);
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("no se puede mirar si vuela: " + e);
        }
    }

    @GameTest(template = Pruebas.VACIA)
    public static void reboteYLunaNoEchanPorVolar(GameTestHelper h) {
        ServerPlayer leo = jugador(h, "vuela_leo", 3.5D, 6.0D, 3.5D);
        comprobar(sinBloques(leo), "en el aire sin nada, el juego no lo ve volando");
        dar(leo, Pociones.REBOTE, 0);
        comprobar(!sinBloques(leo), "con rebote le echarían por volar");
        leo.removeAllEffects();
        dar(leo, Pociones.LUNA, 0);
        comprobar(!sinBloques(leo), "con luna le echarían por volar");
        leo.removeAllEffects();
        dar(leo, Pociones.BURBUJA, 0);
        comprobar(!sinBloques(leo), "con burbuja le echarían por volar");
        leo.removeAllEffects();
        h.succeed();
    }

    // ------------------------------------------------------------------ estofado

    /** Un estofado sospechoso con ese efecto (como lo puede pedir un cliente en el creativo). */
    static ItemStack estofado(MobEffect efecto) {
        ItemStack st = new ItemStack(Items.SUSPICIOUS_STEW);
        CompoundTag e = new CompoundTag();
        e.putInt("EffectId", MobEffect.getId(efecto));
        e.putInt("EffectDuration", 160);
        ListTag l = new ListTag();
        l.add(e);
        st.getOrCreateTag().put("Effects", l);
        return st;
    }

    @GameTest(template = Pruebas.VACIA)
    public static void estofadoNoCuelaLasDeAdmin(GameTestHelper h) {
        comprobar(!Pociones.vetadaEnCreativo(estofado(net.minecraft.world.effect.MobEffects.NIGHT_VISION)), "se veta un estofado de flor");
        comprobar(!Pociones.vetadaEnCreativo(estofado(Pociones.GIGANTE.efecto())), "se veta un estofado con un efecto que tiene receta");
        for (var p : List.of(Pociones.SED_DE_SANGRE, Pociones.ESPEJISMO, Pociones.FANTASMA, Pociones.CAMALEON, Pociones.VISION_TERMICA))
            comprobar(Pociones.vetadaEnCreativo(estofado(p.efecto())), "el estofado cuela " + p + " en el creativo de rango");
        h.succeed();
    }
}
