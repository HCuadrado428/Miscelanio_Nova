package com.miscelanea.client.prueba;

import com.miscelanea.admin.Creativo;
import com.miscelanea.admin.DatosAdmin;
import com.miscelanea.admin.Etiquetas;
import com.miscelanea.admin.LimiteCreativo;
import com.miscelanea.admin.Panel;
import com.miscelanea.admin.Rango;
import com.miscelanea.admin.eventos.carrera.Premio;
import com.miscelanea.banco.Banco;
import com.miscelanea.client.banco.VistaBanco;
import com.miscelanea.client.movil.chats.VistaAgenda;
import com.miscelanea.client.pociones.VistaPociones;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.pociones.Pocion;
import com.miscelanea.pociones.Pociones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static com.miscelanea.client.prueba.PruebaCI.comprobar;
import static com.miscelanea.client.prueba.PruebaCI.enServidor;
import static com.miscelanea.client.prueba.PruebaCI.paso;
import static com.miscelanea.client.prueba.PruebaCI.sin;

/**
 * Los pasos de la junta (capturas 400 a 419): el móvil, el panel de admins y las pociones enchufados entre sí
 * ({@code Enchufes} y {@code EnchufesCliente}). Un premio en dinero que llega al banco del móvil, un admin en vanish en
 * la agenda de alguien que no le puede ver, y en el cliente, los vetos del creativo y el vanish de las pociones.
 */
final class PasosJunta {

    private PasosJunta() {}

    /** El jugador de mentira de los pasos del móvil, conectado con su móvil. */
    private static final UUID AMIGO = UUID.nameUUIDFromBytes("Dtuoncat".getBytes(StandardCharsets.UTF_8));

    private static Predicate<ServerPlayer> esOpAntes;
    private static String rangoAntes;
    private static long saldoAntes;

    static void definir() {
        Minecraft mc = Minecraft.getInstance();

        // ---- panel ↔ banco: el premio de un evento llega al banco del móvil
        sin("junta_premio", 20, () -> {
            mc.setScreen(null);
            enServidor(sp -> {
                sp.getInventory().clearContent();
                sp.getInventory().setItem(8, new ItemStack(MovilRegistro.MOVIL.get()));
                Agenda.revisar(sp);
                comprobar("el banco no está enchufado a los premios", Premio.banco != null && Premio.maxDinero() > 0);
                saldoAntes = Banco.saldo(sp.server, sp.getUUID());
                long pagado = new Premio(Items.AIR, 0, 250).entregar(sp, "Búsqueda del tesoro", 1, sp.getGameProfile().getName());
                comprobar("el premio no llega al banco: " + pagado, pagado == 250 && Banco.saldo(sp.server, sp.getUUID()) == saldoAntes + 250);
            });
        });
        paso("400_junta_banco_premio", 40, () -> PasosMovil.enMovil(new VistaBanco()));

        // ---- panel ↔ móvil: un admin en vanish, visto por quien no puede verle (el de la prueba, un rato sin ser op)
        sin("junta_vanish", 20, () -> {
            mc.setScreen(null);
            enServidor(sp -> {
                DatosAdmin d = DatosAdmin.de(sp.server);
                esOpAntes = Panel.esOp;
                Rango r = d.rangoDe(sp.getUUID());
                rangoAntes = r == null ? "" : r.id();
                Panel.esOp = j -> false;
                d.asignar(sp.getUUID(), "");
                d.vanish(AMIGO, true);
                Panel.refrescar(sp.server);
                comprobar("la agenda enseña conectado a quien está en vanish", !Agenda.seVeConectado(sp, AMIGO));
                comprobar("al que está en vanish se le puede abrir un chat nuevo", !com.miscelanea.movil.chats.Chats.permisoAbrir.test(sp, AMIGO));
            });
        });
        paso("401_junta_agenda_vanish", 40, () -> PasosMovil.enMovil(new VistaAgenda(VistaAgenda.Modo.AGENDA, -1)));
        sin("junta_vanish_quitar", 10, () -> {
            mc.setScreen(null);
            enServidor(sp -> {
                DatosAdmin d = DatosAdmin.de(sp.server);
                d.vanish(AMIGO, false);
                Panel.esOp = esOpAntes;
                d.asignar(sp.getUUID(), rangoAntes);
                Panel.refrescar(sp.server);
                comprobar("fuera del vanish no se le ve conectado", Agenda.seVeConectado(sp, AMIGO));
                Banco.mover(sp.server, sp.getUUID(), -250, "deshacer la prueba");
                sp.getInventory().clearContent();
            });
        });

        // ---- en el cliente: los vetos del creativo (las pociones de admin) y el vanish en lo que dibujan las pociones
        sin("junta_cliente", 5, () -> {
            LimiteCreativo l = new LimiteCreativo(Set.of(), Set.of(Creativo.id(Items.POTION), Creativo.id(Items.SPLASH_POTION),
                    Creativo.id(Items.TIPPED_ARROW)));
            int vetadas = 0;
            for (Pocion p : Pociones.todas()) {
                ItemStack pila = PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), p.normal());
                comprobar("el creativo del cliente no sabe si " + p.id + " es de admin", Creativo.permitido(l, pila) != p.esSoloAdmin());
                if (p.esSoloAdmin()) vetadas++;
            }
            comprobar("faltan pociones de admin en el cliente: " + vetadas, vetadas >= 5);

            RemotePlayer oculto = new RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Oculto"));
            boolean veAntes = Etiquetas.clienteVeVanish;
            try {
                Etiquetas.CLIENTE_VANISH.add(oculto.getUUID());
                Etiquetas.clienteVeVanish = false;
                comprobar("las pociones no tapan a quien está en vanish", VistaPociones.ocultaPorVanish.test(oculto) && !VistaPociones.veVanish.getAsBoolean());
                comprobar("las pociones tapan a quien no está en vanish", !VistaPociones.ocultaPorVanish.test(mc.player));
                Etiquetas.clienteVeVanish = true;
                comprobar("quien ve el vanish no ve a los que están en vanish", !VistaPociones.ocultaPorVanish.test(oculto) && VistaPociones.veVanish.getAsBoolean());
            } finally {
                Etiquetas.CLIENTE_VANISH.remove(oculto.getUUID());
                Etiquetas.clienteVeVanish = veAntes;
            }
        });
    }
}
