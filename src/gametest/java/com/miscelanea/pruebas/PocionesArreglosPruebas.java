package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.compat.TallaPehkui;
import com.miscelanea.laboratorio.LabRegistro;
import com.miscelanea.laboratorio.Sueros;
import com.miscelanea.laboratorio.TanqueBlockEntity;
import com.miscelanea.pociones.Espejismos;
import com.miscelanea.pociones.EstadoPociones;
import com.miscelanea.pociones.Golpes;
import com.miscelanea.pociones.ObjetoSuelto;
import com.miscelanea.pociones.Pocion;
import com.miscelanea.pociones.Pociones;
import com.miscelanea.pociones.Tamanos;
import com.miscelanea.pociones.TicPociones;
import com.miscelanea.tortura.TorturaRegistro;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

import static com.miscelanea.pruebas.PocionesComun.*;
import static com.miscelanea.pruebas.Pruebas.comprobar;

/**
 * Los arreglos de la revisión del port de las pociones y lo que se recupera de Miscelánea: un solo modo de tamaño
 * (fijado al arrancar y repartido en el estado), la escala de Pehkui que se vuelve a poner, el alcance del gigante como lo
 * valida el servidor de Forge, el laboratorio sin pociones de admin, lo que suelta un jugador al morir, los topes contra
 * jugadores al final de todo, los datos viejos limpios, los aparatos, el gigante hasta ×4, la niebla viviente dañina que
 * se contagia y la sed de sangre fuerte.
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class PocionesArreglosPruebas {

    // ------------------------------------------------------------------ un solo modo de tamaño

    /**
     * El modo se fija al arrancar el servidor: cambiar la clave en caliente no cambia nada (ni escala dos veces). Y va en
     * el estado de cada criatura que cambia de tamaño, para que el cliente use el del servidor y no el suyo.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void elModoSeFijaAlArrancarYVaEnElEstado(GameTestHelper h) {
        Tamanos.Modo arranque = Tamanos.modo();
        comprobar(arranque == (Tamanos.hayPehkui() && ConfigServidor.bool(Tamanos.USAR_PEHKUI) ? Tamanos.Modo.PEHKUI : Tamanos.Modo.PROPIO),
                "no se elige bien el modo al arrancar: " + arranque);
        boolean clave = ConfigServidor.bool(Tamanos.USAR_PEHKUI);
        ServerPlayer ana = jugador(h, "modo_ana", 1.5D, 2.0D, 1.5D);
        dar(ana, Pociones.GIGANTE, 0);
        TicPociones.tic(ana);
        conClave(Tamanos.USAR_PEHKUI, !clave, clave, () -> {
            comprobar(Tamanos.modo() == arranque, "al cambiar usar_pehkui en caliente cambia el modo: " + Tamanos.modo());
            TicPociones.tic(ana);
            comprobar(casi(ana.getBbHeight(), 3.6D), "al cambiar usar_pehkui en caliente se escala dos veces (o ninguna): " + ana.getBbHeight());
        });
        // el estado dice por dónde va, y el cliente (los mixins propios) solo escala si no va por Pehkui
        for (Tamanos.Modo m : Tamanos.Modo.values())
            conModo(m, () -> {
                TicPociones.tic(ana);
                int estado = EstadoPociones.de(ana);
                comprobar(EstadoPociones.conPehkui(estado) == (m == Tamanos.Modo.PEHKUI), "el estado no dice el modo " + m + ": " + estado);
                comprobar(Tamanos.escalaPropia(ana) == (m == Tamanos.Modo.PEHKUI ? 1.0F : 2.0F), "con " + m + " los mixins propios escalan " + Tamanos.escalaPropia(ana));
                comprobar(Tamanos.escalaPehkui(ana) == (m == Tamanos.Modo.PEHKUI ? 2.0F : 1.0F), "con " + m + " Pehkui escala " + Tamanos.escalaPehkui(ana));
                comprobar(casi(ana.getBbHeight(), 3.6D), "con " + m + " no mide el doble: " + ana.getBbHeight());
            });
        ana.removeAllEffects();
        TicPociones.tic(ana);
        comprobar(EstadoPociones.de(ana) == 0, "de su tamaño, el estado no queda limpio: " + EstadoPociones.de(ana));
        h.succeed();
    }

    /** Con Pehkui: al clonar al jugador (volver del End, reaparecer), al entrar y al cambiar de dimensión, y cada segundo. */
    @GameTest(template = Pruebas.VACIA)
    public static void laEscalaDePehkuiSeVuelveAPoner(GameTestHelper h) {
        conModo(Tamanos.Modo.PEHKUI, () -> {
            ServerPlayer viejo = jugador(h, "pehkui_viejo", 1.5D, 2.0D, 1.5D), nuevo = jugador(h, "pehkui_nuevo", 1.5D, 2.0D, 3.5D);
            dar(viejo, Pociones.GIGANTE, 0);
            TicPociones.tic(viejo);
            comprobar(Tamanos.escalaPehkui(viejo) == 2.0F, "el gigante con Pehkui no va por Pehkui");
            // Pehkui copia todas sus escalas al clonar vivo; el estado de la poción no se copia
            nuevo.restoreFrom(viejo, true);
            comprobar(Tamanos.escalaPehkui(nuevo) == Tamanos.escala(nuevo),
                    "al clonar se queda la escala de Pehkui del viejo: " + Tamanos.escalaPehkui(nuevo) + " frente a " + Tamanos.escala(nuevo));
            Tamanos.ponerPehkui(nuevo, 3.0F);
            // (los eventos, a sus oyentes: los de otros sistemas mandan paquetes y el jugador de mentira no tiene conexión)
            com.miscelanea.pociones.PocionesEventos.entra(new PlayerEvent.PlayerLoggedInEvent(nuevo));
            comprobar(Tamanos.escalaPehkui(nuevo) == Tamanos.escala(nuevo), "al entrar no se corrige: " + Tamanos.escalaPehkui(nuevo));
            Tamanos.ponerPehkui(nuevo, 3.0F);
            com.miscelanea.pociones.PocionesEventos.cambiaDeDimension(new PlayerEvent.PlayerChangedDimensionEvent(nuevo, Level.OVERWORLD, Level.NETHER));
            comprobar(Tamanos.escalaPehkui(nuevo) == Tamanos.escala(nuevo), "al cambiar de dimensión no se corrige: " + Tamanos.escalaPehkui(nuevo));
            // y cada segundo, en el tic de la criatura
            Tamanos.ponerPehkui(nuevo, 3.0F);
            nuevo.tickCount = 20 - Math.floorMod(nuevo.getId(), 20);
            com.miscelanea.pociones.PocionesEventos.tic(new LivingEvent.LivingTickEvent(nuevo));
            comprobar(Tamanos.escalaPehkui(nuevo) == Tamanos.escala(nuevo), "cada segundo no se corrige: " + Tamanos.escalaPehkui(nuevo));
            viejo.removeAllEffects();
            TicPociones.tic(viejo);
            nuevo.removeAllEffects();
            TicPociones.tic(nuevo);
        });
        h.succeed();
    }

    // ------------------------------------------------------------------ alcance (como lo valida Forge 47)

    /**
     * El servidor de Forge 47.3 valida poner y romper bloques con {@code canReach(pos, 1.5)} (de los ojos al centro del
     * bloque) y pegar o usar criaturas con {@code canReach(criatura, 3)} (de los ojos a la esquina más cercana). El
     * gigante tiene los ojos más arriba: llega a lo mismo que llegaría a su escala, con tope.
     */
    private static void alcance(GameTestHelper h, String nombre) {
        ServerPlayer normal = jugador(h, nombre + "_n", 1.5D, 2.0D, 1.5D), gig = jugador(h, nombre + "_g", 1.5D, 2.0D, 1.5D);
        double base = normal.getAttributeValue(ForgeMod.BLOCK_REACH.get()), baseC = normal.getAttributeValue(ForgeMod.ENTITY_REACH.get());
        float ojos = normal.getEyeHeight();
        gig.addEffect(new MobEffectInstance(Pociones.GIGANTE.efecto(), 2000, 2));
        TicPociones.tic(gig);
        comprobar(casi(gig.getEyeHeight(), ojos * 4.0F), "los ojos del gigante ×4 no están al cuádruple: " + gig.getEyeHeight());
        double bloques = gig.getAttributeValue(ForgeMod.BLOCK_REACH.get()), criaturas = gig.getAttributeValue(ForgeMod.ENTITY_REACH.get());
        comprobar(casi(bloques, Math.min(base + ojos * 3.0D, Tamanos.MAX_ALCANCE_BLOQUES)), "alcance a bloques del gigante ×4: " + bloques);
        comprobar(casi(criaturas, Math.min(baseC + ojos * 3.0D, Tamanos.MAX_ALCANCE_ENTIDADES)), "alcance a criaturas del gigante ×4: " + criaturas);
        // el suelo a 6 bloques por delante: el gigante llega y uno normal no
        BlockPos pies = gig.blockPosition();
        BlockPos suelo = pies.offset(0, -1, 6);
        comprobar(gig.canReach(suelo, 1.5D), "el gigante no llega al suelo que tiene delante (lo rechazaría el servidor)");
        comprobar(!normal.canReach(suelo, 1.5D), "uno normal llega al suelo a 6 bloques (la prueba no vale)");
        // con tope: a la altura de los ojos, 12 bloques más allá, no
        comprobar(!gig.canReach(pies.offset(0, 6, 12), 1.5D), "el gigante llega a 12 bloques: no tiene tope");
        // una criatura a 8 bloques
        Pig cerdo = EntityType.PIG.create(h.getLevel());
        cerdo.setPos(gig.getX(), gig.getY(), gig.getZ() + 8.0D);
        comprobar(gig.canReach(cerdo, 3.0D), "el gigante no llega a pegar al cerdo que tiene a sus pies");
        comprobar(!normal.canReach(cerdo, 3.0D), "uno normal llega a un cerdo a 8 bloques (la prueba no vale)");
        // gigante ×2 y enano ×½: lo mismo con sus ojos
        gig.removeAllEffects();
        dar(gig, Pociones.GIGANTE, 0);
        TicPociones.tic(gig);
        comprobar(casi(gig.getAttributeValue(ForgeMod.BLOCK_REACH.get()), base + ojos), "alcance a bloques del gigante ×2: " + gig.getAttributeValue(ForgeMod.BLOCK_REACH.get()));
        gig.removeAllEffects();
        dar(gig, Pociones.ENANO, 0);
        TicPociones.tic(gig);
        comprobar(casi(gig.getAttributeValue(ForgeMod.BLOCK_REACH.get()), base - ojos * 0.5D), "alcance a bloques del enano ×½: " + gig.getAttributeValue(ForgeMod.BLOCK_REACH.get()));
        gig.removeAllEffects();
        TicPociones.tic(gig);
        comprobar(casi(gig.getAttributeValue(ForgeMod.BLOCK_REACH.get()), base), "al acabar no vuelve a su alcance");
    }

    @GameTest(template = Pruebas.VACIA)
    public static void alcanceDelGiganteComoLoValidaElServidor(GameTestHelper h) {
        alcance(h, "alcance");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void alcanceDelGiganteComoLoValidaElServidorPropio(GameTestHelper h) {
        conModo(Tamanos.Modo.PROPIO, () -> alcance(h, "alcance_p"));
        h.succeed();
    }

    // ------------------------------------------------------------------ gigante hasta ×4

    private static void porCuatro(GameTestHelper h, String nombre) {
        // un suelo de piedra en toda la prueba
        for (int x = 0; x < 8; x++)
            for (int z = 0; z < 8; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        ServerPlayer ana = jugador(h, nombre, 3.5D, 2.0D, 3.5D);
        double velocidad = ana.getAttributeValue(Attributes.MOVEMENT_SPEED);
        ana.addEffect(new MobEffectInstance(Pociones.GIGANTE.efecto(), 2000, 2));
        TicPociones.tic(ana);
        comprobar(casi(ana.getBbHeight(), 7.2D) && casi(ana.getBbWidth(), 2.4D), "el gigante III no mide ×4: " + ana.getBbWidth() + "×" + ana.getBbHeight());
        comprobar(casi(ana.getAttributeValue(Attributes.MOVEMENT_SPEED), velocidad * 1.25D), "el gigante no va un 25 % más rápido: " + ana.getAttributeValue(Attributes.MOVEMENT_SPEED));
        comprobar(!sinBloques(ana), "el gigante ×4 de pie en el suelo se ve volando (le echarían)");
        ana.removeAllEffects();
        ana.addEffect(new MobEffectInstance(Pociones.ENANO.efecto(), 2000, 2));
        TicPociones.tic(ana);
        comprobar(casi(ana.getBbHeight(), 0.45D), "el enano III no mide ×¼: " + ana.getBbHeight());
        comprobar(casi(ana.getAttributeValue(Attributes.MOVEMENT_SPEED), velocidad * 1.35D), "el enano no va un 35 % más rápido: " + ana.getAttributeValue(Attributes.MOVEMENT_SPEED));
        comprobar(!sinBloques(ana), "el enano ×¼ de pie en el suelo se ve volando (le echarían)");
        ana.removeAllEffects();
        TicPociones.tic(ana);
        comprobar(casi(ana.getBbHeight(), 1.8D) && casi(ana.getAttributeValue(Attributes.MOVEMENT_SPEED), velocidad), "al acabar no vuelve a lo normal");
        // sin sitio encima: se le lleva por aire a uno libre
        // un bloque a la altura de su cabeza normal más un poco: ×4 no cabe ni a rastras (2,4 de alto)
        h.setBlock(new BlockPos(3, 4, 3), Blocks.STONE);
        Vec3 antes = ana.position();
        ana.addEffect(new MobEffectInstance(Pociones.GIGANTE.efecto(), 2000, 2));
        TicPociones.tic(ana);
        comprobar(casi(ana.getBbHeight(), 7.2D), "con un bloque encima no crece ×4 en ningún sitio: " + ana.getBbHeight());
        comprobar(!ana.position().equals(antes), "crece ×4 dentro del bloque sin moverse");
        comprobar(h.getLevel().noCollision(ana, ana.getBoundingBox().deflate(1.0E-7D)), "le lleva a un sitio donde no cabe ×4");
        ana.removeAllEffects();
        TicPociones.tic(ana);
        h.setBlock(new BlockPos(3, 4, 3), Blocks.AIR);
    }

    @GameTest(template = Pruebas.VACIA)
    public static void giganteHastaPorCuatro(GameTestHelper h) {
        porCuatro(h, "por_cuatro");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void giganteHastaPorCuatroPropio(GameTestHelper h) {
        conModo(Tamanos.Modo.PROPIO, () -> porCuatro(h, "por_cuatro_p"));
        h.succeed();
    }

    static boolean sinBloques(ServerPlayer j) {
        try {
            java.lang.reflect.Method m = ServerGamePacketListenerImpl.class.getDeclaredMethod("noBlocksAround", Entity.class);
            m.setAccessible(true);
            return (Boolean) m.invoke(j.connection, j);
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("no se puede mirar si vuela: " + e);
        }
    }

    // ------------------------------------------------------------------ aparatos

    /** Dentro de un aparato (aquí, la jaula) no cambia de tamaño: los aparatos le ajustan la talla al entrar. */
    @GameTest(template = Pruebas.VACIA)
    public static void dentroDeUnAparatoNoCambiaDeTamano(GameTestHelper h) {
        Pig p = cerdo(h, 2.5D, 2.0D, 2.5D);
        p.setNoAi(true);
        Entity jaula = TorturaRegistro.JAULA.get().create(h.getLevel());
        jaula.setPos(p.getX(), p.getY(), p.getZ());
        comprobar(p.startRiding(jaula, true), "no se puede meter al cerdo en la jaula");
        try {
            comprobar(TallaPehkui.enAparato(p), "la jaula no cuenta como aparato");
            dar(p, Pociones.GIGANTE, 0);
            TicPociones.tic(p);
            comprobar(casi(p.getBbHeight(), 0.9D), "crece dentro de la jaula: " + p.getBbHeight());
        } finally {
            p.stopRiding();
        }
        TicPociones.tic(p);
        comprobar(casi(p.getBbHeight(), 1.8D), "al salir no crece: " + p.getBbHeight());
        p.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ laboratorio

    @GameTest(template = Pruebas.VACIA)
    public static void elLaboratorioNoDaPocionesDeAdmin(GameTestHelper h) {
        for (int i = 0; i < Sueros.TIPOS; i++) {
            Pocion p = Pociones.de(Sueros.efecto(i));
            comprobar(p == null || !p.esSoloAdmin(), "el suero " + i + " da una poción de admin: " + p);
        }
        // el tanque: su alucinación no es el fantasma (de admin)
        Pig p = cerdo(h, 2.5D, 2.0D, 2.5D);
        TanqueBlockEntity.efectosDelSegundo(p, 1);
        comprobar(!p.hasEffect(Pociones.FANTASMA.efecto()), "el tanque da fantasma");
        comprobar(p.hasEffect(Pociones.MAREO.efecto()), "el tanque intenso no marea");
        p.discard();
        // el logro del laboratorio ya no pide espejismo (pide mareo, el suero que lo sustituye)
        MinecraftServer s = h.getLevel().getServer();
        Advancement logro = s.getAdvancements().getAdvancement(new ResourceLocation(Miscelanea.MOD_ID, "pociones/laboratorio"));
        comprobar(logro != null, "no está el logro del laboratorio");
        comprobar(!logro.getCriteria().containsKey("espejismo") && logro.getCriteria().containsKey("mareo"),
                "el logro del laboratorio pide: " + logro.getCriteria().keySet());
        h.succeed();
    }

    /** Un suero inyectado a otro jugador es suyo: con un efecto molesto, solo con PvP. Bebido, siempre. */
    @GameTest(template = Pruebas.VACIA)
    public static void suerosRespetanElPvp(GameTestHelper h) {
        int mareo = -1;
        for (int i = 0; i < Sueros.TIPOS; i++) if (Sueros.efecto(i) == Pociones.MAREO.efecto()) mareo = i;
        comprobar(mareo >= 0, "no hay suero de mareo");
        int tipo = mareo;
        ServerPlayer leo = jugador(h, "suero_leo", 1.5D, 2.0D, 1.5D), ana = jugador(h, "suero_ana", 2.5D, 2.0D, 1.5D);
        conPvp(h, false, () -> {
            LabRegistro.SUERO.get().interactLivingEntity(Sueros.crear(tipo, true), leo, ana, InteractionHand.MAIN_HAND);
            comprobar(!ana.hasEffect(Pociones.MAREO.efecto()), "sin PvP, el suero de mareo que le inyecta otro le afecta");
            LabRegistro.SUERO.get().finishUsingItem(Sueros.crear(tipo, true), h.getLevel(), ana);
            comprobar(ana.hasEffect(Pociones.MAREO.efecto()), "sin PvP, el suero que se bebe uno no le afecta");
            ana.removeAllEffects();
            // a un cerdo, sí
            Pig p = cerdo(h, 3.5D, 2.0D, 3.5D);
            LabRegistro.SUERO.get().interactLivingEntity(Sueros.crear(tipo, true), leo, p, InteractionHand.MAIN_HAND);
            comprobar(p.hasEffect(Pociones.MAREO.efecto()), "el suero no marea a un cerdo");
            p.discard();
        });
        conPvp(h, true, () -> {
            LabRegistro.SUERO.get().interactLivingEntity(Sueros.crear(tipo, true), leo, ana, InteractionHand.MAIN_HAND);
            comprobar(ana.hasEffect(Pociones.MAREO.efecto()), "con PvP, el suero de mareo que le inyecta otro no le afecta");
        });
        ana.removeAllEffects();
        leo.getInventory().clearContent();
        h.succeed();
    }

    // ------------------------------------------------------------------ PvP con proyectiles de verdad

    /** Una flecha con poción, como la dispara el juego. */
    static final class Flecha extends Arrow {
        Flecha(Level l, LivingEntity tirador) {
            super(l, tirador);
        }

        void dar(Entity a) {
            onHitEntity(new EntityHitResult(a));
        }

        void efectos(LivingEntity a) {
            doPostHurtEffects(a);
        }
    }

    @GameTest(template = Pruebas.VACIA)
    public static void flechaConPocionRespetaElPvp(GameTestHelper h) {
        ServerPlayer leo = jugador(h, "flecha_leo", 1.5D, 2.0D, 1.5D);
        ServerPlayer ana = vulnerable(h, "flecha_ana", 2.5D, 2.0D, 4.5D);
        ItemStack tipo = PotionUtils.setPotion(new ItemStack(Items.TIPPED_ARROW), Pociones.MAREO.normal());
        conPvp(h, false, () -> {
            Flecha f = new Flecha(h.getLevel(), leo);
            f.setEffectsFromItem(tipo);
            f.setPos(ana.getX(), ana.getY() + 1.0D, ana.getZ() - 0.5D);
            f.setDeltaMovement(0.0D, 0.0D, 2.0D);
            f.dar(ana);
            comprobar(!ana.hasEffect(Pociones.MAREO.efecto()), "sin PvP, la flecha de mareo de otro le marea");
            // aunque algo deje pasar el golpe, el efecto no
            f.efectos(ana);
            comprobar(!ana.hasEffect(Pociones.MAREO.efecto()), "sin PvP, los efectos de la flecha de otro le afectan");
            f.discard();
        });
        conPvp(h, true, () -> {
            preparar(h, ana, 2.5D, 2.0D, 4.5D);
            Flecha f = new Flecha(h.getLevel(), leo);
            f.setEffectsFromItem(tipo);
            f.setPos(ana.getX(), ana.getY() + 1.0D, ana.getZ() - 0.5D);
            f.setDeltaMovement(0.0D, 0.0D, 2.0D);
            f.dar(ana);
            comprobar(ana.getHealth() < 20.0F, "con PvP la flecha no hace daño (la prueba no vale)");
            comprobar(ana.hasEffect(Pociones.MAREO.efecto()), "con PvP, la flecha de mareo no marea");
            f.discard();
        });
        ana.removeAllEffects();
        h.succeed();
    }

    // ------------------------------------------------------------------ el comando del espejismo

    @GameTest(template = Pruebas.VACIA)
    public static void comandoEspejismo(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "cmd_espejo_ana", 1.5D, 2.0D, 1.5D), beto = jugador(h, "cmd_espejo_beto", 2.5D, 2.0D, 1.5D);
        MinecraftServer s = h.getLevel().getServer();
        List<ServerPlayer> lista = listaDeJugadores(s);
        Function<MinecraftServer, Collection<ServerPlayer>> antes = Espejismos.conectados;
        List<ServerPlayer> conectados = new ArrayList<>(List.of(ana, beto));
        Espejismos.conectados = x -> conectados;
        // los selectores de nombre buscan en la lista de jugadores: se meten un momento
        lista.add(ana);
        lista.add(beto);
        try {
            // sin permiso no hace nada
            s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withPermission(0).withSuppressedOutput(),
                    "miscelanea espejismo cmd_espejo_ana cmd_espejo_beto");
            comprobar(!ana.hasEffect(Pociones.ESPEJISMO.efecto()), "sin permiso, el comando pone el espejismo");
            s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withPermission(2).withSuppressedOutput(),
                    "miscelanea espejismo cmd_espejo_ana cmd_espejo_beto");
            comprobar(ana.hasEffect(Pociones.ESPEJISMO.efecto()), "el comando no pone el espejismo");
            TicPociones.tic(ana);
            comprobar(beto.getUUID().equals(EstadoPociones.espejo(ana)), "el comando no hace que se parezca al objetivo: " + EstadoPociones.espejo(ana));
            // a sí mismo, no
            s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withPermission(2).withSuppressedOutput(),
                    "miscelanea espejismo cmd_espejo_beto cmd_espejo_beto");
            comprobar(!beto.hasEffect(Pociones.ESPEJISMO.efecto()), "el comando deja imitarse a sí mismo");
        } finally {
            lista.remove(ana);
            lista.remove(beto);
            Espejismos.conectados = antes;
            ana.removeAllEffects();
            TicPociones.tic(ana);
        }
        h.succeed();
    }

    /** La lista de jugadores de verdad del servidor ({@code getPlayers()} no se deja cambiar). */
    @SuppressWarnings("unchecked")
    private static List<ServerPlayer> listaDeJugadores(MinecraftServer s) {
        try {
            java.lang.reflect.Field f = net.minecraft.server.players.PlayerList.class.getDeclaredField("players");
            f.setAccessible(true);
            return (List<ServerPlayer>) f.get(s.getPlayerList());
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("no se puede llegar a la lista de jugadores: " + e);
        }
    }

    // ------------------------------------------------------------------ al morir

    /** Lo que suelta un jugador al morir (muerto de verdad) es suyo: el imán de otro no se lo lleva. */
    @GameTest(template = Pruebas.VACIA)
    public static void loQueSueltaAlMorirEsSuyo(GameTestHelper h) {
        Mortal m = mortal(h, "muere_mia", 3.5D, 2.0D, 3.5D);
        m.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        m.getInventory().add(new ItemStack(Items.APPLE, 5));
        boolean guardar = h.getLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY).set(false, s(h));
        try {
            m.hurt(h.getLevel().damageSources().generic(), 1000.0F);
            comprobar(m.isDeadOrDying(), "no se muere");
        } finally {
            h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY).set(guardar, s(h));
        }
        List<ItemEntity> sueltos = h.getLevel().getEntitiesOfClass(ItemEntity.class, m.getBoundingBox().inflate(4.0D));
        comprobar(sueltos.size() >= 2, "no suelta lo que llevaba: " + sueltos.size());
        for (ItemEntity o : sueltos)
            comprobar(m.getUUID().equals(((ObjetoSuelto) o).miscelanea$deMuerto()), "lo que suelta al morir no es suyo: " + o.getItem());
        sueltos.forEach(Entity::discard);
        h.succeed();
    }

    private static MinecraftServer s(GameTestHelper h) {
        return h.getLevel().getServer();
    }

    // ------------------------------------------------------------------ topes contra jugadores, al final de todo

    /** Aunque otro mod multiplique el daño después, los topes contra jugadores son el máximo. */
    @GameTest(template = Pruebas.VACIA)
    public static void topesContraJugadoresAlFinal(GameTestHelper h) {
        ServerPlayer berserk = jugador(h, "tope_berserk", 1.5D, 2.0D, 1.5D);
        ServerPlayer victima = vulnerable(h, "tope_victima", 2.5D, 2.0D, 1.5D);
        ServerPlayer ana = vulnerable(h, "tope_ana", 1.5D, 2.0D, 4.5D), beto = vulnerable(h, "tope_beto", 2.5D, 2.0D, 4.5D);
        ServerPlayer gigante = jugador(h, "tope_gigante", 5.5D, 2.0D, 5.5D), cerca = vulnerable(h, "tope_cerca", 6.5D, 2.0D, 5.5D);
        Consumer<LivingHurtEvent> triple = ev -> ev.setAmount(ev.getAmount() * 3.0F);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingHurtEvent.class, triple);
        try {
            conPvp(h, true, () -> {
                int topeSed = ConfigServidor.entero(Pociones.TOPE_SED);
                dar(berserk, Pociones.SED_DE_SANGRE, 0);
                PocionesPruebas.listoParaPegar(berserk);
                berserk.attack(victima);
                comprobar(victima.getHealth() >= 20.0F - topeSed - 0.01F, "sed de sangre: otro mod se salta el tope; le queda " + victima.getHealth());
                int topeEnemigo = ConfigServidor.entero(Pociones.TOPE_ENEMIGO);
                for (LivingEntity e : List.of(ana, beto)) e.addEffect(new MobEffectInstance(Pociones.ENEMIGO.efecto(), 400, 1));
                entre(List.of(ana, beto), () -> TicPociones.tic(ana));
                comprobar(ana.getHealth() >= 20.0F - topeEnemigo - 0.01F, "enemigo: otro mod se salta el tope; le queda " + ana.getHealth());
                int topePisoton = ConfigServidor.entero(Pociones.TOPE_PISOTON);
                dar(gigante, Pociones.GIGANTE, 0);
                TicPociones.tic(gigante);
                entre(List.of(gigante, cerca), () -> gigante.causeFallDamage(7.0F, 1.0F, h.getLevel().damageSources().fall()));
                comprobar(cerca.getHealth() < 20.0F, "el pisotón no hace daño (la prueba no vale)");
                comprobar(cerca.getHealth() >= 20.0F - topePisoton - 0.01F, "pisotón: otro mod se salta el tope; le queda " + cerca.getHealth());
            });
        } finally {
            MinecraftForge.EVENT_BUS.unregister(triple);
            for (ServerPlayer j : List.of(berserk, ana, beto, gigante)) {
                j.removeAllEffects();
                TicPociones.tic(j);
            }
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ sed de sangre fuerte

    @GameTest(template = Pruebas.VACIA)
    public static void sedDeSangreFuerteAPuno(GameTestHelper h) {
        ServerPlayer berserk = jugador(h, "sed_fuerte", 1.5D, 2.0D, 1.5D);
        IronGolem golem = h.spawn(EntityType.IRON_GOLEM, new Vec3(2.5D, 2.0D, 1.5D));
        golem.setNoAi(true);
        dar(berserk, Pociones.SED_DE_SANGRE, 0);
        PocionesPruebas.listoParaPegar(berserk);
        berserk.attack(golem);
        comprobar(golem.getHealth() <= golem.getMaxHealth() - Golpes.DANO_PUNO + 0.01F, "a puño limpio no hace 50: le queda " + golem.getHealth());
        // el modificador de velocidad de ataque conserva su id de Miscelánea
        AttributeModifier m = Pociones.SED_DE_SANGRE.efecto().getAttributeModifiers().get(Attributes.ATTACK_SPEED);
        comprobar(m != null && m.getId().equals(UUID.fromString("7c1f6a52-3d2e-4b7a-9c1d-5e8f0a2b4c6d")),
                "la velocidad de ataque de la sed de sangre no tiene el id de siempre: " + (m == null ? null : m.getId()));
        berserk.removeAllEffects();
        golem.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ niebla viviente

    /** Vuelve a ser dañina; y el contagio (la marca que ven los demás) solo con PvP y sin vanish. */
    @GameTest(template = Pruebas.VACIA)
    public static void nieblaDanina(GameTestHelper h) {
        comprobar(Pociones.NIEBLA_VIVIENTE.efecto().getCategory() == MobEffectCategory.HARMFUL, "la niebla viviente no es dañina");
        ServerPlayer ana = jugador(h, "niebla_ana", 1.5D, 2.0D, 1.5D), leo = jugador(h, "niebla_leo", 3.5D, 2.0D, 1.5D);
        Pig cerdo = cerdo(h, 3.5D, 2.0D, 3.5D);
        java.util.function.Predicate<ServerPlayer> vanish = Pociones.enVanish;
        try {
            conPvp(h, true, () -> {
                dar(ana, Pociones.NIEBLA_VIVIENTE, 0);
                TicPociones.tic(ana);
                comprobar(EstadoPociones.tiene(ana, Pociones.NIEBLA_VIVIENTE), "con PvP la niebla no se contagia");
                Pociones.enVanish = j -> j == ana;
                TicPociones.tic(ana);
                comprobar(!EstadoPociones.tiene(ana, Pociones.NIEBLA_VIVIENTE), "en vanish la niebla se contagia (le delata)");
                Pociones.enVanish = vanish;
                dar(cerdo, Pociones.NIEBLA_VIVIENTE, 0);
                TicPociones.tic(cerdo);
                comprobar(!EstadoPociones.tiene(cerdo, Pociones.NIEBLA_VIVIENTE), "la niebla de un cerdo se contagia");
            });
            conPvp(h, false, () -> {
                TicPociones.tic(ana);
                comprobar(!EstadoPociones.tiene(ana, Pociones.NIEBLA_VIVIENTE), "sin PvP la niebla se contagia");
                // ni se la puede echar otro
                leo.addEffect(new MobEffectInstance(Pociones.NIEBLA_VIVIENTE.efecto(), 200), new net.minecraft.world.entity.projectile.ThrownPotion(h.getLevel(), ana));
                comprobar(!leo.hasEffect(Pociones.NIEBLA_VIVIENTE.efecto()), "sin PvP, la niebla que le echa otro le afecta");
            });
        } finally {
            Pociones.enVanish = vanish;
            ana.removeAllEffects();
            TicPociones.tic(ana);
            cerdo.discard();
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ datos viejos

    @GameTest(template = Pruebas.VACIA)
    public static void lasClavesViejasSeLimpian(GameTestHelper h) {
        Pig p = EntityType.PIG.create(h.getLevel());
        p.moveTo(h.absoluteVec(new Vec3(2.5D, 2.0D, 2.5D)));
        List<String> viejas = List.of("MiscelaneaEscala", "MiscelaneaGigAire", "MiscelaneaGigCaida", "MiscelaneaReventar", "MiscelaneaEspejismo");
        for (String k : viejas) p.getPersistentData().putBoolean(k, true);
        p.getPersistentData().putBoolean("OtraCosa", true);
        h.getLevel().addFreshEntity(p);
        for (String k : viejas) comprobar(!p.getPersistentData().contains(k), "no se limpia la clave vieja " + k);
        comprobar(p.getPersistentData().contains("OtraCosa"), "se limpia lo que no es de las pociones");
        p.discard();
        h.succeed();
    }
}
