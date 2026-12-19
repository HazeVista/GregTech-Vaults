package com.astrogreg.gregvaults.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.IKeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import com.astrogreg.gregvaults.common.data.items.WirelessTerminalItem;
import com.astrogreg.gregvaults.common.data.screen.AbstractVaultScreen;
import com.astrogreg.gregvaults.network.CPacketOpenTerminal;
import com.astrogreg.gregvaults.network.VaultNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

@OnlyIn(Dist.CLIENT)
public class VaultKeyBindings {

    public static final KeyMapping OPEN_TERMINAL = new KeyMapping(
            "key.gregtechvaults.open_terminal",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_EQUAL,
            "key.categories.gregtechvaults");

    private static final IKeyConflictContext VAULT_SCREEN = new IKeyConflictContext() {

        @Override
        public boolean isActive() {
            return Minecraft.getInstance().screen instanceof AbstractVaultScreen;
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return this == other;
        }
    };

    public static final KeyMapping FAVORITE = new KeyMapping(
            "key.gregtechvaults.favorite",
            VAULT_SCREEN,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F,
            "key.categories.gregtechvaults");

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN_TERMINAL);
        event.register(FAVORITE);
    }

    public static boolean matchesFavorite(int keyCode, int scanCode) {
        return matches(FAVORITE, keyCode, scanCode);
    }

    private static boolean matches(KeyMapping mapping, int keyCode, int scanCode) {
        if (!mapping.matches(keyCode, scanCode) || !mapping.getKeyConflictContext().isActive()) return false;
        KeyModifier modifier = mapping.getKeyModifier();
        return modifier == KeyModifier.NONE || modifier.isActive(mapping.getKeyConflictContext());
    }

    public static class TickHandler {

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) return;

            while (OPEN_TERMINAL.consumeClick()) {
                findAndOpenTerminal(mc.player);
            }
        }

        private static void findAndOpenTerminal(Player player) {
            ItemStack mainHand = player.getMainHandItem();
            if (mainHand.getItem() instanceof WirelessTerminalItem) {
                VaultNetwork.CHANNEL.sendToServer(new CPacketOpenTerminal(player.getInventory().selected, false));
                return;
            }

            ItemStack offHand = player.getOffhandItem();
            if (offHand.getItem() instanceof WirelessTerminalItem) {
                VaultNetwork.CHANNEL.sendToServer(new CPacketOpenTerminal(-1, true));
                return;
            }

            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack stack = player.getInventory().getItem(i);
                if (stack.getItem() instanceof WirelessTerminalItem) {
                    boolean isOffhand = (i == 40);
                    int slot = isOffhand ? -1 : i;
                    VaultNetwork.CHANNEL.sendToServer(new CPacketOpenTerminal(slot, isOffhand));
                    return;
                }
            }
        }
    }
}
