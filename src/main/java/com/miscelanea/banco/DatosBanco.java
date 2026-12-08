package com.miscelanea.banco;

import com.miscelanea.Miscelanea;
import com.miscelanea.base.DatosGuardados;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Lo que el banco guarda en el servidor (traído de Nova 3): el saldo y el historial de cada jugador. Va en
 * {@code data/miscelanea_banco_nova.dat}, aparte de todo lo demás: si un día otro archivo del mod se estropea, los
 * saldos no se enteran. El banco de antes ({@code miscelanea_banco.dat}) no se toca: la primera vez se trae su saldo
 * ({@link ImportarBanco}) y quedan dos marcas: {@code importado} aquí y {@code miscelanea_banco.dat.importado} al lado del
 * archivo viejo.
 *
 * <p>La base ({@link DatosGuardados}) pone la versión, conserva lo que no se entiende (en el archivo, en cada cuenta y
 * en cada movimiento) y, si el archivo no se puede leer al arrancar, lo da por {@link #roto()}: {@link Banco} y
 * {@link Cajero} no mueven nada mientras tanto, en vez de seguir con todos los saldos a cero.
 *
 * <p><b>Al disco en cuanto cambia.</b> El juego guarda el inventario de un jugador cuando sale, pero estos archivos
 * solo en el autoguardado o al parar: si el servidor se cae entre medias, quien retiró dinero y salió tendría el dinero
 * y el saldo. Por eso el banco se escribe al acabar cada tic en que haya cambiado ({@link #volcar}), en el mismo hilo
 * y antes que el resto, y a la vez se guarda a quien ha movido efectivo en el cajero.
 *
 * <p>Esta clase solo guarda: las reglas (quién puede mover qué) están en {@link Banco} y {@link Cajero}.
 */
public class DatosBanco extends DatosGuardados {

    public static final int VERSION = 1;
    public static final String ARCHIVO = "miscelanea_banco_nova";
    private static final String[] CONOCIDAS = {"saldo", "dia", "enviado_hoy", "siguiente", "sin_ver", "movimientos"};

    /** Para las pruebas: da el banco de ese servidor por roto aunque se leyera bien. */
    private static MinecraftServer rotoAMano;

    /** La cuenta de un jugador. */
    public static final class Cuenta {
        /** Nunca negativo ni mayor que {@link Banco#SALDO_MAXIMO}. */
        public long saldo;
        /** El último día (de verdad) en que envió un Bizum, y cuánto lleva enviado ese día. */
        public long dia, enviadoHoy;
        /** El número que llevará su próximo movimiento. */
        public long siguiente = 1;
        /** Cuántos Bizum (u objetos) ha recibido desde la última vez que miró el banco. */
        public int sinVer;
        /** Del más viejo al más nuevo. */
        public final Deque<Movimiento> movimientos = new ArrayDeque<>();
        private final List<Tag> ilegibles = new ArrayList<>();
        private CompoundTag otros;
    }

    private final Map<UUID, Cuenta> cuentas = new HashMap<>();
    /** La marca de que ya se ha traído el saldo del banco de antes (null: aún no). */
    CompoundTag importado;
    /** Si en este arranque ya se ha mirado el banco de antes (no se guarda: se vuelve a mirar al arrancar otra vez). */
    private boolean importacionMirada;

    /** Dónde está el archivo de ese servidor. */
    public static Path archivo(MinecraftServer servidor) {
        return DatosGuardados.archivo(servidor, ARCHIVO);
    }

    /**
     * El banco de ese servidor. La primera vez que se abre en cada arranque (y nunca más en ese arranque, salga como
     * salga) se mira el banco de antes: {@link #importarSiToca}.
     */
    public static DatosBanco de(MinecraftServer servidor) {
        DatosBanco d = DatosGuardados.abrir(servidor, ARCHIVO, DatosBanco::new);
        if (!d.importacionMirada) importarSiToca(d, ImportarBanco.archivoViejo(servidor));
        return d;
    }

    /**
     * Si estos datos aún no tienen la marca, trae el saldo del banco de antes de ese archivo. Se intenta <b>una sola vez</b>
     * por cada vez que se abren los datos (un arranque): si el archivo viejo está roto se avisa una vez y no se vuelve a
     * mirar hasta el siguiente arranque. Si se ha traído algo, el banco nuevo va al disco en ese momento y, solo
     * después, queda la marca aparte junto al archivo viejo ({@link ImportarBanco#dejarMarca}).
     *
     * @return cómo ha ido, o null si ya se había mirado en este arranque
     */
    public static ImportarBanco.Como importarSiToca(DatosBanco d, Path viejo) {
        if (d.importacionMirada) return null;
        d.importacionMirada = true;
        if (d.roto()) return ImportarBanco.Como.YA_HECHA;
        if (d.importado != null) {
            // la marca de al lado faltaba (el banco nuevo no se pudo escribir a tiempo la otra vez): se deja ahora
            if (Files.isRegularFile(viejo) && !Files.exists(ImportarBanco.marca(viejo))) ImportarBanco.dejarMarca(viejo, d.importado);
            return ImportarBanco.Como.YA_HECHA;
        }
        ImportarBanco.Como como = ImportarBanco.importar(viejo, d);
        if (como == ImportarBanco.Como.HECHA) {
            // primero el banco nuevo en el disco y luego la marca: un cuelgue entre medias no puede dejar la marca sin el saldo
            if (d.volcarYa()) ImportarBanco.dejarMarca(viejo, d.importado);
            else Miscelanea.LOGGER.warn("[Banco] El banco nuevo aún no se ha podido escribir: la marca junto a {} se deja en el próximo arranque", viejo);
        }
        return como;
    }

    /** Lee un trozo como si viniera del archivo (lo hace {@link #de}; las pruebas, a mano). */
    public static DatosBanco desde(CompoundTag tag) {
        DatosBanco d = new DatosBanco();
        d.cargarDe(tag);
        return d;
    }

    /**
     * Solo para las pruebas (sin la marca de pruebas no hace nada): deja el banco de ese servidor con esa marca de
     * importación (null: sin marca) y como si en este arranque aún no se hubiera mirado el banco de antes.
     *
     * @return si se ha hecho
     */
    public static boolean paraPruebasOlvidarImportacion(MinecraftServer servidor, CompoundTag marca) {
        if (!com.miscelanea.ConfigServidor.enPruebas()) return false;
        DatosBanco d = DatosGuardados.abrir(servidor, ARCHIVO, DatosBanco::new);
        d.importado = marca == null ? null : marca.copy();
        d.importacionMirada = false;
        return true;
    }

    /** Si el archivo del banco de ese servidor no se pudo leer al arrancar. */
    public static boolean roto(MinecraftServer servidor) {
        return rotoAMano == servidor || de(servidor).roto();
    }

    /** Da el archivo por roto (o por bueno). Solo para las pruebas. */
    public static void marcarRoto(MinecraftServer servidor, boolean siRoto) {
        rotoAMano = siRoto ? servidor : null;
    }

    /** Escribe el archivo en disco ahora mismo, en este hilo, si ha cambiado algo desde la última vez. @return si se ha escrito */
    public static boolean volcar(MinecraftServer servidor) {
        DatosBanco d = de(servidor);
        if (!d.isDirty()) return false;
        return d.volcarYa();
    }

    /** No hay que escribir por tandas: el banco va al disco en cuanto cambia (lo hace {@link Banco} al acabar el tic). */
    @Override
    protected long cadaMs() {
        return 0;
    }

    /** La marca de la importación del banco de antes, o null si no se ha hecho. */
    public CompoundTag importado() {
        return importado;
    }

    /** Una copia de ese trozo sin las claves que sí se entienden, o null si no sobra nada. */
    static CompoundTag sobrante(CompoundTag t, String... conocidas) {
        CompoundTag resto = t.copy();
        for (String clave : conocidas) resto.remove(clave);
        return resto.isEmpty() ? null : resto;
    }

    /** La cuenta de ese jugador. Si no tenía, se le abre vacía. */
    public Cuenta cuenta(UUID jugador) {
        return cuentas.computeIfAbsent(jugador, u -> new Cuenta());
    }

    /** La cuenta de ese jugador, o null si nunca ha tenido. */
    public Cuenta siTiene(UUID jugador) {
        return cuentas.get(jugador);
    }

    /** Quiénes tienen cuenta. */
    public Set<UUID> titulares() {
        return Collections.unmodifiableSet(cuentas.keySet());
    }

    /**
     * Apunta un movimiento en una cuenta con el saldo que tiene ahora (hay que haberlo cambiado antes). Si el
     * historial pasa de {@code tope}, se borran los más viejos.
     */
    public Movimiento anotar(Cuenta c, String tipo, UUID otro, String nombre, long cantidad, String concepto, int tope) {
        Movimiento m = new Movimiento(c.siguiente++, System.currentTimeMillis(), tipo, otro, nombre == null ? "" : nombre, cantidad, c.saldo,
                concepto == null ? "" : concepto, null);
        c.movimientos.addLast(m);
        while (c.movimientos.size() > Math.max(1, tope)) c.movimientos.removeFirst();
        cambiado();
        return m;
    }

    /** Hasta {@code cuantos} movimientos de esa cuenta anteriores al número {@code antesDe}, del más nuevo al más viejo. */
    public static List<Movimiento> pagina(Cuenta c, long antesDe, int cuantos) {
        List<Movimiento> l = new ArrayList<>();
        Iterator<Movimiento> it = c.movimientos.descendingIterator();
        while (it.hasNext() && l.size() < cuantos) {
            Movimiento m = it.next();
            if (m.n() < antesDe) l.add(m);
        }
        return l;
    }

    // ------------------------------------------------------------------ archivo

    @Override
    protected int version() {
        return VERSION;
    }

    @Override
    protected void leer(CompoundTag tag) {
        CompoundTag cs = tag.getCompound("cuentas");
        for (String clave : cs.getAllKeys()) {
            UUID id;
            try {
                id = UUID.fromString(clave);
            } catch (IllegalArgumentException e) {
                // no es una cuenta: se queda en lo que venía en el archivo y vuelve a él tal cual
                continue;
            }
            CompoundTag t = cs.getCompound(clave);
            Cuenta c = new Cuenta();
            c.saldo = t.getLong("saldo");
            if (c.saldo < 0 || c.saldo > Banco.SALDO_MAXIMO) {
                Miscelanea.LOGGER.warn("[Banco] La cuenta {} tenía guardado un saldo imposible ({}): se ajusta", clave, c.saldo);
                c.saldo = Math.max(0, Math.min(Banco.SALDO_MAXIMO, c.saldo));
            }
            c.dia = t.getLong("dia");
            c.enviadoHoy = Math.max(0, t.getLong("enviado_hoy"));
            c.sinVer = Math.max(0, t.getInt("sin_ver"));
            long mayor = 0;
            if (t.contains("movimientos", Tag.TAG_LIST)) {
                for (Tag x : (ListTag) t.get("movimientos")) {
                    Movimiento m = x instanceof CompoundTag ct ? Movimiento.cargar(ct) : null;
                    if (m == null) {
                        c.ilegibles.add(x.copy());
                        continue;
                    }
                    c.movimientos.addLast(m);
                    mayor = Math.max(mayor, m.n());
                }
            }
            c.siguiente = Math.max(Math.max(1, t.getLong("siguiente")), mayor + 1);
            c.otros = sobrante(t, CONOCIDAS);
            cuentas.put(id, c);
        }
        importado = tag.contains("importado", Tag.TAG_COMPOUND) ? tag.getCompound("importado").copy() : null;
    }

    @Override
    protected void escribir(CompoundTag tag) {
        CompoundTag cs = tag.getCompound("cuentas");
        cuentas.forEach((id, c) -> {
            CompoundTag t = c.otros == null ? new CompoundTag() : c.otros.copy();
            t.putLong("saldo", c.saldo);
            t.putLong("dia", c.dia);
            t.putLong("enviado_hoy", c.enviadoHoy);
            t.putLong("siguiente", c.siguiente);
            t.putInt("sin_ver", c.sinVer);
            ListTag ms = new ListTag();
            for (Movimiento m : c.movimientos) ms.add(m.guardar());
            for (Tag raro : c.ilegibles) if (raro instanceof CompoundTag) ms.add(raro.copy());
            t.put("movimientos", ms);
            cs.put(id.toString(), t);
        });
        tag.put("cuentas", cs);
        if (importado != null) tag.put("importado", importado.copy());
    }
}
