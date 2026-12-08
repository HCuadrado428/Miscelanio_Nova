package com.miscelanea.movil.voz;

import com.miscelanea.movil.MovilConfig;
import com.miscelanea.movil.MovilItem;
import com.miscelanea.movil.MovilRegistro;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Puente con Simple Voice Chat sin tocar su API (para que el mod cargue sin él). Lo rellena el plugin
 * {@link MovilVozPlugin}, que el voicechat descubre solo si está instalado.
 * <p>
 * {@link #SOCIOS}: jugador → con quiénes está en una llamada activa. El plugin, en el hilo de red del
 * voicechat, reenvía el micro de cada uno a los demás como sonido "estático" (se oye igual a cualquier distancia o
 * dimensión) y quita la copia de proximidad para que no se oiga doble si están cerca.
 */
public final class MovilVoz {
    private MovilVoz() {}

    static volatile boolean disponible;

    // ------------------------------------------------------------------ notas de voz (cliente)
    /** Codificador Opus (48 kHz, mono, tramas de 960 muestras). */
    public interface Codificador {
        byte[] codificar(short[] pcm);

        void cerrar();
    }

    public interface Decodificador {
        short[] decodificar(byte[] opus);

        void cerrar();
    }

    /** Los pone el plugin del voicechat al iniciarse (en el cliente y en el servidor). */
    public static volatile java.util.function.Supplier<Codificador> nuevoCodificador;
    public static volatile java.util.function.Supplier<Decodificador> nuevoDecodificador;
    /** Como {@link #nuevoCodificador} pero ajustado para música en vez de para voz (lo usa la mesa de DJ); puede faltar. */
    public static volatile java.util.function.Supplier<Codificador> nuevoCodificadorMusica;
    /**
     * Mientras se graba una nota de voz, el plugin le pasa aquí cada trama del micro del jugador local (desde el hilo del
     * micro del voicechat: el receptor tiene que ser seguro entre hilos).
     */
    public static volatile java.util.function.Consumer<short[]> microCliente;

    // ------------------------------------------------------------------ el micro de este cliente (lo pone el plugin)
    /**
     * Cómo deja Simple Voice Chat grabar el micro ahora: {@link #MICRO_NADA} (desactivado, silenciado con activación por
     * voz o pulsar para hablar sin conexión de voz: no se graba nada), {@link #MICRO_SVC} (conectado: solo lo que él
     * transmite, que ya respeta pulsar para hablar y el silencio) o {@link #MICRO_PROPIO} (sin conexión de voz, con
     * activación por voz y sin silenciar: se puede abrir su micro). Lo pone el plugin al conectarse; null si no se sabe.
     */
    public static final int MICRO_NADA = 0, MICRO_SVC = 1, MICRO_PROPIO = 2;
    public static volatile java.util.function.IntSupplier estadoMicro;
    /** El micro que tiene elegido en Simple Voice Chat ("" = el de siempre del sistema). */
    public static volatile java.util.function.Supplier<String> dispositivoMicro;

    public static boolean codecDisponible() {
        return nuevoCodificador != null && nuevoDecodificador != null;
    }
    static volatile Predicate<UUID> conectado = u -> false;
    /** Jugador → los que le oyen por el móvil (los demás de su llamada actual). */
    public static final Map<UUID, java.util.Set<UUID>> SOCIOS = new ConcurrentHashMap<>();
    /** En llamada con el micro silenciado (no se le reenvía a nadie). */
    public static final java.util.Set<UUID> MUTE = ConcurrentHashMap.newKeySet();


    /** El voicechat está funcionando en este servidor. */
    public static boolean disponible() {
        return disponible;
    }

    /** Ese jugador tiene el voicechat instalado y conectado. */
    public static boolean conectado(UUID u) {
        try {
            return disponible && conectado.test(u);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void activar(Predicate<UUID> conectadoFn) {
        conectado = conectadoFn;
        disponible = true;
    }

    public static void desactivar() {
        disponible = false;
        conectado = u -> false;
    }
}
