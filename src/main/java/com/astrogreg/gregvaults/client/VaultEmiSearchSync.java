package com.astrogreg.gregvaults.client;

import net.minecraft.client.gui.components.EditBox;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.lang.reflect.Field;

@OnlyIn(Dist.CLIENT)
public final class VaultEmiSearchSync {

    private static final String EMI_SCREEN_MANAGER = "dev.emi.emi.screen.EmiScreenManager";
    private static final String EMI_SEARCH_FIELD = "search";
    private static final String EMI_SEARCH = "dev.emi.emi.search.EmiSearch";
    private static final String EMI_NAMES_FIELD = "names";

    private static boolean resolved;
    private static Field searchField;
    private static Field namesField;

    private boolean linked;
    private String lastVault = "";
    private String lastEmi = "";

    public void reset() {
        linked = false;
    }

    public void tick(EditBox vaultBox, boolean enabled) {
        if (!enabled || vaultBox == null) {
            linked = false;
            return;
        }
        EditBox emiBox = emiSearchBox();
        if (emiBox == null || emiBox == vaultBox || !emiReady()) {
            linked = false;
            return;
        }

        String vault = vaultBox.getValue();
        String emi = emiBox.getValue();
        if (!linked) {
            linked = true;
            if (vault.isEmpty() && !emi.isEmpty()) pushToVault(vaultBox, emi);
            else pushToEmi(emiBox, vault);
            return;
        }
        if (!vault.equals(lastVault)) pushToEmi(emiBox, vault);
        else if (!emi.equals(lastEmi)) pushToVault(vaultBox, emi);
    }

    private void pushToEmi(EditBox emiBox, String text) {
        if (!emiBox.getValue().equals(text)) emiBox.setValue(text);
        lastVault = text;
        lastEmi = emiBox.getValue();
    }

    private void pushToVault(EditBox vaultBox, String text) {
        if (!vaultBox.getValue().equals(text)) vaultBox.setValue(text);
        lastEmi = text;
        lastVault = vaultBox.getValue();
    }

    // emi lookup
    private static void resolve() {
        if (resolved) return;
        resolved = true;
        try {
            searchField = Class.forName(EMI_SCREEN_MANAGER).getField(EMI_SEARCH_FIELD);
        } catch (ReflectiveOperationException | LinkageError ignored) {}
        try {
            namesField = Class.forName(EMI_SEARCH).getField(EMI_NAMES_FIELD);
        } catch (ReflectiveOperationException | LinkageError ignored) {}
    }

    private static boolean emiReady() {
        if (namesField == null) return true;
        try {
            return namesField.get(null) != null;
        } catch (IllegalAccessException | LinkageError ignored) {
            return true;
        }
    }

    private static EditBox emiSearchBox() {
        resolve();
        if (searchField == null) return null;
        try {
            return searchField.get(null) instanceof EditBox box ? box : null;
        } catch (IllegalAccessException | LinkageError ignored) {
            return null;
        }
    }
}
