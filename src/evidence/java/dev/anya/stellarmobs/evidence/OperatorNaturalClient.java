package dev.anya.stellarmobs.evidence;

import com.google.gson.JsonArray;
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
import java.util.Deque;
import java.util.HexFormat;
import java.util.List;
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

/** Shared native operator input driver. Natural mode captures world subjects;
 * persistence mode saves one field, then only reads it in a second JVM.
 * No UI matrix, command spawn, direct config save, widget setter or UI mock. */
public final class OperatorNaturalClient {
    private static final boolean PERSISTENCE = OperatorPersistenceEvidence.enabled();
    private static final boolean ENTITY = EntityExclusionEvidence.enabled();
    private static final boolean COUNT = TraitCountEvidence.enabled();
    private static final String OBSERVER = COUNT ? "count" : ENTITY ? "entity" : PERSISTENCE ? "persistence" : "natural";
    private static final Deque<Step> steps = new ArrayDeque<>();
    private static final JsonArray inputs = new JsonArray(), captures = new JsonArray(), replies = new JsonArray();
    private static JsonObject baseline, accepted, latest, editorReply, hud = new JsonObject(), identity;
    private static long serial, beforeSerial, started, worldReady, nextPoll;
    private static int ticks;
    private static boolean configured, finished, frameWritten, framePending;
    private static Path dir;
    private static Step step;
    private static String phase = "waiting_world", captureName;
    private record Step(String name, long timeout, Runnable start, BooleanSupplier ready, Runnable finish, long[] began) {}
    private OperatorNaturalClient() {}

    public static void register() {
        EditorFlowEvidence.clientResponse = json -> {
            try {
                JsonObject reply = JsonParser.parseString(json).getAsJsonObject();
                require(reply.get("ok").getAsBoolean(), "Observer rejected action: " + reply);
                latest = reply.getAsJsonObject("observation");
                require(latest.getAsJsonObject(OBSERVER).getAsJsonArray("errors").isEmpty(), "Server observer failed");
                log("server_observation", latest);
            } catch (Exception e) { fail(e); }
        };
        NeoForge.EVENT_BUS.addListener(OperatorNaturalClient::tick);
        NeoForge.EVENT_BUS.addListener(OperatorNaturalClient::render);
    }

