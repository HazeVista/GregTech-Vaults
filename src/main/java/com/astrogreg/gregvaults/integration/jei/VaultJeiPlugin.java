package com.astrogreg.gregvaults.integration.jei;

import net.minecraft.resources.ResourceLocation;

import com.astrogreg.gregvaults.GregTechVaults;
import com.astrogreg.gregvaults.common.data.screen.VaultContainerMenu;
import com.astrogreg.gregvaults.common.data.screen.VaultScreen;
import com.astrogreg.gregvaults.common.data.screen.VaultTerminalMenu;
import com.astrogreg.gregvaults.common.data.screen.VaultTerminalScreen;
import com.astrogreg.gregvaults.common.registry.VaultRegistry;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;

@JeiPlugin
public class VaultJeiPlugin implements IModPlugin {

    @Override
    public ResourceLocation getPluginUid() {
        return new ResourceLocation(GregTechVaults.MOD_ID, "jei_plugin");
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addUniversalRecipeTransferHandler(
                new VaultJeiTransferHandler<>(VaultContainerMenu.class, VaultRegistry.VAULT_MENU.get()));
        registration.addUniversalRecipeTransferHandler(
                new VaultJeiTransferHandler<>(VaultTerminalMenu.class, VaultRegistry.VAULT_TERMINAL_MENU.get()));
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        VaultJeiGuiHandler handler = new VaultJeiGuiHandler(registration.getJeiHelpers().getIngredientManager());
        registration.addGenericGuiContainerHandler(VaultScreen.class, handler);
        registration.addGenericGuiContainerHandler(VaultTerminalScreen.class, handler);
    }
}
