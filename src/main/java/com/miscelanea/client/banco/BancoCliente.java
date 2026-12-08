package com.miscelanea.client.banco;

import com.miscelanea.banco.Banco;
import com.miscelanea.banco.Cajero;
import com.miscelanea.banco.Movimiento;
import com.miscelanea.banco.Resultado;
import com.miscelanea.client.movil.AppCliente;
import com.miscelanea.client.movil.AppsCliente;
import com.miscelanea.client.movil.MovilCliente;
import com.miscelanea.client.movil.MovilScreen;
import com.miscelanea.client.movil.chats.AvisoChat;
import com.miscelanea.client.movil.ui.Ui;
import com.miscelanea.client.base.CanalCliente;
import com.miscelanea.client.movil.chats.ChatsCliente;
import com.miscelanea.client.movil.chats.VistaContacto;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

/**
 * El banco en el cliente: lo que el servidor ha contado (saldo, límites, las páginas del historial que se han pedido)
 * y el registro de la app Banco y de la pantalla del cajero. El cliente no decide nada: pide y enseña.
 */
public final class BancoCliente {

    private BancoCliente() {}

    /** Mi saldo y los límites del servidor (llegan al entrar y cada vez que cambian). */
    public static long saldo, quedaHoy;
    public static int maxBizum = 10000, maxConcepto = Banco.MAX_CONCEPTO, sinVer;
    public static boolean estadoRecibido;
    /** Si el servidor deja enviar objetos desde el banco. */
    public static boolean objetos;

    /** Los movimientos que se tienen, del más nuevo al más viejo. */
    public static final TreeMap<Long, Movimiento> MOVIMIENTOS = new TreeMap<>(Comparator.reverseOrder());
    /** Si en el servidor quedan movimientos más viejos que los que se tienen, y si ya ha llegado alguna página. */
    public static boolean hayMas, historialRecibido;
    /** Si el saldo ha cambiado desde que se pidió el historial: hay que volver a pedirlo. */
    public static boolean historialViejo = true;
    private static boolean pidiendo;
    private static long pedidoAntesDe;

    /** Cómo acabó el último Bizum que se pidió, y cuántos resultados han llegado (para saber cuándo llega uno nuevo). */
    public static Resultado ultimoResultado = Resultado.HECHO;
    public static int resultados;

    public static String app() {
        return Banco.APP.id();
    }

    /** Pide la primera página del historial (la más nueva); al llegar sustituye a lo que hubiera. */
    public static void pedirHistorial() {
        pedir(Long.MAX_VALUE);
        historialViejo = false;
    }

    /** Pide la página siguiente (más vieja) si la hay y no se está pidiendo ya otra. */
    public static void pedirMas() {
        if (pidiendo || !hayMas || MOVIMIENTOS.isEmpty()) return;
        pedir(MOVIMIENTOS.lastKey());
    }

    private static void pedir(long antesDe) {
        pidiendo = true;
        pedidoAntesDe = antesDe;
        MovilCliente.accion(app(), "historial", b -> b.writeLong(antesDe));
    }

    public static boolean pidiendo() {
        return pidiendo;
    }

    public static void bizum(java.util.UUID aQuien, long importe, String concepto) {
        MovilCliente.accion(app(), "bizum", b -> {
            b.writeUUID(aQuien);
            b.writeVarLong(importe);
            b.writeUtf(concepto);
        });
    }

    /** Pide algo al servidor en el cajero de esa posición ({@code importe} solo para ingresar y retirar una cantidad). */
    public static void cajero(String accion, BlockPos pos, Long importe) {
        CanalCliente.accion(Cajero.CANAL.id, Cajero.GRUPO, accion, b -> {
            b.writeBlockPos(pos);
            if (importe != null) b.writeVarLong(importe);
        });
    }

    /** Compra fichas de recreativa en el cajero de esa posición. */
    public static void fichas(BlockPos pos, int cuantas) {
        CanalCliente.accion(Cajero.CANAL.id, Cajero.GRUPO, "fichas", b -> {
            b.writeBlockPos(pos);
            b.writeVarInt(cuantas);
        });
    }

    /** Envía a esa persona esa cantidad de lo que hay en esa casilla del inventario. */
    public static void objeto(java.util.UUID aQuien, int casilla, int cantidad) {
        MovilCliente.accion(app(), "objeto", b -> {
            b.writeUUID(aQuien);
            b.writeVarInt(casilla);
            b.writeVarInt(cantidad);
        });
    }

