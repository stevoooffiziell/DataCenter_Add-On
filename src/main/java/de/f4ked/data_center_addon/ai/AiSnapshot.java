package de.f4ked.data_center_addon.ai;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import de.f4ked.data_center_addon.progression.Research;
import java.util.ArrayList;
import java.util.List;

/**
 * What the AI Manager screen shows: the account's accelerator compute, its offers and running jobs, its own
 * models and its research.
 *
 * @param connected     whether the manager is cabled to anything that delivers accelerator compute
 * @param compute       accelerator compute per tick the account got in the last tick, with its research
 * @param demand        compute per tick its running jobs and models want
 * @param reference     compute per tick of one accelerator card of the day
 * @param era           {@link AiJobKind.Era} ordinal of today
 * @param storageGb     storage of the AI Racks its managers reach, the data for own models
 * @param experience    the company's experience, which research costs
 * @param maxActive     jobs that can run at once
 * @param research      research levels by {@link Research} ordinal (the whole tree)
 * @param researchCents money the next level of each node costs (0 at the highest level)
 * @param modelDataGb   data a new own model of each {@link AiModelSize} wants
 */
public record AiSnapshot(boolean connected, long compute, long demand, long reference, int era, long storageGb, long experience,
                         int maxActive, int[] research, long[] researchCents, long[] modelDataGb, List<Job> offers,
                         List<Job> active, List<Model> models) {
    public static final AiSnapshot EMPTY = new AiSnapshot(false, 0, 0, 0, 0, 0, 0, AiService.MAX_ACTIVE,
            new int[Research.values().length], new long[Research.values().length], new long[AiModelSize.values().length],
            List.of(), List.of(), List.of());

    public int research(Research r) {
        return r.ordinal() < research.length ? research[r.ordinal()] : 0;
    }

    public long researchCents(Research r) {
        return r.ordinal() < researchCents.length ? researchCents[r.ordinal()] : 0;
    }

    public long modelDataGb(AiModelSize size) {
        return size.ordinal() < modelDataGb.length ? modelDataGb[size.ordinal()] : 0;
    }

    /** Whether an own model is in training. */
    public boolean modelTraining() {
        return models.stream().anyMatch(m -> !m.done());
    }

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

    /**
     * An own model.
     *
     * @param progress  training: share done
     * @param data      training: share of the data it wants that is there now; done: the share it had
     * @param dataAvg   share of the data it had on average while training so far
     * @param quality   done: 0..1
     * @param rate      training: compute per tick it takes at most; done: compute per tick its API needs
     * @param payCents  done: what its API pays today for a full day, after its {@code value}
     * @param value     done: what it is still worth (newer eras and years take from it)
     * @param compute   compute per tick it got in the last tick
     * @param earned    money its API has earned
     * @param dataGb    training data it wants
     */
    public record Model(int id, int size, int era, boolean done, float progress, float data, float dataAvg, float quality,
                        long rate, long payCents, float value, long compute, long earned, long dataGb) {
        public AiModelSize modelSize() {
            return AiModelSize.of(size);
        }

        public AiJobKind.Era modelEra() {
            AiJobKind.Era[] eras = AiJobKind.Era.values();
            return eras[Math.max(0, Math.min(eras.length - 1, era))];
        }

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(id);
            buf.writeVarInt(size);
            buf.writeVarInt(era);
            buf.writeBoolean(done);
            buf.writeFloat(progress);
            buf.writeFloat(data);
            buf.writeFloat(dataAvg);
            buf.writeFloat(quality);
            buf.writeVarLong(rate);
            buf.writeVarLong(payCents);
            buf.writeFloat(value);
            buf.writeVarLong(compute);
            buf.writeVarLong(earned);
            buf.writeVarLong(dataGb);
        }

        static Model read(FriendlyByteBuf buf) {
            return new Model(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarLong(), buf.readVarLong(), buf.readFloat(),
                    buf.readVarLong(), buf.readVarLong(), buf.readVarLong());
        }
    }

    public static final StreamCodec<FriendlyByteBuf, AiSnapshot> STREAM_CODEC = StreamCodec.of(
            (buf, s) -> {
                buf.writeBoolean(s.connected);
                buf.writeVarLong(s.compute);
                buf.writeVarLong(s.demand);
                buf.writeVarLong(s.reference);
                buf.writeVarInt(s.era);
                buf.writeVarLong(s.storageGb);
                buf.writeVarLong(s.experience);
                buf.writeVarInt(s.maxActive);
                buf.writeVarIntArray(s.research);
                buf.writeLongArray(s.researchCents);
                buf.writeLongArray(s.modelDataGb);
                buf.writeVarInt(s.offers.size());
                s.offers.forEach(j -> j.write(buf));
                buf.writeVarInt(s.active.size());
                s.active.forEach(j -> j.write(buf));
                buf.writeVarInt(s.models.size());
                s.models.forEach(m -> m.write(buf));
            },
            buf -> {
                boolean connected = buf.readBoolean();
                long compute = buf.readVarLong();
                long demand = buf.readVarLong();
                long reference = buf.readVarLong();
                int era = buf.readVarInt();
                long storage = buf.readVarLong();
                long experience = buf.readVarLong();
                int maxActive = buf.readVarInt();
                int[] research = buf.readVarIntArray(64);
                long[] costs = buf.readLongArray(null, 64);
                long[] modelData = buf.readLongArray(null, 64);
                List<Job> offers = readJobs(buf);
                List<Job> active = readJobs(buf);
                int n = Math.min(64, buf.readVarInt());
                List<Model> models = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    models.add(Model.read(buf));
                }
                return new AiSnapshot(connected, compute, demand, reference, era, storage, experience, maxActive, research, costs,
                        modelData, offers, active, models);
            });

    private static List<Job> readJobs(FriendlyByteBuf buf) {
        int n = Math.min(64, buf.readVarInt());
        List<Job> jobs = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            jobs.add(Job.read(buf));
        }
        return jobs;
    }
}
