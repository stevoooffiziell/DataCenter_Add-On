package de.f4ked.data_center_addon.economy;

import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.client.ledger.LedgerClient;
import de.f4ked.data_center_addon.core.Accounts;
import de.f4ked.data_center_addon.core.AddonNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The statements for the history screen: the client asks (its key was pressed), the server answers with the
 * running month so far and the closed months.
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class LedgerPayloads {
    private LedgerPayloads() {
    }

    /**
     * What the history screen shows.
     *
     * @param current  the running month as it would close now
     * @param history  closed months, newest first
     * @param staff    staff of the next close at today's stage and machines, in cents
     * @param space    floor rent of the next close, in cents
     */
    public record View(Statement current, List<Statement> history, long staff, long space) {
        public static final View EMPTY = new View(new Statement(2000, 1, new long[Item.COUNT], 0, 0), List.of(), 0, 0);
    }

    private static void write(FriendlyByteBuf buf, Statement s) {
        buf.writeVarInt(s.year());
        buf.writeByte(s.month());
        buf.writeVarInt(Item.COUNT);
        for (long c : s.cents()) {
            buf.writeLong(c);
        }
        buf.writeLong(s.balance());
        buf.writeLong(s.debt());
    }

    private static Statement read(FriendlyByteBuf buf) {
        int year = buf.readVarInt();
        int month = buf.readByte();
        int n = buf.readVarInt();
        long[] cents = new long[Item.COUNT];
        for (int i = 0; i < n; i++) {
            long c = buf.readLong();
            if (i < cents.length) {
                cents[i] = c;
            }
        }
        return new Statement(year, month, cents, buf.readLong(), buf.readLong());
    }

    public record History(View view) implements CustomPacketPayload {
        public static final Type<History> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "ledger_history"));
        public static final StreamCodec<FriendlyByteBuf, History> STREAM_CODEC = StreamCodec.of(
                (buf, h) -> {
                    write(buf, h.view.current());
                    buf.writeVarInt(h.view.history().size());
                    h.view.history().forEach(s -> write(buf, s));
                    buf.writeLong(h.view.staff());
                    buf.writeLong(h.view.space());
                },
                buf -> {
                    Statement current = read(buf);
                    int n = Math.min(Ledger.HISTORY, buf.readVarInt());
                    List<Statement> history = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        history.add(read(buf));
                    }
                    return new History(new View(current, List.copyOf(history), buf.readLong(), buf.readLong()));
                });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The client asks for the statements. */
    public record Request() implements CustomPacketPayload {
        public static final Request INSTANCE = new Request();
        public static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "ledger_request"));
        public static final StreamCodec<FriendlyByteBuf, Request> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(AddonNetwork.VERSION);
        registrar.playToClient(History.TYPE, History.STREAM_CODEC, (payload, context) -> LedgerClient.receive(payload.view()));
        registrar.playToServer(Request.TYPE, Request.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                PacketDistributor.sendToPlayer(player, new History(view(player.server, Accounts.owner(player))));
            }
        });
    }

    static View view(MinecraftServer server, UUID owner) {
        Ledger ledger = Bookkeeping.ledger(server, owner);
        long[] costs = Bookkeeping.runningCosts(server, owner);
        return new View(Bookkeeping.preview(server, owner), ledger.history(), costs[0], costs[1]);
    }
}
