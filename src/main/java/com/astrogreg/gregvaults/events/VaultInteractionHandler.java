package com.astrogreg.gregvaults.events;

import com.gregtechceu.gtceu.api.item.IGTTool;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.astrogreg.gregvaults.GregTechVaults;
import com.astrogreg.gregvaults.common.data.multiblock.VaultMachine;

/**
 * Opens the UI when any block of a formed vault is r-clicked without sneaking
 * Ignores GT tools so that the player can still interact with the blocks with tools properly
 */
@Mod.EventBusSubscriber(modid = GregTechVaults.MOD_ID)
public final class VaultInteractionHandler {

    private VaultInteractionHandler() {}

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (event.getLevel().isClientSide) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.isShiftKeyDown() || player.isSpectator()) return;
        if (player.getMainHandItem().getItem() instanceof IGTTool) return;

        VaultMachine vault = VaultMachine.findFormedVault(event.getLevel(), event.getPos());
        if (vault == null) return;

        InteractionResult result = vault.openUi(player);
        if (result == InteractionResult.PASS) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
