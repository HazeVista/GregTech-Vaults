package com.astrogreg.gregvaults.common.data.storage;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class VaultItemView implements IItemHandler {

    private final VaultStorage storage;
    private final List<VaultStorage.StackKey> slotKeys = new ArrayList<>();
    private final Map<VaultStorage.StackKey, Integer> slotOf = new HashMap<>();
    private ItemStack[] cache = new ItemStack[0];
    private int seenModCount = -1;

    public VaultItemView(VaultStorage storage) {
        this.storage = storage;
    }

    public VaultStorage getStorage() {
        return storage;
    }

    private void sync() {
        int version = storage.getModCount();
        if (version == seenModCount) return;
        seenModCount = version;

        Map<VaultStorage.StackKey, Long> live = new HashMap<>();
        for (VaultStorage.Entry entry : storage.getEntries()) live.put(entry.key(), entry.count());

        for (int i = 0; i < slotKeys.size(); i++) {
            VaultStorage.StackKey key = slotKeys.get(i);
            if (key != null && !live.containsKey(key)) {
                slotKeys.set(i, null);
                slotOf.remove(key);
            }
        }

        int free = 0;
        for (VaultStorage.StackKey key : live.keySet()) {
            if (slotOf.containsKey(key)) continue;
            while (free < slotKeys.size() && slotKeys.get(free) != null) free++;
            if (free == slotKeys.size()) slotKeys.add(key);
            else slotKeys.set(free, key);
            slotOf.put(key, free);
        }

        cache = new ItemStack[slotKeys.size()];
        for (int i = 0; i < cache.length; i++) {
            VaultStorage.StackKey key = slotKeys.get(i);
            if (key == null) {
                cache[i] = ItemStack.EMPTY;
                continue;
            }
            ItemStack stack = key.createStack();
            stack.setCount((int) Math.min(live.get(key), Integer.MAX_VALUE));
            cache[i] = stack;
        }
    }

    @Override
    public int getSlots() {
        sync();
        return slotKeys.size() + 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        sync();
        return slot >= 0 && slot < cache.length ? cache[slot] : ItemStack.EMPTY;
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
