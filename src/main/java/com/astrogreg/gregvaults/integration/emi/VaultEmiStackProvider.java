package com.astrogreg.gregvaults.integration.emi;

import com.astrogreg.gregvaults.common.data.screen.AbstractVaultScreen;
import com.astrogreg.gregvaults.common.data.screen.VaultCatalogEntry;
import dev.emi.emi.api.EmiStackProvider;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;

/** Generic over the screen class so addStackProvider(Class<T>, EmiStackProvider<T>) type-checks. */
public class VaultEmiStackProvider<T extends AbstractVaultScreen<?>> implements EmiStackProvider<T> {

    @Override
    public EmiStackInteraction getStackAt(T screen, int x, int y) {
        if (screen.isSearchFocused()) return EmiStackInteraction.EMPTY;

        VaultCatalogEntry entry = screen.getCatalogEntryAt(x, y);
        if (entry == null || entry.stack().isEmpty()) return EmiStackInteraction.EMPTY;
        return new EmiStackInteraction(EmiStack.of(entry.stack(), 1), null, false);
    }
}
