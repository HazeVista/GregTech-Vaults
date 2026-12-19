package com.astrogreg.gregvaults.common.data.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraftforge.fml.ModList;

import com.astrogreg.gregvaults.GregTechVaults;
import com.astrogreg.gregvaults.integration.emi.VaultEmiPlugin;
import com.astrogreg.gregvaults.integration.jei.VaultJeiPlugin;
import com.astrogreg.gregvaults.network.CPacketVaultAction;
import com.astrogreg.gregvaults.network.CPacketVaultCatalogClick;
import com.astrogreg.gregvaults.network.VaultNetwork;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@SuppressWarnings("all")
public abstract class AbstractVaultScreen<T extends AbstractVaultMenu> extends AbstractContainerScreen<T> {

    protected static final ResourceLocation TEXTURE = new ResourceLocation("minecraft",
            "textures/gui/container/generic_54.png");
    protected static final ResourceLocation ARROW_TEXTURE = new ResourceLocation(GregTechVaults.MOD_ID,
            "textures/gui/overlay/crafting_table.png");
    protected static final ResourceLocation A_FIRST_TEXTURE = new ResourceLocation(GregTechVaults.MOD_ID,
            "textures/gui/overlay/a_first.png");
    protected static final ResourceLocation Z_FIRST_TEXTURE = new ResourceLocation(GregTechVaults.MOD_ID,
            "textures/gui/overlay/z_first.png");
    protected static final ResourceLocation HIGHEST_TEXTURE = new ResourceLocation(GregTechVaults.MOD_ID,
            "textures/gui/overlay/highest_first.png");
    protected static final ResourceLocation LOWEST_TEXTURE = new ResourceLocation(GregTechVaults.MOD_ID,
            "textures/gui/overlay/lowest_first.png");
    protected static final ResourceLocation SYNC_ON = new ResourceLocation(GregTechVaults.MOD_ID,
            "textures/gui/overlay/sync_on.png");
    protected static final ResourceLocation SYNC_OFF = new ResourceLocation(GregTechVaults.MOD_ID,
            "textures/gui/overlay/sync_off.png");

    protected static final int TEX_W = 176;
    protected static final int TEX_TOP_H = 17;
    protected static final int TEX_ROW_H = 18;
    protected static final int TEX_PLAYER_V = 125;
    protected static final int TEX_PLAYER_H = 96;
    static final int VAULT_EDGE_SIZE = 3;
    static final int VAULT_PANEL_COLOR = 0xFFC6C6C6;
    static final int VAULT_EDGE_OUTLINE_COLOR = 0xFF000000;
    static final int VAULT_EDGE_LIGHT_COLOR = 0xFFFFFFFE;
    static final int VAULT_EDGE_DARK_COLOR = 0xFF4F4F4F;

    private static final boolean AUTO_FOCUS_SEARCH = false;
    private static final int SEARCH_X = 44;
    private static final int SEARCH_Y = 4;
    private static final int SEARCH_W = TEX_W - SEARCH_X - AbstractVaultMenu.SLOTS_X;
    private static final int SEARCH_H = 12;
    private static final int C_SEARCH_EDGE_DARK = 0xFF555555;
    private static final int C_SEARCH_EDGE_LIGHT = 0xFFFFFFFF;
    private static final int C_SEARCH_NORMAL = 0xFF606060;
    private static final int C_SEARCH_FOCUSED = 0xFFA8A8A8;
    private static final int SCROLLBAR_WIDTH = 13;
    private static final int SCROLLBAR_TOP_MARGIN = 4;
    private static final int SCROLLBAR_BOTTOM_MARGIN = 4;
    private static final int BTN_W = 32;
    private static final int BTN_H = 12;
    private static final int BTN_GAP = 2;
    private static final int BTN_REL_X = -(BTN_W + 2);
    private static final int SORT_BTN_REL_Y = 3;
    private static final int SYNC_BTN_REL_Y = SORT_BTN_REL_Y + BTN_H + BTN_GAP;
    private static final int C_SYNC_ON = 0xFF1E7A1E;
    private static final int C_SYNC_OFF = 0xFF808080;
    private static final ResourceLocation GRID_ICONS_TEXTURE = new ResourceLocation(GregTechVaults.MOD_ID,
            "textures/gui/overlay/crafting_button_icons.png");
    private static final int GRID_BTN_SIZE = 16;
    private static final int GRID_BTN_GAP = 3;
    private static final int GRID_BTN_SLOT_GAP = 2;
    private static final int GRID_ICON_SIZE = 12;
    private static final int GRID_ICON_SHEET_W = 3 * GRID_ICON_SIZE;
    private static final int GRID_ICON_SHEET_H = 2 * GRID_ICON_SIZE;

