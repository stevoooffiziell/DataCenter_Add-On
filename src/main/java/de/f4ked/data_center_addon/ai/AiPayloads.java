package de.f4ked.data_center_addon.ai;

import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.client.ai.AiManagerClient;
import de.f4ked.data_center_addon.hosting.HostingManagerPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Network traffic of the AI Manager: the server sends the figures to whoever has one open (on opening, after
 * every change and once a second), the client sends the jobs accepted or cancelled.
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class AiPayloads {
    private static final int INTERVAL_TICKS = 20;

    private AiPayloads() {
    }

    public record Snapshot(BlockPos manager, AiSnapshot snapshot) implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "ai_snapshot"));
        public static final StreamCodec<FriendlyByteBuf, Snapshot> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Snapshot::manager,
                AiSnapshot.STREAM_CODEC, Snapshot::snapshot,
                Snapshot::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Accept an offer or cancel a running job. */
    public record Change(BlockPos manager, int job, AiService.Action action) implements CustomPacketPayload {
        public static final Type<Change> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "ai_change"));
        public static final StreamCodec<FriendlyByteBuf, Change> STREAM_CODEC = StreamCodec.of(
                (buf, c) -> {
                    buf.writeBlockPos(c.manager);
                    buf.writeVarInt(c.job);
                    buf.writeEnum(c.action);
                },
                buf -> new Change(buf.readBlockPos(), buf.readVarInt(), buf.readEnum(AiService.Action.class)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(HostingManagerPayloads.NETWORK_VERSION);
        registrar.playToClient(Snapshot.TYPE, Snapshot.STREAM_CODEC,
                (payload, context) -> AiManagerClient.receive(payload.manager(), payload.snapshot()));
        registrar.playToServer(Change.TYPE, Change.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player && player.level() instanceof ServerLevel level
                    && player.containerMenu instanceof AiManagerMenu menu && menu.managerPos().equals(payload.manager())) {
                AiService.apply(level, AiManagerBlock.accountFor(level, payload.manager(), player), payload.job(), payload.action());
                sendSnapshot(player, level, payload.manager());
            }
        });
    }

    static void sendSnapshot(ServerPlayer player, ServerLevel level, BlockPos manager) {
        boolean connected = level.getBlockEntity(manager) instanceof AiManagerBlockEntity be && be.connected();
        AiSnapshot snapshot = AiService.snapshot(level, AiManagerBlock.accountFor(level, manager, player), connected);
        PacketDistributor.sendToPlayer(player, new Snapshot(manager, snapshot));
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (player.containerMenu instanceof AiManagerMenu menu && player.level() instanceof ServerLevel level) {
                sendSnapshot(player, level, menu.managerPos());
            }
        }
    }
}
