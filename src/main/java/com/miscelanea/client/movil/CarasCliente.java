package com.miscelanea.client.movil;

import com.miscelanea.Miscelanea;
import com.miscelanea.client.movil.ui.Ui;
import com.miscelanea.movil.Caras;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Las caras de la gente en el móvil (de Miscelánea, con la base nueva): si el jugador tiene un modelo de
 * <b>Customizable Player Models</b>, la cabeza de su modelo; si no, la cabeza de su piel.
 *
 * <p>Con CPM instalado, cada medio minuto, si estás quieto con las manos libres (sin el móvil delante), tu juego dibuja
 * la cabeza de TU modelo de frente en una imagen de 64×64 y, si ha cambiado, la sube al servidor ({@link Caras}). Las de
 * los demás se piden una a una cuando hay que dibujarlas, y se vuelven a pedir pasados unos minutos. Si el jugador está
 * cerca, se dibuja su modelo de verdad; si no hay imagen ni modelo, la piel.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT)
public final class CarasCliente {

    private CarasCliente() {}

    private static final int T = Caras.LADO;
    /** Cuánto vale una cara que ya ha llegado antes de volver a pedirla (ms). */
    private static final long CADUCA = 5 * 60_000L;

    /** Una cara que ha llegado: su textura (null si no tiene) y cuándo. */
    private record Cara(DynamicTexture tex, ResourceLocation rl, long cuando) {}

    private static final Map<UUID, Cara> CARAS = new HashMap<>();
    /** Las que hay que pedir en el próximo tic, y las ya pedidas que aún no han llegado. */
    private static final Set<UUID> POR_PEDIR = new LinkedHashSet<>(), PEDIDAS = new LinkedHashSet<>();
    private static long ultimaFoto, entro = -1;
    private static byte[] ultimaMandada;
    private static TextureTarget lienzo;

    /** Con CPM (o en la prueba en el juego, para probar el camino aunque no esté). */
    private static boolean cpm = ModList.get().isLoaded("cpm") || Boolean.getBoolean("miscelanea.prueba")
            || Boolean.getBoolean("miscelanea.prueba.nova");

    /** Mientras se dibuja una cabeza para el móvil: sin la pose de sujetar el móvil ni el móvil en la mano. */
    public static boolean dibujandoCara;

    public static boolean cpm() {
        return cpm;
    }

    static void registrar() {
        MovilCliente.alRecibir(Caras.GRUPO, "cara", b -> recibir(b.readUUID(), b.readByteArray(Caras.MAX + 16)));
        MovilCliente.alSalir(CarasCliente::limpiar);
    }

    private static void recibir(UUID id, byte[] png) {
        PEDIDAS.remove(id);
        quitar(id);
        DynamicTexture t = null;
        ResourceLocation rl = null;
        if (png.length > 0) {
            try {
                NativeImage img = NativeImage.read(png);
                if (img.getWidth() == T && img.getHeight() == T) {
                    t = new DynamicTexture(img);
                    rl = Minecraft.getInstance().getTextureManager().register("miscelanea_cara", t);
                } else img.close();
            } catch (Exception ignorada) {
                t = null;
            }
        }
        CARAS.put(id, new Cara(t, rl, Util.getMillis()));
    }

    private static void quitar(UUID id) {
        Cara c = CARAS.remove(id);
        if (c != null && c.rl() != null) Minecraft.getInstance().getTextureManager().release(c.rl());
    }

    static void limpiar() {
        for (UUID id : new ArrayList<>(CARAS.keySet())) quitar(id);
        POR_PEDIR.clear();
        PEDIDAS.clear();
        ultimaMandada = null;
        entro = -1;
    }

    /** Si ya se tiene la cara (de su modelo) de ese jugador. */
    public static boolean tiene(UUID id) {
        Cara c = CARAS.get(id);
        return c != null && c.rl() != null;
    }

    /** La cara subida de ese jugador, pidiéndola si hace falta; null si no hay (todavía). */
    private static Cara subida(UUID id) {
        Cara c = CARAS.get(id);
        if ((c == null || Util.getMillis() - c.cuando() > CADUCA) && !PEDIDAS.contains(id)) POR_PEDIR.add(id);
        return c;
    }

    /** La piel de ese jugador (la de por defecto si no se conoce). */
    public static ResourceLocation piel(UUID id) {
        ClientPacketListener c = Minecraft.getInstance().getConnection();
        PlayerInfo pi = c == null || id == null ? null : c.getPlayerInfo(id);
        return pi != null ? pi.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(id == null ? new UUID(0, 0) : id);
    }

