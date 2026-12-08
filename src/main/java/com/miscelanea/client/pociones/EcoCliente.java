package com.miscelanea.client.pociones;

import com.miscelanea.Miscelanea;
import com.miscelanea.pociones.Pociones;
import com.miscelanea.pociones.PocionesRed;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ecolocalización en el cliente de quien la lleva (la de Nova 3, con lo que Miscelánea ya había aprendido en Forge).
 * Todo se ve negro (el mundo, el cielo, las criaturas y los nombres; el HUD y la mano sí se ven) y cada sonido cercano
 * lanza desde donde suena una onda que, al pasar, deja un momento dibujadas en azul las aristas de los bloques y las
 * siluetas de las criaturas que toca. La palmada (agacharse) la decide el servidor y manda una onda más grande
 * ({@link PocionesRed.Onda}). La visión nocturna no lo anula: el negro se pone encima de todo lo demás.
 *
 * <p>Lo que se trae de la de Miscelánea: los pasos (los propios y los de los demás) hacen onda aunque el sonido no
 * llegue a sonar; con Simple Voice Chat, quien habla suelta ondas desde la boca (lo apunta el plugin de voz con
 * {@link #habla} y {@link #hablaYo}, que también usa el móvil en las llamadas); con un paquete de shaders de Oculus se
 * dibuja al acabar el nivel ({@link #trasNivel}, desde {@code GameRendererMixin}) y no en la pasada de las sombras.
 *
 * <p>Rendimiento: ondas de como mucho {@link #RADIO_FUERTE} bloques, cada bloque se mira una sola vez (cuando el frente
 * de la onda pasa por él: solo se recorre la capa de la esfera), solo las caras que dan al aire, con tope de aristas, de
 * ondas a la vez y de ondas nuevas por tic. Las criaturas invisibles para uno no se revelan.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT)
public final class EcoCliente {

    private EcoCliente() {}

    public static final float VELOCIDAD = 0.7F, RADIO = 12.0F, RADIO_FUERTE = 20.0F;
    private static final int DURA_BLOQUE = 30, DURA_ENTE = 32, MAX_BLOQUES = 4000, MAX_ONDAS = 16;
    /** Cuántas ondas nuevas (de sonidos) pueden salir en un mismo tic; la palmada sale siempre. */
    private static final int MAX_NUEVAS_POR_TIC = 3;
    /** Bloques andados entre dos pasos que hacen onda. */
    private static final double PASO = 1.6D;
    private static int nuevasEsteTic;
    private static final float CR = 0.45F, CG = 0.82F, CB = 1.0F;

    private static final class Onda {
        final double x, y, z;
        final float max;
        float r, rAntes;

        Onda(double x, double y, double z, float max) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.max = max;
        }
    }

    private static final List<Onda> ONDAS = new ArrayList<>();
    /** Bloques vistos: su posición y cuándo los tocó la onda. */
    private static final LinkedHashMap<Long, Integer> BLOQUES = new LinkedHashMap<>();
    /** Criaturas vistas: su número y cuándo las tocó la onda. */
    private static final Map<Integer, Integer> ENTES = new HashMap<>();
    /** Lo andado por cada criatura cercana desde su último paso, y dónde estaba en el tic anterior. */
    private static final Map<Integer, double[]> ANDADO = new HashMap<>();
    private static int reloj;
    private static boolean estaba;
    private static ClientLevel nivel;

    /** Para la prueba en el juego: ondas lanzadas desde que empezó. */
    public static int ondasLanzadas;

    /** Al arrancar el cliente: las ondas que manda el servidor (palmadas). */
    public static void registrar() {
        PocionesRed.alRecibir = o -> {
            if (activo()) onda(o.x(), o.y(), o.z(), o.fuerte());
        };
    }

    public static boolean activo() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.hasEffect(Pociones.ECOLOCALIZACION.efecto());
    }

    /** Lanza una onda desde ahí (si no hay ya una recién salida del mismo sitio). */
    public static void onda(double x, double y, double z, boolean fuerte) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float max = fuerte ? RADIO_FUERTE : RADIO;
        if (mc.player.distanceToSqr(x, y, z) > (max + 8) * (max + 8)) return;
        for (Onda o : ONDAS)
            if (o.r < VELOCIDAD * 3 && Math.abs(o.x - x) + Math.abs(o.y - y) + Math.abs(o.z - z) < 0.8D && o.max >= max) return;
        if (!fuerte && nuevasEsteTic >= MAX_NUEVAS_POR_TIC) return;
        nuevasEsteTic++;
        if (ONDAS.size() >= MAX_ONDAS) ONDAS.remove(0);
        ONDAS.add(new Onda(x, y, z, max));
        ondasLanzadas++;
    }

    /** Cada sonido que suena cerca (con sitio en el mundo) es una onda. */
    @SubscribeEvent
    public static void sonido(PlaySoundEvent e) {
        SoundInstance s = e.getSound();
        if (s == null || s.isRelative() || s.getAttenuation() == SoundInstance.Attenuation.NONE || !activo()) return;
        // los pasos ya hacen su onda al andar (si no, saldrían dos)
        if (s.getLocation().getPath().endsWith(".step")) return;
        onda(s.getX(), s.getY(), s.getZ(), false);
    }

    // ------------------------------------------------------------------ la voz (Simple Voice Chat)

    /** Quién está hablando y cuándo se le oyó por última vez (ms). Lo rellena el hilo de audio del plugin de voz. */
    private static final Map<UUID, Long> HABLAN = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> ULTIMA_ONDA_VOZ = new HashMap<>();
    private static volatile long yoHablo;
    private static int ultimaOndaMia;
    /** Volumen mínimo para que cuente como hablar (no el ruido de fondo del micro). */
    private static final float UMBRAL_VOZ = 0.03F;

    /** Desde el plugin de voz (hilo de audio): alguien habla con este volumen. */
    public static void habla(UUID quien, float volumen) {
        if (quien != null && volumen > UMBRAL_VOZ) HABLAN.put(quien, System.currentTimeMillis());
    }

    /** Desde el plugin de voz (hilo de audio): hablo yo. */
    public static void hablaYo(float volumen) {
        if (volumen > UMBRAL_VOZ) yoHablo = System.currentTimeMillis();
    }

    /** Si está hablando ahora (se le ha oído hace menos de un tercio de segundo). Lo usa también el móvil en las llamadas. */
    public static boolean hablando(UUID quien) {
        Long t = quien == null ? null : HABLAN.get(quien);
        return t != null && System.currentTimeMillis() - t < 350;
    }

    public static boolean yoHablando() {
        return System.currentTimeMillis() - yoHablo < 350;
    }

    // ------------------------------------------------------------------ cada tic

    @SubscribeEvent
    public static void tic(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        nuevasEsteTic = 0;
        long ahoraMs = System.currentTimeMillis();
        HABLAN.values().removeIf(t -> ahoraMs - t > 4000);
        if (mc.level != nivel) {
            limpiar();
            nivel = mc.level;
        }
        if (mc.level == null || mc.player == null) return;
        if (!activo()) {
            if (estaba) limpiar();
            return;
        }
        estaba = true;
        if (mc.isPaused()) return;
        reloj++;
        voces(mc);
        pasos(mc);
        for (Iterator<Onda> it = ONDAS.iterator(); it.hasNext(); ) {
            Onda o = it.next();
            o.rAntes = o.r;
            o.r += VELOCIDAD;
            revelar(mc.level, o, o.rAntes, Math.min(o.r, o.max));
            if (o.r > o.max) it.remove();
        }
        BLOQUES.values().removeIf(t -> reloj - t > DURA_BLOQUE);
        ENTES.values().removeIf(t -> reloj - t > DURA_ENTE);
    }

    @SubscribeEvent
    public static void fuera(ClientPlayerNetworkEvent.LoggingOut e) {
        limpiar();
    }

    /** Los que hablan sueltan una onda desde la boca cada medio segundo, y se les ve. */
    private static void voces(Minecraft mc) {
        long ahora = System.currentTimeMillis();
        for (Map.Entry<UUID, Long> h : HABLAN.entrySet()) {
            if (ahora - h.getValue() > 350) continue;
            Player p = mc.level.getPlayerByUUID(h.getKey());
            if (p == null || p == mc.player || p.isInvisibleTo(mc.player) || p.distanceToSqr(mc.player) > 48 * 48) continue;
            ENTES.put(p.getId(), reloj);
            Integer u = ULTIMA_ONDA_VOZ.get(h.getKey());
            if (u == null || reloj - u >= 10) {
                ULTIMA_ONDA_VOZ.put(h.getKey(), reloj);
                onda(p.getX(), p.getEyeY(), p.getZ(), false);
            }
        }
        if (yoHablando() && reloj - ultimaOndaMia >= 12) {
            ultimaOndaMia = reloj;
            onda(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(), false);
        }
    }

    /**
     * Los pasos (los propios y los de las criaturas cercanas) hacen onda al andar por el suelo, sin depender de que el
     * sonido del paso llegue a sonar (motor de sonido sin cargar, mods que cambian los pasos...).
     */
    private static void pasos(Minecraft mc) {
        ANDADO.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        for (Entity e : mc.level.getEntities((Entity) null, mc.player.getBoundingBox().inflate(RADIO), x -> x instanceof LivingEntity)) {
            if (e != mc.player && e.isInvisibleTo(mc.player)) continue;
            double[] a = ANDADO.computeIfAbsent(e.getId(), k -> new double[]{e.getX(), e.getZ(), 0.0D});
            double dx = e.getX() - a[0], dz = e.getZ() - a[1];
            a[0] = e.getX();
            a[1] = e.getZ();
            if (!e.onGround() || e.isShiftKeyDown()) continue;
            a[2] += Math.sqrt(dx * dx + dz * dz);
            if (a[2] < PASO) continue;
            a[2] = 0.0D;
            onda(e.getX(), e.getY() + 0.1D, e.getZ(), false);
        }
    }

    private static void limpiar() {
        ONDAS.clear();
        BLOQUES.clear();
        ENTES.clear();
        ANDADO.clear();
        estaba = false;
    }

    /**
     * Los bloques (que dan al aire) y las criaturas que quedan entre r0 y r1 del centro de la onda. Solo se recorre esa
     * capa de la esfera: para cada columna (dx, dy) se calcula qué dz caen dentro.
     */
    private static void revelar(ClientLevel l, Onda o, float r0, float r1) {
        if (r1 <= r0) return;
        int R = Mth.ceil(r1);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(), v = new BlockPos.MutableBlockPos();
        int cx = Mth.floor(o.x), cy = Mth.floor(o.y), cz = Mth.floor(o.z);
        double a = r0 * r0, b = r1 * r1;
        for (int dx = -R; dx <= R; dx++)
            for (int dy = -R; dy <= R; dy++) {
                double xy = dx * dx + dy * dy;
                if (xy >= b) continue;
                int zMin = xy >= a ? 0 : Mth.ceil(Math.sqrt(a - xy)), zMax = Mth.ceil(Math.sqrt(b - xy));
                for (int dz = zMin; dz <= zMax; dz++) {
                    double d = xy + dz * dz;
                    if (d < a || d >= b) continue;
                    mirar(l, m.set(cx + dx, cy + dy, cz + dz), v);
                    if (dz != 0) mirar(l, m.set(cx + dx, cy + dy, cz - dz), v);
                }
            }
        Minecraft mc = Minecraft.getInstance();
        for (Entity e : l.getEntities((Entity) null, new AABB(o.x - r1, o.y - r1, o.z - r1, o.x + r1, o.y + r1, o.z + r1),
                x -> x != mc.player && mc.player != null && !x.isInvisibleTo(mc.player))) {
            double d = e.position().add(0.0D, e.getBbHeight() * 0.5D, 0.0D).distanceToSqr(o.x, o.y, o.z);
            if (d >= a && d < b) ENTES.put(e.getId(), reloj);
        }
    }

    /** Apunta ese bloque si es sólido y da al aire. */
    private static void mirar(ClientLevel l, BlockPos.MutableBlockPos m, BlockPos.MutableBlockPos v) {
        BlockState s = l.getBlockState(m);
        if (s.isAir() || s.getCollisionShape(l, m).isEmpty()) return;
        boolean alAire = false;
        for (Direction dir : Direction.values())
            if (l.getBlockState(v.setWithOffset(m, dir)).isAir()) {
                alAire = true;
                break;
            }
        if (!alAire) return;
        long clave = m.asLong();
        BLOQUES.remove(clave);
        BLOQUES.put(clave, reloj);
        if (BLOQUES.size() > MAX_BLOQUES) {
            Iterator<Long> it = BLOQUES.keySet().iterator();
            it.next();
            it.remove();
        }
    }

    /** Para la prueba en el juego: cuántas aristas de bloques se ven ahora. */
    public static int bloquesVistos() {
        return BLOQUES.size();
    }

    /** Para la prueba en el juego: cuántas siluetas de criaturas se ven ahora. */
    public static int entesVistos() {
        return ENTES.size();
    }

    // ------------------------------------------------------------------ dibujar

    /** Ecolocalización: como con ceguera, no se dibuja el cielo (el sol, la luna y las estrellas). */
    public static boolean tapaCielo() {
        return activo();
    }

    /** Lo apuntado en mitad del nivel con shaders, para dibujar al acabar. */
    private static boolean pendiente;
    private static float ptGuardado;
    private static Vec3 camGuardada;
    private static Matrix4f proyeccionGuardada, vistaGuardada;
    private static Matrix3f normalGuardada;
    private static MultiBufferSource.BufferSource buferPropio;

    /**
     * Cuándo se dibuja. Sin shaders, tras la lluvia (o tras los translúcidos con gráficos «¡Fabulosos!», donde cada capa
     * va a su búfer): primero se tapa todo de negro y encima van las ondas. Con shaders de Oculus se apunta la cámara y
     * se dibuja al acabar el nivel ({@link #trasNivel}); nunca en la pasada de las sombras.
     */
    @SubscribeEvent
    public static void dibujar(RenderLevelStageEvent e) {
        boolean fabuloso = Minecraft.useShaderTransparency();
        RenderLevelStageEvent.Stage etapa = fabuloso ? RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS : RenderLevelStageEvent.Stage.AFTER_WEATHER;
        if (e.getStage() != etapa || !activo() || pasadaSombras()) return;
        Minecraft mc = Minecraft.getInstance();
        if (PantallaCliente.conShaders()) {
            pendiente = true;
            ptGuardado = e.getPartialTick();
            camGuardada = e.getCamera().getPosition();
            proyeccionGuardada = new Matrix4f(e.getProjectionMatrix());
            vistaGuardada = new Matrix4f(e.getPoseStack().last().pose());
            normalGuardada = new Matrix3f(e.getPoseStack().last().normal());
            return;
        }
        // la pila del evento ya lleva el giro de la cámara; la del juego se deja sin nada mientras tanto
        PoseStack vista = RenderSystem.getModelViewStack();
        vista.pushPose();
        vista.setIdentity();
        RenderSystem.applyModelViewMatrix();
        try {
            negro();
            if (!ONDAS.isEmpty() || !BLOQUES.isEmpty() || !ENTES.isEmpty())
                pintar(mc, e.getPoseStack(), e.getCamera().getPosition(), e.getPartialTick(), mc.renderBuffers().bufferSource());
        } finally {
            vista.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    /**
     * Desde {@code GameRendererMixin}, con el nivel ya compuesto por el paquete de shaders: todo negro y encima las ondas,
     * aristas y siluetas con los programas normales (la profundidad del mundo la tiene el paquete aparte: se ven a través
     * de las paredes).
     */
    public static void trasNivel() {
        if (!pendiente) return;
        pendiente = false;
        Minecraft mc = Minecraft.getInstance();
        if (!activo() || mc.level == null) return;
        mc.getMainRenderTarget().bindWrite(true);
        RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 1.0F);
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT | org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        if (ONDAS.isEmpty() && BLOQUES.isEmpty() && ENTES.isEmpty()) return;
        Matrix4f antes = RenderSystem.getProjectionMatrix();
        VertexSorting orden = RenderSystem.getVertexSorting();
        PoseStack vista = RenderSystem.getModelViewStack();
        vista.pushPose();
        vista.setIdentity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(proyeccionGuardada, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.enableDepthTest();
        try {
            PoseStack ps = new PoseStack();
            ps.last().pose().set(vistaGuardada);
            ps.last().normal().set(normalGuardada);
            if (buferPropio == null) buferPropio = MultiBufferSource.immediate(new BufferBuilder(1 << 16));
            pintar(mc, ps, camGuardada, ptGuardado, buferPropio);
        } finally {
            RenderSystem.setProjectionMatrix(antes, orden);
            vista.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /** Cada fotograma empieza sin nada apuntado. */
    @SubscribeEvent
    public static void fotograma(TickEvent.RenderTickEvent e) {
        if (e.phase == TickEvent.Phase.START) pendiente = false;
    }

    /** Tapa de negro todo lo dibujado hasta ahora sin tocar la profundidad: lo de después sigue chocando con el mundo. */
    private static void negro() {
        Matrix4f proyeccion = RenderSystem.getProjectionMatrix();
        VertexSorting orden = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        try {
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            b.vertex(-1.0D, -1.0D, 0.0D).color(0, 0, 0, 255).endVertex();
            b.vertex(1.0D, -1.0D, 0.0D).color(0, 0, 0, 255).endVertex();
            b.vertex(1.0D, 1.0D, 0.0D).color(0, 0, 0, 255).endVertex();
            b.vertex(-1.0D, 1.0D, 0.0D).color(0, 0, 0, 255).endVertex();
            BufferUploader.drawWithShader(b.end());
        } finally {
            RenderSystem.setProjectionMatrix(proyeccion, orden);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    private static void pintar(Minecraft mc, PoseStack ps, Vec3 cam, float parcial, MultiBufferSource.BufferSource bs) {
        float nieblaIni = RenderSystem.getShaderFogStart(), nieblaFin = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(1.0E6F);
        RenderSystem.setShaderFogEnd(1.0E6F + 1.0F);
        try {
            ps.pushPose();
            ps.translate(-cam.x, -cam.y, -cam.z);
            VertexConsumer vc = bs.getBuffer(RenderType.lines());
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (Map.Entry<Long, Integer> b : BLOQUES.entrySet()) {
                float edad = reloj - b.getValue() + parcial;
                float a = edad < 4 ? 1.0F : Mth.clamp(1.0F - (edad - 4) / (DURA_BLOQUE - 4), 0.0F, 1.0F);
                m.set(b.getKey());
                LevelRenderer.renderLineBox(ps, vc, new AABB(m), CR, CG, CB, a * a);
            }
            if (mc.level != null)
                for (Map.Entry<Integer, Integer> en : ENTES.entrySet()) {
                    Entity e = mc.level.getEntity(en.getKey());
                    if (e == null || mc.player != null && e.isInvisibleTo(mc.player)) continue;
                    float a = Mth.clamp(1.0F - (reloj - en.getValue() + parcial) / DURA_ENTE, 0.0F, 1.0F);
                    AABB caja = e.getBoundingBox().move(Mth.lerp(parcial, e.xOld, e.getX()) - e.getX(),
                            Mth.lerp(parcial, e.yOld, e.getY()) - e.getY(), Mth.lerp(parcial, e.zOld, e.getZ()) - e.getZ());
                    LevelRenderer.renderLineBox(ps, vc, caja, 0.85F, 0.95F, 1.0F, a);
                }
            Matrix4f m4 = ps.last().pose();
            Matrix3f m3 = ps.last().normal();
            for (Onda o : ONDAS) {
                float r = Mth.lerp(parcial, o.rAntes, o.r);
                float a = Mth.clamp(1.0F - r / o.max, 0.0F, 1.0F) * 0.9F;
                for (int plano = 0; plano < 3; plano++) circulo(vc, m4, m3, o, r, plano, a);
            }
            ps.popPose();
            bs.endBatch(RenderType.lines());
        } finally {
            RenderSystem.setShaderFogStart(nieblaIni);
            RenderSystem.setShaderFogEnd(nieblaFin);
        }
    }

    /** Un círculo de la onda en uno de los tres planos. */
    private static void circulo(VertexConsumer vc, Matrix4f m4, Matrix3f m3, Onda o, float r, int plano, float a) {
        int n = 48;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            float[] p0 = punto(o, r, plano, a0), p1 = punto(o, r, plano, a1);
            float nx = p1[0] - p0[0], ny = p1[1] - p0[1], nz = p1[2] - p0[2];
            float l = Mth.sqrt(nx * nx + ny * ny + nz * nz);
            if (l < 1.0E-5F) continue;
            nx /= l;
            ny /= l;
            nz /= l;
            vc.vertex(m4, p0[0], p0[1], p0[2]).color(CR, CG, CB, a).normal(m3, nx, ny, nz).endVertex();
            vc.vertex(m4, p1[0], p1[1], p1[2]).color(CR, CG, CB, a).normal(m3, nx, ny, nz).endVertex();
        }
    }

    private static float[] punto(Onda o, float r, int plano, double ang) {
        float c = (float) (Math.cos(ang) * r), s = (float) (Math.sin(ang) * r);
        return switch (plano) {
            case 0 -> new float[]{(float) o.x + c, (float) o.y, (float) o.z + s};
            case 1 -> new float[]{(float) o.x + c, (float) o.y + s, (float) o.z};
            default -> new float[]{(float) o.x, (float) o.y + s, (float) o.z + c};
        };
    }

    // ------------------------------------------------------------------ Oculus

    private static java.lang.reflect.Method irisSombras;
    private static Object irisApi;
    private static boolean sinIris;

    /** Si Oculus (o Iris) está dibujando las sombras ahora: ahí no se dibuja (saldría todo dos veces, como sombras). */
    private static boolean pasadaSombras() {
        if (sinIris) return false;
        try {
            if (irisSombras == null) {
                Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApi = c.getMethod("getInstance").invoke(null);
                irisSombras = c.getMethod("isRenderingShadowPass");
            }
            return (Boolean) irisSombras.invoke(irisApi);
        } catch (Throwable t) {
            sinIris = true;
            return false;
        }
    }
}
