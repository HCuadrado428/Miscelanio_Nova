package com.miscelanea.banco;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.movil.AppMovil;
import com.miscelanea.movil.Apps;
import com.miscelanea.movil.Movil;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.DatosChats;
import com.miscelanea.movil.red.MovilRed;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * El banco (traído de Nova 3): el dinero de cada jugador, guardado en el servidor ({@link DatosBanco}), y la app Banco
 * del móvil, que mueve saldo (Bizum) y, como en el banco de antes de Miscelánea, deja <b>enviar un objeto</b> del
 * inventario a otro jugador conectado. El efectivo entra y sale por el {@link Cajero}. El dinero va en las mismas
 * unidades que el banco de antes ({@link Dinero}: chips de OmegaChips o esmeraldas).
 *
 * <p><b>Las reglas del dinero.</b> Todo movimiento se hace entero en el hilo del servidor o no se hace: se comprueba
 * todo antes de tocar nada, los importes son enteros mayores que cero, ningún saldo baja de cero ni pasa de
 * {@link #SALDO_MAXIMO} (las cuentas se hacen sin desbordar un {@code long}), y lo que sale de una cuenta entra en
 * otra en la misma operación. Cada movimiento queda en el historial de la cuenta y en el registro del servidor con el
 * prefijo {@code [Banco]}.
 *
 * <p><b>Para otros sistemas</b> (el panel de admins): {@link #saldo}, {@link #mover}, {@link #historial} y
 * {@link #titulares}. No comprueban quién lo pide: eso es cosa de quien llama.
 *
 * <p>Lo que puede pedir un cliente (app {@code banco}): su {@code estado}, la {@code agenda}, un {@code bizum}, una página
 * del {@code historial} y decir que ya ha {@code visto} lo recibido. Lo que recibe: su {@code estado} (saldo y límites) al
 * entrar y cada vez que cambia, el {@code resultado} de cada Bizum que pide, los {@code movimientos} por páginas, y
 * {@code recibido} cuando le llega un Bizum.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class Banco {

    private Banco() {}

    public static final AppMovil APP = Apps.registrar(new AppMovil("banco", 5));

    /** Lo más que puede haber en una cuenta. */
    public static final long SALDO_MAXIMO = 999_999_999_999L;
    /** Cuántos movimientos van en cada página del historial. */
    public static final int POR_PAGINA = 20;
    /** Lo más que mide el concepto de un Bizum. */
    public static final int MAX_CONCEPTO = 40;
    /** Cuántos Bizum por segundo se le aceptan a un jugador: cada uno suena y avisa a quien lo recibe. */
    public static final int BIZUM_POR_SEGUNDO = 2;

    // las opciones de la configuración
    public static final String MAX_BIZUM = "banco.bizum.maximo", MAX_DIA = "banco.bizum.maximo_al_dia", HISTORIAL = "banco.historial",
            OBJETOS = "banco.objetos.activo";

    /** Por dónde se apunta cada movimiento en el registro del servidor. Solo se cambia en las pruebas. */
    public static Consumer<String> registro = linea -> Miscelanea.LOGGER.info(linea);
    /** El día de hoy (días desde 1970, hora del servidor), para el máximo diario. Solo se cambia en las pruebas. */
    public static LongSupplier hoy = () -> LocalDate.now().toEpochDay();

    /** Por jugador: en qué segundo del servidor hizo su último Bizum y cuántos lleva en él. */
    private static final Map<UUID, long[]> ENVIADOS = new HashMap<>();

    public static void definir(ForgeConfigSpec.Builder b) {
        ConfigServidor.definirEntero(b, MAX_BIZUM, 100000, 1, 1000000000, "Banco: lo máximo que se puede enviar en un Bizum (en chips de OmegaChips o en esmeraldas).");
        ConfigServidor.definirEntero(b, MAX_DIA, 500000, 1, 1000000000, "Banco: lo máximo que un jugador puede enviar por Bizum en un día (día de verdad, con la hora del servidor).");
        ConfigServidor.definirEntero(b, HISTORIAL, 200, 10, 2000, "Banco: cuántos movimientos se guardan en el historial de cada jugador. Al pasar de ahí se borran los más viejos.");
        ConfigServidor.definirBool(b, OBJETOS, true, "Banco: se puede enviar un objeto del inventario a otro jugador conectado (desde la app Banco).");
    }

    public static void registrar() {
        Movil.alEntrar(APP.id(), Banco::enviarEstado);
        MovilRed.alRecibir(APP.id(), "estado", (j, b) -> enviarEstado(j));
        MovilRed.alRecibir(APP.id(), "bizum", (j, b) -> {
            UUID a = b.readUUID();
            long n = b.readVarLong();
            String concepto = b.readUtf(MAX_CONCEPTO * 4);
            Resultado r = bizum(j, a, n, concepto);
            MovilRed.enviar(j, APP.id(), "resultado", x -> {
                x.writeVarInt(r.ordinal());
                x.writeVarLong(r.bien() ? n : 0);
            });
        });
        MovilRed.alRecibir(APP.id(), "objeto", (j, b) -> {
            UUID a = b.readUUID();
            int casilla = b.readVarInt(), cantidad = b.readVarInt();
            Resultado r = enviarObjeto(j, a, casilla, cantidad);
            MovilRed.enviar(j, APP.id(), "resultado", x -> {
                x.writeVarInt(r.ordinal());
                x.writeVarLong(0);
            });
        });
        MovilRed.alRecibir(APP.id(), "historial", (j, b) -> enviarPagina(j, b.readLong()));
        MovilRed.alRecibir(APP.id(), "visto", (j, b) -> visto(j));
        // la agenda, para elegir a quién: así el Bizum funciona aunque las apps Agenda y Chats estén apagadas
        MovilRed.alRecibir(APP.id(), "agenda", (j, b) -> Agenda.enviarLista(j));
        Cajero.registrar();
    }

    // el archivo se comprueba al arrancar (y si está roto, se dice ya; si hay banco de antes, se trae su saldo)
    @SubscribeEvent
    public static void arranca(ServerStartedEvent e) {
        DatosBanco.de(e.getServer());
    }

    @SubscribeEvent
    public static void parado(ServerStoppedEvent e) {
        ENVIADOS.clear();
        Cajero.vaciar();
    }

    // antes que el volcado normal de los datos guardados: el banco va al disco en este mismo hilo
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void tic(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.getServer() != null) alFinalDelTic(e.getServer());
    }

    @SubscribeEvent
    public static void sale(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID quien = e.getEntity().getUUID();
        ENVIADOS.remove(quien);
        Cajero.olvidar(quien);
        if (e.getEntity().getServer() != null) DatosBanco.volcar(e.getEntity().getServer());
    }

    // a los op, al entrar, que el banco está cerrado y por qué
    @SubscribeEvent
    public static void entra(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer j && j.hasPermissions(2) && cerrado(j.server))
            j.sendSystemMessage(Component.translatable("banco.miscelanea.cerrado.aviso_op").withStyle(ChatFormatting.RED));
    }

    /**
     * Al final de cada tic del servidor: si el banco ha cambiado, su archivo queda escrito en el disco (una vez por
     * tic como mucho), y en ese mismo momento se guarda a quien haya movido efectivo en el cajero. Así un cierre
     * brusco no deja las esmeraldas en un sitio y el saldo en otro.
     */
    public static void alFinalDelTic(MinecraftServer servidor) {
        DatosBanco.volcar(servidor);
        Cajero.guardarPendientes();
    }

    /** Si el banco está cerrado porque su archivo no se pudo leer al arrancar. */
    public static boolean cerrado(MinecraftServer servidor) {
        return DatosBanco.roto(servidor);
    }

    // ------------------------------------------------------------------ para otros sistemas

    /** El saldo de esa persona (0 si nunca ha tenido cuenta). */
    public static long saldo(MinecraftServer servidor, UUID quien) {
        DatosBanco.Cuenta c = DatosBanco.de(servidor).siTiene(quien);
        return c == null ? 0 : c.saldo;
    }

    /** Quiénes tienen cuenta en el banco. */
    public static Set<UUID> titulares(MinecraftServer servidor) {
        return DatosBanco.de(servidor).titulares();
    }

    /**
     * Hasta {@code cuantos} movimientos de esa persona anteriores al número {@code antesDe} ({@code Long.MAX_VALUE}
     * para empezar por el último), del más nuevo al más viejo.
     */
    public static List<Movimiento> historial(MinecraftServer servidor, UUID quien, long antesDe, int cuantos) {
        DatosBanco.Cuenta c = DatosBanco.de(servidor).siTiene(quien);
        return c == null || cuantos <= 0 ? List.of() : DatosBanco.pagina(c, antesDe, cuantos);
    }

    /**
     * Un ajuste hecho por el servidor o por un admin: suma ({@code cambio} positivo) o resta (negativo) dinero a una
     * cuenta. Es la única forma de crear o destruir dinero, y queda apuntada como «ajuste» en el historial y en el
     * registro. No comprueba quién lo pide.
     *
     * @param motivo lo que se verá en el historial (quién lo hizo, por qué)
     * @return si se ha hecho: no, si el cambio es cero, si dejaría el saldo en negativo o si pasaría del máximo
     */
    public static boolean mover(MinecraftServer servidor, UUID cuenta, long cambio, String motivo) {
        return mover(servidor, cuenta, cambio, motivo, null);
    }

    /**
     * Como {@link #mover(MinecraftServer, UUID, long, String)}, apuntando en el registro quién lo ha hecho (un admin desde
     * el panel). En el historial de la cuenta solo sale el motivo.
     *
     * @param autor quién lo hace (null: el servidor)
     */
    public static boolean mover(MinecraftServer servidor, UUID cuenta, long cambio, String motivo, String autor) {
        if (cuenta == null || cambio == 0 || cerrado(servidor)) return false;
        DatosBanco d = DatosBanco.de(servidor);
        DatosBanco.Cuenta c = d.cuenta(cuenta);
        if (cambio > 0 ? cambio > SALDO_MAXIMO - c.saldo : cambio < -c.saldo) return false;
        c.saldo += cambio;
        String limpio = Chats.limpiar(motivo);
        if (limpio.length() > MAX_CONCEPTO) limpio = limpio.substring(0, MAX_CONCEPTO);
        d.anotar(c, Movimiento.AJUSTE, null, "", cambio, limpio, tope());
        d.cambiado();
        apuntar("Ajuste a " + nombre(servidor, cuenta) + ": " + (cambio > 0 ? "+" : "") + cambio + " (saldo " + c.saldo + "). Motivo: "
                + (limpio.isEmpty() ? "sin motivo" : limpio) + (autor == null ? "" : ". Lo ha hecho " + autor));
        ServerPlayer j = Agenda.conectado(cuenta);
        if (j != null) enviarEstado(j);
        return true;
    }

    /**
     * Pasa dinero de una cuenta a otra: resta a una y suma a la otra en la misma operación, o no hace nada. Es la
     * puerta de dentro del Bizum: no mira agenda, móvil ni topes (eso lo hace {@link #bizum}), así que no se le pasa
     * nada que venga de un cliente sin mirarlo antes.
     */
    public static Resultado transferir(MinecraftServer servidor, UUID de, UUID a, long n, String concepto) {
        if (cerrado(servidor)) return Resultado.CERRADO;
        if (de == null || a == null || de.equals(a)) return Resultado.DESTINATARIO;
        if (n <= 0) return Resultado.IMPORTE;
        DatosBanco d = DatosBanco.de(servidor);
        DatosBanco.Cuenta origen = d.cuenta(de), destino = d.cuenta(a);
        if (n > origen.saldo) return Resultado.SIN_SALDO;
        if (n > SALDO_MAXIMO - destino.saldo) return Resultado.LLENO;
        String limpio = Chats.limpiar(concepto);
        if (limpio.length() > MAX_CONCEPTO) return Resultado.CONCEPTO;

        origen.saldo -= n;
        destino.saldo += n;
        String nombreDe = nombre(servidor, de), nombreA = nombre(servidor, a);
        d.anotar(origen, Movimiento.ENVIADO, a, nombreA, -n, limpio, tope());
        Movimiento recibido = d.anotar(destino, Movimiento.RECIBIDO, de, nombreDe, n, limpio, tope());
        destino.sinVer = Math.min(999, destino.sinVer + 1);
        d.cambiado();
        apuntar("Bizum de " + nombreDe + " a " + nombreA + ": " + n + (limpio.isEmpty() ? "" : " («" + limpio + "»)")
                + " (saldos " + origen.saldo + " y " + destino.saldo + ")");

        // a quien envía y a quien recibe se les manda siempre lo mismo, esté quien esté conectado y lo vea quien lo vea
        ServerPlayer emisor = Agenda.conectado(de), receptor = Agenda.conectado(a);
        if (emisor != null) enviarEstado(emisor);
        if (receptor != null) {
            enviarEstado(receptor);
            // con el móvil retenido por un admin no suena ni avisa (el Bizum le llega igual)
            boolean avisar = Movil.tieneMovil(receptor) && !MovilRed.retenido.test(receptor);
            MovilRed.enviar(receptor, APP.id(), "recibido", b -> {
                recibido.escribir(b);
                b.writeBoolean(avisar);
            });
        }
        return Resultado.HECHO;
    }

    // ------------------------------------------------------------------ la app del móvil

    /**
     * Un Bizum de ese jugador a otra persona, con todas sus reglas: llevar móvil, que la otra persona salga en su
     * agenda (lleva móvil o lo llevaba al salir; da igual que esté conectada, desconectada o en vanish), que no sea él
     * mismo, importe mayor que cero y dentro de los topes, y saldo suficiente.
     */
    public static Resultado bizum(ServerPlayer de, UUID a, long n, String concepto) {
        MinecraftServer s = de.server;
        if (cerrado(s)) return Resultado.CERRADO;
        if (!Movil.tieneMovil(de)) return Resultado.SIN_MOVIL;
        if (a == null || de.getUUID().equals(a) || !enAgenda(s, a)) return Resultado.DESTINATARIO;
        if (n <= 0) return Resultado.IMPORTE;
        if (Chats.limpiar(concepto).length() > MAX_CONCEPTO) return Resultado.CONCEPTO;
        if (n > ConfigServidor.entero(MAX_BIZUM)) return Resultado.TOPE;
        DatosBanco d = DatosBanco.de(s);
        DatosBanco.Cuenta c = d.cuenta(de.getUUID());
        if (n > c.saldo) return Resultado.SIN_SALDO;
        if (n > quedaHoy(c)) return Resultado.TOPE_DIARIO;
        if (!dentroDelTope(de)) return Resultado.DEPRISA;
        // se apunta antes de mover: así el estado que sale de la transferencia ya lleva lo enviado hoy
        long dia = hoy.getAsLong(), antes = c.dia == dia ? c.enviadoHoy : 0;
        c.dia = dia;
        c.enviadoHoy = antes + n;
        Resultado r = transferir(s, de.getUUID(), a, n, concepto);
        if (r != Resultado.HECHO) {
            c.enviadoHoy = antes;
            enviarEstado(de);
        } else com.miscelanea.logros.LogrosMiscelanea.dar(de, "bizum");
        d.cambiado();
        return r;
    }

    /** Lo más largo que se apunta del nombre de un objeto enviado. */
    public static final int MAX_NOMBRE_OBJETO = 48;

    /**
     * Ese jugador envía a otro un objeto de su inventario (de Miscelánea, con las reglas de Nova 3): que esté encendido
     * en la configuración, que no esté en creativo (ahí los objetos salen de la nada), que lleve el móvil, que quien
     * recibe salga en su agenda y esté conectado (y se le vea: a quien está en vanish no se le puede mandar nada, y la
     * respuesta es la misma que con alguien desconectado), que no sea él mismo, una casilla de las 36 con algo que no
     * sea un móvil, una cantidad entre 1 y lo que hay, y que a quien recibe le quepa entero: si no cabe, no se envía
     * nada (nunca va al suelo). Queda en el historial de los dos y en el registro, y los dos quedan guardados en el
     * disco al acabar el tic, a la vez que el banco: un cuelgue justo después no puede dejar el objeto en los dos
     * inventarios.
     */
    public static Resultado enviarObjeto(ServerPlayer de, UUID a, int casilla, int cantidad) {
        MinecraftServer s = de.server;
        if (!ConfigServidor.bool(OBJETOS)) return Resultado.APAGADO;
        if (cerrado(s)) return Resultado.CERRADO;
        if (de.isCreative()) return Resultado.CREATIVO;
        if (!Movil.tieneMovil(de)) return Resultado.SIN_MOVIL;
        if (a == null || de.getUUID().equals(a) || !enAgenda(s, a)) return Resultado.DESTINATARIO;
        ServerPlayer receptor = Agenda.conectado(a);
        if (receptor == null || !Agenda.seVeConectado(de, a) || Agenda.comoDesconectado.test(a)) return Resultado.DESCONECTADO;
        Inventory inv = de.getInventory();
        if (casilla < 0 || casilla >= inv.items.size()) return Resultado.OBJETO;
        ItemStack pila = inv.items.get(casilla);
        if (pila.isEmpty() || MovilRegistro.esMovil(pila) || cantidad <= 0 || cantidad > pila.getCount()) return Resultado.OBJETO;
        ItemStack envio = pila.copyWithCount(cantidad);
        if (cabe(receptor.getInventory(), envio) < cantidad) return Resultado.NO_CABE;
        if (!dentroDelTope(de)) return Resultado.DEPRISA;

        pila.shrink(cantidad);
        if (pila.isEmpty()) inv.items.set(casilla, ItemStack.EMPTY);
        inv.setChanged();
        // add() vacía la pila que recibe: lo que se apunta se saca antes
        String nombreObjeto = Chats.limpiar(envio.getHoverName().getString());
        net.minecraft.resources.ResourceLocation idObjeto = ForgeRegistries.ITEMS.getKey(envio.getItem());
        receptor.getInventory().add(envio);
        receptor.getInventory().setChanged();

        if (nombreObjeto.length() > MAX_NOMBRE_OBJETO) nombreObjeto = nombreObjeto.substring(0, MAX_NOMBRE_OBJETO);
        String que = cantidad + "x " + nombreObjeto;
        DatosBanco d = DatosBanco.de(s);
        DatosBanco.Cuenta origen = d.cuenta(de.getUUID()), destino = d.cuenta(a);
        String nombreDe = nombre(s, de.getUUID()), nombreA = nombre(s, a);
        d.anotar(origen, Movimiento.OBJETO_ENVIADO, a, nombreA, 0, que, tope());
        Movimiento recibido = d.anotar(destino, Movimiento.OBJETO_RECIBIDO, de.getUUID(), nombreDe, 0, que, tope());
        destino.sinVer = Math.min(999, destino.sinVer + 1);
        d.cambiado();
        apuntar("Objeto de " + nombreDe + " a " + nombreA + ": " + idObjeto + " x" + cantidad
                + " («" + nombreObjeto + "»)");
        // los dos inventarios han cambiado: al disco al acabar el tic, a la vez que el banco
        Cajero.guardarAlAcabarElTic(de);
        Cajero.guardarAlAcabarElTic(receptor);
        enviarEstado(de);
        enviarEstado(receptor);
        boolean avisar = Movil.tieneMovil(receptor) && !MovilRed.retenido.test(receptor);
        MovilRed.enviar(receptor, APP.id(), "recibido", b -> {
            recibido.escribir(b);
            b.writeBoolean(avisar);
        });
        return Resultado.HECHO;
    }

    /** Cuántos de ese objeto caben en ese inventario (en montones empezados iguales y en casillas vacías). */
    static int cabe(Inventory inv, ItemStack que) {
        int tope = Math.min(que.getMaxStackSize(), inv.getMaxStackSize()), n = 0;
        for (ItemStack s : inv.items) {
            if (s.isEmpty()) n += tope;
            else if (ItemStack.isSameItemSameTags(s, que)) n += Math.max(0, Math.min(tope, s.getMaxStackSize()) - s.getCount());
            if (n >= que.getCount()) return n;
        }
        return n;
    }

    /** Si esa persona sale en las agendas: el servidor la ha visto y lleva móvil (o lo llevaba al salir). */
    private static boolean enAgenda(MinecraftServer servidor, UUID quien) {
        return DatosChats.de(servidor).persona(quien) != null && Agenda.conMovil(servidor, quien);
    }

    /** Lo que esa cuenta puede enviar todavía hoy por Bizum. */
    private static long quedaHoy(DatosBanco.Cuenta c) {
        long enviado = c.dia == hoy.getAsLong() ? c.enviadoHoy : 0;
        return Math.max(0, ConfigServidor.entero(MAX_DIA) - enviado);
    }

    private static boolean dentroDelTope(ServerPlayer a) {
        long segundo = a.server.getTickCount() / 20;
        long[] suyo = ENVIADOS.computeIfAbsent(a.getUUID(), u -> new long[2]);
        if (suyo[0] != segundo) {
            suyo[0] = segundo;
            suyo[1] = 0;
        }
        return ++suyo[1] <= BIZUM_POR_SEGUNDO;
    }

    /** Pone a cero los topes de Bizum por segundo (para las pruebas, que hacen muchos seguidos). */
    public static void reiniciarTopes() {
        ENVIADOS.clear();
    }

    /** Manda a ese jugador su saldo, los límites del servidor y cuántos Bizum tiene sin ver. Nunca el historial. */
    public static void enviarEstado(ServerPlayer j) {
        DatosBanco.Cuenta c = DatosBanco.de(j.server).siTiene(j.getUUID());
        long saldo = c == null ? 0 : c.saldo, queda = c == null ? ConfigServidor.entero(MAX_DIA) : quedaHoy(c);
        int sinVer = c == null ? 0 : c.sinVer;
        MovilRed.enviar(j, APP.id(), "estado", b -> {
            b.writeVarLong(saldo);
            b.writeVarInt(ConfigServidor.entero(MAX_BIZUM));
            b.writeVarLong(queda);
            b.writeVarInt(MAX_CONCEPTO);
            b.writeVarInt(sinVer);
            b.writeBoolean(ConfigServidor.bool(OBJETOS));
        });
    }

    /** Manda a ese jugador una página de su historial: los {@link #POR_PAGINA} movimientos anteriores a {@code antesDe}. */
    public static void enviarPagina(ServerPlayer j, long antesDe) {
        DatosBanco.Cuenta c = DatosBanco.de(j.server).siTiene(j.getUUID());
        List<Movimiento> pagina = c == null ? List.of() : DatosBanco.pagina(c, antesDe, POR_PAGINA);
        boolean hayMas = !pagina.isEmpty() && c.movimientos.peekFirst().n() < pagina.get(pagina.size() - 1).n();
        MovilRed.enviar(j, APP.id(), "movimientos", b -> {
            b.writeBoolean(hayMas);
            b.writeCollection(pagina, (x, m) -> m.escribir(x));
        });
    }

    /** Ese jugador ha mirado el banco: ya no tiene Bizum sin ver. */
    public static void visto(ServerPlayer j) {
        DatosBanco d = DatosBanco.de(j.server);
        DatosBanco.Cuenta c = d.siTiene(j.getUUID());
        if (c == null || c.sinVer == 0) return;
        c.sinVer = 0;
        d.cambiado();
        enviarEstado(j);
    }

    // ------------------------------------------------------------------ piezas

    /** Cuántos movimientos guarda el historial de cada cuenta. */
    static int tope() {
        return ConfigServidor.entero(HISTORIAL);
    }

    /** Cómo se llama esa persona para el registro y los historiales. */
    static String nombre(MinecraftServer servidor, UUID quien) {
        DatosChats.Persona p = DatosChats.de(servidor).persona(quien);
        return p == null || p.nombre.isEmpty() ? quien.toString() : p.nombre;
    }

    /** Apunta un movimiento en el registro del servidor. */
    static void apuntar(String que) {
        registro.accept("[Banco] " + que);
    }
}
