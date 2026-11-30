package de.f4ked.data_center_addon.hosting.company;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/**
 * What the Company tab of the Hosting Manager shows: level and experience, research, the month's goals and
 * the large customer project. Built by {@link CompanyService#snapshot}.
 *
 * @param enabled       whether company progression is on (config)
 * @param xp            experience towards the next level
 * @param xpNext        experience the next level needs (0 at the top level)
 * @param research      level of every {@link Research}, by ordinal
 * @param researchCost  money the next level of every research costs, in cents (0 at its top)
 * @param goalDaysLeft  days until the month's goals are replaced
 * @param setBonus      whether the bonus for all goals of the month was paid
 * @param projects      whether large customer projects are on (config)
 * @param offer         the project on offer, or {@link Project#NONE}
 * @param active        the project running, or {@link Project#NONE}
 * @param nextOfferDays days until a new offer can come (0 = any day now)
 */
public record CompanySnapshot(boolean enabled, int level, long xp, long xpNext, int points, List<Integer> research,
                              List<Long> researchCost, List<Goal> goals, int goalDaysLeft, boolean setBonus,
                              boolean projects, Project offer, Project active, int projectsDone, int nextOfferDays) {

    public static final CompanySnapshot NONE = new CompanySnapshot(false, 1, 0, 0, 0, List.of(), List.of(), List.of(), 0,
            false, false, Project.NONE, Project.NONE, 0, 0);

    /** Level of a research (0 when unknown). */
    public int research(Research r) {
        return r.ordinal() < research.size() ? research.get(r.ordinal()) : 0;
    }

    public long researchCost(Research r) {
        return r.ordinal() < researchCost.size() ? researchCost.get(r.ordinal()) : 0;
    }

    /**
     * One goal of the month.
     *
     * @param kind  {@link CompanyService.GoalKind} ordinal
     * @param param the rarity a contract must have at least ({@code RARE_CONTRACT}), else 0
     */
    public record Goal(int kind, int param, long target, long progress, long rewardCents, int rewardXp, boolean done) {
        public static final StreamCodec<FriendlyByteBuf, Goal> STREAM_CODEC = StreamCodec.of(
                (buf, g) -> {
                    buf.writeVarInt(g.kind);
                    buf.writeVarInt(g.param);
                    buf.writeVarLong(g.target);
                    buf.writeVarLong(g.progress);
                    buf.writeVarLong(g.rewardCents);
                    buf.writeVarInt(g.rewardXp);
                    buf.writeBoolean(g.done);
                },
                buf -> new Goal(buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong(),
                        buf.readVarInt(), buf.readBoolean()));
    }

    /**
     * A large customer project.
     *
     * @param kind      the project's name ({@code data_center_addon.company.project.kind.N})
     * @param client    the client ({@code ContractService.clientName})
     * @param rarity    {@code ContractRarity} ordinal
     * @param current   index of the stage running (offers: 0)
     * @param expiresIn offers: days left to accept it
     * @param xp        experience the finished project brings
     * @param points    research points the finished project brings
     */
    public record Project(int id, int kind, int client, int rarity, List<Stage> stages, int current, long finalCents,
                          int renown, int expiresIn, int xp, int points) {
        public static final Project NONE = new Project(-1, 0, 0, 0, List.of(), 0, 0, 0, 0, 0, 0);

        public boolean exists() {
            return id >= 0;
        }

        public long stagePayCents() {
            return stages.stream().mapToLong(Stage::payCents).sum();
        }

        public static final StreamCodec<FriendlyByteBuf, Project> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.id + 1);
                    if (p.id < 0) {
                        return;
                    }
                    buf.writeVarInt(p.kind);
                    buf.writeVarInt(p.client);
                    buf.writeVarInt(p.rarity);
                    writeList(buf, p.stages, Stage.STREAM_CODEC);
                    buf.writeVarInt(p.current);
                    buf.writeVarLong(p.finalCents);
                    buf.writeVarInt(p.renown);
                    buf.writeVarInt(p.expiresIn);
                    buf.writeVarInt(p.xp);
                    buf.writeVarInt(p.points);
                },
                buf -> {
                    int id = buf.readVarInt() - 1;
                    if (id < 0) {
                        return NONE;
                    }
                    return new Project(id, buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), readList(buf, Stage.STREAM_CODEC, 16),
                            buf.readVarInt(), buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
                });
    }

    /**
     * One stage of a project. Its target is set when the stage starts (0 before).
     *
     * @param kind     {@link CompanyService.StageKind} ordinal
     * @param product  {@code HostingProduct} ordinal of a reservation stage, else -1
     * @param target   places (reservation), customers, cents (revenue) or contracts
     * @param progress days the places were kept free, customers now, cents earned, or contracts finished
     * @param need     reservation: days the places must be kept free
     * @param deadline days the stage may take
     * @param daysUsed days the stage has run
     */
    public record Stage(int kind, int product, long target, long progress, int need, int deadline, int daysUsed, long payCents) {
        public static final StreamCodec<FriendlyByteBuf, Stage> STREAM_CODEC = StreamCodec.of(
                (buf, s) -> {
                    buf.writeVarInt(s.kind);
                    buf.writeVarInt(s.product + 1);
                    buf.writeVarLong(s.target);
                    buf.writeVarLong(s.progress);
                    buf.writeVarInt(s.need);
                    buf.writeVarInt(s.deadline);
                    buf.writeVarInt(s.daysUsed);
                    buf.writeVarLong(s.payCents);
                },
                buf -> new Stage(buf.readVarInt(), buf.readVarInt() - 1, buf.readVarLong(), buf.readVarLong(), buf.readVarInt(),
                        buf.readVarInt(), buf.readVarInt(), buf.readVarLong()));
    }

    public static final StreamCodec<FriendlyByteBuf, CompanySnapshot> STREAM_CODEC = StreamCodec.of(
            (buf, s) -> {
                buf.writeBoolean(s.enabled);
                buf.writeVarInt(s.level);
                buf.writeVarLong(s.xp);
                buf.writeVarLong(s.xpNext);
                buf.writeVarInt(s.points);
                buf.writeVarInt(s.research.size());
                for (int r : s.research) {
                    buf.writeVarInt(r);
                }
                buf.writeVarInt(s.researchCost.size());
                for (long c : s.researchCost) {
                    buf.writeVarLong(c);
                }
                writeList(buf, s.goals, Goal.STREAM_CODEC);
                buf.writeVarInt(s.goalDaysLeft);
                buf.writeBoolean(s.setBonus);
                buf.writeBoolean(s.projects);
                Project.STREAM_CODEC.encode(buf, s.offer);
                Project.STREAM_CODEC.encode(buf, s.active);
                buf.writeVarInt(s.projectsDone);
                buf.writeVarInt(s.nextOfferDays);
            },
            buf -> {
                boolean enabled = buf.readBoolean();
                int level = buf.readVarInt();
                long xp = buf.readVarLong();
                long xpNext = buf.readVarLong();
                int points = buf.readVarInt();
                int n = Math.min(buf.readVarInt(), 64);
                List<Integer> research = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    research.add(buf.readVarInt());
                }
                int m = Math.min(buf.readVarInt(), 64);
                List<Long> cost = new ArrayList<>(m);
                for (int i = 0; i < m; i++) {
                    cost.add(buf.readVarLong());
                }
                return new CompanySnapshot(enabled, level, xp, xpNext, points, List.copyOf(research), List.copyOf(cost),
                        readList(buf, Goal.STREAM_CODEC, 16), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(),
                        Project.STREAM_CODEC.decode(buf), Project.STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readVarInt());
            });

    private static <T> void writeList(FriendlyByteBuf buf, List<T> list, StreamCodec<FriendlyByteBuf, T> codec) {
        buf.writeVarInt(list.size());
        for (T element : list) {
            codec.encode(buf, element);
        }
    }

    private static <T> List<T> readList(FriendlyByteBuf buf, StreamCodec<FriendlyByteBuf, T> codec, int max) {
        int size = Math.min(buf.readVarInt(), max);
        List<T> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(codec.decode(buf));
        }
        return List.copyOf(list);
    }
}
