package dev.anya.stellarmobs.evidence;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.anya.stellarmobs.client.StellarAdminScreen;
import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.network.StellarNetwork;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * Hosted-only interaction reproduction. The production JAR owns every editor
 * widget, input responder, admin packet, validation, save and reload operation.
 * This fixture dispatches public screen input events and observes their result.
 * It never calls presentation helpers, widget setters, or ConfigStore.apply.
 */
public final class EditorFlowClient {
    private static final String BASELINE_SHA = "924cb0ea761e2e8b2329052a7b187e6ea135f4fd91b1fa58b93576fe494dc9ad";
    private static final String USER = "StellarEditor";
    private static final long TOTAL_LIMIT_NANOS = 420_000_000_000L;
    private static final Deque<Step> steps = new ArrayDeque<>();
    private static final JsonArray events = new JsonArray();
    private static final JsonArray captures = new JsonArray();
    private static final JsonObject observations = new JsonObject();
    private static final JsonObject results = new JsonObject();
    private static Step current;
    private static Path directory;
    private static long startedNanos, worldReadyNanos;
    private static int ticks;
    private static boolean configured, finished, failurePending;
    private static String phase = "waiting_world", failure;
    private static long failureDeadline;
    private static JsonObject failureDiagnostic;
    private static boolean failureFramePending;
    private static JsonObject identity, baseline, accepted, lastEditor, latestHud = new JsonObject();
    private static JsonObject latestObservation, nonopBefore, rapidProbe, rapidAnchor;
    private static JsonObject rapidSavedReply, rapidPostSaveReloadReply, rapidPostSaveReloadProbe;
    private static long editorSerial, expectedRevision, lastEditorTick;
    private static String pendingServerAction;
    private static JsonObject serverReply;
    private static long serverSerial;
    private static boolean rapidArmed, rapidSubmitted, rapidTimedOut;
    private static long rapidApplySerial, rapidApplyNanos;
    private static int rapidApplyTick;
    private static long rapidSavedSerial, rapidPostSaveReloadSerial;
    private static int rapidSavedTick, rapidPostSaveReloadTick;
    private static boolean rapidPostSaveReloadWaiting;
    private static String rapidClassification;
    private static int freshEntityId = -1;
    private static Capture capture;
    private static boolean captureWritten;
    private static String lastState = "";
    private static final boolean VISIBILITY = Boolean.getBoolean("stellarmobs.evidence.editorVisibility");
    private static final boolean COMPACT_ONLY = Boolean.getBoolean("stellarmobs.evidence.editorVisibilityCompactOnly");
    private static final boolean BANNER_ONLY = Boolean.getBoolean("stellarmobs.evidence.editorBanner");
    private static boolean visibilityApplyPending, visibilityReloadPending;
    private static int visibilityScale;
    private static JsonObject visibilitySaved, visibilityReloaded;
    private static long visibilitySavedSerial, visibilityReloadedSerial;
    private static java.lang.reflect.Method cursorMove;
    private static double hoverGuiX = -1, hoverGuiY = -1;

    private record Capture(String filename, String scenario, long earliestNanos) { }
    private static final class Step {
        final String name;
        final long timeoutNanos;
        final Runnable start, finish;
        final BooleanSupplier ready;
        long started;
        Step(String name, long timeoutMillis, Runnable start, BooleanSupplier ready, Runnable finish) {
            this.name = name;
            this.timeoutNanos = timeoutMillis * 1_000_000L;
            this.start = start;
            this.ready = ready;
            this.finish = finish;
        }
    }

    private EditorFlowClient() { }

    public static void register() {
        EditorFlowEvidence.clientResponse = EditorFlowClient::serverResponse;
        NeoForge.EVENT_BUS.addListener(EditorFlowClient::tick);
        NeoForge.EVENT_BUS.addListener(EditorFlowClient::render);
    }

