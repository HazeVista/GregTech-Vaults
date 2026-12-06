package com.astrogreg.gregvaults.integration.craftingtweaks;

import net.blay09.mods.craftingtweaks.api.CraftingGridBuilder;
import net.blay09.mods.craftingtweaks.api.CraftingGridProvider;
import net.blay09.mods.craftingtweaks.api.CraftingTweaksAPI;
import net.minecraft.world.inventory.AbstractContainerMenu;

import com.astrogreg.gregvaults.GregTechVaults;
import com.astrogreg.gregvaults.common.data.screen.AbstractVaultMenu;

public final class VaultCraftingTweaksCompat {

    private VaultCraftingTweaksCompat() {}

    public static void init() {
        CraftingTweaksAPI.registerCraftingGridProvider(new CraftingGridProvider() {

            @Override
            public String getModId() {
                return GregTechVaults.MOD_ID;
            }

            @Override
            public boolean handles(AbstractContainerMenu menu) {
                return menu instanceof AbstractVaultMenu;
            }

            @Override
            public void buildCraftingGrids(CraftingGridBuilder builder, AbstractContainerMenu menu) {
                builder.addGrid(((AbstractVaultMenu) menu).craftingSlotsStart, 9);
            }
        });
    }
}
