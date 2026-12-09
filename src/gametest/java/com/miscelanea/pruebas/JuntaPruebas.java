package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.admin.Creativo;
import com.miscelanea.admin.DatosAdmin;
import com.miscelanea.admin.LimiteCreativo;
import com.miscelanea.admin.Panel;
import com.miscelanea.admin.Rango;
import com.miscelanea.admin.Vanish;
import com.miscelanea.admin.eventos.carrera.Premio;
import com.miscelanea.banco.Banco;
import com.miscelanea.banco.Resultado;
import com.miscelanea.base.Canal;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chat;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.Contacto;
import com.miscelanea.movil.chats.DatosChats;
import com.miscelanea.movil.red.MovilRed;
import com.miscelanea.pociones.Pocion;
import com.miscelanea.pociones.Pociones;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static com.miscelanea.pruebas.Pruebas.comprobar;

/**
 * La junta de lo que viene de Nova 3: el móvil, el panel de admins y las pociones, enchufados entre sí en
 * {@code Enchufes}. Aquí no se cambia ningún gancho: se prueban los de verdad, como quedan al arrancar el mod.
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class JuntaPruebas {

    private static ServerPlayer jugador(GameTestHelper h, String nombre, boolean conMovil) {
        ServerPlayer j = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(("junta_" + nombre).getBytes()), nombre));
        j.getInventory().clearContent();
        if (conMovil) j.getInventory().setItem(0, new ItemStack(MovilRegistro.MOVIL.get()));
        Agenda.revisar(j);
        return j;
    }

    private static FriendlyByteBuf buf(Consumer<FriendlyByteBuf> escribir) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        escribir.accept(b);
        return b;
    }

    /** Abre (o crea) el chat entre los dos como lo haría el cliente de {@code a}. @return el chat, o null si no se puede */
    private static Chat abrir(ServerPlayer a, ServerPlayer b) {
        Canal.nuevoSegundo();
        MovilRed.despachar(a, "chats", "abrir", buf(x -> x.writeUUID(b.getUUID())));
        return DatosChats.de(a.server).privado(a.getUUID(), b.getUUID());
    }

    private static void decir(ServerPlayer j, Chat c, String texto) {
        Chats.reiniciarTopes();
        Canal.nuevoSegundo();
        MovilRed.despachar(j, "chats", "enviar", buf(x -> {
            x.writeVarInt(c.id);
            x.writeUtf(texto);
        }));
    }

    /** Cómo sale {@code quien} en la agenda de {@code para}: null si no sale. */
    private static Contacto enAgenda(ServerPlayer para, ServerPlayer quien) {
        for (Contacto c : Agenda.lista(para))
            if (c.id().equals(quien.getUUID())) return c;
        return null;
    }

    /** Con esos jugadores como op y esos en vanish mientras dura la prueba; al acabar, todo como estaba. */
    private static void conAdmins(GameTestHelper h, Set<ServerPlayer> ops, Set<ServerPlayer> enVanish, Runnable prueba) {
        MinecraftServer s = h.getLevel().getServer();
        Predicate<ServerPlayer> esOp = Panel.esOp;
        DatosAdmin d = DatosAdmin.de(s);
        Panel.esOp = ops::contains;
        try {
            for (ServerPlayer j : enVanish) comprobar(d.vanish(j.getUUID(), true) || Vanish.esta(j), "no se pone el vanish");
            prueba.run();
        } finally {
            for (ServerPlayer j : enVanish) d.vanish(j.getUUID(), false);
            Panel.esOp = esOp;
        }
    }

    // ------------------------------------------------------------------ panel ↔ móvil

    /**
     * Las reglas del dueño: un admin en vanish sigue en la agenda (como desconectado, salvo para quien puede verle),
     * nadie le abre un chat nuevo (otro admin sí) y él sí puede abrirlos; los chats que ya existían siguen funcionando.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void vanishEnLaAgendaYLosChats(GameTestHelper h) {
        ServerPlayer admin = jugador(h, "admin_chat", true), otroAdmin = jugador(h, "otro_admin_chat", true),
                vecino = jugador(h, "vecino_chat", true), amiga = jugador(h, "amiga_chat", true);
        conAdmins(h, Set.of(admin, otroAdmin), Set.of(), () -> {
            comprobar(Chats.puedeAbrirChat(vecino, admin.getUUID()), "sin vanish no se le puede abrir un chat");
            Contacto antes = enAgenda(vecino, admin);
            comprobar(antes != null && antes.conectado(), "sin vanish no sale conectado en la agenda");
        });
        Chat deAntes = abrir(amiga, admin);
        comprobar(deAntes != null, "no se abre un chat antes del vanish");
        decir(amiga, deAntes, "hola");

        conAdmins(h, Set.of(admin, otroAdmin), Set.of(admin), () -> {
            // la agenda: sigue, pero desconectado (salvo para otro admin)
            Contacto visto = enAgenda(vecino, admin);
            comprobar(visto != null, "un admin en vanish desaparece de la agenda");
            comprobar(!visto.conectado() && !Agenda.seVeConectado(vecino, admin.getUUID()), "la agenda enseña conectado a un admin en vanish");
            Contacto paraAdmin = enAgenda(otroAdmin, admin);
            comprobar(paraAdmin != null && paraAdmin.conectado(), "otro admin no le ve conectado");
            Contacto vecinoParaEl = enAgenda(admin, vecino);
            comprobar(vecinoParaEl != null && vecinoParaEl.conectado(), "el admin en vanish no ve conectados a los demás");

            // chats nuevos: nadie se los abre (otro admin sí); él sí puede
            comprobar(!Chats.puedeAbrirChat(vecino, admin.getUUID()) && abrir(vecino, admin) == null, "se le abre un chat nuevo a un admin en vanish");
            comprobar(Chats.puedeAbrirChat(otroAdmin, admin.getUUID()), "otro admin no le puede abrir un chat");
            Chat suyo = abrir(admin, vecino);
            comprobar(suyo != null, "el admin en vanish no puede abrir un chat");
            decir(admin, suyo, "hola, soy yo");
            decir(vecino, suyo, "te contesto");
            comprobar(suyo.mensajes.size() == 2, "no se le puede contestar en el chat que ha abierto él: " + suyo.mensajes.size() + " mensajes");

            // el chat de antes sigue funcionando, en los dos sentidos
            decir(amiga, deAntes, "¿sigues ahí?");
            decir(admin, deAntes, "sí");
            comprobar(deAntes.mensajes.size() == 3, "el chat de antes del vanish deja de funcionar: " + deAntes.mensajes.size() + " mensajes");

            // soltar el móvil en vanish no se nota: sigue como estaba
            admin.getInventory().clearContent();
            Agenda.revisar(admin);
            comprobar(Agenda.conMovil(admin.server, admin.getUUID()) && enAgenda(vecino, admin) != null,
                    "al soltar el móvil en vanish desaparece de la agenda de los demás");
        });
        // fuera del vanish, el móvil vuelve a contar de verdad
        Agenda.revisar(admin);
        comprobar(!Agenda.conMovil(admin.server, admin.getUUID()), "fuera del vanish no se entera de que ya no lleva móvil");
        h.succeed();
    }

    /** El banco nuevo tampoco delata al admin en vanish: mandarle un objeto es como mandárselo a un desconectado. */
    @GameTest(template = Pruebas.VACIA)
    public static void vanishEnElBanco(GameTestHelper h) {
        ServerPlayer admin = jugador(h, "admin_banco", true), vecino = jugador(h, "vecino_banco", true);
        conAdmins(h, Set.of(admin), Set.of(admin), () -> {
            vecino.getInventory().setItem(3, new ItemStack(Items.DIRT, 4));
            Resultado r = Banco.enviarObjeto(vecino, admin.getUUID(), 3, 1);
            comprobar(r == Resultado.DESCONECTADO, "se le manda un objeto a un admin en vanish: " + r);
            comprobar(vecino.getInventory().getItem(3).getCount() == 4, "el objeto se pierde");
        });
        vecino.getInventory().clearContent();
        h.succeed();
    }

    // ------------------------------------------------------------------ panel ↔ pociones

    /** Las pociones saben quién está en vanish y quién es admin (op o un rango con alguna sección). */
    @GameTest(template = Pruebas.VACIA)
    public static void pocionesConVanishYAdmins(GameTestHelper h) {
        ServerPlayer admin = jugador(h, "admin_pocion", false), ayudante = jugador(h, "ayudante_pocion", false),
                normal = jugador(h, "normal_pocion", false);
        DatosAdmin datos = DatosAdmin.de(h.getLevel().getServer());
        Rango r = datos.crear("Ayudante pociones");
        comprobar(r != null && datos.editar(r.id(), "Ayudante pociones", "AP", 9, List.of(Panel.EVENTOS)) && datos.asignar(ayudante.getUUID(), r.id()),
                "no se crea el rango");
        try {
            conAdmins(h, Set.of(admin), Set.of(), () -> {
                comprobar(!Pociones.enVanish.test(admin) && !Pociones.vanish(admin), "sin vanish las pociones le ven en vanish");
                comprobar(Pociones.esAdmin.test(admin), "un op no es admin para las pociones");
                comprobar(Pociones.esAdmin.test(ayudante), "un rango con una sección no es admin para las pociones");
                comprobar(!Pociones.esAdmin.test(normal), "un jugador normal es admin para las pociones");
            });
            conAdmins(h, Set.of(admin), Set.of(admin), () -> {
                comprobar(Pociones.enVanish.test(admin) && Pociones.vanish(admin), "las pociones no saben que está en vanish");
                comprobar(!Pociones.enVanish.test(normal), "las pociones ven en vanish a quien no lo está");
            });
        } finally {
            datos.borrar(r.id());
        }
        h.succeed();
    }

    /**
     * El creativo limitado de un rango no deja coger ninguna poción de admin de Nova (espejismo, sed de sangre,
     * fantasma, camaleón, visión térmica), en ninguna forma ni dentro de un cofre; las demás, sí.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void creativoSinPocionesDeAdmin(GameTestHelper h) {
        List<Item> formas = List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW);
        LimiteCreativo l = new LimiteCreativo(Set.of(), Set.of(Creativo.id(Items.POTION), Creativo.id(Items.SPLASH_POTION),
                Creativo.id(Items.LINGERING_POTION), Creativo.id(Items.TIPPED_ARROW), Creativo.id(Items.CHEST)));
        int deAdmin = 0;
        for (Pocion p : Pociones.todas()) {
            List<Potion> botellas = new ArrayList<>();
            botellas.add(p.normal());
            if (p.larga() != null) botellas.add(p.larga());
            if (p.fuerte() != null) botellas.add(p.fuerte());
            for (Potion b : botellas)
                for (Item forma : formas) {
                    ItemStack pila = PotionUtils.setPotion(new ItemStack(forma), b);
                    if (p.esSoloAdmin()) {
                        comprobar(Creativo.vetado(pila) && !Creativo.permitido(l, pila), "se coge " + p.id + " en " + forma);
                    } else {
                        comprobar(!Creativo.vetado(pila) && Creativo.permitido(l, pila), "no se coge " + p.id + " en " + forma);
                    }
                }
            if (!p.esSoloAdmin()) continue;
            deAdmin++;
            // dentro de un cofre, tampoco
            ItemStack cofre = new ItemStack(Items.CHEST);
            CompoundTag dentro = PotionUtils.setPotion(new ItemStack(Items.POTION), p.normal()).save(new CompoundTag());
            dentro.putByte("Slot", (byte) 0);
            ListTag items = new ListTag();
            items.add(dentro);
            CompoundTag be = new CompoundTag();
            be.put("Items", items);
            cofre.getOrCreateTag().put("BlockEntityTag", be);
            comprobar(!Creativo.permitido(l, cofre), "se cuela " + p.id + " dentro de un cofre");
        }
        comprobar(deAdmin >= 5, "faltan pociones de admin: " + deAdmin);
        for (String id : List.of("espejismo", "sed_de_sangre", "fantasma", "camaleon", "vision_termica")) {
            Pocion p = Pociones.todas().stream().filter(x -> x.id.equals(id)).findFirst().orElse(null);
            comprobar(p != null && p.esSoloAdmin(), "la poción " + id + " no es de admin");
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ panel ↔ banco

    /** El premio en dinero de un evento va al banco nuevo, con su concepto y su autor en el registro. */
    @GameTest(template = Pruebas.VACIA)
    public static void premioEnDineroAlBanco(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "ana_premio", true);
        MinecraftServer s = h.getLevel().getServer();
        comprobar(Premio.banco != null, "el banco no está enchufado a los premios");
        comprobar(Premio.maxDinero() == ConfigServidor.entero("eventos.competir.max_dinero") && Premio.maxDinero() > 0,
                "el panel no ofrece dinero de premio: " + Premio.maxDinero());
        Consumer<String> registro = Banco.registro;
        List<String> apuntes = new ArrayList<>();
        Banco.registro = apuntes::add;
        try {
            long antes = Banco.saldo(s, ana.getUUID());
            long pagado = new Premio(Items.AIR, 0, 120).entregar(ana, "carrera de prueba", 1, "op_premio");
            comprobar(pagado == 120 && Banco.saldo(s, ana.getUUID()) == antes + 120,
                    "el premio no llega al banco: pagado " + pagado + ", saldo " + Banco.saldo(s, ana.getUUID()) + " (antes " + antes + ")");
            var historial = Banco.historial(s, ana.getUUID(), Long.MAX_VALUE, 1);
            comprobar(!historial.isEmpty() && historial.get(0).toString().contains("Premio: carrera de prueba 1º") || apuntes.stream().anyMatch(a -> a.contains("Premio: carrera de prueba 1º")),
                    "el concepto no queda apuntado: " + apuntes);
            comprobar(apuntes.stream().anyMatch(a -> a.contains("Lo ha hecho op_premio")), "el autor no queda en el registro: " + apuntes);
            Banco.mover(s, ana.getUUID(), -120, "deshacer la prueba");
        } finally {
            Banco.registro = registro;
        }
        h.succeed();
    }
}
