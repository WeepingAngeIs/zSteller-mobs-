package dev.anya.stellarmobs.evidence;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.anya.stellarmobs.config.ConfigStore;
import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.core.MobState;
import dev.anya.stellarmobs.core.StellarEngine;
import dev.anya.stellarmobs.core.Trait;
import dev.anya.stellarmobs.network.StellarNetwork;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Observer and disposable-scene setup for the real client editor experiment.
 * Configuration is only read here. Only the production UI/network code changes
 * it; only the client's ordinary no-NBT summon creates the new test miniboss.
 * This class belongs exclusively to the evidence mod, never the production JAR.
 */
public final class EditorFlowEvidence {
    private static final String USER = "StellarEditor";
    private static final String BOOT = UUID.randomUUID().toString();
    private static final int MAX_REPLY = 131072, MAX_SNAPSHOTS = 256, MAX_EVENTS = 512;
    private static final Path DIRECTORY = Path.of("stellar-editor-evidence");
    private static final JsonArray snapshots = new JsonArray(), spawnEvents = new JsonArray(), errors = new JsonArray();
    private static final Map<UUID, Mob> summoned = new LinkedHashMap<>();
    private static final Map<UUID, String> finalized = new LinkedHashMap<>();
    private static final Set<UUID> joined = new TreeSet<>();
    public static Consumer<String> clientResponse = ignored -> {};
    private static MinecraftServer fixtureServer;
    private static ServerPlayer fixturePlayer;
    private static ServerLevel fixtureLevel;
    private static Mob existingControl;
    private static JsonObject baseline, metadata, initialControl, lastObservation;
    private static String observedConfig, initializationError;
    private static boolean scopeVerified, initialized, finished;
    private static int events;

    private EditorFlowEvidence() {}

    public static boolean enabled() { return Boolean.getBoolean("stellarmobs.evidence.editor"); }

    public static void register(IEventBus modBus) {
        if (!enabled()) return;
        modBus.addListener(EditorFlowEvidence::registerPackets);
        NeoForge.EVENT_BUS.register(new Observers());
    }

    public static void request(String action) {
        if (!enabled() || action == null || action.length() > 128)
            throw new IllegalArgumentException("Invalid editor evidence request");
        PacketDistributor.sendToServer(new Request(action));
    }

