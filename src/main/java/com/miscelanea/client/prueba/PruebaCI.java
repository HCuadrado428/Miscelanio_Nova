package com.miscelanea.client.prueba;

import com.miscelanea.Miscelanea;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Prueba automática dentro del juego para las ramas {@code nova-*} (CI «Nova», {@code .github/workflows/nova.yml}).
 * NUNCA se activa jugando: solo con {@code -Dmiscelanea.prueba.nova=true}. Es otra que la vieja del móvil
 * ({@code client.movil.PruebaCI}, con {@code -Dmiscelanea.prueba=true}), que sigue igual para main.
 *
 * <p>La partida la crea MC-Runtime-Test (el juego de verdad, sin monitor). Ya dentro del mundo, esto recorre la lista de
 * pasos de {@link Pasos}, saca una captura después de cada uno a {@code screenshots/} y apunta en
 * {@code prueba_nova.txt} cuál ha fallado (la última línea es {@code TODO BIEN} o cuántos fallaron). La CI deja
 * capturas, registro y jar en la rama {@code prueba-<rama>}. Mientras dura, mantiene la edad del jugador por debajo de
 * 100 tics para que MC-Runtime-Test no cierre el juego antes de tiempo.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class PruebaCI {

    private PruebaCI() {}

    public static final boolean ACTIVA = Boolean.getBoolean("miscelanea.prueba.nova");

    private record Paso(String nombre, int espera, Runnable accion, boolean captura) {}

    private static final List<Paso> PASOS = new ArrayList<>();
    private static final List<String> RESUMEN = new ArrayList<>();
    private static int paso = -1, espera, ticsEnMundo, fallos;
    /** Fotogramas dibujados: con gráficos por software puede haber muy pocos por tic. */
    private static int fotogramas, fotogramasPaso;
    private static boolean terminada;

    /** Un paso con captura: se hace la acción, se esperan esos tics y se guarda {@code <nombre>.png}. */
    public static void paso(String nombre, int espera, Runnable accion) {
        PASOS.add(new Paso(nombre, espera, accion, true));
    }

    /** Un paso sin captura (preparar algo, esperar). */
    public static void sin(String nombre, int espera, Runnable accion) {
        PASOS.add(new Paso(nombre, espera, accion, false));
    }

    /** Hace algo en el servidor (el del propio juego) con el jugador de la prueba. Los fallos cuentan. */
    public static void enServidor(Consumer<ServerPlayer> que) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer srv = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        srv.execute(() -> {
            ServerPlayer sp = srv.getPlayerList().getPlayer(id);
            if (sp == null) return;
            try {
                que.accept(sp);
            } catch (Throwable t) {
                Miscelanea.LOGGER.error("[PruebaCI] fallo en el servidor", t);
                synchronized (RESUMEN) {
                    fallos++;
                    RESUMEN.add("FALLO (servidor): " + t);
                }
            }
        });
    }

    /** Si no se cumple, el paso falla con ese mensaje. */
    public static void comprobar(String que, boolean bien) {
        if (!bien) throw new IllegalStateException(que);
    }

    @SubscribeEvent
    public static void fotograma(TickEvent.RenderTickEvent e) {
        if (ACTIVA && e.phase == TickEvent.Phase.END) fotogramas++;
    }

    @SubscribeEvent
    public static void tic(TickEvent.ClientTickEvent e) {
        if (!ACTIVA || e.phase != TickEvent.Phase.END || terminada) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        // sin avisos del tutorial ni de recetas tapando las capturas
        mc.getToasts().clear();
        mc.getTutorial().setStep(TutorialSteps.NONE);
        // que MC-Runtime-Test no dé la prueba por acabada mientras sigue esto
        if (mc.player.tickCount > 60) mc.player.tickCount = 60;
        if (++ticsEnMundo < 40) return;
        if (paso < 0) {
            paso = 0;
            RESUMEN.add("Prueba en el juego (Miscelánea, ramas nova)");
            Miscelanea.LOGGER.info("[PruebaCI] prueba en el juego activada");
            try {
                Pasos.definir();
            } catch (Throwable t) {
                fallos++;
                RESUMEN.add("FALLO al definir los pasos: " + t);
                Miscelanea.LOGGER.error("[PruebaCI] no se han podido definir los pasos", t);
            }
        }
        if (espera > 0) {
            espera--;
            return;
        }
        // cada paso necesita al menos 4 fotogramas dibujados antes de su captura
        if (fotogramas - fotogramasPaso < 4) return;
        if (paso > 0) {
            Paso antes = PASOS.get(paso - 1);
            if (antes.captura()) capturar(antes.nombre());
        }
        if (paso >= PASOS.size()) {
            terminar(mc);
            return;
        }
        Paso p = PASOS.get(paso++);
        try {
            p.accion().run();
            synchronized (RESUMEN) {
                RESUMEN.add("OK    " + p.nombre());
            }
        } catch (Throwable t) {
            synchronized (RESUMEN) {
                fallos++;
                RESUMEN.add("FALLO " + p.nombre() + ": " + t);
            }
            Miscelanea.LOGGER.error("[PruebaCI] falló el paso {}", p.nombre(), t);
        }
        espera = p.espera();
        fotogramasPaso = fotogramas;
    }

    private static void capturar(String nombre) {
        Minecraft mc = Minecraft.getInstance();
        try {
            Screenshot.grab(mc.gameDirectory, nombre + ".png", mc.getMainRenderTarget(), c -> {});
        } catch (Throwable t) {
            synchronized (RESUMEN) {
                fallos++;
                RESUMEN.add("FALLO captura " + nombre + ": " + t);
            }
        }
    }

    private static void terminar(Minecraft mc) {
        terminada = true;
        List<String> lineas;
        synchronized (RESUMEN) {
            RESUMEN.add(fallos == 0 ? "TODO BIEN" : fallos + " PASOS FALLARON");
            lineas = new ArrayList<>(RESUMEN);
        }
        try {
            Files.write(new File(mc.gameDirectory, "prueba_nova.txt").toPath(), lineas);
        } catch (Exception ex) {
            Miscelanea.LOGGER.error("[PruebaCI] no se pudo escribir el resumen", ex);
        }
        Miscelanea.LOGGER.info("[PruebaCI] terminada: {}", String.join(" | ", lineas));
        // a partir de aquí MC-Runtime-Test cierra el juego
        mc.player.tickCount = 200;
    }
}
