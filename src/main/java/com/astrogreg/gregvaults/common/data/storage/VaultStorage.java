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

    /** Removed keys kept for change tracking. Past this, the oldest are dropped and slow readers rescan. */
    private static final int MAX_TOMBSTONES = 1024;

    /**
     * One stored key with its count and its position in {@link #order}. A removed node becomes a
     * tombstone (index -1) so change readers can still see the removal.
     */
    private static final class Node {

        private final StackKey key;
        private long count;
        private int index;

        // Change list, oldest first. Every node that ever changed is linked exactly once.
        private @Nullable Node prevChanged;
        private @Nullable Node nextChanged;
        private boolean linked;
        private long changeSeq;

        /** Cached getStackInSlot result. Rebuilt when its count no longer matches. */
        private @Nullable ItemStack view;

        private Node(StackKey key) {
            this.key = key;
        }
    }

    private final Map<StackKey, Node> nodes = new HashMap<>();
    private final Map<StackKey, Node> tombstones = new HashMap<>();
    private final Map<Item, List<Node>> byItem = new HashMap<>();
    private final List<Node> order = new ArrayList<>();
    private final IntConsumer changeListener;

    private @Nullable Node changedHead;
    private @Nullable Node changedTail;
    private long changeSeq;
    /** A reader whose cursor is below this missed a dropped tombstone and must rescan. */
    private long trimmedSeq;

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

    /** Sequence number of the latest count change. Use as the cursor for {@link #forEachChangeSince}. */
    public long getChangeSeq() {
        return changeSeq;
    }

    /**
     * Reports every key whose count changed after {@code since}, newest first, each key once, with its
     * current count (0 means removed). Cost scales with the number of changed keys, not the vault size.
     * Returns false, and reports nothing, when the history no longer reaches back that far; the caller
     * must then rescan with {@link #forEachCount}. Do not modify this storage from the consumer.
     */
    public boolean forEachChangeSince(long since, BiConsumer<StackKey, Long> consumer) {
        if (since < trimmedSeq) return false;
        for (Node node = changedTail; node != null && node.changeSeq > since; node = node.prevChanged) {
            consumer.accept(node.key, node.count);
        }
        return true;
    }

    /** Stored keys of this item (all NBT variants). Returns a new list, safe to extract while iterating. */
    public List<StackKey> getVariants(Item item) {
        List<Node> list = byItem.get(item);
        if (list == null || list.isEmpty()) return List.of();
        List<StackKey> keys = new ArrayList<>(list.size());
        for (Node node : list) keys.add(node.key);
        return keys;
    }

    /**
     * Shared, read-only stack for a stored key (count capped at the max stack size), or EMPTY.
     * Never modify it: it is reused between calls.
     */
    public ItemStack peekStack(StackKey key) {
        Node node = nodes.get(key);
        return node == null ? ItemStack.EMPTY : viewOf(node);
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

        // The probe borrows the stack's tag, so lookups and simulated inserts copy no NBT.
        StackKey probe = StackKey.probe(stack);
        Node node = nodes.get(probe);
        long current = node != null ? node.count : 0L;
        int max = node != null ? node.key.maxStackSize() : Math.max(1, stack.getMaxStackSize());

        long partialSpace = ceilDiv(current, max) * max - current;
        long canAccept = partialSpace + getFreeSlots() * max;
        int accepted = (int) Math.min(stack.getCount(), canAccept);
        if (accepted <= 0) return stack;

        if (!simulate) {
            if (node == null) {
                Node dead = tombstones.get(probe);
                node = add(dead != null ? dead.key : StackKey.of(stack));
            }
            setCount(node, current + accepted, true);
        }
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
        if (nodes.isEmpty() && tombstones.isEmpty()) return;
        nodes.clear();
        tombstones.clear();
        byItem.clear();
        order.clear();
        changedHead = null;
        changedTail = null;
        trimmedSeq = ++changeSeq; // history is gone: every reader rescans
        usedSlots = 0;
        modCount++;
        keysVersion++;
        changeListener.accept(-1);
    }

    /** Adds a key, reviving its tombstone if there is one, so a key keeps one node and one change entry. */
    private Node add(StackKey key) {
        Node node = tombstones.remove(key);
        if (node == null) node = new Node(key);
        node.index = order.size();
        order.add(node);
        nodes.put(node.key, node);
        byItem.computeIfAbsent(node.key.item(), item -> new ArrayList<>(1)).add(node);
        keysVersion++;
        return node;
    }

    private void setCount(Node node, long newCount, boolean notify) {
        long old = node.count;
        if (old == newCount) return;

        int max = node.key.maxStackSize();
        usedSlots += ceilDiv(newCount, max) - ceilDiv(old, max);
        node.count = Math.max(0, newCount);
        recordChange(node);
        if (node.count <= 0) remove(node);

        modCount++;
        if (notify) changeListener.accept(-1);
    }

    private void recordChange(Node node) {
        unlinkChanged(node);
        node.prevChanged = changedTail;
        node.nextChanged = null;
        if (changedTail != null) changedTail.nextChanged = node;
        else changedHead = node;
        changedTail = node;
        node.linked = true;
        node.changeSeq = ++changeSeq;
    }

    private void unlinkChanged(Node node) {
        if (!node.linked) return;
        if (node.prevChanged != null) node.prevChanged.nextChanged = node.nextChanged;
        else changedHead = node.nextChanged;
        if (node.nextChanged != null) node.nextChanged.prevChanged = node.prevChanged;
        else changedTail = node.prevChanged;
        node.prevChanged = null;
        node.nextChanged = null;
        node.linked = false;
    }

    private void remove(Node node) {
        nodes.remove(node.key);
        Node last = order.remove(order.size() - 1);
        if (last != node) {
            order.set(node.index, last);
            last.index = node.index;
        }
        node.index = -1;
        node.view = null;

        List<Node> variants = byItem.get(node.key.item());
        if (variants != null) {
            variants.remove(node);
            if (variants.isEmpty()) byItem.remove(node.key.item());
        }

        tombstones.put(node.key, node);
        if (tombstones.size() > MAX_TOMBSTONES) trimTombstones();
        keysVersion++;
    }

    /** Drops the oldest tombstones down to half the limit. Rare, so walking from the head is fine. */
    private void trimTombstones() {
        Node node = changedHead;
        while (node != null && tombstones.size() > MAX_TOMBSTONES / 2) {
            Node next = node.nextChanged;
            if (node.index < 0) {
                trimmedSeq = Math.max(trimmedSeq, node.changeSeq);
                unlinkChanged(node);
                tombstones.remove(node.key);
            }
            node = next;
        }
    }

    private ItemStack viewOf(Node node) {
        int expected = (int) Math.min(node.count, node.key.maxStackSize());
        ItemStack view = node.view;
        // The count check also catches a caller that shrank or grew the shared stack.
        if (view == null || view.getCount() != expected || view.getItem() != node.key.item()) {
            view = node.key.createStack();
            view.setCount(expected);
            node.view = view;
        }
        return view;
    }

    private static long ceilDiv(long value, int by) {
        return value <= 0 ? 0 : (value + by - 1) / by;
    }

    @Override
    public int getSlots() {
        return order.size() + 1;
    }

    /** Returns a shared stack (see {@link #peekStack}): callers must not modify it, per the IItemHandler contract. */
    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        if (slot < 0 || slot >= order.size()) return ItemStack.EMPTY;
        return viewOf(order.get(slot));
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
