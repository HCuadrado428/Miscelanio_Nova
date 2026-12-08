package com.miscelanea.base;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Datos que un sistema guarda con el mundo ({@code <mundo>/data/<nombre>.dat}), con lo que Nova 3 aprendió:
 * <ul>
 *   <li><b>Número de versión.</b> Cada archivo lleva {@code version}. Si viene de una versión más nueva del mod se usa
 *       lo que se entiende y se avisa; al guardar se deja el número más alto.</li>
 *   <li><b>Nunca se tira lo que no se entiende.</b> Lo que venía en el archivo se guarda entero; al volver a escribirlo
 *       se parte de eso y cada sistema pisa (o quita) solo lo suyo en {@link #escribir}.</li>
 *   <li><b>Se comprueba antes de abrirlo</b> ({@link ArchivoSeguro}): si está roto queda una copia y los datos se dan
 *       por {@link #roto()}: no se vuelve a escribir encima en todo el arranque (el sistema debería negarse a cambiar
 *       nada mientras, en vez de seguir con todo a cero).</li>
 *   <li><b>Al disco por tandas.</b> Cuando cambia, como mucho cada {@link #cadaMs()} se copia en el hilo del servidor y
 *       se escribe fuera de él, a un temporal que luego ocupa su sitio de una vez. Además se guarda con el mundo y al
 *       parar. Cada copia lleva un número y nunca se escribe una más vieja encima de una más nueva.</li>
 * </ul>
 *
 * <p>Para usarlo: una clase que herede de esta con un constructor sin argumentos, {@link #version()}, {@link #leer} y
 * {@link #escribir}; se abre con {@code DatosGuardados.abrir(servidor, "miscelanea_x", DatosX::new)} y, tras cambiar
 * algo, {@link #cambiado()}. Los eventos ({@link Base}) se encargan de escribir y de cerrar al parar el servidor.
 */
public abstract class DatosGuardados extends SavedData {

    /** Donde se escriben los archivos (un solo hilo: las escrituras van en orden y nunca en el del servidor). */
    private static final ExecutorService DISCO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Miscelánea: datos guardados");
        t.setDaemon(true);
        return t;
    });

    /** El servidor cuyos datos están abiertos, y esos datos por nombre. */
    private static MinecraftServer servidorAbierto;
    private static final Map<String, DatosGuardados> ABIERTOS = new LinkedHashMap<>();

    /** Lo que venía en el archivo, entero, para devolver al guardar lo que no entendemos. */
    private CompoundTag original = new CompoundTag();
    private Path archivo;
    private boolean roto;
    private final Object cerrojo = new Object();
    private long versionHecha, versionEscrita, ultimoVolcado, ultimoFallo;

    /** La versión del formato que escribe este código. */
    protected abstract int version();

    /** Lee lo que entiende de lo que había en el archivo (o de un trozo vacío si no había archivo). */
    protected abstract void leer(CompoundTag tag);

    /**
     * Escribe lo suyo. En {@code tag} ya está todo lo que venía en el archivo y la versión: pisa lo que entiendas y
     * quita lo que ya no deba estar; lo demás se queda tal cual.
     */
    protected abstract void escribir(CompoundTag tag);

    /** Cada cuántos milisegundos, como mucho, se escribe mientras cambia (0 = al acabar cada tic en que cambie). */
    protected long cadaMs() {
        return ConfigServidor.entero(Base.SEGUNDOS_ENTRE_ESCRITURAS) * 1000L;
    }

    /**
     * Abre (o devuelve, si ya están abiertos) los datos de ese nombre en ese servidor. La primera vez en cada arranque
     * se comprueba el archivo antes de dejar que el juego lo lea.
     */
    @SuppressWarnings("unchecked")
    public static <T extends DatosGuardados> T abrir(MinecraftServer servidor, String nombre, Supplier<T> nuevo) {
        synchronized (ABIERTOS) {
            if (servidorAbierto != servidor) {
                ABIERTOS.clear();
                servidorAbierto = servidor;
            }
            DatosGuardados ya = ABIERTOS.get(nombre);
            if (ya != null) return (T) ya;
            Path archivo = archivo(servidor, nombre);
            boolean roto = ArchivoSeguro.comprobar(archivo) == ArchivoSeguro.Estado.ROTO;
            if (roto)
                Miscelanea.LOGGER.error("[Datos] {} no se puede leer: queda una copia al lado y NO se va a escribir encima hasta que se"
                        + " reinicie el servidor. Para recuperarlo, para el servidor y copia {}.bien encima de {}.", archivo, archivo.getFileName(),
                        archivo.getFileName());
            T d = servidor.overworld().getDataStorage().computeIfAbsent(tag -> {
                T x = nuevo.get();
                ((DatosGuardados) x).cargarDe(tag);
                return x;
            }, () -> {
                T x = nuevo.get();
                ((DatosGuardados) x).cargarDe(new CompoundTag());
                return x;
            }, nombre);
            // por la clase base: los campos privados no se ven a través de T
            DatosGuardados base = d;
            base.archivo = archivo;
            base.roto = roto;
            ABIERTOS.put(nombre, base);
            return d;
        }
    }

    /** Dónde va el archivo de esos datos. */
    public static Path archivo(MinecraftServer servidor, String nombre) {
        return servidor.getWorldPath(LevelResource.ROOT).resolve("data").resolve(nombre + ".dat");
    }

    /** Si el archivo no se pudo leer al abrirlo: no se escribe encima en todo el arranque. */
    public boolean roto() {
        return roto;
    }

    /** Hay que llamarlo después de cambiar cualquier cosa, para que se escriba. */
    public void cambiado() {
        setDirty();
    }

    /** Lee lo que venía en el archivo (lo hace {@link #abrir}; las pruebas, a mano). */
    protected final void cargarDe(CompoundTag tag) {
        original = tag.copy();
        int v = tag.getInt("version");
        if (v > version())
            Miscelanea.LOGGER.warn("[Datos] {} es de una versión más nueva del mod ({} > {}): se usa lo que se entiende y el resto se conserva",
                    getClass().getSimpleName(), v, version());
        leer(tag.copy());
    }

    @Override
    public final CompoundTag save(CompoundTag tag) {
        for (String clave : original.getAllKeys()) tag.put(clave, original.get(clave).copy());
        tag.putInt("version", Math.max(version(), original.getInt("version")));
        escribir(tag);
        return tag;
    }

    // ------------------------------------------------------------------ al disco, por tandas

    /** Una copia de lo que hay que escribir, igual que la que hace el juego. Se hace en el hilo del servidor. */
    private CompoundTag copia() {
        CompoundTag raiz = new CompoundTag();
        raiz.put("data", save(new CompoundTag()));
        NbtUtils.addCurrentDataVersion(raiz);
        return raiz;
    }

    /** Escribe esa copia (si no hay ya escrita una más nueva). Desde cualquier hilo. */
    private boolean escribirCopia(CompoundTag raiz, long version, Path destino) {
        synchronized (cerrojo) {
            if (version <= versionEscrita) return true;
            if (roto) {
                avisar("[Datos] No se escribe {}: estaba roto al arrancar", destino, null);
                return true;
            }
            Path temporal = destino.resolveSibling(destino.getFileName() + ".tmp");
            try {
                Files.createDirectories(destino.getParent());
                NbtIo.writeCompressed(raiz, temporal.toFile());
                ArchivoSeguro.mover(temporal, destino);
                versionEscrita = version;
                return true;
            } catch (IOException | RuntimeException e) {
                avisar("[Datos] No se ha podido escribir {} (se sigue intentando)", destino, e);
                return false;
            }
        }
    }

    /** Como mucho un aviso por minuto y archivo, para no llenar el registro. */
    private void avisar(String mensaje, Path destino, Exception e) {
        long ahora = System.currentTimeMillis();
        if (ahora - ultimoFallo < 60_000L) return;
        ultimoFallo = ahora;
        if (e == null) Miscelanea.LOGGER.error(mensaje, destino);
        else Miscelanea.LOGGER.error(mensaje, destino, e);
    }

    /**
     * Si ha cambiado y hace al menos {@link #cadaMs()} de la última vez, lo copia aquí y lo escribe en {@code disco}.
     * Lo llama {@link Base} al acabar cada tic con el hilo propio; las pruebas le pasan {@code Runnable::run}.
     */
    public void volcarSiToca(Executor disco) {
        if (archivo == null || !isDirty()) return;
        long ahora = Util.getMillis();
        if (ultimoVolcado != 0 && ahora - ultimoVolcado < cadaMs()) return;
        ultimoVolcado = ahora;
        CompoundTag raiz = copia();
        long version = ++versionHecha;
        Path destino = archivo;
        MinecraftServer servidor = servidorAbierto;
        setDirty(false);
        disco.execute(() -> {
            if (!escribirCopia(raiz, version, destino)) {
                if (servidor != null) servidor.execute(() -> setDirty(true));
                else setDirty(true);
            }
        });
    }

    /** Lo escribe ahora mismo y en este hilo, si ha cambiado (al parar; en las pruebas). @return si queda escrito */
    public boolean volcarYa() {
        if (archivo == null || !isDirty()) return true;
        CompoundTag raiz = copia();
        long version = ++versionHecha;
        setDirty(false);
        boolean bien = escribirCopia(raiz, version, archivo);
        if (!bien) setDirty(true);
        return bien;
    }

    /** El guardado normal del mundo (autoguardado, /save-all, al parar): por el mismo camino, con su número. */
    @Override
    public void save(File destino) {
        if (!isDirty()) return;
        CompoundTag raiz = copia();
        long version = ++versionHecha;
        setDirty(false);
        if (!escribirCopia(raiz, version, destino.toPath())) setDirty(true);
    }

    // ------------------------------------------------------------------ todos a la vez (lo llama Base)

    private static List<DatosGuardados> abiertos() {
        synchronized (ABIERTOS) {
            return new ArrayList<>(ABIERTOS.values());
        }
    }

    static void volcarTodos(MinecraftServer servidor) {
        if (servidor != servidorAbierto) return;
        for (DatosGuardados d : abiertos()) d.volcarSiToca(DISCO);
    }

    static void volcarTodosYa(MinecraftServer servidor) {
        if (servidor != servidorAbierto) return;
        for (DatosGuardados d : abiertos()) d.volcarYa();
    }

    /** Al parar el servidor: el siguiente (otro mundo de un jugador) comprueba y abre los suyos. */
    static void cerrar() {
        synchronized (ABIERTOS) {
            ABIERTOS.clear();
            servidorAbierto = null;
        }
    }
}
