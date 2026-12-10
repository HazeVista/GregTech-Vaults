package com.astrogreg.gregvaults.common.data.multiblock;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.ICapabilityTrait;
import com.gregtechceu.gtceu.api.machine.trait.MachineTrait;

import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.astrogreg.gregvaults.common.data.storage.VaultStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Simple pass-through hatch: once part of a formed vault it exposes the vault's inventory
 * (insert + extract) on every side. No modes, no side config, no UI.
 */
public class VaultInterfacePart extends MultiblockPartMachine {

    protected static final ManagedFieldHolder MANAGED_FIELD_HOLDER = new ManagedFieldHolder(
            VaultInterfacePart.class, MultiblockPartMachine.MANAGED_FIELD_HOLDER);

    private final VaultItemHandlerTrait handlerTrait;

    public VaultInterfacePart(IMachineBlockEntity holder) {
        super(holder);
        this.handlerTrait = new VaultItemHandlerTrait(this);
    }

    @Override
    public ManagedFieldHolder getFieldHolder() {
        return MANAGED_FIELD_HOLDER;
    }

    @Override
    public boolean replacePartModelWhenFormed() {
        return isFormed();
    }

    @Override
    public void addedToController(IMultiController controller) {
        super.addedToController(controller);
        handlerTrait.updateHandler();
        notifyBlockUpdate();
    }

    @Override
    public void removedFromController(IMultiController controller) {
        super.removedFromController(controller);
        if (getControllers().isEmpty()) {
            handlerTrait.clearHandler();
        }
        notifyBlockUpdate();
    }

    /** Called by the vault after it resizes / replaces its storage. */
    public void refreshHandlerFromVault() {
        handlerTrait.updateHandler();
    }

    @Nullable
    private VaultMachine getVault() {
        return getControllers().stream()
                .filter(controller -> controller instanceof VaultMachine)
                .map(controller -> (VaultMachine) controller)
                .filter(VaultMachine::isFormed)
                .findFirst()
                .orElse(null);
    }

    public class VaultItemHandlerTrait extends MachineTrait implements ICapabilityTrait, IItemHandlerModifiable {

        protected static final ManagedFieldHolder MANAGED_FIELD_HOLDER = new ManagedFieldHolder(
                VaultItemHandlerTrait.class);

        @Nullable
        private VaultStorage delegate = null;

        public VaultItemHandlerTrait(VaultInterfacePart machine) {
            super(machine);
            this.capabilityValidator = side -> delegate != null && isFormed();
        }

        void updateHandler() {
            VaultMachine vault = getVault();
            delegate = vault != null ? vault.getItemHandler() : null;
        }

        void clearHandler() {
            delegate = null;
        }

        @Override
        public IO getCapabilityIO() {
            return IO.BOTH;
        }

        @Override
        public ManagedFieldHolder getFieldHolder() {
            return MANAGED_FIELD_HOLDER;
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            if (delegate != null) delegate.setStackInSlot(slot, stack);
        }

        @Override
        public int getSlots() {
            return delegate != null ? delegate.getSlots() : 0;
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return delegate != null ? delegate.getStackInSlot(slot) : ItemStack.EMPTY;
        }

        /**
         * The vault is a catalog style storage so insertion ignores the
         * slot index and goes through the vault's own insert
         */
        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (delegate == null || stack.isEmpty()) return stack;
            return delegate.insert(stack, simulate); // insert never modifies its argument
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return delegate != null ? delegate.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return delegate != null ? delegate.getSlotLimit(slot) : 0;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return delegate != null;
        }
    }
}
