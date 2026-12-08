package com.miscelanea;

import com.miscelanea.network.ModNetwork;
import com.miscelanea.registry.ModEffects;
import com.miscelanea.registry.ModEnchantments;
import com.miscelanea.registry.ModEntities;
import com.miscelanea.registry.ModItems;
import com.miscelanea.registry.ModParticles;
import com.miscelanea.registry.ModPotions;
import com.miscelanea.registry.ModSounds;
import com.miscelanea.registry.ModTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(Miscelanea.MOD_ID)
public class Miscelanea {
    public static final String MOD_ID = "miscelanea";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public Miscelanea() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        // configuración del servidor (serverconfig/miscelanea-server.toml; Forge la sincroniza con los clientes)
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(net.minecraftforge.fml.config.ModConfig.Type.SERVER,
                ConfigServidor.SPEC, MOD_ID + "-server.toml");

        ModEffects.EFFECTS.register(modBus);
        ModPotions.POTIONS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        ModSounds.SOUNDS.register(modBus);
        ModEnchantments.ENCHANTMENTS.register(modBus);
        ModParticles.PARTICLES.register(modBus);
        com.miscelanea.registry.ModRecipes.SERIALIZERS.register(modBus);
        com.miscelanea.registry.ModBlocks.BLOCKS.register(modBus);
        com.miscelanea.registry.ModBlocks.BLOCK_ENTITIES.register(modBus);
        com.miscelanea.registry.ModTabs.TABS.register(modBus);
        com.miscelanea.tortura.TorturaRegistro.registrar(modBus);
        com.miscelanea.tortura.aparatos.AparatosRegistro.registrar(modBus);
        com.miscelanea.tortura.efectos.EfectosRegistro.registrar(modBus);
        com.miscelanea.pociones.PocionesRegistro.registrar(modBus);
        com.miscelanea.voz.VozRegistro.registrar(modBus);
        com.miscelanea.tortura.saw.SawRegistro.registrar(modBus);
        com.miscelanea.dream.DreamRegistro.registrar(modBus);
        com.miscelanea.glitch.GlitchRegistro.registrar(modBus);
        com.miscelanea.bromas.BromasRegistro.registrar(modBus);
        com.miscelanea.estatica.EstaticaRegistro.registrar(modBus);
        com.miscelanea.laser.LaserRegistro.registrar(modBus);
        com.miscelanea.movil.MovilRegistro.registrar(modBus);
        com.miscelanea.laboratorio.LabRegistro.registrar(modBus);
        com.miscelanea.camaras.CamarasRegistro.registrar(modBus);
        com.miscelanea.multibloque.MultiRegistro.registrar(modBus);
        com.miscelanea.rave.RaveRegistro.registrar(modBus);
        // ---- Armas de fuego: se encuentran en cofres (Global Loot Modifier)
        com.miscelanea.armasfuego.BotinArmas.registrar(modBus);
        com.miscelanea.armasfuego.comun.ArmasFuegoRegistro.registrar(modBus);
        // ---- Panel de admins (Nova 3): rangos, creativo por rango, vanish, mundo y eventos
        com.miscelanea.admin.PanelRegistro.registrar(modBus);

