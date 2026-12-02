package dev.anya.stellarmobs.evidence;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.anya.stellarmobs.config.ConfigStore;
import dev.anya.stellarmobs.config.StellarConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Read-only config observer plus normal stop request. Only the production
 * native editor writes the preset; boot two never reconstructs world/config. */
public final class OperatorPersistenceEvidence {
    public static final double CHANCE = 0.375;
    private static final int BOOT = Integer.getInteger("stellarmobs.evidence.operatorPersistence.boot", 1);
    private static final String NONCE = UUID.randomUUID().toString();
    private static final Path DIR = Path.of("stellar-editor-evidence");
    private static final Path CHECKPOINT = DIR.resolve("persistence-checkpoint.json");
    private static final BlockPos MARKER = new BlockPos(4, 64, 0);
    private static final JsonArray errors = new JsonArray();
    private static ServerPlayer player;
    private static ServerLevel level;
    private static JsonObject initial, checkpoint, comparison;
    private static String phase = "waiting_login";
    private static int shutdown = -1;
    private static boolean normalStopRequested;
    private OperatorPersistenceEvidence() {}
    public static boolean enabled() { return Boolean.getBoolean("stellarmobs.evidence.operatorPersistence"); }
    public static int boot() { return BOOT; }
    public static void register() { NeoForge.EVENT_BUS.addListener(OperatorPersistenceEvidence::tick); }

