package com.miscelanea.client.base;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * Lo que la cámara de las videollamadas del móvil de antes ({@code MovilCaptura}) dejaba a otros sistemas, sacado de
 * ella al borrarla: saber si hay shaders (la ecolocalización), leer una textura de la tarjeta gráfica (las cámaras de
 * vigilancia) y descomprimir un JPEG o PNG (la pantalla de vídeos de la rave).
 */
public final class ImagenesGl {

    private ImagenesGl() {}

    // ------------------------------------------------------------------ shaders
    private static long ultMiraShaders;
    private static boolean shaders;
    private static java.lang.reflect.Method irisEnUso;
    private static Object irisApi;
    private static boolean sinIris;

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

    public static NativeImage descargar(RenderTarget t) {
        NativeImage img = new NativeImage(t.width, t.height, false);
        RenderSystem.bindTexture(t.getColorTextureId());
        img.downloadTexture(0, true);
        return img;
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

}
