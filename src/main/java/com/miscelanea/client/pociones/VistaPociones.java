package com.miscelanea.client.pociones;

import com.miscelanea.Miscelanea;
import com.miscelanea.pociones.EstadoPociones;
import com.miscelanea.pociones.Pociones;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Fantasma y camaleón vistos por los demás: cuánto se ve a cada criatura (de 0, nada, a 1, normal). Lo usan los mixins
 * de dibujo ({@code LivingEntityRendererMixin}, {@code EntityRenderDispatcherMixin}, {@code LivingEntityMixin}) y los
 * eventos de aquí (no dibujar al que no se ve, sin nombre). Quién lleva cada una lo dice el servidor (la marca del
 * estado); aquí solo se decide cómo se ve.
 * <ul>
 *   <li><b>Fantasma</b>: solo de reojo. Si cae en el borde de la pantalla de quien mira (entre el {@link #REOJO_DENTRO}
 *       y el {@link #REOJO_FUERA} de la distancia al borde) se ve, con su tinte azulado ({@link #TINTE_FANTASMA}); mirado de frente, nada (ni modelo, ni lo que
 *       lleva, ni sombra, ni nombre, ni burbujitas, ni llamas). Se mira en cada fotograma con la proyección de verdad.</li>
 *   <li><b>Camaleón</b>: quieto, casi transparente ({@link #CAMALEON_MIN}); al moverse se ve más (y de cerca, algo
 *       más). Sube deprisa y vuelve a bajar despacio. Por debajo de {@link #CON_CAPAS} no se le ven la armadura, lo
 *       que lleva en la mano, las llamas ni el nombre.</li>
 * </ul>
 * Uno mismo se ve medio transparente (para saber que funciona) y un espectador lo ve todo. Un cliente trucado puede no
 * hacer nada de esto: es solo dibujo.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT)
public final class VistaPociones {

    private VistaPociones() {}

    public static final float REOJO_DENTRO = 0.72F, REOJO_FUERA = 1.15F;
    public static final float CAMALEON_MIN = 0.12F, CAMALEON_CERCA = 0.35F, CON_CAPAS = 0.6F, UNO_MISMO = 0.45F;

    /** Gancho del panel de admins ({@code nova-panel-1}): si este cliente ve a los que están en vanish (entonces ve los nombres). */
    public static BooleanSupplier veVanish = () -> false;
    /** Gancho del panel de admins: si esa entidad está en vanish para este cliente (no la revelan la térmica ni las huellas). */
    public static Predicate<Entity> ocultaPorVanish = e -> false;

    /** La proyección del último fotograma (para saber dónde cae cada cosa en la pantalla). */
    private static float m00 = 1.0F, m11 = 1.0F;
    /** Camaleón: de cada criatura, cuánto se ve ahora y en el tic anterior, y dónde estaba. */
    private static final Map<Integer, double[]> CAMALEONES = new HashMap<>();
    private static ClientLevel nivel;

    @SubscribeEvent
    public static void proyeccion(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        Matrix4f p = e.getProjectionMatrix();
        if (p != null && p.m00() != 0.0F && p.m11() != 0.0F) {
            m00 = Math.abs(p.m00());
            m11 = Math.abs(p.m11());
        }
    }

    /** El tinte del fantasma cuando se le ve (rojo, verde, azul): azulado y pálido, como en Miscelánea. */
    public static final float[] TINTE_FANTASMA = {0.72F, 0.86F, 1.0F};

    /** Si esa criatura se dibuja con el tinte del fantasma (la lleva y se la ve; también uno mismo en tercera persona). */
    public static boolean tinteFantasma(Entity e) {
        return e instanceof LivingEntity v && EstadoPociones.tiene(v, Pociones.FANTASMA);
    }

    /** Al que no se ve no se le dibuja nada (tampoco el nombre). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void dibujar(RenderLivingEvent.Pre<?, ?> e) {
        if (alfa(e.getEntity(), e.getPartialTick()) <= 0.01F) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void nombre(RenderNameTagEvent e) {
        if (e.getEntity() instanceof LivingEntity v && sinNombre(v)) e.setResult(Event.Result.DENY);
    }

    /** Si esa criatura se esconde de alguna manera (fantasma o camaleón): sin burbujitas. */
    public static boolean seEsconde(LivingEntity e) {
        return EstadoPociones.tiene(e, Pociones.FANTASMA) || EstadoPociones.tiene(e, Pociones.CAMALEON);
    }

    /** Cuánto se ve esa entidad en este fotograma: 1 normal, 0 nada. */
    public static float alfa(Entity en, float parcial) {
        if (!(en instanceof LivingEntity e) || !seEsconde(e)) return 1.0F;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) return 1.0F;
        if (e == mc.player) return UNO_MISMO;
        float a = 1.0F;
        if (EstadoPociones.tiene(e, Pociones.FANTASMA) && !deReojo(mc.gameRenderer.getMainCamera(), e)) return 0.0F;
        if (EstadoPociones.tiene(e, Pociones.CAMALEON)) a = Math.min(a, camaleon(e, parcial));
        return a;
    }

    /** Si al dibujar esa criatura hay que quitarle el nombre de encima de la cabeza. */
    public static boolean sinNombre(LivingEntity e) {
        Minecraft mc = Minecraft.getInstance();
        return e != mc.player && !veVanish.getAsBoolean() && alfa(e, mc.getFrameTime()) < CON_CAPAS;
    }

    /**
     * Si cae en el borde de la vista: se pasa la dirección a la criatura a la pantalla (con la proyección del fotograma)
     * y se mira lo lejos que queda del centro, siendo 1 el borde. Detrás de la cámara, nunca.
     */
    public static boolean deReojo(Camera cam, Entity e) {
        Vec3 d = e.getBoundingBox().getCenter().subtract(cam.getPosition());
        Vector3f mira = cam.getLookVector(), arriba = cam.getUpVector(), izq = cam.getLeftVector();
        double z = d.x * mira.x() + d.y * mira.y() + d.z * mira.z();
        if (z <= 0.05D) return false;
        double x = d.x * izq.x() + d.y * izq.y() + d.z * izq.z();
        double y = d.x * arriba.x() + d.y * arriba.y() + d.z * arriba.z();
        double borde = Math.max(Math.abs(x / z * m00), Math.abs(y / z * m11));
        return borde >= REOJO_DENTRO && borde <= REOJO_FUERA;
    }

    private static float camaleon(LivingEntity e, float parcial) {
        double[] v = CAMALEONES.get(e.getId());
        if (v == null) return CAMALEON_MIN;
        return (float) Mth.lerp(parcial, v[1], v[0]);
    }

    @SubscribeEvent
    public static void tic(TickEvent.ClientTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != nivel) {
            CAMALEONES.clear();
            nivel = mc.level;
        }
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        for (Iterator<Map.Entry<Integer, double[]>> it = CAMALEONES.entrySet().iterator(); it.hasNext(); ) {
            Entity e = mc.level.getEntity(it.next().getKey());
            if (!(e instanceof LivingEntity v) || !EstadoPociones.tiene(v, Pociones.CAMALEON)) it.remove();
        }
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity v) || !EstadoPociones.tiene(v, Pociones.CAMALEON)) continue;
            double[] s = CAMALEONES.computeIfAbsent(e.getId(), k -> new double[]{CAMALEON_MIN, CAMALEON_MIN, e.getX(), e.getY(), e.getZ()});
            double dx = e.getX() - s[2], dy = e.getY() - s[3], dz = e.getZ() - s[4];
            s[2] = e.getX();
            s[3] = e.getY();
            s[4] = e.getZ();
            double rapidez = Math.sqrt(dx * dx + dy * dy * 0.3D + dz * dz);
            double objetivo = Mth.clamp(CAMALEON_MIN + rapidez * 4.5D, CAMALEON_MIN, 1.0D);
            if (v.swinging) objetivo = Math.max(objetivo, 0.7D);
            if (e.distanceToSqr(mc.player) < 9.0D) objetivo = Math.max(objetivo, CAMALEON_CERCA);
            s[1] = s[0];
            s[0] += objetivo > s[0] ? Math.min(0.25D, objetivo - s[0]) : Math.max(-0.04D, objetivo - s[0]);
        }
    }

    /** Para la prueba en el juego: cuánto se ve ahora a esa criatura con camaleón. */
    public static float camaleonAhora(LivingEntity e) {
        return camaleon(e, 1.0F);
    }
}
