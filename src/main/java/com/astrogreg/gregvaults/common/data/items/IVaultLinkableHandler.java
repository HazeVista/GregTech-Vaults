package com.astrogreg.gregvaults.common.data.items;

import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;

public interface IVaultLinkableHandler {

    boolean canLink(ItemStack stack);

    void link(ItemStack stack, GlobalPos pos);

    void unlink(ItemStack stack);
}
