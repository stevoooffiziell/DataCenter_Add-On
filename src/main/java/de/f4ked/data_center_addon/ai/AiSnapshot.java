package de.f4ked.data_center_addon.ai;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/**
 * What the AI Manager screen shows: the account's accelerator compute, its offers and running jobs.
 *
 * @param connected whether the manager is cabled to anything that delivers accelerator compute
 * @param compute   accelerator compute per tick the account got in the last tick
 * @param demand    compute per tick its running jobs want
 * @param reference compute per tick of one accelerator card of the day
 * @param era       {@link AiJobKind.Era} ordinal of today
 */
public record AiSnapshot(boolean connected, long compute, long demand, long reference, int era, List<Job> offers,
                         List<Job> active) {
    public static final AiSnapshot EMPTY = new AiSnapshot(false, 0, 0, 0, 0, List.of(), List.of());

    /**
     * An offer or running job.
     *
     * @param need     training: compute ticks in all; inference: compute per tick
     * @param daysLeft offer: days it stays open; training: days to the deadline; inference: days still to serve
     * @param progress training: share done; inference: share of today the rate was met
     */
    public record Job(int id, int kind, int cards, long need, int days, int daysLeft, int daysDone, long payCents,
                      long penaltyCents, int strikes, long compute, float progress) {
        public AiJobKind jobKind() {
            return AiJobKind.of(kind);
        }

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(id);
            buf.writeVarInt(kind);
            buf.writeVarInt(cards);
            buf.writeVarLong(need);
            buf.writeVarInt(days);
            buf.writeVarInt(daysLeft);
            buf.writeVarInt(daysDone);
            buf.writeVarLong(payCents);
            buf.writeVarLong(penaltyCents);
            buf.writeVarInt(strikes);
            buf.writeVarLong(compute);
            buf.writeFloat(progress);
        }

        static Job read(FriendlyByteBuf buf) {
            return new Job(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarLong(), buf.readVarInt(), buf.readVarLong(),
                    buf.readFloat());
        }
    }

    public static final StreamCodec<FriendlyByteBuf, AiSnapshot> STREAM_CODEC = StreamCodec.of(
            (buf, s) -> {
                buf.writeBoolean(s.connected);
                buf.writeVarLong(s.compute);
                buf.writeVarLong(s.demand);
                buf.writeVarLong(s.reference);
                buf.writeVarInt(s.era);
                writeJobs(buf, s.offers);
                writeJobs(buf, s.active);
            },
            buf -> new AiSnapshot(buf.readBoolean(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong(), buf.readVarInt(),
                    readJobs(buf), readJobs(buf)));

    private static void writeJobs(FriendlyByteBuf buf, List<Job> jobs) {
        buf.writeVarInt(jobs.size());
        jobs.forEach(j -> j.write(buf));
    }

    private static List<Job> readJobs(FriendlyByteBuf buf) {
        int n = Math.min(64, buf.readVarInt());
        List<Job> jobs = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            jobs.add(Job.read(buf));
        }
        return jobs;
    }
}
