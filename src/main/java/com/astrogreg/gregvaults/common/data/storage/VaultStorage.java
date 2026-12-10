package com.astrogreg.gregvaults.common.data.storage;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;

public final class VaultStorage implements IItemHandlerModifiable {

    /** One stored key with its count and its position in {@link #order}. */
    private static final class Node {

        private final StackKey key;
        private long count;
        private int index;

        private Node(StackKey key, int index) {
            this.key = key;
            this.index = index;
        }
    }

    private final Map<StackKey, Node> nodes = new HashMap<>();
    private final List<Node> order = new ArrayList<>();
    private final IntConsumer changeListener;

    private int capacity;
    private long usedSlots;
    private int modCount;
    private int keysVersion;

    public VaultStorage(int capacity, IntConsumer changeListener) {
        this.capacity = Math.max(0, capacity);
        this.changeListener = Objects.requireNonNull(changeListener);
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
            Node node = order.get(order.size() - 1);
            int max = node.key.maxStackSize();
            long partial = node.count % max;
            long take = Math.min(node.count, partial != 0 ? partial : max);

            ItemStack stack = node.key.createStack();
            stack.setCount((int) take);
            out.add(stack);
            setCount(node, node.count - take, true);
        }
        return out;
    }

    public int getModCount() {
        return modCount;
    }

    /** Changes only when a key is added or removed, not when a count changes. */
    public int getKeysVersion() {
        return keysVersion;
    }

    public int getEntryCount() {
        return nodes.size();
    }

    public List<Entry> getEntries() {
        List<Entry> entries = new ArrayList<>(nodes.size());
        for (Node node : nodes.values()) entries.add(new Entry(node.key, node.count));
        return entries;
    }

    public void forEachCount(BiConsumer<StackKey, Long> consumer) {
        for (Node node : nodes.values()) consumer.accept(node.key, node.count);
    }

    public long getCount(StackKey key) {
        Node node = nodes.get(key);
        return node == null ? 0L : node.count;
    }

    public ItemStack insert(ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) return ItemStack.EMPTY;

        // The probe borrows the stack's tag, so topping up an existing entry copies no NBT.
        Node node = nodes.get(StackKey.probe(stack));
        StackKey key = node != null ? node.key : StackKey.of(stack);
        long current = node != null ? node.count : 0L;
        int max = key.maxStackSize();

        long partialSpace = ceilDiv(current, max) * max - current;
        long canAccept = partialSpace + getFreeSlots() * max;
        int accepted = (int) Math.min(stack.getCount(), canAccept);
        if (accepted <= 0) return stack;

        if (!simulate) setCount(node != null ? node : add(key), current + accepted, true);
        return accepted == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - accepted);
    }

    public ItemStack extract(StackKey key, int amount, boolean simulate) {
        if (amount <= 0) return ItemStack.EMPTY;
        Node node = nodes.get(key);
        if (node == null) return ItemStack.EMPTY;

        // node.key has the max stack size cached; the caller's key may not.
        int take = (int) Math.min(Math.min(amount, node.key.maxStackSize()), node.count);
        ItemStack out = node.key.createStack();
        out.setCount(take);
        if (!simulate) setCount(node, node.count - take, true);
        return out;
    }

    public void load(StackKey key, long count) {
        if (count <= 0) return;
        Node node = nodes.get(key);
        if (node == null) node = add(key);
        setCount(node, node.count + count, false);
    }

    public void clear() {
        if (nodes.isEmpty()) return;
        nodes.clear();
        order.clear();
        usedSlots = 0;
        modCount++;
        keysVersion++;
        changeListener.accept(-1);
    }

    private Node add(StackKey key) {
        Node node = new Node(key, order.size());
        order.add(node);
        nodes.put(key, node);
        keysVersion++;
        return node;
    }

    private void setCount(Node node, long newCount, boolean notify) {
        long old = node.count;
        if (old == newCount) return;

        int max = node.key.maxStackSize();
        usedSlots += ceilDiv(newCount, max) - ceilDiv(old, max);
        node.count = newCount;
        if (newCount <= 0) remove(node);

        modCount++;
        if (notify) changeListener.accept(-1);
    }

    private void remove(Node node) {
        nodes.remove(node.key);
        Node last = order.remove(order.size() - 1);
        if (last != node) {
            order.set(node.index, last);
            last.index = node.index;
        }
        keysVersion++;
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
        Node node = order.get(slot);
        ItemStack stack = node.key.createStack();
        stack.setCount((int) Math.min(node.count, node.key.maxStackSize()));
        return stack;
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        if (slot >= 0 && slot < order.size()) {
            Node old = order.get(slot);
            if (stack.isEmpty()) {
                setCount(old, 0, true);
            } else if (old.key.matches(stack)) {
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
        return extract(order.get(slot).key, amount, simulate);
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

        private StackKey(Item item, @Nullable CompoundTag tag, boolean copyTag) {
            this.item = item;
            this.tag = tag == null || !copyTag ? tag : tag.copy();
            this.hash = 31 * System.identityHashCode(item) + Objects.hashCode(this.tag);
        }

        public static StackKey of(ItemStack stack) {
            if (stack.isEmpty()) throw new IllegalArgumentException("Cannot key an empty stack");
            return new StackKey(stack.getItem(), stack.getTag(), true);
        }

        /** Lookup-only key sharing the stack's tag. Never store it. */
        private static StackKey probe(ItemStack stack) {
            return new StackKey(stack.getItem(), stack.getTag(), false);
        }

        public static StackKey of(Item item, @Nullable CompoundTag tag) {
            return new StackKey(item, tag, true);
        }

        /** Takes ownership of {@code tag}: the caller must not keep or modify it afterwards. Skips the copy. */
        public static StackKey ofOwned(Item item, @Nullable CompoundTag tag) {
            return new StackKey(item, tag, false);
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