    private static boolean viendoElBanco() {
        return Minecraft.getInstance().screen instanceof MovilScreen m && m.vista() instanceof VistaBanco;
    }

    private static void limpiar() {
        saldo = 0;
        quedaHoy = 0;
        sinVer = 0;
        estadoRecibido = false;
        MOVIMIENTOS.clear();
        hayMas = false;
        historialRecibido = false;
        historialViejo = true;
        pidiendo = false;
    }

    public static void registrar() {
        AppsCliente.registrar(new AppCliente(Banco.APP, Ui.APP_BANCO, VistaBanco::new, () -> sinVer));
        MovilCliente.alSalir(BancoCliente::limpiar);
        // en la ficha de un contacto: un Bizum (y enviarle un objeto)
        VistaContacto.registrarBoton(new VistaContacto.Boton(Ui.G_ENVIAR, Ui.ACENTO, "banco.miscelanea.bizum",
                c -> MovilCliente.APPS_ACTIVAS.contains(app()), (movil, c) -> movil.abrir(new VistaBizumImporte(c))));

        MovilCliente.alRecibir(app(), "estado", b -> {
            long antes = saldo;
            saldo = b.readVarLong();
            maxBizum = b.readVarInt();
            quedaHoy = b.readVarLong();
            maxConcepto = b.readVarInt();
            sinVer = b.readVarInt();
            objetos = b.isReadable() && b.readBoolean();
            if (saldo != antes || !estadoRecibido) historialViejo = true;
            estadoRecibido = true;
            if (Minecraft.getInstance().screen instanceof CajeroScreen c) c.saldo(saldo);
        });
        MovilCliente.alRecibir(app(), "movimientos", b -> {
            boolean mas = b.readBoolean();
            List<Movimiento> pagina = b.readList(Movimiento::leer);
            if (pedidoAntesDe == Long.MAX_VALUE) MOVIMIENTOS.clear();
            for (Movimiento m : pagina) MOVIMIENTOS.put(m.n(), m);
            // lo de "quedan más" solo vale si esta página es la más vieja que se tiene
            if (pagina.isEmpty() || MOVIMIENTOS.lastKey() >= pagina.get(pagina.size() - 1).n()) hayMas = mas;
            historialRecibido = true;
            pidiendo = false;
        });
        MovilCliente.alRecibir(app(), "resultado", b -> {
            ultimoResultado = Resultado.deNumero(b.readVarInt());
            b.readVarLong();
            resultados++;
        });
        MovilCliente.alRecibir(app(), "recibido", b -> {
            Movimiento m = Movimiento.leer(b);
            boolean avisar = b.readBoolean();
            historialViejo = true;
            if (!avisar || viendoElBanco()) return;
            String texto = m.tipo().equals(Movimiento.OBJETO_RECIBIDO) ? m.concepto()
                    : "+" + BancoUi.importe(m.cantidad()) + (m.concepto().isEmpty() ? "" : " · " + m.concepto());
            AvisoChat.mostrar(Ui.APP_BANCO, I18n.get(m.tipo().equals(Movimiento.OBJETO_RECIBIDO) ? "banco.miscelanea.aviso_objeto" : "banco.miscelanea.aviso",
                    m.nombre()), texto);
            ChatsCliente.sonarAviso();
        });

        // el cajero: el servidor dice cuándo se abre la pantalla y cómo acaba cada operación
        CanalCliente.alRecibir(Cajero.CANAL.id, Cajero.GRUPO, "abrir", b -> {
            Minecraft mc = Minecraft.getInstance();
            BlockPos pos = b.readBlockPos();
            long suSaldo = b.readVarLong();
            // si el cajero no le va a dejar mover nada (está en creativo, el banco está cerrado), la pantalla lo dice al abrirse
            int aviso = b.isReadable() ? b.readVarInt() : 0;
            int precioFicha = b.isReadable() ? b.readVarInt() : -1;
            if (mc.screen == null || mc.screen instanceof CajeroScreen) {
                CajeroScreen pantalla = new CajeroScreen(pos, suSaldo, precioFicha);
                if (aviso > 0) pantalla.aviso(Resultado.deNumero(aviso - 1));
                mc.setScreen(pantalla);
            }
        });
        CanalCliente.alRecibir(Cajero.CANAL.id, Cajero.GRUPO, "resultado", b -> {
            if (Minecraft.getInstance().screen instanceof CajeroScreen c)
                c.resultado(Resultado.deNumero(b.readVarInt()), b.readVarLong(), b.readVarLong(), b.readVarLong());
        });
    }
}