    public record Request(String action) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence", "editor_flow_request"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of(
                (buffer, value) -> buffer.writeUtf(value.action, 128), buffer -> new Request(buffer.readUtf(128)));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Reply(String json) implements CustomPacketPayload {
        static final Type<Reply> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence", "editor_flow_reply"));
        static final StreamCodec<RegistryFriendlyByteBuf, Reply> CODEC = StreamCodec.of(
                (buffer, value) -> buffer.writeUtf(value.json, MAX_REPLY), buffer -> new Reply(buffer.readUtf(MAX_REPLY)));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private static void registerPackets(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(Request.TYPE, Request.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !synthetic(player)) return;
            JsonObject reply = new JsonObject();
            reply.addProperty("action", packet.action);
            try {
                verifyScope(player);
                if (!initialized || fixturePlayer != player)
                    throw new IllegalStateException(initializationError == null ? "Fixture login has not completed" : initializationError);
                if (finished) throw new IllegalStateException("Evidence run already finished");
                String phase;
                if (packet.action.startsWith("snapshot:")) {
                    phase = packet.action.substring("snapshot:".length());
                    if (!phase.matches("[a-z0-9_]{1,96}")) throw new IllegalArgumentException("Invalid observation phase");
                } else if (packet.action.startsWith("natural:") && OperatorNaturalEvidence.enabled()) {
                    OperatorNaturalEvidence.action(packet.action);
                    phase = packet.action.substring("natural:".length());
                } else if (packet.action.startsWith("persistence:") && OperatorPersistenceEvidence.enabled()) {
                    OperatorPersistenceEvidence.action(packet.action);
                    phase = packet.action.substring("persistence:".length());
                } else if (packet.action.startsWith("count:") && TraitCountEvidence.enabled()) {
                    TraitCountEvidence.action(packet.action);
                    phase = packet.action.substring("count:".length());
                } else if (packet.action.startsWith("entity:") && EntityExclusionEvidence.enabled()) {
                    EntityExclusionEvidence.action(packet.action);
                    phase = packet.action.substring("entity:".length());
                } else if (packet.action.equals("deop")) {
                    player.getServer().getPlayerList().deop(player.getGameProfile());
                    if (player.hasPermissions(1)) throw new IllegalStateException("Synthetic account remains privileged after deop");
                    phase = "deop";
                    log("permission_change", permissionRecord(player));
                } else if (packet.action.equals("op")) {
                    grantLevelTwo(player);
                    phase = "op";
                    log("permission_change", permissionRecord(player));
                } else if (packet.action.equals("finish")) {
                    phase = "finish";
                } else throw new IllegalArgumentException("Unknown editor evidence action");
                JsonObject observation = observe(player, phase);
                if (snapshots.size() >= MAX_SNAPSHOTS) throw new IllegalStateException("Observation limit reached");
                snapshots.add(observation.deepCopy());
                lastObservation = observation;
                log("snapshot", observation);
                if (packet.action.equals("finish") || packet.action.equals("persistence:finish")) finished = true;
                writeReport();
                reply.addProperty("ok", true);
                reply.add("observation", observation);
            } catch (Exception failure) {
                recordFailure(failure);
                reply.addProperty("ok", false);
                reply.addProperty("error", failure.toString());
            }
            String json = reply.toString();
            if (json.length() > MAX_REPLY) {
                var failure = new IllegalStateException("Observation exceeds the bounded reply size; no configuration was truncated");
                recordFailure(failure);
                reply = new JsonObject(); reply.addProperty("action", packet.action); reply.addProperty("ok", false);
                reply.addProperty("error", failure.getMessage()); json = reply.toString();
            }
            PacketDistributor.sendToPlayer(player, new Reply(json));
        }));
        registrar.playToClient(Reply.TYPE, Reply.CODEC,
                (packet, context) -> context.enqueueWork(() -> clientResponse.accept(packet.json)));
    }

    private static boolean synthetic(ServerPlayer player) {
        return enabled() && USER.equals(player.getGameProfile().getName());
    }

    /** Every fixture mutation is confined to this named hosted loopback world. */
    private static void verifyScope(ServerPlayer player) throws Exception {
        MinecraftServer server = player.serverLevel().getServer();
        Path working = Path.of("").toRealPath();
        if (!synthetic(player) || !"true".equalsIgnoreCase(System.getenv("GITHUB_ACTIONS"))
                || !"github-hosted".equals(System.getenv("RUNNER_ENVIRONMENT"))
                || !"WeepingAngeIs/zSteller-mobs-".equals(System.getenv("GITHUB_REPOSITORY"))
                || !"refs/heads/codex/stellar-mobs-20261130".equals(System.getenv("GITHUB_REF"))
                || !(server instanceof DedicatedServer)
                || !"127.0.0.1".equals(server.getLocalIp())
                || !"editor-server".equals(working.getFileName().toString())
                || working.getParent() == null || !"runs".equals(working.getParent().getFileName().toString()))
            throw new IllegalStateException("Editor evidence requires its fixed synthetic account, GitHub-hosted dedicated server, loopback binding and runs/editor-server directory");
        if (fixtureServer != null && fixtureServer != server) throw new IllegalStateException("Server identity changed inside one evidence boot");
        fixtureServer = server;
        scopeVerified = true;
    }

    private static void login(ServerPlayer player) throws Exception {
        verifyScope(player);
        if (initialized) throw new IllegalStateException("Unexpected reconnect; this experiment requires one uninterrupted server/client session");
        fixturePlayer = player;
        fixtureLevel = player.serverLevel();
        metadata = identity(player);
        baseline = activeJson();
        if (ConfigStore.get().enabled) throw new IllegalStateException("Fresh candidate preset was already enabled before the UI experiment");
        if (!ConfigStore.get().validate().isEmpty()) throw new IllegalStateException("Fresh candidate preset does not validate");
        JsonObject disk = disk(player.getServer());
        if (!disk.has("config") || !baseline.equals(disk.get("config")))
            throw new IllegalStateException("Fresh active preset and disk preset differ before the UI experiment");
        grantLevelTwo(player);
        // A restarted persistence world must be loaded, not reconstructed.
        if (!OperatorPersistenceEvidence.enabled() || OperatorPersistenceEvidence.boot() == 1) {
            fixtureLevel.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, fixtureServer);
            fixtureLevel.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, fixtureServer);
            fixtureLevel.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, fixtureServer);
            fixtureLevel.setDayTime(6000);
            fixtureLevel.setWeatherParameters(0, 24000, false, false);
            // The roof prevents a normal, unmodified command-spawned zombie burning.
            for (int x = -5; x <= 5; x++) for (int z = -3; z <= 10; z++) {
                fixtureLevel.setBlockAndUpdate(new BlockPos(x, 64, z), Blocks.SMOOTH_QUARTZ.defaultBlockState());
                for (int y = 65; y < 72; y++) fixtureLevel.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                fixtureLevel.setBlockAndUpdate(new BlockPos(x, 72, z),
                        ((x == -3 || x == 3) && z % 3 == 0 ? Blocks.SEA_LANTERN : Blocks.PINK_CONCRETE).defaultBlockState());
            }
            if (Boolean.getBoolean("stellarmobs.evidence.editorVisibility")) {
                // Generated public fixture geometry gives the world margins readable
                // texture and depth. No player world, external pack or image is used.
                for (int x = -12; x <= 12; x++) for (int z = -3; z <= 14; z++)
                    fixtureLevel.setBlockAndUpdate(new BlockPos(x, 64, z),
                            ((Math.floorMod(x + z, 4) == 0) ? Blocks.MOSS_BLOCK : Blocks.SMOOTH_QUARTZ).defaultBlockState());
                for (int x = -12; x <= 12; x++) for (int y = 65; y <= 75; y++)
                    fixtureLevel.setBlockAndUpdate(new BlockPos(x, y, 12),
                            (y == 68 || y == 72 ? Blocks.CHISELED_STONE_BRICKS : Blocks.BRICKS).defaultBlockState());
                for (int x : new int[]{-8, -5, 5, 8}) for (int y = 65; y <= 73; y++) {
                    fixtureLevel.setBlockAndUpdate(new BlockPos(x, y, 9),
                            (y == 73 ? Blocks.SEA_LANTERN : x < 0 ? Blocks.PINK_CONCRETE : Blocks.CYAN_CONCRETE).defaultBlockState());
                    fixtureLevel.setBlockAndUpdate(new BlockPos(x + (x < 0 ? -1 : 1), y, 10), Blocks.OAK_LOG.defaultBlockState());
                }
            }
        }
        // Creative mode prevents this synthetic observer from provoking combat.
        // It does not grant operator permission; the actual account is exactly op2.
        player.setGameMode(GameType.CREATIVE);
        player.connection.teleport(0.5, 65, 0.5, 0, 0);
        if (!OperatorPersistenceEvidence.enabled()) {
            existingControl = EntityType.ZOMBIE.create(fixtureLevel);
            if (existingControl == null) throw new IllegalStateException("Vanilla zombie is unavailable");
            existingControl.moveTo(3.5, 65, 6.5, 180, 0);
            existingControl.setNoAi(true);
            existingControl.setNoGravity(true);
            existingControl.setPersistenceRequired();
            existingControl.setCustomName(Component.literal("Existing unassigned control"));
            // Intentionally join only. No finalize, assignment, state loader or rule tag writes.
            if (!fixtureLevel.addFreshEntity(existingControl)) throw new IllegalStateException("Join-only control could not be added");
            initialControl = describe(existingControl);
            if (initialControl.get("owned").getAsBoolean() || initialControl.get("checked").getAsBoolean())
                throw new IllegalStateException("Join-only control was unexpectedly assigned or marked checked");
        }
        initialized = true;
        if (OperatorNaturalEvidence.enabled()) OperatorNaturalEvidence.initialize(player);
        if (OperatorPersistenceEvidence.enabled()) OperatorPersistenceEvidence.initialize(player);
        if (EntityExclusionEvidence.enabled()) EntityExclusionEvidence.initialize(player);
        if (TraitCountEvidence.enabled()) TraitCountEvidence.initialize(player);
        observedConfig = activeJson().toString();
        JsonObject initial = observe(player, "login");
        snapshots.add(initial.deepCopy()); lastObservation = initial;
        log("fixture_login", initial);
        writeReport();
        System.out.println("STELLAR_EDITOR_SCENE_READY synthetic_user=" + USER + " permissionLevel=2 boot=" + BOOT);
    }

    private static void grantLevelTwo(ServerPlayer player) {
        var list = player.serverLevel().getServer().getPlayerList();
        list.getOps().add(new ServerOpListEntry(player.getGameProfile(), 2, false));
        list.sendPlayerPermissionLevel(player);
        player.serverLevel().getServer().getCommands().sendCommands(player);
        if (!player.hasPermissions(2) || player.hasPermissions(3))
            throw new IllegalStateException("Synthetic operator permission is not exactly level 2");
    }

    private static JsonObject identity(ServerPlayer player) throws Exception {
        JsonObject info = new JsonObject(), versions = new JsonObject();
        ModList.get().getMods().forEach(mod -> versions.addProperty(mod.getModId(), mod.getVersion().toString()));
        info.add("versions", versions);
        requireVersion(versions, "minecraft", "1.21.1");
        requireVersion(versions, "neoforge", "21.1.249");
        if (Boolean.getBoolean("stellarmobs.evidence.editorVisibility") || OperatorNaturalEvidence.enabled() || OperatorPersistenceEvidence.enabled() || EntityExclusionEvidence.enabled() || TraitCountEvidence.enabled()) {
            requireVersion(versions, "stellarmobs", Boolean.getBoolean("stellarmobs.evidence.editorBanner") || OperatorNaturalEvidence.enabled() || OperatorPersistenceEvidence.enabled() || EntityExclusionEvidence.enabled() || TraitCountEvidence.enabled() ? "0.1.0-test.7" : "0.1.0-test.6");
            if (!versions.keySet().equals(Set.of("minecraft", "neoforge", "stellarmobs", "stellarmobsevidence")))
                throw new IllegalStateException("Unexpected dependency in the approved standalone editor fixture: " + versions.keySet());
        }
        if (Runtime.version().feature() != 21) throw new IllegalStateException("Expected Java 21");
        String profile = System.getenv("STELLAR_EDITOR_PROFILE");
        if (!Set.of("standalone", "opac033").contains(Objects.toString(profile, "")))
            throw new IllegalStateException("Missing or unsupported editor evidence profile");
        if (profile.equals("opac033")) {
            requireVersion(versions, "openpartiesandclaims", "0.33.0");
            info.add("opacArtifact", artifact("openpartiesandclaims"));
        } else if (ModList.get().isLoaded("openpartiesandclaims"))
            throw new IllegalStateException("Standalone evidence unexpectedly loaded OPAC");
        JsonObject production = VisualEvidence.productionArtifact();
        if (!production.has("matchedWorkflowJar") || !production.get("matchedWorkflowJar").getAsBoolean())
            throw new IllegalStateException("Editor evidence requires the exact workflow production JAR hash");
        info.add("loadedProductionArtifact", production.deepCopy());
        info.addProperty("profile", profile);
        info.addProperty("javaRuntime", System.getProperty("java.runtime.version"));
        info.addProperty("javaVendor", System.getProperty("java.vendor"));
        info.addProperty("dedicatedServer", true);
        info.addProperty("serverIp", player.getServer().getLocalIp());
        info.addProperty("syntheticUser", USER);
        info.addProperty("commit", Objects.toString(System.getenv("GITHUB_SHA"), "unknown"));
        info.addProperty("githubRunId", Objects.toString(System.getenv("GITHUB_RUN_ID"), "unknown"));
        info.addProperty("githubRunAttempt", Objects.toString(System.getenv("GITHUB_RUN_ATTEMPT"), "unknown"));
        info.addProperty("scope", "One uninterrupted disposable hosted server/client session; real production editor requests and ordinary no-NBT client summon; no config apply/load or engine assignment/state calls by this observer.");
        if (OperatorNaturalEvidence.enabled()) info.addProperty("scope", "Native operator K/editor Apply supplies the rules; actual NaturalSpawner events supply every test subject. Generated arena and post-observation display staging only; no summons or fixture configuration writes.");
        if (OperatorPersistenceEvidence.enabled()) info.addProperty("scope", "One native operator Spawn chance save, normal dedicated-server stop/restart in the same generated world, then read-only native K editor. No natural-spawn or UI matrix rerun; no fixture config writes.");
        if (EntityExclusionEvidence.enabled()) info.addProperty("scope", "Native Mobs Entity enabled exclusion plus matched fresh zombie through actual NaturalSpawner; global settings fixed between subjects. Generated arena and post-observation display only; no spawn substitution or fixture config writes.");
        if (TraitCountEvidence.enabled()) info.addProperty("scope", "Native Maximum traits 2 versus 3 on actual eligible natural zombies, minimum 2 and nested-tier chances 0 held fixed. One matched control in the existing hosted arena; no production config writes, spawn substitution or matrix rerun.");
        try {
            info.addProperty("configStoreCodeSource", Objects.toString(ConfigStore.class.getProtectionDomain().getCodeSource().getLocation()));
        } catch (RuntimeException unavailable) { info.addProperty("configStoreCodeSourceError", unavailable.toString()); }
        return info;
    }

    private static void requireVersion(JsonObject versions, String mod, String version) {
        if (!versions.has(mod) || !version.equals(versions.get(mod).getAsString()))
            throw new IllegalStateException("Expected " + mod + " " + version + "; observed " + versions.get(mod));
    }

    private static JsonObject artifact(String mod) throws Exception {
        var file = ModList.get().getModFileById(mod);
        if (file == null) throw new IllegalStateException("Missing artifact for " + mod);
        Path path = file.getFile().getFilePath();
        if (!Files.isRegularFile(path) || !path.getFileName().toString().endsWith(".jar"))
            throw new IllegalStateException("Expected packaged dependency JAR for " + mod);
        JsonObject result = new JsonObject();
        result.addProperty("loadedJar", path.getFileName().toString());
        result.addProperty("loadedJarSha256", sha256(Files.readAllBytes(path)));
        result.addProperty("bytes", Files.size(path));
        return result;
    }

    private static JsonObject observe(ServerPlayer player, String phase) throws Exception {
        JsonObject result = new JsonObject();
        result.addProperty("phase", phase); result.addProperty("bootNonce", BOOT);
        result.addProperty("tick", (long) player.getServer().getTickCount());
        result.addProperty("gameTime", player.serverLevel().getGameTime());
        result.addProperty("permissionLevel", permissionLevel(player));
        result.add("permissions", permissionRecord(player));
        JsonObject active = activeJson(), disk = disk(player.getServer());
        result.add("active", active); result.add("disk", disk);
        result.addProperty("activeMatchesDisk", disk.has("config") && active.equals(disk.get("config")));
        JsonArray validation = new JsonArray(); ConfigStore.get().validate().forEach(validation::add);
        result.add("validation", validation);
        result.add("loadedProductionArtifact", metadata.get("loadedProductionArtifact").deepCopy());
        JsonArray changed = new JsonArray();
        Set<String> keys = new TreeSet<>(baseline.keySet()); keys.addAll(active.keySet());
        Set<String> editable = OperatorNaturalEvidence.enabled()
                ? Set.of("enabled", "spawnChance", "revision", "maxActivePerLevel", "maxHealth")
                : OperatorPersistenceEvidence.enabled() ? Set.of("spawnChance", "revision") : Set.of("enabled", "spawnChance", "revision");
        if (TraitCountEvidence.enabled()) {
            if (!TraitCountEvidence.unrelatedEqual(baseline, active)) changed.add("outside_native_trait_count_scope");
        } else if (EntityExclusionEvidence.enabled()) {
            if (!EntityExclusionEvidence.unrelatedEqual(baseline, active)) changed.add("outside_native_zombie_exclusion_scope");
        } else for (String key : keys) if (!editable.contains(key)
                && !Objects.equals(baseline.get(key), active.get(key))) changed.add(key);
        result.add("unexpectedChangedFields", changed);
        result.addProperty("safeguardsUnchanged", changed.isEmpty());
        JsonObject safeguards = new JsonObject();
        safeguards.addProperty("legacyPresent", StellarEngine.legacyPresent());
        safeguards.addProperty("blockWhenLegacyInstalled", ConfigStore.get().blockWhenLegacyInstalled);
        safeguards.add("deniedDimensions", active.get("deniedDimensions").deepCopy());
        safeguards.add("deniedPersistentTags", active.get("deniedPersistentTags").deepCopy());
        result.add("safeguards", safeguards);
        if (existingControl != null) result.add("existingControl", existingRecord());
        result.add("spawnEvents", spawnEvents.deepCopy());
        JsonArray mobs = new JsonArray();
        for (Mob mob : summoned.values()) {
            JsonObject current = describe(mob);
            current.addProperty("finalizeObserved", finalized.containsKey(mob.getUUID()));
            current.addProperty("joinObserved", joined.contains(mob.getUUID()));
            current.addProperty("spawnType", finalized.getOrDefault(mob.getUUID(), "unobserved"));
            mobs.add(current);
        }
        result.add("spawnedMobs", mobs);
        if (OperatorNaturalEvidence.enabled()) result.add("natural", OperatorNaturalEvidence.summary());
        if (OperatorPersistenceEvidence.enabled()) result.add("persistence", OperatorPersistenceEvidence.summary());
        if (EntityExclusionEvidence.enabled()) result.add("entity", EntityExclusionEvidence.summary());
        if (TraitCountEvidence.enabled()) result.add("count", TraitCountEvidence.summary());
        // Read only: expose the production throttle deadline without clearing or advancing it.
        try {
            Field field = StellarNetwork.class.getDeclaredField("requests"); field.setAccessible(true);
            Object values = field.get(null);
            if (!(values instanceof Map<?, ?> map)) throw new IllegalStateException("Unexpected throttle field type");
            Object deadline = map.get(player.getUUID());
            result.addProperty("productionRequestDeadline", deadline instanceof Number n ? n.longValue() : -1L);
            result.addProperty("productionThrottleReadOnly", true);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            result.addProperty("productionThrottleObservationError", unavailable.toString());
        }
        return result;
    }

    private static JsonObject existingRecord() {
        JsonObject result = describe(existingControl);
        result.addProperty("baselineRawPersistentData", initialControl.get("rawPersistentData").getAsString());
        result.add("baselineMaxHealth", initialControl.get("maxHealth"));
        result.addProperty("unchanged", Objects.equals(result.get("rawPersistentData"), initialControl.get("rawPersistentData"))
                && Objects.equals(result.get("maxHealth"), initialControl.get("maxHealth"))
                && !result.get("owned").getAsBoolean() && !result.get("checked").getAsBoolean()
                && result.get("alive").getAsBoolean());
        return result;
    }

    private static JsonObject activeJson() { return StellarConfig.GSON.toJsonTree(ConfigStore.get()).getAsJsonObject(); }

    private static JsonObject disk(MinecraftServer server) throws Exception {
        Path path = server.getWorldPath(LevelResource.ROOT).resolve("serverconfig/stellarmobs.json");
        JsonObject result = new JsonObject(); result.addProperty("exists", Files.isRegularFile(path));
        result.addProperty("relativePath", "serverconfig/stellarmobs.json");
        if (!Files.isRegularFile(path)) return result;
        long size = Files.size(path); result.addProperty("bytes", size);
        if (size > MAX_REPLY) throw new IllegalStateException("Observed preset file exceeds the production size limit");
        byte[] bytes = Files.readAllBytes(path); result.addProperty("sha256", sha256(bytes));
        JsonElement parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        if (!parsed.isJsonObject()) throw new IllegalStateException("Observed preset file is not a JSON object");
        result.add("config", parsed);
        return result;
    }

    private static String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static int permissionLevel(ServerPlayer player) {
        for (int level = 4; level >= 1; level--) if (player.hasPermissions(level)) return level;
        return 0;
    }

    private static JsonObject permissionRecord(ServerPlayer player) {
        JsonObject result = new JsonObject(); result.addProperty("permissionLevel", permissionLevel(player));
        result.addProperty("hasLevel2", player.hasPermissions(2)); result.addProperty("hasLevel3", player.hasPermissions(3));
        return result;
    }

    private static JsonObject describe(Mob mob) {
        JsonObject result = new JsonObject();
        result.addProperty("uuid", mob.getUUID().toString()); result.addProperty("entityId", mob.getId());
        result.addProperty("entityType", BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
        result.addProperty("alive", mob.isAlive()); result.addProperty("removed", mob.isRemoved());
        result.addProperty("x", mob.getX()); result.addProperty("y", mob.getY()); result.addProperty("z", mob.getZ());
        result.addProperty("health", mob.getHealth()); result.addProperty("maxHealth", mob.getMaxHealth());
        var persistent = mob.getPersistentData();
        result.addProperty("owned", persistent.contains(MobState.KEY));
        result.addProperty("checked", persistent.getBoolean("stellarmobs_checked"));
        result.addProperty("rawPersistentData", persistent.toString());
        result.addProperty("legacyOwned", StellarEngine.legacyOwned(mob));
        JsonArray traits = new JsonArray();
        var list = persistent.getCompound(MobState.KEY).getList("traits", Tag.TAG_STRING);
        for (int index = 0; index < list.size(); index++) traits.add(list.getString(index));
        result.add("traits", traits);
        return result;
    }

    private static boolean observedMob(Mob mob) {
        if (OperatorNaturalEvidence.enabled() || OperatorPersistenceEvidence.enabled() || EntityExclusionEvidence.enabled() || TraitCountEvidence.enabled()) return false;
        if (!initialized || mob.level() != fixtureLevel || mob == existingControl || mob.getType() != EntityType.ZOMBIE) return false;
        return summoned.containsKey(mob.getUUID()) || mob.distanceToSqr(0.5, 65, 6.5) < 0.25;
    }

    private static void recordSpawn(Mob mob, String stage, String spawnType, boolean canceled) throws Exception {
        if (summoned.size() >= 4 && !summoned.containsKey(mob.getUUID())) throw new IllegalStateException("Unexpected extra synthetic command spawns");
        summoned.put(mob.getUUID(), mob);
        if (spawnType != null) finalized.put(mob.getUUID(), spawnType);
        if (stage.equals("join")) joined.add(mob.getUUID());
        JsonObject record = describe(mob);
        record.addProperty("stage", stage); record.addProperty("tick", (long) fixtureServer.getTickCount());
        record.addProperty("gameTime", fixtureLevel.getGameTime());
        record.addProperty("spawnType", spawnType == null ? finalized.getOrDefault(mob.getUUID(), "unobserved") : spawnType);
        record.addProperty("eventCanceled", canceled);
        record.addProperty("newSpawnRulesEnabled", ConfigStore.get().enabled);
        record.addProperty("configRevision", ConfigStore.get().revision);
        record.addProperty("eligibleForNewAtObservation", StellarEngine.eligibleForNew(mob));
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        var rule = ConfigStore.get().rule(id);
        record.addProperty("globalSpawnChance", ConfigStore.get().spawnChance);
        record.addProperty("entitySpawnChance", rule.spawnChance);
        record.addProperty("effectiveSpawnChance", rule.spawnChance >= 0 ? rule.spawnChance : ConfigStore.get().spawnChance);
        record.addProperty("entityEnabled", rule.enabled);
        record.addProperty("maxActivePerLevel", ConfigStore.get().maxActivePerLevel);
        JsonArray pool = new JsonArray();
        for (Trait trait : Trait.values()) if (trait.implemented() && ConfigStore.get().trait(trait).enabled
                && ConfigStore.get().trait(trait).weight > 0 && (rule.allow.isEmpty() || rule.allow.contains(trait.id()))
                && !rule.deny.contains(trait.id())) pool.add(trait.id());
        record.add("eligibleTraitPool", pool);
        if (spawnEvents.size() >= 32) throw new IllegalStateException("Spawn event evidence limit reached");
        spawnEvents.add(record); log("spawn", record);
    }

    private static void log(String kind, JsonObject detail) throws Exception {
        if (!scopeVerified) return;
        if (++events > MAX_EVENTS) throw new IllegalStateException("Evidence event limit reached");
        JsonObject event = new JsonObject(); event.addProperty("kind", kind); event.addProperty("bootNonce", BOOT);
        event.addProperty("tick", fixtureServer == null ? -1 : fixtureServer.getTickCount()); event.add("detail", detail.deepCopy());
        Files.createDirectories(DIRECTORY);
        Files.writeString(DIRECTORY.resolve("server-events.jsonl"), event + "\n", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private static void writeReport() throws Exception {
        if (!scopeVerified) return;
        JsonObject report = new JsonObject();
        report.addProperty("status", errors.isEmpty() ? (finished ? "observed" : "running") : "failed");
        report.addProperty("observationsOnly", true);
        report.addProperty("scenario", TraitCountEvidence.enabled() ? "native_trait_count_maximum" : EntityExclusionEvidence.enabled() ? "native_entity_exclusion" : OperatorNaturalEvidence.enabled() ? "operator_to_natural_spawn" : OperatorPersistenceEvidence.enabled() ? "operator_setting_persistence" : "editor_apply_reload"); report.addProperty("bootNonce", BOOT);
        if (metadata != null) report.add("metadata", metadata.deepCopy());
        if (baseline != null) report.add("baseline", baseline.deepCopy());
        report.add("snapshots", snapshots.deepCopy()); report.add("spawnEvents", spawnEvents.deepCopy());
        report.add("errors", errors.deepCopy());
        if (lastObservation != null) report.add("lastObservation", lastObservation.deepCopy());
        Files.createDirectories(DIRECTORY);
        Files.writeString(DIRECTORY.resolve("server.json"), StellarConfig.GSON.toJson(report));
    }

    private static void recordFailure(Exception failure) {
        if (errors.size() < 16) errors.add(failure.toString());
        System.err.println("STELLAR_EDITOR_EVIDENCE_FAILED " + failure);
        try { writeReport(); } catch (Exception writeFailure) { System.err.println("STELLAR_EDITOR_REPORT_WRITE_FAILED " + writeFailure); }
    }

    public static final class Observers {
        @SubscribeEvent public void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
            if (!(event.getEntity() instanceof ServerPlayer player) || !synthetic(player)) return;
            try { login(player); }
            catch (Exception failure) { initializationError = failure.toString(); recordFailure(failure); }
        }
        @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
        public void beforeFinalize(FinalizeSpawnEvent event) {
            if (!observedMob(event.getEntity())) return;
            try { recordSpawn(event.getEntity(), "finalize_before", event.getSpawnType().name(), event.isCanceled()); }
            catch (Exception failure) { recordFailure(failure); }
        }
        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public void afterFinalize(FinalizeSpawnEvent event) {
            if (!observedMob(event.getEntity())) return;
            try { recordSpawn(event.getEntity(), "finalize_after", event.getSpawnType().name(), event.isCanceled()); }
            catch (Exception failure) { recordFailure(failure); }
        }
        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public void joined(EntityJoinLevelEvent event) {
            if (event.getLevel().isClientSide || !(event.getEntity() instanceof Mob mob)) return;
            try {
                if (mob == existingControl) {
                    JsonObject record = describe(mob); record.addProperty("stage", "existing_control_join");
                    record.addProperty("eventCanceled", event.isCanceled()); log("existing_control_join", record);
                } else if (observedMob(mob)) recordSpawn(mob, "join", null, event.isCanceled());
            } catch (Exception failure) { recordFailure(failure); }
        }
        @SubscribeEvent public void tick(ServerTickEvent.Post event) {
            if (!initialized || finished || event.getServer() != fixtureServer) return;
            String active = activeJson().toString();
            if (active.equals(observedConfig)) return;
            observedConfig = active;
            try {
                JsonObject record = observe(fixturePlayer, "observed_active_change");
                log("active_config_change", record);
            } catch (Exception failure) { recordFailure(failure); }
        }
    }
}
