package com.miscelanea.client.camaras;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Una cámara que estoy viendo, en este cliente: dónde está y hacia dónde mira (lo dice el servidor), la imagen que se va
 * dibujando desde ella y, para el dibujado normal del juego, qué secciones del mundo se ven desde ella.
 *
 * <p>Lo de las secciones sigue el método de los marcos de SecurityCraft: se parte de la sección de la cámara y se va
 * avanzando a las vecinas por las caras por las que "se ve a través" (eso lo sabe cada sección una vez preparada), sin
 * salirse de la zona que manda el servidor; de todas esas, se dibujan las que caen dentro de lo que enfoca la cámara.
 */
public final class SenalCamara {
    /** Tamaño de la imagen (16:9). */
    public static final int ANCHO = 640, ALTO = 360;

    public final int canal;
    final BlockPos pos;
    final int radio, cx, cz;
    /** La cámara ya está cargada en el servidor y se sabe hacia dónde mira. */
    boolean lista;
    double ox, oy, oz;
    float yaw, pitch;

    /** La imagen, lista para dibujarse como cualquier textura (null hasta el primer fotograma). */
    public ResourceLocation rl;
    public final int ancho = ANCHO, alto = ALTO;
    /** Cuándo se dibujó el primer fotograma y el último (milisegundos), y cuántos van. */
    public long primero, ultimo;
    public int total;

    /** Donde se dibuja el mundo y la copia ya derecha que enseñan las teles (lo dibujado sale de abajo arriba). */
    TextureTarget lienzo, salida;

    SenalCamara(int canal, BlockPos pos, int radio) {
        this.canal = canal;
        this.pos = pos;
        this.radio = radio;
        cx = pos.getX() >> 4;
        cz = pos.getZ() >> 4;
    }

    boolean cubre(int x, int z, int margen) {
        return Math.abs(x - cx) <= radio + margen && Math.abs(z - cz) <= radio + margen;
    }

    // ------------------------------------------------------------------ la imagen
    /** Una textura del juego que no es más que la imagen de un lienzo (que es quien la crea y la borra). */
    private static final class Textura extends AbstractTexture {
        Textura(int id) {
            this.id = id;
        }

        @Override
        public void load(ResourceManager m) {}

        @Override
        public void releaseId() {}

        @Override
        public void close() {}
    }

    void prepararLienzos() {
        if (lienzo != null) return;
        lienzo = new TextureTarget(ANCHO, ALTO, true, Minecraft.ON_OSX);
        salida = new TextureTarget(ANCHO, ALTO, false, Minecraft.ON_OSX);
        salida.setFilterMode(GL11.GL_LINEAR);
        rl = new ResourceLocation(com.miscelanea.Miscelanea.MOD_ID, "camaras/senal_" + canal + "_" + Integer.toHexString(System.identityHashCode(this)));
        Minecraft.getInstance().getTextureManager().register(rl, new Textura(salida.getColorTextureId()));
    }

