package com.miscelanea.client.prueba;

import com.miscelanea.client.pociones.EcoCliente;
import com.miscelanea.client.pociones.EspejismoCliente;
import com.miscelanea.client.pociones.HuellasCliente;
import com.miscelanea.client.pociones.PantallaCliente;
import com.miscelanea.client.pociones.TermicaCliente;
import com.miscelanea.client.pociones.VistaPociones;
import com.miscelanea.pociones.EstadoPociones;
import com.miscelanea.pociones.Pocion;
import com.miscelanea.pociones.Pociones;
import com.miscelanea.pociones.Tamanos;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.joml.Matrix4f;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.miscelanea.client.prueba.PruebaCI.comprobar;
import static com.miscelanea.client.prueba.PruebaCI.enServidor;
import static com.miscelanea.client.prueba.PruebaCI.paso;
import static com.miscelanea.client.prueba.PruebaCI.sin;

/**
 * Los pasos de las pociones que vienen de Nova 3 en la prueba en el juego (capturas 300 a 339): gigante y enano vistos
 * por otro (en tercera y en primera persona, el gigante que va al nether y vuelve, el enano pegado a una pared con mucho
 * campo de visión), el espejismo, la ecolocalización (la pantalla, los sonidos y la palmada), la burbuja, el fantasma
 * (de frente, comprobado en los píxeles, y de reojo), el camaleón, las huellas, el imán, la visión térmica a través de
 * una pared, la sepia, el blanco y negro, el ciego al color, el mareo, los controles cambiados, los iconos, las botellas
 * y el soporte con una receta.
 *
 * <p>Los «otros jugadores» son jugadores de mentira que solo existen en este cliente: su estado se les pone a mano, igual
 * que lo pondría el servidor (los datos sincronizados del juego). Lo de uno mismo y el cerdo gigante, en cambio, lo
 * decide el servidor integrado (con {@code /miscelanea pocion}). En la CI no hay Pehkui: el tamaño va por el camino
 * propio (el de Pehkui lo prueban las GameTests).
 */
final class PasosPociones {

    private PasosPociones() {}

    private static final int ALTURA = Pasos.ALTURA;
    private static final int ID = 900330;
    /** El gancho del vanish de verdad (el del panel), para dejarlo como estaba tras los pasos que lo cambian. */
    private static java.util.function.Predicate<net.minecraft.world.entity.Entity> ocultaAntes = e -> false;
    private static java.util.function.BooleanSupplier veAntes = () -> false;
    private static volatile BlockPos origen = BlockPos.ZERO;
    /** Lo que se hace en cada tic del cliente (mover a los de mentira), o null. */
    private static volatile Runnable mover;
    private static int reloj;
    private static double antesX, antesZ, desvio;
    /** Fantasma de frente: el centro de la pantalla con él escondido y sin esconder. */
    private static int[] conFantasma, sinEsconder;
    private static int ondasAntes;

    private static void ordenar(ServerPlayer sp, String orden) {
        // sin la respuesta en el chat (taparía las capturas)
        sp.server.getCommands().performPrefixedCommand(sp.createCommandSourceStack().withPermission(4).withSuppressedOutput(), orden);
    }

    /** Lleva al jugador a un sitio del escenario (relativo al origen), mirando hacia ahí. */
    private static void ir(ServerPlayer sp, double x, double z, float giro, float inclinacion) {
        BlockPos o = origen;
        sp.teleportTo(sp.serverLevel(), o.getX() + x, ALTURA, o.getZ() + z, giro, inclinacion);
    }

    /** Un jugador de mentira (solo en este cliente) en ese sitio del escenario, mirando hacia ese lado. */
    private static RemotePlayer otro(int n, String nombre, double x, double z, float giro, int pasos) {
        Minecraft mc = Minecraft.getInstance();
        RemotePlayer r = new RemotePlayer(mc.level, new GameProfile(UUID.nameUUIDFromBytes(("pociones_" + nombre).getBytes(StandardCharsets.UTF_8)), nombre));
        r.setId(ID + n);
        colocar(r, x, z, giro);
        mc.level.addPlayer(ID + n, r);
        // lo mismo que pondría el servidor
        r.getEntityData().set(EstadoPociones.ESTADO, EstadoPociones.juntar(0, pasos));
        return r;
    }

    private static void colocar(RemotePlayer r, double x, double z, float giro) {
        BlockPos o = origen;
        r.absMoveTo(o.getX() + x, ALTURA, o.getZ() + z, giro, 0.0F);
        r.setYHeadRot(giro);
        r.setYBodyRot(giro);
        r.setOnGround(true);
    }

    private static RemotePlayer de(int n) {
        Entity e = Minecraft.getInstance().level.getEntity(ID + n);
        return e instanceof RemotePlayer r ? r : null;
    }

    private static void quitarOtros() {
        Minecraft mc = Minecraft.getInstance();
        mover = null;
        for (int n = 0; n < 10; n++)
            if (mc.level.getEntity(ID + n) != null) mc.level.removeEntity(ID + n, Entity.RemovalReason.DISCARDED);
    }

    private static void marcar(RemotePlayer r, Pocion p) {
        int e = r.getEntityData().get(EstadoPociones.ESTADO);
        r.getEntityData().set(EstadoPociones.ESTADO, e | 1 << (8 + p.marca()));
    }

    private static void desmarcar(RemotePlayer r, Pocion p) {
        int e = r.getEntityData().get(EstadoPociones.ESTADO);
        r.getEntityData().set(EstadoPociones.ESTADO, e & ~(1 << (8 + p.marca())));
    }

