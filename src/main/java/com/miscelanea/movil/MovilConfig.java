package com.miscelanea.movil;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Sección {@code [movil]} de la configuración del servidor. La define {@link com.miscelanea.ConfigServidor} llamando a
 * {@link #definir} (así los valores viven aquí y el archivo compartido solo tiene una línea).
 */
public final class MovilConfig {
    private MovilConfig() {}

    private static ForgeConfigSpec.IntValue MAX_FOTOS, MAX_BYTES_FOTO, VIDEO_FPS, VIDEO_ANCHO, VIDEO_MAX_BYTES, DISTANCIA, TIMBRE_S;
    private static ForgeConfigSpec.BooleanValue SIN_LIMITE, ENTRE_DIMENSIONES, VIDEO, CLIPS, FLASH_DESLUMBRA;
    private static ForgeConfigSpec.IntValue CLIP_SEGUNDOS, CLIP_MAX_BYTES;
    private static ForgeConfigSpec.BooleanValue NOTAS_VOZ, MINEGRAM, UBICACION;
    private static ForgeConfigSpec.IntValue VOZ_SEGUNDOS, VOZ_MAX_BYTES, MG_MAX_POSTS, MG_MAX_COMENT, MG_MAX_PIE, MG_MAX_COMENTARIOS, UBI_MAX_MIN;

    /** Fotos de 180x320 en JPEG: unos 12-25 KB cada una. El paquete del cliente al servidor no puede pasar de 32 KB. */
    public static final int TOPE_BYTES_FOTO = 30000;

    public static void definir(ForgeConfigSpec.Builder b) {
        b.comment("Móvil: cámara, fotos, llamadas y videollamadas entre jugadores (lo que aún viene del móvil de antes).",
                "Las fotos se guardan EN EL SERVIDOR (carpeta del mundo: miscelanea_movil/ y data/miscelanea_movil.dat).",
                "Los chats, la agenda, el banco, el reloj, la linterna y los ajustes del móvil nuevo están en las claves sueltas",
                "[movil.*] y [banco.*] de este mismo archivo (movil.<app>.activa enciende o apaga cada app).").push("movil");
        MAX_FOTOS = b.comment("Fotos guardadas por jugador en su galería (al llenarse, hay que borrar alguna para hacer más).")
                .defineInRange("max_fotos", 40, 0, 500);
        MAX_BYTES_FOTO = b.comment("Tamaño máximo de cada foto en bytes (JPEG de 180x320; tope " + TOPE_BYTES_FOTO + ").")
                .defineInRange("max_bytes_foto", 30000, 4000, TOPE_BYTES_FOTO);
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

        b.comment("Notas de voz en los chats (necesitan Simple Voice Chat en el cliente y en el servidor; se comprimen en Opus).",
                "Las notas se guardan EN EL SERVIDOR (miscelanea_movil/voz/) hasta que salen del historial del chat.").push("notas_voz");
        NOTAS_VOZ = b.comment("Permitir notas de voz.").define("activadas", true);
        VOZ_SEGUNDOS = b.comment("Duración máxima de cada nota (segundos).").defineInRange("max_segundos", 30, 3, 120);
        VOZ_MAX_BYTES = b.comment("Tamaño máximo de cada nota en bytes (30 s en Opus son unos 60-110 KB).").defineInRange("max_bytes", 160000, 8000, 900000);
        b.pop();

        b.comment("Minegram: red social del servidor (fotos con pie, me gusta, comentarios, seguir).",
                "Las publicaciones y sus fotos se guardan EN EL SERVIDOR (data/miscelanea_minegram.dat y miscelanea_movil/minegram/).").push("minegram");
        MINEGRAM = b.comment("Activar la app Minegram.").define("activada", true);
        MG_MAX_POSTS = b.comment("Publicaciones como máximo por jugador (al llegar, hay que borrar alguna).").defineInRange("max_posts_jugador", 30, 1, 1000);
        MG_MAX_PIE = b.comment("Longitud máxima del pie de foto.").defineInRange("max_pie", 150, 0, 256);
        MG_MAX_COMENT = b.comment("Longitud máxima de cada comentario.").defineInRange("max_comentario", 120, 10, 256);
        MG_MAX_COMENTARIOS = b.comment("Comentarios como máximo por publicación (los más viejos se borran).").defineInRange("max_comentarios_post", 100, 5, 1000);
        b.pop();

        b.comment("Ubicación en tiempo real: compartir tu posición con otros jugadores durante unos minutos (reales).").push("ubicacion");
        UBICACION = b.comment("Permitir compartir la ubicación.").define("activada", true);
        UBI_MAX_MIN = b.comment("Minutos máximos que se puede compartir de una vez (las opciones son 15, 30 y 60).").defineInRange("max_minutos", 60, 15, 600);
        b.pop();

        b.comment("Cámara: vídeos cortos (imágenes JPEG pequeñas y, con Simple Voice Chat, el sonido del micro) y flash de verdad.",
                "Los vídeos se guardan EN EL SERVIDOR (miscelanea_movil/fotos/ y adjuntos/, archivos .mvd) y cuentan como fotos de la galería.").push("camara");
        CLIPS = b.comment("Permitir grabar vídeos cortos.").define("videos_cortos", true);
        CLIP_SEGUNDOS = b.comment("Duración máxima de cada vídeo (segundos).").defineInRange("video_max_segundos", 10, 3, 30);
        CLIP_MAX_BYTES = b.comment("Tamaño máximo de cada vídeo en bytes (10 s suelen ser 250-400 KB).").defineInRange("video_max_bytes", 600000, 50000, 1000000);
        FLASH_DESLUMBRA = b.comment("El flash deslumbra un momento a los que estén delante mirando a la cámara (y da luz un instante).").define("flash_deslumbra", true);
        b.pop();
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

    public static int maxFotos() { return i(MAX_FOTOS); }
    public static int maxBytesFoto() { return Math.min(TOPE_BYTES_FOTO, i(MAX_BYTES_FOTO)); }
    public static boolean sinLimite() { return b(SIN_LIMITE); }
    public static int distancia() { return i(DISTANCIA); }
    public static boolean entreDimensiones() { return b(ENTRE_DIMENSIONES); }
    public static int timbreTicks() { return i(TIMBRE_S) * 20; }
    public static boolean video() { return b(VIDEO); }
    public static int videoFps() { return i(VIDEO_FPS); }
    public static int videoAncho() { return i(VIDEO_ANCHO) & ~1; }
    public static int videoAlto() { return (videoAncho() * 16 / 9) & ~1; }
    public static int videoMaxBytes() { return i(VIDEO_MAX_BYTES); }
    public static boolean notasVoz() { return b(NOTAS_VOZ); }
    public static int vozSegundos() { return i(VOZ_SEGUNDOS); }
    public static int vozMaxBytes() { return i(VOZ_MAX_BYTES); }
    public static boolean minegram() { return b(MINEGRAM); }
    public static int mgMaxPosts() { return i(MG_MAX_POSTS); }
    public static int mgMaxPie() { return i(MG_MAX_PIE); }
    public static int mgMaxComentario() { return i(MG_MAX_COMENT); }
    public static int mgMaxComentarios() { return i(MG_MAX_COMENTARIOS); }
    public static boolean ubicacion() { return b(UBICACION); }
    public static int ubiMaxMinutos() { return i(UBI_MAX_MIN); }
    public static boolean clips() { return b(CLIPS); }
    public static int clipSegundos() { return i(CLIP_SEGUNDOS); }
    public static int clipMaxBytes() { return i(CLIP_MAX_BYTES); }
    public static boolean flashDeslumbra() { return b(FLASH_DESLUMBRA); }
}
