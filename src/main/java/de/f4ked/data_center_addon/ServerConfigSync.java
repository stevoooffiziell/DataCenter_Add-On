package de.f4ked.data_center_addon;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableCommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.io.ParsingMode;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.mojang.logging.LogUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * On a server, the server's game settings count, not the client's: the common configs of Data Center and of
 * this add-on ({@link #SYNCED_MODS}) are sent to every joining client, which then uses them instead of its own
 * files — the same way NeoForge syncs server configs. Without this a client computed shop lists, prices and
 * limits from its own files and saw (or sent) something other than what the server does.
 * <p>
 * The client takes the values only in memory: its files are not written and its own values come back when it
 * leaves the server ({@link #restore}). Not sent to the player of a single-player or LAN world who hosts it,
 * whose client already shares the server's configs.
 */
@EventBusSubscriber(modid = Data_center_addon.MODID)
public final class ServerConfigSync {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** The mods whose common configs the server decides. */
    static final List<String> SYNCED_MODS = List.of("datacenter", Data_center_addon.MODID);

    /** A config file and its content as TOML. */
    public record SyncedFile(String fileName, byte[] toml) {
        static final StreamCodec<FriendlyByteBuf, SyncedFile> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, SyncedFile::fileName,
                ByteBufCodecs.BYTE_ARRAY, SyncedFile::toml,
                SyncedFile::new);
    }

    public record Payload(List<SyncedFile> files) implements CustomPacketPayload {
        public static final Type<Payload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "common_config_sync"));
        static final StreamCodec<FriendlyByteBuf, Payload> STREAM_CODEC =
                SyncedFile.STREAM_CODEC.apply(ByteBufCodecs.list(64)).map(Payload::new, Payload::files);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Sends the configs while the client is still connecting, before anything is computed from them. */
    record Task(ServerConfigurationPacketListener listener) implements ICustomConfigurationTask {
        static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type(
                ResourceLocation.fromNamespaceAndPath(Data_center_addon.MODID, "common_config_sync"));

        @Override
        public void run(Consumer<CustomPacketPayload> sender) {
            List<SyncedFile> files = serverFiles();
            if (!files.isEmpty()) {
                sender.accept(new Payload(files));
            }
            listener.finishCurrentTask(TYPE);
        }

        @Override
        public ConfigurationTask.Type type() {
            return TYPE;
        }
    }

    /** One config the client runs with the server's values. */
    private static final class Taken {
        final byte[] toml;
        /** The config object that holds the server's values, and the client's own values it held before. */
        IConfigSpec.ILoadedConfig loaded;
        CommentedConfig own;

        Taken(byte[] toml) {
            this.toml = toml;
        }
    }

    /** Client side: the configs taken from the server, by file name. */
    private static final Map<String, Taken> OVERRIDES = new HashMap<>();

    private ServerConfigSync() {
    }

    // ------------------------------------------------------------------ server

    @SubscribeEvent
    static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().configurationToClient(Payload.TYPE, Payload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> apply(payload)));
    }

    @SubscribeEvent
    static void onRegisterTasks(RegisterConfigurationTasksEvent event) {
        ServerConfigurationPacketListener listener = event.getListener();
        if (listener.hasChannel(Payload.TYPE) && !listener.getConnection().isMemoryConnection()) {
            event.register(new Task(listener));
        }
    }

    private static List<SyncedFile> serverFiles() {
        List<SyncedFile> files = new ArrayList<>();
        for (ModConfig config : syncedConfigs()) {
            if (config.getLoadedConfig() == null) {
                continue;
            }
            try {
                files.add(new SyncedFile(config.getFileName(), Files.readAllBytes(config.getFullPath())));
            } catch (Exception e) {
                LOGGER.warn("Could not read config {} to send it to a client", config.getFileName(), e);
            }
        }
        return files;
    }

    private static List<ModConfig> syncedConfigs() {
        List<ModConfig> configs = new ArrayList<>();
        for (ModConfig config : ModConfigs.getConfigSet(ModConfig.Type.COMMON)) {
            if (SYNCED_MODS.contains(config.getModId())) {
                configs.add(config);
            }
        }
        return configs;
    }

    // ------------------------------------------------------------------ client

    static synchronized void apply(Payload payload) {
        restore();
        for (SyncedFile file : payload.files()) {
            OVERRIDES.put(file.fileName(), new Taken(file.toml()));
        }
        int applied = 0;
        for (ModConfig config : syncedConfigs()) {
            Taken taken = OVERRIDES.get(config.getFileName());
            if (taken != null && applyTo(config, taken)) {
                applied++;
            }
        }
        LOGGER.info("Using the server's game settings ({} config files)", applied);
    }

    private static boolean applyTo(ModConfig config, Taken taken) {
        IConfigSpec.ILoadedConfig loaded = config.getLoadedConfig();
        if (loaded == null) {
            return false;
        }
        CommentedConfig server = CommentedConfig.inMemory();
        try {
            TomlFormat.instance().createParser().parse(new ByteArrayInputStream(taken.toml), server, ParsingMode.REPLACE);
        } catch (Exception e) {
            LOGGER.warn("Could not read the server's config {}; keeping the own one", config.getFileName(), e);
            return false;
        }
        IConfigSpec spec = config.getSpec();
        if (!spec.isCorrect(server)) {
            spec.correct(server); // another version of the mod on the server: its values where they fit
        }
        CommentedConfig target = loaded.config();
        taken.loaded = loaded;
        taken.own = CommentedConfig.copy(target);
        replace(target, server);
        reloaded(config, loaded);
        return true;
    }

    /** Client side: back to the client's own values, on leaving the server. */
    public static synchronized void restore() {
        if (OVERRIDES.isEmpty()) {
            return;
        }
        for (ModConfig config : syncedConfigs()) {
            Taken taken = OVERRIDES.get(config.getFileName());
            // a config reloaded from its file since has the own values again
            if (taken != null && taken.loaded != null && config.getLoadedConfig() == taken.loaded) {
                replace(taken.loaded.config(), taken.own);
                reloaded(config, taken.loaded);
            }
        }
        OVERRIDES.clear();
    }

    /**
     * A config file the client changes while it plays on a server is read again by NeoForge; the server's values
     * are put back over it.
     */
    @SubscribeEvent
    static synchronized void onReloading(ModConfigEvent.Reloading event) {
        ModConfig config = event.getConfig();
        Taken taken = OVERRIDES.get(config.getFileName());
        if (taken == null || !SYNCED_MODS.contains(config.getModId())
                || config.getLoadedConfig() == null || config.getLoadedConfig() == taken.loaded) {
            return;
        }
        applyTo(config, taken);
    }

    /** Puts the values into the config object itself, value by value, so it keeps its own kind of sub-configs. */
    private static void replace(CommentedConfig target, UnmodifiableCommentedConfig values) {
        target.clear();
        for (UnmodifiableConfig.Entry entry : values.entrySet()) {
            List<String> key = List.of(entry.getKey());
            Object value = entry.getRawValue();
            if (value instanceof UnmodifiableCommentedConfig sub) {
                CommentedConfig child = target.createSubConfig();
                replace(child, sub);
                value = child;
            }
            target.set(key, value);
            String comment = values.getComment(key);
            if (comment != null) {
                target.setComment(key, comment);
            }
        }
    }

    /** Lets the spec drop its cached values and tells the mod its config changed. */
    private static void reloaded(ModConfig config, IConfigSpec.ILoadedConfig loaded) {
        config.getSpec().acceptConfig(loaded);
        ModList.get().getModContainerById(config.getModId())
                .ifPresent(container -> container.acceptEvent(new ModConfigEvent.Reloading(config)));
    }
}
