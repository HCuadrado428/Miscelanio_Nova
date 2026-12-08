package com.miscelanea.pociones;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleSupplier;

/**
 * Gigante y enano (×2, ×3 y ×4; ×½, ×⅓ y ×¼). 1.20.1 no tiene atributo de escala: el tamaño es el que dice el estado
 * sincronizado ({@link EstadoPociones}). De él salen, siempre, el paso, la velocidad (+25 % el gigante, +35 % el enano)
 * y el alcance (atributos de Forge: el de siempre más lo que suben o bajan los ojos, con tope), el salto, el daño, el
 * empujón y el pisotón; y la caja de choque, los ojos, la cámara y el dibujo por uno de dos caminos, <b>nunca los dos a
 * la vez</b> ({@link #modo()}, que se fija al arrancar el servidor y va en el estado de cada criatura con tamaño, para
 * que el cliente use el del servidor y no el suyo):
 * <ul>
 *   <li>{@link Modo#PEHKUI}: si Pehkui está instalado (y {@link #USAR_PEHKUI} encendido), con una escala propia de Pehkui
 *       ({@code miscelanea:pocion}) que multiplica su ancho y su alto ({@link TamanoPehkui}). Así convive con lo que
 *       pongan otros (Customizable Player Models, los aparatos de {@code compat/TallaPehkui}).</li>
 *   <li>{@link Modo#PROPIO}: si no, con los mixins de Nova 3 ({@code getDimensions}, ojos, monturas, cámara, plano
 *       cercano, sombra y dibujo), que miran {@link #escalaPropia}: en el modo de Pehkui esta vale siempre 1.</li>
 * </ul>
 *
 * <p><b>Nunca atascado.</b> El tamaño que se quiere sale de los efectos, pero el que se tiene solo cambia si cabe:
 * encoger cabe siempre (la caja nueva está dentro de la vieja); para crecer (beber gigante, o que se acabe el enano) se
 * mira si cabe ahí y, si no, se busca un sitio libre a unos pocos bloques, al que se llegue por aire desde donde está
 * (nunca al otro lado de una pared) y que no sea peligroso, y se le lleva. Si no hay ninguno, se queda como está y se
 * le avisa; mira en cada tic si ya cabe donde está y vuelve a buscar sitio cada segundo: el enano que acaba en un túnel sigue siendo pequeño hasta
 * que salga. Por si acaso, justo después de cambiar no le hace daño estar dentro de un bloque.
 */
public final class Tamanos {

    private Tamanos() {}

    /** Hasta dónde llega el tamaño en pasos: ×4 y ×¼ (el nivel III; las botellas llegan a ×3). */
    public static final int MAX_PASOS = 3;
    /** Hasta cuántos bloques (en horizontal) se busca un sitio donde quepa. Solo se cambia en las pruebas. */
    public static int radioSitio = 3;
    /** Cada cuántos tics se vuelve a buscar sitio si no lo hubo (mirar si cabe donde está sí es en cada tic). */
    public static final int REINTENTO = 20;
    /** Cuántos tics después de un cambio no le hace daño estar dentro de un bloque. */
    public static final int GRACIA = 40;

    /** La clave que deja usar Pehkui cuando está (se mira en los dos lados: el servidor la manda al cliente). */
    public static final String USAR_PEHKUI = "pociones.tamano.usar_pehkui";

    /** Por dónde va la escala: los mixins propios o Pehkui. */
    public enum Modo { PROPIO, PEHKUI }

    private static boolean pehkui;
    /** Solo en las pruebas: el modo que se fuerza (null: el que toque). */
    private static Modo forzado;
    /** El modo de este servidor: se fija al arrancar (cambiar la clave en caliente no hace nada hasta reiniciar). */
    private static volatile Modo fijado;

    /** Al arrancar el servidor (con su configuración ya leída): se fija el modo. */
    public static void fijarModo() {
        fijado = calcular();
        com.miscelanea.Miscelanea.LOGGER.info("[miscelanea] Gigante y enano: tamaño por {}", fijado == Modo.PEHKUI ? "Pehkui" : "el mod");
    }