    private static final int[] STAR_ROWS = { 0b00100, 0b11111, 0b01110, 0b01010, 0b10001 };
    private static final int C_STAR = 0xFFFFD83A;
    private static final int C_STAR_SHADOW = 0xB0000000;

    private int lastMouseX;
    private int lastMouseY;
    protected final int visibleRows;
    private final VaultScrollbar scrollbar;
    protected EditBox searchBox;
    private VaultButton sortButton;
    private VaultButton syncButton;
    private final VaultButton[] gridButtons = new VaultButton[CPacketCraftingGridAction.Action.VALUES.length];
    private final VaultEmiSearchSync emiSearchSync = new VaultEmiSearchSync();
    private VaultSortMode currentSortMode = VaultSortMode.NAME;
    private boolean currentSortReversed;
    private boolean freezeSent;
    private boolean syncEnabled;

    private static final int SEARCH_DEBOUNCE_TICKS = 3;
    private static final int SCROLL_MIN_INTERVAL_TICKS = 2;
    private String pendingSearch;
    private int searchDelay;
    private int pendingScroll = -1;
    private int scrollCooldown;
    private boolean suppressScrollQueue;
    private static final int SCROLL_ECHO_TIMEOUT_TICKS = 20;
    private int awaitingScroll = -1;
    private int awaitingTicks;
    private int lastRequestedRow;

    protected AbstractVaultScreen(T menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.visibleRows = menu.visibleRows;
        this.scrollbar = new VaultScrollbar(visibleRows * TEX_ROW_H, TEX_ROW_H, this::maxScroll,
                this::onScrollbarMoved);
        this.imageWidth = TEX_W;
        this.imageHeight = menu.hotbarY + AbstractVaultMenu.SLOT_SIZE + 4;
    }

    private static String formatCount(long count) {
        if (count < 10_000L) return Long.toString(count);
        if (count < 1_000_000L) return (count / 1_000L) + "k";
        if (count < 1_000_000_000L) return (count / 1_000_000L) + "m";
        return (count / 1_000_000_000L) + "b";
    }

