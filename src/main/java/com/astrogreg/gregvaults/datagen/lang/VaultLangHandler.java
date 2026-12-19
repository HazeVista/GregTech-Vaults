package com.astrogreg.gregvaults.datagen.lang;

import com.astrogreg.gregvaults.common.data.items.WirelessTerminalItem;
import com.tterrag.registrate.providers.RegistrateLangProvider;

@SuppressWarnings("all")
public class VaultLangHandler {

    public static void init(RegistrateLangProvider provider) {
        provider.add(WirelessTerminalItem.KEY_VAULT_TERMINAL_TITLE, "Vault Terminal");
        provider.add(WirelessTerminalItem.KEY_VAULT_NOT_FORMED, "The vault is not formed.");
        provider.add(WirelessTerminalItem.KEY_VAULT_LINKED, "Vault linked!");
        provider.add(WirelessTerminalItem.KEY_NOT_LINKED, "Terminal is not linked to any vault.");
        provider.add(WirelessTerminalItem.KEY_DIMENSION_NOT_FOUND, "Linked dimension not found.");
        provider.add(WirelessTerminalItem.KEY_DIFFERENT_DIMENSION, "Vault is in a different dimension.");
        provider.add(WirelessTerminalItem.KEY_VAULT_NOT_FOUND, "Vault not found at linked position.");
        provider.add(WirelessTerminalItem.KEY_OUT_OF_RANGE, "Out of range (%d/%d blocks).");
        provider.add(WirelessTerminalItem.KEY_TOOLTIP_LINKED, "Linked");
        provider.add(WirelessTerminalItem.KEY_TOOLTIP_NOT_LINKED, "Not linked");
        provider.add(WirelessTerminalItem.KEY_TOOLTIP_HOW_TO_LINK, "Shift + right-click on vault to link");
        provider.add(WirelessTerminalItem.KEY_TOOLTIP_RANGE, "Range: %s blocks");
        provider.add(WirelessTerminalItem.KEY_TOOLTIP_EMITTER, "Emitter: %s");
        provider.add(WirelessTerminalItem.KEY_WIRELESS_DISABLED,
                "Wireless terminals are disabled for this Vault tier.");
        provider.add("tooltip.gregtechvaults.vault_interface",
                "§7Allows external systems to view and interact with stored items.");
        provider.add("tooltip.gregtechvaults.base_slots", "§aBase Slots: %d");
        provider.add("tooltip.gregtechvaults.interface_limit", "§bMax Interfaces: %d");
        provider.add("tooltip.gregtechvaults.wireless_enabled", "Wireless Terminal: §aEnabled");
        provider.add("tooltip.gregtechvaults.wireless_disabled_tooltip", "Wireless Terminal: §4Disabled");
        provider.add("tooltip.gregtechvaults.vault_core_mk1", "§7Adds %d §7item slots to the vault.");
        provider.add("tooltip.gregtechvaults.vault_core_mk2", "§7Adds %d §7item slots to the vault.");
        provider.add("tooltip.gregtechvaults.vault_core_mk3", "§7Adds %d §7item slots to the vault.");
        provider.add("key.categories.gregtechvaults", "GregTech Vaults");
        provider.add("key.gregtechvaults.open_terminal", "Open Wireless Vault Terminal");
        provider.add("key.gregtechvaults.favorite", "Favorite Hovered Vault Item");
        provider.add("gui.gregtechvaults.sort.mode.name", "Name");
        provider.add("gui.gregtechvaults.sort.mode.count", "Qty");
        provider.add("gui.gregtechvaults.sort.inverse", "inverse");
        provider.add("gui.gregtechvaults.sort.title", "Sort: %s");
        provider.add("gui.gregtechvaults.sort.title.inverse", "Sort: %s (%s)");
        provider.add("gui.gregtechvaults.sort.hint", "Click to change mode.");
        provider.add("gui.gregtechvaults.sync.label", "SYNC");
        provider.add("gui.gregtechvaults.sync.title", "EMI search sync: %s");
        provider.add("gui.gregtechvaults.sync.on", "On");
        provider.add("gui.gregtechvaults.sync.off", "Off");
        provider.add("gui.gregtechvaults.sync.desc.search", "Keeps the vault search bar in sync with EMI");
        provider.add("gui.gregtechvaults.grid.rotate.title", "Rotate Grid");
        provider.add("gui.gregtechvaults.grid.balance.title", "Balance Grid");
        provider.add("gui.gregtechvaults.grid.clear.title", "Clear Grid");
        provider.add("config.jade.plugin_gregtechvaults.vault_info", "Vaults Information");
        provider.add("tooltip.gregtechvaults.jade.total_slots", "%s Total Slots");
        provider.add("tooltip.gregtechvaults.jade.available_slots", "%s Available Slots");
    }
}
