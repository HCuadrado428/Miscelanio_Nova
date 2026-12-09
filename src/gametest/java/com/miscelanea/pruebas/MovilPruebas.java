package com.miscelanea.pruebas;

import com.miscelanea.Miscelanea;
import com.miscelanea.movil.AppMovil;
import com.miscelanea.movil.Apps;
import com.miscelanea.movil.Movil;
import com.miscelanea.movil.MovilItem;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.apps.Ajustes;
import com.miscelanea.movil.apps.Reloj;
import com.miscelanea.movil.datos.DatosMovil;
import com.miscelanea.movil.datos.ImportarAjustes;
import com.miscelanea.movil.red.MovilRed;
import com.miscelanea.pruebas.MovilDePrueba.Envio;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import static com.miscelanea.pruebas.Pruebas.comprobar;

/** La base del móvil nuevo (traída de Nova 3): red, datos guardados, el objeto y la importación de los ajustes viejos. */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class MovilPruebas {

    /** Una app solo para las pruebas (registrada después de la configuración: no tiene interruptor y siempre está activa). */
    private static final AppMovil APP = Apps.registrar(new AppMovil("prueba", 900));

    private static FriendlyByteBuf buf() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    /** Deja la red lista para una prueba y la devuelve a como estaba al acabar. */
    private static void conRed(boolean llevaMovil, Runnable prueba) {
        Predicate<ServerPlayer> antes = MovilRed.llevaMovil;
        MovilRed.llevaMovil = j -> llevaMovil;
        try {
            prueba.run();
        } finally {
            MovilRed.llevaMovil = antes;
        }
    }

    // ---- red ----

    @GameTest(template = Pruebas.VACIA)
    public static void redEntregaLoBueno(GameTestHelper h) {
        ServerPlayer j = Pruebas.jugador(h, "red_bueno");
        int[] recibido = {0};
        MovilRed.alRecibir("prueba", "sumar", (quien, datos) -> recibido[0] += datos.readVarInt());
        conRed(true, () -> {
            FriendlyByteBuf b = buf();
            b.writeVarInt(41);
            comprobar(MovilRed.despachar(j, "prueba", "sumar", b), "no entrega una acción buena");
            comprobar(recibido[0] == 41, "al manejador le llega " + recibido[0]);
        });
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void redRechazaLoQueNoToca(GameTestHelper h) {
        ServerPlayer j = Pruebas.jugador(h, "red_malo");
        boolean[] llamado = {false};
        MovilRed.alRecibir("prueba", "tocar", (quien, datos) -> llamado[0] = true);
        MovilRed.alRecibir("reloj", "tocar_prueba", (quien, datos) -> llamado[0] = true);
        conRed(true, () -> {
            comprobar(!MovilRed.despachar(j, "no_existe", "tocar", buf()), "acepta una app que no existe");
            comprobar(!MovilRed.despachar(j, "prueba", "no_existe", buf()), "acepta una acción que no existe");
            MovilDePrueba.conOpcion(Apps.claveActiva("reloj"), false,
                    () -> comprobar(!MovilRed.despachar(j, "reloj", "tocar_prueba", buf()), "acepta una app apagada en la configuración"));
            FriendlyByteBuf enorme = buf();
            enorme.writeBytes(new byte[MovilRed.MAX_BYTES + 1]);
            comprobar(!MovilRed.despachar(j, "prueba", "tocar", enorme), "acepta un paquete enorme");
            // un castigo de un admin: no se le atiende nada
            Predicate<ServerPlayer> bloqueadoAntes = MovilRed.CANAL.bloqueado;
            try {
                MovilRed.bloquear(x -> x == j);
                comprobar(!MovilRed.despachar(j, "prueba", "tocar", buf()), "acepta a un jugador con el móvil retenido");
            } finally {
                MovilRed.CANAL.bloqueado = bloqueadoAntes;
            }
        });
        conRed(false, () -> comprobar(!MovilRed.despachar(j, "prueba", "tocar", buf()), "acepta a un jugador sin móvil"));
        comprobar(!llamado[0], "ha llegado a llamar a un manejador");
        h.succeed();
    }

    /** Un manejador que falla (datos cortos, lo que sea) no tumba nada: se ignora y se apunta en el registro. */
    @GameTest(template = Pruebas.VACIA)
    public static void redAguantaUnManejadorQueFalla(GameTestHelper h) {
        ServerPlayer j = Pruebas.jugador(h, "red_falla");
        MovilRed.alRecibir("prueba", "leer_de_mas", (quien, datos) -> datos.readLong());
        conRed(true, () -> comprobar(!MovilRed.despachar(j, "prueba", "leer_de_mas", buf()), "da por buena una acción que ha fallado"));
        h.succeed();
    }

    /** Cada app tiene su sitio en la pantalla de inicio, y las del móvil de antes (las que aún no se han rehecho) también salen. */
    @GameTest(template = Pruebas.VACIA)
    public static void appsConOrdenDistinto(GameTestHelper h) {
        Map<Integer, String> vistos = new HashMap<>();
        for (AppMovil app : Apps.todas()) {
            String otra = vistos.put(app.orden(), app.id());
            comprobar(otra == null, "las apps " + otra + " y " + app.id() + " tienen el mismo orden (" + app.orden() + ")");
        }
        for (String id : List.of("chats", "agenda", "banco", "reloj", "linterna", "ajustes", "llamadas", "camara", "fotos", "minegram", "mapa", "camaras"))
            comprobar(Apps.porId(id) != null && Apps.activa(id), "la app " + id + " no está (o no está activa)");
        h.succeed();
    }

    // ---- datos ----

    @GameTest(template = Pruebas.VACIA)
    public static void datosVanYVuelven(GameTestHelper h) {
        UUID ana = UUID.randomUUID(), luis = UUID.randomUUID();
        DatosMovil d = DatosMovil.desde(new CompoundTag());
        d.app(ana, "reloj").putInt("alarma", 420);
        d.app(luis, "ajustes").putInt("fondo", 3);
        d.general("linterna").putBoolean("x", true);
        CompoundTag guardado = d.save(new CompoundTag());

        DatosMovil e = DatosMovil.desde(guardado);
        comprobar(e.app(ana, "reloj").getInt("alarma") == 420, "se pierde la alarma de Ana");
        comprobar(e.app(luis, "ajustes").getInt("fondo") == 3, "se pierde el fondo de Luis");
        comprobar(e.app(ana, "ajustes").isEmpty(), "Ana tiene datos que no son suyos");
        comprobar(e.general("linterna").getBoolean("x"), "se pierde lo general");
        comprobar(guardado.getInt("version") == DatosMovil.VERSION, "no apunta la versión");
        h.succeed();
    }

    /** Datos de una versión más nueva del mod (o con cosas que no conocemos): lo desconocido se conserva al guardar. */
    @GameTest(template = Pruebas.VACIA)
    public static void datosDeVersionFuturaNoSePierden(GameTestHelper h) {
        UUID ana = UUID.randomUUID();
        DatosMovil d = DatosMovil.desde(new CompoundTag());
        d.app(ana, "reloj").putInt("alarma", 60);
        CompoundTag futuro = d.save(new CompoundTag());
        futuro.putInt("version", DatosMovil.VERSION + 5);
        futuro.putString("cosa_nueva", "no me borres");
        futuro.getCompound("jugadores").put("esto-no-es-un-uuid", new CompoundTag());

        DatosMovil e = DatosMovil.desde(futuro);
        comprobar(e.app(ana, "reloj").getInt("alarma") == 60, "no lee lo que sí entiende");
        CompoundTag otraVez = e.save(new CompoundTag());
        comprobar(otraVez.getInt("version") == DatosMovil.VERSION + 5, "rebaja la versión de unos datos más nuevos");
        comprobar(otraVez.getString("cosa_nueva").equals("no me borres"), "pierde lo que no conoce");
        comprobar(otraVez.getCompound("jugadores").contains("esto-no-es-un-uuid"), "pierde una entrada que no entiende");
        comprobar(otraVez.getCompound("jugadores").getCompound(ana.toString()).getCompound("reloj").getInt("alarma") == 60,
                "pierde los datos de Ana al volver a guardar");
        h.succeed();
    }

    // ---- los ajustes del móvil de antes ----

    /** Un archivo del móvil de antes con esos perfiles. */
    private static Path movilViejo(ListTag perfiles) throws IOException {
        Path f = Files.createTempDirectory("miscelanea-movil-viejo").resolve("miscelanea_movil.dat");
        CompoundTag datos = new CompoundTag();
        datos.put("perfiles", perfiles);
        datos.put("chats", new ListTag());
        CompoundTag raiz = new CompoundTag();
        raiz.put("data", datos);
        NbtIo.writeCompressed(raiz, f.toFile());
        return f;
    }

    private static CompoundTag perfil(UUID id, int fondo, int tono, boolean silencio, int alarma, UUID contacto, int suTono) {
        CompoundTag p = new CompoundTag();
        p.putUUID("id", id);
        p.putString("n", "alguien");
        p.putString("num", "123");
        p.putInt("fondo", fondo);
        p.putInt("tono", tono);
        p.putBoolean("sil", silencio);
        p.putInt("alarma", alarma);
        ListTag tonos = new ListTag();
        if (contacto != null) {
            CompoundTag t = new CompoundTag();
            t.putUUID("u", contacto);
            t.putByte("t", (byte) suTono);
            tonos.add(t);
        }
        p.put("tonos", tonos);
        return p;
    }

    /**
     * Los ajustes del móvil de antes (fondo, tono, silencio, tonos por contacto y la alarma) se traen una sola vez: queda
     * la marca y una segunda vez no hace nada. Lo que un jugador ya había cambiado en el móvil nuevo no se pisa, lo que
     * no vale no se trae, y el archivo viejo no se toca.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void ajustesViejosSeTraenUnaVez(GameTestHelper h) throws IOException {
        UUID ana = UUID.randomUUID(), beto = UUID.randomUUID(), carla = UUID.randomUUID(), amigo = UUID.randomUUID();
        ListTag perfiles = new ListTag();
        perfiles.add(perfil(ana, 2, 4, true, 450, amigo, 3));
        perfiles.add(perfil(beto, 3, 1, false, -1, null, 0));
        // valores imposibles: no se traen
        perfiles.add(perfil(carla, 99, -5, false, 5000, amigo, 77));
        Path archivo = movilViejo(perfiles);
        byte[] antes = Files.readAllBytes(archivo);

        DatosMovil d = DatosMovil.desde(new CompoundTag());
        // beto ya había tocado los ajustes del móvil nuevo
        d.app(beto, Ajustes.APP.id()).putInt(Ajustes.FONDO, 1);
        int n = ImportarAjustes.importar(archivo, d);
        comprobar(n == 1, "se han traído " + n + " perfiles");
        CompoundTag a = d.app(ana, Ajustes.APP.id());
        comprobar(a.getInt(Ajustes.FONDO) == 2 && a.getInt(Ajustes.TONO) == 4 && a.getBoolean(Ajustes.SILENCIO), "no se traen los ajustes de Ana: " + a);
        comprobar(a.getCompound(Ajustes.TONOS_CONTACTO).getInt(amigo.toString()) == 3, "no se trae el tono de un contacto: " + a);
        comprobar(d.app(ana, Reloj.APP.id()).getInt(Reloj.ALARMA) == 450, "no se trae la alarma de Ana");
        comprobar(d.app(beto, Ajustes.APP.id()).getInt(Ajustes.FONDO) == 1, "se pisan los ajustes que Beto ya tenía en el móvil nuevo");
        comprobar(!d.app(beto, Reloj.APP.id()).contains(Reloj.ALARMA), "se trae una alarma apagada");
        CompoundTag c = d.app(carla, Ajustes.APP.id());
        comprobar(!c.contains(Ajustes.FONDO) && !c.contains(Ajustes.TONO) && c.getCompound(Ajustes.TONOS_CONTACTO).isEmpty()
                && !d.app(carla, Reloj.APP.id()).contains(Reloj.ALARMA), "se traen valores imposibles: " + c);
        comprobar(d.importado() != null && d.importado().getInt("perfiles") == n, "no queda la marca");

        // la segunda vez no hace nada, aunque el archivo haya cambiado
        d.app(ana, Ajustes.APP.id()).putInt(Ajustes.FONDO, 0);
        comprobar(ImportarAjustes.importar(archivo, d) == -1 && d.app(ana, Ajustes.APP.id()).getInt(Ajustes.FONDO) == 0, "se importa dos veces");
        // la marca vuelve del archivo
        DatosMovil e = DatosMovil.desde(d.save(new CompoundTag()));
        comprobar(e.importado() != null && ImportarAjustes.importar(archivo, e) == -1, "la marca no se guarda: al volver a abrir se importaría otra vez");
        comprobar(java.util.Arrays.equals(antes, Files.readAllBytes(archivo)), "se ha tocado el archivo viejo");

        // un archivo roto no tumba nada: queda la marca (con «roto») y no se trae nada
        Path roto = Files.createTempDirectory("miscelanea-movil-roto").resolve("miscelanea_movil.dat");
        Files.write(roto, new byte[]{1, 2, 3});
        DatosMovil f = DatosMovil.desde(new CompoundTag());
        comprobar(ImportarAjustes.importar(roto, f) == 0 && f.importado().getBoolean("roto"), "un archivo viejo roto no deja la marca de roto");
        h.succeed();
    }

    // ---- el objeto ----

    /** Una mesa de crafteo de mentira con esas cosas dentro. */
    private static CraftingContainer mesa(ItemStack... cosas) {
        AbstractContainerMenu menu = new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player jugador, int ranura) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player jugador) {
                return true;
            }
        };
        CraftingContainer mesa = new TransientCraftingContainer(menu, 3, 3);
        for (int i = 0; i < cosas.length; i++) mesa.setItem(i, cosas[i]);
        return mesa;
    }

    static ItemStack fabricar(GameTestHelper h, ItemStack... cosas) {
        CraftingContainer mesa = mesa(cosas);
        return h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, mesa, h.getLevel())
                .map(r -> r.assemble(mesa, h.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
    }

    private static ItemStack movil() {
        return new ItemStack(MovilRegistro.MOVIL.get());
    }

    @GameTest(template = Pruebas.VACIA)
    public static void movilSeFabrica(GameTestHelper h) {
        ItemStack c = new ItemStack(Items.COPPER_INGOT);
        ItemStack r = fabricar(h, c.copy(), new ItemStack(Items.GLASS_PANE), c.copy(),
                c.copy(), new ItemStack(Items.REDSTONE), c.copy(),
                c.copy(), new ItemStack(Items.AMETHYST_SHARD), c.copy());
        comprobar(r.is(MovilRegistro.MOVIL.get()), "la receta del móvil da " + r);
        comprobar(MovilItem.color(r) == MovilItem.COLOR_BASE, "el móvil recién hecho no es de color grafito");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void tinteCambiaElColor(GameTestHelper h) {
        ItemStack r = fabricar(h, movil(), new ItemStack(Items.RED_DYE));
        comprobar(r.is(MovilRegistro.MOVIL.get()), "móvil + tinte da " + r);
        comprobar(MovilItem.color(r) == 0xC8363A, "móvil + tinte rojo sale de color " + Integer.toHexString(MovilItem.color(r)));
        ItemStack otra = fabricar(h, r.copy(), new ItemStack(Items.BLUE_DYE));
        comprobar(MovilItem.color(otra) == 0x3B5BC4, "un móvil ya teñido no se puede volver a teñir");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void tinteNoAdmiteCosasRaras(GameTestHelper h) {
        comprobar(fabricar(h, movil(), new ItemStack(Items.RED_DYE), new ItemStack(Items.BLUE_DYE)).isEmpty(), "admite dos tintes");
        comprobar(fabricar(h, movil(), movil(), new ItemStack(Items.RED_DYE)).isEmpty(), "admite dos móviles");
        comprobar(fabricar(h, movil()).isEmpty(), "un móvil solo da algo");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void tieneMovilMiraInventarioYManos(GameTestHelper h) {
        Player vacio = h.makeMockPlayer();
        comprobar(!Movil.tieneMovil(vacio), "sin nada dice que lleva móvil");
        Player enInventario = h.makeMockPlayer();
        enInventario.getInventory().setItem(17, movil());
        comprobar(Movil.tieneMovil(enInventario), "no lo ve en el inventario");
        Player enOtraMano = h.makeMockPlayer();
        enOtraMano.setItemInHand(InteractionHand.OFF_HAND, movil());
        comprobar(Movil.tieneMovil(enOtraMano), "no lo ve en la mano secundaria");
        h.succeed();
    }

    /** Una app puede decidir qué manda a un jugador al entrar, en vez de todos sus datos guardados. */
    @GameTest(template = Pruebas.VACIA)
    public static void alEntrarCadaAppMandaLoSuyo(GameTestHelper h) {
        ServerPlayer j = Pruebas.jugador(h, "al_entrar");
        Movil.alEntrar("prueba", quien -> MovilRed.enviar(quien, "prueba", "resumen", b -> b.writeVarInt(7)));
        List<Envio> enviado;
        try {
            enviado = MovilDePrueba.capturar(MovilRed.CANAL, () -> Movil.sincronizar(j));
        } finally {
            Movil.alEntrar("prueba", null);
        }
        List<String> tipos = enviado.stream().map(e -> e.app() + "/" + e.tipo()).toList();
        comprobar(tipos.contains("prueba/resumen"), "no usa lo que la app dice que hay que mandar: " + tipos);
        comprobar(tipos.contains("base/datos"), "las apps sin nada especial ya no mandan sus datos: " + tipos);
        h.succeed();
    }
}
