package com.miscelanea.admin.moderar;

import com.miscelanea.base.DatosGuardados;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Lo que guarda la moderación: los castigos de cada jugador (congelado, silenciado, sin móvil) y el registro de todo lo
 * que han hecho los admins desde las secciones Moderar y Móvil. Va en {@code data/miscelanea_moderacion.dat}, dentro del
 * mundo.
 *
 * <p>Lleva número de versión. Lo que venga de una versión más nueva, o que esta no entienda (en el archivo, en un
 * castigo o en una línea del registro), se conserva tal cual al volver a guardar. Se comprueba al abrirlo y va al disco
 * por tandas, fuera del hilo del servidor: todo eso lo hace {@link DatosGuardados}.
 *
 * <p>Esta clase solo guarda: quién puede hacer qué está en {@link Moderacion}.
 */
public class DatosModeracion extends DatosGuardados {

    public static final int VERSION = 1;
    public static final String ARCHIVO = "miscelanea_moderacion";
    private static final String[] CONOCIDAS_CASTIGO = {"nombre", "congelado", "silencio", "sin_movil", "congelado_op", "silencio_op", "sin_movil_op"};
    private static final String[] CONOCIDAS_ENTRADA = {"n", "cuando", "autor", "autor_nombre", "tipo", "objetivo", "objetivo_nombre", "detalle"};

    /** Los castigos de un jugador. Un castigo que ha caducado sigue aquí hasta que se limpia: preguntar con {@link Moderacion}. */
    public static final class Castigo {
        public final UUID id;
        /** Cómo se llamaba la última vez que se le castigó (para el registro). */
        public String nombre = "";
        public boolean congelado;
        /** Hasta cuándo está silenciado (hora de verdad, ms; 0: no lo está; {@link Long#MAX_VALUE}: hasta que se quite). */
        public long silencioHasta;
        /** Hasta cuándo no puede usar el móvil (igual que el silencio). */
        public long sinMovilHasta;
        /**
         * Si cada castigo lo puso un op: entonces solo otro op lo puede quitar (un moderador de rango, no). Lo que puso un
         * moderador de rango lo puede quitar otro.
         */
        public boolean congeladoPorOp, silencioPorOp, sinMovilPorOp;
        private CompoundTag otros;

        Castigo(UUID id) {
            this.id = id;
        }

        /** Si ya no queda nada que guardar de él a esa hora. */
        boolean vacio(long ahora) {
            return !congelado && silencioHasta <= ahora && sinMovilHasta <= ahora && otros == null;
        }
    }

    /**
     * Una línea del registro de moderación.
     *
     * @param n       su número (crece siempre: sirve para pedir páginas)
     * @param cuando  la hora de verdad (ms)
     * @param autor   quién lo hizo (null: el servidor)
     * @param tipo    qué hizo ({@code congelar}, {@code leer_chat}...): un texto, para conservar tal cual los de versiones más nuevas
     * @param objetivo a quién (null si no es de nadie en concreto)
     * @param detalle lo demás (el motivo, el chat que se leyó, cuánto se ajustó...)
     */
    public record Entrada(long n, long cuando, UUID autor, String autorNombre, String tipo, UUID objetivo, String objetivoNombre,
                          String detalle, CompoundTag otros) {

        CompoundTag guardar() {
            CompoundTag t = otros == null ? new CompoundTag() : otros.copy();
            t.putLong("n", n);
            t.putLong("cuando", cuando);
            if (autor != null) t.putUUID("autor", autor);
            t.putString("autor_nombre", autorNombre);
            t.putString("tipo", tipo);
            if (objetivo != null) t.putUUID("objetivo", objetivo);
            t.putString("objetivo_nombre", objetivoNombre);
            t.putString("detalle", detalle);
            return t;
        }

        static Entrada cargar(CompoundTag t) {
            if (!t.contains("n", Tag.TAG_LONG) || !t.contains("tipo", Tag.TAG_STRING)) return null;
            return new Entrada(t.getLong("n"), t.getLong("cuando"), t.hasUUID("autor") ? t.getUUID("autor") : null, t.getString("autor_nombre"),
                    t.getString("tipo"), t.hasUUID("objetivo") ? t.getUUID("objetivo") : null, t.getString("objetivo_nombre"),
                    t.getString("detalle"), sobrante(t, CONOCIDAS_ENTRADA));
        }
    }

