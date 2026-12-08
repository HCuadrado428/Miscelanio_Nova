package com.miscelanea.client.prueba;

import com.mojang.authlib.GameProfile;
import com.miscelanea.admin.eventos.carrera.Busqueda;
import com.miscelanea.admin.eventos.carrera.Carrera;
import com.miscelanea.admin.eventos.carrera.Competicion;
import com.miscelanea.admin.eventos.carrera.DatosCompeticion;
import com.miscelanea.client.admin.PanelCliente;
import com.miscelanea.client.admin.PanelScreen;
import com.miscelanea.client.admin.eventos.VistaEventos;
import com.miscelanea.client.admin.eventos.carrera.VistaBusqueda;
import com.miscelanea.client.admin.eventos.carrera.VistaCarrera;
import io.netty.buffer.Unpooled;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;

import java.util.UUID;
import java.util.function.Predicate;

import static com.miscelanea.client.prueba.PruebaCI.enServidor;
import static com.miscelanea.client.prueba.PruebaCI.paso;
import static com.miscelanea.client.prueba.PruebaCI.sin;

/**
 * Los pasos del panel de admins (lo que viene de Nova 3), capturas 200 a 299: el panel y sus secciones, los rangos con
 * su etiqueta, el creativo limitado (con las pestañas de Miscelánea), el vanish, el mundo, los eventos (piñata, aviso,
 * cuenta atrás) y, al final, la búsqueda del tesoro y la carrera. Se llama desde {@link Pasos#definir()}.
 */
final class PasosPanel {

    private PasosPanel() {}

    static void definir() {
        admin();
        admins2();
        panelVanilla();
        competicion();
    }

    /** Cambia una clave suelta de la configuración del servidor (solo para esta prueba; no se escribe en el archivo). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void fijar(String clave, Object valor) {
        try {
            java.lang.reflect.Field f = com.miscelanea.ConfigServidor.class.getDeclaredField("CLAVES");
            f.setAccessible(true);
            net.minecraftforge.common.ForgeConfigSpec.ConfigValue v = ((java.util.Map<String, net.minecraftforge.common.ForgeConfigSpec.ConfigValue>) f.get(null)).get(clave);
            // en memoria, sin escribir el archivo (Forge lo vigila y lo vuelve a leer en otro hilo)
            java.lang.reflect.Field c = net.minecraftforge.common.ForgeConfigSpec.ConfigValue.class.getDeclaredField("cachedValue");
            c.setAccessible(true);
            c.set(v, valor);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("no se puede cambiar " + clave, e);
        }
    }

    private static void mirar(ServerPlayer sp, float inclinacion) {
        Pasos.mirar(sp, inclinacion);
    }

    // ------------------------------------------------------------------ el panel de admins

    /** Los ids de los dos jugadores de mentira con los que se mira el nombre encima de la cabeza. */
    private static final java.util.UUID VECINA = java.util.UUID.nameUUIDFromBytes("miscelanea_vecina".getBytes()),
            FANTASMA = java.util.UUID.nameUUIDFromBytes("miscelanea_fantasma".getBytes());

    /** Pone delante del jugador a otro de mentira (solo existe en este cliente), mirándole. */
    private static void vecino(int id, java.util.UUID uuid, String nombre, double dx) {
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.client.player.RemotePlayer otro = new net.minecraft.client.player.RemotePlayer(mc.level,
                new com.mojang.authlib.GameProfile(uuid, nombre));
        // el número de entidad no lo pone addPlayer: hay que dárselo antes (con él se retira después)
        otro.setId(id);
        otro.absMoveTo(mc.player.getX() + dx, mc.player.getY(), mc.player.getZ() - 3.5D, 0.0F, 0.0F);
        otro.setYHeadRot(0.0F);
        otro.setYBodyRot(0.0F);
        mc.level.addPlayer(id, otro);
    }

