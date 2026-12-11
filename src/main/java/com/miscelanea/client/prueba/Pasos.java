package com.miscelanea.client.prueba;

import com.miscelanea.feria.PeluchePersonaBlock;
import com.miscelanea.feria.PelucheVueloEntity;
import com.miscelanea.feria.Peluches;
import com.miscelanea.registry.ModEntities;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import static com.miscelanea.client.prueba.PruebaCI.enServidor;
import static com.miscelanea.client.prueba.PruebaCI.paso;
import static com.miscelanea.client.prueba.PruebaCI.sin;

/**
 * Los pasos de la prueba en el juego de las ramas {@code nova-*}, por sistemas. Cada sistema nuevo añade aquí un
 * método suyo, llamado desde {@link #definir()}, que prepara lo que haga falta por el servidor integrado
 * ({@link PruebaCI#enServidor}), abre sus pantallas y saca capturas. Los nombres de las capturas empiezan por un
 * número para que salgan ordenadas; cada sistema usa su rango:
 * <ul>
 *   <li>00–09: escenario; 10–19: peluches;</li>
 *   <li>100–199: móvil (100–139 la base y sus apps; 140–179 la cámara, las fotos, los vídeos, Minegram, el mapa y lo
 *       conservado de Miscelánea; 180–199 las llamadas); 200–299: panel de admins; 300–399: pociones; 400–419: junta 1;
 *       500–539: moderación; 540–569: reportes; 570–579: junta 2 (llamadas y moderación).</li>
 * </ul>
 */
final class Pasos {

    private Pasos() {}

    /** Dónde se monta el escenario: una plataforma en el aire, lejos del terreno. */
    static final int ALTURA = 200;

    static void definir() {
        escenario();
        peluches();
        PasosMovil.definir();
        PasosPanel.definir();
        PasosPociones.definir();
        PasosJunta.definir();
        PasosFotos.definir();
        PasosLlamadas.definir();
        PasosModeracion.definir();
        PasosModeracion.videos();
        PasosReportes.definir();
        PasosJunta2.definir();
    }

    /** El origen del escenario: el bloque donde está de pie el jugador. */
    static BlockPos origen(ServerPlayer sp) {
        return new BlockPos(sp.getBlockX(), ALTURA, sp.getBlockZ());
    }

    /** Coloca al jugador en el origen, mirando al norte y con esa inclinación hacia abajo. */
    static void mirar(ServerPlayer sp, float inclinacion) {
        BlockPos o = origen(sp);
        sp.teleportTo(sp.serverLevel(), o.getX() + 0.5D, ALTURA, o.getZ() + 0.5D, 180.0F, inclinacion);
    }

    /** Una plataforma lisa de 25×25 a {@link #ALTURA}, de día, sin lluvia y en creativo. */
    private static void escenario() {
        sin("escenario", 20, () -> {
            Minecraft.getInstance().gui.getChat().clearMessages(false);
            enServidor(sp -> {
                ServerLevel l = sp.serverLevel();
                sp.setGameMode(GameType.CREATIVE);
                l.setDayTime(6000L);
                l.setWeatherParameters(100000, 0, false, false);
                BlockPos o = origen(sp);
                for (int x = -12; x <= 12; x++)
                    for (int z = -12; z <= 12; z++) {
                        l.setBlockAndUpdate(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
                        for (int y = 0; y < 6; y++) l.setBlockAndUpdate(o.offset(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                mirar(sp, 20.0F);
            });
        });
        paso("00_escenario", 20, () -> {});
    }

    private static void peluches() {
        // delante, los siete mirando al jugador; detrás, el de Nova girado de siete maneras (una por modelo de giro)
        paso("10_peluches", 30, () -> enServidor(sp -> {
            ServerLevel l = sp.serverLevel();
            BlockPos o = origen(sp);
            for (int i = 0; i < Peluches.NOMBRES.length; i++) {
                l.setBlockAndUpdate(o.offset(i - 3, 0, -3), Peluches.BLOQUES.get(Peluches.NOMBRES[i]).get().defaultBlockState()
                        .setValue(PeluchePersonaBlock.ROTACION, 8));
                l.setBlockAndUpdate(o.offset(i - 3, 0, -5), Blocks.QUARTZ_BLOCK.defaultBlockState());
                l.setBlockAndUpdate(o.offset(i - 3, 1, -5), Peluches.BLOQUES.get("nova").get().defaultBlockState()
                        .setValue(PeluchePersonaBlock.ROTACION, 8 + i));
            }
            mirar(sp, 22.0F);
        }));

        paso("11_peluche_gorro", 30, () -> {
            enServidor(sp -> sp.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Peluches.OBJETOS.get("kyo").get())));
            Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });

        paso("12_peluche_lanzado", 10, () -> {
            Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
            enServidor(sp -> {
                sp.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                BlockPos o = origen(sp);
                // quieto en el aire, para que dé tiempo a verlo
                PelucheVueloEntity e = new PelucheVueloEntity(ModEntities.PELUCHE_VUELO.get(), sp.serverLevel());
                e.setItem(new ItemStack(Peluches.OBJETOS.get("yayi").get()));
                e.setPos(o.getX() + 0.5D, ALTURA + 1.2D, o.getZ() - 1.5D);
                e.setNoGravity(true);
                sp.serverLevel().addFreshEntity(e);
                mirar(sp, 5.0F);
            });
        });
        // se quitan los peluches del escenario para el siguiente sistema
        sin("peluches_fuera", 5, () -> enServidor(sp -> {
            BlockPos o = origen(sp);
            for (int x = -3; x <= 3; x++)
                for (int z = -5; z <= -3; z++)
                    for (int y = 0; y <= 1; y++) sp.serverLevel().setBlockAndUpdate(o.offset(x, y, z), Blocks.AIR.defaultBlockState());
            sp.serverLevel().getEntitiesOfClass(PelucheVueloEntity.class, sp.getBoundingBox().inflate(8.0D)).forEach(PelucheVueloEntity::discard);
        }));
    }
}