    static void definir() {
        Minecraft mc = Minecraft.getInstance();
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            Runnable r = mover;
            if (e.phase == TickEvent.Phase.END && r != null && mc.level != null && !mc.isPaused()) {
                reloj++;
                r.run();
            }
        });
        sin("pociones_preparar", 30, () -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.gui.getChat().clearMessages(false);
            enServidor(sp -> {
                ServerLevel l = sp.serverLevel();
                BlockPos o = new BlockPos(sp.getBlockX() + 40, ALTURA, sp.getBlockZ());
                origen = o;
                ordenar(sp, "miscelanea pocion quitar @s");
                sp.setGameMode(GameType.CREATIVE);
                sp.getInventory().clearContent();
                l.setDayTime(6000L);
                for (int x = -12; x <= 12; x++)
                    for (int z = -8; z <= 16; z++) {
                        l.setBlockAndUpdate(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
                        for (int y = 0; y < 10; y++) l.setBlockAndUpdate(o.offset(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                // colores al fondo, para ver la escala y los efectos de pantalla
                Block[] colores = {Blocks.RED_WOOL, Blocks.ORANGE_WOOL, Blocks.YELLOW_WOOL, Blocks.LIME_WOOL, Blocks.GREEN_WOOL,
                        Blocks.CYAN_WOOL, Blocks.BLUE_WOOL, Blocks.PURPLE_WOOL, Blocks.MAGENTA_WOOL};
                for (int i = 0; i < colores.length; i++)
                    for (int y = 0; y < 4; y++) l.setBlockAndUpdate(o.offset(-8 + i * 2, y, 14), colores[i].defaultBlockState());
                ir(sp, 0.5D, 0.5D, 0.0F, 10.0F);
            });
        });
        // la prueba va dos veces: sin Pehkui (el camino propio) y con Pehkui en el cliente (su escala)
        sin("pociones_modo", 1, () -> comprobar("el tamaño no va por " + (Tamanos.hayPehkui() ? "Pehkui" : "el camino propio") + ": " + Tamanos.modo(),
                Tamanos.modo() == (Tamanos.hayPehkui() ? Tamanos.Modo.PEHKUI : Tamanos.Modo.PROPIO)));
        tamanos(mc);
        espejismo(mc);
        eco(mc);
        burbuja(mc);
        fantasma(mc);
        camaleonYHuellas(mc);
        iman(mc);
        termica(mc);
        pantalla(mc);
        recuperado(mc);
        iconosYSoporte(mc);
    }

    // ---------------------------------------------------------------- gigante y enano

    private static void tamanos(Minecraft mc) {
        paso("300_tamanos_vistos_por_otro", 30, () -> {
            otro(0, "Gigante", -1.5D, 6.0D, 180.0F, 1);
            otro(1, "Normal", 0.5D, 6.0D, 180.0F, 0);
            otro(2, "Enana", 2.0D, 6.0D, 180.0F, -1);
            // y un cerdo gigante de verdad: lo decide el servidor y llega por los datos sincronizados
            enServidor(sp -> {
                Pig p = EntityType.PIG.create(sp.serverLevel());
                BlockPos o = origen;
                p.moveTo(o.getX() + 4.0D, ALTURA, o.getZ() + 7.0D, 200.0F, 0.0F);
                p.setNoAi(true);
                p.addEffect(Pociones.GIGANTE.instancia(6000, 0));
                sp.serverLevel().addFreshEntity(p);
                ir(sp, 0.5D, 0.5D, 0.0F, 8.0F);
            });
        });
        sin("tamanos_comprobar", 2, () -> {
            Entity cerdo = null;
            for (Entity e : mc.level.entitiesForRendering())
                if (e instanceof Pig) cerdo = e;
            comprobar("el cerdo gigante no llega gigante al cliente: " + (cerdo == null ? "no está" : cerdo.getBbHeight()),
                    cerdo != null && Math.abs(cerdo.getBbHeight() - 1.8F) < 0.01F);
            comprobar("la gigante de mentira no mide el doble: " + de(0).getBbHeight(), Math.abs(de(0).getBbHeight() - 3.6F) < 0.01F);
        });
        // uno mismo gigante, con una normal y una enana al lado, en tercera persona de frente
        paso("301_gigante_tercera", 40, () -> {
            quitarOtros();
            otro(1, "Normal", 2.0D, 1.5D, 180.0F, 0);
            otro(2, "Enana", 3.2D, 1.5D, 180.0F, -1);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion dar @s gigante 600");
                ir(sp, 0.5D, 0.5D, 15.0F, 5.0F);
            });
        });
        paso("302_gigante_primera", 25, () -> {
            comprobar("el gigante no mide el doble: " + mc.player.getBbHeight(), Math.abs(mc.player.getBbHeight() - 3.6F) < 0.01F);
            comprobar("los ojos del gigante no están arriba: " + mc.player.getEyeHeight(), mc.player.getEyeHeight() > 3.0F);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            quitarOtros();
            otro(1, "Normal", 0.0D, 3.5D, 180.0F, 0);
            otro(2, "Enana", 1.4D, 3.5D, 180.0F, -1);
            enServidor(sp -> ir(sp, 0.5D, 0.5D, 0.0F, 35.0F));
        });
        sin("alcance_gigante", 2, () -> comprobar("el alcance del gigante para bloques pasa de " + Tamanos.MAX_ALCANCE_BLOQUES + ": "
                + mc.player.getBlockReach(), mc.player.getBlockReach() <= Tamanos.MAX_ALCANCE_BLOQUES + 0.51D));
        // al cambiar de dimensión sigue siendo gigante (en el servidor y en el cliente)
        sin("gigante_al_nether", 40, () -> enServidor(sp -> {
            ServerLevel nether = sp.server.getLevel(Level.NETHER);
            if (nether != null) sp.teleportTo(nether, origen.getX() + 0.5D, 140.0D, origen.getZ() + 0.5D, 0.0F, 0.0F);
        }));
        sin("gigante_en_el_nether", 2, () -> {
            comprobar("no llega al nether", mc.level.dimension() == Level.NETHER);
            comprobar("en el nether no es gigante: " + mc.player.getBbHeight(), Math.abs(mc.player.getBbHeight() - 3.6F) < 0.01F);
            enServidor(sp -> comprobar("en el nether el servidor no lo ve gigante: " + sp.getBbHeight(), Math.abs(sp.getBbHeight() - 3.6F) < 0.01F));
        });
        sin("gigante_vuelve", 40, () -> enServidor(sp -> sp.teleportTo(sp.server.overworld(), origen.getX() + 0.5D, ALTURA, origen.getZ() + 0.5D, 0.0F, 35.0F)));
        sin("gigante_de_vuelta", 2, () -> {
            comprobar("no vuelve al mundo normal", mc.level.dimension() == Level.OVERWORLD);
            comprobar("al volver no es gigante: " + mc.player.getBbHeight(), Math.abs(mc.player.getBbHeight() - 3.6F) < 0.01F);
        });
        paso("303_enano_tercera", 40, () -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            quitarOtros();
            otro(1, "Normal", 1.6D, 1.0D, 180.0F, 0);
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion quitar @s gigante");
                ordenar(sp, "miscelanea pocion dar @s enano 600");
                ir(sp, 0.5D, 0.5D, 20.0F, 10.0F);
            });
        });
        paso("304_enano_primera", 25, () -> {
            comprobar("el enano no mide la mitad: " + mc.player.getBbHeight(), Math.abs(mc.player.getBbHeight() - 0.9F) < 0.01F);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            quitarOtros();
            otro(1, "Normal", 0.5D, 2.5D, 180.0F, 0);
            otro(2, "Gigante", -1.5D, 4.0D, 160.0F, 1);
            enServidor(sp -> ir(sp, 0.5D, 0.5D, 0.0F, -15.0F));
        });
        // enano ×⅓ pegado a una pared, con el campo de visión al máximo: no se ve a través
        sin("enano_pared_preparar", 30, () -> {
            quitarOtros();
            mc.options.fov().set(110);
            enServidor(sp -> {
                BlockPos o = origen;
                for (int x = -3; x <= 3; x++)
                    for (int y = 0; y < 4; y++) sp.serverLevel().setBlockAndUpdate(o.offset(x, y, 2), Blocks.STONE.defaultBlockState());
                ordenar(sp, "miscelanea pocion quitar @s");
                ordenar(sp, "miscelanea pocion dar @s enano 600 2");
                // la caja mide 0,2 de ancho: pegado a la pared (que empieza en z = 2), mirando en diagonal hacia ella
                sp.teleportTo(sp.serverLevel(), o.getX() + 0.5D, ALTURA, o.getZ() + 1.895D, 35.0F, 10.0F);
            });
        });
        paso("305_enano_pared_fov", 10, () -> {
            comprobar("el enano fuerte no mide un tercio: " + mc.player.getBbHeight(), Math.abs(mc.player.getBbHeight() - 0.6F) < 0.01F);
            Matrix4f p = mc.gameRenderer.getProjectionMatrix(110.0D);
            float cerca = p.m32() / (p.m22() - 1.0F);
            comprobar("el plano cercano no encoge con el enano: " + cerca, cerca < 0.02F);
        });
        sin("enano_pared_fin", 5, () -> {
            mc.options.fov().set(70);
            enServidor(sp -> {
                BlockPos o = origen;
                for (int x = -3; x <= 3; x++)
                    for (int y = 0; y < 4; y++) sp.serverLevel().setBlockAndUpdate(o.offset(x, y, 2), Blocks.AIR.defaultBlockState());
                ordenar(sp, "miscelanea pocion quitar @s");
                for (Pig p : sp.serverLevel().getEntitiesOfClass(Pig.class, new AABB(origen).inflate(20.0D))) p.discard();
            });
        });
    }

    // ---------------------------------------------------------------- espejismo

    private static void espejismo(Minecraft mc) {
        paso("306_espejismo", 30, () -> {
            quitarOtros();
            mc.options.hideGui = false;
            mc.gui.getChat().clearMessages(false);
            enServidor(sp -> ir(sp, 0.5D, 0.5D, 0.0F, 5.0F));
            // Beto se ha bebido un espejismo y le ha tocado parecerse a mí; Cris es Cris
            RemotePlayer beto = otro(1, "Beto", -0.7D, 3.5D, 180.0F, 0);
            otro(2, "Cris", 1.7D, 3.5D, 180.0F, 0);
            beto.getEntityData().set(EstadoPociones.ESPEJO, Optional.of(mc.player.getUUID()));
            marcar(beto, Pociones.ESPEJISMO);
            // una puntuación debajo del nombre (solo en este cliente): Beto tiene que enseñar la mía (7), no la suya (99)
            Scoreboard sb = mc.level.getScoreboard();
            Objective ob = sb.getObjective("prueba_pociones");
            if (ob == null) ob = sb.addObjective("prueba_pociones", ObjectiveCriteria.DUMMY, net.minecraft.network.chat.Component.literal("puntos"),
                    ObjectiveCriteria.RenderType.INTEGER);
            sb.setDisplayObjective(2, ob);
            sb.getOrCreatePlayerScore(mc.player.getScoreboardName(), ob).setScore(7);
            sb.getOrCreatePlayerScore("Beto", ob).setScore(99);
            sb.getOrCreatePlayerScore("Cris", ob).setScore(42);
        });
        sin("espejismo_comprobar", 2, () -> {
            RemotePlayer beto = de(1);
            comprobar("el espejismo no se aplica", beto != null && EspejismoCliente.imitado(beto) != null
                    && beto.getSkinTextureLocation().equals(mc.player.getSkinTextureLocation()));
            comprobar("la puntuación de debajo del nombre delata al del espejismo",
                    mc.player.getScoreboardName().equals(EspejismoCliente.nombrePuntuacion(beto, "Beto")));
            Scoreboard sb = mc.level.getScoreboard();
            Objective ob = sb.getObjective("prueba_pociones");
            if (ob != null) {
                sb.setDisplayObjective(2, null);
                sb.removeObjective(ob);
            }
            mc.options.hideGui = true;
        });
    }

    // ---------------------------------------------------------------- ecolocalización

    private static void eco(Minecraft mc) {
        paso("307_eco_pantalla", 14, () -> {
            quitarOtros();
            otro(1, "Beto", 2.0D, 4.0D, 200.0F, 0);
            enServidor(sp -> {
                BlockPos o = origen;
                for (int y = 0; y < 3; y++) {
                    sp.serverLevel().setBlockAndUpdate(o.offset(-2, y, 5), Blocks.STONE.defaultBlockState());
                    sp.serverLevel().setBlockAndUpdate(o.offset(3, y, 7), Blocks.STONE.defaultBlockState());
                }
                ordenar(sp, "miscelanea pocion dar @s ecolocalizacion 120");
                ir(sp, 0.5D, 0.5D, 0.0F, 12.0F);
            });
        });
        sin("eco_sonidos", 8, () -> {
            comprobar("no tengo ecolocalización", EcoCliente.activo());
            BlockPos o = origen;
            // unos sonidos (en la CI no hay audio: se lanzan las ondas como las lanzaría el sonido)
            EcoCliente.onda(o.getX() + 2.0D, ALTURA + 1.0D, o.getZ() + 4.0D, false);
            EcoCliente.onda(o.getX() - 2.0D, ALTURA + 0.5D, o.getZ() + 6.0D, false);
        });
        paso("308_eco_sonidos", 1, () -> {});
        sin("eco_agacharse", 10, () -> {
            ondasAntes = EcoCliente.ondasLanzadas;
            mc.options.keyShift.setDown(true);
        });
        paso("309_eco_palmada", 4, () -> {
            mc.options.keyShift.setDown(false);
            comprobar("al agacharse no llega la palmada del servidor", EcoCliente.ondasLanzadas > ondasAntes);
        });
        sin("eco_aristas", 2, () -> comprobar("la onda no enseña nada: " + EcoCliente.bloquesVistos(), EcoCliente.bloquesVistos() > 20));
        sin("eco_fin", 10, () -> {
            quitarOtros();
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion quitar @s");
                BlockPos o = origen;
                for (int y = 0; y < 3; y++) {
                    sp.serverLevel().setBlockAndUpdate(o.offset(-2, y, 5), Blocks.AIR.defaultBlockState());
                    sp.serverLevel().setBlockAndUpdate(o.offset(3, y, 7), Blocks.AIR.defaultBlockState());
                }
            });
        });
    }

    // ---------------------------------------------------------------- burbuja

    private static void burbuja(Minecraft mc) {
        paso("310_burbuja", 50, () -> {
            quitarOtros();
            RemotePlayer cris = otro(1, "Cris", 2.2D, 2.0D, 180.0F, 0);
            marcar(cris, Pociones.BURBUJA);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion dar @s burbuja 60");
                ir(sp, 0.5D, 0.5D, 25.0F, 10.0F);
            });
        });
        sin("burbuja_comprobar", 2, () -> {
            comprobar("la burbuja no sube", mc.player.getY() > ALTURA + 0.5D);
            comprobar("no me veo la burbuja", EstadoPociones.tiene(mc.player, Pociones.BURBUJA));
        });
        sin("burbuja_fin", 30, () -> {
            quitarOtros();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion quitar @s");
                ir(sp, 0.5D, 0.5D, 0.0F, 8.0F);
            });
        });
    }

    // ---------------------------------------------------------------- fantasma

    private static void fantasma(Minecraft mc) {
        paso("311_fantasma_de_frente", 20, () -> {
            // el de la prueba es op y ve el vanish (y quien lo ve, ve los nombres del fantasma): aquí, como un jugador más
            veAntes = VistaPociones.veVanish;
            VistaPociones.veVanish = () -> false;
            RemotePlayer f = otro(0, "Fanta", 0.5D, 5.0D, 180.0F, 0);
            marcar(f, Pociones.FANTASMA);
            otro(1, "Normal", 2.6D, 5.0D, 180.0F, 0);
        });
        sin("fantasma_de_frente_comprobar", 2, () -> {
            comprobar("al fantasma se le ve de frente: " + VistaPociones.alfa(de(0), 1.0F), VistaPociones.alfa(de(0), 1.0F) == 0.0F);
            comprobar("al fantasma de frente se le ve el nombre", VistaPociones.sinNombre(de(0)));
            comprobar("al jugador normal no se le ve el nombre (la prueba no vale)", !VistaPociones.sinNombre(de(1)));
            VistaPociones.veVanish = () -> true;
            comprobar("quien ve el vanish no ve el nombre del fantasma", !VistaPociones.sinNombre(de(0)));
            VistaPociones.veVanish = () -> false;
            // lo que de verdad hay en la pantalla: se compara con lo mismo sin fantasma (y con él sin esconder)
            conFantasma = centro();
            desmarcar(de(0), Pociones.FANTASMA);
        });
        sin("fantasma_sin_esconder", 2, () -> {
            sinEsconder = centro();
            Minecraft.getInstance().level.removeEntity(ID, Entity.RemovalReason.DISCARDED);
        });
        sin("fantasma_fondo", 4, () -> {
            int[] fondo = centro();
            double escondido = distintos(conFantasma, fondo), visible = distintos(sinEsconder, fondo);
            comprobar("sin esconder, el jugador no se ve en el centro (la prueba no vale): " + visible, visible > 0.06D);
            comprobar("al fantasma de frente se le ve en la pantalla: " + escondido, escondido < 0.01D);
            marcar(otro(0, "Fanta", 0.5D, 5.0D, 180.0F, 0), Pociones.FANTASMA);
        });
        // girando la cabeza ~48°: el fantasma cae en el borde izquierdo de la pantalla
        paso("312_fantasma_de_reojo", 20, () -> enServidor(sp -> ir(sp, 0.5D, 0.5D, 48.0F, 8.0F)));
        sin("fantasma_de_reojo_comprobar", 2, () -> {
            VistaPociones.veVanish = veAntes;
            comprobar("al fantasma no se le ve de reojo", VistaPociones.alfa(de(0), 1.0F) == 1.0F);
            comprobar("el fantasma no lleva su tinte azulado", VistaPociones.tinteFantasma(de(0)));
        });
    }

    // ---------------------------------------------------------------- camaleón y huellas

    private static void camaleonYHuellas(Minecraft mc) {
        paso("313_camaleon_quieto", 40, () -> {
            quitarOtros();
            enServidor(sp -> ir(sp, 0.5D, 0.5D, 0.0F, 8.0F));
            RemotePlayer c = otro(2, "Cami", -0.8D, 4.5D, 180.0F, 0);
            marcar(c, Pociones.CAMALEON);
            otro(1, "Normal", 2.0D, 4.5D, 180.0F, 0);
        });
        sin("camaleon_quieto_comprobar", 2, () ->
                comprobar("el camaleón quieto se ve mucho: " + VistaPociones.camaleonAhora(de(2)), VistaPociones.camaleonAhora(de(2)) < 0.2F));
        paso("314_camaleon_andando", 14, () -> {
            reloj = 0;
            mover = () -> {
                RemotePlayer c = de(2);
                if (c != null) colocar(c, -3.0D + (reloj % 40) * 0.22D, 4.5D, 270.0F);
            };
        });
        sin("camaleon_andando_comprobar", 2, () -> {
            comprobar("el camaleón andando no se ve más: " + VistaPociones.camaleonAhora(de(2)), VistaPociones.camaleonAhora(de(2)) > 0.7F);
            mover = null;
        });
        sin("huellas_andar", 60, () -> {
            quitarOtros();
            RemotePlayer h = otro(3, "Hue", 0.5D, 11.0D, 180.0F, 0);
            marcar(h, Pociones.HUELLAS);
            reloj = 0;
            // viene hacia la cámara haciendo eses; la cámara, en el aire y mirando hacia abajo
            mover = () -> {
                RemotePlayer r = de(3);
                if (r == null) return;
                double x = 0.5D + Math.sin(reloj * 0.12D) * 1.4D, z = 11.0D - reloj * 0.16D;
                double dx = x - (r.getX() - origen.getX()), dz = z - (r.getZ() - origen.getZ());
                colocar(r, x, z, (float) Math.toDegrees(Math.atan2(-dx, dz)));
            };
            enServidor(sp -> {
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                BlockPos o = origen;
                sp.teleportTo(sp.serverLevel(), o.getX() + 0.5D, ALTURA + 3.0D, o.getZ() - 1.0D, 0.0F, 50.0F);
            });
        });
        paso("315_huellas", 5, () -> mover = null);
        sin("huellas_comprobar", 2, () -> comprobar("no hay huellas: " + HuellasCliente.pisadas(), HuellasCliente.pisadas() > 10));
    }

    // ---------------------------------------------------------------- imán

    private static void iman(Minecraft mc) {
        sin("iman_preparar", 10, () -> {
            quitarOtros();
            enServidor(sp -> {
                sp.getAbilities().flying = false;
                sp.onUpdateAbilities();
                ordenar(sp, "miscelanea pocion dar @s iman 60");
                ir(sp, 0.5D, 0.5D, 0.0F, 25.0F);
            });
        });
        paso("316_iman", 6, () -> enServidor(sp -> {
            BlockPos o = origen;
            Item[] cosas = {Items.DIAMOND, Items.APPLE, Items.IRON_INGOT, Items.EMERALD, Items.GOLD_INGOT, Items.REDSTONE};
            for (int i = 0; i < cosas.length; i++) {
                ItemEntity it = new ItemEntity(sp.serverLevel(), o.getX() - 2.5D + i, ALTURA + 0.2D, o.getZ() + 5.5D, new ItemStack(cosas[i]));
                it.setNoPickUpDelay();
                it.setDeltaMovement(0.0D, 0.0D, 0.0D);
                sp.serverLevel().addFreshEntity(it);
            }
        }));
        sin("iman_comprobar", 2, () -> enServidor(sp -> {
            BlockPos o = origen;
            List<ItemEntity> l = sp.serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(10.0D));
            int cerca = 0;
            for (ItemEntity it : l) if (it.getZ() < o.getZ() + 5.0D) cerca++;
            comprobar("el imán no atrae los objetos: " + cerca + " de " + l.size(), l.isEmpty() || cerca >= l.size() / 2);
            for (ItemEntity it : l) it.discard();
            ordenar(sp, "miscelanea pocion quitar @s");
            sp.getInventory().clearContent();
        }));
    }

    // ---------------------------------------------------------------- visión térmica

    private static void termica(Minecraft mc) {
        sin("termica_preparar", 20, () -> {
            enServidor(sp -> {
                ServerLevel l = sp.serverLevel();
                BlockPos o = origen;
                for (int x = -5; x <= 5; x++)
                    for (int y = 0; y < 5; y++) l.setBlockAndUpdate(o.offset(x, y, 3), Blocks.STONE_BRICKS.defaultBlockState());
                Pig p = EntityType.PIG.create(l);
                p.moveTo(o.getX() + 2.5D, ALTURA, o.getZ() + 6.5D, 160.0F, 0.0F);
                p.setNoAi(true);
                l.addFreshEntity(p);
                ordenar(sp, "miscelanea pocion dar @s vision_termica 60");
                ir(sp, 0.5D, -2.5D, 0.0F, 5.0F);
            });
            otro(4, "Tras", -1.5D, 7.0D, 180.0F, 0);
            otro(5, "Oculto", 0.5D, 9.0D, 180.0F, 0);
            // Oculto está en vanish para este cliente (como lo diría el panel de admins)
            ocultaAntes = VistaPociones.ocultaPorVanish;
            VistaPociones.ocultaPorVanish = e -> e.getId() == ID + 5;
        });
        paso("317_termica_pared", 10, () -> {});
        sin("termica_comprobar", 2, () -> {
            comprobar("la térmica no ve a través de la pared: " + TermicaCliente.vistas(), TermicaCliente.vistas() >= 2);
            comprobar("la térmica revela a quien está en vanish", !TermicaCliente.brilla(de(5)) && TermicaCliente.brilla(de(4)));
            comprobar("el shader de la térmica no se carga: " + PantallaCliente.fallos(), PantallaCliente.cargado("vision_termica"));
            VistaPociones.ocultaPorVanish = ocultaAntes;
            quitarOtros();
            enServidor(sp -> {
                ServerLevel l = sp.serverLevel();
                for (int x = -5; x <= 5; x++)
                    for (int y = 0; y < 5; y++) l.setBlockAndUpdate(origen.offset(x, y, 3), Blocks.AIR.defaultBlockState());
                for (Pig p : l.getEntitiesOfClass(Pig.class, new AABB(origen).inflate(20.0D))) p.discard();
                ordenar(sp, "miscelanea pocion quitar @s");
                ir(sp, 0.5D, 0.5D, 0.0F, 3.0F);
            });
        });
    }

    // ---------------------------------------------------------------- pantalla, mareo y controles

    private static void pantalla(Minecraft mc) {
        efectoPantalla("318_sepia", "sepia 60", "sepia");
        efectoPantalla("319_blanco_y_negro", "sepia 60 2", "sepia");
        efectoPantalla("320_ciego_al_color", "ciego_al_color 60", "ciego_al_color");
        paso("321_mareo", 30, () -> {
            com.miscelanea.client.pociones.ControlesCliente.fotogramasMareo = 0;
            com.miscelanea.client.pociones.ControlesCliente.giroMareoMax = 0.0F;
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion quitar @s");
                ordenar(sp, "miscelanea pocion dar @s mareo 60 2");
            });
        });
        sin("mareo_andar", 24, () -> {
            comprobar("el mareo no mueve la cámara: " + com.miscelanea.client.pociones.ControlesCliente.fotogramasMareo + " fotogramas, "
                            + com.miscelanea.client.pociones.ControlesCliente.giroMareoMax + "°",
                    com.miscelanea.client.pociones.ControlesCliente.fotogramasMareo > 0 && com.miscelanea.client.pociones.ControlesCliente.giroMareoMax > 1.0F);
            antesX = mc.player.getX();
            antesZ = mc.player.getZ();
            desvio = 0.0D;
            mover = () -> desvio = Math.max(desvio, Math.abs(Minecraft.getInstance().player.getX() - antesX));
            mc.options.keyUp.setDown(true);
        });
        sin("mareo_andar_comprobar", 4, () -> {
            mc.options.keyUp.setDown(false);
            mover = null;
            comprobar("con mareo no se anda: " + (mc.player.getZ() - antesZ), mc.player.getZ() > antesZ + 1.0D);
            comprobar("con mareo se anda recto: " + desvio, desvio > 0.15D);
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion quitar @s");
                ir(sp, 0.5D, 0.5D, 0.0F, 3.0F);
            });
        });
        // controles cambiados (sin captura: se mira que anda al revés)
        sin("controles_preparar", 20, () -> enServidor(sp -> {
            ordenar(sp, "miscelanea pocion dar @s controles_cambiados 30");
            ir(sp, 0.5D, 0.5D, 0.0F, 3.0F);
        }));
        sin("controles_andar", 12, () -> {
            antesZ = mc.player.getZ();
            mc.options.keyUp.setDown(true);
        });
        sin("controles_comprobar", 2, () -> {
            mc.options.keyUp.setDown(false);
            comprobar("con controles cambiados, «delante» no va hacia atrás: " + (mc.player.getZ() - antesZ), mc.player.getZ() < antesZ - 0.3D);
            enServidor(sp -> ordenar(sp, "miscelanea pocion quitar @s"));
        });
    }

    /** Un efecto de pantalla: se lo da al jugador, mirando a los colores del fondo, y mira que su shader se carga. */
    private static void efectoPantalla(String captura, String orden, String shader) {
        paso(captura, 30, () -> enServidor(sp -> {
            ordenar(sp, "miscelanea pocion quitar @s");
            ordenar(sp, "miscelanea pocion dar @s " + orden);
            ir(sp, 0.5D, 0.5D, 0.0F, 3.0F);
        }));
        sin(captura + "_comprobar", 2, () -> comprobar("el shader " + shader + " no se carga: " + PantallaCliente.fallos(),
                PantallaCliente.cargado(shader)));
    }

    // ---------------------------------------------------------------- lo que se recupera de Miscelánea (340 a 349)

    private static void recuperado(Minecraft mc) {
        // gigante ×4 (el nivel III) en tercera persona, con una normal al lado
        paso("340_gigante_x4_tercera", 50, () -> {
            quitarOtros();
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            otro(1, "Normal", 2.5D, 2.0D, 180.0F, 0);
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion quitar @s");
                ordenar(sp, "miscelanea pocion dar @s gigante 600 3");
                ir(sp, 0.5D, 0.5D, 20.0F, 5.0F);
            });
        });
        sin("gigante_x4_comprobar", 2, () -> {
            comprobar("el gigante III no mide ×4: " + mc.player.getBbHeight(), Math.abs(mc.player.getBbHeight() - 7.2F) < 0.01F);
            comprobar("el gigante ×4 no llega más lejos: " + mc.player.getBlockReach(), mc.player.getBlockReach() > 8.0D);
        });
        paso("341_enano_x4_tercera", 40, () -> {
            quitarOtros();
            otro(1, "Normal", 2.0D, 3.0D, 200.0F, 0);
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion quitar @s");
                ordenar(sp, "miscelanea pocion dar @s enano 600 3");
                ir(sp, 0.5D, 0.5D, 200.0F, -10.0F);
            });
        });
        sin("enano_x4_comprobar", 2, () -> comprobar("el enano III no mide ×¼: " + mc.player.getBbHeight(), Math.abs(mc.player.getBbHeight() - 0.45F) < 0.01F));
        // niebla viviente: la propia (niebla gris, ceniza, grano) y la contagiada por otro a pocos bloques
        paso("342_niebla_propia", 70, () -> {
            quitarOtros();
            mc.options.hideGui = false;
            mc.gui.getChat().clearMessages(false);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            otro(1, "Cris", 1.5D, 4.0D, 180.0F, 0);
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion quitar @s");
                ordenar(sp, "miscelanea pocion dar @s niebla_viviente 120");
                ir(sp, 0.5D, 0.5D, 0.0F, 5.0F);
            });
        });
        sin("niebla_propia_comprobar", 2, () -> comprobar("la niebla no se cierra: " + com.miscelanea.client.pociones.NieblaCliente.fuerzaAhora(),
                com.miscelanea.client.pociones.NieblaCliente.fuerzaAhora() > 0.8F));
        sin("niebla_quitar", 80, () -> enServidor(sp -> ordenar(sp, "miscelanea pocion quitar @s")));
        paso("343_niebla_contagiada", 70, () -> {
            comprobar("al quitarla la niebla no se abre: " + com.miscelanea.client.pociones.NieblaCliente.fuerzaAhora(),
                    com.miscelanea.client.pociones.NieblaCliente.fuerzaAhora() < 0.1F);
            marcar(de(1), Pociones.NIEBLA_VIVIENTE);
        });
        sin("niebla_contagiada_comprobar", 2, () -> {
            float f = com.miscelanea.client.pociones.NieblaCliente.fuerzaAhora();
            comprobar("la niebla de otro a 3,5 bloques no se contagia: " + f, f > 0.4F && f < 0.95F);
            // en vanish (para este cliente) no contagia: le delataría
            ocultaAntes = VistaPociones.ocultaPorVanish;
            VistaPociones.ocultaPorVanish = e -> e.getId() == ID + 1;
        });
        sin("niebla_vanish", 80, () -> {});
        sin("niebla_vanish_comprobar", 2, () -> {
            float f = com.miscelanea.client.pociones.NieblaCliente.fuerzaAhora();
            VistaPociones.ocultaPorVanish = ocultaAntes;
            comprobar("la niebla de alguien en vanish se contagia: " + f, f < 0.1F);
            quitarOtros();
        });
        // sed de sangre: la viñeta roja que late
        paso("344_sed_de_sangre", 30, () -> enServidor(sp -> {
            ordenar(sp, "miscelanea pocion dar @s sed_de_sangre 60");
            ir(sp, 0.5D, 0.5D, 0.0F, 5.0F);
        }));
        sin("sed_comprobar", 2, () -> {
            comprobar("la sed de sangre no tiñe la pantalla", com.miscelanea.client.pociones.SangreCliente.activa());
            mc.options.hideGui = true;
            enServidor(sp -> ordenar(sp, "miscelanea pocion quitar @s"));
        });
    }

    // ---------------------------------------------------------------- iconos, botellas y soporte

    private static void iconosYSoporte(Minecraft mc) {
        sin("iconos_supervivencia", 10, () -> {
            mc.options.hideGui = false;
            mc.gui.getChat().clearMessages(false);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            // en supervivencia, para que el inventario enseñe los efectos con su nombre y las botellas
            enServidor(sp -> sp.setGameMode(GameType.SURVIVAL));
        });
        iconos("322_iconos_1", "gigante", "enano", "espejismo", "ecolocalizacion", "sed_de_sangre", "niebla_viviente", "cupido", "enemigo");
        iconos("323_iconos_2", "rebote", "luna", "pies_de_hielo", "burbuja", "fantasma", "mareo", "controles_cambiados");
        iconos("324_iconos_3", "camaleon", "huellas", "iman", "sepia", "vision_termica", "ciego_al_color");
        paso("325_botellas", 20, () -> enServidor(sp -> {
            ordenar(sp, "miscelanea pocion quitar @s");
            // la fila de arriba solo a la izquierda: el ratón está en el centro y su recuadro taparía las demás
            int[] huecos = new int[27];
            int n = 0;
            for (int k = 18; k < 36; k++) huecos[n++] = k;
            for (int k = 9; k < 13; k++) huecos[n++] = k;
            int i = 0;
            for (Pocion p : Pociones.todas()) {
                if (i >= n) break;
                Item tipo = i % 3 == 0 ? Items.POTION : i % 3 == 1 ? Items.SPLASH_POTION : Items.LINGERING_POTION;
                sp.getInventory().setItem(huecos[i], PotionUtils.setPotion(new ItemStack(tipo), p.normal()));
                i++;
            }
            sp.getInventory().setItem(0, PotionUtils.setPotion(new ItemStack(Items.TIPPED_ARROW, 16), Pociones.CUPIDO.normal()));
            sp.getInventory().setItem(1, PotionUtils.setPotion(new ItemStack(Items.POTION), Pociones.SEPIA.fuerte()));
        }));
        sin("soporte_preparar", 20, () -> {
            mc.setScreen(null);
            enServidor(sp -> {
                BlockPos sitio = origen.offset(0, 0, -6);
                sp.serverLevel().setBlockAndUpdate(sitio, Blocks.BREWING_STAND.defaultBlockState());
                if (sp.serverLevel().getBlockEntity(sitio) instanceof BrewingStandBlockEntity s) {
                    for (int k = 0; k < 3; k++) s.setItem(k, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.AWKWARD));
                    s.setItem(3, new ItemStack(Items.PINK_PETALS));
                    s.setItem(4, new ItemStack(Items.BLAZE_POWDER, 8));
                    sp.openMenu(s);
                }
            });
        });
        paso("326_soporte_receta", 10, () -> {});
        sin("soporte_destilar", 420, () -> {});
        paso("327_soporte_cupido", 10, () -> enServidor(sp -> {
            BlockPos sitio = origen.offset(0, 0, -6);
            boolean bien = sp.serverLevel().getBlockEntity(sitio) instanceof BrewingStandBlockEntity s
                    && PotionUtils.getPotion(s.getItem(0)) == Pociones.CUPIDO.normal();
            comprobar("el soporte no da cupido con pétalos rosas", bien);
        }));
        sin("pociones_fin", 10, () -> {
            mc.setScreen(null);
            quitarOtros();
            comprobar("algún shader de las pociones tiene errores: " + PantallaCliente.fallos(), PantallaCliente.fallos().isEmpty());
            mc.options.hideGui = false;
            mc.options.keyUp.setDown(false);
            mc.options.keyShift.setDown(false);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion quitar @s");
                sp.getInventory().clearContent();
                sp.setGameMode(GameType.CREATIVE);
                sp.serverLevel().setBlockAndUpdate(origen.offset(0, 0, -6), Blocks.AIR.defaultBlockState());
            });
        });
    }

    /** El inventario con esos efectos puestos (sus iconos y sus nombres). */
    private static void iconos(String captura, String... pociones) {
        paso(captura, 20, () -> {
            Minecraft.getInstance().gui.getChat().clearMessages(false);
            enServidor(sp -> {
                ordenar(sp, "miscelanea pocion quitar @s");
                for (String p : pociones) ordenar(sp, "miscelanea pocion dar @s " + p + " 300");
                ir(sp, 0.5D, -3.5D, 180.0F, 10.0F);
            });
            Minecraft mc = Minecraft.getInstance();
            if (!(mc.screen instanceof InventoryScreen)) mc.setScreen(new InventoryScreen(mc.player));
        });
    }

    // ---------------------------------------------------------------- píxeles

    /** Los píxeles del centro de la pantalla (donde está el fantasma de frente), del último fotograma. */
    private static int[] centro() {
        Minecraft mc = Minecraft.getInstance();
        try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w = img.getWidth(), h = img.getHeight();
            int x0 = w / 2 - w / 20, x1 = w / 2 + w / 20, y0 = h / 2 - h / 5, y1 = h / 2 + h / 7;
            int[] px = new int[(x1 - x0) * (y1 - y0)];
            int i = 0;
            for (int y = y0; y < y1; y++)
                for (int x = x0; x < x1; x++) px[i++] = img.getPixelRGBA(x, y);
            return px;
        }
    }

    /** La parte de los píxeles que cambian de verdad de una imagen a otra (de 0 a 1). */
    private static double distintos(int[] a, int[] b) {
        int n = 0;
        for (int i = 0; i < a.length; i++) {
            int x = a[i], y = b[i];
            int d = Math.abs((x & 0xFF) - (y & 0xFF)) + Math.abs((x >> 8 & 0xFF) - (y >> 8 & 0xFF)) + Math.abs((x >> 16 & 0xFF) - (y >> 16 & 0xFF));
            if (d > 40) n++;
        }
        return n / (double) a.length;
    }
}
