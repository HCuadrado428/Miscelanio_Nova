package com.miscelanea.movil;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Sección {@code [movil]} de la configuración del servidor. La define {@link com.miscelanea.ConfigServidor} llamando a
 * {@link #definir} (así los valores viven aquí y el archivo compartido solo tiene una línea).
 */
public final class MovilConfig {
    private MovilConfig() {}

    private static ForgeConfigSpec.IntValue VIDEO_FPS, VIDEO_ANCHO, VIDEO_MAX_BYTES, DISTANCIA, TIMBRE_S;
    private static ForgeConfigSpec.BooleanValue SIN_LIMITE, ENTRE_DIMENSIONES, VIDEO;

    public static void definir(ForgeConfigSpec.Builder b) {
        b.comment("Móvil: llamadas y videollamadas entre jugadores (lo que aún viene del móvil de antes).",
                "Las apps del móvil nuevo (chats, agenda, banco, reloj, linterna, ajustes, cámara, fotos, vídeos, notas de voz, Minegram,",
                "mapa y cámaras) están en las claves sueltas [movil.*] y [banco.*] de este mismo archivo (movil.<app>.activa enciende",
                "o apaga cada app). Las fotos, los vídeos y las notas de voz se guardan EN EL SERVIDOR (miscelanea_movil_nova/ en el mundo).").push("movil");
        SIN_LIMITE = b.comment("Llamadas sin límite de distancia (si es false, solo con jugadores a menos de 'distancia_llamadas' bloques).")
                .define("llamadas_sin_limite", true);
        DISTANCIA = b.comment("Distancia máxima de las llamadas cuando no son sin límite.").defineInRange("distancia_llamadas", 512, 16, 1000000);
        ENTRE_DIMENSIONES = b.comment("Permitir llamadas entre dimensiones distintas (Nether, End...) cuando no son sin límite.")
                .define("llamadas_entre_dimensiones", false);
        TIMBRE_S = b.comment("Segundos que suena una llamada antes de quedar como perdida.").defineInRange("timbre_segundos", 30, 5, 120);
        VIDEO = b.comment("Permitir videollamadas (imágenes pequeñas en JPEG reenviadas por el servidor solo a los de la llamada).")
                .define("videollamadas", true);
        VIDEO_FPS = b.comment("Imágenes por segundo del vídeo (cada uno). Con 180x320 y 10 fps son unos 100-150 KB/s por persona y sentido (con 84x148, unos 40-50).",
                        "(Claves nuevas \"_v3\": las de antes, de menos resolución, se ignoran.)")
                .defineInRange("video_fps_v3", 10, 1, 20);
        VIDEO_ANCHO = b.comment("Ancho del vídeo en píxeles (el alto es ancho*16/9, en vertical como un móvil). 180 = buena calidad; 288 = máxima; 84 = ligera.")
                .defineInRange("video_ancho_v3", 180, 36, 288);
        VIDEO_MAX_BYTES = b.comment("Tamaño máximo de cada imagen de vídeo (bytes); las más grandes se descartan (el cliente baja la calidad hasta que cabe).")
                .defineInRange("video_max_bytes_v3", 20000, 1000, 30000);

        b.pop();
    }

    private static int i(ForgeConfigSpec.IntValue v) {
        try {
            return com.miscelanea.ConfigServidor.SPEC.isLoaded() ? v.get() : v.getDefault();
        } catch (Exception e) {
            return v == null ? 0 : v.getDefault();
        }
    }

    private static boolean b(ForgeConfigSpec.BooleanValue v) {
        try {
            return com.miscelanea.ConfigServidor.SPEC.isLoaded() ? v.get() : v.getDefault();
        } catch (Exception e) {
            return v != null && v.getDefault();
        }
    }

    public static boolean sinLimite() { return b(SIN_LIMITE); }
    public static int distancia() { return i(DISTANCIA); }
    public static boolean entreDimensiones() { return b(ENTRE_DIMENSIONES); }
    public static int timbreTicks() { return i(TIMBRE_S) * 20; }
    public static boolean video() { return b(VIDEO); }
    public static int videoFps() { return i(VIDEO_FPS); }
    public static int videoAncho() { return i(VIDEO_ANCHO) & ~1; }
    public static int videoAlto() { return (videoAncho() * 16 / 9) & ~1; }
    public static int videoMaxBytes() { return i(VIDEO_MAX_BYTES); }
}
