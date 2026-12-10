package com.astrogreg.gregvaults.integration.emi;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import com.astrogreg.gregvaults.client.ClientVaultInventory;
import com.astrogreg.gregvaults.common.data.screen.AbstractVaultMenu;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import dev.emi.emi.api.stack.EmiStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@SuppressWarnings("all")
public class VaultRecipeHandler<T extends AbstractContainerMenu>
                               implements StandardRecipeHandler<T> {

    // EMI asks for the inventory a lot so the EmiStack
    // list is only rebuilt when the vault data changed
    private AbstractVaultMenu cachedMenu;
    private int cachedVersion = -1;
    private List<EmiStack> cachedVaultStacks = List.of();

    @Override
    public List<Slot> getInputSources(T menu) {
        if (!(menu instanceof AbstractVaultMenu m)) return List.of();
        return menu.slots.subList(m.playerSlotsStart, m.craftingSlotsStart);
    }

    @Override
    public List<Slot> getCraftingSlots(T menu) {
        if (!(menu instanceof AbstractVaultMenu m)) return List.of();
        return menu.slots.subList(m.craftingSlotsStart, m.craftingOutputStart);
    }

    @Override
    public EmiPlayerInventory getInventory(AbstractContainerScreen<T> screen) {
        T menu = screen.getMenu();
        List<EmiStack> stacks = new ArrayList<>();
        if (menu instanceof AbstractVaultMenu m) {
            ClientVaultInventory.ensureSubscribed(m);

            if (ClientVaultInventory.isSynced(m)) {
                stacks.addAll(vaultStacks(m));
            } else {
                for (var entry : m.getCatalogPage()) {
                    stacks.add(EmiStack.of(entry.stack(), entry.count()));
                }
            }

            for (int i = m.playerSlotsStart; i < m.craftingOutputStart; i++) {
                Slot slot = menu.slots.get(i);
                if (slot.hasItem()) stacks.add(EmiStack.of(slot.getItem()));
            }
        }
        return new EmiPlayerInventory(stacks);
    }

    private List<EmiStack> vaultStacks(AbstractVaultMenu menu) {
        int version = ClientVaultInventory.version();
        if (cachedMenu != menu || cachedVersion != version) {
            List<EmiStack> list = new ArrayList<>(ClientVaultInventory.counts().size());
            ClientVaultInventory.counts().forEach((key, count) -> list.add(EmiStack.of(key.createStack(), count)));
            cachedVaultStacks = list;
            cachedMenu = menu;
            cachedVersion = version;
        }
        return cachedVaultStacks;
    }

    @Override
    public boolean supportsRecipe(EmiRecipe recipe) {
        return recipe.getCategory().equals(VanillaEmiRecipeCategories.CRAFTING) && recipe.getInputs().size() <= 9;
    }

    @Override
    public boolean craft(EmiRecipe recipe, EmiCraftContext<T> context) {
        ItemStack[] template = new ItemStack[9];
        Arrays.fill(template, ItemStack.EMPTY);
        var inputs = recipe.getInputs();
        for (int i = 0; i < Math.min(inputs.size(), 9); i++) {
            var stacks = inputs.get(i).getEmiStacks();
            if (!stacks.isEmpty()) {
                ItemStack s = stacks.get(0).getItemStack();
                template[i] = s != null ? s.copy() : ItemStack.EMPTY;
            }
        }
        com.astrogreg.gregvaults.network.VaultNetwork.CHANNEL.sendToServer(
                new com.astrogreg.gregvaults.network.CPacketFillCraftingGrid(recipe.getId(), template));
        return true;
    }
}
