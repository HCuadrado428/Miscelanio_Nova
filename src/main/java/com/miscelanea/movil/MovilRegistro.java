package com.miscelanea.movil;

import com.miscelanea.Miscelanea;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registro del móvil: el objeto, el cajero, la luz de la linterna, la receta de tinte y sus sonidos (generados por
 * código, sin copyright). Las apps se registran en {@link Movil#registrar()}.
 * Basta con {@link #registrar(IEventBus)} desde el constructor del mod.
 */
public final class MovilRegistro {
    private MovilRegistro() {}

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Miscelanea.MOD_ID);
    public static final DeferredRegister<SoundEvent> SONIDOS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Miscelanea.MOD_ID);
    public static final DeferredRegister<RecipeSerializer<?>> RECETAS = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, Miscelanea.MOD_ID);

    public static final DeferredRegister<net.minecraft.world.level.block.Block> BLOQUES = DeferredRegister.create(ForgeRegistries.BLOCKS, Miscelanea.MOD_ID);
    /** Cajero automático del Banco. */
    public static final RegistryObject<com.miscelanea.banco.CajeroBlock> CAJERO = BLOQUES.register("cajero",
            () -> new com.miscelanea.banco.CajeroBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.METAL)
                    .strength(3.5F, 1200F).sound(net.minecraft.world.level.block.SoundType.METAL).noOcclusion().requiresCorrectToolForDrops().lightLevel(st -> 6)));
    public static final RegistryObject<Item> CAJERO_ITEM = ITEMS.register("cajero",
            () -> new net.minecraft.world.item.BlockItem(CAJERO.get(), new Item.Properties().rarity(Rarity.UNCOMMON)));
    /** La luz invisible de la linterna del móvil (y del flash de la cámara). No tiene objeto. */
    public static final RegistryObject<com.miscelanea.movil.linterna.LuzBlock> LUZ = BLOQUES.register("luz_linterna",
            () -> new com.miscelanea.movil.linterna.LuzBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().replaceable()
                    .noCollission().noOcclusion().noLootTable().instabreak().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
                    .lightLevel(s -> s.getValue(com.miscelanea.movil.linterna.LuzBlock.FUERZA))));
    public static final RegistryObject<Item> MOVIL = ITEMS.register("movil", () -> new MovilItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    /** El palo selfie: hace falta llevarlo encima para el selfie con palo de la cámara (receta: pepita de hierro, dos palos y un hilo). */
    public static final RegistryObject<Item> PALO_SELFIE = ITEMS.register("palo_selfie", com.miscelanea.movil.fotos.PaloSelfie::nuevo);
    public static final RegistryObject<RecipeSerializer<MovilTinteReceta>> TINTE =
            RECETAS.register("movil_tinte", () -> new SimpleCraftingRecipeSerializer<>(MovilTinteReceta::new));

    /** Tonos de llamada (Ajustes → Tono). */
    public static final int TONOS = 6;
    @SuppressWarnings("unchecked")
    public static final RegistryObject<SoundEvent>[] TONO = new RegistryObject[]{sonido("movil_tono_0"), sonido("movil_tono_1"), sonido("movil_tono_2"),
            sonido("movil_tono_3"), sonido("movil_tono_4"), sonido("movil_tono_5")};
    public static final RegistryObject<SoundEvent> VIBRAR = sonido("movil_vibrar");
    public static final RegistryObject<SoundEvent> MENSAJE = sonido("movil_mensaje");
    public static final RegistryObject<SoundEvent> OBTURADOR = sonido("movil_obturador");
    public static final RegistryObject<SoundEvent> CLIC = sonido("movil_clic");
    public static final RegistryObject<SoundEvent> ESPERA = sonido("movil_espera");
    public static final RegistryObject<SoundEvent> COLGAR = sonido("movil_colgar");
    public static final RegistryObject<SoundEvent> ALARMA = sonido("movil_alarma");
    /** Notas de voz: sonido "en streaming" cuyo audio lo da el propio SoundInstance (el archivo de sounds.json no se usa). */
    public static final RegistryObject<SoundEvent> NOTA_VOZ = sonido("movil_nota_voz");

    private static RegistryObject<SoundEvent> sonido(String n) {
        return SONIDOS.register(n, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(Miscelanea.MOD_ID, n)));
    }

    public static void registrar(IEventBus bus) {
        BLOQUES.register(bus);
        ITEMS.register(bus);
        SONIDOS.register(bus);
        RECETAS.register(bus);
        // el canal del móvil de antes, para lo que aún no se ha rehecho (las llamadas)
        com.miscelanea.movil.viejo.MovilRed.registrar();
        com.miscelanea.movil.viejo.MovilServidor.enganchar();
        Movil.registrar();
    }

    public static boolean esMovil(ItemStack s) {
        return !s.isEmpty() && s.getItem() instanceof MovilItem;
    }
}