    private final Map<UUID, Castigo> castigos = new HashMap<>();
    /** El registro, de la más vieja a la más nueva. Sin las lecturas, que van aparte. */
    private final Deque<Entrada> registro = new ArrayDeque<>();
    /**
     * Las lecturas de algo privado ({@link Moderacion#LECTURAS}), de la más vieja a la más nueva, en su propia cola y con
     * su propio tope: por muchas acciones que se hagan, nunca echan a una lectura.
     */
    private final Deque<Entrada> lecturas = new ArrayDeque<>();
    /**
     * Las llamadas entre jugadores ({@link Moderacion#LLAMADA}), de la más vieja a la más nueva, en su propia cola y con
     * su propio tope: ni echan a nada ni las echa nada. No salen en las páginas ({@link #pagina}): solo se guardan.
     */
    private final Deque<Entrada> llamadas = new ArrayDeque<>();
    private final List<Tag> entradasIlegibles = new ArrayList<>();
    private long siguiente = 1;

    public static DatosModeracion de(MinecraftServer servidor) {
        return DatosGuardados.abrir(servidor, ARCHIVO, DatosModeracion::new);
    }

    /** Lee un trozo como si viniera del archivo, sin abrir nada (para las pruebas). */
    public static DatosModeracion cargar(CompoundTag tag) {
        DatosModeracion d = new DatosModeracion();
        d.cargarDe(tag);
        return d;
    }

    @Override
    protected int version() {
        return VERSION;
    }

    static CompoundTag sobrante(CompoundTag t, String... conocidas) {
        CompoundTag resto = t.copy();
        for (String clave : conocidas) resto.remove(clave);
        return resto.isEmpty() ? null : resto;
    }

    // ------------------------------------------------------------------ castigos

    /** Los castigos de ese jugador, o null si no tiene ninguno apuntado. */
    public Castigo castigo(UUID id) {
        return castigos.get(id);
    }

    /** Los castigos de ese jugador, creándolos vacíos si no tenía. */
    public Castigo castigoDe(UUID id) {
        return castigos.computeIfAbsent(id, Castigo::new);
    }

    public Collection<Castigo> castigos() {
        return castigos.values();
    }

    /** Quita los castigos que ya no tienen nada (caducados). @return cuántos */
    public int limpiar(long ahora) {
        int antes = castigos.size();
        castigos.values().removeIf(c -> c.vacio(ahora));
        if (castigos.size() != antes) setDirty();
        return antes - castigos.size();
    }

    // ------------------------------------------------------------------ registro

    /** Apunta una línea nueva, con el mismo tope para las acciones y para las lecturas. */
    public Entrada apuntar(long cuando, UUID autor, String autorNombre, String tipo, UUID objetivo, String objetivoNombre, String detalle, int tope) {
        return apuntar(cuando, autor, autorNombre, tipo, objetivo, objetivoNombre, detalle, tope, tope);
    }

    /**
     * Apunta una línea nueva: una lectura ({@link Moderacion#LECTURAS}) en su cola, con tope {@code topeLecturas}, y lo
     * demás en el registro, con tope {@code tope}. Si una cola se pasa de su tope, se van sus líneas más viejas.
     */
    public Entrada apuntar(long cuando, UUID autor, String autorNombre, String tipo, UUID objetivo, String objetivoNombre, String detalle,
                           int tope, int topeLecturas) {
        Entrada e = new Entrada(siguiente++, cuando, autor, autorNombre, tipo, objetivo, objetivoNombre, detalle, null);
        meter(e, Moderacion.LECTURAS.contains(tipo) ? topeLecturas : tope);
        setDirty();
        return e;
    }

    /**
     * Apunta una llamada entre jugadores en su cola, con tope {@code tope} (si se pasa, se van las más viejas). Sin
     * autor (la hace un jugador, no un admin) ni objetivo: quién llamó y a quién van como nombres.
     */
    public Entrada apuntarLlamada(long cuando, String quien, String aQuien, String detalle, int tope) {
        Entrada e = new Entrada(siguiente++, cuando, null, quien, Moderacion.LLAMADA, null, aQuien, detalle, null);
        meter(e, tope);
        setDirty();
        return e;
    }

    private Deque<Entrada> cola(String tipo) {
        return Moderacion.LECTURAS.contains(tipo) ? lecturas : Moderacion.LLAMADA.equals(tipo) ? llamadas : registro;
    }

    private void meter(Entrada e, int tope) {
        Deque<Entrada> cola = cola(e.tipo());
        cola.addLast(e);
        while (cola.size() > Math.max(1, tope)) cola.removeFirst();
    }

    /** Cuántas líneas tiene el registro (acciones, lecturas y llamadas). */
    public int tamano() {
        return registro.size() + lecturas.size() + llamadas.size();
    }

    /** Las llamadas guardadas, de la más nueva a la más vieja (como mucho {@code cuantas}). */
    public List<Entrada> llamadas(int cuantas) {
        List<Entrada> l = new ArrayList<>();
        for (Iterator<Entrada> it = llamadas.descendingIterator(); it.hasNext() && l.size() < cuantas; ) l.add(it.next());
        return l;
    }

    /** Cuántas lecturas hay guardadas. */
    public int cuantasLecturas() {
        return lecturas.size();
    }

