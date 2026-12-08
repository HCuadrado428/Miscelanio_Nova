package com.miscelanea.pociones;

import com.miscelanea.Miscelanea;
import com.miscelanea.mixin.EntidadOjosInvoker;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Las pociones enganchadas a los eventos de Forge (lo que en Nova 3 iba por mixins y aquí tiene evento): el tic, el
 * daño, las caídas, el salto, la muerte, los objetivos de los monstruos, la sed de sangre a puño limpio y los ojos a
 * escala. Lo demás (caja, monturas, rebote, PvP, interruptores, guardar el tamaño) va en los mixins de
 * {@code com.miscelanea.mixin}.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class PocionesEventos {

    private PocionesEventos() {}

    @SubscribeEvent
    public static void tic(LivingEvent.LivingTickEvent e) {
        TicPociones.tic(e.getEntity());
    }

    /** Burbuja que revienta y dentro de un bloque justo tras cambiar de tamaño: el golpe no se recibe. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void ataque(LivingAttackEvent e) {
        if (Golpes.anula(e.getEntity(), e.getSource())) e.setCanceled(true);
    }

    /** El enano recibe más; la sed de sangre, con tope contra jugadores. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void dano(LivingHurtEvent e) {
        e.setAmount(Golpes.dano(e.getEntity(), e.getSource(), e.getAmount()));
    }

    /** Rebote y burbuja sin daño de caída; el pisotón del gigante; el gigante y la luna cuentan menos caída. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void caida(LivingFallEvent e) {
        LivingEntity v = e.getEntity();
        if (Golpes.sinDanoDeCaida(v, e.getDistance())) {
            e.setCanceled(true);
            return;
        }
        e.setDistance(Golpes.distanciaCaida(v, e.getDistance()));
    }

    @SubscribeEvent
    public static void salto(LivingEvent.LivingJumpEvent e) {
        Movimiento.salto(e.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void muerte(LivingDeathEvent e) {
        if (!e.isCanceled()) Golpes.alMorir(e.getEntity(), e.getSource());
    }

    /** Niebla viviente y fantasma: un monstruo no fija como objetivo a quien no ve. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void objetivo(LivingChangeTargetEvent e) {
        if (e.getEntity() instanceof Mob m && !m.level().isClientSide && e.getNewTarget() != null && !Golpes.loVe(m, e.getNewTarget()))
            e.setCanceled(true);
    }

    /** Sed de sangre: con algo en la mano principal no se pega. */
    @SubscribeEvent
    public static void pegar(AttackEntityEvent e) {
        if (!Golpes.dejaAtacar(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void romper(PlayerEvent.BreakSpeed e) {
        e.setNewSpeed(Golpes.velocidadRomper(e.getEntity(), e.getNewSpeed()));
    }

    /**
     * Los ojos, a escala (modo propio): se calculan con el tamaño sin escalar (unos los sacan de la caja y otros, como
     * los del jugador, son fijos) y se escalan. La caja ya viene escalada del mixin de {@code getDimensions}.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void tamano(EntityEvent.Size e) {
        if (!(e.getEntity() instanceof LivingEntity v)) return;
        float s = Tamanos.escalaPropia(v);
        if (s == 1.0F) return;
        EntityDimensions sinEscala = e.getNewSize().scale(1.0F / s);
        e.setNewEyeHeight(((EntidadOjosInvoker) v).miscelanea$ojos(e.getPose(), sinEscala) * s);
    }
}
