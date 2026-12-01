package de.f4ked.data_center_addon.ai;

import com.example.datacenter.api.DataCenterApi;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

/**
 * What the Jade tooltip of an AI Manager shows, worked out on the server. Kept here so the Jade classes need
 * nothing of the AI package but this; nothing refers to Jade from here.
 */
public final class AiJade {
    private AiJade() {
    }

    /** The AI Manager at {@code pos}, for the player looking at it. */
    public static CompoundTag manager(ServerLevel level, BlockPos pos, ServerPlayer player) {
        CompoundTag tag = new CompoundTag();
        boolean connected = level.getBlockEntity(pos) instanceof AiManagerBlockEntity be && be.connected();
        tag.putBoolean("connected", connected);
        UUID id = AiManagerBlock.accountFor(level, pos, player);
        if (id == null) {
            return tag;
        }
        AiBook.Account account = AiBook.get(level.getServer()).account(id);
        LocalDate today = DataCenterApi.currentDate(level);
        tag.putLong("compute", AiService.lastSupply(id));
        tag.putLong("demand", AiService.demand(id));
        tag.putInt("jobs", account.active.size());
        tag.putInt("maxJobs", AiService.maxActive(account));
        int models = 0;
        long apiCents = 0;
        int training = -1;
        for (AiBook.Model m : account.models) {
            if (m.done) {
                models++;
                apiCents += Math.round(m.payCents * AiService.value(m, today));
            } else {
                training = (int) Math.round(Math.min(1, m.progress / Math.max(1, m.need)) * 100);
            }
        }
        tag.putInt("models", models);
        tag.putLong("apiCents", apiCents);
        tag.putInt("training", training);
        return tag;
    }

    /** Compute per tick as FLOPS with an SI prefix. */
    public static String flops(long compute) {
        double v = DataCenterApi.toFlops(compute);
        String[] units = {"", "k", "M", "G", "T", "P", "E", "Z"};
        int u = 0;
        while (v >= 1000 && u < units.length - 1) {
            v /= 1000;
            u++;
        }
        return String.format(Locale.ROOT, v >= 100 ? "%.0f %sFLOPS" : "%.1f %sFLOPS", v, units[u]);
    }
}
