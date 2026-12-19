package com.astrogreg.gregvaults.common.data.screen;

import com.gregtechceu.gtceu.api.item.IGTTool;
import com.gregtechceu.gtceu.api.item.tool.ToolHelper;

import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.network.PacketDistributor;

import com.astrogreg.gregvaults.common.data.multiblock.VaultMachine;
import com.astrogreg.gregvaults.common.data.storage.VaultStorage;
import com.astrogreg.gregvaults.network.SPacketVaultCatalog;
import com.astrogreg.gregvaults.network.SPacketVaultInventory;
import com.astrogreg.gregvaults.network.VaultNetwork;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public abstract class AbstractVaultMenu extends AbstractContainerMenu {

    public static final int COLS = 9;
    public static final int SLOT_SIZE = 18;
    public static final int MAX_ROWS = 6;
    public static final int SLOTS_X = 8;
    public static final int SLOTS_Y = 18;
    /** Rows sent above and below the view so scrolling shows items without waiting for the server. */
    public static final int PREFETCH_ROWS = 3;
    public static final int CRAFT_GRID_SHIFT = 16;

    public final IItemHandler vaultHandler;
    public final int totalSlots;
    public final int visibleRows;

    @Nullable
    public final VaultMachine machine;

    public final int craftSectionY;
    public final int craftGridY;
    public final int craftGridX;
    public final int craftOutX;
    public final int craftOutY;
    public final int playerY;
    public final int hotbarY;

    public final CraftingContainer craftingGrid = new TransientCraftingContainer(this, 3, 3);
    public final ResultContainer craftingResult = new ResultContainer();
    private final DataSlot freeSlotsHigh = DataSlot.standalone();
    private final DataSlot freeSlotsLow = DataSlot.standalone();

    public final int playerSlotsStart;
    public final int craftingSlotsStart;
    public final int craftingOutputStart;

    private final Inventory playerInventory;
    private final ItemStack[] lastGridIngredients = new ItemStack[9];

    private List<VaultCatalogEntry> catalogPage = List.of();
    private List<VaultCatalogEntry> catalogEntries = List.of();
    private List<VaultStorage.StackKey> catalogKeys = List.of();
    private boolean catalogDirty = true;
    private boolean catalogFrozen;
    private int catalogTotal;
    private int scrollRow;
    private String searchQuery = "";
    private VaultSortMode sortMode = VaultSortMode.NAME;
    private boolean sortReversed;
    private @Nullable Set<Item> favorites;

    /** Catalog pages go out at most once per this many ticks per viewer. */
    private static final int CATALOG_SEND_INTERVAL_TICKS = 3;
    private boolean catalogSendPending;
    private long catalogNextSendTick;
    private int sentScrollRow = -1;
    private int sentTotal = -1;
    private List<VaultCatalogEntry> sentPage = List.of();

    private final Map<VaultStorage.StackKey, KeyInfo> keyInfoCache = new HashMap<>();
    private int catalogKeysVersion = -1; // -1 forces a full rebuild
    /** Catalog row of each key, for updating only the counts that changed. */
    private Map<VaultStorage.StackKey, Integer> catalogIndex = Map.of();
    private long catalogSeq;

    /** Amount sort re-sorts at most this often while counts change; counts still update every send. */
    private static final int COUNT_RESORT_INTERVAL_TICKS = 20;
    private boolean countResortPending;
    private long nextCountResortTick;
    private final VaultStorage.StackKey[] refillKeys = new VaultStorage.StackKey[9];
    private final boolean[] vaultSupplied = new boolean[9];
    private CraftingRecipe cachedRecipe;

    private static final int EMI_SYNC_INTERVAL_TICKS = 5;
    /** Snapshot ids are unique across menus, so the client can tell a stale chunk from a current one. */
    private static final AtomicInteger EMI_EPOCHS = new AtomicInteger();
    private int emiEpoch;
    @Nullable
    private ServerPlayer emiPlayer;
    private final Map<VaultStorage.StackKey, Long> emiSent = new HashMap<>();
    private int emiLastMod = -1;
    private long emiSeq;
    private long emiNextTick;

    private boolean suppressCraftingResultUpdates;
    private boolean deferCraftingBroadcasts;
    private int lastGridHash;

    protected AbstractVaultMenu(MenuType<?> menuType, int windowId, Inventory playerInventory,
                                IItemHandler vaultHandler, @Nullable VaultMachine machine, int totalSlots,
                                int lockedPlayerSlot) {
        super(menuType, windowId);
        this.playerInventory = playerInventory;
        this.vaultHandler = vaultHandler;
        this.machine = machine;
        this.totalSlots = Math.max(0,
                vaultHandler instanceof VaultStorage storage ? storage.getCapacity() : totalSlots);

        int usedRows = Math.max(1, (int) Math.ceil(this.totalSlots / (double) COLS));
        this.visibleRows = Math.min(usedRows, MAX_ROWS);

        this.craftSectionY = SLOTS_Y + visibleRows * SLOT_SIZE - 1;
        this.craftGridY = craftSectionY + SLOT_SIZE;
        this.craftGridX = SLOTS_X + CRAFT_GRID_SHIFT;
        this.craftOutX = craftGridX + 3 * SLOT_SIZE + 27;
        this.craftOutY = craftGridY + SLOT_SIZE;
        this.playerY = craftGridY + 3 * SLOT_SIZE + 14;
        this.hotbarY = playerY + 3 * SLOT_SIZE + 4;

        this.playerSlotsStart = slots.size();
        addPlayerSlots(playerInventory, lockedPlayerSlot);

        this.craftingSlotsStart = slots.size();
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlot(new Slot(craftingGrid, col + row * 3,
                        craftGridX + col * SLOT_SIZE,
                        craftGridY + row * SLOT_SIZE));
            }
        }

        this.craftingOutputStart = slots.size();
        addSlot(new VaultCraftingResultSlot(playerInventory.player, craftingGrid, craftingResult, 0,
                craftOutX, craftOutY));

        addDataSlot(freeSlotsHigh);
        addDataSlot(freeSlotsLow);
        if (vaultHandler instanceof VaultStorage storage && !playerInventory.player.level().isClientSide) {
            syncFreeSlots(storage);
        }
        updateCraftingResult();
    }

    private static Slot createPlayerSlot(Inventory inventory, int slot, int x, int y, int lockedPlayerSlot) {
        return slot == lockedPlayerSlot ? new LockedSlot(inventory, slot, x, y) : new Slot(inventory, slot, x, y);
    }

    private static boolean isCraftingToolLike(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getItem() instanceof IGTTool) return true;
        if (!ToolHelper.getCraftingToolTypes(stack).isEmpty()) return true;
        return stack.isDamageableItem() && stack.getMaxStackSize() == 1;
    }

    private static void damageCraftingTool(ItemStack stack, Player player) {
        if (stack.getItem() instanceof IGTTool || !ToolHelper.getCraftingToolTypes(stack).isEmpty()) {
            ToolHelper.damageItemWhenCrafting(stack, player);
        } else if (stack.isDamageableItem()) {
            stack.hurtAndBreak(1, player, ignored -> {});
        }
    }

    private void addPlayerSlots(Inventory playerInventory, int lockedPlayerSlot) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int inventorySlot = col + row * 9 + 9;
                addSlot(createPlayerSlot(playerInventory, inventorySlot,
                        SLOTS_X + col * SLOT_SIZE, playerY + row * SLOT_SIZE, lockedPlayerSlot));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(createPlayerSlot(playerInventory, col,
                    SLOTS_X + col * SLOT_SIZE, hotbarY, lockedPlayerSlot));
        }
    }

    public List<VaultCatalogEntry> getCatalogPage() {
        return catalogPage;
    }

    public int getCatalogTotal() {
        return catalogTotal;
    }

    public int getScrollRow() {
        return scrollRow;
    }

    public int getPageSize() {
        return visibleRows * COLS;
    }

    /** First catalog row of a page whose view starts at {@code scrollRow}. Same on client and server. */
    public static int pageStartRow(int scrollRow) {
        return Math.max(0, scrollRow - PREFETCH_ROWS);
    }

    /** First catalog row held in {@link #getCatalogPage()}. */
    public int getPageStartRow() {
        return pageStartRow(scrollRow);
    }

    /** Last catalog row (exclusive) a page may hold: the view, the partly visible row, and the prefetch below. */
    public int getPageEndRow() {
        return scrollRow + visibleRows + 1 + PREFETCH_ROWS;
    }

    public int getFreeSlots() {
        return ((freeSlotsHigh.get() & 0xFFFF) << 16) | (freeSlotsLow.get() & 0xFFFF);
    }

    private void syncFreeSlots(VaultStorage storage) {
        int free = (int) Math.min(storage.getFreeSlots(), Integer.MAX_VALUE);
        freeSlotsHigh.set(free >>> 16);
        freeSlotsLow.set(free & 0xFFFF);
    }

    public int getTotalCatalogRows() {
        return (int) Math.ceil(catalogTotal / (double) COLS);
    }

    public void applyCatalogPage(int scrollRow, int totalEntries, List<VaultCatalogEntry> entries) {
        this.scrollRow = scrollRow;
        this.catalogTotal = totalEntries;
        this.catalogPage = List.copyOf(entries);
    }

    public void setSearch(String query, ServerPlayer player) {
        String newQuery = query == null ? "" : query.strip();
        if (newQuery.equals(searchQuery)) return;
        this.searchQuery = newQuery;
        this.scrollRow = 0;
        this.catalogEntries = List.of();
        this.catalogKeys = List.of();
        this.catalogKeysVersion = -1;
        this.catalogDirty = true;
        sendCatalogPage(player);
    }

    public void setSort(VaultSortMode mode, boolean reversed, ServerPlayer player) {
        mode = Objects.requireNonNull(mode);
        if (mode == sortMode && reversed == sortReversed) return;
        this.sortMode = mode;
        this.sortReversed = reversed;
        this.scrollRow = 0;
        this.catalogEntries = List.of();
        this.catalogKeys = List.of();
        this.catalogKeysVersion = -1;
        this.catalogDirty = true;
        sendCatalogPage(player);
    }

    // ---- Favorites ----

    private Set<Item> favorites() {
        if (favorites == null) {
            favorites = playerInventory.player instanceof ServerPlayer serverPlayer ?
                    VaultFavorites.load(serverPlayer) : new LinkedHashSet<>();
        }
        return favorites;
    }

    public void toggleFavorite(Item item, ServerPlayer player) {
        if (item == null || item == Items.AIR || !(vaultHandler instanceof VaultStorage storage)) return;

        Set<Item> set = favorites();
        if (!set.remove(item)) {
            if (storage.getVariants(item).isEmpty()) return;
            set.add(item);
        }
        VaultFavorites.save(player, set);

        this.catalogEntries = List.of();
        this.catalogKeys = List.of();
        this.catalogKeysVersion = -1;
        this.catalogDirty = true;
        sendCatalogPage(player);
    }

    public void setScrollRow(int row, ServerPlayer player) {
        if (!(vaultHandler instanceof VaultStorage storage)) return;
        int totalRows = (int) Math.ceil(getCatalogEntries(storage).size() / (double) COLS);
        int newScrollRow = Math.max(0, Math.min(row, Math.max(0, totalRows - visibleRows)));
        if (newScrollRow == scrollRow) return;
        this.scrollRow = newScrollRow;
        sendCatalogPage(player);
    }

    /**
     * Called on every vault change. Only marks the catalog stale; the page itself is sent from
     * {@link #broadcastChanges()}, at most once per {@link #CATALOG_SEND_INTERVAL_TICKS}.
     */
    public void refreshCatalog(ServerPlayer player) {
        catalogDirty = true;
        catalogSendPending = true;
    }

    /** While frozen, catalog entries keep their positions; entries that run out stay as 0 until unfrozen. */
    public void setCatalogFrozen(boolean frozen, ServerPlayer player) {
        if (frozen == catalogFrozen) return;
        catalogFrozen = frozen;
        if (!frozen) {
            catalogKeysVersion = -1; // drop the 0 rows and re-sort
            catalogDirty = true;
            sendCatalogPage(player);
        }
    }

    /** Sends the current page right now. Used for opening the menu and for direct player actions. */
    public void sendCatalogPage(ServerPlayer player) {
        transmitCatalogPage(player, true);
    }

    private void transmitCatalogPage(ServerPlayer player, boolean force) {
        catalogSendPending = false;
        catalogNextSendTick = player.level().getGameTime() + CATALOG_SEND_INTERVAL_TICKS;
        if (!(vaultHandler instanceof VaultStorage storage)) return;
        syncFreeSlots(storage);

        List<VaultCatalogEntry> entries = getCatalogEntries(storage);
        int totalRows = (int) Math.ceil(entries.size() / (double) COLS);
        int maxScroll = Math.max(0, totalRows - visibleRows);
        scrollRow = Math.min(scrollRow, maxScroll);
        int from = Math.min(getPageStartRow() * COLS, entries.size());
        int to = Math.min(getPageEndRow() * COLS, entries.size());
        List<VaultCatalogEntry> page = entries.subList(from, to);

        if (!force && isAlreadySent(scrollRow, entries.size(), page)) return;
        SPacketVaultCatalog packet = new SPacketVaultCatalog(containerId, scrollRow, entries.size(), page);
        sentScrollRow = scrollRow;
        sentTotal = entries.size();
        sentPage = packet.entries();
        VaultNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** Stacks are shared between rebuilds via keyInfoCache, so identity plus count is enough. */
    private boolean isAlreadySent(int row, int total, List<VaultCatalogEntry> page) {
        if (row != sentScrollRow || total != sentTotal || page.size() != sentPage.size()) return false;
        for (int i = 0; i < page.size(); i++) {
            VaultCatalogEntry now = page.get(i);
            VaultCatalogEntry then = sentPage.get(i);
            if (now.stack() != then.stack() || now.count() != then.count() ||
                    now.favorite() != then.favorite()) {
                return false;
            }
        }
        return true;
    }

    private static final class KeyInfo {

        private final ItemStack stack;
        private final String name;
        private final String lowerName;
        private final String itemId;
        private String tagText;

        private KeyInfo(VaultStorage.StackKey key) {
            this.stack = key.createStack();
            this.name = stack.getHoverName().getString();
            this.lowerName = name.toLowerCase(Locale.ROOT);
            this.itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        }

        private String tagText() {
            if (tagText == null) tagText = Objects.toString(stack.getTag(), "");
            return tagText;
        }
    }

    private record CatalogRow(VaultStorage.StackKey key, VaultCatalogEntry entry, @Nullable KeyInfo info) {}

    private List<VaultCatalogEntry> getCatalogEntries(VaultStorage storage) {
        if (!catalogDirty) return catalogEntries;

        boolean liveCountSort = sortMode == VaultSortMode.COUNT && !catalogFrozen;
        long now = playerInventory.player.level().getGameTime();
        if (catalogKeysVersion == storage.getKeysVersion() && (!liveCountSort || now < nextCountResortTick)) {
            updateCatalogCounts(storage);
            countResortPending = liveCountSort; // the order may be stale until the next re-sort
        } else {
            rebuildCatalog(storage);
            countResortPending = false;
            nextCountResortTick = now + COUNT_RESORT_INTERVAL_TICKS;
        }
        catalogDirty = false;
        return catalogEntries;
    }

    /** Updates only the rows whose key changed since the last update; falls back to all rows if needed. */
    private void updateCatalogCounts(VaultStorage storage) {
        long seq = storage.getChangeSeq();
        if (seq == catalogSeq) return;

        List<VaultStorage.StackKey> changed = new ArrayList<>();
        boolean incremental = storage.forEachChangeSince(catalogSeq, (key, count) -> changed.add(key));
        catalogSeq = seq;

        List<VaultCatalogEntry> updated = null;
        if (incremental) {
            for (VaultStorage.StackKey key : changed) {
                Integer row = catalogIndex.get(key);
                if (row != null) updated = updateRow(updated, row, storage.getCount(key));
            }
        } else {
            for (int row = 0; row < catalogEntries.size(); row++) {
                updated = updateRow(updated, row, storage.getCount(catalogKeys.get(row)));
            }
        }
        if (updated != null) catalogEntries = Collections.unmodifiableList(updated);
    }

    private @Nullable List<VaultCatalogEntry> updateRow(@Nullable List<VaultCatalogEntry> updated, int row,
                                                        long count) {
        VaultCatalogEntry entry = catalogEntries.get(row);
        if (count == entry.count()) return updated;
        if (updated == null) updated = new ArrayList<>(catalogEntries);
        updated.set(row, new VaultCatalogEntry(entry.stack(), count, entry.favorite()));
        return updated;
    }

    private void rebuildCatalog(VaultStorage storage) {
        Set<Item> pinned = favorites();
        boolean anyPinned = !pinned.isEmpty();
        Map<VaultStorage.StackKey, CatalogRow> current = new HashMap<>();
        String normalizedQuery = searchQuery.toLowerCase(Locale.ROOT);
        storage.forEachCount((key, count) -> {
            KeyInfo info = keyInfoCache.computeIfAbsent(key, KeyInfo::new);
            if (!normalizedQuery.isEmpty() && !info.lowerName.contains(normalizedQuery)) return;
            boolean favorite = anyPinned && pinned.contains(key.item());
            current.put(key, new CatalogRow(key, new VaultCatalogEntry(info.stack, count, favorite), info));
        });
        if (keyInfoCache.size() > storage.getEntryCount() * 2 + 1024) {
            keyInfoCache.keySet().removeIf(key -> storage.getCount(key) <= 0);
        }

        Comparator<CatalogRow> byName = Comparator
                .comparing((CatalogRow row) -> row.info().name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(row -> row.info().itemId)
                .thenComparing(row -> row.info().tagText());
        Comparator<CatalogRow> comparator = sortMode == VaultSortMode.COUNT ?
                Comparator.comparingLong((CatalogRow row) -> row.entry().count()).thenComparing(byName) : byName;
        if (sortReversed) comparator = comparator.reversed();

        List<CatalogRow> favoriteRows = new ArrayList<>();
        List<CatalogRow> sorted = new ArrayList<>(current.size());
        for (CatalogRow row : current.values()) {
            if (row.entry().favorite()) favoriteRows.add(row);
            else sorted.add(row);
        }
        sorted.sort(comparator);
        if (!favoriteRows.isEmpty()) {
            favoriteRows.sort(comparator);
            favoriteRows.addAll(sorted);
            sorted = favoriteRows;
        }

        List<CatalogRow> rows;
        if (catalogFrozen && !catalogEntries.isEmpty() && catalogKeys.size() == catalogEntries.size()) {
            // Keep the previous order; vanished items stay as 0; new items go at the end.
            rows = new ArrayList<>(sorted.size());
            for (int i = 0; i < catalogEntries.size(); i++) {
                VaultStorage.StackKey oldKey = catalogKeys.get(i);
                CatalogRow now = current.remove(oldKey);
                VaultCatalogEntry oldEntry = catalogEntries.get(i);
                rows.add(now != null ? now :
                        new CatalogRow(oldKey, new VaultCatalogEntry(oldEntry.stack(), 0, oldEntry.favorite()),
                                null));
            }
            for (CatalogRow added : sorted) {
                if (current.containsKey(added.key())) rows.add(added);
            }
        } else {
            rows = sorted;
        }

        List<VaultCatalogEntry> entries = new ArrayList<>(rows.size());
        List<VaultStorage.StackKey> keys = new ArrayList<>(rows.size());
        Map<VaultStorage.StackKey, Integer> index = new HashMap<>(rows.size() * 2);
        for (CatalogRow row : rows) {
            index.put(row.key(), keys.size());
            entries.add(row.entry());
            keys.add(row.key());
        }
        catalogEntries = List.copyOf(entries);
        catalogKeys = List.copyOf(keys);
        catalogIndex = index;
        catalogKeysVersion = storage.getKeysVersion();
        catalogSeq = storage.getChangeSeq();
    }

    public void handleCatalogClick(ServerPlayer player, int entryIndex, Item expected, int button,
                                   boolean shiftDown) {
        if (!(vaultHandler instanceof VaultStorage storage)) return;
        if (button < 0 || button > 1) return;

        List<VaultCatalogEntry> entries = getCatalogEntries(storage);
        VaultStorage.StackKey key = null;
        if (entryIndex >= 0 && entryIndex < entries.size()) {
            if (entries.get(entryIndex).stack().getItem() == expected) {
                key = catalogKeys.get(entryIndex);
            } else if (expected != Items.AIR) {
                return;
            }
        } else if (expected != Items.AIR) {
            return;
        }
        if (key != null && storage.getCount(key) <= 0) key = null;

        if (machine != null) machine.beginBatch();
        try {
            ItemStack carried = getCarried();
            if (shiftDown && key != null) {
                moveCatalogStackToInventory(player, storage, key);
            } else if (!carried.isEmpty() && (key == null || !key.matches(carried))) {
                insertCarried(storage, carried, button == 1 ? 1 : carried.getCount());
            } else if (key != null) {
                extractToCursor(storage, key, button == 1);
            } else if (!carried.isEmpty()) {
                insertCarried(storage, carried, button == 1 ? 1 : carried.getCount());
            }
        } finally {
            if (machine != null) machine.endBatch();
        }
        broadcastChanges();
    }

    private void moveCatalogStackToInventory(ServerPlayer player, VaultStorage storage, VaultStorage.StackKey key) {
        ItemStack template = key.createStack();
        int capacity = computePlayerCapacity(template);
        int amount = Math.min(capacity, template.getMaxStackSize());
        ItemStack extracted = storage.extract(key, amount, false);
        if (extracted.isEmpty()) return;

        player.getInventory().add(extracted);
        if (!extracted.isEmpty()) storage.insert(extracted, false);
    }

    private void extractToCursor(VaultStorage storage, VaultStorage.StackKey key, boolean single) {
        ItemStack carried = getCarried();
        int capacity = carried.isEmpty() ? key.maxStackSize() : carried.getMaxStackSize() - carried.getCount();
        if (capacity <= 0) return;

        int amount;
        if (single && carried.isEmpty()) {
            amount = (int) Math.min((storage.getCount(key) + 1) / 2, capacity);
        } else {
            amount = single ? 1 : capacity;
        }

        ItemStack extracted = storage.extract(key, amount, false);
        if (extracted.isEmpty()) return;
        if (carried.isEmpty()) {
            setCarried(extracted);
        } else {
            carried.grow(extracted.getCount());
            setCarried(carried);
        }
    }

    private void insertCarried(VaultStorage storage, ItemStack carried, int amount) {
        ItemStack offered = carried.copyWithCount(Math.min(amount, carried.getCount()));
        ItemStack remainder = storage.insert(offered, false);
        int inserted = offered.getCount() - remainder.getCount();
        if (inserted <= 0) return;
        carried.shrink(inserted);
        setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
    }

    private int computePlayerCapacity(ItemStack template) {
        int capacity = 0;
        for (int index = playerSlotsStart; index < craftingSlotsStart; index++) {
            Slot slot = slots.get(index);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) {
                capacity += Math.min(slot.getMaxStackSize(), template.getMaxStackSize());
            } else if (ItemStack.isSameItemSameTags(stack, template)) {
                capacity += Math.min(slot.getMaxStackSize(), stack.getMaxStackSize()) - stack.getCount();
            }
        }
        return capacity;
    }

    public void setEmiSync(boolean enabled, ServerPlayer player) {
        emiSent.clear();
        emiLastMod = -1;
        emiNextTick = 0;
        emiPlayer = enabled ? player : null;
        if (enabled) syncEmiInventory(true);
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (playerInventory.player instanceof ServerPlayer viewer) {
            long now = viewer.level().getGameTime();
            if (countResortPending && now >= nextCountResortTick) {
                catalogDirty = true;
                catalogSendPending = true;
            }
            if (catalogSendPending && now >= catalogNextSendTick) transmitCatalogPage(viewer, false);
        }
        if (emiPlayer != null && vaultHandler instanceof VaultStorage storage &&
                storage.getModCount() != emiLastMod) {
            long now = emiPlayer.level().getGameTime();
            if (now >= emiNextTick) {
                emiNextTick = now + EMI_SYNC_INTERVAL_TICKS;
                syncEmiInventory(false);
            }
        }
    }

    private void syncEmiInventory(boolean reset) {
        ServerPlayer target = emiPlayer;
        if (target == null || !(vaultHandler instanceof VaultStorage storage)) return;
        if (reset) emiEpoch = EMI_EPOCHS.incrementAndGet();

        List<SPacketVaultInventory.Entry> changes = new ArrayList<>();
        // Normally only the keys changed since the last sync are checked; a reset or a lost history rescans.
        boolean incremental = !reset && storage.forEachChangeSince(emiSeq, (key, count) -> {
            Long sent = emiSent.get(key);
            if ((sent == null ? 0L : sent.longValue()) != count.longValue()) {
                changes.add(new SPacketVaultInventory.Entry(key, count));
            }
        });
        if (!incremental) {
            storage.forEachCount((key, count) -> {
                Long sent = emiSent.get(key);
                if (sent == null || sent.longValue() != count.longValue()) {
                    changes.add(new SPacketVaultInventory.Entry(key, count));
                }
            });
            for (VaultStorage.StackKey key : emiSent.keySet()) {
                if (storage.getCount(key) <= 0) changes.add(new SPacketVaultInventory.Entry(key, 0));
            }
        }
        emiSeq = storage.getChangeSeq();
        for (SPacketVaultInventory.Entry change : changes) {
            if (change.count() <= 0) emiSent.remove(change.key());
            else emiSent.put(change.key(), change.count());
        }
        emiLastMod = storage.getModCount();

        if (changes.isEmpty() && !reset) return;
        for (SPacketVaultInventory packet : SPacketVaultInventory.split(containerId, emiEpoch, reset, changes)) {
            VaultNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> target), packet);
        }
    }

    public void refreshCraftingResult() {
        updateCraftingResult();
        broadcastChanges();
    }

    public void beginCraftingGridBulkUpdate() {
        suppressCraftingResultUpdates = true;
    }

    public void endCraftingGridBulkUpdate() {
        suppressCraftingResultUpdates = false;
        lastGridHash = gridHash();
        updateCraftingResult();
        if (!deferCraftingBroadcasts) broadcastChanges();
    }

    @Override
    public void slotsChanged(Container container) {
        if (container != craftingGrid || suppressCraftingResultUpdates) return;
        int hash = gridHash();
        if (hash != lastGridHash) {
            lastGridHash = hash;
            updateCraftingResult();
        }
    }

    private int gridHash() {
        int hash = 1;
        for (int slot = 0; slot < craftingGrid.getContainerSize(); slot++) {
            ItemStack stack = craftingGrid.getItem(slot);
            hash = 31 * hash + (stack.isEmpty() ? 0 : BuiltInRegistries.ITEM.getId(stack.getItem()));
            hash = 31 * hash + stack.getCount();
            hash = 31 * hash + stack.getDamageValue();
            hash = 31 * hash + Objects.hashCode(stack.getTag());
        }
        return hash;
    }

    private void updateCraftingResult() {
        Level level = playerInventory.player.level();
        CraftingRecipe recipe;
        CraftingRecipe cached = cachedRecipe;
        if (cached != null && level.getRecipeManager().byKey(cached.getId()).orElse(null) == cached &&
                cached.matches(craftingGrid, level)) {
            recipe = cached;
        } else {
            recipe = level.getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, craftingGrid, level)
                    .orElse(null);
            if (recipe != null) cachedRecipe = recipe;
        }
        craftingResult.setRecipeUsed(recipe);
        craftingResult.setItem(0,
                recipe == null ? ItemStack.EMPTY : recipe.assemble(craftingGrid, level.registryAccess()));
    }

    private void snapshotGridIngredients() {
        for (int slot = 0; slot < craftingGrid.getContainerSize(); slot++) {
            ItemStack stack = craftingGrid.getItem(slot);
            lastGridIngredients[slot] = stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        }
    }

    private void predictRefill() {
        for (int slot = 0; slot < craftingGrid.getContainerSize(); slot++) {
            ItemStack needed = lastGridIngredients[slot];
            if (needed == null || needed.isEmpty() || !vaultSupplied[slot]) continue;
            if (!craftingGrid.getItem(slot).isEmpty()) continue;
            craftingGrid.setItem(slot, needed.copyWithCount(1));
        }
    }

    @Override
    public void setItem(int slotId, int stateId, ItemStack stack) {
        super.setItem(slotId, stateId, stack);
        int gridSlot = slotId - craftingSlotsStart;
        if (gridSlot >= 0 && gridSlot < vaultSupplied.length && playerInventory.player.level().isClientSide) {
            vaultSupplied[gridSlot] = !stack.isEmpty();
        }
    }

    private void refillGridFromVault() {
        if (playerInventory.player.level().isClientSide) {
            predictRefill();
            return;
        }
        for (int slot = 0; slot < craftingGrid.getContainerSize(); slot++) {
            ItemStack needed = lastGridIngredients[slot];
            if (needed == null || needed.isEmpty() || !craftingGrid.getItem(slot).isEmpty()) continue;

            if (vaultHandler instanceof VaultStorage storage) {
                // Reuse the key between crafts so the shift-click loop copies no NBT for lookups.
                VaultStorage.StackKey key = refillKeys[slot];
                if (key == null || !key.matches(needed)) refillKeys[slot] = key = VaultStorage.StackKey.of(needed);
                ItemStack extracted = storage.extract(key, 1, false);
                if (!extracted.isEmpty()) craftingGrid.setItem(slot, extracted);
                continue;
            }

            for (int vaultSlot = 0; vaultSlot < vaultHandler.getSlots(); vaultSlot++) {
                ItemStack stored = vaultHandler.getStackInSlot(vaultSlot);
                if (!ItemStack.isSameItemSameTags(stored, needed)) continue;
                ItemStack extracted = vaultHandler.extractItem(vaultSlot, 1, false);
                if (!extracted.isEmpty()) {
                    craftingGrid.setItem(slot, extracted);
                    break;
                }
            }
        }
    }

    private void applyCraftingToolDamageToGrid(Player player) {
        for (int slot = 0; slot < craftingGrid.getContainerSize(); slot++) {
            ItemStack before = lastGridIngredients[slot];
            if (!isCraftingToolLike(before)) continue;

            ItemStack after = craftingGrid.getItem(slot);
            if (!after.isEmpty() && !ItemStack.isSameItemSameTags(before, after)) continue;

            ItemStack damaged = after.isEmpty() ? before.copyWithCount(1) : after.copyWithCount(1);
            damageCraftingTool(damaged, player);
            craftingGrid.setItem(slot, damaged.isEmpty() ? ItemStack.EMPTY : damaged);
        }
    }

    private ItemStack insertIntoVault(ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        if (vaultHandler instanceof VaultStorage storage) return storage.insert(stack, false);
        if (!(vaultHandler instanceof ItemStackHandler handler)) return stack;

        ItemStack remainder = stack;
        for (int slot = 0; slot < handler.getSlots() && !remainder.isEmpty(); slot++) {
            remainder = handler.insertItem(slot, remainder, false);
        }
        return remainder;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (player.level().isClientSide || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;

        ItemStack source = slot.getItem();
        ItemStack original = source.copy();
        if (index == craftingOutputStart) {
            if (machine != null) machine.beginBatch();
            deferCraftingBroadcasts = true;
            try {
                int outputPerCraft = original.getCount();
                int maxCrafts = original.getMaxStackSize() / outputPerCraft;
                for (int craft = 0; craft < maxCrafts; craft++) {
                    source = slot.getItem();
                    if (source.isEmpty() || !ItemStack.isSameItemSameTags(source, original)) break;
                    if (computePlayerCapacity(original) < outputPerCraft) break;

                    ItemStack crafted = source.copy();
                    if (!moveItemStackTo(source, playerSlotsStart, craftingSlotsStart, true)) break;
                    slot.onQuickCraft(source, crafted);
                    if (source.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
                    else slot.setChanged();
                    if (source.getCount() == crafted.getCount()) break;
                    slot.onTake(player, source);
                    if (!source.isEmpty()) player.drop(source, false);
                }
            } finally {
                deferCraftingBroadcasts = false;
                broadcastChanges();
                if (machine != null) machine.endBatch();
            }
            return ItemStack.EMPTY;
        }

        if (machine != null) machine.beginBatch();
        try {
            ItemStack remaining;
            if (index >= craftingSlotsStart && index < craftingOutputStart) {
                remaining = insertIntoVault(source.copy());
                if (!remaining.isEmpty()) moveItemStackTo(remaining, playerSlotsStart, craftingSlotsStart, true);
            } else if (index >= playerSlotsStart && index < craftingSlotsStart) {
                remaining = insertIntoVault(source.copy());
                if (!remaining.isEmpty()) moveItemStackTo(remaining, craftingSlotsStart, craftingOutputStart, false);
            } else {
                return ItemStack.EMPTY;
            }

            int moved = original.getCount() - remaining.getCount();
            if (moved <= 0) return ItemStack.EMPTY;
            int left = source.getCount() - moved;
            slot.set(left > 0 ? source.copyWithCount(left) : ItemStack.EMPTY);
            slot.setChanged();
            slot.onTake(player, original.copyWithCount(moved));
            return original;
        } finally {
            if (machine != null) machine.endBatch();
        }
    }

    @Override
    public void removed(Player player) {
        emiPlayer = null;
        catalogSendPending = false;
        emiSent.clear();
        if (!player.level().isClientSide) {
            returnCraftingGrid(player);
            if (machine != null && player instanceof ServerPlayer serverPlayer) {
                machine.removeViewer(serverPlayer);
            }
        }
        super.removed(player);
    }

    private void returnCraftingGrid(Player player) {
        if (machine != null) machine.beginBatch();
        try {
            for (int slot = 0; slot < craftingGrid.getContainerSize(); slot++) {
                ItemStack stack = craftingGrid.removeItemNoUpdate(slot);
                if (stack.isEmpty()) continue;
                ItemStack remainder = insertIntoVault(stack);
                if (!remainder.isEmpty()) player.getInventory().placeItemBackInInventory(remainder);
            }
        } finally {
            if (machine != null) machine.endBatch();
        }
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != craftingResult && super.canTakeItemForPickAll(stack, slot);
    }

    private static final class LockedSlot extends Slot {

        private LockedSlot(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    private final class VaultCraftingResultSlot extends ResultSlot {

        private VaultCraftingResultSlot(Player player, CraftingContainer grid, ResultContainer result,
                                        int slot, int x, int y) {
            super(player, grid, result, slot, x, y);
        }

        @Override
        public void onTake(Player player, ItemStack stack) {
            snapshotGridIngredients();

            if (machine != null) machine.beginBatch();
            beginCraftingGridBulkUpdate();
            try {
                takeCraftedItem(player, stack);
                applyCraftingToolDamageToGrid(player);
                refillGridFromVault();
            } finally {
                endCraftingGridBulkUpdate();
                if (machine != null) machine.endBatch();
            }
        }

        private void takeCraftedItem(Player player, ItemStack stack) {
            checkTakeAchievements(stack);
            Level level = player.level();
            net.minecraftforge.common.ForgeHooks.setCraftingPlayer(player);
            NonNullList<ItemStack> remaining;
            try {
                CraftingRecipe recipe = cachedRecipe;
                remaining = recipe != null && recipe.matches(craftingGrid, level) ?
                        recipe.getRemainingItems(craftingGrid) :
                        level.getRecipeManager().getRemainingItemsFor(RecipeType.CRAFTING, craftingGrid, level);
            } finally {
                net.minecraftforge.common.ForgeHooks.setCraftingPlayer(null);
            }

            for (int i = 0; i < remaining.size(); i++) {
                ItemStack inGrid = craftingGrid.getItem(i);
                ItemStack leftover = remaining.get(i);
                if (!inGrid.isEmpty()) {
                    craftingGrid.removeItem(i, 1);
                    inGrid = craftingGrid.getItem(i);
                }
                if (leftover.isEmpty()) continue;

                if (inGrid.isEmpty()) {
                    craftingGrid.setItem(i, leftover);
                } else if (ItemStack.isSameItemSameTags(inGrid, leftover)) {
                    leftover.grow(inGrid.getCount());
                    craftingGrid.setItem(i, leftover);
                } else if (!player.getInventory().add(leftover)) {
                    player.drop(leftover, false);
                }
            }
        }
    }
}
