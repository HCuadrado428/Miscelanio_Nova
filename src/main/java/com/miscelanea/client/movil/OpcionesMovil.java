package com.miscelanea.client.movil;

import com.miscelanea.Miscelanea;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Las opciones del móvil que son de este ordenador y no del servidor (no viajan: cada uno decide en el suyo). Van en
 * {@code config/miscelanea-movil-cliente.properties}.
 *
 * <ul>
 *   <li>{@code video_con_sonido} (sí de fábrica): si los vídeos de la cámara graban también tu micro. Aunque esté
 *       encendida, el micro solo se oye si Simple Voice Chat lo deja (ver {@code MicroCliente}).</li>
 * </ul>
 */
public final class OpcionesMovil {

    private OpcionesMovil() {}

    private static final String VIDEO_CON_SONIDO = "video_con_sonido";
    private static Properties leidas;

    private static Path archivo() {
        return FMLPaths.CONFIGDIR.get().resolve("miscelanea-movil-cliente.properties");
    }

    private static Properties opciones() {
        if (leidas != null) return leidas;
        leidas = new Properties();
        Path p = archivo();
        if (Files.isRegularFile(p)) {
            try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                leidas.load(r);
            } catch (Exception e) {
                Miscelanea.LOGGER.warn("[Móvil] No se han podido leer las opciones del móvil de este ordenador ({}): se usan las de fábrica", e.toString());
            }
        }
        return leidas;
    }

    private static void guardar() {
        try (Writer w = Files.newBufferedWriter(archivo(), StandardCharsets.UTF_8)) {
            opciones().store(w, "Opciones del móvil de Miscelánea en este ordenador");
        } catch (Exception e) {
            Miscelanea.LOGGER.warn("[Móvil] No se han podido guardar las opciones del móvil de este ordenador", e);
        }
    }

    /** Si los vídeos graban también el micro. */
    public static boolean videoConSonido() {
        return !"false".equalsIgnoreCase(opciones().getProperty(VIDEO_CON_SONIDO, "true"));
    }

    public static void ponerVideoConSonido(boolean si) {
        opciones().setProperty(VIDEO_CON_SONIDO, Boolean.toString(si));
        guardar();
    }
}
