package com.astrogreg.gregvaults.common.data.screen;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import com.astrogreg.gregvaults.GregTechVaults;

import java.util.LinkedHashSet;
import java.util.Set;

public final class VaultFavorites {

    private static final String ROOT_KEY = GregTechVaults.MOD_ID;
    private static final String LIST_KEY = "favorites";

    private VaultFavorites() {}

    public static Set<Item> load(Player player) {
        Set<Item> items = new LinkedHashSet<>();
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        ListTag list = persisted.getCompound(ROOT_KEY).getList(LIST_KEY, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(list.getString(i));
            if (id == null) continue;
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item != null && item != Items.AIR) items.add(item);
        }
        return items;
    }

    public static void save(Player player, Set<Item> items) {
        ListTag list = new ListTag();
        for (Item item : items) {
            if (item == Items.AIR) continue;
            list.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(item).toString()));
        }

        CompoundTag data = player.getPersistentData();
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag root = persisted.getCompound(ROOT_KEY);
        root.put(LIST_KEY, list);
        persisted.put(ROOT_KEY, root);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
    }
}
