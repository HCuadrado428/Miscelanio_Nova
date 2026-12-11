package com.miscelanea.client.prueba;

import com.miscelanea.admin.moderar.DatosModeracion;
import com.miscelanea.admin.moderar.Moderacion;
import com.miscelanea.client.admin.PanelCliente;
import com.miscelanea.client.admin.PanelScreen;
import com.miscelanea.client.admin.moderar.ModeracionCliente;
import com.miscelanea.client.admin.moderar.VistaMoviles;
import com.miscelanea.movil.Movil;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.llamadas.Llamadas;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;
import java.util.function.LongSupplier;

import static com.miscelanea.client.prueba.PruebaCI.enServidor;
import static com.miscelanea.client.prueba.PruebaCI.paso;
import static com.miscelanea.client.prueba.PruebaCI.sin;

/**
 * Los pasos de la junta 2 (capturas 570 a 579): lo que une las llamadas del móvil con la moderación. Dos jugadores de
 * mentira, Dani y Eva, se llaman; el admin ve el historial de llamadas de Dani desde la sección Móvil del panel, y eso
 * queda apuntado en «Lecturas».
 */
final class PasosJunta2 {

    private PasosJunta2() {}

    private static UUID persona(String nombre) {
        return UUID.nameUUIDFromBytes(("prueba:" + nombre).getBytes());
    }

    private static final UUID DANI = persona("Dani");

    private static ServerPlayer deMentira(ServerPlayer sp, String nombre) {
        ServerPlayer j = net.minecraftforge.common.util.FakePlayerFactory.get(sp.serverLevel(), new com.mojang.authlib.GameProfile(persona(nombre), nombre));
        if (!Movil.tieneMovil(j)) j.getInventory().setItem(0, new ItemStack(MovilRegistro.MOVIL.get()));
        Agenda.revisar(j);
        return j;
    }

    private static VistaMoviles moviles() {
        if (!(Minecraft.getInstance().screen instanceof PanelScreen p) || !(p.vista() instanceof VistaMoviles v))
            throw new IllegalStateException("no está abierta la sección Móvil");
        return v;
    }

    static void definir() {
        Minecraft mc = Minecraft.getInstance();
        sin("junta2_preparar", 20, () -> {
            mc.setScreen(null);
            enServidor(sp -> {
                ServerPlayer dani = deMentira(sp, "Dani"), eva = deMentira(sp, "Eva");
                // tres llamadas en el historial de Dani: una videollamada de 2:05 a Eva, una de Eva que no coge y una de 0:40
                LongSupplier antes = Llamadas.reloj;
                long[] t = {System.currentTimeMillis() - 7_200_000L};
                Llamadas.reloj = () -> t[0];
                try {
                    PruebaCI.comprobar("Dani no puede llamar a Eva", Llamadas.llamar(dani, eva.getUUID(), true) != null);
                    PruebaCI.comprobar("Eva no coge", Llamadas.coger(eva));
                    t[0] += 125_000L;
                    Llamadas.colgar(dani);
                    t[0] += 600_000L;
                    PruebaCI.comprobar("Eva no puede llamar a Dani", Llamadas.llamar(eva, dani.getUUID(), false) != null);
                    Llamadas.colgar(eva);
                    t[0] += 600_000L;
                    PruebaCI.comprobar("Eva no puede volver a llamar a Dani", Llamadas.llamar(eva, dani.getUUID(), false) != null);
                    PruebaCI.comprobar("Dani no coge", Llamadas.coger(dani));
                    t[0] += 40_000L;
                    Llamadas.colgar(eva);
                } finally {
                    Llamadas.reloj = antes;
                }
                // cada llamada, al registro de moderación (en su cola)
                PruebaCI.comprobar("las llamadas no han ido al registro de moderación", DatosModeracion.de(sp.server).llamadas(3).stream()
                        .filter(e -> e.tipo().equals(Moderacion.LLAMADA) && (e.autorNombre().equals("Dani") || e.autorNombre().equals("Eva"))).count() == 3);
            });
        });

        // el historial de llamadas de Dani, desde la sección Móvil
        paso("570_moviles_llamadas", 30, () -> {
            PruebaCI.comprobar("no se abre la sección Móvil", PanelCliente.abrir(Moderacion.MOVILES));
            moviles().elegir(DANI);
            moviles().modo(VistaMoviles.LLAMADAS);
        });
        sin("junta2_llamadas_comprobar", 5, () -> {
            PruebaCI.comprobar("no llega el historial de llamadas de Dani (" + ModeracionCliente.LLAMADAS.size() + ")",
                    DANI.equals(ModeracionCliente.llamadasDe) && ModeracionCliente.LLAMADAS.size() == 3
                            && ModeracionCliente.LLAMADAS.get(0).ms() == 40_000L && ModeracionCliente.LLAMADAS.get(2).video());
            enServidor(sp -> PruebaCI.comprobar("mirar las llamadas no ha quedado apuntado", !DatosModeracion.de(sp.server)
                    .pagina(e -> e.tipo().equals("ver_llamadas") && DANI.equals(e.objetivo()), Long.MAX_VALUE, 1).isEmpty()));
        });
        paso("571_moviles_lecturas_llamadas", 15, () -> moviles().modo(VistaMoviles.LECTURAS));
        sin("junta2_cerrar", 5, () -> mc.setScreen(null));
    }
}
