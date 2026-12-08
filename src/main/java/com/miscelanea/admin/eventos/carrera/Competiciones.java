package com.miscelanea.admin.eventos.carrera;

import com.miscelanea.Miscelanea;
import com.miscelanea.admin.Panel;
import com.miscelanea.admin.PanelRed;
import com.miscelanea.admin.Rangos;
import com.miscelanea.admin.eventos.Eventos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * La búsqueda del tesoro y la carrera: registra el cofre del tesoro (solo el bloque: no tiene objeto), las opciones de
 * la configuración y lo que se puede hacer desde la sección Eventos del panel además de lanzar y parar (poner y quitar
 * cofres, mandar pistas, marcar el recorrido). Como todo lo del panel, solo llega si el jugador puede usar la sección
 * ({@code Panel.puede}), y aun así se mira lo que trae.
 */
public final class Competiciones {

    private Competiciones() {}

    private static final DeferredRegister<Block> BLOQUES = DeferredRegister.create(ForgeRegistries.BLOCKS, Miscelanea.MOD_ID);

    /** El cofre del tesoro: solo el bloque (no tiene objeto, a propósito: ver {@link CofreTesoro}). */
    public static final RegistryObject<CofreTesoro> COFRE = BLOQUES.register("cofre_tesoro", () -> new CofreTesoro(BlockBehaviour.Properties.of()
            .mapColor(MapColor.GOLD).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.BLOCK)
            .sound(SoundType.WOOD).noOcclusion().lightLevel(s -> 7)));

    /** El registro del bloque: se llama desde el constructor de {@code Miscelanea} ({@code PanelRegistro}). */
    public static void registrarBloques(IEventBus modBus) {
        BLOQUES.register(modBus);
    }

    /** Lo que la búsqueda y la carrera tienen que oír del juego (bus de Forge). */
    @Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class AlJuego {

        private AlJuego() {}

        /** El cofre del tesoro solo lo rompe, en creativo, quien tiene la sección Eventos. */
        @SubscribeEvent
        public static void romper(BlockEvent.BreakEvent e) {
            if (e.getState().getBlock() instanceof CofreTesoro && !CofreTesoro.puedeRomper(e.getPlayer())) e.setCanceled(true);
        }

        /** Cambiar de dimensión (un portal, un comando) cuenta para la búsqueda y la carrera. */
        @SubscribeEvent
        public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
            if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer j) Competicion.teletransportado(j, "dimension");
        }
    }

    /** Lo llama {@code Eventos.registrar()}, después de apuntar los dos eventos. */
    public static void registrar() {
        Premio.alRegistrar();
        Busqueda.EVENTO.alRegistrar();
        Carrera.EVENTO.alRegistrar();

        PanelRed.alRecibir(Panel.EVENTOS, "busqueda_poner", (j, b) -> {
            String mal = Busqueda.EVENTO.poner(j);
            contestar(j, Busqueda.ID, mal);
            Eventos.sincronizar(j.server);
            Rangos.exigir(mal == null, "no se pone el cofre: " + mal);
        });
        PanelRed.alRecibir(Panel.EVENTOS, "busqueda_quitar", (j, b) -> {
            int n = Busqueda.EVENTO.quitar(j, b.readBoolean());
            contestar(j, Busqueda.ID, n > 0 ? null : "evento.miscelanea.busqueda.nada_que_quitar");
            Eventos.sincronizar(j.server);
            Rangos.exigir(n > 0, "no había cofres que quitar");
        });
        PanelRed.alRecibir(Panel.EVENTOS, "busqueda_pista", (j, b) -> {
            String texto = Rangos.limpiar(b.readUtf(Busqueda.MAX_PISTA * 4), Busqueda.MAX_PISTA, false);
            if (texto == null) contestar(j, Busqueda.ID, "evento.miscelanea.busqueda.pista_no_vale");
            Rangos.exigir(texto != null, "la pista no vale");
            String mal = Busqueda.EVENTO.pista(j, texto);
            contestar(j, Busqueda.ID, mal);
            Rangos.exigir(mal == null, "no se manda la pista: " + mal);
        });
        PanelRed.alRecibir(Panel.EVENTOS, "carrera_marcar", (j, b) -> {
            String mal = Carrera.EVENTO.marcar(j, b.readVarInt());
            contestar(j, Carrera.ID, mal);
            Eventos.sincronizar(j.server);
            Rangos.exigir(mal == null, "no se marca el punto: " + mal);
        });
        PanelRed.alRecibir(Panel.EVENTOS, "carrera_borrar", (j, b) -> {
            boolean hecho = Carrera.EVENTO.borrar(j);
            contestar(j, Carrera.ID, hecho ? null : "evento.miscelanea.carrera.nada_que_borrar");
            Eventos.sincronizar(j.server);
            Rangos.exigir(hecho, "no había recorrido que borrar");
        });
    }

    /** Le dice al panel de quien lo pidió cómo ha ido (lo enseña la vista del evento, como el resultado de lanzarlo). */
    private static void contestar(net.minecraft.server.level.ServerPlayer j, String id, String motivo) {
        PanelRed.enviar(j, Panel.EVENTOS, "resultado", b -> {
            b.writeUtf(id);
            b.writeUtf(motivo == null ? "" : motivo);
        });
    }
}
