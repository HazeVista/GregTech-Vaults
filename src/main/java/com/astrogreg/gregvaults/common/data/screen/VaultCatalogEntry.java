package com.astrogreg.gregvaults.common.data.screen;

import net.minecraft.world.item.ItemStack;

public record VaultCatalogEntry(ItemStack stack, long count, boolean favorite) {

    public VaultCatalogEntry {
        if (stack.getCount() != 1) stack = stack.copyWithCount(1);
        if (count < 0) throw new IllegalArgumentException("Count cannot be negative");
    }

    public VaultCatalogEntry(ItemStack stack, long count) {
        this(stack, count, false);
    }
}