    /** EditorFlowEvidence verifies account, branch, GitHub-hosted runner,
     * loopback dedicated server and fixed directory before calling this. */
    public static void initialize(ServerPlayer p) throws Exception {
        require(enabled() && (BOOT == 1 || BOOT == 2) && player == null, "Invalid persistence boot");
        require(!OperatorNaturalEvidence.enabled(), "Natural scenarios must remain disabled");
        player = p; level = p.serverLevel(); initial = config();
        require(OperatorNaturalEvidence.SHA.equals(VisualEvidence.productionArtifact().get("loadedJarSha256").getAsString()), "Not exact test.7");
        require(!level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) && !ConfigStore.get().enabled,
                "Spawning must stay paused for this persistence-only experiment");
        if (BOOT == 1) {
            require(!Files.exists(CHECKPOINT) && ConfigStore.get().revision == 0 && ConfigStore.get().spawnChance != CHANCE,
                    "First boot is not a fresh packaged preset");
            level.setBlockAndUpdate(MARKER, Blocks.GOLD_BLOCK.defaultBlockState());
            phase = "awaiting_native_apply";
        } else {
            require(Files.isRegularFile(CHECKPOINT) && Files.size(CHECKPOINT) < 131072, "Missing bounded first-boot checkpoint");
            checkpoint = JsonParser.parseString(Files.readString(CHECKPOINT)).getAsJsonObject();
            verifyRestored(); phase = "restored_before_editor";
        }
        write();
    }

    public static void action(String action) throws Exception {
        require(player != null && errors.isEmpty(), "Persistence observer unavailable");
        if (action.equals("persistence:checkpoint")) {
            require(BOOT == 1 && phase.equals("awaiting_native_apply"), "Checkpoint out of sequence");
            JsonObject current = config(); requireSingleSetting(initial, current);
            checkpoint = new JsonObject(); checkpoint.add("originalConfig", initial.deepCopy()); checkpoint.add("savedConfig", current);
            checkpoint.addProperty("configSha256", diskHash()); checkpoint.addProperty("worldSeed", level.getSeed());
            checkpoint.addProperty("gameTime", level.getGameTime()); checkpoint.addProperty("bootNonce", NONCE);
            checkpoint.addProperty("processId", ProcessHandle.current().pid());
            checkpoint.addProperty("processStartMillis", java.lang.management.ManagementFactory.getRuntimeMXBean().getStartTime());
            checkpoint.addProperty("worldPath", level.getServer().getWorldPath(LevelResource.ROOT).toRealPath().toString());
            checkpoint.addProperty("syntheticPlayerUuid", player.getUUID().toString());
            Files.createDirectories(DIR); Files.writeString(CHECKPOINT, StellarConfig.GSON.toJson(checkpoint));
            phase = "saved_before_restart";
        } else if (action.equals("persistence:finish")) {
            require(phase.equals(BOOT == 1 ? "saved_before_restart" : "restored_before_editor"), "Persistence finish out of sequence");
            require(config().equals(checkpoint.getAsJsonObject("savedConfig"))
                    && diskHash().equals(checkpoint.get("configSha256").getAsString()), "Config changed after native evidence");
            if (BOOT == 2) verifyRestored();
            phase = "passed"; shutdown = 100;
        } else throw new IllegalArgumentException("Unknown persistence action");
        write();
    }

    private static void requireSingleSetting(JsonObject before, JsonObject after) {
        require(after.get("spawnChance").getAsDouble() == CHANCE && after.get("revision").getAsLong() == 1,
                "Native Apply did not save the one requested setting at revision 1");
        JsonObject a = before.deepCopy(), b = after.deepCopy();
        a.remove("spawnChance"); b.remove("spawnChance"); a.remove("revision"); b.remove("revision");
        require(a.equals(b), "Unrelated rules changed with Spawn chance");
    }

    private static void verifyRestored() throws Exception {
        requireSingleSetting(checkpoint.getAsJsonObject("originalConfig"), config());
        require(config().equals(checkpoint.getAsJsonObject("savedConfig"))
                && diskHash().equals(checkpoint.get("configSha256").getAsString()), "Restart did not restore exact saved config bytes/value");
        require(!NONCE.equals(checkpoint.get("bootNonce").getAsString())
                && ProcessHandle.current().pid() != checkpoint.get("processId").getAsLong()
                && java.lang.management.ManagementFactory.getRuntimeMXBean().getStartTime() > checkpoint.get("processStartMillis").getAsLong(),
                "Not a distinct later dedicated-server JVM");
        require(level.getSeed() == checkpoint.get("worldSeed").getAsLong()
                && level.getGameTime() >= checkpoint.get("gameTime").getAsLong()
                && level.getBlockState(MARKER).is(Blocks.GOLD_BLOCK)
                && level.getServer().getWorldPath(LevelResource.ROOT).toRealPath().toString().equals(checkpoint.get("worldPath").getAsString())
                && player.getUUID().toString().equals(checkpoint.get("syntheticPlayerUuid").getAsString()), "Saved world or synthetic identity was replaced");
        comparison = new JsonObject();
        for (String key : new String[]{"sameConfigBytes", "sameConfigValues", "unrelatedRulesUnchanged", "distinctLaterServerProcess",
                "sameWorldPathAndSeed", "savedMarkerLoadedWithoutReconstruction", "sameSyntheticIdentity", "spawningStillPaused"}) comparison.addProperty(key, true);
    }

    private static JsonObject config() { return StellarConfig.GSON.toJsonTree(ConfigStore.get()).getAsJsonObject(); }
    private static String diskHash() throws Exception {
        Path path = level.getServer().getWorldPath(LevelResource.ROOT).resolve("serverconfig/stellarmobs.json");
        require(Files.isRegularFile(path) && Files.size(path) < 131072, "Saved preset missing or oversized");
        byte[] bytes = Files.readAllBytes(path);
        require(JsonParser.parseString(new String(bytes, java.nio.charset.StandardCharsets.UTF_8)).equals(config()), "Server active rules differ from saved preset");
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    public static JsonObject summary() throws Exception {
        JsonObject r = new JsonObject(); r.addProperty("phase", phase); r.addProperty("boot", BOOT);
        r.addProperty("bootNonce", NONCE); r.addProperty("processId", ProcessHandle.current().pid());
        r.addProperty("processStartMillis", java.lang.management.ManagementFactory.getRuntimeMXBean().getStartTime());
        r.addProperty("normalStopRequested", normalStopRequested); r.add("errors", errors.deepCopy());
        if (player != null) { r.addProperty("worldSeed", level.getSeed()); r.addProperty("gameTime", level.getGameTime()); r.addProperty("configSha256", diskHash()); }
        if (checkpoint != null) r.add("checkpoint", checkpoint.deepCopy());
        if (comparison != null) r.add("restartComparison", comparison.deepCopy());
        return r;
    }
    private static void write() throws Exception {
        JsonObject r = summary(); r.add("loadedProductionArtifact", VisualEvidence.productionArtifact());
        if (initial != null) r.add("initialConfig", initial.deepCopy());
        r.addProperty("scope", "One native Spawn chance save; same generated world/config through a normal server exit and new JVM; reopened native editor reads it. No fixture config apply/load/write, natural-spawn trial or UI matrix.");
        Files.createDirectories(DIR); Files.writeString(DIR.resolve("persistence-server-" + BOOT + ".json"), StellarConfig.GSON.toJson(r));
    }
    private static void tick(ServerTickEvent.Post event) {
        if (player == null || event.getServer() != level.getServer() || shutdown < 0) return;
        try {
            if (--shutdown <= 0) {
                shutdown = -1; normalStopRequested = true; write();
                System.out.println("STELLAR_OPERATOR_PERSISTENCE_NORMAL_STOP boot=" + BOOT + " pid=" + ProcessHandle.current().pid());
                event.getServer().halt(false);
            }
        } catch (Exception e) { errors.add(e.toString()); phase = "failed"; System.err.println("STELLAR_PERSISTENCE_FAILED " + e); }
    }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
}
