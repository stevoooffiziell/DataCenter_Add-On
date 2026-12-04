package de.f4ked.data_center_addon.center;

import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.client.center.CenterClient;
import de.f4ked.data_center_addon.core.Accounts;
import de.f4ked.data_center_addon.core.AddonNetwork;
import de.f4ked.data_center_addon.progression.Research;
import de.f4ked.data_center_addon.progression.ResearchService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * The Control Center on the wire. The server opens it ({@link Show} with {@link Mode#BLOCK} or
 * {@link Mode#REMOTE}); while it is open the client asks for fresh figures ({@link Ask}) and sends what the
 * player does ({@link Act}). Everything a player can see or do here concerns only their own company.
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class CenterPayloads {
    private CenterPayloads() {
    }

    /** How the view arrives: as an update of an open screen, or to open it. */
    public enum Mode {
        UPDATE, BLOCK, REMOTE;

        private static final Mode[] VALUES = values();

        static Mode of(int ordinal) {
            return VALUES[Math.max(0, Math.min(VALUES.length - 1, ordinal))];
        }
    }

    /** What the player can do in the Control Center. */
    public enum Action {
        /** Buy the next level of the research node {@code arg} (its ordinal). */
        RESEARCH,
        /** The player looked at the notices. */
        READ_NOTICES;

        private static final Action[] VALUES = values();

        static Action of(int ordinal) {
            return VALUES[Math.max(0, Math.min(VALUES.length - 1, ordinal))];
        }
    }

    public record Show(CenterView view, Mode mode) implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "center_show"));
        public static final StreamCodec<FriendlyByteBuf, Show> STREAM_CODEC = StreamCodec.of(
                (buf, s) -> {
                    buf.writeByte(s.mode.ordinal());
                    s.view.write(buf);
                },
                buf -> {
                    Mode mode = Mode.of(buf.readByte());
                    return new Show(CenterView.read(buf), mode);
                });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The open screen asks for fresh figures. */
    public record Ask() implements CustomPacketPayload {
        public static final Ask INSTANCE = new Ask();
        public static final Type<Ask> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "center_ask"));
        public static final StreamCodec<FriendlyByteBuf, Ask> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Act(Action action, int arg) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "center_act"));
        public static final StreamCodec<FriendlyByteBuf, Act> STREAM_CODEC = StreamCodec.of(
                (buf, a) -> {
                    buf.writeByte(a.action.ordinal());
                    buf.writeVarInt(a.arg);
                },
                buf -> new Act(Action.of(buf.readByte()), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Opens the Control Center for {@code player}. */
    public static void open(ServerPlayer player, Mode mode) {
        PacketDistributor.sendToPlayer(player, new Show(CenterView.of(player), mode));
    }

    @SubscribeEvent
    static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(AddonNetwork.VERSION);
        registrar.playToClient(Show.TYPE, Show.STREAM_CODEC, (payload, context) -> CenterClient.receive(payload.view(), payload.mode()));
        registrar.playToServer(Ask.TYPE, Ask.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                open(player, Mode.UPDATE);
            }
        });
        registrar.playToServer(Act.TYPE, Act.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                act(player, payload.action(), payload.arg());
                open(player, Mode.UPDATE);
            }
        });
    }

    private static void act(ServerPlayer player, Action action, int arg) {
        switch (action) {
            case RESEARCH -> {
                if (arg >= 0 && arg < Research.values().length) {
                    ResearchService.buy(player.serverLevel(), Accounts.owner(player), Research.of(arg));
                }
            }
            case READ_NOTICES -> Accounts.markRead(player.server, Accounts.owner(player));
        }
    }
}
