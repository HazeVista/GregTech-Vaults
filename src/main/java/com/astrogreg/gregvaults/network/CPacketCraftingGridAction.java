package com.astrogreg.gregvaults.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import com.astrogreg.gregvaults.common.data.screen.AbstractVaultMenu;
import com.astrogreg.gregvaults.common.data.storage.VaultStorage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

public class CPacketCraftingGridAction {

    public enum Action {

        ROTATE,
        BALANCE,
        CLEAR;

        public static final Action[] VALUES = values();
    }

    private static final int GRID_SIZE = 9;

    private final Action action;
    private final boolean shift;

    public CPacketCraftingGridAction(Action action, boolean shift) {
        this.action = action;
        this.shift = shift;
    }

    // network
    public static void encode(CPacketCraftingGridAction packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.action.ordinal());
        buf.writeBoolean(packet.shift);
    }

    public static CPacketCraftingGridAction decode(FriendlyByteBuf buf) {
        int index = buf.readUnsignedByte();
        boolean shift = buf.readBoolean();
        return new CPacketCraftingGridAction(index < Action.VALUES.length ? Action.VALUES[index] : null, shift);
    }

    public static void handle(CPacketCraftingGridAction packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null || player.isSpectator() || packet.action == null) return;
            if (!(player.containerMenu instanceof AbstractVaultMenu menu) || !menu.stillValid(player)) return;
            if (!(menu.vaultHandler instanceof VaultStorage storage)) return;

            apply(menu, storage, packet.action, packet.shift, player);
        });
        ctx.get().setPacketHandled(true);
    }

    // actions
    private static void apply(AbstractVaultMenu menu, VaultStorage storage, Action action, boolean shift,
                              ServerPlayer player) {
        CraftingContainer grid = menu.craftingGrid;
        boolean empty = true;
        for (int slot = 0; slot < GRID_SIZE; slot++) {
            if (!grid.getItem(slot).isEmpty()) {
                empty = false;
                break;
            }
        }
        if (empty) return;

        boolean touchesVault = action == Action.CLEAR && !shift;
        if (touchesVault && menu.machine != null) menu.machine.beginBatch();
        menu.beginCraftingGridBulkUpdate();
        try {
            switch (action) {
                case ROTATE -> rotate(grid, shift);
                case BALANCE -> redistribute(grid, shift);
                case CLEAR -> clear(grid, storage, shift, player);
            }
        } finally {
            menu.endCraftingGridBulkUpdate();
            if (touchesVault && menu.machine != null) menu.machine.endBatch();
        }
    }

    private static void rotate(CraftingContainer grid, boolean counterClockwise) {
        ItemStack[] old = new ItemStack[GRID_SIZE];
        for (int slot = 0; slot < GRID_SIZE; slot++) old[slot] = grid.getItem(slot);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int target = counterClockwise ? (2 - col) * 3 + row : col * 3 + (2 - row);
                grid.setItem(target, old[row * 3 + col]);
            }
        }
    }

    private static void redistribute(CraftingContainer grid, boolean spread) {
        List<List<Integer>> groupSlots = new ArrayList<>();
        List<ItemStack> templates = new ArrayList<>();
        List<Integer> totals = new ArrayList<>();
        List<Integer> emptySlots = new ArrayList<>();

        for (int slot = 0; slot < GRID_SIZE; slot++) {
            ItemStack stack = grid.getItem(slot);
            if (stack.isEmpty()) {
                emptySlots.add(slot);
                continue;
            }
            int group = -1;
            for (int g = 0; g < templates.size(); g++) {
                if (ItemStack.isSameItemSameTags(templates.get(g), stack)) {
                    group = g;
                    break;
                }
            }
            if (group < 0) {
                group = templates.size();
                groupSlots.add(new ArrayList<>());
                templates.add(stack.copyWithCount(1));
                totals.add(0);
            }
            groupSlots.get(group).add(slot);
            totals.set(group, totals.get(group) + stack.getCount());
        }

        if (spread) {
            int nextEmpty = 0;
            boolean progress = true;
            while (progress && nextEmpty < emptySlots.size()) {
                progress = false;
                for (int g = 0; g < groupSlots.size() && nextEmpty < emptySlots.size(); g++) {
                    if (groupSlots.get(g).size() >= totals.get(g)) continue;
                    groupSlots.get(g).add(emptySlots.get(nextEmpty++));
                    progress = true;
                }
            }
        }

        for (int g = 0; g < groupSlots.size(); g++) {
            List<Integer> slots = groupSlots.get(g);
            Collections.sort(slots);
            int total = totals.get(g);
            int base = total / slots.size();
            int extra = total % slots.size();

            for (int i = 0; i < slots.size(); i++) {
                int slot = slots.get(i);
                int count = base + (i < extra ? 1 : 0);
                ItemStack existing = grid.getItem(slot);
                if (existing.isEmpty()) grid.setItem(slot, templates.get(g).copyWithCount(count));
                else if (existing.getCount() != count) existing.setCount(count);
            }
        }
    }

    private static void clear(CraftingContainer grid, VaultStorage storage, boolean toPlayer, ServerPlayer player) {
        for (int slot = 0; slot < GRID_SIZE; slot++) {
            ItemStack stack = grid.removeItemNoUpdate(slot);
            if (stack.isEmpty()) continue;

            ItemStack remainder = toPlayer ? stack : storage.insert(stack, false);
            if (!remainder.isEmpty()) player.getInventory().placeItemBackInInventory(remainder);
        }
    }
}
