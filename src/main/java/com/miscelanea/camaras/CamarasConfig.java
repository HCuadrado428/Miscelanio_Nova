package com.miscelanea.camaras;

import com.miscelanea.ConfigServidor;
import net.minecraftforge.common.ForgeConfigSpec;

/** Sección {@code [camaras]} de la configuración del servidor (la define {@link ConfigServidor}). */
public final class CamarasConfig {
    private CamarasConfig() {}

    private static ForgeConfigSpec.BooleanValue ACTIVADO;
    private static ForgeConfigSpec.IntValue RADIO, MAX_POR_JUGADOR;

    public static void definir(ForgeConfigSpec.Builder b) {
        b.comment("Cámaras de vigilancia y televisiones. Mientras alguien mira una cámara, el servidor mantiene cargada su zona y se la manda a quien la mira, que la dibuja en su ordenador (como los marcos de SecurityCraft).").push("camaras");
        ACTIVADO = b.comment("Si es false, las cámaras no dan imagen y las teles solo enseñan 'sin señal'.")
                .define("activadas", true);
        RADIO = b.comment("Hasta cuántos chunks alrededor de la cámara se ve (y se mantiene cargado mientras alguien la mira). Con 3 son 7x7 chunks por cámara mirada.")
                .defineInRange("radio_chunks", 3, 1, 8);
        MAX_POR_JUGADOR = b.comment("Cámaras distintas que puede estar viendo a la vez un mismo jugador (cada una es un dibujado extra en su ordenador y una zona cargada en el servidor).")
                .defineInRange("max_por_jugador", 4, 1, 12);
        b.pop();
    }

    private static <T> T leer(ForgeConfigSpec.ConfigValue<T> v) {
        try {
            return ConfigServidor.SPEC.isLoaded() ? v.get() : v.getDefault();
        } catch (Exception e) {
            return v.getDefault();
        }
    }

    public static boolean activado() { return leer(ACTIVADO); }
    public static int radio() { return leer(RADIO); }
    public static int maxPorJugador() { return leer(MAX_POR_JUGADOR); }
}