    @Override
    protected void init() {
        super.init();
        scrollbar.setBounds(leftPos + TEX_W, topPos + TEX_TOP_H + SCROLLBAR_TOP_MARGIN,
                SCROLLBAR_WIDTH,
                visibleRows * TEX_ROW_H - SCROLLBAR_TOP_MARGIN - SCROLLBAR_BOTTOM_MARGIN);

        searchBox = new EditBox(font, leftPos + SEARCH_X + 3, topPos + SEARCH_Y + 2,
                SEARCH_W - 6, SEARCH_H - 4, Component.empty());
        searchBox.setMaxLength(64);
        searchBox.setHint(Component.literal("Search..."));
        searchBox.setBordered(false);
        searchBox.setTextColor(0xFFFFFF);
        searchBox.setResponder(query -> {
            resetScrollbar(); // the server also resets the scroll on a search change
            pendingSearch = query;
            searchDelay = SEARCH_DEBOUNCE_TICKS;
        });
        searchBox.setResponder(query -> {
            if (syncEnabled) {
                if (ModList.get().isLoaded("emi")) {
                    String current = VaultEmiPlugin.getEmiText();
                    if (current != null && !current.equals(query)) VaultEmiPlugin.setEmiText(query);
                } else if (ModList.get().isLoaded("jei")) {
                    String current = VaultJeiPlugin.getJeiText();
                    if (current != null && !current.equals(query)) VaultJeiPlugin.setJeiText(query);
                }
            }
        });
        addRenderableWidget(searchBox);

        sortButton = new VaultButton(BTN_W, BTN_H);
        sortButton.setPosition(leftPos + BTN_REL_X, topPos + SORT_BTN_REL_Y);
        syncButton = new VaultButton(BTN_W, BTN_H);
        syncButton.setPosition(leftPos + BTN_REL_X, topPos + SYNC_BTN_REL_Y);
        for (int i = 0; i < gridButtons.length; i++) {
            gridButtons[i] = new VaultButton(GRID_BTN_SIZE, GRID_BTN_SIZE);
            gridButtons[i].setPosition(gridButtonX(), gridButtonY(i));
        }

        VaultScreenState.State state = VaultScreenState.get();
        currentSortMode = state.sortMode;
        currentSortReversed = state.sortReversed;

        if (state.sortMode != VaultSortMode.NAME || state.sortReversed) {
            VaultNetwork.CHANNEL.sendToServer(CPacketVaultAction.sort(state.sortMode, state.sortReversed));
        }
        if (state.searchQuery != null && !state.searchQuery.isEmpty()) {
            searchBox.setValue(state.searchQuery);
        }
        if (AUTO_FOCUS_SEARCH) setInitialFocus(searchBox);
        syncEnabled = state.syncEnabled;
        onInit();
    }

    private @NotNull List<IconButton> createButtons() {
        List<IconButton> buttons = new ArrayList<>();
        buttons.add(new IconButton(BTN_X_OFFSET, 3,
                Component.literal("Sort: Name"), () -> {
                    nameSortReversed = !nameSortReversed;
                    currentSortMode = VaultSortMode.NAME;
                    currentSortReversed = nameSortReversed;
                    resetScrollbar();
                    VaultNetwork.CHANNEL.sendToServer(
                            CPacketVaultAction.sort(VaultSortMode.NAME, nameSortReversed));
                }));
        buttons.add(new IconButton(BTN_X_OFFSET, 3 + BTN_SIZE + BTN_GAP,
                Component.literal("Sort: Amount"), () -> {
                    amountSortReversed = !amountSortReversed;
                    currentSortMode = VaultSortMode.COUNT;
                    currentSortReversed = amountSortReversed;
                    resetScrollbar();
                    VaultNetwork.CHANNEL.sendToServer(
                            CPacketVaultAction.sort(VaultSortMode.COUNT, amountSortReversed));
                }));
        buttons.add(new IconButton(BTN_X_OFFSET, 3 + (BTN_SIZE * 2) + (BTN_GAP * 2),
                Component.literal("Emi/Jei Search Bar Sync"), () -> {
                    syncEnabled = !syncEnabled;
                    if (syncEnabled) {
                        if (ModList.get().isLoaded("emi")) {
                            VaultEmiPlugin.setEmiText(searchBox.getValue());
                        } else if (syncEnabled && ModList.get().isLoaded("jei")) {
                            VaultJeiPlugin.setJeiText(searchBox.getValue());
                        }
                    }
                }));
        return buttons;
    }

    protected void onInit() {}

    protected void renderExtras(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}

    private static String sortModeKey(VaultSortMode mode) {
        return "gui.gregtechvaults.sort.mode." + mode.name().toLowerCase(Locale.ROOT);
    }

    private String sortLabel() {
        String name = Component.translatable(sortModeKey(currentSortMode)).getString();
        return currentSortReversed ? name + "*" : name;
    }

    private List<Component> sortTooltip() {
        Component mode = Component.translatable(sortModeKey(currentSortMode));
        Component title = currentSortReversed ?
                Component.translatable("gui.gregtechvaults.sort.title.inverse", mode,
                        Component.translatable("gui.gregtechvaults.sort.inverse")) :
                Component.translatable("gui.gregtechvaults.sort.title", mode);
        return List.of(title,
                Component.translatable("gui.gregtechvaults.sort.hint").withStyle(ChatFormatting.GRAY));
    }

