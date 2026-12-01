package de.f4ked.data_center_addon.core;

import de.f4ked.data_center_addon.Data_center_addon;
import net.neoforged.fml.ModList;

/** The add-on's network protocol. */
public final class AddonNetwork {
    /**
     * The add-on's version: payloads change with most releases, so server and client must match exactly
     * (a mismatch is refused at login).
     */
    public static final String VERSION = ModList.get().getModContainerById(Data_center_addon.MODID)
            .map(c -> c.getModInfo().getVersion().toString()).orElse("0");

    private AddonNetwork() {
    }
}
