package de.f4ked.data_center_addon.client.industry;

import de.f4ked.data_center_addon.industry.market.MarketSnapshot;

/** The commodity market as last sent by the server (while a Sales Terminal is open). */
public final class ClientMarket {
    private static MarketSnapshot snapshot = MarketSnapshot.EMPTY;

    private ClientMarket() {
    }

    public static void receive(MarketSnapshot snapshot) {
        ClientMarket.snapshot = snapshot;
    }

    public static MarketSnapshot snapshot() {
        return snapshot;
    }
}
