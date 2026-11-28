package com.miscelanea.rave;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * Estado y movimiento de las luces de la rave (bola de discoteca, foco móvil y estroboscopio). Todo va en el blockstate
 * (encendida, modo y color), así que no hace falta sincronizar nada: cada cliente calcula el movimiento con la hora del mundo
 * y la posición, y todos ven lo mismo.
 */
public final class LucesRave {
    private LucesRave() {}

    public static final BooleanProperty ENCENDIDA = BooleanProperty.create("encendida");
    /** Si tenía señal de redstone (para encender solo al subir y apagar al bajar). */
    public static final BooleanProperty CON_SENAL = net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;
    /** Velocidad o patrón (0 a 3); agachado + clic lo cambia. */
    public static final IntegerProperty MODO = IntegerProperty.create("modo", 0, 3);
    public static final BooleanProperty COLGADO = BooleanProperty.create("colgado");

    /** Desfase propio de cada luz (para que dos focos no se muevan igual). */
    public static float semilla(BlockPos p) {
        return (float) ((p.asLong() * 2654435761L) & 0xFFFF) / 0xFFFF * Mth.TWO_PI;
    }

    /*
     * El tiempo (ticks del mundo con su fracción) va en double. Antes iba en float, que solo tiene 24 bits: en un mundo con
     * unos días de juego la hora ya no cabe con decimales y, a partir de 16 millones de ticks, ni siquiera de uno en uno, así
     * que las luces se movían a saltos (y cada vez peor cuanto más viejo el mundo).
     */

    /** Giro de la bola de discoteca (radianes) en el instante t (ticks con fracción). */
    public static float giroBola(double t, int modo) {
        return (float) ((t * (0.015 + 0.02 * modo)) % (Math.PI * 2));
    }

    /** Giro horizontal del foco (radianes). Modos: 0 barrido lento, 1 barrido rápido, 2 círculos, 3 locura. */
    public static float panFoco(double t, int modo, float s) {
        return (float) switch (modo) {
            case 0 -> Math.sin(t * 0.03 + s) * 1.2;
            case 1 -> Math.sin(t * 0.09 + s) * 1.3;
            case 2 -> (t * 0.07 + s) % (Math.PI * 2);
            default -> Math.sin(t * 0.21 + s) * 1.6 + Math.sin(t * 0.05) * 0.6;
        };
    }

    /** Inclinación del foco (radianes, 0 = hacia arriba). */
    public static float tiltFoco(double t, int modo, float s) {
        return (float) switch (modo) {
            case 0 -> 0.55 + Math.sin(t * 0.021 + s * 1.7) * 0.25;
            case 1 -> 0.6 + Math.sin(t * 0.13 + s * 1.3) * 0.35;
            case 2 -> 0.7;
            default -> 0.5 + Math.sin(t * 0.33 + s) * 0.45;
        };
    }

    /**
     * Hacia dónde se ha orientado el foco al colocarlo (16 posiciones, como un cartel): el barrido se centra hacia donde miraba
     * quien lo puso. 0 es como eran antes de poder orientarse (en el suelo, hacia el sur; colgado, hacia el norte).
     */
    public static final IntegerProperty GIRO = net.minecraft.world.level.block.state.properties.BlockStateProperties.ROTATION_16;

    /** Ángulo (radianes, alrededor del eje vertical) de esa orientación. */
    public static float anguloGiro(int giro) {
        return giro * Mth.TWO_PI / 16F;
    }

    /** La orientación con la que el foco apunta hacia donde mira quien lo coloca ({@code yaw} en grados, como el del jugador). */
    public static int giroHacia(float yaw, boolean colgado) {
        // hacia dónde mira el jugador, en el suelo: (-sen yaw, cos yaw). Sin girar, el foco se inclina hacia +Z en el suelo y
        // hacia -Z colgado (va boca abajo), y girarlo un ángulo a lo lleva a (sen a, cos a) o a (sen a, -cos a)
        double x = -Math.sin(Math.toRadians(yaw)), z = Math.cos(Math.toRadians(yaw));
        double a = Math.atan2(x, colgado ? -z : z);
        return Math.floorMod(Math.round((float) (a / (Math.PI * 2) * 16)), 16);
    }

    /** Cada cuántos ticks destella el estroboscopio según el modo. */
    public static int periodoEstrobo(int modo) {
        return switch (modo) {
            case 0 -> 12;
            case 1 -> 7;
            case 2 -> 4;
            default -> 2;
        };
    }

    public static boolean destello(long tiempo, int modo, BlockPos p) {
        int per = periodoEstrobo(modo);
        return Math.floorMod(tiempo + (p.asLong() & 7), per) == 0;
    }
}