    private static void tick(ClientTickEvent.Post ignored) {
        if (finished || !Boolean.getBoolean("stellarmobs.evidence.editor")) return;
        Minecraft mc = Minecraft.getInstance();
        if (directory == null) directory = mc.gameDirectory.toPath().resolve("stellar-editor-evidence");
        if (startedNanos == 0L) startedNanos = System.nanoTime();
        ticks++;
        try {
            recordState(mc);
            if (failurePending) {
                if (System.nanoTime() >= failureDeadline) {
                    failureDiagnostic.addProperty("captureStatus", "timed_out");
                    stopFailed();
                }
                return;
            }
            require(System.nanoTime() - startedNanos < TOTAL_LIMIT_NANOS, "Client interaction harness exceeded seven minutes in " + phase);
            if (mc.player == null || mc.level == null) {
                if (!configured) worldReadyNanos = 0L;
                return;
            }
            if (mc.screen != null) {
                // Native cursor events keep tooltips away from evidence. Two
                // adjacent positions survive the first ignored event on open.
                double x = hoverGuiX < 0 ? mc.getWindow().getScreenWidth() - 3 - (ticks & 1)
                        : hoverGuiX * mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
                double y = hoverGuiY < 0 ? mc.getWindow().getScreenHeight() - 3
                        : hoverGuiY * mc.getWindow().getScreenHeight() / mc.getWindow().getGuiScaledHeight();
                GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), x, y);
                if (VISIBILITY) {
                    // Xvfb may omit cursor callbacks after a scale change. Feed
                    // the actual Minecraft input callback, never its fields or
                    // a render/presentation helper; record and verify the result.
                    if (cursorMove == null) {
                        cursorMove = mc.mouseHandler.getClass().getDeclaredMethod("onMove", long.class, double.class, double.class);
                        cursorMove.setAccessible(true);
                    }
                    mc.screen.afterMouseAction();
                    cursorMove.invoke(mc.mouseHandler, mc.getWindow().getWindow(), x, y);
                }
            } else {
                mc.player.setYRot(0); mc.player.setXRot(0);
                mc.player.yRotO = 0; mc.player.xRotO = 0;
            }
            if (!configured) {
                if (worldReadyNanos == 0L) {
                    worldReadyNanos = System.nanoTime();
                    log("world_warmup", detail("seconds", 20));
                }
                if (System.nanoTime() - worldReadyNanos < 20_000_000_000L) return;
                configure(mc);
                configured = true;
                plan();
            }
            if (current == null) {
                if (steps.isEmpty()) { finish(); return; }
                current = steps.removeFirst();
                current.started = System.nanoTime();
                phase = current.name;
                log("step_started", detail("name", phase));
                current.start.run();
            }
            require(System.nanoTime() - current.started <= current.timeoutNanos, "Step timed out: " + current.name);
            if (current.ready.getAsBoolean()) {
                current.finish.run();
                log("step_completed", detail("name", current.name));
                current = null;
            }
        } catch (Throwable ex) {
            fail(ex.toString());
        }
    }

    private static void configure(Minecraft mc) {
        require(USER.equals(mc.player.getGameProfile().getName()), "Unexpected synthetic client identity");
        identity = VisualEvidence.productionArtifact().deepCopy();
        require(identity.get("matchedWorkflowJar").getAsBoolean(), "Production JAR does not match the workflow's exact test JAR");
        try {
            var source = StellarAdminScreen.class.getProtectionDomain().getCodeSource();
            identity.addProperty("editorClassCodeSource", source == null ? "unavailable" : Objects.toString(source.getLocation()));
        } catch (RuntimeException unavailable) { identity.addProperty("editorClassCodeSourceError", unavailable.toString()); }
        if (!Boolean.getBoolean("stellarmobs.evidence.editor.expectFix"))
            require(BASELINE_SHA.equals(identity.get("loadedJarSha256").getAsString()), "Baseline reproduction did not load the delivered JAR");
        mc.options.pauseOnLostFocus = false;
        mc.options.hideGui = false;
        mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
        mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL);
        mc.options.fov().set(70);
        mc.options.guiScale().set(2);
        mc.resizeDisplay();
        require(Math.round(mc.getWindow().getGuiScale()) == 2, "GUI scale 2 was not available");
        require(mc.getWindow().getWidth() == 1280 && mc.getWindow().getHeight() == 960, "Expected a 1280 by 960 framebuffer");
        Consumer<String> productionEditor = StellarNetwork.editorHandler;
        StellarNetwork.editorHandler = json -> {
            JsonObject reply = null;
            try {
                reply = JsonParser.parseString(json).getAsJsonObject();
                editorSerial++;
                lastEditorTick = ticks;
                lastEditor = reply.deepCopy();
                log("production_editor_reply", sanitizedReply(reply));
            } catch (RuntimeException ex) { fail("Could not observe production reply: " + ex); }
            finally { productionEditor.accept(json); }
            if (VISIBILITY && !failurePending && reply != null) {
                try {
                    if (visibilityApplyPending) {
                        visibilityApplyPending = false;
                        requireConfigReply(reply, true, 1, expectedRevision + 1, true);
                        visibilitySaved = reply.deepCopy(); visibilitySavedSerial = editorSerial;
                        expectedRevision++; accepted = reply.getAsJsonObject("config").deepCopy();
                        EditorFlowEvidence.request("snapshot:visibility_saved_" + visibilityScale);
                        visibilityReloadPending = true;
                        clickReload();
                        EditorFlowEvidence.request("snapshot:visibility_reloaded_" + visibilityScale);
                    } else if (visibilityReloadPending) {
                        visibilityReloadPending = false;
                        requireConfigReply(reply, true, 1, expectedRevision, false);
                        visibilityReloaded = reply.deepCopy(); visibilityReloadedSerial = editorSerial;
                    }
                } catch (Throwable ex) { fail(ex.toString()); }
                return;
            }
            // The real consumer has rebuilt the actual editor before rapid
            // input is delivered. Candidate checks also reload in the Saved callback.
            if (rapidArmed && !failurePending && reply != null) {
                try {
                    rapidArmed = false;
                    requireConfigReply(reply, false, baselineChance(), expectedRevision, false);
                    edit(true, "1.0");
                    rapidApplySerial = editorSerial;
                    rapidApplyTick = ticks;
                    rapidApplyNanos = System.nanoTime();
                    rapidSubmitted = true;
                    click(button("Apply"));
                    EditorFlowEvidence.request("snapshot:rapid_probe");
                    log("rapid_apply_submitted", detail("replyToApplyClientTicks", ticks - lastEditorTick));
                } catch (Throwable ex) { fail(ex.toString()); }
            } else if (Boolean.getBoolean("stellarmobs.evidence.editor.expectFix") && rapidSubmitted
                    && rapidSavedReply == null && !failurePending && reply != null) {
                try {
                    requireConfigReply(reply, true, 1, expectedRevision + 1, true);
                    rapidSavedReply = reply.deepCopy();
                    rapidSavedSerial = editorSerial;
                    rapidSavedTick = ticks;
                    log("rapid_saved_acknowledgment", sanitizedReply(reply));
                    rapidPostSaveReloadWaiting = true;
                    clickReload();
                    EditorFlowEvidence.request("snapshot:rapid_reload_after_save");
                    log("immediate_reload_after_saved", detail("savedReplyToReloadClientTicks", ticks - rapidSavedTick));
                } catch (Throwable ex) { fail(ex.toString()); }
            } else if (rapidPostSaveReloadWaiting && !failurePending && reply != null) {
                try {
                    requireConfigReply(reply, true, 1, expectedRevision + 1, false);
                    require(reply.getAsJsonObject("config").equals(rapidSavedReply.getAsJsonObject("config")), "Immediate Reload did not retain the just-acknowledged save");
                    rapidPostSaveReloadReply = reply.deepCopy();
                    rapidPostSaveReloadSerial = editorSerial;
                    rapidPostSaveReloadTick = ticks;
                    rapidPostSaveReloadWaiting = false;
                    log("immediate_reload_acknowledgment", sanitizedReply(reply));
                } catch (Throwable ex) { fail(ex.toString()); }
            }
        };
        Consumer<String> productionHud = StellarNetwork.hudHandler;
        StellarNetwork.hudHandler = json -> {
            try { latestHud = JsonParser.parseString(json).getAsJsonObject(); }
            catch (RuntimeException ex) { fail("Could not observe production HUD: " + ex); }
            finally { productionHud.accept(json); }
        };
        log("loaded_production_artifact", identity.deepCopy());
    }

    private static void plan() {
        if (BANNER_ONLY) { planBanner(); return; }
        if (VISIBILITY) { planVisibility(); return; }
        snapshot("initial", observation -> {
            require(observation.get("permissionLevel").getAsInt() == 2, "Initial operator level was not exactly 2");
            baseline = observation.getAsJsonObject("active").deepCopy();
            require(!baseline.get("enabled").getAsBoolean(), "Fresh delivered preset did not start with automatic spawn rules Off");
            expectedRevision = baseline.get("revision").getAsLong();
            accepted = baseline.deepCopy();
            authoritative(observation, accepted);
            results.addProperty("initialRevision", expectedRevision);
        });
        editor("open_with_k", EditorFlowClient::pressK, reply -> {
            requireConfigReply(reply, false, baselineChance(), expectedRevision, false);
            visible(false, baselineChance());
        });
        screenshot("01-initial.png", "Initial authorized editor opened by the production K shortcut; unmodified delivered preset");
        action("stage_primary_edit", () -> { edit(true, "1.0"); visible(true, 1); });
        screenshot("02-staged-on-one.png", "Actual button and EditBox input staged New spawn rules On and Spawn chance 1.0");
        pace("primary_apply");
        snapshot("before_primary_apply", observation -> authoritative(observation, accepted));
        editor("primary_apply", () -> click(button("Apply")), reply -> {
            requireConfigReply(reply, true, 1, expectedRevision + 1, true);
            expectedRevision++;
            accepted = reply.getAsJsonObject("config").deepCopy();
            visible(true, 1);
            results.addProperty("primarySaveAcknowledged", true);
        });
        snapshot("primary_saved", observation -> authoritative(observation, accepted));
        screenshot("03-primary-saved.png", "Real Saved acknowledgment, incremented revision and On / 1.0 editor after Apply");
        pace("primary_reload");
        editor("primary_reload", EditorFlowClient::clickReload, reply -> {
            requireConfigReply(reply, true, 1, expectedRevision, false);
            visible(true, 1);
        });
        snapshot("primary_reloaded", observation -> {
            authoritative(observation, accepted);
            results.addProperty("pacedApplyReload", "passed");
        });
        screenshot("04-primary-reloaded.png", "Authoritative Reload preserved On / 1.0 and the saved revision");
        action("close_before_fresh_spawn", () -> click(button("Close")));
        action("summon_without_nbt", () -> {
            require(Minecraft.getInstance().screen == null, "Editor did not close before the normal summon");
            String command = "summon minecraft:zombie 0.5 65 6.5";
            log("client_command", detail("command", command));
            Minecraft.getInstance().player.connection.sendCommand(command);
        });
        delay("allow_normal_spawn", 600);
        snapshot("fresh_spawn", EditorFlowClient::assertFreshSpawn);
        step("wait_for_real_miniboss_hud", 12000, () -> { }, () -> latestHud.has("entityId") && latestHud.get("entityId").getAsInt() == freshEntityId && latestHud.getAsJsonArray("traits").size() > 0, () -> {
            results.addProperty("freshSpawnWithoutRestart", "passed");
            log("production_fresh_spawn_hud", latestHud.deepCopy());
        });
        screenshot("05-fresh-miniboss.png", "Actual newly summoned zombie received random assignment after Reload without a server restart; normal production HUD");

        editor("reopen_for_baseline_restore", EditorFlowClient::pressK, reply -> requireConfigReply(reply, true, 1, expectedRevision, false));
        restoreBaseline("before_rapid");
        pace("rapid_reload");
        step("rapid_reload_and_apply", 15000, () -> {
            rapidProbe = null; rapidAnchor = null; rapidSubmitted = false; rapidTimedOut = false;
            rapidSavedReply = null; rapidPostSaveReloadReply = null; rapidPostSaveReloadProbe = null;
            rapidPostSaveReloadWaiting = false;
            rapidArmed = true;
            clickReload();
            EditorFlowEvidence.request("snapshot:rapid_reload_anchor");
        }, () -> rapidSubmitted && rapidProbe != null && rapidAnchor != null && rapidResolved(), () -> {
            long anchorTick = rapidAnchor.get("tick").getAsLong();
            long probeTick = rapidProbe.get("tick").getAsLong();
            long anchorGameTime = rapidAnchor.get("gameTime").getAsLong();
            long probeGameTime = rapidProbe.get("gameTime").getAsLong();
            boolean throttleObserved = rapidAnchor.has("productionRequestDeadline") && rapidProbe.has("productionRequestDeadline")
                    && rapidAnchor.has("productionThrottleReadOnly") && rapidAnchor.get("productionThrottleReadOnly").getAsBoolean()
                    && rapidProbe.has("productionThrottleReadOnly") && rapidProbe.get("productionThrottleReadOnly").getAsBoolean();
            long anchorDeadline = throttleObserved ? rapidAnchor.get("productionRequestDeadline").getAsLong() : -1;
            long probeDeadline = throttleObserved ? rapidProbe.get("productionRequestDeadline").getAsLong() : -1;
            if (rapidTimedOut) {
                require(throttleObserved && anchorGameTime < anchorDeadline && probeGameTime < anchorDeadline && probeDeadline == anchorDeadline,
                        "Unacknowledged rapid save observed, but its actual throttle window is inconclusive; no throttle cause will be claimed");
                rapidClassification = "silent_throttle_timeout_reverted";
                authoritative(rapidProbe, accepted);
                require(button("Apply").active, "Production timeout did not re-enable Apply");
            } else {
                JsonObject saved = Boolean.getBoolean("stellarmobs.evidence.editor.expectFix") ? rapidSavedReply : lastEditor;
                requireConfigReply(saved, true, 1, expectedRevision + 1, true);
                expectedRevision++;
                accepted = saved.getAsJsonObject("config").deepCopy();
                rapidClassification = "acknowledged_and_retained";
                authoritative(rapidProbe, accepted);
            }
            JsonObject rapid = new JsonObject();
            rapid.addProperty("classification", rapidClassification);
            rapid.addProperty("reloadPostRequestObserverTick", anchorTick);
            rapid.addProperty("applyPostRequestObserverTick", probeTick);
            rapid.addProperty("observedServerTickGap", probeTick - anchorTick);
            rapid.addProperty("withinFiveObservedServerTicks", probeTick >= anchorTick && probeTick - anchorTick < 5);
            rapid.addProperty("reloadObserverGameTime", anchorGameTime);
            rapid.addProperty("applyObserverGameTime", probeGameTime);
            rapid.addProperty("deadlineUpperBoundFromPostReloadObserver", anchorGameTime + 5);
            rapid.addProperty("actualReloadRequestDeadline", anchorDeadline);
            rapid.addProperty("actualApplyObserverDeadline", probeDeadline);
            rapid.addProperty("productionThrottleReadOnly", throttleObserved);
            rapid.addProperty("deadlineScope", "The isolated server observer reads StellarNetwork.requests without changing it. The independent upper bound uses a read-only world-gameTime observation queued after Reload.");
            rapid.addProperty("productionTimeoutObserved", rapidTimedOut);
            rapid.addProperty("humanInteractionPaceKnown", false);
            results.add("rapidInteraction", rapid);
            log("rapid_result", rapid.deepCopy());
            if (Boolean.getBoolean("stellarmobs.evidence.editor.expectFix")) {
                require(probeTick >= anchorTick && probeTick - anchorTick < 5, "Candidate rapid Apply was not observed within five server ticks of Reload");
                verifyImmediateReload();
            }
        });
        screenshot("06-rapid-result.png", Boolean.getBoolean("stellarmobs.evidence.editor.expectFix")
                ? "Successful rapid Apply followed immediately by actual Reload; separate Saved and Reload replies retained with the same revision and values"
                : "Actual rapid Apply outcome; classification and precise timing are recorded separately from the paced sequence");
        pace("rapid_resolution_reload");
        editor("rapid_resolution_reload", EditorFlowClient::clickReload, reply -> {
            requireConfigReply(reply, accepted.get("enabled").getAsBoolean(), accepted.get("spawnChance").getAsDouble(), expectedRevision, false);
            visible(accepted.get("enabled").getAsBoolean(), accepted.get("spawnChance").getAsDouble());
        });
        snapshot("rapid_resolved", observation -> authoritative(observation, accepted));
        screenshot("07-rapid-reloaded.png", Boolean.getBoolean("stellarmobs.evidence.editor.expectFix")
                ? "A second, paced Reload preserved the saved revision and values after the immediate Apply-to-Reload pair"
                : "Real paced Reload after the rapid attempt; no optimistic local value is used as proof of persistence");

        // Always restore through a real Apply, including when the rapid request
        // was lost. No fixture request can change the production configuration.
        restoreBaseline("before_permissions");
        action("stage_draft_before_deop", () -> { edit(true, "1.0"); visible(true, 1); });
        snapshot("nonop_before", observation -> {
            authoritative(observation, accepted);
            nonopBefore = observation.deepCopy();
        });
        server("deop", reply -> require(reply.getAsJsonObject("observation").get("permissionLevel").getAsInt() < 2, "Synthetic account was not de-opped"));
        editor("nonop_actual_apply", () -> click(button("Apply")), reply -> {
            permissionError(reply);
            require(Minecraft.getInstance().screen instanceof StellarAdminScreen, "Permission denial unexpectedly removed the staged editor");
            visible(true, 1);
            results.addProperty("deoppedOpenEditorApplyDenied", true);
        });
        snapshot("nonop_after", EditorFlowClient::unchangedAfterDeop);
        screenshot("08-nonop-apply-denied.png", "Actual Apply from a staged editor after operator permission was removed; production error and unchanged server state");
        action("close_after_nonop_apply", () -> click(button("Close")));
        editor("nonop_k_open", EditorFlowClient::pressK, reply -> {
            permissionError(reply);
            require(!(Minecraft.getInstance().screen instanceof StellarAdminScreen), "Non-operator K request opened an admin editor");
            results.addProperty("nonopKeyOpenDenied", true);
        });
        snapshot("nonop_key_after", EditorFlowClient::unchangedAfterDeop);
        screenshot("09-nonop-key-denied.png", "Normal K shortcut denied for the non-operator; actual production chat error and no admin editor");
        server("finish", reply -> {
            unchangedAfterDeop(reply.getAsJsonObject("observation"));
            results.addProperty("permissionChecks", "passed");
        });
    }

    private static void restoreBaseline(String label) {
        action("stage_baseline_" + label, () -> edit(false, Double.toString(baselineChance())));
        pace("baseline_apply_" + label);
        editor("apply_baseline_" + label, () -> click(button("Apply")), reply -> {
            requireConfigReply(reply, false, baselineChance(), expectedRevision + 1, true);
            expectedRevision++;
            accepted = reply.getAsJsonObject("config").deepCopy();
        });
        pace("baseline_reload_" + label);
        editor("reload_baseline_" + label, EditorFlowClient::clickReload, reply -> {
            requireConfigReply(reply, false, baselineChance(), expectedRevision, false);
            visible(false, baselineChance());
        });
        snapshot("baseline_restored_" + label, observation -> authoritative(observation, accepted));
    }

    private static boolean rapidResolved() {
        if (Boolean.getBoolean("stellarmobs.evidence.editor.expectFix"))
            return rapidSavedReply != null && rapidPostSaveReloadReply != null && rapidPostSaveReloadProbe != null;
        if (editorSerial > rapidApplySerial) return true;
        if (ticks - rapidApplyTick > 225 && System.nanoTime() - rapidApplyNanos >= 11_000_000_000L) {
            rapidTimedOut = true;
            return true;
        }
        return false;
    }

    private static void verifyImmediateReload() {
        require(rapidSavedReply != null && rapidPostSaveReloadReply != null && rapidPostSaveReloadProbe != null, "Immediate Reload evidence is incomplete");
        requireConfigReply(rapidPostSaveReloadReply, true, 1, expectedRevision, false);
        authoritative(rapidPostSaveReloadProbe, accepted);
        visible(true, 1);
        long writeTick = rapidProbe.get("tick").getAsLong(), reloadTick = rapidPostSaveReloadProbe.get("tick").getAsLong();
        long writeGameTime = rapidProbe.get("gameTime").getAsLong(), reloadGameTime = rapidPostSaveReloadProbe.get("gameTime").getAsLong();
        require(rapidProbe.has("productionRequestDeadline") && rapidPostSaveReloadProbe.has("productionRequestDeadline")
                && rapidProbe.get("productionThrottleReadOnly").getAsBoolean() && rapidPostSaveReloadProbe.get("productionThrottleReadOnly").getAsBoolean(), "Missing read-only write-deadline observation for immediate Reload");
        long writeDeadline = rapidProbe.get("productionRequestDeadline").getAsLong();
        long reloadDeadline = rapidPostSaveReloadProbe.get("productionRequestDeadline").getAsLong();
        require(reloadTick >= writeTick && reloadTick - writeTick < 5 && reloadGameTime >= writeGameTime
                && reloadGameTime < writeDeadline && reloadDeadline == writeDeadline, "Immediate Reload was not observed inside the unchanged write-throttle window");
        require(rapidPostSaveReloadSerial > rapidSavedSerial && rapidPostSaveReloadTick - rapidSavedTick < 200, "Immediate Reload did not receive a distinct reply before the production timeout");
        JsonObject result = new JsonObject();
        result.addProperty("status", "passed");
        result.addProperty("savedReplySerial", rapidSavedSerial); result.addProperty("reloadReplySerial", rapidPostSaveReloadSerial);
        result.addProperty("savedReplyClientTick", rapidSavedTick); result.addProperty("reloadReplyClientTick", rapidPostSaveReloadTick);
        result.addProperty("writeObserverServerTick", writeTick); result.addProperty("reloadObserverServerTick", reloadTick);
        result.addProperty("observedServerTickGap", reloadTick - writeTick);
        result.addProperty("writeObserverGameTime", writeGameTime); result.addProperty("reloadObserverGameTime", reloadGameTime);
        result.addProperty("writeRequestDeadline", writeDeadline); result.addProperty("reloadObserverDeadline", reloadDeadline);
        result.addProperty("withinWriteThrottleWindow", true); result.addProperty("productionTimeoutObserved", false);
        result.addProperty("savedRevision", rapidSavedReply.getAsJsonObject("config").get("revision").getAsLong());
        result.addProperty("reloadedRevision", rapidPostSaveReloadReply.getAsJsonObject("config").get("revision").getAsLong());
        JsonObject saved = sanitizedReply(rapidSavedReply), reloaded = sanitizedReply(rapidPostSaveReloadReply);
        saved.addProperty("serial", rapidSavedSerial); reloaded.addProperty("serial", rapidPostSaveReloadSerial);
        result.add("savedAcknowledgment", saved); result.add("reloadAcknowledgment", reloaded);
        results.add("rapidReloadAfterSave", result);
        log("immediate_reload_result", result.deepCopy());
    }

    private static void assertFreshSpawn(JsonObject observation) {
        authoritative(observation, accepted);
        JsonObject control = observation.getAsJsonObject("existingControl");
        require(control != null && control.get("unchanged").getAsBoolean() && !control.get("owned").getAsBoolean(), "Existing join-only mob was modified");
        JsonArray spawned = observation.getAsJsonArray("spawnedMobs");
        require(spawned != null, "Missing normal spawn observations");
        JsonObject found = null;
        for (JsonElement element : spawned) {
            JsonObject mob = element.getAsJsonObject();
            if ("minecraft:zombie".equals(mob.get("entityType").getAsString()) && mob.get("finalizeObserved").getAsBoolean() && mob.get("joinObserved").getAsBoolean() && "COMMAND".equals(mob.get("spawnType").getAsString())) {
                require(mob.get("owned").getAsBoolean() && mob.getAsJsonArray("traits").size() > 0, "Normal fresh zombie did not receive Stellar assignment");
                found = mob;
            }
        }
        require(found != null, "No actual COMMAND FinalizeSpawn and join pair was observed");
        freshEntityId = found.get("entityId").getAsInt();
        results.add("freshSpawn", found.deepCopy());
        results.addProperty("existingMobUnchanged", true);
    }

    private static void unchangedAfterDeop(JsonObject observation) {
        authoritative(observation, accepted);
        require(observation.get("permissionLevel").getAsInt() < 2, "Negative control regained operator permissions");
        require(observation.getAsJsonObject("active").equals(nonopBefore.getAsJsonObject("active")), "Non-op request changed active configuration");
        require(observation.getAsJsonObject("disk").get("sha256").equals(nonopBefore.getAsJsonObject("disk").get("sha256")), "Non-op request changed the saved preset file");
    }

    private static void authoritative(JsonObject observation, JsonObject expected) {
        require(observation.getAsJsonObject("active").equals(expected), "Server active config differs from the genuine accepted editor snapshot");
        JsonObject disk = observation.getAsJsonObject("disk");
        require(disk != null && disk.get("exists").getAsBoolean() && disk.has("config") && disk.getAsJsonObject("config").equals(expected), "Persisted server preset differs from active/acknowledged rules");
        require(observation.getAsJsonArray("validation").isEmpty(), "Server config no longer validates");
        require(observation.get("safeguardsUnchanged").getAsBoolean(), "Unrelated safeguards changed");
        require(onlyEditableChanges(expected), "Changes extended beyond enabled, spawnChance and revision");
        JsonObject control = observation.getAsJsonObject("existingControl");
        if (control != null) require(control.get("unchanged").getAsBoolean(), "Join-only control changed during the editor interaction");
    }

    private static boolean onlyEditableChanges(JsonObject value) {
        JsonObject original = baseline.deepCopy(), currentValue = value.deepCopy();
        for (String field : List.of("enabled", "spawnChance", "revision")) { original.remove(field); currentValue.remove(field); }
        return original.equals(currentValue);
    }

    private static void requireConfigReply(JsonObject reply, boolean enabled, double chance, long revision, boolean saved) {
        require(reply != null && !reply.has("error") && reply.has("config"), "Expected an authorized config reply: " + sanitizedReply(reply));
        if (saved) require(reply.has("message") && reply.get("message").getAsString().startsWith("Saved."), "Apply did not receive a genuine Saved acknowledgment");
        JsonObject config = reply.getAsJsonObject("config");
        require(config.get("enabled").getAsBoolean() == enabled && close(config.get("spawnChance").getAsDouble(), chance), "Server reply did not retain the intended enabled/chance values");
        require(config.get("revision").getAsLong() == revision, "Unexpected authoritative revision");
        require(onlyEditableChanges(config), "Reply contains unrelated configuration changes");
    }

    private static void permissionError(JsonObject reply) {
        require(reply != null && reply.has("error") && reply.get("error").getAsString().contains("permission level 2"), "Expected the actual production permission denial");
        require(!reply.has("config"), "Permission denial exposed an authorized config snapshot");
    }

    private static double baselineChance() { return baseline.get("spawnChance").getAsDouble(); }
    private static boolean close(double a, double b) { return Math.abs(a - b) < 1e-12; }

    private static void serverResponse(String json) {
        try {
            JsonObject reply = JsonParser.parseString(json).getAsJsonObject();
            String action = reply.get("action").getAsString();
            require(reply.has("ok") && reply.get("ok").getAsBoolean() && reply.has("observation"), "Server observer failed: " + reply);
            JsonObject observation = reply.getAsJsonObject("observation");
            observations.add(action, observation.deepCopy());
            latestObservation = observation.deepCopy();
            JsonObject summary = new JsonObject();
            summary.addProperty("action", action);
            summary.addProperty("serverTick", observation.get("tick").getAsLong());
            summary.addProperty("permissionLevel", observation.get("permissionLevel").getAsInt());
            summary.add("config", smallConfig(observation.getAsJsonObject("active")));
            summary.add("diskSha256", observation.getAsJsonObject("disk").get("sha256"));
            log("server_observation", summary);
            if (action.equals("snapshot:rapid_probe")) rapidProbe = observation.deepCopy();
            if (action.equals("snapshot:rapid_reload_anchor")) rapidAnchor = observation.deepCopy();
            if (action.equals("snapshot:rapid_reload_after_save")) rapidPostSaveReloadProbe = observation.deepCopy();
            if (action.equals(pendingServerAction)) { serverReply = reply.deepCopy(); serverSerial++; }
        } catch (Throwable ex) { fail(ex.toString()); }
    }

    private static void editor(String name, Runnable input, Consumer<JsonObject> check) {
        long[] before = new long[1];
        step(name, 12000, () -> { before[0] = editorSerial; input.run(); }, () -> editorSerial > before[0], () -> check.accept(lastEditor));
    }

    private static void server(String action, Consumer<JsonObject> check) {
        long[] before = new long[1];
        step("server_" + action.replace(':', '_'), 12000, () -> {
            before[0] = serverSerial;
            pendingServerAction = action;
            serverReply = null;
            log("observer_request", detail("action", action));
            EditorFlowEvidence.request(action);
        }, () -> serverSerial > before[0] && serverReply != null, () -> {
            check.accept(serverReply);
            pendingServerAction = null;
        });
    }

    private static void snapshot(String name, Consumer<JsonObject> check) {
        server("snapshot:" + name, reply -> check.accept(reply.getAsJsonObject("observation")));
    }

    private static void pace(String name) {
        long[] firstTick = {-1}, nextPoll = {0};
        int[] attempt = {0};
        String[] action = {null};
        step("pace_" + name, 12000, () -> {
            action[0] = "snapshot:pace_" + name + "_" + attempt[0]++;
            EditorFlowEvidence.request(action[0]);
        }, () -> {
            if (!observations.has(action[0])) return false;
            long serverTick = observations.getAsJsonObject(action[0]).get("tick").getAsLong();
            if (firstTick[0] < 0) firstTick[0] = serverTick;
            if (serverTick - firstTick[0] >= 8) return true;
            if (nextPoll[0] == 0L) nextPoll[0] = System.nanoTime() + 250_000_000L;
            if (System.nanoTime() >= nextPoll[0]) {
                action[0] = "snapshot:pace_" + name + "_" + attempt[0]++;
                nextPoll[0] = 0L;
                EditorFlowEvidence.request(action[0]);
            }
            return false;
        }, () -> {
            JsonObject timing = new JsonObject();
            timing.addProperty("operation", name);
            timing.addProperty("startServerTick", firstTick[0]);
            timing.addProperty("endServerTick", observations.getAsJsonObject(action[0]).get("tick").getAsLong());
            timing.addProperty("minimumServerTicks", 8);
            log("paced_request_window", timing);
        });
    }

    private static void pressK() {
        require(Minecraft.getInstance().screen == null, "Normal K path requires no open screen");
        log("key_mapping_click", detail("key", "K; production registered mapping consumes this click"));
        KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_K));
    }

    private static void clickReload() {
        click(widgets().stream().filter(w -> w instanceof Button && List.of("Reload", "R").contains(w.getMessage().getString()))
                .map(w -> (Button) w).findFirst().orElseThrow(() -> new IllegalStateException("Reload control is absent")));
    }

    private static StellarAdminScreen editorScreen() {
        require(Minecraft.getInstance().screen instanceof StellarAdminScreen, "Actual production admin screen is not open");
        return (StellarAdminScreen) Minecraft.getInstance().screen;
    }

    private static List<AbstractWidget> widgets() {
        List<AbstractWidget> list = new ArrayList<>();
        for (var listener : editorScreen().children()) if (listener instanceof AbstractWidget widget) list.add(widget);
        return list;
    }

    private static Button button(String title) {
        return widgets().stream().filter(w -> w instanceof Button && w.getMessage().getString().equals(title)).map(w -> (Button) w).findFirst().orElseThrow(() -> new IllegalStateException("Missing visible button " + title));
    }

    private static EditBox chanceField() {
        return widgets().stream().filter(w -> w instanceof EditBox && "Spawn chance".equals(w.getMessage().getString())).map(w -> (EditBox) w).findFirst().orElseThrow(() -> new IllegalStateException("World Spawn chance field is absent"));
    }

    private static Button spawnToggle() {
        EditBox field = chanceField();
        return widgets().stream().filter(w -> w instanceof Button && w.getY() == field.getY() && w.getX() < field.getX() && List.of("Off", "On").contains(w.getMessage().getString())).map(w -> (Button) w).findFirst().orElseThrow(() -> new IllegalStateException("New spawn rules button is absent from the World row"));
    }

    private static void edit(boolean enabled, String chance) {
        Button toggle = spawnToggle();
        if (!toggle.getMessage().getString().equals(enabled ? "On" : "Off")) click(toggle);
        EditBox field = chanceField();
        click(field);
        key(GLFW.GLFW_KEY_HOME);
        int length = field.getValue().length();
        for (int i = 0; i < length; i++) key(GLFW.GLFW_KEY_DELETE);
        require(field.getValue().isEmpty(), "Normal EditBox keystrokes did not clear its value");
        for (char character : chance.toCharArray()) character(character);
        require(field.getValue().equals(chance), "Normal character input did not reach the actual chance EditBox");
        log("visible_draft", visibleState());
    }

    private static void visible(boolean enabled, double chance) {
        require(spawnToggle().getMessage().getString().equals(enabled ? "On" : "Off"), "Visible New spawn rules value is incorrect");
        require(close(Double.parseDouble(chanceField().getValue()), chance), "Visible Spawn chance value is incorrect");
        log("visible_values_verified", visibleState());
    }

    private static void click(AbstractWidget widget) {
        require(widget.active && widget.visible, "Cannot click a disabled or hidden widget: " + widget.getMessage().getString());
        Screen screen = editorScreen();
        double x = widget.getX() + widget.getWidth() / 2.0, y = widget.getY() + widget.getHeight() / 2.0;
        JsonObject input = widgetState(widget);
        input.addProperty("guiX", x); input.addProperty("guiY", y);
        input.addProperty("dispatch", "Screen.mouseClicked/mouseReleased with the normal NeoForge screen hooks");
        log("mouse_input", input);
        screen.afterMouseAction();
        boolean handled = ClientHooks.onScreenMouseClickedPre(screen, x, y, 0);
        if (!handled) {
            handled = screen.mouseClicked(x, y, 0);
            handled = ClientHooks.onScreenMouseClickedPost(screen, x, y, 0, handled);
        }
        require(handled, "Actual screen did not handle the widget click");
        if (Minecraft.getInstance().screen == screen) {
            boolean released = ClientHooks.onScreenMouseReleasedPre(screen, x, y, 0);
            if (!released) {
                released = screen.mouseReleased(x, y, 0);
                ClientHooks.onScreenMouseReleasedPost(screen, x, y, 0, released);
            }
        }
    }

    private static void key(int code) {
        Screen screen = editorScreen();
        log("key_input", detail("keyCode", code));
        screen.afterKeyboardAction();
        if (!ClientHooks.onScreenKeyPressedPre(screen, code, 0, 0) && !screen.keyPressed(code, 0, 0)) ClientHooks.onScreenKeyPressedPost(screen, code, 0, 0);
        if (!ClientHooks.onScreenKeyReleasedPre(screen, code, 0, 0) && !screen.keyReleased(code, 0, 0)) ClientHooks.onScreenKeyReleasedPost(screen, code, 0, 0);
    }

    private static void character(char value) {
        Screen screen = editorScreen();
        log("character_input", detail("character", Character.toString(value)));
        if (!ClientHooks.onScreenCharTypedPre(screen, value, 0) && !screen.charTyped(value, 0)) ClientHooks.onScreenCharTypedPost(screen, value, 0);
    }

    private static void screenshot(String filename, String scenario) {
        step("capture_" + filename, 15000, () -> {
            captureWritten = false;
            capture = new Capture(filename, scenario, System.nanoTime() + 400_000_000L);
        }, () -> captureWritten, () -> { });
    }

    private static void render(RenderFrameEvent.Post ignored) {
        if (finished) return;
        if (failurePending) { if (failureFramePending) failureFrame(); return; }
        if (capture == null || System.nanoTime() < capture.earliestNanos) return;
        Minecraft mc = Minecraft.getInstance();
        JsonObject mouse = mouseState(mc);
        if (mc.screen != null && !(VISIBILITY && hoverGuiX >= 0) && !mouse.get("parkedInMargin").getAsBoolean()) return;
        if (VISIBILITY && hoverGuiX >= 0) {
            double x = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
            double y = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
            if (Math.abs(x - hoverGuiX) > 1 || Math.abs(y - hoverGuiY) > 1) return;
        }
        if (capture.filename.equals("05-fresh-miniboss.png") && (!latestHud.has("entityId")
                || latestHud.get("entityId").getAsInt() != freshEntityId || latestHud.getAsJsonArray("traits").isEmpty())) return;
        Capture pending = capture;
        capture = null;
        try {
            Files.createDirectories(directory);
            require(!Files.exists(directory.resolve("screenshots").resolve(pending.filename)), "Screenshot destination was not fresh");
            JsonObject entry = new JsonObject();
            entry.addProperty("file", "screenshots/" + pending.filename);
            entry.addProperty("scenario", pending.scenario);
            entry.addProperty("clientTick", ticks);
            entry.addProperty("screen", mc.screen == null ? "in-game" : mc.screen.getClass().getName());
            entry.addProperty("width", mc.getWindow().getWidth()); entry.addProperty("height", mc.getWindow().getHeight());
            entry.addProperty("guiScaleActual", mc.getWindow().getGuiScale());
            entry.addProperty("guiWidth", mc.getWindow().getGuiScaledWidth()); entry.addProperty("guiHeight", mc.getWindow().getGuiScaledHeight());
            entry.add("mouseAtCapture", mouse);
            entry.add("visibleWidgets", visibleState());
            if (VISIBILITY) {
                entry.addProperty("originalFramebuffer", true);
                entry.addProperty("intentionalHelpHover", hoverGuiX >= 0);
                entry.addProperty("cursorViaProductionInputCallback", true);
                if (mc.screen instanceof StellarAdminScreen) {
                    entry.add("layout", inspectLayout());
                    if (BANNER_ONLY) entry.add("banner", inspectBanner());
                }
            }
            entry.add("latestProductionEditorReply", sanitizedReply(lastEditor));
            entry.add("latestProductionHud", latestHud.deepCopy());
            if (latestObservation != null) entry.add("latestServerObservation", latestObservation.deepCopy());
            Screenshot.grab(directory.toFile(), pending.filename, mc.getMainRenderTarget(), message -> mc.execute(() -> {
                if (finished || failurePending) return;
                try {
                    Path file = directory.resolve("screenshots").resolve(pending.filename);
                    require(Files.isRegularFile(file) && Files.size(file) >= 64, "Original framebuffer was not saved");
                    entry.addProperty("sha256", hash(Files.readAllBytes(file)));
                    captures.add(entry);
                    log("framebuffer_saved", detail("file", "screenshots/" + pending.filename));
                    writeManifest("running", null);
                    captureWritten = true;
                } catch (Throwable ex) { fail(ex.toString()); }
            }));
        } catch (Throwable ex) { fail(ex.toString()); }
    }

    private static void action(String name, Runnable action) { step(name, 5000, action, () -> true, () -> { }); }
    private static void delay(String name, long millis) {
        long[] until = {0};
        step(name, millis + 5000, () -> until[0] = System.nanoTime() + millis * 1_000_000L, () -> System.nanoTime() >= until[0], () -> { });
    }
    private static void step(String name, long timeoutMillis, Runnable start, BooleanSupplier ready, Runnable finish) { steps.addLast(new Step(name, timeoutMillis, start, ready, finish)); }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }

    private static JsonObject detail(String key, String value) { JsonObject o = new JsonObject(); o.addProperty(key, value); return o; }
    private static JsonObject detail(String key, Number value) { JsonObject o = new JsonObject(); o.addProperty(key, value); return o; }
    private static JsonObject smallConfig(JsonObject config) {
        JsonObject result = new JsonObject();
        if (config != null) for (String key : List.of("enabled", "spawnChance", "revision")) if (config.has(key)) result.add(key, config.get(key));
        return result;
    }
    private static JsonObject sanitizedReply(JsonObject reply) {
        JsonObject result = new JsonObject();
        result.addProperty("serial", editorSerial);
        if (reply != null) {
            for (String key : List.of("message", "error")) if (reply.has(key)) result.add(key, reply.get(key));
            if (reply.has("config")) {
                result.add("config", smallConfig(reply.getAsJsonObject("config")));
                try { result.addProperty("configSha256", hash(StellarConfig.GSON.toJson(reply.get("config")).getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
                catch (Exception ex) { throw new IllegalStateException(ex); }
            }
        }
        return result;
    }
    private static JsonObject widgetState(AbstractWidget widget) {
        JsonObject state = new JsonObject();
        state.addProperty("class", widget.getClass().getSimpleName());
        state.addProperty("text", widget.getMessage().getString());
        state.addProperty("x", widget.getX()); state.addProperty("y", widget.getY());
        state.addProperty("width", widget.getWidth()); state.addProperty("height", widget.getHeight());
        state.addProperty("active", widget.active); state.addProperty("visible", widget.visible);
        if (widget instanceof EditBox field) state.addProperty("value", field.getValue());
        return state;
    }
    private static JsonObject visibleState() {
        JsonObject state = new JsonObject();
        Minecraft mc = Minecraft.getInstance();
        state.addProperty("screen", mc.screen == null ? "in-game" : mc.screen.getClass().getName());
        JsonArray visible = new JsonArray();
        if (mc.screen instanceof StellarAdminScreen) for (AbstractWidget widget : widgets()) visible.add(widgetState(widget));
        state.add("widgets", visible);
        return state;
    }
    private static JsonObject mouseState(Minecraft mc) {
        double x = mc.mouseHandler.xpos(), y = mc.mouseHandler.ypos();
        int w = mc.getWindow().getScreenWidth(), h = mc.getWindow().getScreenHeight();
        JsonObject state = new JsonObject();
        state.addProperty("x", x); state.addProperty("y", y);
        state.addProperty("parkedInMargin", x >= w - 8 && x < w && y >= h - 8 && y < h);
        return state;
    }
    private static void recordState(Minecraft mc) {
        String value = phase + "|" + (mc.screen == null ? "none" : mc.screen.getClass().getName()) + "|" + (mc.player != null) + "|" + (mc.level != null);
        if (value.equals(lastState) && ticks % 200 != 0) return;
        lastState = value;
        JsonObject state = visibleState();
        state.addProperty("hasPlayer", mc.player != null); state.addProperty("hasLevel", mc.level != null);
        state.addProperty("overlay", mc.getOverlay() == null ? "none" : mc.getOverlay().getClass().getName());
        log("client_state", state);
    }
    private static void log(String kind, JsonObject data) {
        JsonObject event = new JsonObject();
        event.addProperty("kind", kind); event.addProperty("phase", phase); event.addProperty("clientTick", ticks);
        event.addProperty("elapsedMillis", startedNanos == 0 ? 0 : (System.nanoTime() - startedNanos) / 1_000_000L);
        event.add("data", data);
        events.add(event);
        System.out.println("STELLAR_EDITOR_EVENT " + event);
        try {
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("events.jsonl"), event + System.lineSeparator(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ex) { throw new IllegalStateException("Could not persist interaction event", ex); }
    }
    private static String hash(byte[] bytes) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
    private static JsonObject manifest(String status, String error) {
        JsonObject result = new JsonObject();
        result.addProperty("status", status);
        result.addProperty("scope", "Hosted real client and disposable dedicated-server editor interaction. Public production screen input handlers and registered K mapping; no direct config mutation or presentation helpers. Synthetic actors only.");
        result.addProperty("minecraft", "1.21.1"); result.addProperty("neoforge", "21.1.249");
        result.addProperty("javaVersion", System.getProperty("java.version"));
        result.addProperty("githubRunId", Objects.toString(System.getenv("GITHUB_RUN_ID"), "unknown"));
        result.addProperty("githubRunAttempt", Objects.toString(System.getenv("GITHUB_RUN_ATTEMPT"), "unknown"));
        result.addProperty("fixtureCommit", Objects.toString(System.getenv("GITHUB_SHA"), "unknown"));
        result.addProperty("profile", Objects.toString(System.getenv("STELLAR_EDITOR_PROFILE"), "missing"));
        result.addProperty("comparisonRole", Boolean.getBoolean("stellarmobs.evidence.editor.expectFix") ? "candidate_fix" : "exact_delivered_baseline");
        result.addProperty("deliveredBaselineJarSha256", BASELINE_SHA);
        result.addProperty("testJarSha256", Objects.toString(System.getenv("STELLAR_TEST_JAR_SHA256"), "missing"));
        if (identity != null) result.add("loadedProductionArtifact", identity.deepCopy());
        result.addProperty("expectedScreenshots", expectedScreenshots()); result.addProperty("capturedScreenshots", captures.size());
        result.addProperty("editorVisibilityScenario", VISIBILITY);
        result.addProperty("compactOnly", COMPACT_ONLY);
        result.addProperty("bannerOnly", BANNER_ONLY);
        result.addProperty("cachedCursorParkingRequired", true);
        result.addProperty("cursorInputDispatch", "GLFW cursor position plus production MouseHandler.onMove callback; no mouse-field or rendering overrides");
        result.add("captures", captures.deepCopy()); result.add("results", results.deepCopy());
        result.add("observations", observations.deepCopy()); result.addProperty("eventCount", events.size());
        result.addProperty("eventsFile", "events.jsonl"); result.addProperty("phase", phase);
        if (failureDiagnostic != null) result.add("failureDiagnostic", failureDiagnostic.deepCopy());
        if (error != null) result.addProperty("error", error);
        return result;
    }
    private static void writeManifest(String status, String error) throws Exception {
        Files.createDirectories(directory);
        Files.writeString(directory.resolve("manifest.json"), StellarConfig.GSON.toJson(manifest(status, error)));
    }
    private static void finish() {
        try {
            require(captures.size() == expectedScreenshots(), "Screenshot sequence was incomplete");
            if (BANNER_ONLY) {
                require(results.has("compactBanner") && "passed".equals(results.getAsJsonObject("compactBanner").get("status").getAsString()), "Compact banner interaction incomplete");
            } else if (VISIBILITY) {
                require((COMPACT_ONLY || results.has("visibilityScale2")) && results.has("visibilityScale4") && "passed".equals(results.get("permissionChecks").getAsString()), "Visibility interaction sequence incomplete");
            } else {
                require("passed".equals(results.get("pacedApplyReload").getAsString()) && "passed".equals(results.get("freshSpawnWithoutRestart").getAsString()) && "passed".equals(results.get("permissionChecks").getAsString()), "Required interaction results were incomplete");
                require(rapidClassification != null, "Rapid interaction was not classified");
                if (Boolean.getBoolean("stellarmobs.evidence.editor.expectFix")) require("acknowledged_and_retained".equals(rapidClassification), "Candidate still loses the rapid Apply request");
            }
            phase = "complete";
            writeManifest("complete", null);
            Files.writeString(directory.resolve("editor-complete.json"), StellarConfig.GSON.toJson(manifest("complete", null)));
            finished = true;
            System.out.println("STELLAR_EDITOR_COMPLETE screenshots=" + captures.size() + " scenario=" + (BANNER_ONLY ? "compact_banner" : VISIBILITY ? "world_visibility" : "apply_reload") + " permissions=" + (BANNER_ONLY ? "op2_open_only_prior_matrix_reused" : "passed"));
            Minecraft.getInstance().stop();
        } catch (Throwable ex) { fail(ex.toString()); }
    }
    /** Focused presentation regression; previous gameplay/Store It runs are not repeated. */
    private static int expectedScreenshots() { return BANNER_ONLY ? 4 : VISIBILITY ? (COMPACT_ONLY ? 9 : 17) : 9; }

    /** One compact caption check; no Apply, non-op, normal-scale or gameplay matrix. */
    private static void planBanner() {
        require(VISIBILITY && COMPACT_ONLY, "Banner scenario requires the approved compact visibility fixture");
        snapshot("initial", observation -> {
            require(observation.get("permissionLevel").getAsInt() == 2, "Expected exactly op level two");
            baseline = observation.getAsJsonObject("active").deepCopy();
            require(!baseline.get("enabled").getAsBoolean(), "Fresh preset must start disabled");
            expectedRevision = baseline.get("revision").getAsLong(); accepted = baseline.deepCopy();
            authoritative(observation, accepted);
        });
        action("banner_compact_gui_scale", () -> {
            Minecraft mc = Minecraft.getInstance(); require(mc.screen == null, "Expected visible world before editor");
            mc.options.guiScale().set(4); mc.resizeDisplay();
            require(Math.round(mc.getWindow().getGuiScale()) == 4, "Compact GUI scale unavailable");
            log("fixture_gui_scale", detail("scale", 4));
        });
        delay("banner_settle_world", 800);
        screenshot("banner-00-world.png", "Untouched compact world reference; no editor");
        editor("banner_open_k", EditorFlowClient::pressK, reply -> {
            requireConfigReply(reply, false, baselineChance(), expectedRevision, false);
            visible(false, baselineChance()); inspectBanner();
        });
        screenshot("banner-01-world-warning.png", "Complete wrapped New spawns paused warning; shifted fields and clear world margins at GUI scale 4");
        action("banner_visuals_native_tab", () -> { click(button("Visuals")); inspectBanner(); });
        screenshot("banner-02-visuals-info.png", "Complete wrapped local-display information banner; native Visuals tab at GUI scale 4");
        action("banner_world_native_tab", () -> click(button("World")));
        action("banner_next_page", () -> {
            click(footerArrow(">")); require(!hasField("Spawn chance"), "Native page arrow did not advance"); inspectLayout();
        });
        action("banner_wheel_back", () -> { scroll(1); require(hasField("Spawn chance"), "Native wheel did not return to the first page"); });
        action("banner_native_draft_input", () -> { edit(false, "0.5"); visible(false, .5); require(button("Apply").active, "Apply was obscured or disabled by banner layout"); });
        snapshot("banner_unsaved_draft", observation -> authoritative(observation, accepted));
        editor("banner_native_reload_discards_draft", EditorFlowClient::clickReload, reply -> {
            requireConfigReply(reply, false, baselineChance(), expectedRevision, false); visible(false, baselineChance()); inspectBanner();
        });
        snapshot("banner_after_reload", observation -> authoritative(observation, accepted));
        screenshot("banner-03-native-reloaded.png", "Native compact typing and Reload discarded the unsubmitted draft; complete warning and footer remain readable");
        action("banner_native_close", () -> { click(button("Close")); require(Minecraft.getInstance().screen == null, "Native Close did not return to the world"); });
        server("finish", reply -> {
            JsonObject observation = reply.getAsJsonObject("observation"); authoritative(observation, baseline);
            require(observation.getAsJsonObject("disk").get("sha256").equals(observations.getAsJsonObject("snapshot:initial").getAsJsonObject("disk").get("sha256")), "Read-only banner check changed the saved preset");
            JsonObject result = new JsonObject(); result.addProperty("status", "passed"); result.addProperty("scale", 4);
            result.addProperty("nativeTabsPageWheelTextReloadClose", true); result.addProperty("noApplyOrGameplayRerun", true);
            result.addProperty("serverConfigAndDiskUnchanged", true); result.addProperty("revision", expectedRevision);
            result.addProperty("retainedMatrixRun", "46947059970"); results.add("compactBanner", result);
        });
    }

    /** Observe font wrapping and actual field bounds; original frames establish rendered readability. */
    private static JsonObject inspectBanner() {
        inspectLayout();
        Minecraft mc = Minecraft.getInstance(); String tabName = Objects.toString(readScreen("tab"));
        require(tabName.equals("WORLD") || tabName.equals("VISUALS"), "Unexpected banner tab");
        String text = tabName.equals("WORLD") ? "New spawns paused · review preset before enabling" : "Your display · saved independently of server rules";
        int x = (int)readScreen("px") + 14, y = (int)readScreen("cy"), width = (int)readScreen("pw") - 28;
        var lines = mc.font.split(net.minecraft.network.chat.Component.literal(text), width);
        require(lines.size() == 2 && mc.font.width(text) > width, "Expected the known two-line compact caption");
        JsonArray wrapped = new JsonArray(); List<String> words = new ArrayList<>();
        for (var line : lines) {
            require(mc.font.width(line) <= width, "Wrapped caption exceeds the panel");
            StringBuilder value = new StringBuilder();
            line.accept((index, style, codepoint) -> { value.appendCodePoint(codepoint); return true; });
            wrapped.add(value.toString()); words.add(value.toString());
        }
        require(String.join(" ", words).equals(text), "Caption wrapping lost text");
        int firstLabelY = Integer.MAX_VALUE;
        try {
            for (Object label : (List<?>)readScreen("labels")) {
                var field = label.getClass().getDeclaredField("y"); field.setAccessible(true);
                firstLabelY = Math.min(firstLabelY, (int)field.get(label));
            }
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException("Read-only banner label observation failed", ex); }
        int end = y + lines.size() * mc.font.lineHeight;
        require(firstLabelY >= end + 3 && firstLabelY < (int)readScreen("bottom"), "Wrapped banner overlaps setting labels");
        JsonObject result = new JsonObject(); result.addProperty("text", text); result.add("wrappedLines", wrapped);
        result.addProperty("x", x); result.addProperty("y", y); result.addProperty("width", width); result.addProperty("bottom", end);
        result.addProperty("firstSettingLabelY", firstLabelY); result.addProperty("completeText", true);
        result.addProperty("fieldLabelsClear", true); result.addProperty("readOnlyObservation", true);
        return result;
    }

    private static void planVisibility() {
        snapshot("initial", observation -> {
            require(observation.get("permissionLevel").getAsInt() == 2, "Expected exactly op level two");
            baseline = observation.getAsJsonObject("active").deepCopy();
            require(!baseline.get("enabled").getAsBoolean(), "Fresh preset must start disabled");
            expectedRevision = baseline.get("revision").getAsLong(); accepted = baseline.deepCopy();
            authoritative(observation, accepted);
        });
        if (!COMPACT_ONLY) visibilityScale(2);
        visibilityScale(4);
        editor("compact_reopen_for_permission_control", EditorFlowClient::pressK,
                reply -> requireConfigReply(reply, false, baselineChance(), expectedRevision, false));
        action("compact_stage_before_deop", () -> edit(true, "1.0"));
        snapshot("nonop_before", observation -> { authoritative(observation, accepted); nonopBefore = observation.deepCopy(); });
        server("deop", reply -> require(reply.getAsJsonObject("observation").get("permissionLevel").getAsInt() == 0, "Non-op control failed"));
        editor("compact_nonop_apply", () -> click(button("Apply")), reply -> { permissionError(reply); visible(true, 1); });
        snapshot("compact_nonop_after", EditorFlowClient::unchangedAfterDeop);
        screenshot("99-compact-permission-denied.png", "Actual compact editor rejects Apply after de-op; the world remains visible and the server/disk do not change");
        action("compact_close_denied_editor", () -> click(button("Close")));
        editor("compact_nonop_k", EditorFlowClient::pressK, reply -> { permissionError(reply); require(Minecraft.getInstance().screen == null, "Non-op opened editor"); });
        server("finish", reply -> { unchangedAfterDeop(reply.getAsJsonObject("observation")); results.addProperty("permissionChecks", "passed"); });
    }

    private static void visibilityScale(int scale) {
        String prefix = "scale" + scale;
        action(prefix + "_actual_gui_scale", () -> {
            Minecraft mc = Minecraft.getInstance(); require(mc.screen == null, "Scale starts with the world visible");
            mc.options.guiScale().set(scale); mc.resizeDisplay();
            require(Math.round(mc.getWindow().getGuiScale()) == scale, "Requested GUI scale unavailable");
            log("fixture_gui_scale", detail("scale", scale));
        });
        delay(prefix + "_settle_world", 800);
        screenshot(prefix + "-00-world.png", "Unmodified live-world reference at GUI scale " + scale + "; no editor");
        editor(prefix + "_open_k", EditorFlowClient::pressK, reply -> {
            requireConfigReply(reply, false, baselineChance(), expectedRevision, false); visible(false, baselineChance()); inspectLayout();
        });
        screenshot(prefix + "-01-world-editor.png", "World settings over the live scene; native controls at GUI scale " + scale);
        action(prefix + "_next_settings_page", () -> {
            click(footerArrow(">")); require(!hasField("Spawn chance"), "Next settings page did not change visible fields");
            inspectLayout();
        });
        action(prefix + "_wheel_returns_world_page", () -> {
            scroll(1); require(hasField("Spawn chance"), "Native wheel failed to return to the first settings page");
        });
        action(prefix + "_mobs_tab", () -> click(button("Mobs")));
        action(prefix + "_native_entity_search", () -> replaceText(field("Search Mobs"), "minecraft:iron_golem"));
        delay(prefix + "_entity_filter_settle", 200);
        action(prefix + "_verify_entity", () -> require("minecraft:iron_golem".equals(readScreen("selectedEntity")), "Native entity search selected the wrong portrait"));
        screenshot(prefix + "-02-mobs.png", "Native search selected the installed iron golem portrait; compact controls leave the world visible");
        action(prefix + "_traits_tab", () -> click(button("Traits")));
        Object[] selected = {null};
        action(prefix + "_native_trait_next", () -> {
            selected[0] = readScreen("selectedTrait");
            Button next = widgets().stream().filter(w -> w instanceof Button && w.getMessage().getString().equals(">") && w.getY() == field("Search Traits").getY())
                    .map(w -> (Button) w).findFirst().orElseThrow();
            click(next); require(!Objects.equals(selected[0], readScreen("selectedTrait")), "Browser next arrow did not advance");
        });
        action(prefix + "_native_trait_wheel", () -> {
            scroll(1); require(Objects.equals(selected[0], readScreen("selectedTrait")), "Native trait wheel failed to return to the selected trait");
        });
        screenshot(prefix + "-03-traits.png", "Trait browser after native next-arrow and wheel input; footer remains separate");
        action(prefix + "_potions_tab", () -> click(button("Potions")));
        screenshot(prefix + "-04-potions.png", "Loaded vanilla potion browser remains readable with a clear live-world surround");
        action(prefix + "_hover_potion_label", () -> {
            Button rule = button("Inherit"); hoverGuiX = rule.getX() + 8; hoverGuiY = rule.getY() - 8;
            JsonObject input = new JsonObject(); input.addProperty("guiX", hoverGuiX); input.addProperty("guiY", hoverGuiY);
            input.addProperty("label", "Pool rule"); log("intentional_help_hover", input);
        });
        screenshot(prefix + "-07-wrapped-help.png", "Intentional native label hover: long potion-pool help wraps into readable lines at GUI scale " + scale);
        action(prefix + "_leave_help", () -> { hoverGuiX = -1; hoverGuiY = -1; });
        action(prefix + "_visuals_tab", () -> click(button("Visuals")));
        screenshot(prefix + "-05-visuals.png", "Visual preferences remain readable without changing saved gameplay or client preferences");
        action(prefix + "_world_tab", () -> click(button("World")));
        editor(prefix + "_discard_navigation_draft", EditorFlowClient::clickReload,
                reply -> { requireConfigReply(reply, false, baselineChance(), expectedRevision, false); visible(false, baselineChance()); });
        action(prefix + "_stage_actual_edit", () -> edit(true, "1.0"));
        pace(prefix + "_apply");
        step(prefix + "_apply_immediate_reload", 12000, () -> {
            visibilityScale = scale; visibilitySaved = null; visibilityReloaded = null;
            visibilityApplyPending = true; click(button("Apply"));
        }, () -> visibilitySaved != null && visibilityReloaded != null && observations.has("snapshot:visibility_reloaded_" + scale), () -> {
            JsonObject saved = observations.getAsJsonObject("snapshot:visibility_saved_" + scale);
            JsonObject reloaded = observations.getAsJsonObject("snapshot:visibility_reloaded_" + scale);
            authoritative(saved, accepted); authoritative(reloaded, accepted); visible(true, 1); inspectLayout();
            require(visibilityReloadedSerial > visibilitySavedSerial, "Reload lacked its own actual acknowledgment");
            require(visibilitySaved.get("config").equals(visibilityReloaded.get("config")), "Immediate Reload changed accepted rules");
            long gap = reloaded.get("tick").getAsLong() - saved.get("tick").getAsLong();
            require(gap >= 0 && gap < 5, "Immediate Reload was not observed within five server ticks");
            JsonObject result = new JsonObject(); result.addProperty("status", "passed"); result.addProperty("scale", scale);
            result.addProperty("savedRevision", expectedRevision); result.addProperty("reloadedRevision", expectedRevision);
            result.addProperty("savedReplySerial", visibilitySavedSerial); result.addProperty("reloadReplySerial", visibilityReloadedSerial);
            result.addProperty("observedServerTickGap", gap); result.addProperty("savedDiskSha256", saved.getAsJsonObject("disk").get("sha256").getAsString());
            result.addProperty("reloadedDiskSha256", reloaded.getAsJsonObject("disk").get("sha256").getAsString());
            result.addProperty("nativeTabsSearchPagingAndWheel", true); results.add("visibilityScale" + scale, result);
        });
        screenshot(prefix + "-06-reloaded.png", "Native Apply saved On / 1.0, then immediate native Reload retained the revision and persisted values");
        restoreBaseline(prefix);
        action(prefix + "_close", () -> click(button("Close")));
    }

    private static EditBox field(String label) {
        return widgets().stream().filter(w -> w instanceof EditBox && label.equals(w.getMessage().getString())).map(w -> (EditBox) w).findFirst().orElseThrow();
    }
    private static boolean hasField(String label) { return widgets().stream().anyMatch(w -> w instanceof EditBox && label.equals(w.getMessage().getString())); }
    private static Button footerArrow(String text) {
        int y = button("Close").getY();
        return widgets().stream().filter(w -> w instanceof Button && text.equals(w.getMessage().getString()) && w.getY() == y).map(w -> (Button) w).findFirst().orElseThrow();
    }
    private static void replaceText(EditBox field, String text) {
        click(field); key(GLFW.GLFW_KEY_HOME); int length = field.getValue().length();
        for (int i = 0; i < length; i++) key(GLFW.GLFW_KEY_DELETE);
        for (char c : text.toCharArray()) character(c);
        require(text.equals(field.getValue()), "Native text input did not reach its field");
    }
    private static Object readScreen(String name) {
        try { var f = StellarAdminScreen.class.getDeclaredField(name); f.setAccessible(true); return f.get(editorScreen()); }
        catch (ReflectiveOperationException ex) { throw new IllegalStateException("Read-only layout observation failed: " + name, ex); }
    }
    private static void scroll(double vertical) {
        var screen = editorScreen(); double x = (int)readScreen("px") + (int)readScreen("pw") / 2.0;
        double y = (int)readScreen("cy") + 38;
        screen.afterMouseAction(); require(screen.mouseScrolled(x, y, 0, vertical), "Production screen did not handle native scroll input");
        JsonObject input = new JsonObject(); input.addProperty("x", x); input.addProperty("y", y); input.addProperty("vertical", vertical);
        input.addProperty("dispatch", "Screen.mouseScrolled; no presentation helper or widget setter"); log("native_wheel_input", input);
    }
    private static JsonObject inspectLayout() {
        int x = (int)readScreen("px"), y = (int)readScreen("py"), w = (int)readScreen("pw"), h = (int)readScreen("ph");
        Screen screen = editorScreen(); double cover = (double)w * h / ((double)screen.width * screen.height);
        require(x >= 16 && y >= 16 && screen.width - x - w >= 16 && screen.height - y - h >= 16 && cover <= .75, "Panel leaves insufficient world margins");
        List<AbstractWidget> list = widgets().stream().filter(v -> v.visible).toList();
        for (int i = 0; i < list.size(); i++) {
            AbstractWidget a = list.get(i);
            require(a.getWidth() >= 18 && a.getHeight() >= 18 && a.getX() >= x && a.getY() >= y && (a.getX() + a.getWidth()) <= x + w && (a.getY() + a.getHeight()) <= y + h, "Control outside compact panel");
            for (int j = i + 1; j < list.size(); j++) {
                AbstractWidget b = list.get(j);
                require(a.getX() >= (b.getX() + b.getWidth()) || b.getX() >= (a.getX() + a.getWidth()) || a.getY() >= (b.getY() + b.getHeight()) || b.getY() >= (a.getY() + a.getHeight()), "Overlapping controls: " + a.getMessage().getString() + " / " + b.getMessage().getString());
            }
        }
        JsonObject result = new JsonObject(); result.addProperty("x", x); result.addProperty("y", y); result.addProperty("width", w); result.addProperty("height", h);
        result.addProperty("screenWidth", screen.width); result.addProperty("screenHeight", screen.height); result.addProperty("coveredFraction", cover);
        result.addProperty("tab", Objects.toString(readScreen("tab"))); result.addProperty("controlsWithinPanel", true); result.addProperty("controlsDoNotOverlap", true);
        result.addProperty("readOnlyObservation", true); return result;
    }
    private static void fail(String message) {
        if (finished || failurePending) return;
        failurePending = true; failure = message; capture = null;
        Minecraft mc = Minecraft.getInstance();
        if (directory == null) directory = mc.gameDirectory.toPath().resolve("stellar-editor-evidence");
        failureDiagnostic = visibleState();
        failureDiagnostic.addProperty("scope", "Diagnostic failure framebuffer only; not successful interaction evidence");
        failureDiagnostic.addProperty("failurePhase", phase); failureDiagnostic.addProperty("failure", message);
        failureDiagnostic.addProperty("captureStatus", "pending");
        failureFramePending = true; failureDeadline = System.nanoTime() + 10_000_000_000L;
        phase = "failure_capture";
        System.err.println("STELLAR_EDITOR_FAILED " + message);
        try { writeManifest("failed", message); } catch (Exception ignored) { }
    }
    private static void failureFrame() {
        failureFramePending = false;
        Minecraft mc = Minecraft.getInstance();
        try {
            Path diagnostic = directory.resolve("diagnostics");
            Files.createDirectories(diagnostic);
            Screenshot.grab(diagnostic.toFile(), "failure.png", mc.getMainRenderTarget(), message -> mc.execute(() -> {
                try {
                    Path file = diagnostic.resolve("screenshots/failure.png");
                    require(Files.isRegularFile(file) && Files.size(file) >= 64, "Failure framebuffer was not saved");
                    failureDiagnostic.addProperty("captureStatus", "captured");
                    failureDiagnostic.addProperty("file", "diagnostics/screenshots/failure.png");
                    failureDiagnostic.addProperty("sha256", hash(Files.readAllBytes(file)));
                } catch (Throwable ex) {
                    failureDiagnostic.addProperty("captureStatus", "failed"); failureDiagnostic.addProperty("captureError", ex.toString());
                }
                stopFailed();
            }));
        } catch (Throwable ex) {
            failureDiagnostic.addProperty("captureStatus", "failed"); failureDiagnostic.addProperty("captureError", ex.toString()); stopFailed();
        }
    }
    private static void stopFailed() {
        if (finished) return;
        finished = true; phase = "failed";
        try { writeManifest("failed", failure); } catch (Exception ex) { System.err.println("STELLAR_EDITOR_MANIFEST_FAILED " + ex); }
        Minecraft.getInstance().stop();
    }
}
