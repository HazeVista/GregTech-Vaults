package com.astrogreg.gregvaults.integration.emi;

import com.astrogreg.gregvaults.common.data.screen.VaultScreen;
import com.astrogreg.gregvaults.common.data.screen.VaultTerminalScreen;
import com.astrogreg.gregvaults.common.registry.VaultRegistry;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;

@EmiEntrypoint
public class VaultEmiPlugin implements EmiPlugin {

    @Override
    public void register(EmiRegistry registry) {
        registry.addRecipeHandler(VaultRegistry.VAULT_MENU.get(), new VaultRecipeHandler<>());
        registry.addRecipeHandler(VaultRegistry.VAULT_TERMINAL_MENU.get(), new VaultRecipeHandler<>());

        registry.addStackProvider(VaultScreen.class, new VaultEmiStackProvider<>());
        registry.addStackProvider(VaultTerminalScreen.class, new VaultEmiStackProvider<>());
    }

    public static String getEmiText() {
        return EmiApi.getSearchText();
    }

    public static void setEmiText(String text) {
        EmiApi.setSearchText(text);
    }
}