    /**
     * La cara de ese jugador en un cuadrado (con las esquinas redondeadas con el color de fondo): la de su modelo de CPM
     * si la ha subido (o si está cerca y se puede dibujar), y si no, la cabeza de su piel con el sombrero.
     */
    public static void cara(GuiGraphics g, UUID id, int x, int y, int tam, int fondo) {
        if (cpm && id != null) {
            Cara c = subida(id);
            if (c != null && c.rl() != null) {
                Ui.redondo(g, x, y, tam, tam, Math.max(1, tam / 8), 0xFF2A3640);
                RenderSystem.enableBlend();
                g.blit(c.rl(), x, y, tam, tam, 0, 0, T, T, T, T);
                RenderSystem.disableBlend();
                return;
            }
            if (tam >= 14 && caraModelo(g, id, x, y, tam)) return;
        }
        PlayerFaceRenderer.draw(g, piel(id), x, y, tam);
        int e = Math.max(1, tam / 8);
        Ui.rect(g, x, y, e, e, fondo);
        Ui.rect(g, x + tam - e, y, e, e, fondo);
        Ui.rect(g, x, y + tam - e, e, e, fondo);
        Ui.rect(g, x + tam - e, y + tam - e, e, e, fondo);
    }

    /** Su modelo de verdad, si el jugador está cargado cerca. @return false si no se puede (y se usa la piel) */
    private static boolean caraModelo(GuiGraphics g, UUID id, int x, int y, int tam) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        Player p = mc.level.getPlayerByUUID(id);
        if (p == null || p.isInvisible() || p.isSpectator() || p.isSleeping()) return false;
        Matrix4f m = g.pose().last().pose();
        org.joml.Vector4f a = m.transform(new org.joml.Vector4f(x, y, 0, 1)), b = m.transform(new org.joml.Vector4f(x + tam, y + tam, 0, 1));
        int sx0 = (int) Math.floor(Math.min(a.x(), b.x())), sy0 = (int) Math.floor(Math.min(a.y(), b.y()));
        int sx1 = (int) Math.ceil(Math.max(a.x(), b.x())), sy1 = (int) Math.ceil(Math.max(a.y(), b.y()));
        Ui.redondo(g, x, y, tam, tam, Math.max(1, tam / 8), 0xFF2A3640);
        g.enableScissor(sx0, sy0, sx1, sy1);
        try {
            // si algo falla una vez, no se vuelve a intentar
            if (!cabeza(g, p, x, y, tam, 120)) cpm = false;
        } finally {
            g.disableScissor();
        }
        return cpm;
    }

    /**
     * Dibuja la cabeza del modelo del jugador (con lo que pinte CPM) de frente, centrada en el cuadrado (x, y, tam).
     * No recorta: lo que sobresalga (hombros, pelo) se sale del cuadrado. @return false si ha fallado
     */
    static boolean cabeza(GuiGraphics g, Player p, float x, float y, float tam, float z) {
        Minecraft mc = Minecraft.getInstance();
        boolean empujado = false, bien = true;
        float yb = p.yBodyRot, ybo = p.yBodyRotO, yr = p.getYRot(), yro = p.yRotO, xr = p.getXRot(), xro = p.xRotO, yh = p.yHeadRot, yho = p.yHeadRotO;
        dibujandoCara = true;
        try {
            p.yBodyRot = p.yBodyRotO = 180F;
            p.setYRot(180F);
            p.yRotO = 180F;
            p.setXRot(0);
            p.xRotO = 0;
            p.yHeadRot = p.yHeadRotO = 180F;
            float esc = tam / 0.62F;
            float alto = p.getEyeHeight() + 0.12F;
            g.pose().pushPose();
            empujado = true;
            g.pose().translate(x + tam / 2F, y + tam / 2F, z);
            g.pose().mulPoseMatrix(new Matrix4f().scaling(esc, esc, -esc));
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(180F));
            g.pose().translate(0, -alto, 0);
            com.mojang.blaze3d.platform.Lighting.setupForEntityInInventory();
            var d = mc.getEntityRenderDispatcher();
            d.overrideCameraOrientation(com.mojang.math.Axis.XP.rotationDegrees(0).conjugate());
            d.setRenderShadow(false);
            RenderSystem.runAsFancy(() -> d.render(p, 0, 0, 0, 0, 1F, g.pose(), g.bufferSource(), 0xF000F0));
            g.flush();
            d.setRenderShadow(true);
            com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
        } catch (RuntimeException e) {
            bien = false;
        } finally {
            dibujandoCara = false;
            if (empujado) g.pose().popPose();
            p.yBodyRot = yb;
            p.yBodyRotO = ybo;
            p.setYRot(yr);
            p.yRotO = yro;
            p.setXRot(xr);
            p.xRotO = xro;
            p.yHeadRot = yh;
            p.yHeadRotO = yho;
        }
        return bien;
    }

    // ------------------------------------------------------------------ pedir las de los demás

    @SubscribeEvent
    public static void tic(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || POR_PEDIR.isEmpty() || Minecraft.getInstance().player == null) return;
        // solo con el móvil encima: el servidor no atiende a quien no lo lleva
        if (MovilCliente.elMovil(Minecraft.getInstance().player).isEmpty()) {
            POR_PEDIR.clear();
            return;
        }
        List<UUID> ahora = new ArrayList<>();
        for (UUID id : POR_PEDIR) {
            if (ahora.size() >= Caras.MAX_PEDIDAS) break;
            ahora.add(id);
        }
        POR_PEDIR.removeAll(ahora);
        PEDIDAS.addAll(ahora);
        MovilCliente.accion(Caras.GRUPO, "pedir", b -> {
            b.writeVarInt(ahora.size());
            for (UUID id : ahora) b.writeUUID(id);
        });
    }

    // ------------------------------------------------------------------ subir la mía

    /** Si ahora mismo se le está mirando el móvil o lo tiene en la mano: entonces no se le hace la foto de la cara. */
    public static java.util.function.BooleanSupplier ocupado = () -> false;

    @SubscribeEvent
    public static void fotograma(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !cpm) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            entro = -1;
            return;
        }
        long ahora = Util.getMillis();
        if (entro < 0) entro = ahora;
        if (ahora - entro < 6000 || ahora - ultimaFoto < 30000) return;
        // solo con las manos libres, con el móvil encima (si no, el servidor no la coge) y sin nada raro encima
        if (mc.screen instanceof MovilScreen || ocupado.getAsBoolean() || MovilCliente.elMovil(p).isEmpty() || p.isSleeping() || p.isInvisible()
                || p.isSpectator() || p.isUsingItem() || p.swinging || p.isPassenger() || p.isFallFlying() || p.isVisuallySwimming()) return;
        ultimaFoto = ahora;
        byte[] png = foto(mc, p);
        if (png == null || !Caras.valida(png) || Arrays.equals(png, ultimaMandada)) return;
        ultimaMandada = png;
        MovilCliente.accion(Caras.GRUPO, "subir", b -> b.writeByteArray(png));
        // la mía se ve ya, sin esperar
        recibir(p.getUUID(), png);
    }

    /** La cabeza de mi modelo, de frente, en PNG de 64×64 con fondo transparente. */
    private static byte[] foto(Minecraft mc, LocalPlayer p) {
        Matrix4f proyAntes = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting ordenAntes = RenderSystem.getVertexSorting();
        PoseStack mv = RenderSystem.getModelViewStack();
        boolean empujado = false;
        try {
            if (lienzo == null) lienzo = new TextureTarget(T, T, true, Minecraft.ON_OSX);
            lienzo.setClearColor(0, 0, 0, 0);
            lienzo.clear(Minecraft.ON_OSX);
            lienzo.bindWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, T, T, 0, 1000, 3000), VertexSorting.ORTHOGRAPHIC_Z);
            mv.pushPose();
            empujado = true;
            mv.setIdentity();
            mv.translate(0, 0, -2000);
            RenderSystem.applyModelViewMatrix();
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            if (!cabeza(g, p, 0, 0, T, 0)) return null;
            g.flush();
            try (NativeImage img = new NativeImage(T, T, false)) {
                RenderSystem.bindTexture(lienzo.getColorTextureId());
                img.downloadTexture(0, false);
                img.flipY();
                // vacía (algo no se ha dibujado): no se manda
                boolean algo = false;
                for (int yy = 0; yy < T && !algo; yy += 4)
                    for (int xx = 0; xx < T && !algo; xx += 4) algo = (img.getPixelRGBA(xx, yy) >>> 24) > 0;
                return algo ? img.asByteArray() : null;
            }
        } catch (Exception ex) {
            Miscelanea.LOGGER.debug("[Móvil] No se pudo hacer la foto de la cara", ex);
            return null;
        } finally {
            if (empujado) mv.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(proyAntes, ordenAntes);
            mc.getMainRenderTarget().bindWrite(true);
        }
    }
}