    private static void admin() {
        Minecraft mc = Minecraft.getInstance();
        // sin ser op no hay panel: el servidor no ha mandado ninguna sección y la tecla no abre nada
        sin("admin_sin_permiso", 5, () -> {
            mc.setScreen(null);
            if (com.miscelanea.client.admin.PanelCliente.SECCIONES.isEmpty())
                PruebaCI.comprobar("el panel se abre sin tener ninguna sección", !com.miscelanea.client.admin.PanelCliente.abrir());
        });
        sin("admin_op", 30, () -> enServidor(sp -> {
            sp.server.getPlayerList().op(sp.getGameProfile());
            sp.getInventory().clearContent();
            mirar(sp, 0.0F);
        }));
        sin("admin_crear_rangos", 15, () -> {
            PruebaCI.comprobar("al hacerse op el servidor no manda las secciones del panel: " + com.miscelanea.client.admin.PanelCliente.SECCIONES,
                    com.miscelanea.client.admin.PanelCliente.SECCIONES.size() >= 4);
            com.miscelanea.client.admin.PanelCliente.accion("rangos", "crear", b -> b.writeUtf("Admin"));
            com.miscelanea.client.admin.PanelCliente.accion("rangos", "crear", b -> b.writeUtf("Constructor"));
        });
        sin("admin_editar_rangos", 15, () -> {
            java.util.List<com.miscelanea.admin.Rango> rangos = com.miscelanea.client.admin.PanelCliente.RANGOS;
            PruebaCI.comprobar("los rangos creados no han vuelto del servidor: " + rangos, rangos.size() == 2);
            String admin = rangos.get(0).id(), constructor = rangos.get(1).id();
            com.miscelanea.client.admin.PanelCliente.accion("rangos", "editar", b -> {
                b.writeUtf(admin);
                b.writeUtf("Admin");
                b.writeUtf("[Admin]");
                b.writeVarInt(12);
                b.writeCollection(java.util.List.of("vanish", "mundo"), (bb, x) -> bb.writeUtf(x));
            });
            com.miscelanea.client.admin.PanelCliente.accion("rangos", "editar", b -> {
                b.writeUtf(constructor);
                b.writeUtf("Constructor");
                b.writeUtf("[Constructor]");
                b.writeVarInt(10);
                b.writeCollection(java.util.List.of("mundo"), (bb, x) -> bb.writeUtf(x));
            });
            com.miscelanea.client.admin.PanelCliente.accion("jugadores", "rango", b -> {
                b.writeUUID(mc.player.getUUID());
                b.writeUtf(admin);
            });
        });

        paso("200_panel_jugadores", 10, () -> {
            com.miscelanea.admin.Etiquetas.Etiqueta mia = com.miscelanea.admin.Etiquetas.CLIENTE.get(mc.player.getUUID());
            PruebaCI.comprobar("la etiqueta del rango no ha llegado al cliente: " + mia, mia != null && mia.texto().equals("[Admin]"));
            PruebaCI.comprobar("no se abre el panel", com.miscelanea.client.admin.PanelCliente.abrir("jugadores"));
            com.miscelanea.client.admin.PanelScreen panel = (com.miscelanea.client.admin.PanelScreen) mc.screen;
            ((com.miscelanea.client.admin.VistaJugadores) panel.vista()).elegir(mc.player.getUUID());
        });
        paso("201_panel_rangos", 10, () -> PruebaCI.comprobar("no se abre la sección de rangos", com.miscelanea.client.admin.PanelCliente.abrir("rangos")));
        paso("202_panel_rangos_otro", 10, () -> {
            com.miscelanea.client.admin.PanelScreen panel = (com.miscelanea.client.admin.PanelScreen) mc.screen;
            ((com.miscelanea.client.admin.VistaRangos) panel.vista()).elegir(com.miscelanea.client.admin.PanelCliente.RANGOS.get(1).id());
        });
        paso("203_panel_mundo", 10, () -> PruebaCI.comprobar("no se abre la sección del mundo", com.miscelanea.client.admin.PanelCliente.abrir("mundo")));
        // el botón de medianoche, como lo pediría un clic
        sin("admin_medianoche", 30, () -> com.miscelanea.client.admin.PanelCliente.accion("mundo", "hora", b -> b.writeVarInt(3)));
        paso("204_panel_mundo_de_noche", 10, () -> enServidor(sp -> {
            long hora = sp.serverLevel().getDayTime() % 24000L;
            PruebaCI.comprobar("tras pedir medianoche la hora del día es " + hora, hora >= 18000L && hora < 19000L);
        }));
        sin("admin_mediodia", 25, () -> {
            com.miscelanea.client.admin.PanelCliente.accion("mundo", "hora", b -> b.writeVarInt(1));
            com.miscelanea.client.admin.PanelCliente.accion("mundo", "clima", b -> b.writeVarInt(0));
        });

        paso("205_panel_vanish", 10, () -> PruebaCI.comprobar("no se abre la sección de vanish", com.miscelanea.client.admin.PanelCliente.abrir("vanish")));
        sin("admin_entrar_en_vanish", 15, () -> com.miscelanea.client.admin.PanelCliente.accion("vanish", "poner", b -> b.writeBoolean(true)));
        paso("206_panel_vanish_activado", 10, () -> {
            PruebaCI.comprobar("el cliente no sabe que está en vanish", com.miscelanea.client.admin.PanelCliente.yoEnVanish());
            enServidor(sp -> PruebaCI.comprobar("el servidor no lo tiene en vanish", com.miscelanea.admin.Vanish.esta(sp) && com.miscelanea.admin.Vanish.esta(sp.getUUID())));
        });
        // el tabulador (en un mundo de un jugador solo se enseña si hay un marcador puesto en la lista)
        paso("207_tabulador_en_vanish", 15, () -> {
            mc.setScreen(null);
            enServidor(sp -> {
                net.minecraft.world.scores.Scoreboard marcador = sp.server.getScoreboard();
                net.minecraft.world.scores.Objective o = marcador.addObjective("miscelanea_prueba", net.minecraft.world.scores.criteria.ObjectiveCriteria.DUMMY,
                        net.minecraft.network.chat.Component.literal("Prueba"), net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType.INTEGER);
                marcador.setDisplayObjective(0, o);
            });
            mc.options.keyPlayerList.setDown(true);
        });
        // el nombre encima de la cabeza: una jugadora con etiqueta y otro en vanish, visto por un admin (marcado)...
        paso("208_nombres_vistos_por_un_admin", 15, () -> {
            mc.options.keyPlayerList.setDown(false);
            enServidor(sp -> {
                net.minecraft.world.scores.Scoreboard marcador = sp.server.getScoreboard();
                marcador.removeObjective(marcador.getObjective("miscelanea_prueba"));
            });
            vecino(900001, VECINA, "Vecina", -1.3D);
            vecino(900002, FANTASMA, "Fantasma", 1.3D);
            com.miscelanea.admin.Etiquetas.CLIENTE.put(VECINA, new com.miscelanea.admin.Etiquetas.Etiqueta("[Constructor]", 10));
            com.miscelanea.admin.Etiquetas.CLIENTE_VANISH.add(FANTASMA);
        });
        // ...y por un jugador cualquiera: al que está en vanish se le ve, pero sin nombre
        paso("209_nombres_vistos_por_un_jugador", 15, () -> com.miscelanea.admin.Etiquetas.clienteVeVanish = false);

        sin("admin_recoger", 20, () -> {
            com.miscelanea.admin.Etiquetas.clienteVeVanish = true;
            com.miscelanea.admin.Etiquetas.CLIENTE.remove(VECINA);
            com.miscelanea.admin.Etiquetas.CLIENTE_VANISH.remove(FANTASMA);
            mc.level.removeEntity(900001, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            mc.level.removeEntity(900002, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            com.miscelanea.client.admin.PanelCliente.accion("vanish", "poner", b -> b.writeBoolean(false));
            // el mundo, como estaba para los pasos que vienen después
            enServidor(sp -> sp.serverLevel().setDayTime(6000L));
        });
        sin("admin_fin", 5, () -> {
            PruebaCI.comprobar("no sale del vanish", !com.miscelanea.client.admin.PanelCliente.yoEnVanish());
            PruebaCI.comprobar("los jugadores de mentira siguen en el mundo", mc.level.getEntity(900001) == null && mc.level.getEntity(900002) == null);
            enServidor(sp -> PruebaCI.comprobar("el servidor lo sigue teniendo en vanish", !com.miscelanea.admin.Vanish.esta(sp)));
        });
    }

    // ------------------------------------------------------------------ el panel con los widgets del juego

    /** Pulsa el botón del juego (de la pantalla abierta) que tenga ese texto, como lo haría un clic. */
    private static void pulsar(String clave) {
        String texto = net.minecraft.network.chat.Component.translatable(clave).getString();
        for (net.minecraft.client.gui.components.events.GuiEventListener l : Minecraft.getInstance().screen.children())
            if (l instanceof net.minecraft.client.gui.components.AbstractButton b && b.active && b.getMessage().getString().equals(texto)) {
                b.onPress();
                return;
            }
        PruebaCI.comprobar("no hay un botón «" + texto + "» que se pueda pulsar", false);
    }

    /** Cambia la escala de la interfaz (0: automática) como lo hacen las opciones de vídeo. */
    private static void escala(int cual) {
        Minecraft mc = Minecraft.getInstance();
        mc.options.guiScale().set(cual);
        mc.resizeDisplay();
    }

    private static int escalaAntes;

    private static void panelVanilla() {
        Minecraft mc = Minecraft.getInstance();
        sin("panel_abrir", 5, () -> PruebaCI.comprobar("no se abre el panel", com.miscelanea.client.admin.PanelCliente.abrir("jugadores")));
        // la fila de secciones de arriba son botones: se pulsa «Rangos»
        paso("230_panel_pestana_pulsada", 10, () -> {
            pulsar("panel.miscelanea.seccion.rangos");
            PruebaCI.comprobar("el botón de la sección no cambia a Rangos",
                    ((com.miscelanea.client.admin.PanelScreen) mc.screen).vista() instanceof com.miscelanea.client.admin.VistaRangos);
        });
        // se escribe en la caja del nombre: «Guardar» se enciende
        paso("231_rangos_escribiendo", 10, () -> {
            net.minecraft.client.gui.components.EditBox caja = null;
            for (net.minecraft.client.gui.components.events.GuiEventListener l : mc.screen.children())
                if (l instanceof net.minecraft.client.gui.components.EditBox e && caja == null) caja = e;
            PruebaCI.comprobar("la pestaña Rango no tiene caja para el nombre", caja != null);
            ((com.miscelanea.client.admin.PanelScreen) mc.screen).setFocused(caja);
            caja.setValue("Administración");
        });
        // borrar pide confirmación con la pantalla del juego; «No» vuelve al panel sin borrar nada
        paso("232_rangos_confirmar_borrar", 10, () -> {
            pulsar("panel.miscelanea.rangos.borrar");
            PruebaCI.comprobar("borrar no pide confirmación", mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen);
        });
        sin("panel_no_borrar", 10, () -> pulsar("gui.no"));
        sin("panel_sigue", 5, () -> {
            PruebaCI.comprobar("«No» no vuelve al panel", mc.screen instanceof com.miscelanea.client.admin.PanelScreen);
            PruebaCI.comprobar("«No» ha borrado el rango", com.miscelanea.client.admin.PanelCliente.RANGOS.size() == 2);
            mc.setScreen(null);
        });

        // con más sitio (escala 2) y con la escala 3 puesta a mano (la automática a 1280×720)
        sin("panel_escala_2", 10, () -> {
            escalaAntes = mc.options.guiScale().get();
            escala(2);
        });
        paso("233_escala2_jugadores", 10, () -> {
            PruebaCI.comprobar("no se abre el panel", com.miscelanea.client.admin.PanelCliente.abrir("jugadores"));
            ((com.miscelanea.client.admin.VistaJugadores) ((com.miscelanea.client.admin.PanelScreen) mc.screen).vista()).elegir(mc.player.getUUID());
        });
        paso("234_escala2_rangos_permisos", 15, () -> {
            PruebaCI.comprobar("no se abre la sección de rangos", com.miscelanea.client.admin.PanelCliente.abrir("rangos"));
            vistaRangos().elegir(rangoLlamado("Constructor"));
            vistaRangos().pestana(com.miscelanea.client.admin.VistaRangos.PERMISOS);
        });
        paso("235_escala2_creativo_objetos", 10, () -> {
            PruebaCI.comprobar("el servidor no ha mandado el creativo del rango", vistaRangos().creativoListo());
            vistaRangos().abrirSelector(vistaRangos().pestanaCreativo("minecraft:building_blocks"));
        });
        paso("236_escala2_eventos_cuenta", 10, () -> vistaEventos().elegir("cuenta"));
        sin("panel_escala_3", 10, () -> {
            mc.setScreen(null);
            escala(3);
        });
        paso("237_escala3_mundo", 10, () -> PruebaCI.comprobar("no se abre la sección del mundo", com.miscelanea.client.admin.PanelCliente.abrir("mundo")));
        paso("238_escala3_rangos", 10, () -> {
            PruebaCI.comprobar("no se abre la sección de rangos", com.miscelanea.client.admin.PanelCliente.abrir("rangos"));
            vistaRangos().elegir(rangoLlamado("Constructor"));
            vistaRangos().pestana(com.miscelanea.client.admin.VistaRangos.MIEMBROS);
        });
        sin("panel_escala_fin", 10, () -> {
            mc.setScreen(null);
            escala(escalaAntes);
        });
    }

    // ------------------------------------------------------------------ admins 2: creativo por rango, eventos y minimapas

    /** Quién es op de verdad, mientras la prueba hace de jugador sin permisos. */
    private static java.util.function.Predicate<ServerPlayer> esOpDeVerdad;

    private static String rangoLlamado(String nombre) {
        for (com.miscelanea.admin.Rango r : com.miscelanea.client.admin.PanelCliente.RANGOS)
            if (r.nombre().equals(nombre)) return r.id();
        throw new IllegalStateException("no existe el rango " + nombre);
    }

    private static com.miscelanea.client.admin.VistaRangos vistaRangos() {
        return (com.miscelanea.client.admin.VistaRangos) ((com.miscelanea.client.admin.PanelScreen) Minecraft.getInstance().screen).vista();
    }

    private static com.miscelanea.client.admin.eventos.VistaEventos vistaEventos() {
        PruebaCI.comprobar("no se abre la sección de eventos", com.miscelanea.client.admin.PanelCliente.abrir("eventos"));
        return (com.miscelanea.client.admin.eventos.VistaEventos) ((com.miscelanea.client.admin.PanelScreen) Minecraft.getInstance().screen).vista();
    }

    private static void admins2() {
        Minecraft mc = Minecraft.getInstance();
        java.util.UUID ana = java.util.UUID.nameUUIDFromBytes("miscelanea_ana".getBytes()), luis = java.util.UUID.nameUUIDFromBytes("miscelanea_luis".getBytes());

        // ---- rangos: permisos, creativo y quién tiene cada uno
        sin("admins2_preparar", 15, () -> {
            String constructor = rangoLlamado("Constructor");
            // dos que tienen el rango Constructor y no están conectados
            enServidor(sp -> {
                com.miscelanea.admin.DatosAdmin d = com.miscelanea.admin.DatosAdmin.de(sp.server);
                PruebaCI.comprobar("no se puede dar el rango a quien no está", d.asignar(ana, constructor) && d.asignar(luis, constructor));
                d.recordar(ana, "Ana");
                d.recordar(luis, "Luis_Obras");
                com.miscelanea.admin.Panel.refrescar(sp.server);
            });
        });
        paso("210_rangos_permisos", 15, () -> {
            PruebaCI.comprobar("no se abre la sección de rangos", com.miscelanea.client.admin.PanelCliente.abrir("rangos"));
            vistaRangos().elegir(rangoLlamado("Constructor"));
            vistaRangos().pestana(com.miscelanea.client.admin.VistaRangos.PERMISOS);
        });
        paso("211_creativo_pestanas", 10, () -> {
            com.miscelanea.client.admin.VistaRangos v = vistaRangos();
            PruebaCI.comprobar("el servidor no ha mandado el creativo del rango", v.creativoListo());
            v.abrirSelector(null);
            net.minecraft.world.item.CreativeModeTab naturales = v.pestanaCreativo("minecraft:natural_blocks");
            PruebaCI.comprobar("no están las pestañas del creativo", naturales != null && v.pestanaCreativo("minecraft:building_blocks") != null);
            v.marcarPestana(naturales, true);
            // y una pestaña de Miscelánea entera: los peluches
            net.minecraft.world.item.CreativeModeTab peluches = v.pestanaCreativo("miscelanea:peluches");
            PruebaCI.comprobar("no están las pestañas de Miscelánea en el selector", peluches != null);
            v.marcarPestana(peluches, true);
            for (net.minecraft.world.item.Item suelto : new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.OAK_PLANKS,
                    net.minecraft.world.item.Items.STONE_BRICKS, net.minecraft.world.item.Items.BRICKS, net.minecraft.world.item.Items.QUARTZ_BLOCK})
                v.marcar(suelto, true);
        });
        paso("212_creativo_objetos", 10, () -> vistaRangos().abrirSelector(vistaRangos().pestanaCreativo("minecraft:building_blocks")));
        paso("226_creativo_pestana_miscelanea", 10, () -> vistaRangos().abrirSelector(vistaRangos().pestanaCreativo("miscelanea:armas")));
        sin("admins2_guardar", 15, () -> {
            vistaRangos().pestana(com.miscelanea.client.admin.VistaRangos.PERMISOS);
            vistaRangos().guardar();
        });
        paso("213_rangos_creativo_guardado", 10, () -> {
            com.miscelanea.client.admin.PanelCliente.Resumen r = com.miscelanea.client.admin.PanelCliente.resumen(rangoLlamado("Constructor"));
            PruebaCI.comprobar("el límite del creativo no se ha guardado: " + r, r.limitado() && r.pestanas() >= 1 && r.objetos() > 4 && r.miembros() == 2);
            String constructor = rangoLlamado("Constructor");
            enServidor(sp -> {
                com.miscelanea.admin.LimiteCreativo l = com.miscelanea.admin.DatosAdmin.de(sp.server).rango(constructor).creativo();
                PruebaCI.comprobar("el servidor no tiene el límite: " + l, l != null && l.pestanas().contains("minecraft:natural_blocks")
                        && l.objetos().contains("minecraft:oak_planks") && l.objetos().contains("minecraft:dirt") && !l.objetos().contains("minecraft:diamond_block"));
            });
        });
        // un guardado que el servidor no acepta (una pestaña con un nombre imposible): contesta, y el panel dice por qué
        sin("admins2_guardar_mal", 12, () -> {
            String constructor = rangoLlamado("Constructor");
            com.miscelanea.client.admin.PanelCliente.accion("rangos", "creativo", b -> {
                b.writeUtf(constructor);
                b.writeBoolean(true);
                b.writeCollection(java.util.List.of("esto no es una pestaña"), (bb, p) -> bb.writeUtf(p));
                b.writeLongArray(new long[0]);
            });
        });
        paso("214_creativo_no_guardado", 8, () -> {
            com.miscelanea.client.admin.PanelCliente.CreativoGuardado g = com.miscelanea.client.admin.PanelCliente.creativoGuardado;
            PruebaCI.comprobar("el servidor no dice por qué no guarda el creativo: " + g, g != null && g.motivo().equals("panel.miscelanea.creativo.error.pestanas"));
            String constructor = rangoLlamado("Constructor");
            enServidor(sp -> {
                com.miscelanea.admin.LimiteCreativo l = com.miscelanea.admin.DatosAdmin.de(sp.server).rango(constructor).creativo();
                PruebaCI.comprobar("un guardado que no vale cambia el límite: " + l, l != null && l.objetos().contains("minecraft:oak_planks"));
            });
        });
        paso("215_rangos_miembros", 15, () -> vistaRangos().pestana(com.miscelanea.client.admin.VistaRangos.MIEMBROS));
        sin("admins2_quitar_a_quien_no_esta", 15, () -> {
            PruebaCI.comprobar("no llegan los dos que tienen el rango: " + com.miscelanea.client.admin.PanelCliente.MIEMBROS,
                    com.miscelanea.client.admin.PanelCliente.MIEMBROS.size() == 2 && !com.miscelanea.client.admin.PanelCliente.MIEMBROS.get(0).conectado());
            com.miscelanea.client.admin.PanelCliente.accion("jugadores", "rango", b -> {
                b.writeUUID(luis);
                b.writeUtf("");
            });
        });
        sin("admins2_quitado", 5, () -> PruebaCI.comprobar("no se le ha quitado el rango a quien no está: " + com.miscelanea.client.admin.PanelCliente.MIEMBROS,
                com.miscelanea.client.admin.PanelCliente.MIEMBROS.size() == 1 && com.miscelanea.client.admin.PanelCliente.MIEMBROS.get(0).nombre().equals("Ana")));

        // ---- el creativo, visto por alguien con el rango Constructor que no es op
        sin("admins2_ser_constructor", 20, () -> {
            mc.setScreen(null);
            String constructor = rangoLlamado("Constructor");
            enServidor(sp -> {
                esOpDeVerdad = com.miscelanea.admin.Panel.esOp;
                com.miscelanea.admin.Panel.esOp = j -> false;
                com.miscelanea.admin.DatosAdmin.de(sp.server).asignar(sp.getUUID(), constructor);
                sp.getInventory().clearContent();
                com.miscelanea.admin.Panel.refrescar(sp.server);
            });
        });
        paso("216_creativo_con_limite", 20, () -> {
            PruebaCI.comprobar("el cliente no sabe que su rango le limita el creativo", com.miscelanea.client.admin.CreativoCliente.limitado());
            net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen creativo = new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(
                    mc.player, mc.player.connection.enabledFeatures(), mc.options.operatorItemsTab().get());
            mc.setScreen(creativo);
            java.util.List<ItemStack> seVen = creativo.getMenu().items;
            PruebaCI.comprobar("la pantalla del creativo enseña lo que no se puede coger, o nada: " + seVen.size(),
                    !seVen.isEmpty() && seVen.stream().allMatch(com.miscelanea.client.admin.CreativoCliente::permitido));
        });
        // lo que haría un cliente trucado: decir que coge un bloque de diamante (y otro que sí puede)
        sin("admins2_coger", 15, () -> {
            mc.setScreen(null);
            ItemStack diamante = new ItemStack(net.minecraft.world.item.Items.DIAMOND_BLOCK, 64), madera = new ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 64);
            mc.gameMode.handleCreativeModeItemAdd(diamante, 36);
            mc.player.inventoryMenu.getSlot(36).set(diamante.copy());
            mc.gameMode.handleCreativeModeItemAdd(madera, 37);
            mc.player.inventoryMenu.getSlot(37).set(madera.copy());
        });
        sin("admins2_no_lo_tiene", 10, () -> {
            PruebaCI.comprobar("el cliente se queda con el diamante que el servidor le ha negado: " + mc.player.getInventory().getItem(0),
                    mc.player.getInventory().getItem(0).isEmpty());
            PruebaCI.comprobar("no le llega la madera, que sí puede coger: " + mc.player.getInventory().getItem(1),
                    mc.player.getInventory().getItem(1).is(net.minecraft.world.item.Items.OAK_PLANKS));
            enServidor(sp -> {
                PruebaCI.comprobar("el servidor le ha dado el diamante", sp.getInventory().getItem(0).isEmpty()
                        && !sp.getInventory().contains(new ItemStack(net.minecraft.world.item.Items.DIAMOND_BLOCK)));
                PruebaCI.comprobar("el servidor no le ha dado la madera", sp.getInventory().getItem(1).is(net.minecraft.world.item.Items.OAK_PLANKS));
                // y vuelve a ser op, con su rango de antes
                com.miscelanea.admin.Panel.esOp = esOpDeVerdad;
                com.miscelanea.admin.DatosAdmin d = com.miscelanea.admin.DatosAdmin.de(sp.server);
                for (com.miscelanea.admin.Rango r : d.rangos())
                    if (r.nombre().equals("Admin")) d.asignar(sp.getUUID(), r.id());
                sp.getInventory().clearContent();
                com.miscelanea.admin.Panel.refrescar(sp.server);
            });
        });

        // ---- eventos
        paso("217_eventos_pinata", 15, () -> {
            PruebaCI.comprobar("al volver a ser op sigue con el creativo limitado", !com.miscelanea.client.admin.CreativoCliente.limitado());
            ((com.miscelanea.client.admin.eventos.VistaPinata) vistaEventos().elegir("pinata")).elegir(mc.player.getUUID());
        });
        sin("admins2_lanzar_pinata", 15, () -> com.miscelanea.client.admin.eventos.EventosCliente.lanzar("pinata", b -> b.writeUUID(mc.player.getUUID())));
        paso("218_eventos_pinata_en_marcha", 10, () -> enServidor(sp -> PruebaCI.comprobar("la piñata no está en marcha",
                com.miscelanea.admin.eventos.Pinata.EVENTO.enMarcha() && sp.getUUID().equals(com.miscelanea.admin.eventos.Pinata.EVENTO.objetivo())
                        && sp.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING))));
        // en el mundo: brilla, suelta confeti, arriba está la barra; y otro jugador (de mentira) le pega tres veces
        paso("219_pinata_en_el_mundo", 12, () -> {
            mc.setScreen(null);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            enServidor(sp -> {
                ServerPlayer pegon = FakePlayerFactory.get(sp.serverLevel(),
                        new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("miscelanea_pegon".getBytes()), "Pegon"));
                pegon.setPos(sp.getX(), sp.getY(), sp.getZ() - 2.0D);
                float vida = sp.getHealth();
                for (int i = 0; i < 3; i++)
                    PruebaCI.comprobar("el golpe le hace daño a la piñata", !sp.hurt(sp.damageSources().playerAttack(pegon), 4.0F));
                PruebaCI.comprobar("tres golpes no sueltan tres chuches: " + com.miscelanea.admin.eventos.Pinata.EVENTO.soltadas(),
                        com.miscelanea.admin.eventos.Pinata.EVENTO.soltadas() == 3 && sp.getHealth() == vida);
            });
        });
        sin("admins2_parar_pinata", 10, () -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            com.miscelanea.client.admin.eventos.EventosCliente.parar("pinata");
        });
        // parada la piñata, hay que esperar para la siguiente, y el panel dice cuánto
        paso("220_pinata_espera", 12, () -> {
            enServidor(sp -> PruebaCI.comprobar("al parar la piñata no empieza la espera: " + com.miscelanea.admin.eventos.Pinata.EVENTO.espera(),
                    !com.miscelanea.admin.eventos.Pinata.EVENTO.enMarcha() && com.miscelanea.admin.eventos.Pinata.EVENTO.espera() > 100 * 20));
            ((com.miscelanea.client.admin.eventos.VistaPinata) vistaEventos().elegir("pinata")).elegir(mc.player.getUUID());
        });
        paso("221_eventos_aviso", 10, () -> {
            enServidor(sp -> {
                PruebaCI.comprobar("la piñata no se para desde el panel", !com.miscelanea.admin.eventos.Pinata.EVENTO.enMarcha() && !sp.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING));
                sp.getInventory().clearContent();
                sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, sp.getBoundingBox().inflate(16.0D))
                        .forEach(net.minecraft.world.entity.Entity::discard);
            });
            ((com.miscelanea.client.admin.eventos.VistaAviso) vistaEventos().elegir("aviso")).poner("¡Fiesta en la plaza!");
        });
        paso("222_aviso_en_pantalla", 25, () -> {
            // el mismo panel que está abierto (con el texto ya escrito), no uno nuevo
            com.miscelanea.client.admin.eventos.VistaEventos abierta = (com.miscelanea.client.admin.eventos.VistaEventos) ((com.miscelanea.client.admin.PanelScreen) mc.screen).vista();
            ((com.miscelanea.client.admin.eventos.VistaAviso) abierta.elegir("aviso")).enviar();
            mc.setScreen(null);
        });
        paso("223_eventos_cuenta", 10, () -> {
            com.miscelanea.client.admin.eventos.EventosCliente.Resultado r = com.miscelanea.client.admin.eventos.EventosCliente.resultado("aviso");
            PruebaCI.comprobar("el servidor no ha mandado el aviso: " + r, r != null && r.bien());
            ((com.miscelanea.client.admin.eventos.VistaCuentaAtras) vistaEventos().elegir("cuenta")).segundos(30);
        });
        sin("admins2_lanzar_cuenta", 12, () -> com.miscelanea.client.admin.eventos.EventosCliente.lanzar("cuenta", b -> b.writeVarInt(7)));
        paso("224_eventos_cuenta_en_marcha", 5, () -> enServidor(sp -> PruebaCI.comprobar("la cuenta atrás no está en marcha",
                com.miscelanea.admin.eventos.CuentaAtras.EVENTO.enMarcha())));
        paso("225_cuenta_atras_en_pantalla", 30, () -> mc.setScreen(null));
        sin("admins2_parar_cuenta", 10, () -> com.miscelanea.client.admin.eventos.EventosCliente.parar("cuenta"));

        // ---- minimapas: un radar de mentira pregunta al juego como lo hacen los de verdad
        sin("admins2_minimapas", 10, () -> {
            enServidor(sp -> PruebaCI.comprobar("la cuenta atrás no se para desde el panel", !com.miscelanea.admin.eventos.CuentaAtras.EVENTO.enMarcha()));
            vecino(900003, VECINA, "Vecina", -1.3D);
            vecino(900004, FANTASMA, "Fantasma", 1.3D);
            net.minecraft.world.entity.Entity fantasma = mc.level.getEntity(900004), vecina = mc.level.getEntity(900003);
            net.minecraft.world.phys.AABB zona = mc.player.getBoundingBox().inflate(16.0D);
            com.miscelanea.admin.Etiquetas.CLIENTE_VANISH.add(FANTASMA);
            try {
                // visto por un jugador cualquiera: el radar no le encuentra de ninguna manera, y si le tuviera, no le pintaría
                com.miscelanea.admin.Etiquetas.clienteVeVanish = false;
                String[] vias = {"lo que hay a la vista", "la lista de jugadores", "buscar por clase", "buscar en una zona"};
                java.util.List<java.util.Set<String>> radar = java.util.List.of(FalsoRadar.porEntidades(mc.level), FalsoRadar.porJugadores(mc.level),
                        FalsoRadar.porClase(mc.level, zona), FalsoRadar.porZona(mc.level, zona));
                for (int i = 0; i < vias.length; i++)
                    PruebaCI.comprobar("un minimapa encuentra al que está en vanish por «" + vias[i] + "»: " + radar.get(i),
                            radar.get(i).contains("Vecina") && !radar.get(i).contains("Fantasma"));
                PruebaCI.comprobar("para un minimapa el que está en vanish no es invisible ni está agachado: " + FalsoRadar.como(fantasma, mc.player),
                        FalsoRadar.como(fantasma, mc.player).equals("IIAA"));
                PruebaCI.comprobar("para un minimapa cambia quien no está en vanish: " + FalsoRadar.como(vecina, mc.player), FalsoRadar.como(vecina, mc.player).equals("----"));
                // al juego se le sigue diciendo la verdad: está ahí y se le dibuja
                java.util.Set<String> elJuego = new java.util.TreeSet<>();
                for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering())
                    if (e instanceof net.minecraft.world.entity.player.Player p) elJuego.add(p.getGameProfile().getName());
                PruebaCI.comprobar("el juego ya no ve al que está en vanish: " + elJuego, elJuego.contains("Fantasma") && elJuego.contains("Vecina"));
                PruebaCI.comprobar("el juego cree que el que está en vanish es invisible o está agachado",
                        !fantasma.isInvisibleTo(mc.player) && !fantasma.isInvisible() && !fantasma.isShiftKeyDown() && !fantasma.isCrouching());
                PruebaCI.comprobar("la lista de jugadores del juego ha perdido al que está en vanish", mc.level.players().contains(fantasma)
                        && mc.level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, zona).contains(fantasma));
                // y un admin, que puede verle, también le ve en su minimapa
                com.miscelanea.admin.Etiquetas.clienteVeVanish = true;
                PruebaCI.comprobar("el minimapa de un admin no enseña al que está en vanish",
                        FalsoRadar.porEntidades(mc.level).contains("Fantasma") && FalsoRadar.porJugadores(mc.level).contains("Fantasma")
                                && FalsoRadar.como(fantasma, mc.player).equals("----"));
            } finally {
                com.miscelanea.admin.Etiquetas.clienteVeVanish = true;
                com.miscelanea.admin.Etiquetas.CLIENTE_VANISH.remove(FANTASMA);
                mc.level.removeEntity(900003, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                mc.level.removeEntity(900004, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }
        });
    }


    // ------------------------------------------------------------------ búsqueda del tesoro y carrera

        private static BlockPos origen;
    private static BlockPos cofreCerca;

    private static ServerPlayer organizador(ServerPlayer sp) {
        return FakePlayerFactory.get(sp.serverLevel(), new GameProfile(UUID.nameUUIDFromBytes("prueba:Organizador".getBytes()), "Organizador"));
    }

    /** El organizador va a ese sitio (respecto al origen) y mira al cielo. */
    private static ServerPlayer organizadorEn(ServerPlayer sp, int dx, int dz) {
        ServerPlayer o = organizador(sp);
        o.setPos(origen.getX() + dx + 0.5D, Pasos.ALTURA, origen.getZ() + dz + 0.5D);
        o.setXRot(-90.0F);
        return o;
    }

    private static void mirarCompeticion(ServerPlayer sp, float inclinacion) {
        sp.teleportTo(sp.serverLevel(), origen.getX() + 0.5D, Pasos.ALTURA, origen.getZ() + 0.5D, 180.0F, inclinacion);
    }

    private static FriendlyByteBuf lanzar(int minutos, boolean opcion, String objeto, int cantidad, long dinero) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        b.writeVarInt(minutos);
        b.writeUtf(objeto);
        b.writeVarInt(cantidad);
        b.writeVarLong(dinero);
        for (int i = 0; i < 2; i++) {
            b.writeUtf("");
            b.writeVarInt(0);
            b.writeVarLong(0);
        }
        b.writeBoolean(opcion);
        return b;
    }

    private static VistaEventos eventosCompeticion() {
        PruebaCI.comprobar("no se abre la sección de eventos", PanelCliente.abrir("eventos"));
        return (VistaEventos) ((PanelScreen) Minecraft.getInstance().screen).vista();
    }

    /**
     * Un paso del jugador por el servidor, sin teletransporte que cuente: unos pocos bloques, mirando hacia donde va. Va
     * por la conexión (como cuando el servidor corrige una posición), no por {@code teleportTo}, que el evento ve como
     * teletransporte.
     */
    private static void andar(double dx, double dz) {
        enServidor(sp -> {
            float giro = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
            sp.connection.teleport(sp.getX() + dx, sp.getY(), sp.getZ() + dz, giro, 5.0F);
        });
    }

    private static void competicion() {
        Minecraft mc = Minecraft.getInstance();
        sin("competir_preparar", 20, () -> {
            mc.setScreen(null);
            enServidor(sp -> {
                origen = new BlockPos(sp.getBlockX(), Pasos.ALTURA, sp.getBlockZ());
                ServerLevel l = sp.serverLevel();
                for (int x = -12; x <= 12; x++)
                    for (int z = -14; z <= 12; z++) {
                        l.setBlockAndUpdate(origen.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
                        for (int y = 0; y < 6; y++) l.setBlockAndUpdate(origen.offset(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                // las flores de pasos anteriores que se han caído al quitar la hierba: fuera, que no se recojan por el camino
                for (net.minecraft.world.entity.item.ItemEntity e : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(origen).inflate(24.0D))) e.discard();
                Busqueda.EVENTO.alCerrar(sp.server);
                Carrera.EVENTO.alCerrar(sp.server);
                DatosCompeticion.de(sp.server).vaciar();
                // aquí solo juega el jugador de la prueba: que haya premio igual
                fijar("eventos.competir.min_participantes_premio", 1);
                sp.setGameMode(GameType.CREATIVE);
                sp.getInventory().clearContent();
                mirarCompeticion(sp, 20.0F);
            });
        });

        // ---- búsqueda del tesoro
        paso("270_busqueda_vacia", 15, () -> eventosCompeticion().elegir(Busqueda.ID));
        sin("busqueda_cofres", 25, () -> enServidor(sp -> {
            PruebaCI.comprobar("no se pone el primer cofre", Busqueda.EVENTO.poner(organizadorEn(sp, 0, -3)) == null);
            PruebaCI.comprobar("no se pone el segundo cofre", Busqueda.EVENTO.poner(organizadorEn(sp, 5, -9)) == null);
            cofreCerca = origen.offset(0, 0, -3);
            // hasta el «¡Ya!» solo se apunta el sitio
            PruebaCI.comprobar("el cofre está en el mundo antes de la búsqueda", sp.serverLevel().getBlockState(cofreCerca).isAir()
                    && DatosCompeticion.de(sp.server).cofre(new DatosCompeticion.Sitio(sp.serverLevel().dimension(), cofreCerca)) != null);
        }));
        paso("271_busqueda_cofres", 15, () -> {
            PruebaCI.comprobar("el panel no ve los dos cofres", VistaBusqueda.ESTADO.marcas.size() == 2);
            eventosCompeticion().elegir(Busqueda.ID);
        });
        paso("272_busqueda_premios", 15, () -> {
            VistaBusqueda v = (VistaBusqueda) eventosCompeticion().elegir(Busqueda.ID);
            // con el banco del móvil enchufado (Enchufes), el panel ofrece también dinero
            PruebaCI.comprobar("el panel no ofrece dinero de premio", VistaBusqueda.ESTADO.maxDinero > 0);
            v.premio(0, "minecraft:diamond", 3, 250);
            v.premio(1, "minecraft:gold_ingot", 5, 0);
            v.premio(2, "minecraft:cookie", 8, 0);
            v.pestana(1);
        });
        sin("busqueda_lanzar", 2, () -> {
            VistaBusqueda v = (VistaBusqueda) ((VistaEventos) ((PanelScreen) mc.screen).vista()).elegir(Busqueda.ID);
            v.pestana(0);
            mc.setScreen(null);
            enServidor(sp -> {
                sp.setGameMode(GameType.SURVIVAL);
                mirarCompeticion(sp, 20.0F);
                // el jugador de la prueba es op (y los ops no juegan a la búsqueda): aquí, por esta vez, sí
                Predicate<ServerPlayer> antes = Busqueda.veLosCofres;
                Busqueda.veLosCofres = j -> false;
                String mal;
                try {
                    // el organizador no es op: premio en objetos, sin dinero
                    mal = Busqueda.EVENTO.lanzar(organizador(sp), lanzar(5, true, "minecraft:diamond", 3, 0));
                } finally {
                    Busqueda.veLosCofres = antes;
                }
                PruebaCI.comprobar("no se lanza la búsqueda: " + mal, mal == null && Busqueda.EVENTO.participa(sp.getUUID()));
            });
        });
        paso("273_busqueda_titulo", 15, () -> {});
        paso("274_busqueda_cuenta", 45, () -> {});
        paso("275_busqueda_panel_en_marcha", 45, () -> eventosCompeticion().elegir(Busqueda.ID));
        // se abre de verdad (el uso del bloque), al alcance de la mano
        paso("276_busqueda_encontrado", 12, () -> {
            mc.setScreen(null);
            enServidor(sp -> {
                PruebaCI.comprobar("la búsqueda no está en marcha", Busqueda.EVENTO.fase() == Competicion.Fase.MARCHA);
                PruebaCI.comprobar("el cofre no aparece al «¡Ya!»", sp.serverLevel().getBlockState(cofreCerca).getBlock() == com.miscelanea.admin.eventos.carrera.Competiciones.COFRE.get());
                ServerLevel l = sp.serverLevel();
                l.getBlockState(cofreCerca).use(l, sp, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(cofreCerca), Direction.SOUTH, cofreCerca, false));
                PruebaCI.comprobar("el jugador no encuentra el cofre", Busqueda.EVENTO.haEncontrado(sp.getUUID()));
                PruebaCI.comprobar("no le llega el premio", sp.getInventory().countItem(Items.DIAMOND) == 3);
            });
        });
        paso("277_busqueda_fin", 40, () -> enServidor(sp -> PruebaCI.comprobar("la búsqueda no se acaba",
                !Busqueda.EVENTO.enMarcha() && Busqueda.EVENTO.podio().size() == 1)));

        // ---- carrera: salida donde está el jugador, un punto a la izquierda y la meta a la derecha, al fondo
        sin("carrera_recorrido", 25, () -> enServidor(sp -> {
            sp.getInventory().clearContent();
            Busqueda.EVENTO.quitar(organizador(sp), true);
            mirarCompeticion(sp, 0.0F);
            PruebaCI.comprobar("no se marca la salida", Carrera.EVENTO.marcar(organizadorEn(sp, 0, 0), Competicion.SALIDA) == null);
            PruebaCI.comprobar("no se marca el punto", Carrera.EVENTO.marcar(organizadorEn(sp, -6, -8), Competicion.PUNTO) == null);
            PruebaCI.comprobar("no se marca la meta", Carrera.EVENTO.marcar(organizadorEn(sp, 6, -12), Competicion.META) == null);
        }));
        paso("280_carrera_recorrido", 15, () -> eventosCompeticion().elegir(Carrera.ID));
        sin("carrera_lanzar", 2, () -> {
            mc.setScreen(null);
            enServidor(sp -> {
                String mal = Carrera.EVENTO.lanzar(organizador(sp), lanzar(5, true, "minecraft:emerald", 2, 0));
                PruebaCI.comprobar("no se lanza la carrera: " + mal, mal == null && Carrera.EVENTO.participa(sp.getUUID()));
            });
        });
        paso("281_carrera_titulo", 20, () -> {});
        paso("282_carrera_marcadores", 85, () -> {});
        sin("carrera_ya", 2, () -> enServidor(sp -> PruebaCI.comprobar("la carrera no ha empezado", Carrera.EVENTO.fase() == Competicion.Fase.MARCHA)));
        // al punto (-6, -8) en tres pasos y a la meta (6, -12) en cuatro
        for (int i = 0; i < 3; i++) sin("carrera_paso_" + i, 3, () -> andar(-2.0D, -8.0D / 3.0D));
        paso("283_carrera_punto", 8, () -> enServidor(sp -> {
            PruebaCI.comprobar("no cuenta el punto", Carrera.EVENTO.progreso(sp.getUUID()) == 2);
            // se gira hacia la meta (sin moverse), para que se vea su haz
            double dx = origen.getX() + 6.5D - sp.getX(), dz = origen.getZ() - 11.5D - sp.getZ();
            sp.connection.teleport(sp.getX(), sp.getY(), sp.getZ(), (float) Math.toDegrees(Math.atan2(-dx, dz)), 0.0F);
        }));
        for (int i = 0; i < 4; i++) sin("carrera_meta_" + i, 3, () -> andar(3.0D, -1.0D));
        paso("284_carrera_ganador", 12, () -> enServidor(sp -> PruebaCI.comprobar("no gana la carrera",
                Carrera.EVENTO.podio().size() == 1 && sp.getInventory().countItem(Items.EMERALD) == 2)));
        paso("285_carrera_resumen", 25, () -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        paso("286_carrera_panel_espera", 10, () -> {
            enServidor(sp -> PruebaCI.comprobar("la carrera no se acaba", !Carrera.EVENTO.enMarcha()));
            eventosCompeticion().elegir(Carrera.ID);
        });
        sin("competir_limpiar", 5, () -> {
            mc.setScreen(null);
            enServidor(sp -> {
                Carrera.EVENTO.borrar(organizador(sp));
                Busqueda.EVENTO.alCerrar(sp.server);
                Carrera.EVENTO.alCerrar(sp.server);
                fijar("eventos.competir.min_participantes_premio", 3);
                sp.getInventory().clearContent();
                sp.setGameMode(GameType.CREATIVE);
                mirarCompeticion(sp, 20.0F);
            });
        });
    }
}
