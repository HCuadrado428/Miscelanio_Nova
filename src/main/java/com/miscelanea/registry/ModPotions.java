package com.miscelanea.registry;

import com.miscelanea.Miscelanea;
import com.miscelanea.brewing.PotionMixRecipe;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModPotions {
    public static final DeferredRegister<Potion> POTIONS =
            DeferredRegister.create(ForgeRegistries.POTIONS, Miscelanea.MOD_ID);

    // --- Miedo (se destila en el laboratorio a partir de las muestras). El mareo es ahora el de com.miscelanea.pociones
    public static final RegistryObject<Potion> MIEDO = POTIONS.register("miedo",
            () -> new Potion("miedo", new MobEffectInstance(com.miscelanea.tortura.efectos.EfectosRegistro.MIEDO.get(), 1800)));

    // --- Sedante (instantánea: al beberla te pincha como la jeringuilla)
    public static final RegistryObject<Potion> SEDANTE = POTIONS.register("sedante",
            () -> new Potion("sedante", new MobEffectInstance(ModEffects.SEDANTE.get(), 1)));

    /**
     * Las recetas de las pociones de Miscelánea que no vienen de Nova 3 (las de Nova 3, con cupido, enemigo, gigante,
     * enano, ecolocalización, niebla y las nuevas, están en {@code com.miscelanea.pociones.Pociones}).
     * Redstone alarga. Pólvora y aliento de dragón funcionan como en vanilla.
     */
    public static void registerBrewingRecipes() {
        // las de la voz: pluma (helio, ligera como el aire), bola de nieve (ventilador), trigo (borrachera: cerveza)
        // y granos de cacao (tartamudeo: demasiado café)
        larga(Potions.AWKWARD, Items.FEATHER, com.miscelanea.voz.VozRegistro.POCION_HELIO.get(), com.miscelanea.voz.VozRegistro.POCION_HELIO_LARGA.get());
        larga(Potions.AWKWARD, Items.SNOWBALL, com.miscelanea.voz.VozRegistro.POCION_VENTILADOR.get(), com.miscelanea.voz.VozRegistro.POCION_VENTILADOR_LARGA.get());
        larga(Potions.AWKWARD, Items.WHEAT, com.miscelanea.voz.VozRegistro.POCION_BORRACHERA.get(), com.miscelanea.voz.VozRegistro.POCION_BORRACHERA_LARGA.get());
        larga(Potions.AWKWARD, Items.COCOA_BEANS, com.miscelanea.voz.VozRegistro.POCION_TARTAMUDEO.get(), com.miscelanea.voz.VozRegistro.POCION_TARTAMUDEO_LARGA.get());
        // sedante: destilado térmico de suavis (suavis seco, de The Midnight, cocinado)
        add(Potions.AWKWARD, ModItems.SUAVIS_SECO.get(), SEDANTE.get());
    }

    /** Base + ingrediente = poción, y esa poción + redstone = la larga. */
    private static void larga(Potion base, net.minecraft.world.item.Item ingrediente, Potion corta, Potion larga) {
        add(base, ingrediente, corta);
        add(corta, Items.REDSTONE, larga);
    }

    private static void add(Potion from, net.minecraft.world.item.Item ingredient, Potion to) {
        BrewingRecipeRegistry.addRecipe(new PotionMixRecipe(from, ingredient, to));
    }

    private ModPotions() {}
}
