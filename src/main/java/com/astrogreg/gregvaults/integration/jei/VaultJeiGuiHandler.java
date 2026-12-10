package com.astrogreg.gregvaults.integration.jei;

import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.item.ItemStack;

import com.astrogreg.gregvaults.common.data.screen.AbstractVaultScreen;
import com.astrogreg.gregvaults.common.data.screen.VaultCatalogEntry;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IIngredientManager;

import java.util.Optional;

@SuppressWarnings("all")
public class VaultJeiGuiHandler implements IGuiContainerHandler<AbstractVaultScreen<?>> {

    private final IIngredientManager ingredientManager;

    public VaultJeiGuiHandler(IIngredientManager ingredientManager) {
        this.ingredientManager = ingredientManager;
    }

    @Override
    public Optional<IClickableIngredient<?>> getClickableIngredientUnderMouse(AbstractVaultScreen<?> screen,
                                                                              double mouseX, double mouseY) {
        if (screen.isSearchFocused()) return Optional.empty();

        VaultCatalogEntry entry = screen.getCatalogEntryAt(mouseX, mouseY);
        if (entry == null) return Optional.empty();
        ItemStack stack = entry.stack();
        if (stack.isEmpty()) return Optional.empty();

        Rect2i area = screen.getCatalogCellArea(mouseX, mouseY);
        if (area == null) return Optional.empty();

        return ingredientManager.createClickableIngredient(VanillaTypes.ITEM_STACK, stack, area, true)
                .map(ingredient -> (IClickableIngredient<?>) ingredient);
    }
}
