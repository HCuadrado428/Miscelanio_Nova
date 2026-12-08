package com.miscelanea.admin;

import com.miscelanea.Miscelanea;
import com.miscelanea.ConfigServidor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * El creativo por rango: qué puede coger en creativo quien tiene un rango con límite ({@link LimiteCreativo}).
 *
 * <p><b>Lo decide el servidor.</b> En creativo el cliente manda en su inventario: le dice al servidor «en esta ranura
 * hay esto» y el juego se lo cree. Aquí se mira cada uno de esos avisos ({@link #dejarPoner}) y, si lo que trae no
 * está en la lista del rango, no se aplica y se le vuelve a mandar su inventario de verdad. También se corta la otra
 * forma de sacar objetos de la nada en creativo: clonar con el clic central lo que hay en un cofre
 * ({@link #dejarClonar}). Esconder cosas en la pantalla del creativo es solo una ayuda: quien se la salte con un
 * cliente trucado se encuentra con esto.
 *
 * <p><b>Quién tiene límite:</b> quien no es op y tiene un rango con lista. Un rango sin lista no limita; los op, nunca.
 *
 * <p><b>Qué vale:</b> el objeto tiene que estar en la lista del rango <b>y sus datos tienen que ser inocuos</b>
 * ({@link #permitido}). La lista guarda solo ids, así que un id permitido permite también sus variantes normales (todas
 * las pociones del juego si está la poción, todos los libros encantados si está el libro); lo que decide es una lista
 * blanca de claves, con lo que el propio creativo pone en sus objetos y poco más:
 * <ul>
 *   <li>{@code Damage}, {@code RepairCost}, {@code HideFlags} y {@code display} (nombre, descripción y color);</li>
 *   <li>{@code Potion} con una poción que exista (sin efectos a medida);</li>
 *   <li>{@code Enchantments} y {@code StoredEnchantments} con encantamientos que existan y niveles dentro de su máximo;</li>
 *   <li>{@code BlockEntityTag} solo con {@code Items} (cada objeto de dentro pasa este mismo examen: si no, un cofre
 *       permitido serviría para sacar cualquier cosa) o {@code Patterns} (los dibujos de un estandarte);</li>
 *   <li>lo de las pestañas del creativo: el vuelo de un cohete (sin explosiones), el toque de un cuerno de cabra, el
 *       dibujo de un cuadro, el efecto corto de un estofado sospechoso y el nivel de un bloque de luz.</li>
 * </ul>
 * <ul>
 *   <li>y las <b>claves propias</b> que cada sistema apunta con {@link #permitirClave}, con su valor acotado: las de
 *       Miscelánea (el color del láser, la munición y el estado de las armas, el número de GeckoLib...) están en
 *       {@link CreativoMiscelanea}.</li>
 * </ul>
 * Cualquier otra clave no pasa: ni botines ({@code LootTable}), ni atributos ({@code AttributeModifiers}), ni criaturas
 * por dentro ({@code EntityTag}, {@code Bees}, generadores), ni efectos a medida ({@code CustomPotionEffects}), ni lo
 * que añada otro mod. Tampoco una cabeza con dueño: no hace daño, pero no está en la lista blanca.
 *
 * <p><b>Vetos.</b> Aunque el objeto esté en la lista, no pasa si algún veto dice que no ({@link #vetar}): las pociones
 * de admin de Miscelánea ({@link #pocionVetada}) y lo que enchufen otros sistemas. Se mira también lo que va dentro.
 *
 * <p><b>Usar también cuenta.</b> En creativo lo que se coloca o se usa no se gasta, así que con límite no se puede usar
 * ni colocar (sobre un bloque, al aire o sobre una entidad) lo que no pasaría ese examen ({@link #dejarUsar}): un
 * bloque de esmeralda conseguido jugando se podría colocar mil veces.
 *
 * <p><b>Lo que ya era suyo no se pierde.</b> Mover un objeto por el inventario en creativo son dos avisos («esta
 * ranura se queda vacía», «en esta otra hay esto»). Si el objeto no está en la lista (lo consiguió jugando), al
 * vaciar la ranura se apunta, y con ese apunte puede volver a dejarlo en otra ranura o tirarlo, una sola vez y sin
 * cambiarle nada: no sirve para multiplicarlo.
 */
public final class Creativo {

    private Creativo() {}

    /** Cuántos objetos y cuántas pestañas caben en el límite de un rango. */
    public static final int MAX_OBJETOS = 8192, MAX_PESTANAS = 64;
    /** Hasta dónde se mira dentro de un objeto (cofres dentro de cofres) y cuántos datos como mucho. */
    private static final int MAX_FONDO = 4, MAX_NODOS = 2048;
    /** Lo más que miden un nombre o una línea de descripción (en bruto), cuántas líneas, encantamientos, dibujos y objetos dentro caben. */
    private static final int MAX_NOMBRE = 1024, MAX_LINEAS = 32, MAX_ENCANTAMIENTOS = 64, MAX_DIBUJOS = 16, MAX_DENTRO = 54;
    /** Lo más que dura (en tics) el efecto de un estofado sospechoso. */
    private static final int MAX_ESTOFADO = 600;
    /** Cuántos objetos «en la mano» se le recuerdan a cada jugador. */
    private static final int MAX_APUNTES = 64;

    private static final String CLAVE = "creativo.por_rango.activo";
    private static final String NO_PERMITIDO = "panel.miscelanea.creativo.no_permitido";
    /** Los motivos por los que no se guarda un límite: {@code panel.miscelanea.creativo.error.<cuál>}. */
    private static final String ERROR = "panel.miscelanea.creativo.error.";

    /** Lo que cada jugador ha quitado de su inventario en creativo y no podría volver a sacar: puede recolocarlo. */
    private static final Map<UUID, List<ItemStack>> APUNTES = new HashMap<>();
    /** Cuándo se le avisó por última vez a cada jugador de que algo no se le deja (para no repetirlo sin parar). */
    private static final Map<UUID, Map<String, Integer>> AVISADO = new HashMap<>();
    /** Los límites ya pasados a números de objeto, para mandarlos por la red sin rehacerlos cada vez. */
    private static final Map<LimiteCreativo, long[]> BITS = new WeakHashMap<>();

    // ------------------------------------------------------------------ vetos y claves propias (enchufables)

    /**
     * Lo que no se coge con límite aunque el objeto esté en la lista del rango. Cada sistema enchufa el suyo con
     * {@link #vetar} (las pociones de Nova 3, cuando lleguen: {@code Creativo.vetar(Pociones::vetadaEnCreativo)}). Se
     * mira en el objeto y en todo lo que lleva dentro (un cofre, una ballesta cargada, un estuche...).
     */
    private static final List<Predicate<ItemStack>> VETOS = new CopyOnWriteArrayList<>();

    /** Los efectos de las pociones de admin de Miscelánea: las que no tienen receta ni salen de ningún sitio en supervivencia. */
    public static final Set<String> EFECTOS_DE_ADMIN = Set.of("miscelanea:sed_de_sangre", "miscelanea:fantasma");

    /**
     * El veto de Miscelánea: lleva (en botella, arrojadiza, persistente, flecha, efecto suelto o estofado) un efecto de
     * {@link #EFECTOS_DE_ADMIN}. Va por el id del efecto, que no cambia aunque cambie la clase que lo registra.
     */
    public static final Predicate<ItemStack> pocionVetada = Creativo::conEfectoDeAdmin;

    static {
        VETOS.add(pocionVetada);
    }

    /** Añade un veto: lo que cumpla eso no se coge con el creativo limitado de ningún rango. */
    public static void vetar(Predicate<ItemStack> veto) {
        VETOS.add(veto);
    }

    /** Si algún veto dice que no a ese objeto (sin mirar lo que lleva dentro: eso lo hace {@link #permitido}). */
    public static boolean vetado(ItemStack pila) {
        if (pila.isEmpty()) return false;
        for (Predicate<ItemStack> v : VETOS) {
            try {
                if (v.test(pila)) return true;
            } catch (RuntimeException e) {
                // un veto que falla con datos raros dice que no: es lo seguro
                return true;
            }
        }
        return false;
    }

    private static boolean conEfectoDeAdmin(ItemStack pila) {
        CompoundTag t = pila.getTag();
        if (t == null) return false;
        if (t.get("Potion") instanceof StringTag) {
            for (MobEffectInstance i : PotionUtils.getPotion(t).getEffects())
                if (deAdmin(i.getEffect())) return true;
        }
        for (MobEffectInstance i : PotionUtils.getCustomEffects(t))
            if (deAdmin(i.getEffect())) return true;
        if (t.get("Effects") instanceof ListTag l)
            for (Tag e : l)
                if (e instanceof CompoundTag c && deAdmin(MobEffect.byId(c.getInt("EffectId")))) return true;
        return false;
    }

    private static boolean deAdmin(MobEffect efecto) {
        ResourceLocation id = efecto == null ? null : BuiltInRegistries.MOB_EFFECT.getKey(efecto);
        return id != null && EFECTOS_DE_ADMIN.contains(id.toString());
    }

    /**
     * Lo que puede valer una clave propia de un objeto ({@link #permitirClave}).
     */
    @FunctionalInterface
    public interface Valor {
        boolean vale(Tag valor, Examen examen);
    }

    /** Lo que se está mirando: el objeto, sus datos y el límite (para mirar los objetos que lleva dentro). */
    public static final class Examen {
        private final LimiteCreativo limite;
        private final Item objeto;
        private final CompoundTag datos;
        private final int fondo;
        private final int[] nodos;

        private Examen(LimiteCreativo limite, Item objeto, CompoundTag datos, int fondo, int[] nodos) {
            this.limite = limite;
            this.objeto = objeto;
            this.datos = datos;
            this.fondo = fondo;
            this.nodos = nodos;
        }

        public Item objeto() {
            return objeto;
        }

        /** Todos los datos del objeto (por si lo que vale una clave depende de otra, como las balas de los encantamientos). */
        public CompoundTag datos() {
            return datos;
        }

        /** El objeto con sus datos (una copia: no se toca nada). */
        public ItemStack pila() {
            ItemStack p = new ItemStack(objeto);
            p.setTag(datos.copy());
            return p;
        }

        /** Si ese objeto está en la lista del rango. */
        public boolean enLista(Item o) {
            return o != null && o != Items.AIR && limite.objetos().contains(id(o));
        }

        /** Un objeto guardado dentro ({@code ItemStack.save}): tiene que estar en la lista y pasar el mismo examen. */
        public boolean pila(Tag t) {
            return t instanceof CompoundTag c && pilaInocua(limite, c, false, fondo + 1, nodos);
        }
    }

    private record ClavePropia(Predicate<Item> objetos, String clave, Valor valor) {}

    private static final List<ClavePropia> CLAVES = new CopyOnWriteArrayList<>();

    /**
     * Deja pasar una clave propia de algunos objetos (su estado, su color...) si vale lo que tiene que valer. Lo que no
     * esté apuntado así (ni en la lista de siempre) no pasa: hay que acotar cada valor (sin números enormes y sin datos
     * dentro que no se miren). Las de Miscelánea están en {@link CreativoMiscelanea}.
     */
    public static void permitirClave(Predicate<Item> objetos, String clave, Valor valor) {
        CLAVES.add(new ClavePropia(objetos, clave, valor));
    }

    /** Un número entero (no decimal) entre esos dos. */
    public static Valor entero(long min, long max) {
        return (v, ex) -> v instanceof NumericTag n && !(v instanceof FloatTag) && !(v instanceof DoubleTag) && n.getAsLong() >= min && n.getAsLong() <= max;
    }

    /** Un número decimal (o entero) entre esos dos. */
    public static Valor decimal(double min, double max) {
        return (v, ex) -> v instanceof NumericTag n && Double.isFinite(n.getAsDouble()) && n.getAsDouble() >= min && n.getAsDouble() <= max;
    }

    /** Sí o no ({@code putBoolean}). */
    public static final Valor SI_NO = entero(0, 1);

    /** El id de un objeto que existe y está en la lista del rango (la munición que lleva un arma, por ejemplo). */
    public static final Valor OBJETO_DE_LA_LISTA = (v, ex) -> {
        if (!(v instanceof StringTag t) || t.getAsString().length() > 128) return false;
        ResourceLocation r = ResourceLocation.tryParse(t.getAsString());
        return r != null && ex.enLista(BuiltInRegistries.ITEM.getOptional(r).orElse(null));
    };

    /** Un texto de esos. */
    public static Valor unoDe(Collection<String> textos) {
        Set<String> valen = Set.copyOf(textos);
        return (v, ex) -> v instanceof StringTag t && valen.contains(t.getAsString());
    }

    /** Una lista de como mucho {@code max} elementos que valgan cada uno lo que dice {@code cada}. */
    public static Valor lista(int max, Valor cada) {
        return (v, ex) -> {
            if (!(v instanceof ListTag l) || l.size() > max) return false;
            for (Tag t : l)
                if (!cada.vale(t, ex)) return false;
            return true;
        };
    }

    /** Un objeto guardado dentro (ver {@link Examen#pila}). */
    public static final Valor PILA = (v, ex) -> ex.pila(v);

    /** Si alguna clave propia apuntada deja que ese objeto lleve esa clave con ese valor. */
    private static boolean clavePropia(Examen ex, String clave, Tag v) {
        for (ClavePropia c : CLAVES) {
            if (!c.clave().equals(clave) || !c.objetos().test(ex.objeto())) continue;
            try {
                if (c.valor().vale(v, ex)) return true;
            } catch (RuntimeException e) {
                return false;
            }
        }
        return false;
    }

    /** Por dónde salen los paquetes del juego que devuelven a un cliente a la realidad. Solo se cambia en las pruebas. */
    public static BiConsumer<ServerPlayer, Packet<?>> salida = (j, p) -> j.connection.send(p);
    /** Cómo se le dice a un jugador por qué no se le deja algo (la clave del mensaje). Solo se cambia en las pruebas. */
    public static BiConsumer<ServerPlayer, String> aviso = (j, clave) -> j.displayClientMessage(Component.translatable(clave), true);

    /**
     * Alguien va a usar o colocar lo que lleva en esa mano (sobre un bloque, al aire o sobre una entidad).
     *
     * @param donde el bloque sobre el que lo usa y por qué cara, o null si no es sobre un bloque
     * @return false si no se le deja: entonces ya se le ha devuelto a su cliente lo que hay de verdad
     */
    public static boolean dejarUsar(ServerPlayer j, InteractionHand mano, BlockPos donde, Direction cara) {
        LimiteCreativo limite = limiteDe(j);
        if (limite == null || !j.gameMode.isCreative()) return true;
        ItemStack pila = j.getItemInHand(mano);
        if (pila.isEmpty() || permitido(limite, pila)) return true;
        // su cliente ya ha hecho como que lo colocaba: se le manda lo que hay de verdad, para que no vea un bloque fantasma
        if (donde != null) {
            Set<BlockPos> sitios = new LinkedHashSet<>();
            sitios.add(donde);
            sitios.add(donde.above());
            if (cara != null) {
                sitios.add(donde.relative(cara));
                sitios.add(donde.relative(cara).above());
            }
            for (BlockPos sitio : sitios) salida.accept(j, new ClientboundBlockUpdatePacket(j.level(), sitio));
        }
        negar(j, "panel.miscelanea.creativo.no_usar");
        return false;
    }

    static void registrar() {
        CreativoMiscelanea.registrar();
        // guardar el límite de un rango. Se contesta siempre: que se ha guardado, o por qué no
        PanelRed.alRecibir(Panel.RANGOS, "creativo", (j, b) -> {
            String id = "", motivo;
            try {
                id = b.readUtf(PanelRed.MAX_NOMBRE);
                motivo = guardarLimite(j, id, b);
            } catch (RuntimeException e) {
                motivo = ERROR + "datos";
            }
            contestar(j, id, motivo);
            Rangos.exigir(motivo == null, "no se guarda el creativo: " + motivo);
            Panel.refrescar(j.server);
        });
        // la lista entera de un rango solo se manda cuando el op abre ese rango
        PanelRed.alRecibir(Panel.RANGOS, "pedir_creativo", (j, b) -> {
            String id = b.readUtf(PanelRed.MAX_NOMBRE);
            Rango r = DatosAdmin.de(j.server).rango(id);
            Rangos.exigir(r != null, "ese rango no existe");
            LimiteCreativo l = r.creativo();
            PanelRed.enviar(j, Panel.RANGOS, "creativo", o -> {
                o.writeUtf(id);
                o.writeBoolean(l != null);
                if (l == null) return;
                o.writeInt(l.firma());
                o.writeCollection(l.pestanas(), (oo, p) -> oo.writeUtf(p));
                o.writeLongArray(bits(l));
            });
        });
    }

    /**
     * Con límite, en creativo no se usa ni se coloca lo que no se podría coger: sobre un bloque, al aire o sobre una
     * entidad. Esto llega también en el cliente, pero ahí no se decide nada.
     */
    @Mod.EventBusSubscriber(modid = com.miscelanea.Miscelanea.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class AlUsar {

        private AlUsar() {}

        @SubscribeEvent
        public static void bloque(PlayerInteractEvent.RightClickBlock e) {
            if (e.getEntity() instanceof ServerPlayer j && !dejarUsar(j, e.getHand(), e.getPos(), e.getFace())) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.FAIL);
            }
        }

        @SubscribeEvent
        public static void objeto(PlayerInteractEvent.RightClickItem e) {
            if (e.getEntity() instanceof ServerPlayer j && !dejarUsar(j, e.getHand(), null, null)) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.FAIL);
            }
        }

        @SubscribeEvent
        public static void entidad(PlayerInteractEvent.EntityInteract e) {
            if (e.getEntity() instanceof ServerPlayer j && !dejarUsar(j, e.getHand(), null, null)) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.FAIL);
            }
        }

        @SubscribeEvent
        public static void entidadEnUnPunto(PlayerInteractEvent.EntityInteractSpecific e) {
            if (e.getEntity() instanceof ServerPlayer j && !dejarUsar(j, e.getHand(), null, null)) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.FAIL);
            }
        }
    }

    /**
     * Guarda el límite que manda el panel para ese rango.
     *
     * @return null si se ha guardado, o la clave de idioma del motivo por el que no
     */
    private static String guardarLimite(ServerPlayer j, String id, FriendlyByteBuf b) {
        LimiteCreativo limite = null;
        if (b.readBoolean()) {
            int cuantas = b.readVarInt();
            if (cuantas < 0 || cuantas > MAX_PESTANAS) return ERROR + "pestanas";
            Set<String> pestanas = new LinkedHashSet<>();
            for (int i = 0; i < cuantas; i++) {
                String pestana = b.readUtf(128);
                if (!esId(pestana)) return ERROR + "pestanas";
                pestanas.add(pestana);
            }
            long[] bits = b.readLongArray();
            if (BitSet.valueOf(bits).cardinality() > MAX_OBJETOS) return ERROR + "objetos";
            limite = deBits(pestanas, bits);
            if (limite == null) return ERROR + "datos";
        }
        if (!DatosAdmin.de(j.server).limitar(id, limite)) return ERROR + "rango";
        Rango r = DatosAdmin.de(j.server).rango(id);
        Miscelanea.LOGGER.info("Panel: {} ha puesto el creativo del rango «{}» en: {}", j.getGameProfile().getName(), r.nombre(),
                limite == null ? "sin límite" : limite.pestanas().size() + " pestañas, " + limite.objetos().size() + " objetos");
        return null;
    }

    /** Le dice al panel de quien guardaba cómo ha ido: el rango y el motivo por el que no ("" si se ha guardado). */
    private static void contestar(ServerPlayer j, String rango, String motivo) {
        PanelRed.enviar(j, Panel.RANGOS, "creativo_guardado", b -> {
            b.writeUtf(rango);
            b.writeUtf(motivo == null ? "" : motivo);
        });
    }

    /** Si ese texto tiene forma de id ({@code minecraft:stone}) y un largo razonable. */
    public static boolean esId(String texto) {
        return texto != null && texto.length() <= 128 && texto.indexOf(':') > 0 && ResourceLocation.tryParse(texto) != null;
    }

    // ------------------------------------------------------------------ el límite de cada uno

    /** El límite que tiene ese jugador ahora mismo en creativo, o null si no tiene ninguno. */
    public static LimiteCreativo limiteDe(ServerPlayer j) {
        if (j.server == null || !ConfigServidor.bool(CLAVE) || Panel.esOp.test(j)) return null;
        Rango r = Rangos.de(j);
        return r == null ? null : r.creativo();
    }

    /** El id de registro de ese objeto. */
    public static String id(Item objeto) {
        return BuiltInRegistries.ITEM.getKey(objeto).toString();
    }

    /** Si ese límite deja tener esa pila: el objeto tiene que estar en la lista y sus datos tienen que ser inocuos. */
    public static boolean permitido(LimiteCreativo limite, ItemStack pila) {
        if (pila.isEmpty()) return true;
        if (!limite.objetos().contains(id(pila.getItem())) || vetado(pila)) return false;
        CompoundTag datos = pila.getTag();
        return datos == null || datosInocuos(limite, pila.getItem(), datos, 0, new int[1]);
    }

    /**
     * Un objeto guardado dentro de otro ({@code ItemStack.save}: {@code id}, {@code Count}, {@code tag} y, en un
     * contenedor, {@code Slot}): tiene que estar en la lista, no estar vetado y sus datos tienen que pasar el mismo examen.
     */
    private static boolean pilaInocua(LimiteCreativo limite, CompoundTag o, boolean conRanura, int fondo, int[] nodos) {
        if (fondo > MAX_FONDO || ++nodos[0] > MAX_NODOS) return false;
        if (!(conRanura ? soloClaves(o, "Slot", "id", "Count", "tag") : soloClaves(o, "id", "Count", "tag")) || !(o.get("id") instanceof StringTag id)
                || !entre(o.get("Count"), 1, 64) || (o.contains("Slot") && !(o.get("Slot") instanceof NumericTag))) return false;
        ResourceLocation r = ResourceLocation.tryParse(id.getAsString());
        Item dentro = r == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(r).orElse(Items.AIR);
        if (dentro == Items.AIR || !limite.objetos().contains(id(dentro))) return false;
        if (o.contains("tag") && !(o.get("tag") instanceof CompoundTag)) return false;
        ItemStack pila = new ItemStack(dentro);
        if (o.get("tag") instanceof CompoundTag suyos) {
            pila.setTag(suyos.copy());
            if (!datosInocuos(limite, dentro, suyos, fondo, nodos)) return false;
        }
        return !vetado(pila);
    }

    /**
     * Si los datos de un objeto son inocuos: todas sus claves están en la lista blanca y valen lo que tienen que valer.
     *
     * @param fondo cuántos contenedores hay por encima (un cofre dentro de un cofre...)
     * @param nodos cuánto se lleva mirado en total, para no pasar del tope con datos enormes
     */
    private static boolean datosInocuos(LimiteCreativo limite, Item objeto, CompoundTag datos, int fondo, int[] nodos) {
        if (fondo > MAX_FONDO) return false;
        for (String clave : datos.getAllKeys()) {
            if (++nodos[0] > MAX_NODOS) return false;
            Tag v = datos.get(clave);
            boolean vale = switch (clave) {
                case "Damage", "RepairCost", "HideFlags" -> v instanceof NumericTag n && n.getAsInt() >= 0;
                case "display" -> v instanceof CompoundTag c && nombreInocuo(c);
                case "Potion" -> v instanceof StringTag t && existe(BuiltInRegistries.POTION, t.getAsString());
                case "Enchantments", "StoredEnchantments" -> v instanceof ListTag l && encantamientosInocuos(l);
                case "BlockEntityTag" -> v instanceof CompoundTag c && bloqueInocuo(limite, c, fondo, nodos);
                // lo que ponen las pestañas del creativo en sus objetos
                case "Fireworks" -> v instanceof CompoundTag c && soloClaves(c, "Flight") && (!c.contains("Flight") || entre(c.get("Flight"), 0, 3));
                case "instrument" -> objeto == Items.GOAT_HORN && v instanceof StringTag t && existe(BuiltInRegistries.INSTRUMENT, t.getAsString());
                case "EntityTag" -> objeto == Items.PAINTING && v instanceof CompoundTag c && c.size() == 1 && c.get("variant") instanceof StringTag t
                        && existe(BuiltInRegistries.PAINTING_VARIANT, t.getAsString());
                case "Effects" -> objeto == Items.SUSPICIOUS_STEW && v instanceof ListTag l && estofadoInocuo(l);
                case "BlockStateTag" -> objeto == Items.LIGHT && v instanceof CompoundTag c && c.size() == 1 && c.get("level") instanceof StringTag t
                        && t.getAsString().matches("[0-9]|1[0-5]");
                default -> clavePropia(new Examen(limite, objeto, datos, fondo, nodos), clave, v);
            };
            if (!vale) return false;
        }
        return true;
    }

    /** Si ese compuesto no tiene más claves que esas. */
    private static boolean soloClaves(CompoundTag c, String... claves) {
        Set<String> valen = Set.of(claves);
        for (String clave : c.getAllKeys())
            if (!valen.contains(clave)) return false;
        return true;
    }

    /** Si ese dato es un número entre esos dos. */
    private static boolean entre(Tag dato, int min, int max) {
        return dato instanceof NumericTag n && n.getAsInt() >= min && n.getAsInt() <= max;
    }

    /** Si ese id está en ese registro del juego. */
    private static boolean existe(Registry<?> registro, String id) {
        ResourceLocation r = ResourceLocation.tryParse(id);
        return r != null && registro.containsKey(r);
    }

    /** {@code display}: nombre, descripción y color, de un tamaño razonable. */
    private static boolean nombreInocuo(CompoundTag c) {
        if (!soloClaves(c, "Name", "Lore", "color")) return false;
        if (c.contains("Name") && !(c.get("Name") instanceof StringTag t && t.getAsString().length() <= MAX_NOMBRE)) return false;
        if (c.contains("color") && !(c.get("color") instanceof NumericTag)) return false;
        if (c.contains("Lore")) {
            if (!(c.get("Lore") instanceof ListTag l) || l.size() > MAX_LINEAS) return false;
            for (Tag linea : l)
                if (!(linea instanceof StringTag t && t.getAsString().length() <= MAX_NOMBRE)) return false;
        }
        return true;
    }

    /** Encantamientos que existen, cada uno con un nivel entre 1 y su máximo. */
    private static boolean encantamientosInocuos(ListTag l) {
        if (l.size() > MAX_ENCANTAMIENTOS) return false;
        for (Tag t : l) {
            if (!(t instanceof CompoundTag c) || !soloClaves(c, "id", "lvl") || !(c.get("id") instanceof StringTag id)) return false;
            ResourceLocation r = ResourceLocation.tryParse(id.getAsString());
            Enchantment e = r == null ? null : BuiltInRegistries.ENCHANTMENT.getOptional(r).orElse(null);
            if (e == null || !entre(c.get("lvl"), 1, e.getMaxLevel())) return false;
        }
        return true;
    }

    /** Los efectos que dan las flores de vanilla en un estofado sospechoso (los únicos que puede llevar uno del creativo de rango). */
    private static Set<Integer> efectosDeFlores;

    private static Set<Integer> efectosDeFlores() {
        if (efectosDeFlores == null) {
            Set<Integer> s = new java.util.HashSet<>();
            for (MobEffect e : new MobEffect[]{MobEffects.SATURATION, MobEffects.NIGHT_VISION, MobEffects.FIRE_RESISTANCE, MobEffects.BLINDNESS,
                    MobEffects.WEAKNESS, MobEffects.REGENERATION, MobEffects.JUMP, MobEffects.POISON, MobEffects.WITHER})
                s.add(MobEffect.getId(e));
            efectosDeFlores = Set.copyOf(s);
        }
        return efectosDeFlores;
    }

    /** El efecto de un estofado sospechoso: solo los de las flores de vanilla, cortos. */
    private static boolean estofadoInocuo(ListTag l) {
        if (l.size() > 4) return false;
        for (Tag t : l)
            if (!(t instanceof CompoundTag c) || !soloClaves(c, "EffectId", "EffectDuration") || !(c.get("EffectId") instanceof NumericTag id)
                    || !efectosDeFlores().contains(id.getAsInt())
                    || (c.contains("EffectDuration") && !entre(c.get("EffectDuration"), 0, MAX_ESTOFADO))) return false;
        return true;
    }

    /** {@code BlockEntityTag}: solo lo que lleva dentro un contenedor (objeto a objeto) o los dibujos de un estandarte. */
    private static boolean bloqueInocuo(LimiteCreativo limite, CompoundTag c, int fondo, int[] nodos) {
        if (!soloClaves(c, "id", "Items", "Patterns")) return false;
        if (c.contains("id") && !(c.get("id") instanceof StringTag)) return false;
        if (c.contains("Patterns")) {
            if (!(c.get("Patterns") instanceof ListTag l) || l.size() > MAX_DIBUJOS) return false;
            for (Tag t : l)
                if (!(t instanceof CompoundTag p) || !soloClaves(p, "Pattern", "Color") || !(p.get("Pattern") instanceof StringTag s && s.getAsString().length() <= 16)
                        || !entre(p.get("Color"), 0, 15)) return false;
        }
        if (c.contains("Items")) {
            if (!(c.get("Items") instanceof ListTag l) || l.size() > MAX_DENTRO) return false;
            for (Tag t : l)
                if (!(t instanceof CompoundTag o) || !pilaInocua(limite, o, true, fondo + 1, nodos)) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ lo que llega de un cliente en creativo

    /**
     * Un cliente en creativo dice «en esta ranura hay esto» (o, con una ranura negativa, «tiro esto al suelo»).
     *
     * @return false si no se le deja: entonces no se aplica y ya se le ha mandado su inventario de verdad
     */
    public static boolean dejarPoner(ServerPlayer j, int ranura, ItemStack pila) {
        LimiteCreativo limite = limiteDe(j);
        if (limite == null || !j.gameMode.isCreative()) return true;
        boolean enInventario = ranura >= 1 && ranura <= 45, tirar = ranura < 0;
        // lo que el juego va a ignorar de todas formas no cuenta para nada
        if (!enInventario && !tirar) return true;
        if (!pila.isEmpty() && (pila.getDamageValue() < 0 || pila.getCount() > 64 || !pila.isItemEnabled(j.level().enabledFeatures()))) return true;

        // «copia lo que hay dentro del bloque que está en x, y, z» (Ctrl + clic central): el juego rellenaría el objeto
        // después de mirarlo aquí, con lo que haya en ese cofre. Con límite, no.
        CompoundTag bloque = pila.getTagElement("BlockEntityTag");
        if (bloque != null && bloque.contains("x") && bloque.contains("y") && bloque.contains("z")) {
            negar(j, "panel.miscelanea.creativo.no_copiar");
            return false;
        }

        ItemStack antes = enInventario ? j.inventoryMenu.getSlot(ranura).getItem() : ItemStack.EMPTY;
        boolean mismo = !antes.isEmpty() && ItemStack.isSameItemSameTags(antes, pila);
        List<ItemStack> apuntes = APUNTES.computeIfAbsent(j.getUUID(), u -> new ArrayList<>());
        if (!pila.isEmpty() && !permitido(limite, pila)) {
            // no está en su lista: solo vale si ya era suyo (lo que ya había en la ranura, o lo que quitó de otra)
            int faltan = pila.getCount() - (mismo ? antes.getCount() : 0);
            if (faltan > 0 && !gastar(apuntes, pila, faltan)) {
                negar(j, NO_PERMITIDO);
                return false;
            }
        }
        // lo que deja de estar en la ranura y no podría volver a sacar queda apuntado, para que pueda recolocarlo
        if (!antes.isEmpty() && !permitido(limite, antes)) {
            int sobran = antes.getCount() - (mismo ? pila.getCount() : 0);
            if (sobran > 0) {
                apuntes.add(antes.copyWithCount(sobran));
                while (apuntes.size() > MAX_APUNTES) apuntes.remove(0);
            }
        }
        return true;
    }

    /** Quita de los apuntes esa cantidad de ese objeto exacto, si la hay entera. */
    private static boolean gastar(List<ItemStack> apuntes, ItemStack pila, int cuantos) {
        int hay = 0;
        for (ItemStack a : apuntes)
            if (ItemStack.isSameItemSameTags(a, pila)) hay += a.getCount();
        if (hay < cuantos) return false;
        for (int i = apuntes.size() - 1; i >= 0 && cuantos > 0; i--) {
            ItemStack a = apuntes.get(i);
            if (!ItemStack.isSameItemSameTags(a, pila)) continue;
            int quita = Math.min(cuantos, a.getCount());
            cuantos -= quita;
            if (quita == a.getCount()) apuntes.remove(i);
            else a.shrink(quita);
        }
        return true;
    }

    /**
     * Un clic en un cofre (o cualquier otro contenedor) de alguien en creativo. Lo único que se corta es clonar: el
     * clic central sobre un objeto y el arrastre con el botón central, que en creativo dan una pila entera de la nada.
     *
     * @return false si no se le deja
     */
    public static boolean dejarClonar(ServerPlayer j, int contenedor, ClickType clic, int ranura, int boton) {
        if (clic != ClickType.CLONE && clic != ClickType.QUICK_CRAFT) return true;
        LimiteCreativo limite = limiteDe(j);
        if (limite == null || !j.getAbilities().instabuild) return true;
        AbstractContainerMenu menu = j.containerMenu;
        if (menu.containerId != contenedor) return true;
        ItemStack pila;
        if (clic == ClickType.CLONE) {
            if (ranura < 0 || ranura >= menu.slots.size()) return true;
            pila = menu.getSlot(ranura).getItem();
        } else {
            if (AbstractContainerMenu.getQuickcraftType(boton) != 2) return true;
            pila = menu.getCarried();
        }
        if (permitido(limite, pila)) return true;
        negar(j, NO_PERMITIDO);
        return false;
    }

    /** No se le deja: su cliente vuelve a ver lo que tiene de verdad, y se le dice por qué (cada motivo, una vez por segundo como mucho). */
    private static void negar(ServerPlayer j, String clave) {
        j.inventoryMenu.sendAllDataToRemote();
        if (j.containerMenu != j.inventoryMenu) j.containerMenu.sendAllDataToRemote();
        int ahora = j.server.getTickCount();
        Integer antes = AVISADO.computeIfAbsent(j.getUUID(), u -> new HashMap<>()).put(clave, ahora);
        if (antes != null && ahora - antes >= 0 && ahora - antes < 20) return;
        aviso.accept(j, clave);
        Miscelanea.LOGGER.info("Creativo: a {} no se le deja algo que su rango no permite ({})", j.getGameProfile().getName(), clave);
    }

    static void olvidar(UUID jugador) {
        APUNTES.remove(jugador);
        AVISADO.remove(jugador);
    }

    static void vaciar() {
        APUNTES.clear();
        AVISADO.clear();
    }

    // ------------------------------------------------------------------ por la red: un bit por objeto

    /**
     * El límite como lo ve la red: un bit por cada objeto del juego (por su número de registro, que cliente y
     * servidor comparten), encendido si está permitido. Así toda la lista ocupa unos cientos de bytes.
     */
    public static long[] bits(LimiteCreativo limite) {
        synchronized (BITS) {
            return BITS.computeIfAbsent(limite, l -> {
                BitSet b = new BitSet();
                for (String id : l.objetos()) {
                    ResourceLocation r = ResourceLocation.tryParse(id);
                    Item objeto = r == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(r).orElse(Items.AIR);
                    if (objeto != Items.AIR) b.set(BuiltInRegistries.ITEM.getId(objeto));
                }
                return b.toLongArray();
            });
        }
    }

    /** Los objetos que hay encendidos en esos bits. Los que no existan se saltan. */
    public static Set<Item> objetos(long[] bits) {
        Set<Item> l = new LinkedHashSet<>();
        BitSet b = BitSet.valueOf(bits);
        int total = BuiltInRegistries.ITEM.size();
        for (int i = b.nextSetBit(0); i >= 0 && i < total; i = b.nextSetBit(i + 1)) {
            Item objeto = BuiltInRegistries.ITEM.byId(i);
            if (objeto != Items.AIR) l.add(objeto);
        }
        return l;
    }

    /** Los bits de esos objetos. */
    public static long[] bits(Collection<Item> objetos) {
        BitSet b = new BitSet();
        for (Item objeto : objetos)
            if (objeto != Items.AIR) b.set(BuiltInRegistries.ITEM.getId(objeto));
        return b.toLongArray();
    }

    /** El límite que describe lo que manda un cliente, o null si no vale (bits de más, demasiados objetos, pestañas raras). */
    public static LimiteCreativo deBits(Set<String> pestanas, long[] bits) {
        if (pestanas.size() > MAX_PESTANAS) return null;
        for (String p : pestanas)
            if (!esId(p)) return null;
        BitSet b = BitSet.valueOf(bits);
        if (b.length() > BuiltInRegistries.ITEM.size() || b.cardinality() > MAX_OBJETOS) return null;
        Set<String> ids = new LinkedHashSet<>();
        for (Item objeto : objetos(bits)) ids.add(id(objeto));
        return new LimiteCreativo(Set.copyOf(pestanas), Set.copyOf(ids));
    }
}
