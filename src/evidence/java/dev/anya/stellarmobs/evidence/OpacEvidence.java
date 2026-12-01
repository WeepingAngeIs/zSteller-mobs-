package dev.anya.stellarmobs.evidence;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.anya.stellarmobs.config.StellarConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.world.level.GameRules;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Isolated hosted scenario on a real DedicatedServer with its ordinary profile services. */
public final class OpacEvidence {
    private static int ticks;
    private static boolean finished;
    private OpacEvidence() {}

    public static void tick(ServerTickEvent.Post event) {
        if (finished || !Boolean.getBoolean("stellarmobs.evidence.opac") || ++ticks < 20) return;
        finished = true;
        var server = event.getServer();
        JsonObject result = new JsonObject();
        result.addProperty("status", "failed");
        result.addProperty("scenario", "opac_claim_boundary");
        result.addProperty("scope", "Shared public-API claim assertions on an ordinary isolated dedicated server; synthetic entities and claim only. Not full-pack compatibility or a GameTestServer run.");
        result.addProperty("minecraft", "1.21.1"); result.addProperty("neoforge", "21.1.249");
        result.addProperty("commit", Objects.toString(System.getenv("GITHUB_SHA"), "unknown"));
        result.addProperty("githubRunId", Objects.toString(System.getenv("GITHUB_RUN_ID"), "unknown"));
        result.addProperty("githubRunAttempt", Objects.toString(System.getenv("GITHUB_RUN_ATTEMPT"), "unknown"));
        result.addProperty("testJarSha256", Objects.toString(System.getenv("STELLAR_TEST_JAR_SHA256"), "missing"));
        result.addProperty("dedicatedServer", server instanceof DedicatedServer);
        result.addProperty("profileCachePresent", server.getProfileCache() != null);
        result.addProperty("opacVersion", ModList.get().getModContainerById("openpartiesandclaims")
                .map(c -> c.getModInfo().getVersion().toString()).orElse("missing"));
        int[] assertions = {0};
        try {
            if (!(server instanceof DedicatedServer) || server.getProfileCache() == null)
                throw new IllegalStateException("OPAC evidence requires ordinary dedicated-server profile services");
            var artifact = VisualEvidence.productionArtifact();
            result.add("loadedProductionArtifact", artifact.deepCopy());
            if (!artifact.get("matchedWorkflowJar").getAsBoolean())
                throw new IllegalStateException("OPAC evidence requires the workflow's exact production JAR hash");
            var level = server.overworld();
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
            // Both sides of one original empty-air boundary are loaded normally.
            // No OPAC or Minecraft service is mocked, injected, or patched.
            BlockPos origin = new BlockPos(7, 80, 7);
            level.getChunk(origin.getX() >> 4, origin.getZ() >> 4);
            level.getChunk((origin.getX() >> 4) + 1, origin.getZ() >> 4);
            String version = ProtectionGameTests.runClaimScenario(level, origin, (condition, message) -> {
                if (!condition) throw new AssertionError(message);
                assertions[0]++;
            });
            result.addProperty("opacVersion", version);
            result.addProperty("status", "passed");
            JsonArray checks = new JsonArray();
            for (String check : List.of("direct_attack_allowed_outside", "direct_attack_blocked_inside",
                    "actual_splash_applies_outside", "actual_splash_excludes_inside",
                    "pickup_allowed_outside", "pickup_blocked_inside",
                    "directional_current_target_blocked_inside", "directional_current_target_launches_outside")) checks.add(check);
            result.add("checks", checks);
        } catch (Exception | AssertionError failure) {
            result.addProperty("error", failure.toString());
            System.err.println("STELLAR_OPAC_DEDICATED_RESULT: FAILED " + failure);
            failure.printStackTrace(System.err);
        }
        result.addProperty("assertionsPassed", assertions[0]);
        try {
            Path directory = Path.of("stellar-opac-evidence");
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("result.json"), StellarConfig.GSON.toJson(result));
            System.out.println("STELLAR_OPAC_DEDICATED_RESULT: " + result.get("status").getAsString()
                    + " assertions=" + assertions[0]);
        } catch (Exception failure) {
            System.err.println("STELLAR_OPAC_DEDICATED_RESULT: report write failed " + failure);
            failure.printStackTrace(System.err);
        } finally {
            server.halt(false);
        }
    }
}
