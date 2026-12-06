package com.astrogreg.gregvaults;

import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.data.chemical.material.event.MaterialEvent;
import com.gregtechceu.gtceu.api.data.chemical.material.event.MaterialRegistryEvent;
import com.gregtechceu.gtceu.api.data.chemical.material.event.PostMaterialEvent;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import com.gregtechceu.gtceu.api.sound.SoundEntry;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import com.astrogreg.gregvaults.common.data.config.VaultConfig;
import com.astrogreg.gregvaults.common.data.multiblock.VaultMachineDefinition;
import com.astrogreg.gregvaults.common.data.recipe.VaultRecipes;
import com.astrogreg.gregvaults.common.registry.VaultRegistry;
import com.astrogreg.gregvaults.datagen.VaultDatagen;
import com.astrogreg.gregvaults.integration.craftingtweaks.VaultCraftingTweaksCompat;
import com.astrogreg.gregvaults.network.VaultNetwork;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(GregTechVaults.MOD_ID)
@SuppressWarnings("removal")
public class GregTechVaults {

    public static final String MOD_ID = "gregtechvaults";
    public static final Logger LOGGER = LogManager.getLogger();
    public static final GTRegistrate REGISTRATE = GTRegistrate.create(GregTechVaults.MOD_ID);

    public GregTechVaults() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        modEventBus.addListener(this::commonSetup);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.astrogreg.gregvaults.client.GregTechVaultsClient.init(modEventBus));

        modEventBus.addGenericListener(GTRecipeType.class, this::registerRecipeTypes);
        modEventBus.addGenericListener(MachineDefinition.class, this::registerMachines);
        modEventBus.addGenericListener(SoundEntry.class, this::registerSounds);

        modEventBus.addListener(this::addMaterialRegistries);
        modEventBus.addListener(this::addMaterials);
        modEventBus.addListener(this::modifyMaterials);

        VaultRegistry.init();
        VaultRecipes.init();

        REGISTRATE.registerRegistrate();

        VaultConfig.init();
        VaultDatagen.init();
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(VaultNetwork::init);
        event.enqueueWork(VaultRegistry::registerLinkables);
        if (ModList.get().isLoaded("craftingtweaks")) {
            event.enqueueWork(VaultCraftingTweaksCompat::init);
        }
    }

    private void addMaterialRegistries(MaterialRegistryEvent event) {
        GTCEuAPI.materialManager.createRegistry(GregTechVaults.MOD_ID);
    }

    private void addMaterials(MaterialEvent event) {}

    private void modifyMaterials(PostMaterialEvent event) {}

    private void registerRecipeTypes(GTCEuAPI.RegisterEvent<ResourceLocation, GTRecipeType> event) {}

    private void registerMachines(GTCEuAPI.RegisterEvent<ResourceLocation, MachineDefinition> event) {
        VaultRegistry.initMachines();
        VaultMachineDefinition.init();
    }

    public void registerSounds(GTCEuAPI.RegisterEvent<ResourceLocation, SoundEntry> event) {}
}
