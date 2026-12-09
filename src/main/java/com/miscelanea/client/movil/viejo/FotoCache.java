package com.miscelanea.client.movil.viejo;

import com.miscelanea.movil.viejo.MovilRed;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Set;

/** Las texturas del vídeo de los demás de una videollamada del móvil de antes (las fotos ya son de {@code client.movil.fotos}). */
public final class FotoCache {
    private FotoCache() {}

    public static final class Tex {
        final DynamicTexture t;
        public final ResourceLocation rl;
        public final int w, h;

        public Tex(NativeImage img, String nombre) {
            t = new DynamicTexture(img);
            rl = Minecraft.getInstance().getTextureManager().register("miscelanea_movil_" + nombre, t);
            w = img.getWidth();
            h = img.getHeight();
        }

        public void soltar() {
            Minecraft.getInstance().getTextureManager().release(rl);
        }
    }

    // ------------------------------------------------------------------ vídeo de los demás de la llamada
    private static final Map<UUID, Tex> VIDEOS = new java.util.HashMap<>();
    private static final Map<UUID, Long> ULT_VIDEO = new java.util.HashMap<>();

    public static void video(UUID de, byte[] datos) {
        if (datos.length == 0) {
            quitarVideo(de);
            return;
        }
        NativeImage img = MovilCaptura.decodificar(datos);
        if (img == null) return;
        ULT_VIDEO.put(de, net.minecraft.Util.getMillis());
        Tex v = VIDEOS.get(de);
        if (v != null && v.w == img.getWidth() && v.h == img.getHeight() && v.t.getPixels() != null) {
            NativeImage dst = v.t.getPixels();
            dst.copyFrom(img);
            img.close();
            v.t.upload();
        } else {
            quitarVideo(de);
            Tex nuevo = new Tex(img, "video_" + Integer.toHexString(de.hashCode()));
            nuevo.t.setFilter(true, false);   // suavizado al ampliarlo (si no, se ve a cuadros)
            VIDEOS.put(de, nuevo);
        }
    }

    /** El vídeo de esa persona (null si no tiene la cámara puesta o lleva rato sin llegar). */
    public static Tex video(UUID de) {
        Tex t = VIDEOS.get(de);
        if (t == null) return null;
        if (net.minecraft.Util.getMillis() - ULT_VIDEO.getOrDefault(de, 0L) > 4000) {
            quitarVideo(de);
            return null;
        }
        return t;
    }

    public static void quitarVideo(UUID de) {
        Tex t = VIDEOS.remove(de);
        if (t != null) t.soltar();
        ULT_VIDEO.remove(de);
    }

    public static void quitarVideos() {
        for (Tex t : VIDEOS.values()) t.soltar();
        VIDEOS.clear();
        ULT_VIDEO.clear();
    }

    public static void limpiar() {
        quitarVideos();
    }

    /** Dibuja t llenando el rectángulo (recorta lo que sobre para no deformar). */
    public static void cubrir(GuiGraphics g, Tex t, int x, int y, int w, int h) {
        float ar = (float) w / h, src = (float) t.w / t.h;
        float uw = t.w, vh = t.h, u = 0, v = 0;
        if (ar > src) {
            vh = t.w / ar;
            v = (t.h - vh) / 2;
        } else {
            uw = t.h * ar;
            u = (t.w - uw) / 2;
        }
        g.blit(t.rl, x, y, w, h, u, v, (int) uw, (int) vh, t.w, t.h);
    }
}
