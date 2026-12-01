package de.f4ked.data_center_addon.progression;

import com.example.datacenter.certification.CertificationTier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What each company has standing and running, as the stage goals need it. Machines and UPS cabinets report
 * themselves about once a second while they tick (mixins on Data Center's block entities); a report older than
 * {@link #STALE_TICKS} no longer counts, so a removed or unloaded machine drops out by itself.
 * <p>
 * Kept in memory only: after a restart it is complete again within seconds.
 */
public final class SiteCensus {
    /** A machine not heard of for this many ticks no longer counts. */
    static final long STALE_TICKS = 200;

    /** One machine as last reported. */
    record Machine(boolean running, CertificationTier room, boolean coldPlate, boolean aiPod, long seen) {
    }

    /** What a company has, counted. */
    public record Counts(int running, CertificationTier bestRoom, int coldPlates, int aiPodRacks, int ups) {
        public int aiPods() {
            return aiPodRacks / 3;
        }
    }

    private static final Map<UUID, Map<String, Machine>> MACHINES = new ConcurrentHashMap<>();
    private static final Map<UUID, Map<String, Long>> UPS = new ConcurrentHashMap<>();

    private SiteCensus() {
    }

    private static String key(ResourceKey<Level> dimension, BlockPos pos) {
        return dimension.location() + "|" + pos.asLong();
    }

    /** Whether a block at {@code pos} should report on this tick: once a second, spread over the ticks. */
    public static boolean due(Level level, BlockPos pos) {
        return Math.floorMod(level.getGameTime() + pos.hashCode(), 20) == 0;
    }

    public static void machine(UUID owner, Level level, BlockPos pos, boolean running, CertificationTier room,
                               boolean coldPlate, boolean aiPod) {
        MACHINES.computeIfAbsent(owner, k -> new ConcurrentHashMap<>())
                .put(key(level.dimension(), pos), new Machine(running, room, coldPlate, aiPod, level.getGameTime()));
    }

    public static void ups(UUID owner, Level level, BlockPos pos) {
        UPS.computeIfAbsent(owner, k -> new ConcurrentHashMap<>()).put(key(level.dimension(), pos), level.getGameTime());
    }

    /** The company's machines and UPS cabinets reported in the last few seconds. */
    public static Counts counts(UUID owner, long now) {
        int running = 0, cold = 0, pod = 0;
        CertificationTier best = CertificationTier.NONE;
        Map<String, Machine> machines = MACHINES.getOrDefault(owner, Map.of());
        machines.values().removeIf(m -> now - m.seen() > STALE_TICKS);
        for (Machine m : machines.values()) {
            if (!m.running()) {
                continue;
            }
            running++;
            if (m.coldPlate()) {
                cold++;
            }
            if (m.aiPod()) {
                pod++;
            }
            if (m.room().level > best.level) {
                best = m.room();
            }
        }
        Map<String, Long> ups = UPS.getOrDefault(owner, Map.of());
        ups.values().removeIf(seen -> now - seen > STALE_TICKS);
        return new Counts(running, best, cold, pod, ups.size());
    }

    public static void clear() {
        MACHINES.clear();
        UPS.clear();
    }
}