    private static void tick(ClientTickEvent.Post ignored) {
        if (finished) return;
        Minecraft mc = Minecraft.getInstance(); ticks++;
        if (dir == null) dir = mc.gameDirectory.toPath().resolve("stellar-editor-evidence");
        if (started == 0) started = System.nanoTime();
        try {
            require(System.nanoTime() - started < 420_000_000_000L, "Bounded natural client timeout at " + phase);
            if (mc.player == null || mc.level == null) return;
            if (mc.screen == null) { mc.player.setYRot(0); mc.player.setXRot(0); mc.player.yRotO = 0; mc.player.xRotO = 0; }
            else if (PERSISTENCE || ENTITY || COUNT) {
                // Same native cursor callback used by the passed compact fixture;
                // avoid incidental help covering the one value being captured.
                double x = mc.getWindow().getScreenWidth() - 3 - (ticks & 1), y = mc.getWindow().getScreenHeight() - 3;
                GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), x, y);
                var move = mc.mouseHandler.getClass().getDeclaredMethod("onMove", long.class, double.class, double.class);
                move.setAccessible(true); mc.screen.afterMouseAction(); move.invoke(mc.mouseHandler, mc.getWindow().getWindow(), x, y);
            }
            if (!configured) {
                if (worldReady == 0) worldReady = System.nanoTime();
                if (System.nanoTime() - worldReady < 20_000_000_000L) return;
                configure(mc); plan(); configured = true;
            }
            if (step == null) {
                if (steps.isEmpty()) { finish(); return; }
                step = steps.removeFirst(); phase = step.name; step.began[0] = System.nanoTime(); step.start.run();
            }
            require(System.nanoTime() - step.began[0] < step.timeout * 1_000_000L, "Step timed out: " + phase);
            if (step.ready.getAsBoolean()) { step.finish.run(); log("step_completed", text("phase", phase)); step = null; }
        } catch (Exception e) { fail(e); }
    }

    private static void configure(Minecraft mc) {
        require("StellarEditor".equals(mc.player.getGameProfile().getName()), "Wrong synthetic account");
        identity = VisualEvidence.productionArtifact().deepCopy();
        require(OperatorNaturalEvidence.SHA.equals(identity.get("loadedJarSha256").getAsString())
                && identity.get("matchedWorkflowJar").getAsBoolean(), "Client is not exact test.7");
        mc.options.hideGui = false; mc.options.pauseOnLostFocus = false;
        mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
        mc.options.fov().set(70); mc.options.guiScale().set(2); mc.resizeDisplay();
        Consumer<String> productionEditor = StellarNetwork.editorHandler;
        StellarNetwork.editorHandler = json -> {
            try { editorReply = JsonParser.parseString(json).getAsJsonObject(); serial++; replies.add(editorReply.deepCopy()); log("production_editor_reply", editorReply); }
            finally { productionEditor.accept(json); }
        };
        Consumer<String> productionHud = StellarNetwork.hudHandler;
        StellarNetwork.hudHandler = json -> {
            try { hud = JsonParser.parseString(json).getAsJsonObject(); }
            finally { productionHud.accept(json); }
        };
    }

    private static void plan() {
        if (COUNT) { countPlan(); return; }
        if (ENTITY) { entityPlan(); return; }
        if (PERSISTENCE) { persistencePlan(); return; }
        request("snapshot:natural_initial", () -> {
            baseline = latest.getAsJsonObject("active").deepCopy();
            require(!baseline.get("enabled").getAsBoolean() && baseline.get("revision").getAsLong() == 0, "Not fresh default");
            authoritative(baseline);
        });
        editor("open_operator_settings", OperatorNaturalClient::pressK, () -> require(editorReply.getAsJsonObject("config").equals(baseline), "Initial native editor snapshot differs"));
        action("type_operator_rules", () -> {
            toggle(true); replace(field("Spawn chance"), "1.0");
            replace(field("Active mob cap"), "1"); replace(field("Health cap"), "24");
        });
        editor("apply_operator_100_percent", () -> click(button("Apply")), () -> saved(true, 1));
        request("snapshot:natural_allowed_saved", () -> authoritative(accepted));
        action("close_allowed_settings", () -> click(button("Close")));
        request("natural:start_allowed", () -> authoritative(accepted));
        awaitNatural("allowed_ready");
        step("wait_for_natural_miniboss_hud", 15000, () -> {}, () -> hud.has("entityId")
                && hud.get("entityId").getAsInt() == latest.getAsJsonObject("natural").getAsJsonObject("positive").get("entityId").getAsInt()
                && !hud.getAsJsonArray("traits").isEmpty(), () -> {});
        capture("natural-01-allowed-and-cap.png");
        request("natural:clear_allowed", () -> require(latest.getAsJsonObject("natural").get("activeCount").getAsInt() == 0, "Cap not cleared for negative control"));
        editor("open_operator_disabled_control", OperatorNaturalClient::pressK, () -> require(editorReply.getAsJsonObject("config").equals(accepted), "Second native snapshot differs"));
        action("disable_operator_rules", () -> toggle(false));
        editor("apply_operator_disabled", () -> click(button("Apply")), () -> saved(false, 2));
        request("snapshot:natural_disabled_saved", () -> authoritative(accepted));
        action("close_disabled_settings", () -> click(button("Close")));
        request("natural:start_disabled", () -> authoritative(accepted));
        awaitNatural("disabled_ready");
        step("wait_for_empty_disabled_hud", 15000, () -> {}, () -> hud.has("entityId") && hud.get("entityId").getAsInt() == -1, () -> {});
        capture("natural-02-disabled-matched.png");
        request("natural:finish", () -> {
            authoritative(accepted); require(latest.getAsJsonObject("natural").get("phase").getAsString().equals("passed"), "Server natural verdict not passed");
        });
        request("finish", () -> authoritative(accepted));
    }

    private static void countPlan() {
        request("snapshot:count_initial", () -> {
            baseline = latest.getAsJsonObject("active").deepCopy(); authoritative(baseline);
            require(!baseline.get("enabled").getAsBoolean() && baseline.get("revision").getAsLong() == 0, "Not a fresh default");
        });
        editor("native_k_trait_maximum", OperatorNaturalClient::pressK, () -> require(editorReply.getAsJsonObject("config").equals(baseline), "Initial editor differs"));
        action("native_maximum_two_and_fixed_setup", () -> {
            require(Integer.parseInt(field("Minimum traits").getValue()) == 2, "Packaged minimum differs");
            toggle(true); replace(field("Spawn chance"), "1.0");
            replace(field("Ultra chance"), "0.0"); replace(field("Infernal chance"), "0.0");
            replace(field("Maximum traits"), "2");
        });
        editor("native_apply_maximum_two", () -> click(button("Apply")), () -> countSaved(2, 1));
        request("snapshot:count_bounded_saved", () -> authoritative(accepted));
        capture("count-01-maximum-editor.png");
        action("native_close_maximum_two", () -> click(button("Close")));
        request("count:start_bounded", () -> authoritative(accepted));
        awaitCount("bounded_ready");
        countHud("bounded", 2); capture("count-02-natural-two.png");
        editor("native_k_matched_maximum", OperatorNaturalClient::pressK, () -> require(editorReply.getAsJsonObject("config").equals(accepted), "Control editor differs"));
        action("native_change_maximum_only", () -> replace(field("Maximum traits"), "3"));
        editor("native_apply_maximum_three", () -> click(button("Apply")), () -> countSaved(3, 2));
        request("snapshot:count_control_saved", () -> authoritative(accepted));
        action("native_close_maximum_three", () -> click(button("Close")));
        request("count:start_control", () -> authoritative(accepted));
        awaitCount("control_ready");
        countHud("control", 3); capture("count-03-natural-three.png");
        request("count:finish", () -> { authoritative(accepted); require(latest.getAsJsonObject("count").get("phase").getAsString().equals("passed"), "Trait-count verdict incomplete"); });
        request("finish", () -> authoritative(accepted));
    }
    private static void countSaved(int maximum, long revision) {
        require(!editorReply.has("error") && editorReply.has("message") && editorReply.get("message").getAsString().startsWith("Saved."), "Native Apply did not acknowledge maximum save");
        JsonObject next = editorReply.getAsJsonObject("config").deepCopy();
        require(next.get("enabled").getAsBoolean() && next.get("spawnChance").getAsDouble() == 1 && next.get("revision").getAsLong() == revision
                && next.get("minTraits").getAsInt() == 2 && next.get("maxTraits").getAsInt() == maximum
                && next.get("ultraChance").getAsDouble() == 0 && next.get("infernalChance").getAsDouble() == 0
                && TraitCountEvidence.unrelatedEqual(baseline, next), "Unexpected trait-count setup or unrelated change");
        if (revision == 2) {
            JsonObject a = accepted.deepCopy(), b = next.deepCopy();
            for (String key : List.of("maxTraits", "revision")) { a.remove(key); b.remove(key); }
            require(a.equals(b), "Matched control changed more than maximum traits and revision");
        }
        accepted = next;
        require(Integer.parseInt(field("Maximum traits").getValue()) == maximum, "Acknowledged native maximum differs");
    }
    private static void awaitCount(String expected) {
        step("await_count_" + expected, 190000, () -> nextPoll = 0, () -> {
            if (latest != null && expected.equals(latest.getAsJsonObject("count").get("phase").getAsString())) { authoritative(accepted); return true; }
            if (System.nanoTime() >= nextPoll) { nextPoll = System.nanoTime() + 2_000_000_000L; EditorFlowEvidence.request("snapshot:count_poll"); }
            return false;
        }, () -> {});
    }
    private static void countHud(String subject, int traits) {
        step("wait_for_count_hud_" + subject, 15000, () -> {}, () -> hud.has("entityId")
                && hud.get("entityId").getAsInt() == latest.getAsJsonObject("count").getAsJsonObject(subject).get("entityId").getAsInt()
                && hud.getAsJsonArray("traits").size() == traits, () -> {});
    }

    private static void entityPlan() {
        request("snapshot:entity_initial", () -> {
            baseline = latest.getAsJsonObject("active").deepCopy(); authoritative(baseline);
            require(!baseline.get("enabled").getAsBoolean() && baseline.get("revision").getAsLong() == 0, "Not a fresh default");
        });
        editor("native_k_entity_exclusion", OperatorNaturalClient::pressK, () -> require(editorReply.getAsJsonObject("config").equals(baseline), "Initial editor differs"));
        action("native_fixed_global_setup", () -> { toggle(true); replace(field("Spawn chance"), "1.0"); });
        action("native_mobs_tab_excluded", () -> click(button("Mobs")));
        action("native_exclude_zombie", () -> entityToggle(false));
        editor("native_apply_entity_exclusion", () -> click(button("Apply")), () -> entitySaved(false, 1));
        request("snapshot:entity_excluded_saved", () -> authoritative(accepted));
        capture("entity-01-excluded-editor.png");
        action("native_close_exclusion_editor", () -> click(button("Close")));
        request("entity:start_excluded", () -> authoritative(accepted));
        awaitEntity("excluded_ready");
        editor("native_k_matched_entity_control", OperatorNaturalClient::pressK, () -> require(editorReply.getAsJsonObject("config").equals(accepted), "Matched-control editor snapshot differs"));
        action("native_mobs_tab_allowed", () -> click(button("Mobs")));
        action("native_allow_zombie_only", () -> entityToggle(true));
        editor("native_apply_matched_entity_control", () -> click(button("Apply")), () -> entitySaved(true, 2));
        request("snapshot:entity_allowed_saved", () -> authoritative(accepted));
        action("native_close_matched_editor", () -> click(button("Close")));
        request("entity:start_allowed", () -> authoritative(accepted));
        awaitEntity("allowed_ready");
        step("wait_for_matched_natural_hud", 15000, () -> {}, () -> hud.has("entityId")
                && hud.get("entityId").getAsInt() == latest.getAsJsonObject("entity").getAsJsonObject("allowed").get("entityId").getAsInt()
                && !hud.getAsJsonArray("traits").isEmpty(), () -> {});
        capture("entity-02-matched-natural.png");
        request("entity:finish", () -> { authoritative(accepted); require(latest.getAsJsonObject("entity").get("phase").getAsString().equals("passed"), "Entity verdict incomplete"); });
        request("finish", () -> authoritative(accepted));
    }
    private static void entitySaved(boolean enabled, long revision) {
        require(!editorReply.has("error") && editorReply.has("message") && editorReply.get("message").getAsString().startsWith("Saved."), "Native Apply did not acknowledge entity save");
        JsonObject next = editorReply.getAsJsonObject("config").deepCopy();
        require(next.get("enabled").getAsBoolean() && next.get("spawnChance").getAsDouble() == 1 && next.get("revision").getAsLong() == revision
                && next.getAsJsonObject("entities").getAsJsonObject(EntityExclusionEvidence.TYPE).get("enabled").getAsBoolean() == enabled
                && EntityExclusionEvidence.unrelatedEqual(baseline, next), "Unexpected entity/global/unrelated rule change");
        if (revision == 2) {
            JsonObject a = accepted.deepCopy(), b = next.deepCopy(); a.remove("revision"); b.remove("revision");
            a.getAsJsonObject("entities").getAsJsonObject(EntityExclusionEvidence.TYPE).remove("enabled");
            b.getAsJsonObject("entities").getAsJsonObject(EntityExclusionEvidence.TYPE).remove("enabled");
            require(a.equals(b), "Matched control altered something other than the existing entity flag");
        }
        accepted = next;
        require(entityButton().getMessage().getString().equals(enabled ? "On" : "Off"), "Acknowledged native entity toggle differs");
    }
    private static void awaitEntity(String expected) {
        step("await_entity_" + expected, 190000, () -> nextPoll = 0, () -> {
            if (latest != null && expected.equals(latest.getAsJsonObject("entity").get("phase").getAsString())) { authoritative(accepted); return true; }
            if (System.nanoTime() >= nextPoll) { nextPoll = System.nanoTime() + 2_000_000_000L; EditorFlowEvidence.request("snapshot:entity_poll"); }
            return false;
        }, () -> {});
    }
    private static String selectedEntity() {
        try { var f = StellarAdminScreen.class.getDeclaredField("selectedEntity"); f.setAccessible(true); return (String) f.get(screen()); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    private static Button entityButton() {
        require(EntityExclusionEvidence.TYPE.equals(selectedEntity()) && widgets().stream().anyMatch(w -> "Search Mobs".equals(w.getMessage().getString())), "Native Mobs tab did not select the packaged zombie");
        List<Button> toggles = widgets().stream().filter(w -> w instanceof Button && List.of("On", "Off").contains(w.getMessage().getString())).map(Button.class::cast).toList();
        require(toggles.size() == 1, "Entity enabled toggle is ambiguous"); return toggles.getFirst();
    }
    private static void entityToggle(boolean enabled) {
        require(Double.parseDouble(field("Spawn chance").getValue()) == -1, "Per-entity inherited chance changed");
        if (!entityButton().getMessage().getString().equals(enabled ? "On" : "Off")) click(entityButton());
        require(entityButton().getMessage().getString().equals(enabled ? "On" : "Off"), "Native entity toggle did not change");
        JsonObject input = text("entity", selectedEntity()); input.addProperty("setting", "Entity enabled"); input.addProperty("value", enabled); log("native_entity_choice", input);
    }

    private static void persistencePlan() {
        int boot = OperatorPersistenceEvidence.boot();
        request("snapshot:persistence_initial", () -> {
            baseline = latest.getAsJsonObject("active").deepCopy(); authoritative(baseline);
            require(!baseline.get("enabled").getAsBoolean(), "Spawning must stay disabled");
            if (boot == 1) require(baseline.get("revision").getAsLong() == 0, "Fresh first boot required");
            else {
                accepted = latest.getAsJsonObject("persistence").getAsJsonObject("checkpoint").getAsJsonObject("savedConfig").deepCopy();
                require(baseline.equals(accepted), "Second JVM did not load the saved operator config");
                require(latest.getAsJsonObject("persistence").has("restartComparison"), "Server restart comparison missing");
            }
        });
        editor("native_k_persistence_boot_" + boot, OperatorNaturalClient::pressK, () -> {
            require(!editorReply.has("error") && editorReply.getAsJsonObject("config").equals(baseline), "Reopened native editor differs from server");
            require(Double.parseDouble(field("Spawn chance").getValue()) == baseline.get("spawnChance").getAsDouble(), "Native field does not display the authoritative value");
        });
        if (boot == 1) {
            action("native_change_spawn_chance_only", () -> replace(field("Spawn chance"), "0.375"));
            editor("native_apply_persistence_setting", () -> click(button("Apply")), () -> {
                require(!editorReply.has("error") && editorReply.has("message") && editorReply.get("message").getAsString().startsWith("Saved."), "Native Apply did not acknowledge save");
                accepted = editorReply.getAsJsonObject("config").deepCopy();
                require(accepted.get("spawnChance").getAsDouble() == OperatorPersistenceEvidence.CHANCE && accepted.get("revision").getAsLong() == 1, "Wrong saved setting/revision");
                JsonObject a = baseline.deepCopy(), b = accepted.deepCopy();
                for (String key : List.of("spawnChance", "revision")) { a.remove(key); b.remove(key); }
                require(a.equals(b), "Native setting save changed unrelated rules");
            });
            request("persistence:checkpoint", () -> authoritative(accepted));
        } else request("snapshot:persistence_reopened", () -> authoritative(accepted));
        action("verify_visible_persisted_value", () -> require(Double.parseDouble(field("Spawn chance").getValue()) == OperatorPersistenceEvidence.CHANCE, "Expected visible restored chance 0.375"));
        capture(boot == 1 ? "persistence-01-native-applied.png" : "persistence-02-native-restored.png");
        action("native_close_persistence_editor", () -> click(button("Close")));
        request("persistence:finish", () -> {
            authoritative(accepted); require(latest.getAsJsonObject("persistence").get("phase").getAsString().equals("passed"), "Persistence verdict incomplete");
        });
    }

    private static void saved(boolean enabled, long revision) {
        require(!editorReply.has("error") && editorReply.has("message") && editorReply.get("message").getAsString().startsWith("Saved."), "Native Apply did not acknowledge save");
        accepted = editorReply.getAsJsonObject("config").deepCopy();
        require(accepted.get("enabled").getAsBoolean() == enabled && accepted.get("spawnChance").getAsDouble() == 1
                && accepted.get("revision").getAsLong() == revision && accepted.get("maxActivePerLevel").getAsInt() == 1
                && accepted.get("maxHealth").getAsDouble() == 24, "Saved operator rules differ");
        JsonObject a = baseline.deepCopy(), b = accepted.deepCopy();
        for (String key : List.of("enabled", "spawnChance", "revision", "maxActivePerLevel", "maxHealth")) { a.remove(key); b.remove(key); }
        require(a.equals(b), "Unrelated preset rules changed");
    }
    private static void authoritative(JsonObject expected) {
        require(latest.get("permissionLevel").getAsInt() == 2 && latest.getAsJsonObject("active").equals(expected)
                && latest.getAsJsonObject("disk").getAsJsonObject("config").equals(expected), "Server/disk/operator acknowledgment mismatch");
        require(latest.getAsJsonArray("validation").isEmpty() && latest.get("safeguardsUnchanged").getAsBoolean()
                && (PERSISTENCE || latest.getAsJsonObject("existingControl").get("unchanged").getAsBoolean()), "Safeguard or existing mob changed");
    }
    private static void request(String action, Runnable finish) {
        step("observer_" + action, 12000, () -> { latest = null; EditorFlowEvidence.request(action); }, () -> latest != null, finish);
    }
    private static void awaitNatural(String expected) {
        step("await_" + expected, 190000, () -> nextPoll = 0, () -> {
            if (latest != null && expected.equals(latest.getAsJsonObject("natural").get("phase").getAsString())) { authoritative(accepted); return true; }
            if (System.nanoTime() >= nextPoll) { nextPoll = System.nanoTime() + 2_000_000_000L; EditorFlowEvidence.request("snapshot:natural_poll"); }
            return false;
        }, () -> {});
    }
    private static void editor(String name, Runnable input, Runnable finish) {
        step(name, 12000, () -> { beforeSerial = serial; input.run(); }, () -> serial > beforeSerial, finish);
    }
    private static void step(String name, long timeout, Runnable start, BooleanSupplier ready, Runnable finish) {
        steps.addLast(new Step(name, timeout, start, ready, finish, new long[1]));
    }
    private static void action(String name, Runnable input) { step(name, 5000, input, () -> true, () -> {}); }
    private static void pressK() {
        require(Minecraft.getInstance().screen == null, "K requires world screen");
        log("native_key_mapping", text("key", "K")); KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_K));
    }
    private static StellarAdminScreen screen() { require(Minecraft.getInstance().screen instanceof StellarAdminScreen, "Production editor absent"); return (StellarAdminScreen) Minecraft.getInstance().screen; }
    private static List<AbstractWidget> widgets() { return screen().children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast).toList(); }
    private static Button button(String label) { return widgets().stream().filter(w -> w instanceof Button && label.equals(w.getMessage().getString())).map(Button.class::cast).findFirst().orElseThrow(); }
    private static EditBox field(String label) { return widgets().stream().filter(w -> w instanceof EditBox && label.equals(w.getMessage().getString())).map(EditBox.class::cast).findFirst().orElseThrow(); }
    private static void toggle(boolean enabled) {
        int y = field("Spawn chance").getY();
        Button toggle = widgets().stream().filter(w -> w instanceof Button && w.getY() == y && w.getX() < field("Spawn chance").getX()
                && List.of("On", "Off").contains(w.getMessage().getString())).map(Button.class::cast).findFirst().orElseThrow();
        if (!toggle.getMessage().getString().equals(enabled ? "On" : "Off")) click(toggle);
        require(widgets().stream().anyMatch(w -> w instanceof Button && w.getY() == y
                && w.getX() < field("Spawn chance").getX() && w.getMessage().getString().equals(enabled ? "On" : "Off")), "Native toggle failed");
    }
    private static void click(AbstractWidget widget) {
        require(widget.active && widget.visible, "Native input target not available");
        Screen s = screen(); double x = widget.getX() + widget.getWidth() / 2.0, y = widget.getY() + widget.getHeight() / 2.0;
        JsonObject input = text("label", widget.getMessage().getString()); input.addProperty("x", x); input.addProperty("y", y); log("native_mouse_click", input);
        s.afterMouseAction(); boolean handled = ClientHooks.onScreenMouseClickedPre(s, x, y, 0);
        if (!handled) { handled = s.mouseClicked(x, y, 0); handled = ClientHooks.onScreenMouseClickedPost(s, x, y, 0, handled); }
        require(handled, "Production screen did not handle click");
        if (Minecraft.getInstance().screen == s && !ClientHooks.onScreenMouseReleasedPre(s, x, y, 0)) {
            boolean released = s.mouseReleased(x, y, 0); ClientHooks.onScreenMouseReleasedPost(s, x, y, 0, released);
        }
    }
    private static void key(int code) {
        Screen s = screen(); s.afterKeyboardAction();
        if (!ClientHooks.onScreenKeyPressedPre(s, code, 0, 0) && !s.keyPressed(code, 0, 0)) ClientHooks.onScreenKeyPressedPost(s, code, 0, 0);
        if (!ClientHooks.onScreenKeyReleasedPre(s, code, 0, 0) && !s.keyReleased(code, 0, 0)) ClientHooks.onScreenKeyReleasedPost(s, code, 0, 0);
    }
    private static void replace(EditBox field, String value) {
        String label = field.getMessage().getString(); click(field); key(GLFW.GLFW_KEY_HOME);
        int length = field.getValue().length(); for (int i = 0; i < length; i++) key(GLFW.GLFW_KEY_DELETE);
        for (char c : value.toCharArray()) { Screen s = screen(); if (!ClientHooks.onScreenCharTypedPre(s, c, 0) && !s.charTyped(c, 0)) ClientHooks.onScreenCharTypedPost(s, c, 0); }
        require(value.equals(field.getValue()), "Native characters did not reach field");
        JsonObject input = text("label", label); input.addProperty("value", value); input.addProperty("method", "Screen Home/Delete/charTyped with NeoForge hooks"); log("native_text_input", input);
    }
    private static void capture(String name) {
        step("capture_" + name, 15000, () -> { captureName = name; frameWritten = false; framePending = true; nextPoll = System.nanoTime() + 1_000_000_000L; }, () -> frameWritten, () -> {});
    }
    private static void render(RenderFrameEvent.Post ignored) {
        if (finished || !framePending || System.nanoTime() < nextPoll) return;
        Minecraft mc = Minecraft.getInstance();
        boolean editorFrame = PERSISTENCE || (ENTITY || COUNT) && captureName.endsWith("-editor.png");
        if (editorFrame ? !(mc.screen instanceof StellarAdminScreen) : mc.screen != null) return;
        framePending = false;
        try {
            Files.createDirectories(dir); String name = captureName;
            JsonObject entry = text("file", "screenshots/" + name);
            entry.addProperty("originalFramebuffer", true); entry.addProperty("width", mc.getWindow().getWidth()); entry.addProperty("height", mc.getWindow().getHeight());
            entry.addProperty("clientTick", ticks); entry.addProperty("screen", mc.screen == null ? "in-game" : mc.screen.getClass().getName());
            if (PERSISTENCE) {
                entry.addProperty("boot", OperatorPersistenceEvidence.boot());
                entry.addProperty("visibleSpawnChance", field("Spawn chance").getValue());
                entry.addProperty("guiScaleActual", mc.getWindow().getGuiScale());
                entry.add("nativeEditorReply", editorReply.deepCopy());
            } else if (COUNT && editorFrame) {
                entry.addProperty("visibleMaximumTraits", field("Maximum traits").getValue());
                entry.addProperty("visibleMinimumTraits", field("Minimum traits").getValue());
                entry.addProperty("visibleUltraChance", field("Ultra chance").getValue());
                entry.addProperty("visibleInfernalChance", field("Infernal chance").getValue());
                entry.addProperty("guiScaleActual", mc.getWindow().getGuiScale()); entry.add("nativeEditorReply", editorReply.deepCopy());
            } else if (ENTITY && editorFrame) {
                entry.addProperty("selectedEntity", selectedEntity());
                entry.addProperty("visibleEntityEnabled", entityButton().getMessage().getString());
                entry.addProperty("visibleEntitySpawnChance", field("Spawn chance").getValue());
                entry.addProperty("guiScaleActual", mc.getWindow().getGuiScale()); entry.add("nativeEditorReply", editorReply.deepCopy());
            } else entry.addProperty("staging", "These exact naturally spawned entities were moved to the generated display area only after authoritative birth and assignment observations.");
            entry.add("serverObservation", latest.deepCopy()); entry.add("productionHud", hud.deepCopy());
            Screenshot.grab(dir.toFile(), name, mc.getMainRenderTarget(), message -> mc.execute(() -> {
                try {
                    byte[] bytes = Files.readAllBytes(dir.resolve("screenshots").resolve(name));
                    entry.addProperty("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
                    captures.add(entry); frameWritten = true;
                } catch (Exception e) { fail(e); }
            }));
        } catch (Exception e) { fail(e); }
    }
    private static void finish() throws Exception {
        require(captures.size() == (PERSISTENCE ? 1 : COUNT ? 3 : 2) && "passed".equals(latest.getAsJsonObject(OBSERVER).get("phase").getAsString()), "Incomplete focused evidence");
        JsonObject report = text("status", "passed"); report.add("productionArtifact", identity); report.add("captures", captures);
        report.add("operatorReplies", replies); report.add("nativeInputs", inputs); report.add("finalObservation", latest);
        report.addProperty("scope", "Native operator setup feeds actual natural spawns on exact test.7; two original world frames. No repeat UI matrix, Reload regression, restart or full replacement claim.");
        if (PERSISTENCE) {
            report.addProperty("boot", OperatorPersistenceEvidence.boot());
            report.addProperty("scope", "One native Spawn chance Apply, normal server restart, then reopened native K editor. Two original frames across distinct server/client JVMs; no natural-spawn or UI matrix rerun.");
        }
        if (ENTITY) report.addProperty("scope", "One native zombie Entity enabled exclusion and matched fresh natural control. Global policy held constant; original native editor and matched-world frames. No global-policy, cap-boundary, restart, Reload or UI matrix rerun.");
        if (COUNT) report.addProperty("scope", "Native base Maximum traits 2 versus 3 on matched natural zombies; minimum 2 and nested-tier chances 0 held fixed. Three original frames, no global-policy/restart/UI matrix or total-count-with-tier-bonuses claim.");
        Files.createDirectories(dir); Files.writeString(dir.resolve("editor-complete.json"), StellarConfig.GSON.toJson(report));
        finished = true; Minecraft.getInstance().stop();
    }
    private static void log(String kind, JsonObject detail) {
        try { JsonObject r = text("kind", kind); r.addProperty("clientTick", ticks); r.add("detail", detail.deepCopy());
            if (kind.startsWith("native_")) inputs.add(r.deepCopy());
            Files.createDirectories(dir); Files.writeString(dir.resolve("events.jsonl"), r + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private static JsonObject text(String key, String value) { JsonObject r = new JsonObject(); r.addProperty(key, value); return r; }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
    private static void fail(Exception e) {
        if (finished) return; finished = true;
        System.err.println("STELLAR_OPERATOR_NATURAL_CLIENT_FAILED " + phase + " " + e); e.printStackTrace(System.err);
        try { Files.createDirectories(dir); JsonObject r = text("error", e.toString()); r.addProperty("phase", phase); Files.writeString(dir.resolve("natural-client-failed.json"), r.toString()); } catch (Exception ignored) {}
        Minecraft.getInstance().stop();
    }
}
