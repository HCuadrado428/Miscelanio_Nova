package com.miscelanea.pruebas;

import com.miscelanea.Miscelanea;
import com.miscelanea.admin.Panel;
import com.miscelanea.admin.PanelRed;
import com.miscelanea.admin.moderar.DatosModeracion;
import com.miscelanea.admin.moderar.Moderacion;
import com.miscelanea.admin.moderar.Moderar;
import com.miscelanea.admin.moderar.Moviles;
import com.miscelanea.base.Canal;
import com.miscelanea.base.FiltroRed;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chat;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.viejo.MovilDatos;
import com.miscelanea.movil.viejo.MovilServidor;
import com.miscelanea.movil.voz.NotasVoz;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * La moderación con lo que es propio de Miscelánea (lo que Nova 3 no tiene): los paquetes del mod de un congelado, lo
 * que le movería el servidor (la pista de baile, el laberinto...), subirse a las atracciones, el teléfono de antes,
 * escuchar las notas de voz desde el panel y el historial de llamadas.
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class ModeracionMiscelaneaPruebas {

    private static void comprobar(boolean condicion, String mensaje) {
        if (condicion) return;
        Miscelanea.LOGGER.error("Prueba de moderación (Miscelánea): {}", mensaje);
        throw new GameTestAssertException(mensaje);
    }

    private static FriendlyByteBuf buf(Consumer<FriendlyByteBuf> escribir) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        escribir.accept(b);
        return b;
    }

    private static ServerPlayer jugador(GameTestHelper h, String nombre, boolean conMovil) {
        ServerPlayer j = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(("modmisc_" + nombre).getBytes()), nombre));
        Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1, 2, 1)));
        j.setPos(c.x, c.y, c.z);
        j.getInventory().clearContent();
        if (conMovil) j.getInventory().setItem(0, new ItemStack(MovilRegistro.MOVIL.get()));
        Agenda.revisar(j);
        return j;
    }

    /** Con esos op, y al acabar todo como estaba (quién es op y los castigos de los de la prueba). */
    private static void conOps(GameTestHelper h, Set<ServerPlayer> ops, List<ServerPlayer> todos, Runnable prueba) {
        Predicate<ServerPlayer> antes = Panel.esOp;
        Panel.esOp = ops::contains;
        Canal.nuevoSegundo();
        try {
            prueba.run();
        } finally {
            Panel.esOp = antes;
            DatosModeracion d = DatosModeracion.de(h.getLevel().getServer());
            for (ServerPlayer j : todos) {
                DatosModeracion.Castigo c = d.castigo(j.getUUID());
                if (c != null) {
                    c.congelado = false;
                    c.silencioHasta = 0;
                    c.sinMovilHasta = 0;
                }
                j.getInventory().clearContent();
            }
        }
    }

    private static List<DatosModeracion.Entrada> apuntadas(GameTestHelper h, ServerPlayer autor, String tipo) {
        return DatosModeracion.de(h.getLevel().getServer()).pagina(e -> autor.getUUID().equals(e.autor()) && e.tipo().equals(tipo), Long.MAX_VALUE, 1000);
    }

    /** A un congelado no se le atiende ningún paquete del mod (armas, ganchos, ocarina, poderes...); descongelado, sí. */
    @GameTest(template = Pruebas.VACIA)
    public static void paquetesDelModBloqueados(GameTestHelper h) {
        ServerPlayer op = jugador(h, "op_paquetes", false), quieto = jugador(h, "quieto_paquetes", false);
        conOps(h, Set.of(op), List.of(op, quieto), () -> {
            comprobar(!FiltroRed.bloqueado.test(quieto), "sin congelar se le bloquean los paquetes: la prueba no sirve");
            comprobar(Moderar.congelar(op, quieto.getUUID(), true), "no se congela");
            comprobar(FiltroRed.bloqueado.test(quieto), "a un congelado se le atienden los paquetes del mod");
            comprobar(!FiltroRed.bloqueado.test(op), "al op se le bloquean los paquetes");
            Moderar.congelar(op, quieto.getUUID(), false);
            comprobar(!FiltroRed.bloqueado.test(quieto), "descongelado se le siguen bloqueando");
        });
        h.succeed();
    }

    /**
     * Al congelado no le mueve nada del servidor (la pista de baile, el laberinto, una perla, la tirolina...: todo usa
     * {@code teleportTo}); solo la moderación (ir, traer).
     */
    @GameTest(template = Pruebas.VACIA)
    public static void alCongeladoNoLeMueveNada(GameTestHelper h) {
        ServerPlayer op = jugador(h, "op_mueve", false);
        // uno de verdad: al de mentira de Forge no le mueve teleportTo (su conexión no hace nada)
        ServerPlayer quieto = new PocionesComun.Mortal(h.getLevel(), new GameProfile(UUID.nameUUIDFromBytes("modmisc_quieto_mueve".getBytes()), "quieto_mueve"));
        Vec3 inicio = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1, 2, 1)));
        quieto.setPos(inicio.x, inicio.y, inicio.z);
        Agenda.revisar(quieto);
        conOps(h, Set.of(op), List.of(op, quieto), () -> {
            double x = quieto.getX(), y = quieto.getY(), z = quieto.getZ();
            quieto.teleportTo(x + 2.0D, y, z);
            comprobar(Math.abs(quieto.getX() - (x + 2.0D)) < 0.01D, "sin congelar no se mueve: la prueba no sirve");
            quieto.teleportTo(x, y, z);
            comprobar(Moderar.congelar(op, quieto.getUUID(), true), "no se congela");
            quieto.teleportTo(x + 4.0D, y, z + 4.0D);
            quieto.teleportTo(h.getLevel(), x - 3.0D, y, z, 0.0F, 0.0F);
            quieto.teleportRelative(1.0D, 0.0D, 1.0D);
            comprobar(quieto.position().distanceTo(new Vec3(x, y, z)) < 0.01D, "al congelado le mueve el servidor");
            // la moderación sí
            Moderacion.moverComoAdmin(() -> quieto.teleportTo(x + 1.0D, y, z));
            comprobar(Math.abs(quieto.getX() - (x + 1.0D)) < 0.01D, "la moderación no puede mover a un congelado");
            comprobar(pedirPanel(op, Moderacion.MODERAR, "traer", b -> b.writeUUID(quieto.getUUID())), "no deja traer a un congelado");
            comprobar(quieto.position().distanceTo(op.position()) < 0.01D, "traer no mueve al congelado");
        });
        h.succeed();
    }

    private static boolean pedirPanel(ServerPlayer j, String seccion, String accion, Consumer<FriendlyByteBuf> escribir) {
        Canal.nuevoSegundo();
        return PanelRed.despachar(j, seccion, accion, buf(escribir));
    }

    /** Un congelado no se sube a nada (atracciones, tirolinas, coches de choque...), y al congelarle se le baja. */
    @GameTest(template = Pruebas.VACIA)
    public static void congeladoNoSeSubeANada(GameTestHelper h) {
        ServerPlayer op = jugador(h, "op_monta", false), jinete = jugador(h, "jinete", false);
        Minecart vagon = EntityType.MINECART.create(h.getLevel());
        comprobar(vagon != null, "no se crea la vagoneta");
        vagon.moveTo(jinete.getX(), jinete.getY(), jinete.getZ());
        h.getLevel().addFreshEntity(vagon);
        conOps(h, Set.of(op), List.of(op, jinete), () -> {
            try {
                comprobar(jinete.startRiding(vagon, true), "sin congelar no se sube: la prueba no sirve");
                comprobar(Moderar.congelar(op, jinete.getUUID(), true), "no se congela");
                comprobar(!jinete.isPassenger(), "al congelarle no se baja");
                comprobar(!jinete.startRiding(vagon, true), "un congelado se sube a algo");
                Moderar.congelar(op, jinete.getUUID(), false);
                comprobar(jinete.startRiding(vagon, true), "descongelado no se puede subir");
            } finally {
                jinete.stopRiding();
                vagon.discard();
            }
        });
        h.succeed();
    }

    /** El teléfono de antes: ni el congelado ni el silenciado empiezan una llamada; el silenciado tampoco la coge. */
    @GameTest(template = Pruebas.VACIA)
    public static void telefonoViejo(GameTestHelper h) {
        ServerPlayer op = jugador(h, "op_tel", false), quien = jugador(h, "llama_tel", true);
        conOps(h, Set.of(op), List.of(op, quien), () -> {
            int llamar = com.miscelanea.movil.viejo.MovilRed.C_LLAMAR, coger = com.miscelanea.movil.viejo.MovilRed.C_CONTESTAR;
            comprobar(MovilServidor.seAtiende(quien, llamar, buf(b -> {})), "sin castigo no puede llamar: la prueba no sirve");
            Moderar.congelar(op, quien.getUUID(), true);
            comprobar(!MovilServidor.seAtiende(quien, llamar, buf(b -> {})), "un congelado empieza una llamada");
            comprobar(MovilServidor.seAtiende(quien, coger, buf(b -> {})), "un congelado no puede coger una llamada");
            Moderar.congelar(op, quien.getUUID(), false);
            Moderar.silenciar(op, quien.getUUID(), 0);
            comprobar(!MovilServidor.seAtiende(quien, llamar, buf(b -> {})), "un silenciado empieza una llamada");
            comprobar(!MovilServidor.seAtiende(quien, coger, buf(b -> {})), "un silenciado coge una llamada");
        });
        h.succeed();
    }

    /** Un op escucha una nota de voz de un chat de alguien: solo si está en un chat suyo, y queda apuntado. */
    @GameTest(template = Pruebas.VACIA)
    public static void oirNotaDeVozQuedaApuntado(GameTestHelper h) {
        ServerPlayer op = jugador(h, "op_oye", false), ana = jugador(h, "ana_voz", true), beto = jugador(h, "beto_voz", true);
        conOps(h, Set.of(op), List.of(op, ana, beto), () -> {
            Chat c = Chats.abrirPrivado(ana, beto.getUUID());
            comprobar(c != null, "no se abre el chat");
            CompoundTag nota = new CompoundTag();
            nota.putString("tipo", NotasVoz.TIPO);
            nota.putString("id", "0123456789abcdef");
            nota.putInt("ms", 1500);
            Chats.reiniciarTopes();
            comprobar(Chats.enviarCon(ana, c.id, "", nota) != null, "no se manda la nota: la prueba no sirve");
            String V = Moderacion.MOVILES;
            // una que no está en ese chat, no (ni queda apuntada)
            comprobar(!Moviles.oirNota(op, ana.getUUID(), c.id, "fedcba9876543210"), "se oye una nota que no está en el chat");
            // la de un chat que no es de quien se mira, tampoco
            comprobar(!Moviles.oirNota(op, op.getUUID(), c.id, "0123456789abcdef"), "se oye la nota de un chat de otro");
            comprobar(apuntadas(h, op, "oir_nota").isEmpty(), "queda apuntada una escucha que no se ha hecho");
            comprobar(pedirPanel(op, V, "oir_nota", b -> {
                b.writeUUID(ana.getUUID());
                b.writeVarInt(c.id);
                b.writeUtf("0123456789abcdef");
            }), "no deja oír la nota");
            List<DatosModeracion.Entrada> l = apuntadas(h, op, "oir_nota");
            comprobar(l.size() == 1 && ana.getUUID().equals(l.get(0).objetivo()) && l.get(0).detalle().contains("0123456789abcdef"),
                    "la escucha no queda apuntada: " + l);
            // la misma, otra vez enseguida, no se apunta dos veces
            Moviles.oirNota(op, ana.getUUID(), c.id, "0123456789abcdef");
            comprobar(apuntadas(h, op, "oir_nota").size() == 1, "la misma escucha se apunta dos veces seguidas");
            // sin ser op no se oye (la sección es solo de op)
            comprobar(!pedirPanel(beto, V, "oir_nota", b -> {
                b.writeUUID(ana.getUUID());
                b.writeVarInt(c.id);
                b.writeUtf("0123456789abcdef");
            }), "un jugador oye notas por el panel");
        });
        h.succeed();
    }

    /** El historial de llamadas de alguien sale del teléfono de antes (hasta que lleguen las llamadas nuevas). */
    @GameTest(template = Pruebas.VACIA)
    public static void historialDeLlamadasViejo(GameTestHelper h) {
        ServerPlayer op = jugador(h, "op_llamadas", false), carla = jugador(h, "carla_tel", true), dani = jugador(h, "dani_tel", true);
        MinecraftServer s = h.getLevel().getServer();
        MovilDatos d = MovilServidor.datos(s);
        d.perfil(carla.getUUID(), "carla_tel");
        d.perfil(dani.getUUID(), "dani_tel");
        d.registrar(carla.getUUID(), new MovilDatos.Registro(dani.getUUID(), 1000L, MovilDatos.R_PERDIDA, 0, false));
        d.registrar(carla.getUUID(), new MovilDatos.Registro(dani.getUUID(), 2000L, MovilDatos.R_SALIENTE, 65, true));
        ListTag l = Moviles.historialViejo(s, carla.getUUID());
        comprobar(l.size() >= 2, "el historial viejo no se lee");
        CompoundTag ultima = l.getCompound(0), antes = l.getCompound(1);
        comprobar(ultima.getByte("t") == Moviles.LLAMADA_HECHA && ultima.getBoolean("v") && ultima.getLong("d") == 65_000L,
                "la última llamada no cuadra: " + ultima);
        comprobar(antes.getByte("t") == Moviles.LLAMADA_PERDIDA && antes.getString("n").equals("dani_tel"), "la perdida no cuadra: " + antes);
        conOps(h, Set.of(op), List.of(op, carla, dani), () -> {
            comprobar(pedirPanel(op, Moderacion.MOVILES, "pedir_llamadas", b -> {
                b.writeUUID(carla.getUUID());
                b.writeVarInt(0);
            }), "no deja ver las llamadas");
            comprobar(apuntadas(h, op, "ver_llamadas").size() == 1, "ver las llamadas no queda apuntado");
        });
        h.succeed();
    }

    /** Un admin congelado mira (las acciones de pedir), pero no hace nada desde el panel. */
    @GameTest(template = Pruebas.VACIA)
    public static void adminCongeladoSoloPide(GameTestHelper h) {
        ServerPlayer op = jugador(h, "op_jefe", false), otroOp = jugador(h, "op_helado", false), victima = jugador(h, "victima_helada", false);
        conOps(h, Set.of(op, otroOp), List.of(op, otroOp, victima), () -> {
            // un op no congela a otro op: se congela a mano, como haría un castigo de antes de serlo
            DatosModeracion.de(h.getLevel().getServer()).castigoDe(otroOp.getUUID()).congelado = true;
            comprobar(Moderacion.congelado(otroOp), "no consta como congelado");
            comprobar(pedirPanel(otroOp, Moderacion.MODERAR, "pedir_estado", b -> b.writeUUID(victima.getUUID())), "un congelado no puede pedir");
            comprobar(!pedirPanel(otroOp, Moderacion.MODERAR, "silenciar", b -> {
                b.writeUUID(victima.getUUID());
                b.writeVarInt(0);
            }), "un congelado silencia desde el panel");
            comprobar(!Moderacion.silenciado(victima), "un congelado ha silenciado a alguien");
        });
        h.succeed();
    }
}