    private List<Component> syncTooltip() {
        Component state = Component.translatable(ClientVaultInventory.isEmiSyncEnabled() ?
                "gui.gregtechvaults.sync.on" : "gui.gregtechvaults.sync.off");
        return List.of(Component.translatable("gui.gregtechvaults.sync.title", state),
                Component.translatable("gui.gregtechvaults.sync.desc.search").withStyle(ChatFormatting.GRAY));
    }

    private void cycleSort(int step) {
        int states = VaultSortMode.values().length * 2;
        int index = currentSortMode.ordinal() * 2 + (currentSortReversed ? 1 : 0);
        index = Math.floorMod(index + step, states);
        currentSortMode = VaultSortMode.values()[index / 2];
        currentSortReversed = index % 2 == 1;
        resetScrollbar();
        VaultNetwork.CHANNEL.sendToServer(CPacketVaultAction.sort(currentSortMode, currentSortReversed));
    }

    private void toggleEmiSync() {
        ClientVaultInventory.setEmiSyncEnabled(!ClientVaultInventory.isEmiSyncEnabled());
    }

    private void renderButtons(GuiGraphics graphics, int mouseX, int mouseY) {
        sortButton.render(graphics, font, mouseX, mouseY, sortLabel(), VaultButton.TEXT_COLOR);

        boolean sync = ClientVaultInventory.isEmiSyncEnabled();
        String syncLabel = Component.translatable("gui.gregtechvaults.sync.label").getString();
        syncButton.render(graphics, font, mouseX, mouseY, syncLabel, sync ? C_SYNC_ON : C_SYNC_OFF);
        renderGridButtons(graphics, mouseX, mouseY);
    }

