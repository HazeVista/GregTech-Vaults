package com.astrogreg.gregvaults.common.data.storage;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;

public final class VaultStorage implements IItemHandlerModifiable {

    private final Map<StackKey, Long> counts = new HashMap<>();
    private final List<StackKey> order = new ArrayList<>();
    private final Object2IntOpenHashMap<StackKey> orderIndex = new Object2IntOpenHashMap<>();
    private final IntConsumer changeListener;

    private int capacity;
    private long usedSlots;
    private int modCount;

    public VaultStorage(int capacity, IntConsumer changeListener) {
        this.capacity = Math.max(0, capacity);
        this.changeListener = Objects.requireNonNull(changeListener);
        this.orderIndex.defaultReturnValue(-1);
    }

    public int getCapacity() {
        return capacity;
    }

    public long getUsedSlots() {
        return usedSlots;
    }

    public long getFreeSlots() {
        return Math.max(0, capacity - usedSlots);
    }

    public void setCapacity(int capacity) {
        this.capacity = Math.max(0, capacity);
        modCount++;
    }

    public List<ItemStack> drainOverflow() {
        List<ItemStack> out = new ArrayList<>();
        while (usedSlots > capacity && !order.isEmpty()) {
            StackKey key = order.get(order.size() - 1);
            long count = counts.get(key);
            int max = key.maxStackSize();
            long partial = count % max;
            long take = Math.min(count, partial != 0 ? partial : max);

            ItemStack stack = key.createStack();
            stack.setCount((int) take);
            out.add(stack);
            setCount(key, count - take, true);
        }
        return out;
    }

    public int getModCount() {
        return modCount;
    }

    public int getEntryCount() {
        return counts.size();
    }

    public List<Entry> getEntries() {
        List<Entry> entries = new ArrayList<>(counts.size());
        counts.forEach((key, count) -> entries.add(new Entry(key, count)));
        return entries;
    }

    public void forEachCount(BiConsumer<StackKey, Long> consumer) {
        counts.forEach(consumer);
    }

    public long getCount(StackKey key) {
        return counts.getOrDefault(key, 0L);
    }

    public ItemStack insert(ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) return ItemStack.EMPTY;

        StackKey key = StackKey.of(stack);
        long current = counts.getOrDefault(key, 0L);
        int max = key.maxStackSize();

        long partialSpace = ceilDiv(current, max) * max - current;
        long canAccept = partialSpace + getFreeSlots() * max;
        int accepted = (int) Math.min(stack.getCount(), canAccept);
        if (accepted <= 0) return stack;

        if (!simulate) setCount(key, current + accepted, true);
        return accepted == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - accepted);
    }

    public ItemStack extract(StackKey key, int amount, boolean simulate) {
        if (amount <= 0) return ItemStack.EMPTY;
        Long have = counts.get(key);
        if (have == null) return ItemStack.EMPTY;

        int take = (int) Math.min(Math.min(amount, key.maxStackSize()), have);
        ItemStack out = key.createStack();
        out.setCount(take);
        if (!simulate) setCount(key, have - take, true);
        return out;
    }

    public void load(StackKey key, long count) {
        if (count <= 0) return;
        setCount(key, counts.getOrDefault(key, 0L) + count, false);
    }

    public void clear() {
        if (counts.isEmpty()) return;
        counts.clear();
        order.clear();
        orderIndex.clear();
        usedSlots = 0;
        modCount++;
        changeListener.accept(-1);
    }

    private void setCount(StackKey key, long newCount, boolean notify) {
        long old = counts.getOrDefault(key, 0L);
        if (old == newCount) return;

        int max = key.maxStackSize();
        usedSlots += ceilDiv(newCount, max) - ceilDiv(old, max);

        if (newCount <= 0) {
            counts.remove(key);
            removeFromOrder(key);
        } else {
            if (old == 0) {
                orderIndex.put(key, order.size());
                order.add(key);
            }
            counts.put(key, newCount);
        }

        modCount++;
        if (notify) changeListener.accept(-1);
    }

    private void removeFromOrder(StackKey key) {
        int index = orderIndex.removeInt(key);
        if (index < 0) return;
        StackKey last = order.remove(order.size() - 1);
        if (index < order.size()) {
            order.set(index, last);
            orderIndex.put(last, index);
        }
    }

    private static long ceilDiv(long value, int by) {
        return value <= 0 ? 0 : (value + by - 1) / by;
    }

    @Override
    public int getSlots() {
        return order.size() + 1;
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        if (slot < 0 || slot >= order.size()) return ItemStack.EMPTY;
        StackKey key = order.get(slot);
        ItemStack stack = key.createStack();
        stack.setCount((int) Math.min(counts.getOrDefault(key, 0L), key.maxStackSize()));
        return stack;
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        if (slot >= 0 && slot < order.size()) {
            StackKey old = order.get(slot);
            if (stack.isEmpty()) {
                setCount(old, 0, true);
            } else if (old.matches(stack)) {
                setCount(old, stack.getCount(), true);
            } else {
                setCount(old, 0, true);
                insert(stack, false);
            }
        } else if (!stack.isEmpty()) {
            insert(stack, false);
        }
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        return insert(stack, simulate);
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= order.size()) return ItemStack.EMPTY;
        return extract(order.get(slot), amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return true;
    }

    public record Entry(StackKey key, long count) {

        public ItemStack displayStack() {
            return key.createStack();
        }
    }

    public static final class StackKey {

        private final Item item;
        private final @Nullable CompoundTag tag;
        private final int hash;
        private int maxStackSize = -1;

        private StackKey(Item item, @Nullable CompoundTag tag) {
            this.item = item;
            this.tag = tag == null ? null : tag.copy();
            this.hash = 31 * System.identityHashCode(item) + Objects.hashCode(this.tag);
        }

        public static StackKey of(ItemStack stack) {
            if (stack.isEmpty()) throw new IllegalArgumentException("Cannot key an empty stack");
            return new StackKey(stack.getItem(), stack.getTag());
        }

        public static StackKey of(Item item, @Nullable CompoundTag tag) {
            return new StackKey(item, tag);
        }

        public Item item() {
            return item;
        }

        /** Internal tag, do not modify. */
        public @Nullable CompoundTag tag() {
            return tag;
        }

        public int maxStackSize() {
            if (maxStackSize < 0) maxStackSize = Math.max(1, createStack().getMaxStackSize());
            return maxStackSize;
        }

        public ItemStack createStack() {
            ItemStack stack = new ItemStack(item);
            stack.setTag(tag == null ? null : tag.copy());
            return stack;
        }

        public boolean matches(ItemStack stack) {
            return !stack.isEmpty() && stack.is(item) && Objects.equals(tag, stack.getTag());
        }

        @Override
        public boolean equals(Object object) {
            if (this == object) return true;
            if (!(object instanceof StackKey other)) return false;
            return hash == other.hash && item == other.item && Objects.equals(tag, other.tag);
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }
}