        modBus.addListener(this::commonSetup);
        modBus.addListener(this::creativeTabs);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ModPotions.registerBrewingRecipes();
            ModNetwork.register();
            // logros: el criterio propio miscelanea:accion
            com.miscelanea.logros.LogrosMiscelanea.registrar();
        });
    }

    /** Objetos del mod que ya se han metido en alguna pestaña propia (para avisar de los que se queden fuera). */
    private static final java.util.Set<Item> EN_PESTANAS = new java.util.HashSet<>();
    private static int pestanasHechas;
    /** Objetos internos que no van en el creativo a propósito (iconos de proyectiles, piezas que solo se dibujan). */
    private static final java.util.Set<String> SIN_PESTANA = java.util.Set.of("desatascador", "escudo_guardian", "muestra_glitch_lanzada",
            "informe_laboratorio");   // solo sale de la impresora del laboratorio (lleva la ficha dentro)

    private void creativeTabs(final BuildCreativeModeTabContentsEvent event) {
        // ---- Feria y atracciones
        if (event.getTabKey() == ModTabs.FERIA.getKey()) {
            event.accept(ModItems.NORIA);
            event.accept(ModItems.TIOVIVO);
            event.accept(ModItems.COCHE_CHOQUE);
            event.accept(ModItems.VAGONETA_BRUJA);
            event.accept(ModItems.SUSTO);
            event.accept(ModItems.PULPO);
            event.accept(ModItems.CASETA_TIRO);
            event.accept(ModItems.ESCOPETA_CORCHO);
            event.accept(ModItems.PELUCHE);
            event.accept(ModItems.PESCA_PATITOS);
            event.accept(ModItems.CANA_PATITOS);
            event.accept(ModItems.TOMBOLA);
            event.accept(ModItems.MAQUINA_GANCHO);
            event.accept(ModItems.TRAGAPERRAS);
            event.accept(ModItems.GACHAPON);
            event.accept(ModItems.CAPSULA_GACHA);
            event.accept(ModItems.MAQUINA_CANASTA);
            event.accept(ModItems.MAQUINA_BOXEO);
            event.accept(ModItems.MARTILLO_FUERZA);
            event.accept(ModItems.BALON);
            event.accept(ModItems.ALGODONERA);
            event.accept(ModItems.PALOMITERA);
            event.accept(ModItems.CHURRERIA);
            event.accept(ModItems.TABURETE);
            event.accept(ModItems.ALGODON);
            event.accept(ModItems.PALOMITAS);
            event.accept(ModItems.CHURROS);
            event.accept(ModItems.CHURROS_CHOCOLATE);
            event.accept(ModItems.CASTILLO_FUEGOS);
            event.accept(ModItems.BOLAS_PETANCA);
            event.accept(ModItems.BOLICHE);
            event.accept(ModItems.METRO);
            event.accept(ModItems.DIANA_DARDOS);
            event.accept(ModItems.DARDO);
            event.accept(ModItems.TORRE);
            event.accept(ModItems.TRAMPOLIN);
            event.accept(ModItems.POSTE_TIROLINA);
            event.accept(ModItems.CABLE_TIROLINA);
            event.accept(ModItems.PIZARRA_FERIA);
            for (int i = 0; i < com.miscelanea.feria.ChapaItem.DIBUJOS.length; i++) event.accept(com.miscelanea.feria.ChapaItem.de(i));
        }
        // ---- Sala recreativa
        if (event.getTabKey() == ModTabs.RECREATIVAS.getKey()) {
            event.accept(ModItems.RECREATIVA);
            event.accept(ModItems.RECREATIVA_DOBLE);
            event.accept(ModItems.CABINA_CARRERAS);
            event.accept(ModItems.RECREATIVA_PISTOLA);
            for (var r : ModItems.recreativasJuego()) event.accept(r);
            event.accept(ModItems.MESA_COCTEL);
            event.accept(ModItems.CARTEL_RECORDS);
            event.accept(ModItems.TABLON_RECORDS);
            // bolera de salón recreativo
            event.accept(ModItems.BOLERA);
            event.accept(ModItems.PISTA_BOLOS);
            event.accept(ModItems.BOLA_BOLOS);
            // baile: la pista y la gramola de videoclip (como en el tablón de récords, son de la sala recreativa)
            event.accept(ModItems.PISTA_BAILE);
            event.accept(ModItems.GRAMOLA);
            event.accept(ModItems.FICHA);
            event.accept(ModItems.CONSOLA);
            for (var c : ModItems.cartuchosJuego()) event.accept(c);
        }
        // ---- Juegos de mesa
        if (event.getTabKey() == ModTabs.JUEGOS_MESA.getKey()) {
            event.accept(ModItems.TABLERO);
            event.accept(ModItems.IMPERIO);
            event.accept(ModItems.PARCHIS);
            event.accept(ModItems.OCA);
            event.accept(ModItems.CUATRO);
            event.accept(ModItems.FLOTA);
            event.accept(ModItems.DOMINO);
            event.accept(ModItems.MESA_CARTAS);
            event.accept(ModItems.BILLAR);
            event.accept(ModItems.FUTBOLIN);
            event.accept(ModItems.AIRHOCKEY);
        }
        // ---- Armas y combate
        if (event.getTabKey() == ModTabs.ARMAS.getKey()) {
            event.accept(ModItems.PORRA);
            event.accept(ModItems.BATERIA);
            event.accept(ModItems.NUCLEO);
            event.accept(ModItems.LANZATINTAS);
            event.accept(ModItems.RODILLO);
            event.accept(ModItems.PISTOLA_GRAVEDAD);
            event.accept(ModItems.SUPERESCOPETA);
            event.accept(ModItems.CARTUCHOS);
            event.accept(ModItems.LANZACOHETES);
            event.accept(ModItems.COHETE);
            event.accept(ModItems.BALLESTA_REPETICION);
            // ---- Pistola
            event.accept(ModItems.REVOLVER);
            event.accept(ModItems.REVOLVER_BALA);
            event.accept(ModItems.REVOLVER_BENGALA);
            event.accept(ModItems.REVOLVER_DARDO);
            event.accept(ModItems.REVOLVER_FOGUEO);
            event.accept(ModItems.REVOLVER_IMAN);
            for (var en : java.util.List.of(ModEnchantments.REVOLVER_ABANICO, ModEnchantments.REVOLVER_CARAMBOLA,
                    ModEnchantments.REVOLVER_DESENFUNDE, ModEnchantments.REVOLVER_SENALERO))
                event.accept(net.minecraft.world.item.EnchantedBookItem.createForEnchantment(
                        new net.minecraft.world.item.enchantment.EnchantmentInstance(en.get(), en.get().getMaxLevel())));
            // ---- Escopeta de presión
            event.accept(ModItems.ESCOPETA_PRESION);
            for (var t : com.miscelanea.armasfuego.escopeta.TipoCartucho.values()) event.accept(t.item());
            // ---- Rifle
            event.accept(ModItems.RIFLE);
            event.accept(ModItems.BALA_RIFLE);
            event.accept(ModItems.BALA_TRAZADORA);
            event.accept(ModItems.BALA_CUERDA);
            event.accept(ModItems.CASQUILLO_RIFLE);
            event.accept(ModItems.REVOLVER_TIEMPO);
            for (int c = 0; c < 16; c++) event.accept(com.miscelanea.armasfuego.rifle.Pintura.bala(c));
            // ---- Armas de fuego (segunda tanda)
            event.accept(ModItems.GATLING);
            event.accept(ModItems.CINTA_GATLING);
            event.accept(ModItems.WINCHESTER);
            event.accept(ModItems.DERRINGER);
            event.accept(ModItems.BALA_DERRINGER);
            event.accept(com.miscelanea.armasfuego.oeste.EstucheViolinItem.con(new net.minecraft.world.item.ItemStack(ModItems.THOMPSON.get())));
            event.accept(ModItems.THOMPSON);
            event.accept(ModItems.ESTUCHE_VIOLIN);
            event.accept(ModItems.CARGADOR_THOMPSON);
            event.accept(ModItems.MOSQUETE);
            event.accept(ModItems.BOLA_MOSQUETE);
            event.accept(ModItems.CANON_MANO);
            for (var m : java.util.List.of(ModItems.BALA_PLATA, ModItems.BALA_DINAMITA, ModItems.CARTA_MARCADA, ModItems.BALA_ORO, ModItems.TAMBOR_TRAZADOR,
                    ModItems.TAMBOR_AGUA, ModItems.CINTA_INCENDIARIA, ModItems.CINTA_PALOMITAS, ModItems.METRALLA, ModItems.BOLA_CADENA,
                    ModItems.BOLANO_INCENDIARIO, ModItems.BOLANO_FUEGOS, ModItems.BALA_HIELO, ModItems.BALA_HUMO, ModItems.TAMBOR_TINTA,
                    ModItems.CINTA_GUISANTES, ModItems.BOLA_ARPON, ModItems.BOLANO_SALTARIN)) event.accept(m);
            for (var en : java.util.List.of(ModEnchantments.GATLING_REFRIGERACION, ModEnchantments.GATLING_CINTA_LARGA, ModEnchantments.GATLING_ENGRASADA,
                    ModEnchantments.WINCHESTER_REPETICION, ModEnchantments.WINCHESTER_DEAD_EYE, ModEnchantments.WINCHESTER_CARGA_RAPIDA,
                    ModEnchantments.DERRINGER_AS, ModEnchantments.DERRINGER_DOBLE, ModEnchantments.THOMPSON_CHICAGO, ModEnchantments.THOMPSON_COMPENSADOR,
                    ModEnchantments.MOSQUETE_BAQUETA, ModEnchantments.MOSQUETE_POLVORA_SECA, ModEnchantments.MOSQUETE_CARGA,
                    ModEnchantments.CANON_MECHA_CORTA, ModEnchantments.CANON_BIEN_FUNDIDO, ModEnchantments.GATLING_TORRETA, ModEnchantments.WINCHESTER_DEPOSITO,
                    ModEnchantments.DERRINGER_PRESTIDIGITADOR, ModEnchantments.THOMPSON_GATILLO, ModEnchantments.MOSQUETE_PEDERNAL, ModEnchantments.CANON_POLVORA_FINA))
                event.accept(net.minecraft.world.item.EnchantedBookItem.createForEnchantment(
                        new net.minecraft.world.item.enchantment.EnchantmentInstance(en.get(), en.get().getMaxLevel())));
            for (int c = 0; c < com.miscelanea.laser.Laser.COLORES.length; c++) {
                net.minecraft.world.item.ItemStack laser = new net.minecraft.world.item.ItemStack(com.miscelanea.laser.LaserRegistro.PUNTERO.get());
                if (c > 0) laser.getOrCreateTag().putInt(com.miscelanea.laser.Laser.COLOR, c);
                event.accept(laser);
            }
            // ---- Armas de cobre de Copper Slug: las cuatro nuevas con sus municiones, y las granadas
            for (var m : java.util.List.of(ModItems.CERBATANA, ModItems.DARDO_CERBATANA, ModItems.DARDO_VENENO, ModItems.DARDO_SOMNIFERO,
                    ModItems.LANZALLAMAS, ModItems.BIDON_COMBUSTIBLE, ModItems.RESONANCIA, ModItems.ARPONERA, ModItems.ARPON_COBRE,
                    ModItems.GRANADA_HUMO, ModItems.GRANADA_METRALLA, ModItems.GRANADA_MIEL)) event.accept(m);
            // ---- Ropa de vaquero (puntería) y de bandido (sigilo)
            for (var m : java.util.List.of(ModItems.SOMBRERO_VAQUERO, ModItems.CHALECO_VAQUERO, ModItems.CHAPARRERAS_VAQUERO, ModItems.BOTAS_VAQUERO,
                    ModItems.SOMBRERO_BANDIDO, ModItems.PONCHO_BANDIDO, ModItems.PANTALON_BANDIDO, ModItems.BOTAS_BANDIDO)) event.accept(m);
            // ---- Encantamientos nuevos: apuntar, silenciador, accesorios de cobre y los del Hacha de sangre
            for (var en : java.util.List.of(ModEnchantments.PULSO_FIRME, ModEnchantments.SILENCIADOR, ModEnchantments.CANON_LARGO,
                    ModEnchantments.ESCOPETA_ESTRANGULADOR, ModEnchantments.MOSQUETE_MIRA, ModEnchantments.CANON_ANIMA,
                    ModEnchantments.SANGRE_SED, ModEnchantments.SANGRE_COAGULO, ModEnchantments.SANGRE_HEMORRAGIA))
                event.accept(net.minecraft.world.item.EnchantedBookItem.createForEnchantment(
                        new net.minecraft.world.item.enchantment.EnchantmentInstance(en.get(), en.get().getMaxLevel())));
            event.accept(ModItems.BFG);
            event.accept(ModItems.MAZO_WEMMBU);
            event.accept(ModItems.LLAVE_ESPADA);
            event.accept(ModItems.HACHA_LEVIATAN);
            event.accept(ModItems.HACHA_SANGRE);
            event.accept(ModItems.MEDIGUN);
            event.accept(ModItems.MOCHILA_MEDICA);
        }
        // ---- Sala de juegos / tortura
        if (event.getTabKey() == ModTabs.RAVE.getKey()) {
            for (net.minecraft.world.item.DyeColor c : net.minecraft.world.item.DyeColor.values()) event.accept(com.miscelanea.rave.NeonItem.de(com.miscelanea.rave.RaveRegistro.TUBO_ITEM.get(), c));
            for (net.minecraft.world.item.DyeColor c : net.minecraft.world.item.DyeColor.values()) event.accept(com.miscelanea.rave.NeonItem.de(com.miscelanea.rave.RaveRegistro.PANEL_ITEM.get(), c));
            for (net.minecraft.world.item.DyeColor c : net.minecraft.world.item.DyeColor.values()) event.accept(com.miscelanea.rave.BarraLuminosaItem.de(c));
            for (net.minecraft.world.item.DyeColor c : net.minecraft.world.item.DyeColor.values()) event.accept(com.miscelanea.rave.Accesorios.objeto(com.miscelanea.rave.Accesorios.PULSERA, c));
            for (net.minecraft.world.item.DyeColor c : net.minecraft.world.item.DyeColor.values()) event.accept(com.miscelanea.rave.Accesorios.objeto(com.miscelanea.rave.Accesorios.COLLAR, c));
            event.accept(com.miscelanea.rave.RaveRegistro.BOLA_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.FOCO_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.ESTROBO_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.MESA_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.ALTAVOZ_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.HUMO_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.CHISPAS_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.CONFETI_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.TRUSS_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.TARIMA_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.SUELO_LED_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.PANTALLA_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.PANEL_LUCES_ITEM);
            event.accept(com.miscelanea.rave.RaveRegistro.MANDO_LUCES);
            event.accept(com.miscelanea.rave.RaveRegistro.CARAMELO_CORAZON);
            event.accept(com.miscelanea.rave.RaveRegistro.PIRULETA);
            event.accept(com.miscelanea.rave.RaveRegistro.POLVO_ESTRELLAS);
            event.accept(com.miscelanea.rave.RaveRegistro.CHICLE);
        }
        if (event.getTabKey() == ModTabs.TORTURA.getKey()) {
            event.accept(com.miscelanea.tortura.TorturaRegistro.TRAMPA_OSO);
            event.accept(com.miscelanea.tortura.TorturaRegistro.LLAVE_TRAMPA);
            event.accept(com.miscelanea.tortura.TorturaRegistro.CAJA_JIGSAW_ITEM);
            event.accept(com.miscelanea.tortura.TorturaRegistro.GRILLETES);
            event.accept(ModItems.JERINGUILLA);
            event.accept(ModItems.SUAVIS_SECO);
            event.accept(ModItems.JERINGUILLA_SEDANTE);
            // laboratorio de experimentos
            event.accept(com.miscelanea.laboratorio.LabRegistro.CUADERNO);
            event.accept(com.miscelanea.laboratorio.LabRegistro.PULSOMETRO);
            event.accept(com.miscelanea.laboratorio.LabRegistro.CRONOMETRO);
            event.accept(com.miscelanea.laboratorio.LabRegistro.PORTAPAPELES);
            event.accept(com.miscelanea.laboratorio.LabRegistro.TUBO_ENSAYO);
            event.accept(com.miscelanea.laboratorio.LabRegistro.MUESTRA_MIEDO);
            event.accept(com.miscelanea.laboratorio.LabRegistro.MUESTRA_MAREO);
            event.accept(com.miscelanea.laboratorio.LabRegistro.MUESTRA_FRIO);
            event.accept(com.miscelanea.laboratorio.LabRegistro.MUESTRA_CALOR);
            event.accept(com.miscelanea.laboratorio.LabRegistro.DESTILADOR_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.CENTRIFUGA_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.CAMARA_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.TANQUE_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.MICRO_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.VOZ_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.REFLEJOS_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.INTERFERENCIAS_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.CONTENCION_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.LABERINTO_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.QUESO);
            event.accept(com.miscelanea.laboratorio.LabRegistro.MESA_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.ANALIZADOR_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.INCUBADORA_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.DISPENSADOR_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.IMPRESORA_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.GAFAS);
            event.accept(com.miscelanea.laboratorio.LabRegistro.BATA);
            event.accept(com.miscelanea.laboratorio.LabRegistro.PANTALON_LAB);
            event.accept(com.miscelanea.laboratorio.LabRegistro.CRISTAL_OBS_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.CARTEL_BIO_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.TAQUILLA_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.MICROSCOPIO_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.PROBETAS_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.SUERO_RECUP);
            event.accept(com.miscelanea.laboratorio.LabRegistro.ESCANER);
            event.accept(com.miscelanea.laboratorio.LabRegistro.FRIGORIFICO_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.ALARMA_ITEM);
            event.accept(com.miscelanea.camaras.CamarasRegistro.VIGILANCIA_ITEM);
            event.accept(com.miscelanea.camaras.CamarasRegistro.TELE_ITEM);
            event.accept(com.miscelanea.camaras.CamarasRegistro.MONITOR_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.PUERTA_CUARENTENA_ITEM);
            event.accept(com.miscelanea.laboratorio.LabRegistro.ESTABILIZADOR_ITEM);
            for (int i = 0; i < com.miscelanea.laboratorio.Sueros.TIPOS; i++) event.accept(com.miscelanea.laboratorio.Sueros.crear(i, true));
            event.accept(com.miscelanea.laboratorio.Sueros.crear(0, false));
            event.accept(com.miscelanea.tortura.TorturaRegistro.CADENA);
            event.accept(com.miscelanea.tortura.TorturaRegistro.GANZUA);
            event.accept(com.miscelanea.tortura.TorturaRegistro.LAZO);
            event.accept(ModItems.VENDA);
            event.accept(com.miscelanea.tortura.aparatos.AparatosRegistro.DONCELLA_ITEM);
            event.accept(com.miscelanea.tortura.aparatos.AparatosRegistro.POTRO_ITEM);
            event.accept(com.miscelanea.tortura.aparatos.AparatosRegistro.SILLA_ITEM);
            event.accept(com.miscelanea.tortura.aparatos.AparatosRegistro.CORREAS);
            event.accept(com.miscelanea.tortura.aparatos.AparatosRegistro.HIERRO_MARCAR);
            event.accept(com.miscelanea.tortura.aparatos.AparatosRegistro.PENDULO_ITEM);
            event.accept(com.miscelanea.tortura.aparatos.AparatosRegistro.INMERSION_ITEM);
            event.accept(com.miscelanea.tortura.TorturaRegistro.JAULA_COLGANTE_ITEM);
            event.accept(com.miscelanea.tortura.TorturaRegistro.CEPO_ITEM);
            event.accept(com.miscelanea.tortura.TorturaRegistro.LLAVE_CARCELERO);
            event.accept(com.miscelanea.tortura.TorturaRegistro.TOMATE_PODRIDO);
            event.accept(com.miscelanea.tortura.TorturaRegistro.HUEVO_PODRIDO);
            event.accept(com.miscelanea.tortura.TorturaRegistro.BOLA_PRESO);
            event.accept(com.miscelanea.tortura.TorturaRegistro.SIERRA);
            event.accept(com.miscelanea.tortura.efectos.EfectosRegistro.COLLAR);
            event.accept(com.miscelanea.tortura.efectos.EfectosRegistro.DETONADOR);
            event.accept(com.miscelanea.tortura.efectos.EfectosRegistro.ALICATES);
            event.accept(com.miscelanea.tortura.efectos.EfectosRegistro.GRANADA_MIEDO);
            event.accept(com.miscelanea.tortura.efectos.EfectosRegistro.CABEZA_ESPANTAPAJAROS);
            event.accept(com.miscelanea.tortura.efectos.EfectosRegistro.DARDO_MIEDO);
            event.accept(com.miscelanea.tortura.aparatos.AparatosRegistro.INTERROGATORIO_ITEM);
            event.accept(com.miscelanea.tortura.aparatos.AparatosRegistro.MALETIN);
            event.accept(com.miscelanea.tortura.aparatos.AparatosRegistro.DIENTE);
            event.accept(com.miscelanea.tortura.aparatos.AparatosRegistro.GANCHO_ITEM);
            // juegos de Jigsaw (Saw)
            event.accept(com.miscelanea.tortura.saw.SawRegistro.CAJA_AGUA);
            event.accept(com.miscelanea.tortura.saw.SawRegistro.TANQUE_ITEM);
        }
        // ---- Pociones y efectos (cada poción con sus variantes: normal, arrojadiza, persistente y flecha)
        if (event.getTabKey() == ModTabs.POCIONES.getKey()) {
            for (var p : new net.minecraft.world.item.alchemy.Potion[]{ModPotions.CUPIDO.get(), ModPotions.LONG_CUPIDO.get(), ModPotions.STRONG_CUPIDO.get(),
                    ModPotions.ENEMIGO.get(), ModPotions.LONG_ENEMIGO.get(), ModPotions.STRONG_ENEMIGO.get(), ModPotions.SEDANTE.get(),
                    ModPotions.MIEDO.get(), ModPotions.MAREO.get()})
                for (var st : pociones(p)) event.accept(st);
            // pociones de fantasma (sin receta)
            for (var st : com.miscelanea.tortura.efectos.EfectosRegistro.pocionesFantasma()) event.accept(st);
            for (var p : new net.minecraft.world.item.alchemy.Potion[]{com.miscelanea.tortura.efectos.EfectosRegistro.POCION_FANTASMA.get(),
                    com.miscelanea.tortura.efectos.EfectosRegistro.POCION_FANTASMA_LARGA.get()})
                event.accept(net.minecraft.world.item.alchemy.PotionUtils.setPotion(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TIPPED_ARROW), p));
            for (var st : com.miscelanea.pociones.PocionesRegistro.pociones()) event.accept(st);
            for (var p : com.miscelanea.voz.VozRegistro.FRASCOS_CREATIVO) event.accept(com.miscelanea.voz.VozRegistro.frasco(p));
            event.accept(com.miscelanea.voz.VozRegistro.arrojadiza(com.miscelanea.voz.VozRegistro.POCION_TARTAMUDEO));
            event.accept(com.miscelanea.voz.VozRegistro.arrojadiza(com.miscelanea.voz.VozRegistro.POCION_TARTAMUDEO_LARGA));
            event.accept(com.miscelanea.voz.VozRegistro.arrojadiza(com.miscelanea.voz.VozRegistro.POCION_BORRACHERA));
            // caldero de mezclas, un par de frascos de ejemplo y la esencia de Dream (solo creativo)
            event.accept(com.miscelanea.dream.DreamRegistro.CALDERO_ITEM);
            for (var st : com.miscelanea.dream.Mezclas.ejemplos()) event.accept(st);
            event.accept(com.miscelanea.dream.DreamRegistro.ESENCIA);
            event.accept(com.miscelanea.dream.VenenoDreamItem.nuevo()); // en supervivencia solo se extrae (sin receta)
            // el hombre de estática (solo creativo)
            event.accept(com.miscelanea.estatica.EstaticaRegistro.POCION);
            // --- pociones (otros paquetes añaden aquí)
        }
        // ---- Varios
        if (event.getTabKey() == ModTabs.PELUCHES.getKey()) {
            // el osito de la feria y, detrás, los peluches de personas
            event.accept(ModItems.PELUCHE);
            for (String n : com.miscelanea.feria.Peluches.NOMBRES)
                event.accept(com.miscelanea.feria.Peluches.OBJETOS.get(n).get());
        }
        if (event.getTabKey() == ModTabs.VARIOS.getKey()) {
            event.accept(ModItems.ASPIRAFANTASMAS);
            event.accept(ModItems.MOCHILA);
            event.accept(com.miscelanea.movil.MovilRegistro.MOVIL);
            event.accept(ModItems.MARCO_FOTO);
            event.accept(com.miscelanea.movil.MovilRegistro.CAJERO_ITEM);
            event.accept(ModItems.OCARINA);
            event.accept(ModItems.RED);
            event.accept(ModItems.CANA);
            event.accept(ModItems.BICHOPEDIA);
            event.accept(ModItems.VITRINA);
            for (var b : ModItems.bichos()) event.accept(b);
            event.accept(ModItems.ACUARIO);
            event.accept(ModItems.TERRARIO);
            event.accept(ModItems.DETECTOR);
            event.accept(ModItems.CAPSULA_TIEMPO);
            for (var f : ModItems.FOSILES) event.accept(f);
            event.accept(ModItems.MESA);
            for (net.minecraft.world.item.DyeColor c : net.minecraft.world.item.DyeColor.values()) {
                event.accept(ModItems.mueble(ModItems.SILLA.get(), c));
                event.accept(ModItems.mueble(ModItems.SOFA.get(), c));
                event.accept(ModItems.mueble(ModItems.LAMPARA.get(), c));
            }
            event.accept(ModItems.FOGON);
            event.accept(ModItems.SEMILLAS_TOMATE);
            event.accept(ModItems.TOMATE);
            event.accept(ModItems.ARROZ);
            event.accept(ModItems.PAELLA);
            event.accept(com.miscelanea.cocina.PaellaItem.bacalao());
            event.accept(ModItems.TORTILLA);
            event.accept(ModItems.GAZPACHO);
            event.accept(com.miscelanea.dream.DreamRegistro.ANILLO);
            // el glitch (solo de creativo): frasco para recoger muestras y la muestra
            event.accept(com.miscelanea.glitch.GlitchRegistro.FRASCO);
            event.accept(com.miscelanea.glitch.GlitchRegistro.MUESTRA);
        }
        comprobarPestanas(event);
    }

    /** Poción, arrojadiza, persistente y flecha con punta de una poción. */
    private static java.util.List<net.minecraft.world.item.ItemStack> pociones(net.minecraft.world.item.alchemy.Potion p) {
        java.util.List<net.minecraft.world.item.ItemStack> l = new java.util.ArrayList<>();
        for (Item i : new Item[]{net.minecraft.world.item.Items.POTION, net.minecraft.world.item.Items.SPLASH_POTION, net.minecraft.world.item.Items.LINGERING_POTION,
                net.minecraft.world.item.Items.TIPPED_ARROW})
            l.add(net.minecraft.world.item.alchemy.PotionUtils.setPotion(new net.minecraft.world.item.ItemStack(i), p));
        return l;
    }

    /**
     * Apunta lo que ha entrado en cada pestaña propia y, cuando se han construido todas, avisa en el log de cualquier
     * objeto del mod que no esté en ninguna (salvo los internos de {@link #SIN_PESTANA}).
     */
    private static void comprobarPestanas(BuildCreativeModeTabContentsEvent event) {
        if (!event.getTabKey().location().getNamespace().equals(MOD_ID)) return;
        for (var e : event.getEntries()) EN_PESTANAS.add(e.getKey().getItem());
        if (++pestanasHechas < com.miscelanea.registry.ModTabs.TABS.getEntries().size()) return;
        pestanasHechas = 0;
        for (var e : net.minecraftforge.registries.ForgeRegistries.ITEMS.getEntries()) {
            var id = e.getKey().location();
            if (!id.getNamespace().equals(MOD_ID) || SIN_PESTANA.contains(id.getPath()) || EN_PESTANAS.contains(e.getValue())) continue;
            LOGGER.warn("[miscelanea] El objeto {} no está en ninguna pestaña del creativo", id);
        }
        EN_PESTANAS.clear();
    }
}