    /** Pasa lo dibujado a la imagen que enseñan las teles, dándole la vuelta. */
    void publicar() {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, lienzo.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, salida.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, ANCHO, ALTO, 0, ALTO, ANCHO, 0, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        // opaca del todo: lo dibujado deja zonas medio transparentes (agua, cristal...) y las teles las recortarían
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, salida.frameBufferId);
        com.mojang.blaze3d.systems.RenderSystem.colorMask(false, false, false, true);
        com.mojang.blaze3d.systems.RenderSystem.clearColor(0, 0, 0, 1);
        com.mojang.blaze3d.systems.RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        com.mojang.blaze3d.systems.RenderSystem.colorMask(true, true, true, true);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        long ahora = net.minecraft.Util.getMillis();
        if (total == 0) primero = ahora;
        ultimo = ahora;
        total++;
    }

    void cerrar() {
        if (rl != null) Minecraft.getInstance().getTextureManager().release(rl);
        rl = null;
        if (lienzo != null) lienzo.destroyBuffers();
        if (salida != null) salida.destroyBuffers();
        lienzo = salida = null;
        enRango.clear();
        posiciones.clear();
        visibles.clear();
        porPreparar.clear();
    }

    // ------------------------------------------------------------------ qué secciones se ven (dibujado normal del juego)
    private static final Direction[] CARAS = Direction.values();
    /** Todas las secciones a las que se llega desde la cámara (también las que aún no están preparadas: así el juego las prepara). */
    private final List<LevelRenderer.RenderChunkInfo> enRango = new ArrayList<>();
    private final LongOpenHashSet posiciones = new LongOpenHashSet();
    /** De las de arriba, las que caen dentro de lo que enfoca la cámara. */
    private final List<LevelRenderer.RenderChunkInfo> visibles = new ArrayList<>();
    /** Las que aún no están preparadas: hasta que lo estén no se sabe por qué caras se ve a través de ellas. */
    private final List<LevelRenderer.RenderChunkInfo> porPreparar = new ArrayList<>();
    private boolean hayQueRecortar = true;
    private int generacion = -1;

    private void empezarDeNuevo() {
        generacion = MundoCamaras.generacion;
        enRango.clear();
        posiciones.clear();
        visibles.clear();
        porPreparar.clear();
        hayQueRecortar = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        int sy = Mth.clamp(Mth.floor(oy) >> 4, mc.level.getMinSection(), mc.level.getMaxSection() - 1);
        ChunkRenderDispatcher.RenderChunk inicio = MundoCamaras.seccion(Mth.floor(ox) >> 4, sy, Mth.floor(oz) >> 4, true);
        if (inicio == null) return;
        LevelRenderer.RenderChunkInfo info = new LevelRenderer.RenderChunkInfo(inicio, null, 0);
        enRango.add(info);
        posiciones.add(inicio.getOrigin().asLong());
        porPreparar.add(info);
    }

    /** Avanza desde las secciones recién preparadas a sus vecinas. Se llama antes de cada dibujado. */
    void descubrir() {
        if (generacion != MundoCamaras.generacion) empezarDeNuevo();
        if (porPreparar.isEmpty()) return;
        ArrayDeque<LevelRenderer.RenderChunkInfo> cola = new ArrayDeque<>(porPreparar);
        porPreparar.clear();
        while (!cola.isEmpty()) {
            LevelRenderer.RenderChunkInfo info = cola.poll();
            ChunkRenderDispatcher.CompiledChunk preparada = info.chunk.getCompiledChunk();
            if (preparada == ChunkRenderDispatcher.CompiledChunk.UNCOMPILED) {
                porPreparar.add(info);
                continue;
            }
            BlockPos o = info.chunk.getOrigin();
            for (Direction d : CARAS) {
                int sx = (o.getX() >> 4) + d.getStepX(), sy = (o.getY() >> 4) + d.getStepY(), sz = (o.getZ() >> 4) + d.getStepZ();
                if (!cubre(sx, sz, 0)) continue;
                ChunkRenderDispatcher.RenderChunk vecina = MundoCamaras.seccion(sx, sy, sz, true);
                if (vecina == null) continue;
                long k = vecina.getOrigin().asLong();
                if (posiciones.contains(k) || !seVeHacia(preparada, d)) continue;
                LevelRenderer.RenderChunkInfo nueva = new LevelRenderer.RenderChunkInfo(vecina, null, 0);
                enRango.add(nueva);
                posiciones.add(k);
                cola.add(nueva);
                hayQueRecortar = true;
            }
        }
    }

    /** ¿Se puede salir de esa sección por la cara {@code d} entrando por alguna otra? */
    private static boolean seVeHacia(ChunkRenderDispatcher.CompiledChunk s, Direction d) {
        for (Direction otra : CARAS) if (s.facesCanSeeEachother(otra, d)) return true;
        return false;
    }

    /** Se queda con las secciones que caen dentro de lo que enfoca la cámara (la cámara no se mueve: solo si hay nuevas). */
    void recortar(Frustum enfoque) {
        if (!hayQueRecortar && !visibles.isEmpty()) return;
        hayQueRecortar = false;
        visibles.clear();
        for (LevelRenderer.RenderChunkInfo s : enRango) if (enfoque.isVisible(s.chunk.getBoundingBox())) visibles.add(s);
    }

    /** Le da al juego la lista de secciones que tiene que dibujar para esta cámara. */
    void aplicar(ObjectArrayList<LevelRenderer.RenderChunkInfo> destino) {
        destino.clear();
        // la primera vez aún no se ha podido recortar (hace falta haber dibujado una vez): van todas
        destino.addAll(visibles.isEmpty() ? enRango : visibles);
    }

    int secciones() {
        return enRango.size();
    }
}
