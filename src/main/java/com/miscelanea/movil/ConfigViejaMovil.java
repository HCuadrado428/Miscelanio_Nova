package com.miscelanea.movil;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.toml.TomlParser;
import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.banco.Banco;
import com.miscelanea.banco.Cajero;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.linterna.Linterna;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/**
 * La configuración del móvil de antes ({@code [movil]}, {@code [movil.banco]}, {@code [movil.linterna]},
 * {@code [movil.minegram]}, {@code [movil.notas_voz]}, {@code [movil.ubicacion]} y {@code [movil.camara]} de 1.3.2, y las
 * de las llamadas de {@code [movil]}) pasa una sola vez a las claves nuevas. Forge quita del archivo las claves que ya no
 * existen en cuanto lo lee, así que se hace en dos tiempos:
 * <ol>
 *   <li><b>Antes de que Forge lo lea</b> ({@link #antesDeCargar}, desde un mixin al empezar el hilo del servidor): si el
 *       archivo tiene alguna clave vieja, se copia tal cual a {@code miscelanea-server.toml.movil-viejo}.</li>
 *   <li><b>Con la configuración ya cargada</b> ({@link ServerAboutToStartEvent}): se leen las claves viejas de la copia
 *       con NightConfig y lo que el admin había cambiado (lo que no está como venía de fábrica) se pone en su clave nueva
 *       con {@link ConfigServidor#poner}. Lo que ya no existe en el móvil nuevo no se trae, y se dice. Todo queda en el
 *       registro y en la marca {@code miscelanea-server.toml.movil-viejo.traido}, que hace que no se vuelva a hacer.</li>
 * </ol>
 * La copia no se borra nunca: es la configuración vieja entera, por si hay que volver.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class ConfigViejaMovil {

    private ConfigViejaMovil() {}

    /**
     * Una clave de antes: dónde estaba, su valor de fábrica en 1.3.2 y la clave nueva donde va (null: ya no existe, no
     * se trae). Las que van a un número se recortan a lo que admite la nueva.
     */
    public record Paso(String vieja, Object deFabrica, String nueva, String porQueNo, int min, int max, java.util.function.Function<Object, Object> cambio) {
        Paso(String vieja, Object deFabrica, String nueva, String porQueNo) {
            this(vieja, deFabrica, nueva, porQueNo, Integer.MIN_VALUE, Integer.MAX_VALUE, null);
        }

        Paso(String vieja, Object deFabrica, String nueva, String porQueNo, int min, int max) {
            this(vieja, deFabrica, nueva, porQueNo, min, max, null);
        }

        /** Una que cambia de forma: {@code cambio} pasa el valor viejo al nuevo (null si no se puede). */
        static Paso cambiando(String vieja, Object deFabrica, String nueva, java.util.function.Function<Object, Object> cambio) {
            return new Paso(vieja, deFabrica, nueva, null, Integer.MIN_VALUE, Integer.MAX_VALUE, cambio);
        }
    }

    public static final List<Paso> PASOS = List.of(
            new Paso("movil.historial_mensajes", 300, Chats.HISTORIAL, null, 10, 5000),
            new Paso("movil.max_chats", 60, null, "los chats entre dos ya no tienen tope; los grupos sí (movil.chats.grupos_por_jugador)"),
            new Paso("movil.minegram.activada", true, Apps.claveActiva("minegram"), null),
            new Paso("movil.banco.activado", true, Apps.claveActiva("banco"), null),
            new Paso("movil.banco.enviar_objetos", true, Banco.OBJETOS, null),
            new Paso("movil.banco.precio_ficha", 9, Cajero.PRECIO_FICHA, null, 0, 100000),
            new Paso("movil.banco.max_transferencia", 100000, Banco.MAX_BIZUM, null, 1, 1000000000),
            new Paso("movil.banco.max_concepto", 40, null, "el concepto mide siempre 40 como mucho"),
            new Paso("movil.banco.movil_max_operacion", 81, null, "desde el móvil ya no se ingresa ni se retira: solo en el cajero"),
            new Paso("movil.banco.movil_max_dia", 729, null, "desde el móvil ya no se ingresa ni se retira: solo en el cajero"),
            new Paso("movil.banco.cajero_distancia", 6, null, "el cajero se usa siempre a 5 bloques como mucho"),
            new Paso("movil.linterna.alcance", 10, Linterna.ALCANCE, null, 2, 32),
            new Paso("movil.linterna.luz_real", true, null, "la linterna nueva siempre da luz de verdad (con su propio bloque, que se quita solo)"),
            new Paso("movil.linterna.nivel", 12, null, "la linterna nueva tiene su propia luz (15 en el haz)"),
            // las de la cámara, las fotos, los vídeos, las notas de voz, Minegram y la ubicación (nova-movil-2)
            new Paso("movil.max_fotos", 40, com.miscelanea.movil.fotos.Fotos.POR_JUGADOR, null, 1, 2000),
            new Paso("movil.max_bytes_foto", 30000, null, "las fotos nuevas son más grandes: su tope está en KB (movil.fotos.max_kb)"),
            // sin vídeos cortos: nadie puede guardar vídeos
            Paso.cambiando("movil.camara.videos_cortos", true, com.miscelanea.movil.fotos.Videos.POR_JUGADOR,
                    v -> v instanceof Boolean b && !b ? (Object) 0 : null),
            new Paso("movil.camara.video_max_segundos", 10, com.miscelanea.movil.fotos.Videos.MAX_SEGUNDOS, null, 3, 30),
            new Paso("movil.camara.video_max_bytes", 600000, null, "el tope de los vídeos está en KB (movil.videos.max_kb)"),
            new Paso("movil.camara.flash_deslumbra", true, com.miscelanea.movil.fotos.Flash.DESLUMBRA, null),
            new Paso("movil.notas_voz.activadas", true, com.miscelanea.movil.voz.NotasVoz.ACTIVAS, null),
            new Paso("movil.notas_voz.max_segundos", 30, com.miscelanea.movil.voz.NotasVoz.SEGUNDOS, null, 3, 120),
            // de bytes a KB (redondeando hacia arriba), dentro de lo que admite la nueva
            Paso.cambiando("movil.notas_voz.max_bytes", 160000, com.miscelanea.movil.voz.NotasVoz.MAX_KB,
                    v -> v instanceof Number n ? (Object) (int) Math.max(8, Math.min(900, (n.longValue() + 1023) / 1024)) : null),
            new Paso("movil.minegram.max_posts_jugador", 30, null, "Minegram ya no tiene tope de publicaciones: cada una es una foto de la galería, que sí lo tiene"),
            new Paso("movil.minegram.max_pie", 150, null, "el pie de foto mide siempre como mucho lo mismo"),
            new Paso("movil.minegram.max_comentario", 120, null, "cada comentario mide siempre como mucho lo mismo"),
            new Paso("movil.minegram.max_comentarios_post", 100, com.miscelanea.movil.minegram.Minegram.COMENTARIOS_POR_PUBLICACION, null, 10, 5000),
            new Paso("movil.ubicacion.activada", true, com.miscelanea.movil.mapa.Mapa.COMPARTIR, null),
            new Paso("movil.ubicacion.max_minutos", 60, null, "la ubicación se comparte 15, 30 o 60 minutos"),
            // las de las llamadas (nova-movil-3)
            new Paso("movil.timbre_segundos", 30, com.miscelanea.movil.llamadas.Llamadas.SEGUNDOS_TONO, null, 5, 120),
            new Paso("movil.videollamadas", true, com.miscelanea.movil.llamadas.Llamadas.VIDEO, null),
            new Paso("movil.llamadas_sin_limite", true, com.miscelanea.movil.llamadas.Llamadas.SIN_LIMITE, null),
            new Paso("movil.distancia_llamadas", 512, com.miscelanea.movil.llamadas.Llamadas.DISTANCIA, null, 16, 1000000),
            new Paso("movil.llamadas_entre_dimensiones", false, com.miscelanea.movil.llamadas.Llamadas.ENTRE_DIMENSIONES, null),
            new Paso("movil.video_fps_v3", 10, null, "el vídeo de la cámara de atrás ajusta solo sus imágenes por segundo a movil.llamadas.kbps_video y kbps_total"),
            new Paso("movil.video_ancho_v3", 180, null, "el vídeo de la cámara de atrás ajusta solo su tamaño a movil.llamadas.kbps_video y kbps_total"),
            new Paso("movil.video_max_bytes_v3", 20000, null, "cada imagen de la cámara de atrás ocupa como mucho 24 KB; el tope está en movil.llamadas.kbps_video y kbps_total"));

    /** Por dónde se cuenta lo que se ha traído. Solo se cambia en las pruebas. */
    public static Consumer<String> registro = linea -> Miscelanea.LOGGER.warn(linea);

    /** El archivo de configuración del servidor de ese mundo. */
    public static Path archivo(MinecraftServer servidor) {
        return servidor.getWorldPath(new LevelResource("serverconfig")).resolve(Miscelanea.MOD_ID + "-server.toml");
    }

    public static Path copia(Path toml) {
        return toml.resolveSibling(toml.getFileName() + ".movil-viejo");
    }

    public static Path marca(Path toml) {
        return toml.resolveSibling(toml.getFileName() + ".movil-viejo.traido");
    }

    /** Desde el mixin: antes de que Forge lea el archivo. Nunca tira el arranque. */
    public static void antesDeCargar(MinecraftServer servidor) {
        try {
            if (copiarSiHaceFalta(archivo(servidor))) registro.accept("[Móvil] La configuración tiene opciones del móvil de antes: copiada a "
                    + copia(archivo(servidor)).getFileName() + " para traer sus valores");
        } catch (Exception e) {
            Miscelanea.LOGGER.warn("[Móvil] No se ha podido mirar la configuración de antes del móvil: sus valores no se traen", e);
        }
    }

    @SubscribeEvent
    public static void configCargada(ServerAboutToStartEvent e) {
        try {
            traer(archivo(e.getServer()), ConfigServidor::poner);
        } catch (Exception ex) {
            Miscelanea.LOGGER.warn("[Móvil] No se han podido traer los valores de la configuración de antes del móvil", ex);
        }
    }

    /**
     * Si el archivo tiene alguna clave vieja y aún no se ha traído, lo copia tal cual al lado.
     *
     * @return si se ha hecho la copia
     */
    public static boolean copiarSiHaceFalta(Path toml) throws Exception {
        if (!Files.isRegularFile(toml) || Files.exists(copia(toml)) || Files.exists(marca(toml))) return false;
        if (leer(toml).isEmpty()) return false;
        Files.copy(toml, copia(toml), StandardCopyOption.COPY_ATTRIBUTES);
        return true;
    }

    /** Las claves viejas que hay en ese archivo, con su valor. */
    public static Map<String, Object> leer(Path toml) throws Exception {
        Config c;
        try (Reader r = Files.newBufferedReader(toml, StandardCharsets.UTF_8)) {
            c = new TomlParser().parse(r);
        }
        Map<String, Object> hay = new LinkedHashMap<>();
        for (Paso p : PASOS) {
            Object v = c.get(p.vieja());
            if (v != null) hay.put(p.vieja(), v);
        }
        return hay;
    }

    /**
     * Trae los valores de la copia (si la hay y aún no se ha hecho): lo que el admin había cambiado va a su clave nueva
     * con {@code poner}; lo que ya no existe se dice. Deja la marca y lo cuenta en el registro.
     *
     * @return las líneas que se han apuntado (vacío si no había nada que hacer)
     */
    public static List<String> traer(Path toml, BiPredicate<String, Object> poner) throws Exception {
        Path copia = copia(toml);
        if (!Files.isRegularFile(copia) || Files.exists(marca(toml))) return List.of();
        Map<String, Object> hay = leer(copia);
        List<String> lineas = new ArrayList<>();
        for (Paso p : PASOS) {
            Object v = hay.get(p.vieja());
            if (v == null || igual(v, p.deFabrica())) continue;
            if (p.nueva() == null) {
                lineas.add("[Móvil] Configuración de antes: " + p.vieja() + " = " + v + " NO se trae: " + p.porQueNo());
                continue;
            }
            Object nuevo = convertir(v, p);
            if (nuevo != null && poner.test(p.nueva(), nuevo))
                lineas.add("[Móvil] Configuración de antes: " + p.vieja() + " = " + v + " pasa a " + p.nueva() + " = " + nuevo);
            else
                lineas.add("[Móvil] Configuración de antes: " + p.vieja() + " = " + v + " NO se trae: " + p.nueva() + " no admite ese valor");
        }
        if (lineas.isEmpty()) lineas.add("[Móvil] Configuración de antes: todo estaba como venía de fábrica, no hay nada que traer");
        for (String l : lineas) registro.accept(l);
        Files.writeString(marca(toml), "Ya se han traído los valores de " + copia.getFileName() + ":\n" + String.join("\n", lineas) + "\n",
                StandardCharsets.UTF_8);
        return lineas;
    }

    private static boolean igual(Object v, Object deFabrica) {
        if (v instanceof Number n && deFabrica instanceof Number f) return n.longValue() == f.longValue();
        return v.equals(deFabrica);
    }

    /** El valor como lo quiere la clave nueva (Integer recortado a sus límites, o Boolean), o null si no es del tipo que toca. */
    private static Object convertir(Object v, Paso p) {
        if (p.cambio() != null) return p.cambio().apply(v);
        if (p.deFabrica() instanceof Boolean) return v instanceof Boolean b ? b : null;
        if (v instanceof Number n) return (int) Math.max(p.min(), Math.min(p.max(), n.longValue()));
        return null;
    }
}
