package com.miscelanea.pociones;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.brewing.PotionMixRecipe;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Las pociones que vienen de Nova 3 (tandas 1 y 3, sin miedo, sedante ni estática, que se quedan las de Miscelánea):
 * el registro común de todas, sus recetas del soporte, su configuración y los ganchos con lo demás del mod.
 *
 * <p><b>Para añadir una poción:</b> una línea {@code registrar(new Pocion(...))} aquí, lo que hace en
 * {@link TicPociones} (servidor) y, si los demás tienen que verla, {@code .seVe()} y su dibujo en el cliente
 * ({@code client.pociones}) leyendo {@link EstadoPociones#tiene}. Con eso ya tiene botellas, interruptor, comando
 * ({@code /miscelanea pocion}) y, si lleva {@code .receta(...)}, receta.
 *
 * <p><b>Las «solo admins»</b> no tienen receta (así no salen en los tratos de los aldeanos ni de ningún otro sitio) y
 * {@link #vetadaEnCreativo} dice que no se pueden coger con el creativo limitado de un rango (lo usará el panel de
 * admins, {@code nova-panel-1}).
 *
 * <p>Los ids de los efectos y de las botellas que ya tenía Miscelánea se conservan (quien tenía el efecto o una botella
 * guardada lo sigue teniendo): cupido y enemigo con {@code long_}/{@code strong_}, las demás con {@code _largo}.
 */
public final class Pociones {

    private Pociones() {}

    public static final DeferredRegister<MobEffect> EFECTOS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, Miscelanea.MOD_ID);
    public static final DeferredRegister<Potion> BOTELLAS = DeferredRegister.create(ForgeRegistries.POTIONS, Miscelanea.MOD_ID);
    public static final DeferredRegister<SoundEvent> SONIDOS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Miscelanea.MOD_ID);

    private static final List<Pocion> TODAS = new ArrayList<>();
    private static Map<MobEffect, Pocion> porEfecto;
    /** Los ids ({@code miscelanea:espejismo}) de las botellas solo para admins. */
    private static final Set<String> DE_ADMIN = new HashSet<>();
    /** Las marcas que caben en el estado que se reparte (los 8 bits bajos son el tamaño y el 30, el modo). */
    public static final int MAX_MARCAS = 22;
    private static int marcas;

    public static final int SEGUNDO = 20, MINUTO = 60 * SEGUNDO;

    // ------------------------------------------------------------------ del cuerpo
    public static final Pocion GIGANTE = registrar(new Pocion("gigante", MobEffectCategory.BENEFICIAL, 0xE0892E)
            .fuerte(90 * SEGUNDO).receta(() -> Potions.AWKWARD, () -> Items.RED_MUSHROOM));
    public static final Pocion ENANO = registrar(new Pocion("enano", MobEffectCategory.NEUTRAL, 0x6FBF5A)
            .fuerte(90 * SEGUNDO).receta(() -> Potions.AWKWARD, () -> Items.BROWN_MUSHROOM));
    public static final Pocion ESPEJISMO = registrar(new Pocion("espejismo", MobEffectCategory.NEUTRAL, 0x9C6BFF)
            .seVe().soloAdmin());
    public static final Pocion ECOLOCALIZACION = registrar(new Pocion("ecolocalizacion", MobEffectCategory.NEUTRAL, 0x3FA9E0)
            .dura(90 * SEGUNDO, 4 * MINUTO).receta(() -> Potions.AWKWARD, () -> Items.ECHO_SHARD));
    public static final Pocion SED_DE_SANGRE = registrar(new Pocion("sed_de_sangre", MobEffectCategory.BENEFICIAL, 0xB0121B)
            .dura(30 * SEGUNDO, 90 * SEGUNDO).soloAdmin());
    /**
     * Silent Hill: dañina (como en Miscelánea). Se ve (se contagia la niebla a los jugadores de alrededor) solo si es un
     * jugador, con PvP y sin vanish ({@link EstadoPociones#marcasDe}).
     */
    public static final Pocion NIEBLA_VIVIENTE = registrar(new Pocion("niebla_viviente", MobEffectCategory.HARMFUL, 0x9E9A93)
            .seVe().receta(() -> Potions.AWKWARD, () -> Items.INK_SAC));
    // ------------------------------------------------------------------ amor
    public static final Pocion CUPIDO = registrar(new Pocion("cupido", MobEffectCategory.NEUTRAL, 0xFF6FA8)
            .fuerte(90 * SEGUNDO).ids("long_cupido", "strong_cupido").receta(() -> Potions.AWKWARD, () -> Items.PINK_PETALS));
    public static final Pocion ENEMIGO = registrar(new Pocion("enemigo", MobEffectCategory.HARMFUL, 0x6E1A2A)
            .dura(MINUTO, 2 * MINUTO).fuerte(30 * SEGUNDO).ids("long_enemigo", "strong_enemigo"));
    // ------------------------------------------------------------------ movimiento
    public static final Pocion REBOTE = registrar(new Pocion("rebote", MobEffectCategory.BENEFICIAL, 0x8BE05A)
            .receta(() -> Potions.AWKWARD, () -> Items.SLIME_BALL));
    public static final Pocion LUNA = registrar(new Pocion("luna", MobEffectCategory.BENEFICIAL, 0xE6E1C0)
            .receta(() -> Potions.AWKWARD, () -> Items.CALCITE));
    public static final Pocion PIES_DE_HIELO = registrar(new Pocion("pies_de_hielo", MobEffectCategory.BENEFICIAL, 0x9FE3FF)
            .fuerte(90 * SEGUNDO).receta(() -> Potions.AWKWARD, () -> Items.PACKED_ICE));
    public static final Pocion BURBUJA = registrar(new Pocion("burbuja", MobEffectCategory.NEUTRAL, 0x7FD8F0)
            .dura(45 * SEGUNDO, 90 * SEGUNDO).seVe().receta(() -> Potions.AWKWARD, () -> Items.SEA_PICKLE));
    // ------------------------------------------------------------------ rarezas (lo que hacen, en Rarezas)
    public static final Pocion FANTASMA = registrar(new Pocion("fantasma", MobEffectCategory.BENEFICIAL, 0xBFE8FF)
            .dura(MINUTO, 3 * MINUTO).seVe().soloAdmin());
    public static final Pocion MAREO = registrar(new Pocion("mareo", MobEffectCategory.HARMFUL, 0xB7D35A)
            .dura(30 * SEGUNDO, 90 * SEGUNDO).fuerte(30 * SEGUNDO).receta(() -> Potions.AWKWARD, () -> Items.POISONOUS_POTATO));
    /** Sobre todo arrojadiza, para bromas: se hace corrompiendo el mareo (y la broma «poción de controles» la lanza). */
    public static final Pocion CONTROLES_CAMBIADOS = registrar(new Pocion("controles_cambiados", MobEffectCategory.HARMFUL, 0x8FE22B)
            .dura(20 * SEGUNDO, MINUTO));
    // ------------------------------------------------------------------ rol y escondite
    public static final Pocion CAMALEON = registrar(new Pocion("camaleon", MobEffectCategory.BENEFICIAL, 0x5FAF6A)
            .dura(45 * SEGUNDO, 2 * MINUTO).seVe().soloAdmin());
    public static final Pocion HUELLAS = registrar(new Pocion("huellas", MobEffectCategory.NEUTRAL, 0x8B6A4A)
            .dura(3 * MINUTO, 8 * MINUTO).seVe().receta(() -> Potions.AWKWARD, () -> Items.MUD));
    public static final Pocion IMAN = registrar(new Pocion("iman", MobEffectCategory.BENEFICIAL, 0xC8383A)
            .fuerte(90 * SEGUNDO).receta(() -> Potions.AWKWARD, () -> Items.RAW_IRON));
    // ------------------------------------------------------------------ de pantalla (solo las dibuja el cliente de quien la toma)
    /** Sepia; la fuerte, en blanco y negro. */
    public static final Pocion SEPIA = registrar(new Pocion("sepia", MobEffectCategory.NEUTRAL, 0xA67C52)
            .dura(3 * MINUTO, 8 * MINUTO).fuerte(3 * MINUTO).receta(() -> Potions.AWKWARD, () -> Items.BROWN_DYE));
    public static final Pocion VISION_TERMICA = registrar(new Pocion("vision_termica", MobEffectCategory.BENEFICIAL, 0xFF7A1A)
            .dura(30 * SEGUNDO, MINUTO).soloAdmin());
    public static final Pocion CIEGO_AL_COLOR = registrar(new Pocion("ciego_al_color", MobEffectCategory.NEUTRAL, 0x8E9AAF)
            .dura(2 * MINUTO, 5 * MINUTO).receta(() -> Potions.AWKWARD, () -> Items.LIGHT_GRAY_DYE));

    // ------------------------------------------------------------------ sonidos
    public static final RegistryObject<SoundEvent> PALMADA = sonido("pociones_palmada");
    public static final RegistryObject<SoundEvent> POMPA = sonido("pociones_pompa");
    public static final RegistryObject<SoundEvent> PISOTON = sonido("pociones_pisoton");
    /** El golpe de música de la sed de sangre y la sirena lejana de la niebla viviente (los de Miscelánea). */
    public static final RegistryObject<SoundEvent> BERSERK = sonido("pociones_berserk");
    public static final RegistryObject<SoundEvent> SIRENA = sonido("pociones_sirena");

    // ------------------------------------------------------------------ topes contra jugadores
    public static final String TOPE_SED = "pociones.sed_de_sangre.tope_jugadores", TOPE_ENEMIGO = "pociones.enemigo.tope_jugadores",
            TOPE_PISOTON = "pociones.pisoton.tope_jugadores";
    /** Térmica y camaleón (ventajas de PvP): lo más que pueden durar. */
    public static final String MAX_TERMICA = "pociones.vision_termica.segundos_max", MAX_CAMALEON = "pociones.camaleon.segundos_max";

    // ------------------------------------------------------------------ ganchos con el panel de admins (nova-panel-1)
    /**
     * Si ese jugador está en vanish. Lo pondrá el panel de admins ({@code nova-panel-1}); hasta entonces, nadie. Un admin
     * en vanish no cuenta para cupido, enemigo, estática ni pisotón, no se disfraza con el espejismo y nadie se disfraza
     * de él.
     */
    public static Predicate<ServerPlayer> enVanish = j -> false;
    /**
     * Si ese jugador es admin (nadie se disfraza de un admin con el espejismo). Hasta que llegue el panel, los op (nivel
     * 2); el panel lo cambiará por «op o con un rango que da alguna sección».
     */
    public static Predicate<ServerPlayer> esAdmin = j -> j.server != null && j.server.getProfilePermissions(j.getGameProfile()) >= 2;

    private static Pocion registrar(Pocion p) {
        p.efecto = EFECTOS.register(p.id, () -> efecto(p));
        p.normal = botella(p.idNormal, p, p.corta, 0);
        p.pocionLarga = botella(p.idLarga, p, p.larga, 0);
        if (p.fuerte > 0) p.pocionFuerte = botella(p.idFuerte, p, p.fuerte, 1);
        if (p.seVe) {
            if (marcas >= MAX_MARCAS) throw new IllegalStateException("no caben más pociones que se vean: " + p.id);
            p.bit = marcas++;
        }
        TODAS.add(p);
        return p;
    }

    private static MobEffect efecto(Pocion p) {
        EfectoPocion e = new EfectoPocion(p.categoria, p.color);
        // sed de sangre: a puño limpio, golpes muy fuertes y más rápidos (lo demás, en Golpes)
        if (p.id.equals("sed_de_sangre")) {
            e.addAttributeModifier(Attributes.ATTACK_DAMAGE, "5d0e3c1a-7a52-4f1e-9b4c-2a6d8e0f1b37", Golpes.ATAQUE_SED,
                    AttributeModifier.Operation.ADDITION);
            // el id de siempre de Miscelánea (si no, un efecto guardado con el viejo dejaría el modificador puesto)
            e.addAttributeModifier(Attributes.ATTACK_SPEED, "7c1f6a52-3d2e-4b7a-9c1d-5e8f0a2b4c6d", 1.0D,
                    AttributeModifier.Operation.MULTIPLY_TOTAL);
        }
        return e;
    }

    /** Registra una botella. El nombre (para los idiomas) es el de la poción: la larga y la fuerte se llaman igual. */
    private static RegistryObject<Potion> botella(String id, Pocion p, int tics, int nivel) {
        if (p.soloAdmin) DE_ADMIN.add(new ResourceLocation(Miscelanea.MOD_ID, id).toString());
        return BOTELLAS.register(id, () -> new Potion(p.id, p.instancia(tics, nivel)));
    }

    private static RegistryObject<SoundEvent> sonido(String n) {
        return SONIDOS.register(n, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(Miscelanea.MOD_ID, n)));
    }

    /** Desde el constructor del mod. */
    public static void registrar(IEventBus modBus) {
        EFECTOS.register(modBus);
        BOTELLAS.register(modBus);
        SONIDOS.register(modBus);
        modBus.addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(() -> {
            recetas();
            Tamanos.elegirModo();
        }));
    }

    /** Las claves de configuración (las llama {@link ConfigServidor} al construir el archivo). */
    public static void definirClaves(ForgeConfigSpec.Builder b) {
        for (Pocion p : TODAS)
            ConfigServidor.definirBool(b, p.clave(), true, "Poción de " + p.id.replace('_', ' ')
                    + ": si está apagada nadie puede tener su efecto (se le quita a quien lo tenga).");
        ConfigServidor.definirEntero(b, TOPE_SED, 10, 0, 1000,
                "Sed de sangre: daño máximo de cada puñetazo a otro jugador (medios corazones; 0 = no hace daño a jugadores).");
        ConfigServidor.definirEntero(b, TOPE_ENEMIGO, 2, 0, 100,
                "Enemigo: daño máximo por segundo que se hacen dos jugadores con enemigo (medios corazones).");
        ConfigServidor.definirEntero(b, TOPE_PISOTON, 4, 0, 100,
                "Gigante: daño máximo del pisotón a cada jugador (medios corazones).");
        ConfigServidor.definirEntero(b, MAX_TERMICA, 60, 1, 3600,
                "Visión térmica: lo más que puede durar, en segundos (una más larga se recorta).");
        ConfigServidor.definirEntero(b, MAX_CAMALEON, 120, 1, 3600,
                "Camaleón: lo más que puede durar, en segundos (una más larga se recorta).");
        ConfigServidor.definirBool(b, Tamanos.USAR_PEHKUI, true,
                "Gigante y enano: si Pehkui está instalado, el tamaño va por su escala (si no, o con esto apagado, por la propia del mod). Se mira solo al arrancar el servidor: cambiarlo en marcha no hace nada hasta reiniciar.");
    }

    // ------------------------------------------------------------------ recetas

    /** Las recetas del soporte de pociones que se han apuntado (de, ingrediente, a), para las pruebas. */
    private static final List<PotionMixRecipe> RECETAS = new ArrayList<>();

    /** Las recetas del soporte de pociones (tabla en el README). Redstone alarga y piedra luminosa potencia. */
    private static void recetas() {
        if (!RECETAS.isEmpty()) return;
        for (Pocion p : TODAS) {
            if (p.soloAdmin) continue;
            if (p.base != null) mezcla(p.base.get(), p.ingrediente.get(), p.normal());
            mezcla(p.normal(), Items.REDSTONE, p.larga());
            if (p.fuerte() != null) mezcla(p.normal(), Items.GLOWSTONE_DUST, p.fuerte());
        }
        // corromper con ojo de araña fermentado, como en vanilla: gigante → enano, cupido → enemigo, mareo → controles
        corromper(GIGANTE, ENANO);
        corromper(CUPIDO, ENEMIGO);
        corromper(MAREO, CONTROLES_CAMBIADOS);
    }

    private static void corromper(Pocion de, Pocion a) {
        mezcla(de.normal(), Items.FERMENTED_SPIDER_EYE, a.normal());
        mezcla(de.larga(), Items.FERMENTED_SPIDER_EYE, a.larga());
        if (de.fuerte() != null && a.fuerte() != null) mezcla(de.fuerte(), Items.FERMENTED_SPIDER_EYE, a.fuerte());
    }

    private static void mezcla(Potion de, Item ingrediente, Potion a) {
        PotionMixRecipe r = new PotionMixRecipe(de, ingrediente, a);
        RECETAS.add(r);
        BrewingRecipeRegistry.addRecipe(r);
    }

    /** Las recetas apuntadas (para las pruebas). */
    public static List<PotionMixRecipe> recetasApuntadas() {
        return Collections.unmodifiableList(RECETAS);
    }

    // ------------------------------------------------------------------ consultas

    /** Todas, en el orden en que se apuntaron. */
    public static List<Pocion> todas() {
        return Collections.unmodifiableList(TODAS);
    }

    /** La poción de ese efecto, o null si no es de estas. */
    public static Pocion de(MobEffect efecto) {
        Map<MobEffect, Pocion> m = porEfecto;
        if (m == null) {
            m = new IdentityHashMap<>();
            for (Pocion p : TODAS) m.put(p.efecto(), p);
            porEfecto = m;
        }
        return m.get(efecto);
    }

    /** La poción con ese id ({@code gigante}), o null. */
    public static Pocion porId(String id) {
        for (Pocion p : TODAS)
            if (p.id.equals(id)) return p;
        return null;
    }

    /** Si ese jugador está en vanish (y no cuenta para nada). */
    public static boolean vanish(LivingEntity e) {
        return e instanceof ServerPlayer j && enVanish.test(j);
    }

    /**
     * PvP: si no se le puede poner ese efecto a ese jugador porque se lo echa otro jugador (con una arrojadiza, una nube,
     * una flecha o lo que sea suyo) y el servidor no tiene PvP. Solo los que no son buenos (los molestos y los dañinos:
     * mareo, controles cambiados, enemigo, enano, ecolocalización...). Lo de uno mismo vale siempre.
     */
    public static boolean vetadaPorPvp(LivingEntity objetivo, MobEffectInstance efecto, Entity fuente) {
        if (!(objetivo instanceof Player) || fuente == null || objetivo.level().isClientSide) return false;
        Pocion p = de(efecto.getEffect());
        if (p == null || p.categoria == MobEffectCategory.BENEFICIAL) return false;
        Entity quien = fuente;
        for (int i = 0; i < 4 && quien instanceof TraceableEntity t; i++) {
            Entity dueno = t.getOwner();
            if (dueno == null || dueno == quien) break;
            quien = dueno;
        }
        if (!(quien instanceof Player) || quien == objetivo) return false;
        MinecraftServer servidor = objetivo.getServer();
        return servidor != null && !servidor.isPvpAllowed();
    }

    /** Si esa botella ({@code miscelanea:espejismo_largo}) es solo para admins. */
    public static boolean deAdmin(String idBotella) {
        ResourceLocation r = ResourceLocation.tryParse(idBotella);
        return r != null && DE_ADMIN.contains(r.toString());
    }

    /**
     * Gancho para el creativo limitado de los rangos ({@code nova-panel-1}): si ese objeto lleva una poción solo de admin,
     * sea en botella, arrojadiza, persistente o flecha (su {@code Potion} o sus efectos sueltos) o en un estofado
     * sospechoso (sus {@code Effects}). Así no se cuela ninguna por ningún camino.
     */
    public static boolean vetadaEnCreativo(ItemStack pila) {
        CompoundTag t = pila.getTag();
        if (t == null) return false;
        if (t.contains("Potion", Tag.TAG_STRING) && deAdmin(t.getString("Potion"))) return true;
        for (MobEffectInstance i : PotionUtils.getCustomEffects(t))
            if (efectoDeAdmin(i.getEffect())) return true;
        if (t.contains("Effects", Tag.TAG_LIST)) {
            ListTag l = t.getList("Effects", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                MobEffect m = MobEffect.byId(l.getCompound(i).getInt("EffectId"));
                if (m != null && efectoDeAdmin(m)) return true;
            }
        }
        return false;
    }

    private static boolean efectoDeAdmin(MobEffect m) {
        Pocion p = de(m);
        return p != null && p.soloAdmin;
    }
}