    private void renderButtonTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        if (sortButton.renderTooltip(graphics, font, mouseX, mouseY, sortTooltip())) return;
        if (syncButton.renderTooltip(graphics, font, mouseX, mouseY, syncTooltip())) return;
        for (int i = 0; i < gridButtons.length; i++) {
            if (gridButtons[i].renderTooltip(graphics, font, mouseX, mouseY,
                    gridButtonTooltip(CPacketCraftingGridAction.Action.VALUES[i]))) {
                return;
            }
        }
    }

    // ---- Crafting grid buttons ----

    private int gridButtonX() {
        return leftPos + menu.craftGridX - 1 - GRID_BTN_SLOT_GAP - GRID_BTN_SIZE;
    }

    private int gridButtonY(int index) {
        return topPos + menu.craftGridY - 1 + index * (GRID_BTN_SIZE + GRID_BTN_GAP);
    }

    private void renderGridButtons(GuiGraphics graphics, int mouseX, int mouseY) {
        for (int i = 0; i < gridButtons.length; i++) {
            VaultButton button = gridButtons[i];
            button.render(graphics, font, mouseX, mouseY, "", VaultButton.TEXT_COLOR);
            int inset = (GRID_BTN_SIZE - GRID_ICON_SIZE) / 2 + (button.isPressed() ? 1 : 0);
            graphics.blit(GRID_ICONS_TEXTURE, gridButtonX() + inset, gridButtonY(i) + inset,
                    i * GRID_ICON_SIZE, hasShiftDown() ? GRID_ICON_SIZE : 0, GRID_ICON_SIZE, GRID_ICON_SIZE,
                    GRID_ICON_SHEET_W, GRID_ICON_SHEET_H);
        }
    }

    private List<Component> gridButtonTooltip(CPacketCraftingGridAction.Action action) {
        return List.of(Component.translatable("gui.gregtechvaults.grid." +
                action.name().toLowerCase(Locale.ROOT) + ".title"));
    }

    // scrolling
    protected int maxScroll() {
        return Math.max(0, menu.getTotalCatalogRows() - visibleRows) * TEX_ROW_H;
    }

    private int scrollPx() {
        return scrollbar.getScrollOffset();
    }

    public void syncScrollFromServer(int scrollRow) {
        if (pendingScroll >= 0) return; // the player has a newer scroll that is not sent yet
        if (awaitingScroll >= 0) {
            if (scrollRow != awaitingScroll) return; // reply to an older scroll
            awaitingScroll = -1;
        }
        if (scrollPx() / TEX_ROW_H != scrollRow && scrollbar.getTargetOffset() / TEX_ROW_H != scrollRow) {
            setScrollbarQuietly(scrollRow * TEX_ROW_H);
        }
    }

    private void resetScrollbar() {
        pendingScroll = -1;
        expectScrollRow(0);
        setScrollbarQuietly(0);
    }

    private void expectScrollRow(int row) {
        awaitingScroll = row;
        awaitingTicks = SCROLL_ECHO_TIMEOUT_TICKS;
    }

    private void setScrollbarQuietly(int px) {
        suppressScrollQueue = true;
        try {
            scrollbar.setScrollOffset(px);
            lastRequestedRow = scrollPx() / TEX_ROW_H;
        } finally {
            suppressScrollQueue = false;
        }
    }

    private void onScrollbarMoved(int px) {
        if (suppressScrollQueue) return;
        int row = px / TEX_ROW_H;
        if (row == lastRequestedRow) return;
        lastRequestedRow = row;
        pendingScroll = row;
        if (scrollCooldown <= 0) flushScroll();
    }

    private void flushScroll() {
        if (pendingScroll < 0) return;
        flushSearch(); // keep the order the player did things in
        int row = pendingScroll;
        pendingScroll = -1;
        scrollCooldown = SCROLL_MIN_INTERVAL_TICKS;
        expectScrollRow(row);
        VaultNetwork.CHANNEL.sendToServer(CPacketVaultAction.scroll(row));
    }

    private void flushSearch() {
        if (pendingSearch == null) return;
        String query = pendingSearch;
        pendingSearch = null;
        VaultNetwork.CHANNEL.sendToServer(CPacketVaultAction.search(query));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (scrollCooldown > 0) scrollCooldown--;
        if (awaitingScroll >= 0 && --awaitingTicks <= 0) awaitingScroll = -1; // server clamped or skipped it
        if (pendingScroll >= 0 && scrollCooldown <= 0) flushScroll();
        if (pendingSearch != null && --searchDelay <= 0) flushSearch();
        emiSearchSync.tick(searchBox, ClientVaultInventory.isEmiSyncEnabled());

        boolean shift = hasShiftDown();
        if (shift != freezeSent) {
            freezeSent = shift;
            VaultNetwork.CHANNEL.sendToServer(CPacketVaultAction.freeze(shift));
        }

        if (syncEnabled) {
            if (ModList.get().isLoaded("emi")) {
                String emiText = VaultEmiPlugin.getEmiText();
                if (emiText != null && !emiText.equals(searchBox.getValue())) {
                    searchBox.setValue(emiText);
                }
            } else if (ModList.get().isLoaded("jei")) {
                String jeiText = VaultJeiPlugin.getJeiText();
                if (jeiText != null && !jeiText.equals(searchBox.getValue())) {
                    searchBox.setValue(jeiText);
                }
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        scrollbar.animate();
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderCatalog(graphics, mouseX, mouseY);
        renderButtons(graphics, mouseX, mouseY);
        renderExtras(graphics, mouseX, mouseY, partialTick);

        renderButtonTooltips(graphics, mouseX, mouseY);
        renderTooltip(graphics, mouseX, mouseY);
        renderCatalogTooltip(graphics, mouseX, mouseY);
    }

    private void renderCatalog(GuiGraphics graphics, int mouseX, int mouseY) {
        int clipLeft = leftPos + AbstractVaultMenu.SLOTS_X - 1;
        int clipTop = topPos + AbstractVaultMenu.SLOTS_Y - 1;
        int clipRight = clipLeft + AbstractVaultMenu.COLS * TEX_ROW_H;
        int clipBottom = clipTop + visibleRows * TEX_ROW_H;

        graphics.enableScissor(clipLeft, clipTop, clipRight, clipBottom);
        try {
            int rowOffset = scrollPx() % TEX_ROW_H;
            for (int row = 0; row <= visibleRows; row++) {
                graphics.blit(TEXTURE, clipLeft, clipTop + row * TEX_ROW_H - rowOffset,
                        7, 17, AbstractVaultMenu.COLS * TEX_ROW_H, TEX_ROW_H);
            }

            List<VaultCatalogEntry> entries = menu.getCatalogPage();
            int hovered = catalogIndexAt(mouseX, mouseY);
            for (int index = 0; index < entries.size(); index++) {
                int x = cellX(index);
                int y = cellY(index);
                if (y >= clipBottom || y + 16 <= clipTop) continue;
                if (index == hovered) graphics.fill(x, y, x + 16, y + 16, 0x80FFFFFF);

                VaultCatalogEntry entry = entries.get(index);
                graphics.renderItem(entry.stack(), x, y);
                graphics.renderItemDecorations(font, entry.stack(), x, y, null);
                if (entry.count() != 1) renderCount(graphics, x, y, entry.count());
                if (entry.favorite()) renderFavoriteStar(graphics, x, y);
            }
        } finally {
            graphics.disableScissor();
        }

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 250);
        int edgeWidth = AbstractVaultMenu.COLS * TEX_ROW_H;
        graphics.blit(TEXTURE, clipLeft, clipTop, 7, 17, edgeWidth, 1);
        graphics.blit(TEXTURE, clipLeft, clipBottom - 1, 7, 17 + TEX_ROW_H - 1, edgeWidth, 1);
        graphics.pose().popPose();
    }

    // coords of a vault celle
    private int cellX(int index) {
        return leftPos + AbstractVaultMenu.SLOTS_X + index % AbstractVaultMenu.COLS * TEX_ROW_H;
    }

    private int cellY(int index) {
        int catalogRow = menu.getPageStartRow() + index / AbstractVaultMenu.COLS;
        return topPos + AbstractVaultMenu.SLOTS_Y + catalogRow * TEX_ROW_H - scrollPx();
    }

    private void renderFavoriteStar(GuiGraphics graphics, int x, int y) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        for (int pass = 0; pass < 2; pass++) {
            int offset = pass == 0 ? 1 : 0;
            int color = pass == 0 ? C_STAR_SHADOW : C_STAR;
            for (int row = 0; row < STAR_ROWS.length; row++) {
                for (int col = 0; col < 5; col++) {
                    if (((STAR_ROWS[row] >> (4 - col)) & 1) == 0) continue;
                    int px = x + col + offset;
                    int py = y + row + offset;
                    graphics.fill(px, py, px + 1, py + 1, color);
                }
            }
        }
        graphics.pose().popPose();
    }

    private void renderCount(GuiGraphics graphics, int x, int y, long count) {
        String text = formatCount(count);
        float scale = 0.5f;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 200);
        graphics.pose().scale(scale, scale, scale);
        int textX = (int) ((16f - font.width(text) * scale) / scale);
        int textY = (int) ((16f - 7f * scale) / scale);
        graphics.drawString(font, text, textX, textY, 0xFFFFFF, true);
        graphics.pose().popPose();
    }

    private void renderCatalogTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        int index = catalogIndexAt(mouseX, mouseY);
        if (index < 0 || index >= menu.getCatalogPage().size()) return;

        VaultCatalogEntry entry = menu.getCatalogPage().get(index);
        TooltipFlag flag = minecraft.options.advancedItemTooltips ? TooltipFlag.Default.ADVANCED :
                TooltipFlag.Default.NORMAL;
        List<Component> lines = new ArrayList<>(entry.stack().getTooltipLines(minecraft.player, flag));
        lines.add(1, Component.literal(Long.toString(entry.count())).withStyle(ChatFormatting.GRAY));
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private void renderButtonIcons(GuiGraphics graphics) {
        ResourceLocation[] icons = {
                nameSortReversed ? Z_FIRST_TEXTURE : A_FIRST_TEXTURE,
                amountSortReversed ? LOWEST_TEXTURE : HIGHEST_TEXTURE,
                syncEnabled ? SYNC_ON : SYNC_OFF
        };
        for (int index = 0; index < iconButtons.size(); index++) {
            IconButton button = iconButtons.get(index);
            graphics.blit(icons[index], buttonScreenX + button.relX(), buttonScreenY + button.relY(),
                    0, 0, BTN_SIZE, BTN_SIZE, BTN_SIZE, BTN_SIZE);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        int slotSize = AbstractVaultMenu.SLOT_SIZE;

        graphics.blit(TEXTURE, x, y, 0, 0, TEX_W, TEX_TOP_H);
        renderSearchBoxBackground(graphics, x + SEARCH_X, y + SEARCH_Y);
        for (int row = 0; row < visibleRows; row++) {
            graphics.blit(TEXTURE, x, y + TEX_TOP_H + row * TEX_ROW_H,
                    0, 17, TEX_W, TEX_ROW_H);
        }

        int craftSectionY = y + menu.craftSectionY;
        int craftSectionHeight = 4 * TEX_ROW_H;
        graphics.fill(x, craftSectionY, x + TEX_W, craftSectionY + craftSectionHeight, VAULT_PANEL_COLOR);
        graphics.fill(x, craftSectionY, x + 1, craftSectionY + craftSectionHeight,
                VAULT_EDGE_OUTLINE_COLOR);
        graphics.fill(x + 1, craftSectionY, x + VAULT_EDGE_SIZE, craftSectionY + craftSectionHeight,
                VAULT_EDGE_LIGHT_COLOR);
        graphics.fill(x + TEX_W - 1, craftSectionY, x + TEX_W,
                craftSectionY + craftSectionHeight, VAULT_EDGE_OUTLINE_COLOR);
        graphics.fill(x + TEX_W - VAULT_EDGE_SIZE, craftSectionY, x + TEX_W - 1,
                craftSectionY + craftSectionHeight, VAULT_EDGE_DARK_COLOR);

        int craftingY = y + menu.craftGridY;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                graphics.blit(TEXTURE, x + menu.craftGridX + col * slotSize - 1,
                        craftingY + row * slotSize - 1, 7, 17, slotSize, slotSize);
            }
        }
        graphics.blit(ARROW_TEXTURE, x + menu.craftGridX + 3 * slotSize + 1,
                craftingY + slotSize + (slotSize - 15) / 2,
                0, 0, 22, 15, 22, 15);
        graphics.blit(TEXTURE, x + menu.craftOutX - 1, y + menu.craftOutY - 1,
                7, 17, slotSize, slotSize);
        graphics.blit(TEXTURE, x, y + menu.playerY - 15, 0, TEX_PLAYER_V, TEX_W, TEX_PLAYER_H);
        scrollbar.render(graphics);
    }

    private void renderSearchBoxBackground(GuiGraphics graphics, int x, int y) {
        int fillColor = searchBox != null && searchBox.isFocused() ? C_SEARCH_FOCUSED : C_SEARCH_NORMAL;
        graphics.fill(x, y, x + SEARCH_W, y + SEARCH_H, C_SEARCH_EDGE_DARK);
        graphics.fill(x + 1, y + 1, x + SEARCH_W - 1, y + SEARCH_H - 1, fillColor);
        graphics.fill(x + SEARCH_W - 1, y + 1, x + SEARCH_W, y + SEARCH_H, C_SEARCH_EDGE_LIGHT);
        graphics.fill(x + 1, y + SEARCH_H - 1, x + SEARCH_W, y + SEARCH_H, C_SEARCH_EDGE_LIGHT);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (scrollbar.mouseDragged(mouseY, button)) return true;
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return scrollbar.mouseScrolled(delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (searchBox.isFocused() && !insideSearch(mouseX, mouseY)) {
            searchBox.setFocused(false);
            setFocused(null);
        }

        if (scrollbar.mouseClicked(mouseX, mouseY, button)) return true;

        if (button == 0) {
            if (sortButton.isHovered(mouseX, mouseY)) {
                sortButton.press();
                cycleSort(1);
                return true;
            }
            for (int i = 0; i < gridButtons.length; i++) {
                if (gridButtons[i].isHovered(mouseX, mouseY)) {
                    gridButtons[i].press();
                    VaultNetwork.CHANNEL.sendToServer(new CPacketCraftingGridAction(
                            CPacketCraftingGridAction.Action.VALUES[i], hasShiftDown()));
                    return true;
                }
            }
            if (syncButton.isHovered(mouseX, mouseY)) {
                syncButton.press();
                toggleEmiSync();
                return true;
            }
        }

        if (button == 0 || button == 1) {
            int catalogIndex = catalogIndexAt(mouseX, mouseY);
            if (catalogIndex >= 0) {
                List<VaultCatalogEntry> page = menu.getCatalogPage();
                boolean hasEntry = catalogIndex < page.size();
                if (hasEntry || !menu.getCarried().isEmpty()) {
                    int entryIndex = menu.getPageStartRow() * AbstractVaultMenu.COLS + catalogIndex;
                    Item expected = hasEntry ? page.get(catalogIndex).stack().getItem() : Items.AIR;
                    VaultNetwork.CHANNEL.sendToServer(
                            new CPacketVaultCatalogClick(entryIndex, expected, button, hasShiftDown()));
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (scrollbar.mouseReleased(button)) return true;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private boolean insideSearch(double mouseX, double mouseY) {
        int x = leftPos + SEARCH_X;
        int y = topPos + SEARCH_Y;
        return mouseX >= x && mouseX < x + SEARCH_W && mouseY >= y && mouseY < y + SEARCH_H;
    }

    private int catalogIndexAt(double mouseX, double mouseY) {
        int relativeX = (int) mouseX - leftPos - AbstractVaultMenu.SLOTS_X;
        int relativeY = (int) mouseY - topPos - AbstractVaultMenu.SLOTS_Y;
        if (relativeX < 0 || relativeY < 0 ||
                relativeX >= AbstractVaultMenu.COLS * TEX_ROW_H || relativeY >= visibleRows * TEX_ROW_H) {
            return -1;
        }
        int catalogRow = (relativeY + scrollPx()) / TEX_ROW_H;
        if (catalogRow < menu.getPageStartRow() || catalogRow >= menu.getPageEndRow()) return -1; // not loaded yet
        int pageRow = catalogRow - menu.getPageStartRow();
        return pageRow * AbstractVaultMenu.COLS + relativeX / TEX_ROW_H;
    }

    // recipe viewer hook stuff
    public VaultCatalogEntry getCatalogEntryAt(double mouseX, double mouseY) {
        int index = catalogIndexAt(mouseX, mouseY);
        if (index < 0) return null;
        List<VaultCatalogEntry> page = menu.getCatalogPage();
        return index < page.size() ? page.get(index) : null;
    }

    public Rect2i getCatalogCellArea(double mouseX, double mouseY) {
        int index = catalogIndexAt(mouseX, mouseY);
        if (index < 0) return null;
        return new Rect2i(cellX(index), cellY(index), 16, 16);
    }

    public boolean isSearchFocused() {
        return searchBox != null && searchBox.isFocused();
    }

    @Override
    public void onClose() {
        VaultScreenState.save(currentSortMode, currentSortReversed,
                searchBox != null ? searchBox.getValue() : "", syncEnabled);
        super.onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (searchBox.isFocused() && searchBox.canConsumeInput()) {
            searchBox.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        if (!isSearchFocused() && VaultKeyBindings.matchesFavorite(keyCode, scanCode)) {
            VaultCatalogEntry entry = getCatalogEntryAt(lastMouseX, lastMouseY);
            if (entry != null) {
                VaultNetwork.CHANNEL.sendToServer(CPacketVaultAction.favorite(entry.stack().getItem()));
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        if (searchBox.isFocused()) return searchBox.charTyped(character, modifiers);
        return super.charTyped(character, modifiers);
    }
}