    /** Al parar el servidor: el siguiente lo vuelve a elegir. */
    public static void soltarModo() {
        fijado = null;
    }

    private static Modo calcular() {
        return pehkui && com.miscelanea.ConfigServidor.bool(USAR_PEHKUI) ? Modo.PEHKUI : Modo.PROPIO;
    }

    /** Al arrancar (en los dos lados): si Pehkui está, se apunta la escala propia en él. */
    static void elegirModo() {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("pehkui")) return;
        try {
            TamanoPehkui.registrar();
            pehkui = true;
            com.miscelanea.Miscelanea.LOGGER.info("[miscelanea] Pehkui encontrado: gigante y enano usan su escala");
        } catch (Throwable t) {
            com.miscelanea.Miscelanea.LOGGER.warn("[miscelanea] Pehkui está instalado pero no se ha podido usar (¿otra versión?): gigante y enano van por su cuenta", t);
        }
    }

    /** Si Pehkui está instalado y se ha podido enganchar. */
    public static boolean hayPehkui() {
        return pehkui;
    }

    /** La escala de la poción que tiene ahora en Pehkui (1 si Pehkui no está). */
    public static float escalaPehkui(Entity e) {
        return pehkui ? TamanoPehkui.actual(e) : 1.0F;
    }

    /** Pone esa escala de la poción en Pehkui, sin mirar el estado (solo para las pruebas: lo normal es {@link #corregir}). */
    public static void ponerPehkui(Entity e, float escala) {
        if (pehkui) TamanoPehkui.fijar(e, escala);
    }

    /**
     * Por dónde va la escala en este servidor (la que se fijó al arrancar). El cliente no la mira: lee el modo del estado
     * de cada criatura ({@link EstadoPociones#conPehkui}).
     */
    public static Modo modo() {
        if (forzado != null) return forzado;
        Modo m = fijado;
        return m != null ? m : calcular();
    }

    /** Solo para las pruebas: fuerza un modo (null para volver al normal). El de Pehkui solo si está. */
    public static void forzar(Modo m) {
        if (m == Modo.PEHKUI && !pehkui) throw new IllegalStateException("Pehkui no está");
        forzado = m;
    }

    /**
     * La escala que aplican los mixins propios (caja, ojos, dibujo...): la de verdad si el estado no dice Pehkui, y 1 si
     * lo dice. En los dos lados sale del estado que pone el servidor: el cliente nunca elige su modo.
     */
    public static float escalaPropia(LivingEntity e) {
        int estado = EstadoPociones.de(e);
        return EstadoPociones.conPehkui(estado) ? 1.0F : escala(EstadoPociones.pasos(estado));
    }

    /** La escala que tiene que tener en Pehkui según su estado: la suya si va por Pehkui y 1 si no. */
    public static float escalaPehkuiDebida(LivingEntity e) {
        int estado = EstadoPociones.de(e);
        return EstadoPociones.conPehkui(estado) ? escala(EstadoPociones.pasos(estado)) : 1.0F;
    }

    /**
     * Cuando cambia el estado sincronizado (en los dos lados, desde el mixin de {@code onSyncedDataUpdated}): el paso, la
     * velocidad y el alcance; la escala de Pehkui que toque (la suya, o 1 si va por los mixins: nunca las dos); y la caja.
     * En el cliente también se pone la de Pehkui (la misma que mandará el servidor), para que no espere al paquete.
     */
    public static void estadoCambiado(LivingEntity e) {
        int pasos = EstadoPociones.pasos(EstadoPociones.de(e));
        atributos(e, pasos);
        if (pehkui) TamanoPehkui.fijar(e, escalaPehkuiDebida(e));
        e.refreshDimensions();
    }

    /**
     * Si la escala de Pehkui no es la que dice su estado, se pone la buena. Pehkui copia todas sus escalas al clonar a un
     * jugador vivo (volver del End) y otras cosas la pueden tocar: se llama al clonar, al entrar, al cambiar de dimensión
     * y cada segundo (solo el servidor).
     */
    public static void corregir(LivingEntity e) {
        if (!pehkui) return;
        float debida = escalaPehkuiDebida(e);
        if (TamanoPehkui.actual(e) != debida) TamanoPehkui.fijar(e, debida);
    }

    // ------------------------------------------------------------------ paso y alcance (atributos de Forge)

    private static final java.util.UUID PASO = java.util.UUID.fromString("6d408eb2-5f71-4293-ce3f-4a5b6c7d8e9f"),
            ALCANCE_BLOQUES = java.util.UUID.fromString("4b2e6c90-3d5f-4071-ac1d-2e3f4a5b6c7d"),
            ALCANCE_ENTIDADES = java.util.UUID.fromString("5c3f7da1-4e60-4182-bd2e-3f4a5b6c7d8e"),
            VELOCIDAD = java.util.UUID.fromString("2f0c4a7e-1b3d-4e5f-8a9b-0c1d2e3f4a5b");
    /**
     * Lo más lejos que llega un gigante. El servidor de Forge 47.3 acepta poner y romper bloques hasta el atributo + 1,5 de
     * los ojos al centro del bloque ({@code canReach(pos, 1.5)}) y pegar o usar criaturas hasta el atributo + 3 de los
     * ojos a su caja ({@code canReach(criatura, 3.0)}): como el atributo es el mismo en los dos lados, lo que el
     * cliente deja hacer lo acepta el servidor. El tope es para que un gigante ×4 no llegue a medio mundo.
     */
    public static final double MAX_ALCANCE_ENTIDADES = 8.0D, MAX_ALCANCE_BLOQUES = 10.0D;
    /** Lo más corto que se queda el alcance de un enano. */
    public static final double MIN_ALCANCE = 1.0D;
    /** Lo que corre de más el gigante y el enano (como en Miscelánea). */
    public static final double VELOCIDAD_GIGANTE = 0.25D, VELOCIDAD_ENANO = 0.35D;

    /**
     * El paso (lo que se sube sin saltar), la velocidad y el alcance (transitorios: no se guardan). El alcance es el de
     * siempre más lo que le suben (o bajan) los ojos: así llega, desde sus ojos, a lo mismo que llegaría a su escala.
     */
    static void atributos(LivingEntity e, int pasos) {
        float s = escala(pasos);
        boolean activo = pasos != 0;
        modificador(e, net.minecraftforge.common.ForgeMod.STEP_HEIGHT_ADDITION.get(), PASO, e.maxUpStep() * (s - 1.0F), activo,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION);
        modificador(e, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, VELOCIDAD,
                pasos > 0 ? VELOCIDAD_GIGANTE : VELOCIDAD_ENANO, activo, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL);
        double ojos = ojosNormales(e) * (s - 1.0F);
        alcance(e, net.minecraftforge.common.ForgeMod.BLOCK_REACH.get(), ALCANCE_BLOQUES, ojos, MAX_ALCANCE_BLOQUES, activo);
        alcance(e, net.minecraftforge.common.ForgeMod.ENTITY_REACH.get(), ALCANCE_ENTIDADES, ojos, MAX_ALCANCE_ENTIDADES, activo);
    }

    /** La altura de los ojos de esa criatura de pie y sin escalar (la de un jugador es fija). */
    public static double ojosNormales(LivingEntity e) {
        if (e instanceof Player) return 1.62D;
        return e.getType().getDimensions().height * 0.85D;
    }

    /** El alcance: lo de siempre más lo que suben los ojos, como mucho el tope (o lo de siempre si ya pasa) y como poco {@link #MIN_ALCANCE}. */
    private static void alcance(LivingEntity e, net.minecraft.world.entity.ai.attributes.Attribute a, java.util.UUID id, double ojos,
                                double max, boolean activo) {
        net.minecraft.world.entity.ai.attributes.AttributeInstance i = e.getAttribute(a);
        if (i == null) return;
        double base = i.getBaseValue(), quiere = base + ojos;
        quiere = ojos > 0.0D ? Math.min(quiere, Math.max(base, max)) : Math.max(quiere, Math.min(base, MIN_ALCANCE));
        modificador(e, a, id, quiere - base, activo, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION);
    }

    private static void modificador(LivingEntity e, net.minecraft.world.entity.ai.attributes.Attribute a, java.util.UUID id, double cuanto,
                                    boolean activo, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation op) {
        net.minecraft.world.entity.ai.attributes.AttributeInstance i = e.getAttribute(a);
        if (i == null) return;
        net.minecraft.world.entity.ai.attributes.AttributeModifier m = i.getModifier(id);
        if (activo && cuanto != 0.0D) {
            if (m != null && m.getAmount() == cuanto && m.getOperation() == op) return;
            if (m != null) i.removeModifier(id);
            i.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, "miscelanea_tamano", cuanto, op));
        } else if (m != null) i.removeModifier(id);
    }

    /** La escala de esos pasos: 1, ×2, ×3, ×4, ×½, ×⅓, ×¼. */
    public static float escala(int pasos) {
        if (pasos > 0) return 1 + pasos;
        if (pasos < 0) return 1.0F / (1 - pasos);
        return 1.0F;
    }

    /** La escala que tiene ahora (la del estado sincronizado). */
    public static float escala(LivingEntity e) {
        return escala(EstadoPociones.pasos(EstadoPociones.de(e)));
    }

    /** Los pasos que le dan sus efectos (gigante suma, enano resta). */
    public static int deseados(LivingEntity e) {
        if (!cajaEscalable(e)) return 0;
        int p = 0;
        MobEffectInstance g = e.getEffect(Pociones.GIGANTE.efecto()), n = e.getEffect(Pociones.ENANO.efecto());
        if (g != null && Pociones.GIGANTE.activa()) p += Math.min(MAX_PASOS, g.getAmplifier() + 1);
        if (n != null && Pociones.ENANO.activa()) p -= Math.min(MAX_PASOS, n.getAmplifier() + 1);
        return Mth.clamp(p, -MAX_PASOS, MAX_PASOS);
    }

    /**
     * Decide el tamaño de este tic: el que quiere si cabe (llevándole a un sitio libre si hace falta) y, si no, el que
     * tenía. Solo en el servidor.
     *
     * @return los pasos que tiene que tener
     */
    static int decidir(LivingEntity e, ServerLevel nivel, int actuales) {
        int quiere = deseados(e);
        if (quiere == actuales) return actuales;
        // dentro de un aparato (jaula, cepo, cápsulas, atracciones...) no cambia: el aparato le ajusta la talla al entrar
        if (com.miscelanea.compat.TallaPehkui.enAparato(e)) return actuales;
        float ahora = escala(actuales), luego = escala(quiere);
        if (luego > ahora && !cabe(e, ahora, luego, e.position())) {
            // buscar sitio cuesta: si no lo hubo, no se vuelve a buscar hasta dentro de un rato
            DatosPociones datos = DatosPociones.de(e);
            long t = nivel.getGameTime();
            if (t < datos.reintentoSitio) return actuales;
            Vec3 sitio = buscarSitio(e, ahora, luego);
            if (sitio == null) {
                datos.reintentoSitio = t + REINTENTO;
                avisarNoCabe(e);
                return actuales;
            }
            mover(e, nivel, sitio);
        }
        DatosPociones.de(e).cambioTamano = nivel.getGameTime();
        nivel.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 0.2D, e.getZ(), 12 + 6 * Math.abs(quiere),
                e.getBbWidth() * luego / ahora * 0.4D, 0.1D, e.getBbWidth() * luego / ahora * 0.4D, 0.04D);
        return quiere;
    }

    private static final ThreadLocal<boolean[]> TOCADO = ThreadLocal.withInitial(() -> new boolean[1]);
    private static final Map<Class<?>, Boolean> ESCALABLES = new ConcurrentHashMap<>();

    /** Lo llaman los mixins de {@code getDimensions}: la caja de esa criatura sí pasa por la escala. */
    public static void tocarCaja() {
        TOCADO.get()[0] = true;
    }

    /**
     * Si la caja de esa clase de criatura pasa por la escala. Las que cambian {@code getDimensions} sin llamar a la de
     * {@code LivingEntity} (el soporte de armadura) no: a esas no se les cambia el tamaño, para que el dibujo y la caja
     * cuadren. Se mira una vez por clase.
     */
    public static boolean cajaEscalable(LivingEntity e) {
        return ESCALABLES.computeIfAbsent(e.getClass(), c -> {
            boolean[] t = TOCADO.get();
            t[0] = false;
            e.getDimensions(Pose.STANDING);
            boolean si = t[0];
            t[0] = false;
            return si;
        });
    }

    /** Lo lleva {@code Entity} gracias al mixin: su caja guardada, para leerla y cambiarla un momento. */
    public interface ConDimensiones {
        EntityDimensions miscelanea$dimensiones();

        void miscelanea$fijarDimensiones(EntityDimensions d);
    }

    /**
     * Una medida de esa criatura (el enganche de una montura o de un jinete) a su escala: se calcula con la caja sin
     * escalar (por si la saca de ahí) y se multiplica por la escala (por si es un número fijo).
     */
    public static double aEscala(Entity e, DoubleSupplier medida) {
        if (!(e instanceof LivingEntity v)) return medida.getAsDouble();
        float s = escalaPropia(v);
        if (s == 1.0F) return medida.getAsDouble();
        ConDimensiones c = (ConDimensiones) e;
        EntityDimensions antes = c.miscelanea$dimensiones();
        c.miscelanea$fijarDimensiones(antes.scale(1.0F / s));
        try {
            return medida.getAsDouble() * s;
        } finally {
            c.miscelanea$fijarDimensiones(antes);
        }
    }

    /** Las posturas con las que podría quedarse: un jugador se agacha o se arrastra solo si no cabe de pie. */
    private static List<Pose> posturas(LivingEntity e) {
        return e instanceof Player ? List.of(Pose.STANDING, Pose.CROUCHING, Pose.SWIMMING) : List.of(e.getPose());
    }

    /** La caja que tendría ahí con esa escala y esa postura. */
    private static AABB caja(LivingEntity e, float ahora, float luego, Pose postura, Vec3 donde) {
        // lo que mide de verdad frente a lo que dice su postura: con Pehkui (u otros) la caja puede ir escalada aparte
        EntityDimensions actual = e.getDimensions(e.getPose());
        float kw = actual.width > 0.0F ? e.getBbWidth() / actual.width : 1.0F, kh = actual.height > 0.0F ? e.getBbHeight() / actual.height : 1.0F;
        float r = luego / ahora;
        EntityDimensions d = e.getDimensions(postura).scale(kw * r, kh * r);
        return d.makeBoundingBox(donde);
    }

    /** Si con esa escala cabe ahí (de pie o, si es un jugador, agachado o arrastrándose). */
    public static boolean cabe(LivingEntity e, float ahora, float luego, Vec3 donde) {
        for (Pose postura : posturas(e))
            if (e.level().noCollision(e, caja(e, ahora, luego, postura, donde).deflate(1.0E-7D))) return true;
        return false;
    }

    /**
     * El sitio más cercano (a pocos bloques) donde cabe con esa escala y que no es peligroso, mejor con suelo debajo; o
     * null. Solo valen los sitios a los que se llega por aire desde donde está: un relleno por casillas que empieza en su
     * bloque y no pasa por bloques con caja de choque (así no se atraviesan paredes). Se corta en el primero con suelo.
     */
    static Vec3 buscarSitio(LivingEntity e, float ahora, float luego) {
        Level nivel = e.level();
        BlockPos base = e.blockPosition();
        ArrayDeque<BlockPos> cola = new ArrayDeque<>();
        Set<Long> visto = new HashSet<>();
        cola.add(base);
        visto.add(base.asLong());
        Vec3 sinSuelo = null;
        while (!cola.isEmpty()) {
            BlockPos p = cola.poll();
            Vec3 s = new Vec3(p.getX() + 0.5D, p.getY(), p.getZ() + 0.5D);
            if (cabe(e, ahora, luego, s) && seguro(e, ahora, luego, s)) {
                // con suelo debajo: la caja bajada un poco ya choca con algo
                boolean suelo = !nivel.noCollision(e, caja(e, ahora, luego, e.getPose(), s).move(0.0D, -0.6D, 0.0D).deflate(1.0E-7D));
                if (suelo) return s;
                if (sinSuelo == null) sinSuelo = s;
            }
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                int dy = q.getY() - base.getY();
                if (Math.abs(q.getX() - base.getX()) > radioSitio || Math.abs(q.getZ() - base.getZ()) > radioSitio || dy < -1 || dy > 3) continue;
                if (!visto.add(q.asLong())) continue;
                if (!nivel.getBlockState(q).getCollisionShape(nivel, q).isEmpty()) continue;
                cola.add(q);
            }
        }
        return sinSuelo;
    }

    /** Si ahí no hay nada que haga daño (lava, fuego, cactus, polvo de nieve, magma...) ni líquidos, dentro o justo debajo. */
    static boolean seguro(LivingEntity e, float ahora, float luego, Vec3 donde) {
        Level nivel = e.level();
        AABB zona = caja(e, ahora, luego, e.getPose(), donde).inflate(0.1D).expandTowards(0.0D, -1.0D, 0.0D);
        for (BlockPos p : BlockPos.betweenClosed(Mth.floor(zona.minX), Mth.floor(zona.minY), Mth.floor(zona.minZ),
                Mth.floor(zona.maxX), Mth.floor(zona.maxY), Mth.floor(zona.maxZ))) {
            BlockState b = nivel.getBlockState(p);
            if (!b.getFluidState().isEmpty() || peligroso(b)) return false;
        }
        return true;
    }

    private static boolean peligroso(BlockState b) {
        return b.is(BlockTags.FIRE) || b.is(BlockTags.CAMPFIRES) || b.is(Blocks.LAVA) || b.is(Blocks.CACTUS) || b.is(Blocks.POWDER_SNOW)
                || b.is(Blocks.MAGMA_BLOCK) || b.is(Blocks.SWEET_BERRY_BUSH) || b.is(Blocks.WITHER_ROSE) || b.is(Blocks.LAVA_CAULDRON);
    }

    /**
     * Le lleva al sitio libre de al lado (andando por el aire, sin cruzar paredes): no es un teletransporte suyo, así que
     * no le deja fuera de la búsqueda ni de la carrera de los admins.
     */
    private static void mover(LivingEntity e, ServerLevel nivel, Vec3 sitio) {
        com.miscelanea.admin.eventos.carrera.Competicion.sinContar(e, () -> {
            if (e instanceof ServerPlayer j) j.teleportTo(nivel, sitio.x, sitio.y, sitio.z, j.getYRot(), j.getXRot());
            else e.teleportTo(sitio.x, sitio.y, sitio.z);
        });
    }

    private static void avisarNoCabe(LivingEntity e) {
        DatosPociones d = DatosPociones.de(e);
        long ahora = e.level().getGameTime();
        if (!(e instanceof ServerPlayer j) || ahora - d.avisoNoCabe < 60) return;
        d.avisoNoCabe = ahora;
        j.displayClientMessage(Component.translatable("pociones.miscelanea.no_cabes"), true);
    }
}
