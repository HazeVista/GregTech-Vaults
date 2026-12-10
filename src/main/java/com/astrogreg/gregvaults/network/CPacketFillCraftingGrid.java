package com.astrogreg.gregvaults.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraftforge.network.NetworkEvent;

import com.astrogreg.gregvaults.common.data.screen.AbstractVaultMenu;
import com.astrogreg.gregvaults.common.data.storage.VaultStorage;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;

public class CPacketFillCraftingGrid {

    private final ResourceLocation recipeId;
    private final ItemStack[] template;

    public CPacketFillCraftingGrid(ResourceLocation recipeId, ItemStack[] template) {
        this.recipeId = recipeId;
        this.template = template;
    }

    public static void encode(CPacketFillCraftingGrid packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.recipeId != null);
        if (packet.recipeId != null) buf.writeResourceLocation(packet.recipeId);
        for (int i = 0; i < 9; i++) buf.writeItem(packet.template[i]);
    }

    public static CPacketFillCraftingGrid decode(FriendlyByteBuf buf) {
        ResourceLocation id = buf.readBoolean() ? buf.readResourceLocation() : null;
        ItemStack[] template = new ItemStack[9];
        for (int i = 0; i < 9; i++) template[i] = buf.readItem();
        return new CPacketFillCraftingGrid(id, template);
    }

    public static void handle(CPacketFillCraftingGrid packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null || player.isSpectator()) return;
            if (!(player.containerMenu instanceof AbstractVaultMenu menu) || !menu.stillValid(player)) return;
            if (!(menu.vaultHandler instanceof VaultStorage storage)) return;

            Ingredient[] grid = resolveGrid(packet, player);
            fillCraftingGrid(menu, storage, grid, alignTemplate(grid, packet.template), player);
        });
        ctx.get().setPacketHandled(true);
    }

    private static Ingredient[] resolveGrid(CPacketFillCraftingGrid packet, ServerPlayer player) {
        Ingredient[] grid = new Ingredient[9];
        for (int i = 0; i < 9; i++) grid[i] = Ingredient.EMPTY;

        if (packet.recipeId != null) {
            var recipeOpt = player.level().getRecipeManager().byKey(packet.recipeId);
            if (recipeOpt.isPresent()) {
                Recipe<?> recipe = recipeOpt.get();
                var ingredients = recipe.getIngredients();

                if (recipe instanceof ShapedRecipe shaped) {
                    int w = shaped.getWidth();
                    for (int row = 0; row < shaped.getHeight(); row++) {
                        for (int col = 0; col < w; col++) {
                            int src = row * w + col;
                            int dst = row * 3 + col;
                            if (src < ingredients.size()) grid[dst] = ingredients.get(src);
                        }
                    }
                } else {
                    for (int i = 0; i < Math.min(ingredients.size(), 9); i++) {
                        grid[i] = ingredients.get(i);
                    }
                }
                return grid;
            }
        }

        for (int i = 0; i < 9; i++) {
            if (!packet.template[i].isEmpty()) {
                grid[i] = Ingredient.of(packet.template[i]);
            }
        }
        return grid;
    }

    private static ItemStack[] alignTemplate(Ingredient[] grid, ItemStack[] template) {
        ItemStack[] aligned = new ItemStack[9];
        boolean[] used = new boolean[9];
        for (int slot = 0; slot < 9; slot++) {
            aligned[slot] = ItemStack.EMPTY;
            Ingredient ingredient = grid[slot];
            if (ingredient == null || ingredient.isEmpty()) continue;

            int selected = !used[slot] && !template[slot].isEmpty() && ingredient.test(template[slot]) ? slot : -1;
            for (int candidate = 0; selected < 0 && candidate < 9; candidate++) {
                if (!used[candidate] && !template[candidate].isEmpty() && ingredient.test(template[candidate])) {
                    selected = candidate;
                }
            }
            if (selected >= 0) {
                aligned[slot] = template[selected];
                used[selected] = true;
            }
        }
        return aligned;
    }

    private static void fillCraftingGrid(AbstractVaultMenu menu, VaultStorage storage,
                                         Ingredient[] grid, ItemStack[] template, ServerPlayer player) {
        if (menu.machine != null)
            menu.machine.beginBatch();
        menu.beginCraftingGridBulkUpdate();
        try {
            for (int g = 0; g < menu.craftingGrid.getContainerSize(); g++) {
                ItemStack existing = menu.craftingGrid.getItem(g);
                if (existing.isEmpty()) continue;
                ItemStack remaining = storage.insert(existing.copy(), false);
                if (!remaining.isEmpty()) {
                    if (!player.getInventory().add(remaining)) {
                        player.drop(remaining, false);
                    }
                }
                menu.craftingGrid.setItem(g, ItemStack.EMPTY);
            }

            for (int g = 0; g < 9; g++) {
                Ingredient ing = grid[g];
                if (ing == null || ing.isEmpty()) continue;
                ItemStack preferred = template[g];

                ItemStack pulled = extractMatching(storage, ing, preferred);
                if (pulled.isEmpty() && !preferred.isEmpty()) pulled = extractMatching(storage, ing, ItemStack.EMPTY);
                if (pulled.isEmpty()) pulled = tryExtractPlayerInv(menu, player, ing, preferred);
                if (!pulled.isEmpty()) {
                    menu.craftingGrid.setItem(g, pulled);
                }
            }
        } finally {
            menu.endCraftingGridBulkUpdate();
            if (menu.machine != null) menu.machine.endBatch();
        }
    }

    /**
     * Finds a stored item for the ingredient through the storage's per-item index, using the server's
     * own keys only. No key is ever built from an ingredient or client stack, so NBT differences such as
     * an injected Damage:0 can't cause a miss, and nothing scans the whole vault unless the ingredient
     * lists no items at all.
     */
    private static ItemStack extractMatching(VaultStorage storage, Ingredient ing, ItemStack preferred) {
        Set<Item> items = new LinkedHashSet<>();
        if (!preferred.isEmpty()) {
            items.add(preferred.getItem());
        } else {
            for (ItemStack candidate : ing.getItems()) {
                if (!candidate.isEmpty()) items.add(candidate.getItem());
            }
        }

        for (Item item : items) {
            for (VaultStorage.StackKey key : storage.getVariants(item)) {
                ItemStack extracted = extractIfMatches(storage, ing, key);
                if (!extracted.isEmpty()) return extracted;
            }
        }
        if (!items.isEmpty()) return ItemStack.EMPTY;

        // An ingredient that lists no items can only be matched by testing everything.
        for (VaultStorage.Entry entry : storage.getEntries()) {
            ItemStack extracted = extractIfMatches(storage, ing, entry.key());
            if (!extracted.isEmpty()) return extracted;
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack extractIfMatches(VaultStorage storage, Ingredient ing, VaultStorage.StackKey key) {
        ItemStack view = storage.peekStack(key);
        if (view.isEmpty() || !ing.test(view)) return ItemStack.EMPTY;
        return storage.extract(key, 1, false);
    }

    private static ItemStack tryExtractPlayerInv(AbstractVaultMenu menu, ServerPlayer player, Ingredient ing,
                                                 ItemStack preferred) {
        for (int i = menu.playerSlotsStart; i < menu.craftingSlotsStart; i++) {
            var slot = menu.slots.get(i);
            ItemStack stack = slot.getItem();
            if (!slot.mayPickup(player) || !ing.test(stack)) continue;
            if (!preferred.isEmpty() && !ItemStack.isSameItem(stack, preferred)) continue;
            return slot.safeTake(1, 1, player);
        }
        return ItemStack.EMPTY;
    }
}
