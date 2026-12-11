package com.miscelanea.client.movil.fotos;

import com.miscelanea.Miscelanea;
import com.miscelanea.movil.fotos.Hilos;
import com.miscelanea.movil.fotos.Imagenes;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * La previa del filtro en el visor de la cámara (lo que hacía la cámara de antes con {@code MovilCaptura.previa}): con
 * un filtro que no sea {@link Filtro#NORMAL}, el visor enseña el mundo ya filtrado, en pequeño y a unos 12 fotogramas
 * por segundo, para ver cómo va a salir la foto.
 *
 * <p><b>Sin tirones.</b> Se lee el visor igual que los vídeos ({@link CapturaGpu}: la tarjeta gráfica lo copia ya
 * reducido y se lee unos fotogramas después, sin esperar) y el filtro se hace en otro hilo; en el hilo del juego solo se
 * sube una textura pequeña. Mientras se graba un vídeo no se lee nada más: la previa sale de los mismos fotogramas del
 * vídeo, que ya llevan el filtro ({@link #desdeVideo}). Al cerrar la cámara se suelta todo.
 */
public final class PreviaFiltro {

    private PreviaFiltro() {}

    /** Cada cuánto se lee el visor (unos 12 por segundo) y lo más que mide la previa. */
    public static final long MS = 83L;
    public static final int ANCHO_MAX = 180, ALTO_MAX = 240;

    private static final CapturaGpu CAPTURA = new CapturaGpu(2, 2);
    private static final ExecutorService FONDO = Hilos.grupo("Miscelanea-Previa", 1);
    /** Si hay un filtro haciéndose en el otro hilo (solo uno a la vez: si el ordenador no da, se salta). */
    private static final AtomicBoolean FILTRANDO = new AtomicBoolean();

    /** Lo último filtrado, esperando a subirse a la textura (píxeles {@code 0xRRGGBB}). */
    private record Lista(int[] px, int w, int h, Filtro filtro) {}

    private static volatile Lista lista;
    private static long ultimaLectura;

    private static DynamicTexture textura;
    private static ResourceLocation rl;
    private static int texW, texH;
    /** El filtro de lo que enseña la textura y cuándo se subió. */
    private static Filtro deLaTextura;
    private static long subida;
    /** Previas subidas (para la prueba en el juego). */
    public static int hechas;

    /**
     * Lo llama la cámara en cada fotograma, al empezar a dibujar el móvil (el mundo ya está, sin HUD ni móvil), si no se
     * está haciendo una foto ni grabando. {@code visor}: dónde está el visor en la ventana.
     */
    static void fotograma(int[] visor, Filtro f) {
        CAPTURA.nuevoFotograma();
        if (CAPTURA.tieneRecursos()) CAPTURA.recoger(false, (px, orden, dato, ms) -> filtrar(px, CAPTURA.ancho(), CAPTURA.alto(), (Filtro) dato));
        if (f == Filtro.NORMAL) return;
        long ahora = Util.getMillis();
        if (ahora - ultimaLectura < MS || FILTRANDO.get()) return;
        int vw = visor[2] - visor[0], vh = visor[3] - visor[1];
        if (vw < Imagenes.MIN_LADO || vh < Imagenes.MIN_LADO) return;
        double k = Math.min(1.0D, Math.min((double) ANCHO_MAX / vw, (double) ALTO_MAX / vh));
        int w = Math.max(Imagenes.MIN_LADO, (int) Math.round(vw * k)), h = Math.max(Imagenes.MIN_LADO, (int) Math.round(vh * k));
        try {
            if (!CAPTURA.lista(w, h)) CAPTURA.preparar(w, h);
        } catch (RuntimeException e) {
            Miscelanea.LOGGER.warn("[Cámara] No se puede preparar la previa del filtro", e);
            CAPTURA.liberar();
            ultimaLectura = ahora + 5_000L;
            return;
        }
        if (!CAPTURA.hayLibre()) return;
        if (CAPTURA.copiar(visor, 0, f)) ultimaLectura = ahora;
    }

    /** El filtro, en el otro hilo. */
    private static void filtrar(int[] abgr, int w, int h, Filtro f) {
        if (!FILTRANDO.compareAndSet(false, true)) return;
        FONDO.execute(() -> {
            try {
                int[] px = CapturaGpu.aRgb(abgr);
                f.aplicar(px, w, h);
                lista = new Lista(px, w, h, f);
            } catch (Throwable e) {
                Miscelanea.LOGGER.warn("[Cámara] No se ha podido filtrar la previa", e);
            } finally {
                FILTRANDO.set(false);
            }
        });
    }

    /** Mientras se graba: un fotograma del vídeo, ya filtrado (de su hilo). Se coge uno cada {@link #MS} ms como mucho. */
    static void desdeVideo(int[] px, int w, int h, Filtro f) {
        if (f == Filtro.NORMAL) return;
        Lista l = lista;
        if (l != null && l.w() == w && l.h() == h && l.filtro() == f && Util.getMillis() - ultimaDelVideo < MS) return;
        ultimaDelVideo = Util.getMillis();
        lista = new Lista(px.clone(), w, h, f);
    }

    private static volatile long ultimaDelVideo;

    /**
     * Dibuja la previa en ese sitio de la vista si hay una al día con ese filtro. Sube antes lo que haya llegado.
     *
     * @return si se ha dibujado
     */
    static boolean dibujar(GuiGraphics g, int x, int y, int w, int h, Filtro f) {
        if (f == Filtro.NORMAL) return false;
        subir();
        if (rl == null || deLaTextura != f || Util.getMillis() - subida > 1_000L) return false;
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        g.blit(rl, x, y, w, h, 0, 0, texW, texH, texW, texH);
        return true;
    }

    /** Pasa lo último filtrado a la textura (en el hilo del juego; es pequeña). */
    private static void subir() {
        Lista l = lista;
        if (l == null) return;
        lista = null;
        try {
            if (textura == null || texW != l.w() || texH != l.h()) {
                soltarTextura();
                textura = new DynamicTexture(l.w(), l.h(), false);
                rl = Minecraft.getInstance().getTextureManager().register("miscelanea_previa_filtro", textura);
                texW = l.w();
                texH = l.h();
            }
            NativeImage img = textura.getPixels();
            if (img == null) return;
            int[] px = l.px();
            for (int yy = 0; yy < l.h(); yy++)
                for (int xx = 0; xx < l.w(); xx++) {
                    int c = px[yy * l.w() + xx];
                    // NativeImage va en 0xAABBGGRR
                    img.setPixelRGBA(xx, yy, 0xFF000000 | ((c & 0xFF) << 16) | (c & 0xFF00) | ((c >> 16) & 0xFF));
                }
            textura.upload();
            deLaTextura = l.filtro();
            subida = Util.getMillis();
            hechas++;
        } catch (RuntimeException e) {
            Miscelanea.LOGGER.warn("[Cámara] No se ha podido subir la previa del filtro", e);
            soltarTextura();
        }
    }

    private static void soltarTextura() {
        if (rl != null) Minecraft.getInstance().getTextureManager().release(rl);
        else if (textura != null) textura.close();
        rl = null;
        textura = null;
        deLaTextura = null;
    }

    /** Suelta lo de la tarjeta gráfica y la textura (al cerrar la cámara y al salir). En el hilo del juego. */
    static void liberar() {
        CAPTURA.liberar();
        soltarTextura();
        lista = null;
    }

    /** Si tiene algo puesto en la tarjeta gráfica (para la prueba en el juego). */
    public static boolean tieneRecursos() {
        return CAPTURA.tieneRecursos() || textura != null;
    }
}
