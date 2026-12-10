package com.astrogreg.gregvaults.common.data.storage;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One slot per stored key, with stable slot positions. Updated from the storage's change list,
 * so a vault change only rebuilds the stacks of the keys that changed.
 */
public final class VaultItemView implements IItemHandler {

    private final VaultStorage storage;
    private final List<VaultStorage.StackKey> slotKeys = new ArrayList<>();
    private final List<ItemStack> cache = new ArrayList<>();
    private final Map<VaultStorage.StackKey, Integer> slotOf = new HashMap<>();
    private final BitSet freeSlots = new BitSet();
    private int seenModCount = -1;
    private long seenSeq = -1; // -1 forces a full sync

    public VaultItemView(VaultStorage storage) {
        this.storage = storage;
    }

    public VaultStorage getStorage() {
        return storage;
    }

    private void sync() {
        int modCount = storage.getModCount();
        if (modCount == seenModCount) return;
        seenModCount = modCount;

        if (seenSeq < 0 || !storage.forEachChangeSince(seenSeq, this::applyChange)) fullSync();
        seenSeq = storage.getChangeSeq();
    }

    private void fullSync() {
        Map<VaultStorage.StackKey, Long> live = new HashMap<>();
        storage.forEachCount(live::put);

        for (int i = 0; i < slotKeys.size(); i++) {
            VaultStorage.StackKey key = slotKeys.get(i);
            if (key != null && !live.containsKey(key)) freeSlot(i, key);
        }
        live.forEach(this::applyChange);
    }

    private void applyChange(VaultStorage.StackKey key, long count) {
        Integer slot = slotOf.get(key);
        if (count <= 0) {
            if (slot != null) freeSlot(slot, key);
            return;
        }

        if (slot == null) {
            int free = freeSlots.nextSetBit(0);
            if (free < 0) {
                free = slotKeys.size();
                slotKeys.add(key);
                cache.add(ItemStack.EMPTY);
            } else {
                freeSlots.clear(free);
                slotKeys.set(free, key);
            }
            slotOf.put(key, free);
            slot = free;
        }

        ItemStack stack = key.createStack();
        stack.setCount((int) Math.min(count, Integer.MAX_VALUE));
        cache.set(slot, stack);
    }

    private void freeSlot(int slot, VaultStorage.StackKey key) {
        slotOf.remove(key);
        slotKeys.set(slot, null);
        cache.set(slot, ItemStack.EMPTY);
        freeSlots.set(slot);
    }

    @Override
    public int getSlots() {
        sync();
        return slotKeys.size() + 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        sync();
        return slot >= 0 && slot < cache.size() ? cache.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        sync();
        if (slot < 0 || slot > slotKeys.size()) return stack;
        VaultStorage.StackKey key = slot < slotKeys.size() ? slotKeys.get(slot) : null;
        if (key != null && !key.matches(stack)) return stack;
        return storage.insert(stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        sync();
        if (slot < 0 || slot >= slotKeys.size()) return ItemStack.EMPTY;
        VaultStorage.StackKey key = slotKeys.get(slot);
        return key == null ? ItemStack.EMPTY : storage.extract(key, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return Integer.MAX_VALUE;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        sync();
        if (slot < 0 || slot > slotKeys.size()) return false;
        VaultStorage.StackKey key = slot < slotKeys.size() ? slotKeys.get(slot) : null;
        return key == null || key.matches(stack);
    }
}
