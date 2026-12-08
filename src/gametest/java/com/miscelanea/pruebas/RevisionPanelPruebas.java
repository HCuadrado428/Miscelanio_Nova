package com.miscelanea.pruebas;

import com.mojang.authlib.GameProfile;
import com.miscelanea.Miscelanea;
import com.miscelanea.admin.Creativo;
import com.miscelanea.admin.DatosAdmin;
import com.miscelanea.admin.LimiteCreativo;
import com.miscelanea.admin.Panel;
import com.miscelanea.admin.Rango;
import com.miscelanea.admin.Vanish;
import com.miscelanea.armasfuego.comun.ArmaFuegoItem;
import com.miscelanea.armasfuego.oeste.EstucheViolinItem;
import com.miscelanea.armasfuego.pistola.Carga;
import com.miscelanea.armasfuego.pistola.Tambor;
import com.miscelanea.base.DatosGuardados;
import com.miscelanea.laser.Laser;
import com.miscelanea.laser.LaserRegistro;
import com.miscelanea.ranking.Ranking;
import com.miscelanea.registry.ModItems;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * La revisión del panel de admins en Miscelánea: los vetos y las claves propias del creativo con objetos de verdad de
 * Miscelánea, el vanish en el móvil viejo y en lo que el juego anuncia (por los caminos de verdad de Forge: anunciar a
 * todos, morir, logros, {@code /list}, autocompletar), clonar por la conexión, usar sobre una entidad, el ranking, la
 * consulta del servidor, la configuración de prueba y el archivo de rangos roto.
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class RevisionPanelPruebas {

    private static void comprobar(boolean condicion, String mensaje) {
        if (!condicion) throw new GameTestAssertException(mensaje);
    }

    private static GameProfile perfil(String nombre) {
        return new GameProfile(UUID.nameUUIDFromBytes(("revision_" + nombre).getBytes()), nombre);
    }

    /** Un jugador de mentira que apunta los mensajes del chat que le llegan. */
    static final class Oyente extends FakePlayer {
        final List<Component> oido = new ArrayList<>();

        Oyente(ServerLevel l, GameProfile p) {
            super(l, p);
        }

        @Override
        public void sendSystemMessage(Component mensaje, boolean barra) {
            oido.add(mensaje);
        }

        boolean oyo(String clave) {
            for (Component c : oido)
                if (tiene(c, clave)) return true;
            return false;
        }
    }

    /**
     * Un jugador de verdad (no de mentira) con una conexión que no va a ningún sitio: los de Forge no mueren
     * ({@code die} no hace nada) ni atienden los paquetes ({@code handleContainerClick} tampoco).
     */
    static final class Mortal extends ServerPlayer {
        final List<Component> oido = new ArrayList<>();

        Mortal(ServerLevel l, GameProfile p) {
            super(l.getServer(), l, p);
            new ServerGamePacketListenerImpl(l.getServer(), new Connection(PacketFlow.SERVERBOUND), this);
        }

        @Override
        public void sendSystemMessage(Component mensaje, boolean barra) {
            oido.add(mensaje);
        }

        boolean oyo(String clave) {
            for (Component c : oido)
                if (tiene(c, clave)) return true;
            return false;
        }
    }

    private static Oyente oyente(GameTestHelper h, String nombre) {
        Oyente j = new Oyente(h.getLevel(), perfil(nombre));
        Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1, 2, 1)));
        j.setPos(c.x, c.y, c.z);
        return j;
    }

    private static Mortal mortal(GameTestHelper h, String nombre) {
        Mortal j = new Mortal(h.getLevel(), perfil(nombre));
        Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 2)));
        j.setPos(c.x, c.y, c.z);
        return j;
    }

    /** Si ese mensaje (o algo de dentro) es el texto de esa clave. */
    static boolean tiene(Component c, String clave) {
        if (c.getContents() instanceof TranslatableContents t) {
            if (t.getKey().equals(clave)) return true;
            for (Object o : t.getArgs())
                if (o instanceof Component dentro && tiene(dentro, clave)) return true;
        }
        for (Component hijo : c.getSiblings())
            if (tiene(hijo, clave)) return true;
        return false;
    }

    /** La lista de conectados de verdad ({@code getPlayers()} la da sin poder cambiarla). */
    @SuppressWarnings("unchecked")
    private static List<ServerPlayer> jugadores(PlayerList lista) {
        try {
            Field f = PlayerList.class.getDeclaredField("players");
            f.setAccessible(true);
            return (List<ServerPlayer>) f.get(lista);
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("no se llega a la lista de conectados: " + e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayer> porUuid(PlayerList lista) {
        try {
            Field f = PlayerList.class.getDeclaredField("playersByUUID");
            f.setAccessible(true);
            return (Map<UUID, ServerPlayer>) f.get(lista);
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("no se llega a la lista de conectados: " + e);
        }
    }

    /**
     * Hace la prueba con esos jugadores «conectados» de verdad (en la lista de jugadores del servidor, para que les
     * lleguen los anuncios del juego), con esos como op y esos en vanish, y lo deja todo como estaba.
     */
    private static void conectados(GameTestHelper h, Collection<ServerPlayer> js, Set<ServerPlayer> ops, Set<ServerPlayer> enVanish, Runnable prueba) {
        MinecraftServer s = h.getLevel().getServer();
        PlayerList pl = s.getPlayerList();
        List<ServerPlayer> lista = jugadores(pl);
        Map<UUID, ServerPlayer> mapa = porUuid(pl);
        Predicate<ServerPlayer> esOp = Panel.esOp;
        Vanish.Listado listado = Vanish.salidaListado;
        DatosAdmin d = DatosAdmin.de(s);
        List<ServerPlayer> puestos = new ArrayList<>();
        Panel.esOp = j -> ops.contains(j);
        Vanish.salidaListado = (a, de, visible) -> {};
        try {
            for (ServerPlayer j : js)
                if (!lista.contains(j)) {
                    lista.add(j);
                    mapa.put(j.getUUID(), j);
                    puestos.add(j);
                }
            for (ServerPlayer j : enVanish) d.vanish(j.getUUID(), true);
            prueba.run();
        } finally {
            Vanish.dejarDeCallar();
            for (ServerPlayer j : js) d.vanish(j.getUUID(), false);
            Vanish.actualizar(List.copyOf(lista));
            lista.removeAll(puestos);
            for (ServerPlayer j : puestos) mapa.remove(j.getUUID());
            Panel.esOp = esOp;
            Vanish.salidaListado = listado;
        }
    }

    private static LimiteCreativo limite(Item... objetos) {
        Set<String> ids = new java.util.LinkedHashSet<>();
        for (Item o : objetos) ids.add(Creativo.id(o));
        return new LimiteCreativo(Set.of(), Set.copyOf(ids));
    }

    private static ItemStack con(ItemStack p, String clave, net.minecraft.nbt.Tag valor) {
        p.getOrCreateTag().put(clave, valor);
        return p;
    }

    // ------------------------------------------------------------------ el creativo limitado con objetos de Miscelánea

    /** Las pociones de admin de Miscelánea no se cuelan por ningún camino; las demás, sí se cogen. */
    @GameTest(template = Pruebas.VACIA)
    public static void creativoSinPocionesDeAdmin(GameTestHelper h) {
        LimiteCreativo l = limite(Items.POTION, Items.SPLASH_POTION, Items.TIPPED_ARROW, Items.CHEST);
        for (String id : List.of("miscelanea:fantasma", "miscelanea:fantasma_largo", "miscelanea:sed_de_sangre", "miscelanea:sed_de_sangre_largo")) {
            var pocion = ForgeRegistries.POTIONS.getValue(new ResourceLocation(id));
            comprobar(pocion != null && pocion != Potions.EMPTY, "no existe la poción " + id);
            for (Item botella : List.of(Items.POTION, Items.SPLASH_POTION, Items.TIPPED_ARROW))
                comprobar(!Creativo.permitido(l, PotionUtils.setPotion(new ItemStack(botella), pocion)), "se coge " + id + " en " + botella);
            comprobar(Creativo.vetado(PotionUtils.setPotion(new ItemStack(Items.POTION), pocion)), "el veto de las pociones no conoce " + id);
            // dentro de un cofre, tampoco
            ItemStack cofre = new ItemStack(Items.CHEST);
            CompoundTag dentro = PotionUtils.setPotion(new ItemStack(Items.POTION), pocion).save(new CompoundTag());
            dentro.putByte("Slot", (byte) 0);
            ListTag items = new ListTag();
            items.add(dentro);
            CompoundTag be = new CompoundTag();
            be.put("Items", items);
            cofre.getOrCreateTag().put("BlockEntityTag", be);
            comprobar(!Creativo.permitido(l, cofre), "se cuela " + id + " dentro de un cofre");
        }
        // las de supervivencia de Miscelánea y las del juego, sí
        for (String id : List.of("minecraft:swiftness", "miscelanea:gigante", "miscelanea:cupido", "miscelanea:helio", "miscelanea:miedo"))
            comprobar(Creativo.permitido(l, PotionUtils.setPotion(new ItemStack(Items.POTION), ForgeRegistries.POTIONS.getValue(new ResourceLocation(id)))),
                    "no se coge " + id);
        // un veto enchufado por otro sistema (como hará nova-pociones) vale también
        Creativo.vetar(p -> p.hasCustomHoverName() && p.getHoverName().getString().equals("veto de prueba"));
        ItemStack marcada = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.SWIFTNESS).setHoverName(Component.literal("veto de prueba"));
        comprobar(Creativo.vetado(marcada) && !Creativo.permitido(l, marcada), "un veto enchufado no se mira");
        h.succeed();
    }

    /** Los objetos de Miscelánea con datos propios: lo de las pestañas y el estado de las armas pasa; con valores raros, no. */
    @GameTest(template = Pruebas.VACIA)
    public static void creativoObjetosDeMiscelanea(GameTestHelper h) {
        Item laser = LaserRegistro.PUNTERO.get(), derringer = ModItems.DERRINGER.get(), bala = ModItems.BALA_DERRINGER.get(),
                cohetes = ModItems.LANZACOHETES.get(), estuche = ModItems.ESTUCHE_VIOLIN.get(), thompson = ModItems.THOMPSON.get(),
                revolver = ModItems.REVOLVER.get();
        LimiteCreativo l = limite(laser, derringer, bala, cohetes, estuche, revolver, ModItems.REVOLVER_BALA.get());
        // el láser de colores de la pestaña
        for (int c = 0; c < Laser.COLORES.length; c++)
            comprobar(Creativo.permitido(l, con(new ItemStack(laser), Laser.COLOR, net.minecraft.nbt.IntTag.valueOf(c))), "no se coge el láser de color " + c);
        comprobar(!Creativo.permitido(l, con(new ItemStack(laser), Laser.COLOR, net.minecraft.nbt.IntTag.valueOf(99))), "se coge un láser de un color que no existe");
        comprobar(!Creativo.permitido(l, con(new ItemStack(laser), "ColorLaserx", net.minecraft.nbt.IntTag.valueOf(1))), "pasa una clave que no está apuntada");
        // GeckoLib en un objeto animado
        comprobar(Creativo.permitido(l, con(new ItemStack(cohetes), "GeckoLibID", net.minecraft.nbt.LongTag.valueOf(123456L))), "no pasa el número de GeckoLib");
        comprobar(!Creativo.permitido(l, con(new ItemStack(laser), "GeckoLibID", net.minecraft.nbt.LongTag.valueOf(1L))), "pasa GeckoLibID en algo que no es animado");
        // la munición: hasta lo que cabe, y de la que el rango puede coger
        int cabe = ((ArmaFuegoItem) derringer).capacidad(new ItemStack(derringer));
        ItemStack cargada = new ItemStack(derringer);
        cargada.getOrCreateTag().putInt(ArmaFuegoItem.BALAS, cabe);
        cargada.getOrCreateTag().putString(ArmaFuegoItem.TIPO, Creativo.id(bala));
        cargada.getOrCreateTag().putLong(ArmaFuegoItem.DISPARO_T, 1000L);
        comprobar(Creativo.permitido(l, cargada), "no se coge una derringer cargada");
        ItemStack demasiadas = cargada.copy();
        demasiadas.getOrCreateTag().putInt(ArmaFuegoItem.BALAS, cabe + 50);
        comprobar(!Creativo.permitido(l, demasiadas), "se coge una derringer con más balas de las que caben");
        ItemStack otraBala = cargada.copy();
        otraBala.getOrCreateTag().putString(ArmaFuegoItem.TIPO, Creativo.id(ModItems.BALA_DINAMITA.get()));
        comprobar(!Creativo.permitido(l, otraBala), "se coge una derringer cargada con munición que el rango no puede coger");
        comprobar(!Creativo.permitido(l, con(new ItemStack(cohetes), "Cargador", net.minecraft.nbt.IntTag.valueOf(99))), "un lanzacohetes con 99 cohetes");
        comprobar(Creativo.permitido(l, con(new ItemStack(cohetes), "Cargador", net.minecraft.nbt.IntTag.valueOf(2))), "un lanzacohetes con 2 cohetes no pasa");
        // el estuche de violín de la pestaña, con su Thompson: solo si la Thompson también se puede coger
        ItemStack conThompson = EstucheViolinItem.con(new ItemStack(thompson));
        comprobar(!Creativo.permitido(l, conThompson), "se coge un estuche con una Thompson que el rango no puede coger");
        LimiteCreativo conT = limite(estuche, thompson);
        comprobar(Creativo.permitido(conT, conThompson), "no se coge el estuche con su Thompson");
        ItemStack trucado = EstucheViolinItem.con(con(new ItemStack(thompson), "AttributeModifiers", new ListTag()));
        comprobar(!Creativo.permitido(conT, trucado), "se cuela una Thompson con atributos dentro del estuche");
        // el revólver: cada recámara con munición de la lista
        int[] balas = new int[Tambor.N];
        balas[0] = Carga.BALA.ordinal();
        comprobar(Creativo.permitido(l, con(new ItemStack(revolver), Tambor.TAMBOR, new IntArrayTag(balas))), "no se coge un revólver con una bala");
        balas[1] = Carga.BENGALA.ordinal();
        comprobar(!Creativo.permitido(l, con(new ItemStack(revolver), Tambor.TAMBOR, new IntArrayTag(balas))), "se coge un revólver con una bengala que el rango no tiene");
        comprobar(!Creativo.permitido(l, con(new ItemStack(revolver), Tambor.TAMBOR, new IntArrayTag(new int[]{999}))), "pasa una recámara que no existe");
        h.succeed();
    }

    // ------------------------------------------------------------------ el vanish en lo que queda del móvil viejo

    /**
     * A un admin en vanish no se le puede llamar: las llamadas aún van por el móvil
     * viejo ({@code movil.viejo.Llamadas.alcanzable}, con los ganchos de la agenda que enchufa {@code Enchufes}).
     */
    @GameTest(template = Pruebas.VACIA)
    public static void movilVeDesconectadoAlDelVanish(GameTestHelper h) {
        Oyente admin = oyente(h, "admin_movil"), otroAdmin = oyente(h, "otro_admin_movil"), normal = oyente(h, "normal_movil"), amigo = oyente(h, "amigo_movil");
        for (ServerPlayer j : List.of(admin, otroAdmin, normal, amigo)) {
            j.getInventory().clearContent();
            j.getInventory().setItem(0, new ItemStack(com.miscelanea.movil.MovilRegistro.MOVIL.get()));
            com.miscelanea.movil.chats.Agenda.revisar(j);
        }
        conectados(h, List.of(admin, otroAdmin, normal, amigo), Set.of(admin, otroAdmin), Set.of(admin), () -> {
            comprobar(com.miscelanea.movil.viejo.Llamadas.alcanzable(normal, admin.getUUID()) == null, "en el móvil se ve conectado a quien está en vanish");
            // el móvil viejo trata el vanish como «desconectado» para todos (decisión de nova-movil-1): tampoco le llama otro
            // admin, aunque en la agenda nueva sí le vea conectado. Las llamadas nuevas (nova-movil-3) traen la regla de Nova 3
            comprobar(com.miscelanea.movil.viejo.Llamadas.alcanzable(otroAdmin, admin.getUUID()) == null, "otro admin le llama por el móvil viejo");
            comprobar(com.miscelanea.movil.chats.Agenda.seVeConectado(otroAdmin, admin.getUUID()), "otro admin no le ve conectado en la agenda");
            comprobar(com.miscelanea.movil.viejo.Llamadas.alcanzable(normal, amigo.getUUID()) == amigo, "no se ve a un conectado normal");
            comprobar(com.miscelanea.movil.viejo.Llamadas.alcanzable(admin, normal.getUUID()) == normal, "quien está en vanish no ve a los demás");
            comprobar(com.miscelanea.movil.viejo.Llamadas.alcanzable(normal, UUID.randomUUID()) == null, "se ve conectado a quien no está");
        });
        for (ServerPlayer j : List.of(admin, otroAdmin, normal, amigo)) j.getInventory().clearContent();
        h.succeed();
    }

    // ------------------------------------------------------------------ lo que el juego anuncia a todos

    /** {@code PlayerList.broadcastSystemMessage}: marcado se tapa; sin marcar, no; y la marca solo vale para el siguiente. */
    @GameTest(template = Pruebas.VACIA)
    public static void anunciosATodos(GameTestHelper h) {
        Oyente admin = oyente(h, "admin_anuncio"), veedor = oyente(h, "veedor_anuncio"), normal = oyente(h, "normal_anuncio");
        MinecraftServer s = h.getLevel().getServer();
        conectados(h, List.of(admin, veedor, normal), Set.of(admin, veedor), Set.of(admin), () -> {
            // sin marcar, a todos
            s.getPlayerList().broadcastSystemMessage(Component.translatable("prueba.uno"), false);
            comprobar(normal.oyo("prueba.uno") && veedor.oyo("prueba.uno"), "sin marcar no llega a todos");
            // marcado (como una muerte en vanish): solo a él y a quien puede verle
            Vanish.callarSiguiente(admin, false);
            s.getPlayerList().broadcastSystemMessage(Component.translatable("prueba.dos"), false);
            comprobar(!normal.oyo("prueba.dos"), "lo marcado le llega a quien no puede verle");
            comprobar(veedor.oyo("prueba.dos") && admin.oyo("prueba.dos"), "lo marcado no le llega a él o a quien puede verle");
            comprobar(!Vanish.callando(), "la marca sigue puesta después del anuncio");
            // el siguiente ya no se tapa
            s.getPlayerList().broadcastSystemMessage(Component.translatable("prueba.tres"), false);
            comprobar(normal.oyo("prueba.tres"), "una segunda llamada sigue tapada");
            // marcado y desmarcado sin anunciar nada: no tapa lo siguiente
            Vanish.callarSiguiente(admin, true);
            Vanish.dejarDeCallar();
            s.getPlayerList().broadcastSystemMessage(Component.translatable("prueba.cuatro"), false);
            comprobar(normal.oyo("prueba.cuatro"), "una marca quitada tapa igual");
        });
        h.succeed();
    }

    /** {@code ServerPlayer.die} de un jugador en vanish: su muerte no sale en el chat de quien no puede verle (tampoco al equipo). */
    @GameTest(template = Pruebas.VACIA)
    public static void muerteEnVanish(GameTestHelper h) {
        Mortal admin = mortal(h, "admin_muere");
        Oyente veedor = oyente(h, "veedor_muere"), normal = oyente(h, "normal_muere");
        MinecraftServer s = h.getLevel().getServer();
        Scoreboard sb = s.getScoreboard();
        conectados(h, List.of(admin, veedor, normal), Set.of(admin, veedor), Set.of(admin), () -> {
            admin.die(admin.damageSources().generic());
            comprobar(!normal.oyo("death.attack.generic"), "la muerte en vanish sale en el chat de los demás");
            comprobar(veedor.oyo("death.attack.generic"), "quien puede verle no se entera de su muerte");
            comprobar(admin.oyo("death.attack.generic"), "él no ve su propia muerte");
            comprobar(!Vanish.callando(), "la marca de la muerte se queda puesta");
            // con un equipo que solo enseña las muertes a los suyos
            PlayerTeam equipo = sb.getPlayerTeam("rev_vanish");
            if (equipo == null) equipo = sb.addPlayerTeam("rev_vanish");
            try {
                equipo.setDeathMessageVisibility(Team.Visibility.HIDE_FOR_OTHER_TEAMS);
                sb.addPlayerToTeam(admin.getScoreboardName(), equipo);
                sb.addPlayerToTeam(normal.getScoreboardName(), equipo);
                normal.oido.clear();
                admin.setHealth(20.0F);
                admin.die(admin.damageSources().generic());
                comprobar(!normal.oyo("death.attack.generic"), "la muerte en vanish le llega a su equipo");
                comprobar(!Vanish.callando(), "la marca de la muerte por equipos se queda puesta");
            } finally {
                sb.removePlayerTeam(equipo);
            }
        });
        h.succeed();
    }

    /** Quien muere a manos de un admin en vanish: a quien no puede verle le llega «alguien» en vez de su nombre. */
    @GameTest(template = Pruebas.VACIA)
    public static void muerteQueNombraAlAdmin(GameTestHelper h) {
        Oyente admin = oyente(h, "admin_mata"), veedor = oyente(h, "veedor_mata"), normal = oyente(h, "normal_mata");
        Mortal victima = mortal(h, "victima_mata");
        conectados(h, List.of(admin, veedor, normal, victima), Set.of(admin, veedor), Set.of(admin), () -> {
            var golpe = victima.damageSources().playerAttack(admin);
            victima.getCombatTracker().recordDamage(golpe, 30.0F);
            Component mensaje = victima.getCombatTracker().getDeathMessage();
            comprobar(mensaje.getString().contains("admin_mata") || tiene(mensaje, "death.attack.player"), "la muerte no nombra al admin: " + mensaje.getString());
            victima.die(golpe);
            boolean normalLoVe = false, alguien = false;
            for (Component c : normal.oido) {
                if (!tiene(c, "death.attack.player")) continue;
                normalLoVe |= c.getString().contains("admin_mata");
                alguien |= tiene(c, "vanish.miscelanea.alguien");
            }
            comprobar(alguien && !normalLoVe, "a quien no puede verle le llega el nombre del admin en vanish");
            boolean veedorLoVe = false;
            for (Component c : veedor.oido)
                if (tiene(c, "death.attack.player")) veedorLoVe |= !tiene(c, "vanish.miscelanea.alguien");
            comprobar(veedorLoVe, "a quien puede verle no le llega el nombre");
            comprobar(tiene(Vanish.paraElMuerto(victima, mensaje), "vanish.miscelanea.alguien"), "la pantalla de muerte nombra al admin en vanish");
        });
        h.succeed();
    }

    /** {@code PlayerAdvancements.award}: el logro de quien está en vanish no sale en el chat de los demás. */
    @GameTest(template = Pruebas.VACIA)
    public static void logroEnVanish(GameTestHelper h) {
        // jugadores de verdad: los logros de los de mentira de Forge no se dan
        Mortal admin = mortal(h, "admin_logro"), normal = mortal(h, "normal_logro");
        Oyente veedor = oyente(h, "veedor_logro");
        MinecraftServer s = h.getLevel().getServer();
        Advancement logro = s.getAdvancements().getAdvancement(new ResourceLocation("minecraft", "story/mine_stone"));
        comprobar(logro != null, "no está el logro de la piedra");
        conectados(h, List.of(admin, veedor, normal), Set.of(admin, veedor), Set.of(admin), () -> {
            try {
                comprobar(admin.getAdvancements().award(logro, "get_stone"), "no se da el logro");
                comprobar(!normal.oyo("chat.type.advancement.task"), "el logro en vanish sale en el chat de los demás");
                comprobar(veedor.oyo("chat.type.advancement.task"), "quien puede verle no ve su logro");
                // el de alguien sin vanish, sí
                comprobar(normal.getAdvancements().award(logro, "get_stone") && veedor.oyo("chat.type.advancement.task"), "no se da el logro sin vanish");
                comprobar(normal.oyo("chat.type.advancement.task"), "el logro de alguien sin vanish no se anuncia");
            } finally {
                admin.getAdvancements().revoke(logro, "get_stone");
                normal.getAdvancements().revoke(logro, "get_stone");
            }
        });
        h.succeed();
    }

    /** {@code /list} y el autocompletar de nombres del servidor no cuentan ni nombran a quien está en vanish. */
    @GameTest(template = Pruebas.VACIA)
    public static void listaYAutocompletar(GameTestHelper h) {
        Oyente admin = oyente(h, "admin_lista"), veedor = oyente(h, "veedor_lista"), normal = oyente(h, "normal_lista");
        MinecraftServer s = h.getLevel().getServer();
        conectados(h, List.of(admin, veedor, normal), Set.of(admin, veedor), Set.of(admin), () -> {
            int total = s.getPlayerList().getPlayers().size();
            s.getCommands().performPrefixedCommand(normal.createCommandSourceStack(), "list");
            s.getCommands().performPrefixedCommand(veedor.createCommandSourceStack(), "list");
            Integer suya = cuenta(normal), delVeedor = cuenta(veedor);
            comprobar(suya != null && suya == total - 1, "/list le cuenta al del vanish a quien no puede verle: " + suya + " de " + total);
            comprobar(delVeedor != null && delVeedor == total, "/list no le cuenta al del vanish a quien puede verle: " + delVeedor);
            comprobar(!nombres(normal).contains("admin_lista") && nombres(veedor).contains("admin_lista"), "/list nombra mal al del vanish");
            comprobar(!normal.createCommandSourceStack().getOnlinePlayerNames().contains("admin_lista"), "el autocompletar propone al del vanish");
            comprobar(veedor.createCommandSourceStack().getOnlinePlayerNames().contains("admin_lista"), "el autocompletar no se lo propone a quien puede verle");
            comprobar(normal.createCommandSourceStack().getOnlinePlayerNames().contains("veedor_lista"), "el autocompletar quita a quien no está en vanish");
        });
        h.succeed();
    }

    private static TranslatableContents respuestaLista(Oyente o) {
        for (int i = o.oido.size() - 1; i >= 0; i--)
            if (o.oido.get(i).getContents() instanceof TranslatableContents t && t.getKey().equals("commands.list.players")) return t;
        return null;
    }

    private static Integer cuenta(Oyente o) {
        TranslatableContents t = respuestaLista(o);
        return t == null || !(t.getArgs()[0] instanceof Integer n) ? null : n;
    }

    private static String nombres(Oyente o) {
        TranslatableContents t = respuestaLista(o);
        return t == null ? "" : t.getArgs()[2] instanceof Component c ? c.getString() : String.valueOf(t.getArgs()[2]);
    }

    // ------------------------------------------------------------------ el creativo por los caminos de verdad

    /** Clonar con el clic central por la conexión de verdad ({@code handleContainerClick}): lo de su lista, sí; lo demás, no. */
    @GameTest(template = Pruebas.VACIA)
    public static void clonarPorLaConexion(GameTestHelper h) {
        Mortal obrero = mortal(h, "obrero_clonar");
        DatosAdmin d = DatosAdmin.de(h.getLevel().getServer());
        Predicate<ServerPlayer> esOp = Panel.esOp;
        Rango r = d.crear("Clonador");
        try {
            Panel.esOp = j -> false;
            comprobar(r != null && d.limitar(r.id(), new LimiteCreativo(Set.of(), Set.of("minecraft:stone"))) && d.asignar(obrero.getUUID(), r.id()),
                    "no se prepara el rango");
            obrero.setGameMode(GameType.CREATIVE);
            obrero.getInventory().setItem(9, new ItemStack(Items.DIAMOND_BLOCK));
            obrero.getInventory().setItem(10, new ItemStack(Items.STONE));
            obrero.connection.handleContainerClick(new ServerboundContainerClickPacket(obrero.inventoryMenu.containerId, obrero.inventoryMenu.getStateId(),
                    9, 2, ClickType.CLONE, ItemStack.EMPTY, new Int2ObjectOpenHashMap<>()));
            comprobar(obrero.containerMenu.getCarried().isEmpty(), "clona por la conexión un bloque de diamante que su rango no deja coger");
            obrero.connection.handleContainerClick(new ServerboundContainerClickPacket(obrero.inventoryMenu.containerId, obrero.inventoryMenu.getStateId(),
                    10, 2, ClickType.CLONE, ItemStack.EMPTY, new Int2ObjectOpenHashMap<>()));
            comprobar(obrero.containerMenu.getCarried().is(Items.STONE) && obrero.containerMenu.getCarried().getCount() == 64,
                    "no clona la piedra de su lista: " + obrero.containerMenu.getCarried());
        } finally {
            Panel.esOp = esOp;
            d.asignar(obrero.getUUID(), "");
            if (r != null) d.borrar(r.id());
        }
        h.succeed();
    }

    /** {@code PlayerInteractEvent.EntityInteract} de verdad ({@code interactOn}): con límite, un cubo que no está en su lista no ordeña. */
    @GameTest(template = Pruebas.VACIA)
    public static void usarSobreUnaEntidad(GameTestHelper h) {
        Oyente obrero = oyente(h, "obrero_vaca");
        DatosAdmin d = DatosAdmin.de(h.getLevel().getServer());
        Predicate<ServerPlayer> esOp = Panel.esOp;
        Rango r = d.crear("Vaquero");
        Cow vaca = h.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        try {
            Panel.esOp = j -> false;
            comprobar(r != null && d.limitar(r.id(), new LimiteCreativo(Set.of(), Set.of("minecraft:stone"))) && d.asignar(obrero.getUUID(), r.id()),
                    "no se prepara el rango");
            obrero.setGameMode(GameType.CREATIVE);
            obrero.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            InteractionResult res = obrero.interactOn(vaca, InteractionHand.MAIN_HAND);
            comprobar(res == InteractionResult.FAIL, "con límite se usa sobre una vaca un cubo que no está en su lista: " + res);
            comprobar(obrero.getInventory().countItem(Items.MILK_BUCKET) == 0, "saca leche en creativo con algo que no puede coger");
            // sin límite, como siempre
            d.asignar(obrero.getUUID(), "");
            res = obrero.interactOn(vaca, InteractionHand.MAIN_HAND);
            comprobar(res != InteractionResult.FAIL, "sin límite no deja ordeñar: " + res);
        } finally {
            Panel.esOp = esOp;
            d.asignar(obrero.getUUID(), "");
            if (r != null) d.borrar(r.id());
            obrero.getInventory().clearContent();
            obrero.setGameMode(GameType.SURVIVAL);
            vaca.discard();
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ otros anuncios, la consulta y el resto

    /** Un récord del ranking hecho en vanish no se anuncia a quien no puede verle; un duelo con alguien en vanish, tampoco. */
    @GameTest(template = Pruebas.VACIA)
    public static void rankingYDueloSinNombrar(GameTestHelper h) {
        Oyente admin = oyente(h, "admin_record"), veedor = oyente(h, "veedor_record"), normal = oyente(h, "normal_record");
        conectados(h, List.of(admin, veedor, normal), Set.of(admin, veedor), Set.of(admin), () -> {
            Ranking.mejor(admin, "prueba_vanish_record", 999999);
            comprobar(!normal.oyo("msg.miscelanea.arcade.record_mundial"), "el récord en vanish se anuncia a todos");
            comprobar(veedor.oyo("msg.miscelanea.arcade.record_mundial"), "quien puede verle no se entera del récord");
            Ranking.mejor(normal, "prueba_vanish_record_2", 999999);
            comprobar(veedor.oyo("msg.miscelanea.arcade.record_mundial") && normal.oyo("msg.miscelanea.arcade.record_mundial"), "un récord sin vanish no se anuncia");
            comprobar(!Vanish.puedeOir(normal, veedor, admin) && Vanish.puedeOir(veedor, normal, admin) && Vanish.puedeOir(admin, admin, normal)
                    && Vanish.puedeOir(normal, veedor), "quién puede oír un duelo con alguien en vanish sale mal");
        });
        h.succeed();
    }

    /** La consulta del servidor (Query) no cuenta ni nombra a quien está en vanish. */
    @GameTest(template = Pruebas.VACIA)
    public static void consultaSinVanish(GameTestHelper h) {
        Oyente admin = oyente(h, "admin_consulta"), normal = oyente(h, "normal_consulta");
        conectados(h, List.of(admin, normal), Set.of(admin), Set.of(admin), () -> {
            Vanish.actualizar(List.of(admin, normal));
            String[] nombres = Vanish.paraLaConsulta(new String[]{"admin_consulta", "normal_consulta"});
            comprobar(nombres.length == 1 && nombres[0].equals("normal_consulta"), "la consulta nombra al del vanish: " + String.join(", ", nombres));
            comprobar(Vanish.cuentaParaLaConsulta("2").equals("1") && Vanish.cuentaParaLaConsulta("0").equals("0"), "la consulta cuenta al del vanish");
            comprobar(Vanish.cuentaParaLaConsulta("SMP").equals("SMP"), "cambia algo que no es un número");
        });
        // sin nadie en vanish, tal cual
        Vanish.actualizar(List.of(normal));
        comprobar(Vanish.cuentaParaLaConsulta("2").equals("2"), "sin vanish la consulta cambia la cuenta");
        h.succeed();
    }

    /** La configuración de las pruebas dice lo que valía, y se deja como estaba. */
    @GameTest(template = Pruebas.VACIA)
    public static void configDePruebaDiceLoQueValia(GameTestHelper h) {
        String antes = ConfigDePrueba.valor("eventos.carrera.espera");
        String devuelto = ConfigDePrueba.fijar("eventos.carrera.espera", "7");
        try {
            comprobar(antes != null && antes.equals(devuelto), "no devuelve lo que valía: " + devuelto + " en vez de " + antes);
            comprobar("7".equals(ConfigDePrueba.valor("eventos.carrera.espera")), "no se pone");
            comprobar(ConfigDePrueba.fijar("no.existe", "1") == null && ConfigDePrueba.fijar("eventos.carrera.espera", "no es un número") == null,
                    "pone algo que no vale");
        } finally {
            ConfigDePrueba.restaurar();
        }
        comprobar(antes.equals(ConfigDePrueba.valor("eventos.carrera.espera")), "no se deja como estaba");
        h.succeed();
    }

    /** Si el archivo de rangos estaba roto al arrancar, a un op se le dice al entrar; a los demás, no. */
    @GameTest(template = Pruebas.VACIA)
    public static void rangosRotosSeAvisan(GameTestHelper h) {
        Oyente op = oyente(h, "op_roto"), normal = oyente(h, "normal_roto");
        DatosAdmin d = DatosAdmin.de(h.getLevel().getServer());
        Predicate<ServerPlayer> esOp = Panel.esOp;
        Field roto;
        try {
            roto = DatosGuardados.class.getDeclaredField("roto");
            roto.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new GameTestAssertException("no se llega a la marca de roto: " + e);
        }
        try {
            Panel.esOp = j -> j == op;
            comprobar(!Panel.avisarSiRoto(op) && op.oido.isEmpty(), "avisa con el archivo sano");
            roto.setBoolean(d, true);
            comprobar(Panel.avisarSiRoto(op) && op.oyo("panel.miscelanea.rangos_rotos"), "no se le avisa al op");
            comprobar(!Panel.avisarSiRoto(normal) && normal.oido.isEmpty(), "se le avisa a quien no es op");
            op.oido.clear();
            Panel.alEntrar(op);
            comprobar(op.oyo("panel.miscelanea.rangos_rotos"), "al entrar no se le avisa");
        } catch (IllegalAccessException e) {
            throw new GameTestAssertException("no se puede marcar como roto: " + e);
        } finally {
            Panel.esOp = esOp;
            try {
                roto.setBoolean(d, false);
            } catch (IllegalAccessException ignorado) {
                // no pasa: ya se ha abierto arriba
            }
        }
        h.succeed();
    }
}
