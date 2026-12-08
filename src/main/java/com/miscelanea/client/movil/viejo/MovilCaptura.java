package com.miscelanea.client.movil.viejo;

import com.miscelanea.Miscelanea;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBIWriteCallback;
import org.lwjgl.stb.STBImage;
import org.lwjgl.stb.STBImageWrite;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * Cámara del móvil. Cuando hace falta (visor abierto o videollamada con cámara), justo después de dibujar el mundo y
 * antes de la mano y el HUD ({@code AFTER_PARTICLES}; con shaders, al acabar de dibujar el nivel, ver
 * {@link #trasNivel()}), copia en la GPU el centro de la pantalla a una textura: en
 * vertical una franja 9:16 (360x640) y con el móvil girado una 16:9 (640x360). De ahí salen el visor, la foto (180x320
 * o 320x180) y las imágenes de vídeo (72x128 por defecto, siempre en vertical), que se comprimen en JPEG con STB.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT)
public final class MovilCaptura {
    private MovilCaptura() {}

    public static final int MW = 360, MH = 640, FW = 180, FH = 320;
    private static TextureTarget medio, medioH, foto, fotoH, video;
    private static TextureTarget previa, previaH, clip;
    private static long pedidoHasta;
    private static boolean hay, hayH, horizontal;
    /** Zoom digital (1 a 4): recorta el centro de la pantalla antes de copiarlo. */
    public static float zoom = 1;
    /** Filtro de la cámara ({@link Filtros}); se aplica a las fotos, los vídeos y la vista previa. */
    public static int filtro;

    /** Pedirlo en cada fotograma mientras se necesite (en vertical). */
    public static void pedir() {
        pedir(false);
    }

    /** Pedirlo en cada fotograma mientras se necesite; horizontal = con el móvil girado (16:9). */
    public static void pedir(boolean horiz) {
        if (horiz != horizontal) {
            // al girar, el visor no enseña la imagen vieja de la otra forma
            if (horiz) hayH = false;
            else hay = false;
        }
        horizontal = horiz;
        pedidoHasta = Util.getMillis() + 300;
        fotogramaPedido = fotograma;
    }

    /** Fotogramas dibujados y en cuál se pidió por última vez (si el juego va a pocos fps, 300 ms no llegan). */
    private static int fotograma, fotogramaPedido = -100;

    @SubscribeEvent
    public static void contar(net.minecraftforge.event.TickEvent.RenderTickEvent e) {
        if (e.phase == net.minecraftforge.event.TickEvent.Phase.START) fotograma++;
    }

    /** ¿Se ha pedido hace poco (en tiempo o en fotogramas)? */
    private static boolean pedido() {
        if (com.miscelanea.client.camaras.CamarasCliente.dibujando) return false;   // dibujando una cámara de vigilancia: no es la vista del jugador
        return Util.getMillis() <= pedidoHasta || fotograma - fotogramaPedido <= 2;
    }

    public static boolean lista() {
        return (horizontal ? hayH && medioH != null : hay && medio != null) && pedido();
    }

    private static TextureTarget nuevo(int w, int h) {
        TextureTarget t = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        t.setFilterMode(GL11.GL_LINEAR);
        return t;
    }

    // ------------------------------------------------------------------ shaders
    private static long ultMiraShaders;
    private static boolean shaders;
    private static java.lang.reflect.Method irisEnUso;
    private static Object irisApi;
    private static boolean sinIris, avisadoShaders;

    /** ¿Hay un pack de shaders puesto (Oculus/Iris)? Se mira una vez por segundo, por reflexión (no hace falta tenerlo). */
    public static boolean shaders() {
        long ahora = Util.getMillis();
        if (ahora - ultMiraShaders < 1000) return shaders;
        ultMiraShaders = ahora;
        if (sinIris) return shaders = false;
        try {
            if (irisEnUso == null) {
                Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApi = c.getMethod("getInstance").invoke(null);
                irisEnUso = c.getMethod("isShaderPackInUse");
            }
            shaders = (Boolean) irisEnUso.invoke(irisApi);
        } catch (Throwable t) {
            sinIris = true;
            shaders = false;
        }
        return shaders;
    }

    /** En qué fotograma se copió la imagen con shaders (para que el respaldo de abajo no la copie dos veces). */
    private static int fotogramaCapturado = -100;
    private static boolean avisadoRespaldo;

    /** Con shaders la copia es más pesada (el pack ya ha gastado la GPU): se copia un fotograma sí y otro no. */
    private static boolean tocaCopiarConShaders() {
        return !hayVisor() || (fotograma & 1) == 0;
    }

    private static boolean hayVisor() {
        return horizontal ? hayH : hay;
    }

    /** Desde {@code GameRendererMixin}: el nivel ya está dibujado del todo (con shaders, ya compuesto). */
    public static void trasNivel() {
        if (pedido() && shaders()) {
            if (!avisadoShaders) {
                avisadoShaders = true;
                Miscelanea.LOGGER.info("[Móvil] Cámara con shaders: se copia la imagen tras componer el pack");
            }
            fotogramaCapturado = fotograma;   // aunque este fotograma se salte, el respaldo no debe copiar otra vez
            if (tocaCopiarConShaders()) capturar();
        }
    }

    /**
     * Respaldo con shaders, independiente de cómo dibuje cada pack: justo antes del HUD el mundo ya está compuesto en la
     * pantalla. Si el enganche del mixin no se ha aplicado (con Iris puede pasar: es opcional y falla sin avisar) la cámara
     * se quedaba negra o parada; así se copia aquí. Si el mixin sí ha copiado en este fotograma, no hace nada.
     */
    @SubscribeEvent
    public static void respaldoConShaders(net.minecraftforge.client.event.RenderGuiEvent.Pre e) {
        if (!pedido() || !shaders() || fotogramaCapturado == fotograma) return;
        if (!avisadoRespaldo) {
            avisadoRespaldo = true;
            Miscelanea.LOGGER.warn("[Móvil] Cámara con shaders: el enganche del mixin no ha copiado la imagen; se usa el respaldo (antes del HUD)");
        }
        fotogramaCapturado = fotograma;
        if (tocaCopiarConShaders()) capturar();
    }

    /** Con shaders y el móvil abierto, la mano no se dibuja: si no, saldría en las fotos (se copia después de ella). */
    @SubscribeEvent
    public static void mano(net.minecraftforge.client.event.RenderHandEvent e) {
        if (pedido() && shaders() && Minecraft.getInstance().screen instanceof MovilScreen) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void nivel(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !pedido() || shaders()) return;
        capturar();
    }

    private static void capturar() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int sw = main.width, sh = main.height;
        float z = Math.max(1, Math.min(4, zoom));
        if (horizontal) {
            if (medioH == null) medioH = nuevo(MH, MW);
            int cw = Math.min(sw, sh * 16 / 9), ch = Math.min(sh, cw * 9 / 16);
            cw = Math.max(16, (int) (cw / z));
            ch = Math.max(9, (int) (ch / z));
            int x0 = (sw - cw) / 2, y0 = (sh - ch) / 2;
            copiar(main, x0, y0, x0 + cw, y0 + ch, medioH);
            hayH = true;
        } else {
            if (medio == null) medio = nuevo(MW, MH);
            int cw = Math.min(sw, sh * 9 / 16), ch = Math.min(sh, cw * 16 / 9);
            cw = Math.max(9, (int) (cw / z));
            ch = Math.max(16, (int) (ch / z));
            int x0 = (sw - cw) / 2, y0 = (sh - ch) / 2;
            copiar(main, x0, y0, x0 + cw, y0 + ch, medio);
            hay = true;
        }
        main.bindWrite(false);
    }

    public static void copiar(RenderTarget de, int x0, int y0, int x1, int y1, RenderTarget a) {
        // la copia respeta el recorte (scissor): dentro de la pantalla del móvil está puesto y la copia salía negra
        // (la vista previa con filtro y los vídeos cortos)
        boolean recorte = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        if (recorte) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, de.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, a.frameBufferId);
        // se lee siempre el primer adjunto de color: los packs de shaders pueden dejar el de la pantalla apuntando a otro
        // (y la copia salía negra o con otros colores)
        int leiaAntes = GL11.glGetInteger(GL11.GL_READ_BUFFER);
        GL30.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
        GL30.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
        GlStateManager._glBlitFrameBuffer(x0, y0, x1, y1, 0, 0, a.width, a.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, de.frameBufferId);
        GL30.glReadBuffer(leiaAntes);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        if (recorte) GL11.glEnable(GL11.GL_SCISSOR_TEST);
    }

    /** Textura GL del visor (al revés en vertical, como todas las de framebuffer). */
    public static int texturaVisor() {
        TextureTarget t = horizontal ? medioH : medio;
        return t == null ? -1 : t.getColorTextureId();
    }

    /** Foto de 180x320 (o 320x180 en horizontal) en JPEG de como mucho maxBytes (baja la calidad si hace falta), o null. */
    public static byte[] foto(int maxBytes) {
        boolean h = horizontal;
        TextureTarget de = h ? medioH : medio;
        if (!(h ? hayH : hay) || de == null) return null;
        TextureTarget a;
        if (h) {
            if (fotoH == null) fotoH = nuevo(FH, FW);
            a = fotoH;
        } else {
            if (foto == null) foto = nuevo(FW, FH);
            a = foto;
        }
        copiar(de, 0, 0, de.width, de.height, a);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        try (NativeImage img = descargar(a)) {
            Filtros.aplicar(img, filtro);
            for (int q : new int[]{88, 78, 66, 54, 42, 30}) {
                byte[] b = jpeg(img, q);
                if (b != null && b.length <= maxBytes) return b;
            }
        }
        return null;
    }

    /** Imagen de vídeo w x h en JPEG, o null. */
    public static byte[] video(int w, int h, int maxBytes) {
        if (horizontal || !hay || medio == null) return null;
        if (video == null || video.width != w || video.height != h) {
            if (video != null) video.destroyBuffers();
            video = nuevo(w, h);
            if (foto == null) foto = nuevo(FW, FH);
        }
        // por encima de 180 de ancho, de una vez desde 360x640 (pasar por 180x320 la estropearía); por debajo, en dos pasos
        // (640 → 320 → w) para que no salga tan dentado
        if (w > FW) {
            copiar(medio, 0, 0, MW, MH, video);
        } else {
            copiar(medio, 0, 0, MW, MH, foto);
            copiar(foto, 0, 0, FW, FH, video);
        }
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        try (NativeImage img = descargar(video)) {
            for (int q : new int[]{84, 74, 64, 54, 44, 34, 26}) {
                byte[] b = jpeg(img, q);
                if (b != null && b.length <= maxBytes) return b;
            }
        }
        return null;
    }

    /**
     * Imagen de un vídeo corto (w x h, en vertical u horizontal según esté la cámara) con el filtro puesto, en JPEG de como
     * mucho maxBytes; o null.
     */
    public static byte[] clip(int w, int h, int maxBytes) {
        boolean hz = horizontal;
        TextureTarget de = hz ? medioH : medio;
        if (!(hz ? hayH : hay) || de == null) return null;
        int cw = hz ? h : w, chh = hz ? w : h;     // w x h siempre en vertical; girado, al revés
        if (clip == null || clip.width != cw || clip.height != chh) {
            if (clip != null) clip.destroyBuffers();
            clip = nuevo(cw, chh);
        }
        TextureTarget mitad = paso(hz);
        copiar(de, 0, 0, de.width, de.height, mitad);
        copiar(mitad, 0, 0, mitad.width, mitad.height, clip);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        try (NativeImage img = descargar(clip)) {
            Filtros.aplicar(img, filtro);
            for (int q : new int[]{62, 48, 36, 26}) {
                byte[] b = jpeg(img, q);
                if (b != null && b.length <= maxBytes) return b;
            }
        }
        return null;
    }

    /** Diana intermedia de la mitad del tamaño (para reducir en dos pasos y que no salga dentado). */
    private static TextureTarget paso(boolean hz) {
        if (hz) {
            if (fotoH == null) fotoH = nuevo(FH, FW);
            return fotoH;
        }
        if (foto == null) foto = nuevo(FW, FH);
        return foto;
    }

    // ------------------------------------------------------------------ vista previa con filtro
    private static net.minecraft.client.renderer.texture.DynamicTexture texPrevia;
    private static net.minecraft.resources.ResourceLocation rlPrevia;
    private static long ultPrevia;
    private static boolean previaHoriz;
    public static final int PW = 108, PH = 192;

    /**
     * Con un filtro puesto, el visor enseña una copia pequeña ya filtrada (en el procesador), unas 12 veces por segundo.
     * Devuelve la textura, o null si aún no hay.
     */
    public static net.minecraft.resources.ResourceLocation previa() {
        boolean hz = horizontal;
        TextureTarget de = hz ? medioH : medio;
        if (!(hz ? hayH : hay) || de == null) return null;
        long ahora = Util.getMillis();
        if (rlPrevia != null && previaHoriz == hz && ahora - ultPrevia < 80) return rlPrevia;
        ultPrevia = ahora;
        TextureTarget a;
        if (hz) {
            if (previaH == null) previaH = nuevo(PH, PW);
            a = previaH;
        } else {
            if (previa == null) previa = nuevo(PW, PH);
            a = previa;
        }
        TextureTarget mitad = paso(hz);
        copiar(de, 0, 0, de.width, de.height, mitad);
        copiar(mitad, 0, 0, mitad.width, mitad.height, a);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        NativeImage img = descargar(a);
        Filtros.aplicar(img, filtro);
        // del framebuffer viene de abajo arriba: se le da la vuelta
        int w = img.getWidth(), h = img.getHeight();
        if (texPrevia == null || previaHoriz != hz || texPrevia.getPixels() == null) {
            soltarPrevia();
            texPrevia = new net.minecraft.client.renderer.texture.DynamicTexture(w, h, false);
            rlPrevia = Minecraft.getInstance().getTextureManager().register("miscelanea_previa", texPrevia);
            previaHoriz = hz;
        }
        NativeImage dst = texPrevia.getPixels();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) dst.setPixelRGBA(x, y, img.getPixelRGBA(x, h - 1 - y));
        img.close();
        texPrevia.upload();
        return rlPrevia;
    }

    public static void soltarPrevia() {
        if (rlPrevia != null) Minecraft.getInstance().getTextureManager().release(rlPrevia);
        rlPrevia = null;
        texPrevia = null;
    }

    public static NativeImage descargar(RenderTarget t) {
        NativeImage img = new NativeImage(t.width, t.height, false);
        RenderSystem.bindTexture(t.getColorTextureId());
        img.downloadTexture(0, true);
        return img;
    }

    /** JPEG con STB; la imagen viene de un framebuffer (de abajo arriba), así que se le da la vuelta. */
    public static byte[] jpeg(NativeImage img, int calidad) {
        int w = img.getWidth(), h = img.getHeight();
        ByteBuffer px = MemoryUtil.memAlloc(w * h * 3);
        ByteArrayOutputStream out = new ByteArrayOutputStream(16384);
        try {
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int c = img.getPixelRGBA(x, h - 1 - y);
                    px.put((byte) c).put((byte) (c >> 8)).put((byte) (c >> 16));
                }
            px.flip();
            try (STBIWriteCallback cb = STBIWriteCallback.create((ctx, data, size) -> {
                ByteBuffer b = STBIWriteCallback.getData(data, size);
                byte[] arr = new byte[size];
                b.get(arr);
                out.write(arr, 0, size);
            })) {
                if (STBImageWrite.stbi_write_jpg_to_func(cb, 0L, w, h, 3, px, calidad) == 0) return null;
            }
            return out.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            MemoryUtil.memFree(px);
        }
    }

    /** JPEG/PNG → NativeImage (RGBA), o null. */
    public static NativeImage decodificar(byte[] datos) {
        if (datos == null || datos.length == 0) return null;
        ByteBuffer in = MemoryUtil.memAlloc(datos.length);
        try (MemoryStack st = MemoryStack.stackPush()) {
            in.put(datos).flip();
            IntBuffer w = st.mallocInt(1), h = st.mallocInt(1), c = st.mallocInt(1);
            ByteBuffer px = STBImage.stbi_load_from_memory(in, w, h, c, 4);
            if (px == null) return null;
            try {
                int iw = w.get(0), ih = h.get(0);
                if (iw <= 0 || ih <= 0 || iw > 1024 || ih > 1024) return null;
                NativeImage img = new NativeImage(iw, ih, false);
                for (int y = 0; y < ih; y++)
                    for (int x = 0; x < iw; x++) {
                        int i = (y * iw + x) * 4;
                        int r = px.get(i) & 0xFF, gg = px.get(i + 1) & 0xFF, b = px.get(i + 2) & 0xFF;
                        img.setPixelRGBA(x, y, 0xFF000000 | (b << 16) | (gg << 8) | r);
                    }
                return img;
            } finally {
                STBImage.stbi_image_free(px);
            }
        } catch (Throwable t) {
            return null;
        } finally {
            MemoryUtil.memFree(in);
        }
    }

    /** Dibuja una textura GL (de framebuffer: voltearV) en un rectángulo, con recorte de UV. */
    public static void dibujar(GuiGraphics g, int tex, float x, float y, float w, float h, float u0, float v0, float u1, float v1, boolean voltearV) {
        if (tex < 0) return;
        g.flush();
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
        Matrix4f m = g.pose().last().pose();
        if (voltearV) {
            v0 = 1 - v0;
            v1 = 1 - v1;
        }
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        bb.vertex(m, x, y, 0).uv(u0, v0).endVertex();
        bb.vertex(m, x, y + h, 0).uv(u0, v1).endVertex();
        bb.vertex(m, x + w, y + h, 0).uv(u1, v1).endVertex();
        bb.vertex(m, x + w, y, 0).uv(u1, v0).endVertex();
        BufferUploader.drawWithShader(bb.end());
        RenderSystem.enableBlend();
    }

    /** El visor llenando (recortando) un rectángulo de proporción w:h. */
    public static void dibujarVisor(GuiGraphics g, int x, int y, int w, int h) {
        float ar = (float) w / h, src = horizontal ? (float) MH / MW : (float) MW / MH;
        float u0 = 0, u1 = 1, v0 = 0, v1 = 1;
        if (ar > src) {
            float k = src / ar;
            v0 = (1 - k) / 2;
            v1 = 1 - v0;
        } else {
            float k = ar / src;
            u0 = (1 - k) / 2;
            u1 = 1 - u0;
        }
        dibujar(g, texturaVisor(), x, y, w, h, u0, v0, u1, v1, true);
    }
}
