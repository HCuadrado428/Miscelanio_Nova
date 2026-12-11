package com.miscelanea.client.rave;

import com.miscelanea.Miscelanea;
import com.miscelanea.client.movil.fotos.FotosCliente;
import com.miscelanea.client.movil.viejo.MovilCaptura;
import com.miscelanea.client.movil.voz.AudioCliente;
import com.miscelanea.movil.fotos.Imagenes;
import com.miscelanea.movil.fotos.VideoArchivo;
import com.miscelanea.rave.PantallaVideoBlockEntity;
import com.miscelanea.rave.RaveRed;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Los vídeos de las pantallas de vídeo en este cliente: son vídeos de la galería del móvil ({@code movil.fotos}). Se piden
 * al servidor con la posición de la pantalla la primera vez ({@link RaveRed.PedirVideo}; llegan a la caché de vídeos del
 * móvil, {@link FotosCliente#video}) y se reproducen en bucle a la vez para todos: la imagen que toca sale de la hora del
 * mundo desde que se puso. El sonido del vídeo sale de la pantalla (más flojo cuanto más lejos, hasta
 * {@link AudioCliente#ALCANCE_SITIO} bloques), cada vez que vuelve a empezar, sin cortar lo que estés oyendo en el móvil.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class VideosPantalla {
    private VideosPantalla() {}

    /** Un vídeo ya leído: su índice, sus bytes y su sonido (descomprimido, o null). */
    private static final class Video {
        final VideoArchivo.Indice ix;
        final byte[] datos;
        short[] pcm;

        Video(VideoArchivo.Indice ix, byte[] datos) {
            this.ix = ix;
            this.datos = datos;
        }
    }

    private static final Map<String, Video> VIDEOS = new HashMap<>();
    /** Qué pantalla (origen) enseña cada vídeo, para pedirlo con su posición, y cuándo se pidió. */
    private static final int MAX_DONDE = 64;
    private static final Map<String, BlockPos> DONDE = new java.util.LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BlockPos> e) {
            // como mucho las de unas cuantas pantallas (las que no se usan hace más se olvidan)
            return size() > MAX_DONDE;
        }
    };
    private static boolean enganchado;

    /** La imagen que enseña cada pantalla (por posición del origen). */
    static final class Imagen {
        DynamicTexture tex;
        ResourceLocation rl;
        int mostrada = -1, w, h;
        String de;
        long vuelta = -1;
        /** Cuándo se dibujó por última vez (para soltar la textura de las pantallas que ya no se ven). */
        long usada;
    }

    /** Cuándo se usó por última vez cada vídeo (para no guardarlos todos hasta desconectarse). */
    private static final Map<String, Long> USO = new HashMap<>();

    private static final Map<BlockPos, Imagen> IMAGENES = new HashMap<>();

    /** Cuando la caché del móvil quiere un vídeo que enseña una pantalla, se pide con la posición de la pantalla. */
    private static void enganchar() {
        if (enganchado) return;
        enganchado = true;
        FotosCliente.pedirAparte = FotosCliente.pedirAparte.or((id, tipo) -> {
            BlockPos p = DONDE.get(id);
            if (p == null || !tipo.equals(com.miscelanea.movil.fotos.Videos.CLAVE)) return false;
            RaveRed.CANAL.sendToServer(new RaveRed.PedirVideo(p));
            return true;
        });
    }

    /** ¿Tiene ya el vídeo esa pantalla? (para las pruebas) */
    public static boolean cargado(PantallaVideoBlockEntity be) {
        return be.conVideo() && VIDEOS.containsKey(be.video());
    }

    private static Video video(String id, BlockPos p) {
        Video v = VIDEOS.get(id);
        if (v != null) return v;
        // primero se apunta dónde está: así la caché del móvil lo pide por la pantalla y no por la galería
        enganchar();
        DONDE.put(id, p.immutable());
        byte[] datos = FotosCliente.video(id);
        if (datos == null) return null;
        try {
            // en el cliente se admite cualquier cosa con forma de vídeo (lo ha validado el servidor)
            VideoArchivo.Indice ix = VideoArchivo.leer(datos, new VideoArchivo.Limites(4096, Integer.MAX_VALUE, Integer.MAX_VALUE, 1000, Integer.MAX_VALUE, 1,
                    Integer.MAX_VALUE));
            v = new Video(ix, datos);
        } catch (Imagenes.NoVale e) {
            return null;
        }
        VIDEOS.put(id, v);
        Video hecho = v;
        byte[] sonido = v.ix.sonido(datos);
        if (sonido != null) Util.backgroundExecutor().execute(() -> {
            short[] pcm = AudioCliente.descomprimir(sonido);
            Minecraft.getInstance().execute(() -> hecho.pcm = pcm);
        });
        return v;
    }

    /** Textura con la imagen que toca ahora en esa pantalla (origen), o null si no hay vídeo. Devuelve también su tamaño. */
    static Imagen imagen(PantallaVideoBlockEntity be, float pt) {
        BlockPos p = be.getBlockPos();
        if (!be.conVideo()) {
            soltar(p);
            return null;
        }
        String k = be.video();
        Video c = video(k, p);
        if (c == null) return null;
        USO.put(k, Util.getMillis());
        Imagen im = IMAGENES.computeIfAbsent(p.immutable(), q -> new Imagen());
        im.usada = Util.getMillis();
        if (!k.equals(im.de)) {
            im.de = k;
            im.mostrada = -1;
            im.vuelta = -1;
        }
        long ms = (long) ((be.getLevel().getGameTime() - be.inicio() + pt) * 50);
        int dur = Math.max(1, c.ix.duracion);
        long vuelta = ms / dur;
        int i = c.ix.en(ms % dur);
        // el sonido, cada vez que empieza la vuelta, si estás cerca
        if (vuelta != im.vuelta) {
            im.vuelta = vuelta;
            var pl = Minecraft.getInstance().player;
            double cerca = AudioCliente.ALCANCE_SITIO + 4;
            if (c.pcm != null && pl != null && pl.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) < cerca * cerca)
                AudioCliente.sonarEn(p.immutable(), c.pcm, (int) (ms % dur), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
        }
        if (i != im.mostrada || im.tex == null) {
            NativeImage img = MovilCaptura.decodificar(c.ix.fotograma(c.datos, i));
            if (img != null) {
                if (im.tex != null && im.tex.getPixels() != null && im.tex.getPixels().getWidth() == img.getWidth() && im.tex.getPixels().getHeight() == img.getHeight()) {
                    im.tex.getPixels().copyFrom(img);
                    img.close();
                } else {
                    if (im.rl != null) Minecraft.getInstance().getTextureManager().release(im.rl);
                    im.tex = new DynamicTexture(img);
                    // con sitio para los mipmaps (DynamicTexture reserva solo uno y glGenerateMipmap no hacía nada)
                    int niveles = Math.max(0, Math.min(4, 31 - Integer.numberOfLeadingZeros(Math.min(img.getWidth(), img.getHeight()))));
                    com.mojang.blaze3d.platform.TextureUtil.prepareImage(im.tex.getId(), niveles, img.getWidth(), img.getHeight());
                    im.tex.setFilter(true, true);
                    im.rl = Minecraft.getInstance().getTextureManager().register("miscelanea_pantalla_video", im.tex);
                }
                im.tex.upload();
                org.lwjgl.opengl.GL30.glGenerateMipmap(org.lwjgl.opengl.GL11.GL_TEXTURE_2D);
                im.w = c.ix.ancho;
                im.h = c.ix.alto;
                im.mostrada = i;
            }
        }
        return im.rl == null ? null : im;
    }

    private static void soltar(BlockPos p) {
        Imagen im = IMAGENES.remove(p);
        if (im != null && im.rl != null) Minecraft.getInstance().getTextureManager().release(im.rl);
        AudioCliente.pararEn(p);
    }

    /** Suelta las texturas de las pantallas que llevan un rato sin dibujarse (rotas, lejos, en otro chunk) y los vídeos sin usar. */
    @SubscribeEvent
    public static void tic(net.minecraftforge.event.TickEvent.ClientTickEvent e) {
        if (e.phase != net.minecraftforge.event.TickEvent.Phase.END || Minecraft.getInstance().level == null
                || Minecraft.getInstance().level.getGameTime() % 100 != 0) return;
        long ahora = Util.getMillis();
        IMAGENES.entrySet().removeIf(en -> {
            if (ahora - en.getValue().usada < 15_000) return false;
            if (en.getValue().rl != null) Minecraft.getInstance().getTextureManager().release(en.getValue().rl);
            AudioCliente.pararEn(en.getKey());
            return true;
        });
        USO.entrySet().removeIf(en -> {
            if (ahora - en.getValue() < 120_000) return false;
            VIDEOS.remove(en.getKey());
            DONDE.remove(en.getKey());
            return true;
        });
    }

    @SubscribeEvent
    public static void salir(ClientPlayerNetworkEvent.LoggingOut e) {
        for (Imagen im : IMAGENES.values()) if (im.rl != null) Minecraft.getInstance().getTextureManager().release(im.rl);
        IMAGENES.clear();
        AudioCliente.pararSitios();
        VIDEOS.clear();
        USO.clear();
        DONDE.clear();
    }
}
