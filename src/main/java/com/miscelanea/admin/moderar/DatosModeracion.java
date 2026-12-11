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
import java.util.Objects;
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
    private static final String[] CONOCIDAS_ENTRADA = {"n", "cuando", "autor", "autor_nombre", "tipo", "objetivo", "objetivo_nombre", "detalle",
            "veces", "desde", "op", "oculto"};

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
     * @param veces   cuántas veces seguidas ha hecho lo mismo ese autor (lo repetido en poco rato va en una sola línea)
     * @param desde   la hora de la primera de esas veces ({@code cuando} es la de la última)
     * @param porOp   si quien lo hizo era op: entonces va con lo sensible, que no lo echa nada de poca monta
     * @param oculto  quién no puede ver nunca esta línea (el reportado, en lo que se hace con un reporte contra él), o null
     */
    public record Entrada(long n, long cuando, UUID autor, String autorNombre, String tipo, UUID objetivo, String objetivoNombre,
                          String detalle, int veces, long desde, boolean porOp, UUID oculto, CompoundTag otros) {

        /** Una línea suelta: una vez, de alguien que no es op y que puede ver cualquiera que vea el registro. */
        public Entrada(long n, long cuando, UUID autor, String autorNombre, String tipo, UUID objetivo, String objetivoNombre,
                       String detalle, CompoundTag otros) {
            this(n, cuando, autor, autorNombre, tipo, objetivo, objetivoNombre, detalle, 1, cuando, false, null, otros);
        }

        /** Si es lo mismo que eso otro: el mismo autor haciendo lo mismo a la misma persona. */
        boolean igualQue(UUID autor, String tipo, UUID objetivo, String detalle) {
            return this.tipo.equals(tipo) && Objects.equals(this.autor, autor) && Objects.equals(this.objetivo, objetivo)
                    && (detalle == null || this.detalle.equals(detalle));
        }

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
            if (veces > 1) {
                t.putInt("veces", veces);
                t.putLong("desde", desde);
            }
            if (porOp) t.putBoolean("op", true);
            if (oculto != null) t.putUUID("oculto", oculto);
            return t;
        }

        static Entrada cargar(CompoundTag t) {
            if (!t.contains("n", Tag.TAG_LONG) || !t.contains("tipo", Tag.TAG_STRING)) return null;
            return new Entrada(t.getLong("n"), t.getLong("cuando"), t.hasUUID("autor") ? t.getUUID("autor") : null, t.getString("autor_nombre"),
                    t.getString("tipo"), t.hasUUID("objetivo") ? t.getUUID("objetivo") : null, t.getString("objetivo_nombre"),
                    t.getString("detalle"), Math.max(1, t.getInt("veces")), t.contains("desde", Tag.TAG_LONG) ? t.getLong("desde") : t.getLong("cuando"),
                    t.getBoolean("op"), t.hasUUID("oculto") ? t.getUUID("oculto") : null, sobrante(t, CONOCIDAS_ENTRADA));
        }
    }

    /**
     * Los topes del registro al apuntar algo desde el juego ({@link Moderacion#apuntar}).
     *
     * @param registro  cuántas líneas de poca monta se guardan (mirar un inventario, ir, atender un reporte...)
     * @param sensibles cuántas de lo sensible ({@link Moderacion#SENSIBLES} y todo lo que hace un op)
     * @param lecturas  cuántas lecturas de algo privado ({@link Moderacion#LECTURAS})
     * @param porAutor  cuántas líneas puede tener un mismo autor en cada cola: de ahí en adelante se van las suyas más
     *                  viejas, no las de los demás
     * @param agruparMs el rato (ms) en el que lo mismo repetido por el mismo autor cuenta como una sola línea
     */
    public record Topes(int registro, int sensibles, int lecturas, int porAutor, long agruparMs) {}

    /** Lo que ha pasado al apuntar algo: la línea en la que ha quedado y cuántas veces lleva (0: era una lectura repetida y no se ha tocado). */
    public record Apunte(Entrada entrada, int veces) {}

    /** Una cola de líneas, de la más vieja a la más nueva, que sabe cuántas tiene cada autor. */
    private static final class Cola implements Iterable<Entrada> {
        private final Deque<Entrada> lineas = new ArrayDeque<>();
        private final Map<UUID, Integer> porAutor = new HashMap<>();

        void meter(Entrada e) {
            lineas.addLast(e);
            porAutor.merge(e.autor(), 1, Integer::sum);
        }

        private void descontar(Entrada e) {
            porAutor.computeIfPresent(e.autor(), (k, v) -> v <= 1 ? null : v - 1);
        }

        /** Deja la cola en su tope quitando las más viejas. */
        void recortar(int tope) {
            while (lineas.size() > Math.max(1, tope)) descontar(lineas.removeFirst());
        }

        /** Deja a ese autor en su tope quitando SUS líneas más viejas (las de los demás no se tocan). */
        void recortarAutor(UUID autor, int tope) {
            int sobran = porAutor.getOrDefault(autor, 0) - Math.max(1, tope);
            for (Iterator<Entrada> it = lineas.iterator(); sobran > 0 && it.hasNext(); ) {
                Entrada e = it.next();
                if (!Objects.equals(e.autor(), autor)) continue;
                it.remove();
                descontar(e);
                sobran--;
            }
        }

        /** La línea más nueva de ese autor que es lo mismo y es de hace menos de {@code ms}; null si no hay. */
        Entrada reciente(long ahora, long ms, UUID autor, String tipo, UUID objetivo, String detalle) {
            if (ms <= 0 || porAutor.getOrDefault(autor, 0) == 0) return null;
            for (Iterator<Entrada> it = lineas.descendingIterator(); it.hasNext(); ) {
                Entrada e = it.next();
                if (e.igualQue(autor, tipo, objetivo, detalle) && ahora - e.cuando() >= 0 && ahora - e.cuando() < ms) return e;
            }
            return null;
        }

        void quitar(Entrada e) {
            if (lineas.remove(e)) descontar(e);
        }

        int cuantas() {
            return lineas.size();
        }

        @Override
        public Iterator<Entrada> iterator() {
            return lineas.iterator();
        }

        Iterator<Entrada> alReves() {
            return lineas.descendingIterator();
        }
    }

    private final Map<UUID, Castigo> castigos = new HashMap<>();
    /** Lo de poca monta (mirar un inventario, ir, atender un reporte...), de la más vieja a la más nueva. */
    private final Cola registro = new Cola();
    /**
     * Lo sensible ({@link Moderacion#SENSIBLES}: castigos, cosas borradas o quitadas, saldos, reportes cerrados) y todo lo
     * que hace un op, en su propia cola y con su propio tope: por mucho de poca monta que se haga, nunca lo echa.
     */
    private final Cola sensibles = new Cola();
    /**
     * Las lecturas de algo privado ({@link Moderacion#LECTURAS}), de la más vieja a la más nueva, en su propia cola y con
     * su propio tope: por muchas acciones que se hagan, nunca echan a una lectura.
     */
    private final Cola lecturas = new Cola();
    /**
     * Las llamadas entre jugadores ({@link Moderacion#LLAMADA}), de la más vieja a la más nueva, en su propia cola y con
     * su propio tope: ni echan a nada ni las echa nada. No salen en las páginas ({@link #pagina}): solo se guardan.
     */
    private final Cola llamadas = new Cola();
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

    /** Apunta una línea nueva tal cual, con el mismo tope para las acciones y para las lecturas. */
    public Entrada apuntar(long cuando, UUID autor, String autorNombre, String tipo, UUID objetivo, String objetivoNombre, String detalle, int tope) {
        return apuntar(cuando, autor, autorNombre, tipo, objetivo, objetivoNombre, detalle, tope, tope);
    }

    /**
     * Apunta una línea nueva tal cual (sin agrupar lo repetido ni tope por autor): una lectura
     * ({@link Moderacion#LECTURAS}) en su cola, con tope {@code topeLecturas}, y lo demás en la suya, con tope
     * {@code tope}. Si una cola se pasa de su tope, se van sus líneas más viejas.
     */
    public Entrada apuntar(long cuando, UUID autor, String autorNombre, String tipo, UUID objetivo, String objetivoNombre, String detalle,
                           int tope, int topeLecturas) {
        Entrada e = new Entrada(siguiente++, cuando, autor, autorNombre, tipo, objetivo, objetivoNombre, detalle, null);
        Cola cola = cola(e);
        cola.meter(e);
        cola.recortar(cola == lecturas ? topeLecturas : tope);
        setDirty();
        return e;
    }

    /**
     * Apunta algo que ha hecho un admin desde el juego, de manera que nadie pueda llenar el registro para borrar el
     * rastro de otro:
     * <ul>
     *   <li>cada cosa va a su cola (lo de poca monta, lo sensible y lo de los op, las lecturas), cada una con su tope;</li>
     *   <li>lo mismo repetido por el mismo autor en poco rato ({@link Topes#agruparMs}) es una sola línea que cuenta las
     *       veces (salvo {@link Moderacion#SIN_AGRUPAR}); una lectura repetida ni eso: ya está apuntada;</li>
     *   <li>y si un autor pasa de su tope en una cola, se van sus líneas más viejas, no las de los demás.</li>
     * </ul>
     *
     * @param porOp  si quien lo hace es op
     * @param oculto quién no puede ver nunca la línea (o null)
     */
    public Apunte apuntar(long cuando, UUID autor, String autorNombre, boolean porOp, String tipo, UUID objetivo, String objetivoNombre,
                          String detalle, UUID oculto, Topes topes) {
        boolean lectura = Moderacion.LECTURAS.contains(tipo);
        Entrada e = new Entrada(siguiente, cuando, autor, autorNombre, tipo, objetivo, objetivoNombre, detalle, 1, cuando, porOp, oculto, null);
        Cola cola = cola(e);
        if (!Moderacion.SIN_AGRUPAR.contains(tipo)) {
            // las listas por páginas (chats, banco, galería, llamadas) son la misma lectura sea cual sea la página
            Entrada antes = cola.reciente(cuando, topes.agruparMs(), autor, tipo, objetivo, Moderacion.POR_PAGINAS.contains(tipo) ? null : detalle);
            if (antes != null && lectura) return new Apunte(antes, 0);
            if (antes != null) {
                // la misma línea, al final de la cola: con la hora de ahora, y contando una vez más
                cola.quitar(antes);
                e = new Entrada(siguiente, cuando, autor, autorNombre, tipo, objetivo, objetivoNombre, detalle,
                        antes.veces() == Integer.MAX_VALUE ? antes.veces() : antes.veces() + 1, antes.desde(), porOp || antes.porOp(),
                        oculto != null ? oculto : antes.oculto(), antes.otros());
            }
        }
        siguiente++;
        cola.meter(e);
        cola.recortarAutor(autor, topes.porAutor());
        cola.recortar(cola == lecturas ? topes.lecturas() : cola == sensibles ? topes.sensibles() : topes.registro());
        setDirty();
        return new Apunte(e, e.veces());
    }

    /**
     * Apunta una llamada entre jugadores en su cola, con tope {@code tope} (si se pasa, se van las más viejas). Sin
     * autor (la hace un jugador, no un admin) ni objetivo: quién llamó y a quién van como nombres.
     */
    public Entrada apuntarLlamada(long cuando, String quien, String aQuien, String detalle, int tope) {
        Entrada e = new Entrada(siguiente++, cuando, null, quien, Moderacion.LLAMADA, null, aQuien, detalle, null);
        llamadas.meter(e);
        llamadas.recortar(tope);
        setDirty();
        return e;
    }

    /** La cola de cada línea: por su tipo y, lo que no es lectura ni llamada, por si es sensible o lo hizo un op. */
    private Cola cola(Entrada e) {
        String tipo = e.tipo();
        if (Moderacion.LECTURAS.contains(tipo)) return lecturas;
        if (Moderacion.LLAMADA.equals(tipo)) return llamadas;
        return e.porOp() || Moderacion.SENSIBLES.contains(tipo) ? sensibles : registro;
    }

    /** Cuántas líneas tiene el registro (acciones, lecturas y llamadas). */
    public int tamano() {
        return registro.cuantas() + sensibles.cuantas() + lecturas.cuantas() + llamadas.cuantas();
    }

    /** Las llamadas guardadas, de la más nueva a la más vieja (como mucho {@code cuantas}). */
    public List<Entrada> llamadas(int cuantas) {
        List<Entrada> l = new ArrayList<>();
        for (Iterator<Entrada> it = llamadas.alReves(); it.hasNext() && l.size() < cuantas; ) l.add(it.next());
        return l;
    }

    /** Cuántas lecturas hay guardadas. */
    public int cuantasLecturas() {
        return lecturas.cuantas();
    }

    /**
     * Hasta {@code cuantas} líneas anteriores al número {@code antesDe} que cumplan eso, de la más nueva a la más vieja
     * (de las tres colas que se enseñan, juntas por su número).
     */
    public List<Entrada> pagina(Predicate<Entrada> cuales, long antesDe, int cuantas) {
        List<Iterator<Entrada>> colas = List.of(registro.alReves(), sensibles.alReves(), lecturas.alReves());
        Entrada[] cabezas = new Entrada[colas.size()];
        for (int i = 0; i < cabezas.length; i++) cabezas[i] = siguienteQue(colas.get(i), cuales, antesDe);
        List<Entrada> l = new ArrayList<>();
        while (l.size() < cuantas) {
            int mayor = -1;
            for (int i = 0; i < cabezas.length; i++)
                if (cabezas[i] != null && (mayor < 0 || cabezas[i].n() > cabezas[mayor].n())) mayor = i;
            if (mayor < 0) break;
            l.add(cabezas[mayor]);
            cabezas[mayor] = siguienteQue(colas.get(mayor), cuales, antesDe);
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
        return hayAntes(registro, cuales, n) || hayAntes(sensibles, cuales, n) || hayAntes(lecturas, cuales, n);
    }

    private static boolean hayAntes(Cola cola, Predicate<Entrada> cuales, long n) {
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
            d.cola(e).meter(e);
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
        for (Entrada e : sensibles) rs.add(e.guardar());
        for (Entrada e : lecturas) rs.add(e.guardar());
        for (Entrada e : llamadas) rs.add(e.guardar());

        tag.put("registro", rs);
    }
}