    /**
     * Hasta {@code cuantas} líneas anteriores al número {@code antesDe} que cumplan eso, de la más nueva a la más vieja
     * (de las dos colas, juntas por su número).
     */
    public List<Entrada> pagina(Predicate<Entrada> cuales, long antesDe, int cuantas) {
        Iterator<Entrada> a = registro.descendingIterator(), b = lecturas.descendingIterator();
        Entrada ea = siguienteQue(a, cuales, antesDe), eb = siguienteQue(b, cuales, antesDe);
        List<Entrada> l = new ArrayList<>();
        while (l.size() < cuantas && (ea != null || eb != null)) {
            if (eb == null || (ea != null && ea.n() > eb.n())) {
                l.add(ea);
                ea = siguienteQue(a, cuales, antesDe);
            } else {
                l.add(eb);
                eb = siguienteQue(b, cuales, antesDe);
            }
        }
        return l;
    }

    private static Entrada siguienteQue(Iterator<Entrada> it, Predicate<Entrada> cuales, long antesDe) {
        while (it.hasNext()) {
            Entrada e = it.next();
            if (e.n() < antesDe && cuales.test(e)) return e;
        }
        return null;
    }

    /** Si hay alguna línea que cumpla eso anterior al número {@code n}. */
    public boolean hayAntes(Predicate<Entrada> cuales, long n) {
        return hayAntes(registro, cuales, n) || hayAntes(lecturas, cuales, n);
    }

    private static boolean hayAntes(Deque<Entrada> cola, Predicate<Entrada> cuales, long n) {
        for (Entrada e : cola) {
            if (e.n() >= n) return false;
            if (cuales.test(e)) return true;
        }
        return false;
    }

    @Override
    protected void leer(CompoundTag tag) {
        DatosModeracion d = this;
        CompoundTag cs = tag.getCompound("castigos");
        for (String clave : cs.getAllKeys()) {
            UUID id;
            try {
                id = UUID.fromString(clave);
            } catch (IllegalArgumentException e) {
                // no es de un jugador: se queda en «original» y vuelve al archivo tal cual
                continue;
            }
            CompoundTag t = cs.getCompound(clave);
            Castigo c = new Castigo(id);
            c.nombre = t.getString("nombre");
            c.congelado = t.getBoolean("congelado");
            c.silencioHasta = t.getLong("silencio");
            c.sinMovilHasta = t.getLong("sin_movil");
            c.congeladoPorOp = t.getBoolean("congelado_op");
            c.silencioPorOp = t.getBoolean("silencio_op");
            c.sinMovilPorOp = t.getBoolean("sin_movil_op");
            c.otros = sobrante(t, CONOCIDAS_CASTIGO);
            d.castigos.put(id, c);
        }
        long mayor = 0;
        for (Tag t : tag.getList("registro", Tag.TAG_COMPOUND)) {
            Entrada e = Entrada.cargar((CompoundTag) t);
            if (e == null) {
                d.entradasIlegibles.add(t.copy());
                continue;
            }
            // sin tope al leer: se recorta al apuntar la siguiente (así, bajar el tope no borra nada hasta que haga falta)
            d.cola(e.tipo()).addLast(e);
            mayor = Math.max(mayor, e.n());
        }
        d.siguiente = Math.max(Math.max(1, tag.getLong("siguiente")), mayor + 1);
    }

    @Override
    protected void escribir(CompoundTag tag) {
        tag.putLong("siguiente", siguiente);
        // lo de la versión anterior que no es de ningún jugador se queda; lo de los jugadores se escribe de nuevo
        CompoundTag cs = new CompoundTag();
        CompoundTag antes = tag.getCompound("castigos");
        for (String clave : antes.getAllKeys()) {
            try {
                UUID.fromString(clave);
            } catch (IllegalArgumentException e) {
                cs.put(clave, antes.get(clave).copy());
            }
        }
        castigos.forEach((id, c) -> {
            CompoundTag t = c.otros == null ? new CompoundTag() : c.otros.copy();
            t.putString("nombre", c.nombre);
            t.putBoolean("congelado", c.congelado);
            t.putLong("silencio", c.silencioHasta);
            t.putLong("sin_movil", c.sinMovilHasta);
            t.putBoolean("congelado_op", c.congeladoPorOp);
            t.putBoolean("silencio_op", c.silencioPorOp);
            t.putBoolean("sin_movil_op", c.sinMovilPorOp);
            cs.put(id.toString(), t);
        });
        tag.put("castigos", cs);
        ListTag rs = new ListTag();
        for (Tag raro : entradasIlegibles) rs.add(raro.copy());
        for (Entrada e : registro) rs.add(e.guardar());
        for (Entrada e : lecturas) rs.add(e.guardar());
        for (Entrada e : llamadas) rs.add(e.guardar());

        tag.put("registro", rs);
    }
}
