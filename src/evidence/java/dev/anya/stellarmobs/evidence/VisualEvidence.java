package dev.anya.stellarmobs.evidence;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.core.MobState;
import dev.anya.stellarmobs.core.StellarEngine;
import dev.anya.stellarmobs.core.Trait;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Hosted-only synthetic scene and screenshot driver. Every image comes from the
 * real Minecraft framebuffer and normal Stellar HUD/editor code. This is a visual
 * demonstration, kept distinct from the headless mechanics suite.
 */
public final class VisualEvidence {
    private static final String USER = "StellarEvidence";
    private static final Map<UUID, Mob> subjects = new HashMap<>();
    private static Consumer<String> clientReply = ignored -> {};
    private static JsonObject artifactIdentity;
    private VisualEvidence() { }

    public record StageRequest(String stage) implements CustomPacketPayload {
        static final Type<StageRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence", "stage"));
        static final StreamCodec<RegistryFriendlyByteBuf, StageRequest> CODEC = StreamCodec.of((b, p) -> b.writeUtf(p.stage, 64), b -> new StageRequest(b.readUtf(64)));
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public record StageReply(String json) implements CustomPacketPayload {
        static final Type<StageReply> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence", "reply"));
        static final StreamCodec<RegistryFriendlyByteBuf, StageReply> CODEC = StreamCodec.of((b, p) -> b.writeUtf(p.json, 8192), b -> new StageReply(b.readUtf(8192)));
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public static void registerPackets(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(StageRequest.TYPE, StageRequest.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !enabled(player) || !player.hasPermissions(2)) return;
            JsonObject reply = new JsonObject();
            reply.addProperty("stage", packet.stage);
            try { prepare(player, packet.stage, reply); }
            catch (RuntimeException ex) { reply.addProperty("error", ex.toString()); }
            PacketDistributor.sendToPlayer(player, new StageReply(reply.toString()));
        }));
        registrar.playToClient(StageReply.TYPE, StageReply.CODEC, (packet, context) -> context.enqueueWork(() -> clientReply.accept(packet.json)));
    }
    private static boolean enabled(ServerPlayer player) {
        return Boolean.getBoolean("stellarmobs.evidence") && USER.equals(player.getGameProfile().getName());
    }
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !enabled(player)) return;
        player.serverLevel().getServer().getPlayerList().getOps().add(new ServerOpListEntry(player.getGameProfile(), 2, false));
        ServerLevel level = player.serverLevel();
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        level.setDayTime(6000);
        level.setWeatherParameters(0, 6000, false, false);
        // A small original vanilla-block display court, created only in the isolated world.
        for (int x=-13; x<=13; x++) for (int z=-7; z<=15; z++) {
            var floor = Math.abs(x)==13 || z==-7 || z==15 ? Blocks.PINK_CONCRETE : Blocks.SMOOTH_QUARTZ;
            level.setBlockAndUpdate(new BlockPos(x, 64, z), floor.defaultBlockState());
            for (int y=65; y<=72; y++) level.setBlockAndUpdate(new BlockPos(x,y,z), Blocks.AIR.defaultBlockState());
        }
        for (int x=-9; x<=9; x++) for (int y=65; y<=70; y++)
            level.setBlockAndUpdate(new BlockPos(x,y,12), (y==65 || y==70 ? Blocks.CHERRY_PLANKS : Blocks.PINK_CONCRETE).defaultBlockState());
        for (int x:List.of(-9,9)) for (int y=65; y<=71; y++)
            level.setBlockAndUpdate(new BlockPos(x,y,12), Blocks.SMOOTH_QUARTZ.defaultBlockState());
        for (int x:List.of(-7,7)) {
            level.setBlockAndUpdate(new BlockPos(x,64,8), Blocks.SEA_LANTERN.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x,65,8), Blocks.FLOWERING_AZALEA.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x,64,3), Blocks.SEA_LANTERN.defaultBlockState());
        }
        position(player);
        System.out.println("STELLAR_VISUAL_SCENE_READY synthetic_user=" + USER);
    }
    private static void position(ServerPlayer player) {
        player.setGameMode(GameType.SURVIVAL);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.connection.teleport(0.5,65,0.5,0,0);
    }
    private static void prepare(ServerPlayer player, String stage, JsonObject reply) {
        reply.add("productionArtifact", productionArtifact().deepCopy());
        if (stage.startsWith("fade_")) {
            Mob mob = subjects.get(player.getUUID());
            if (mob==null) throw new IllegalStateException("No synthetic miniboss");
            Trait wanted = stage.equals("fade_alchemist") ? Trait.ALCHEMIST : Trait.YOINK;
            MobState before = StellarEngine.state(mob);
            if (before==null || !before.active(wanted)) throw new IllegalStateException("Requested trait is not active");
            int index = before.active().indexOf(wanted);
            long seed = 0;
            for (;seed<100000;seed++) {
                RandomSource trial = RandomSource.create(seed);
                if (trial.nextDouble()<0.25 && trial.nextInt(before.active().size())==index) break;
            }
            if (seed==100000) throw new IllegalStateException("No deterministic fade seed");
            mob.setHealth(mob.getMaxHealth()*0.28f);
            mob.invulnerableTime=0;
            mob.getRandom().setSeed(seed);
            boolean damaged = mob.hurt(player.damageSources().playerAttack(player), 0.5f);
            mob.setDeltaMovement(Vec3.ZERO);
            MobState after = StellarEngine.state(mob);
            if (!damaged || after==null || !after.disabled.contains(wanted))
                throw new IllegalStateException("Real damage event did not fade " + wanted.id());
            after.save(mob);
            reply.addProperty("operation", "deterministic real server damage event below 30 percent health");
            reply.addProperty("fadedTrait", wanted.id());
            reply.addProperty("randomSeed", seed);
            reply.addProperty("manuallyInjectedDisabledState", false);
            describe(mob, reply);
            StellarEngine.hud(player);
            return;
        }
        if (!Set.of("pink","candy","floral","elemental").contains(stage)) throw new IllegalArgumentException("Unknown scene stage");
        Mob previous = subjects.remove(player.getUUID());
        if (previous!=null) previous.discard();
        ServerLevel level=player.serverLevel();
        Mob mob=stage.equals("floral") ? EntityType.IRON_GOLEM.create(level) : EntityType.ZOMBIE.create(level);
        if (mob==null) throw new IllegalStateException("Vanilla entity unavailable");
        List<Trait> traits=switch(stage) {
            case "candy" -> List.of(Trait.PUSH,Trait.BERSERK,Trait.BULWARK);
            case "floral" -> List.of(Trait.REGEN,Trait.BULWARK,Trait.UNYIELDING);
            case "elemental" -> List.of(Trait.BLAST_OFF,Trait.ALCHEMIST,Trait.STORM);
            default -> List.of(Trait.ALCHEMIST,Trait.YOINK,Trait.POISONOUS,Trait.BULWARK);
        };
        mob.moveTo(0.5,65,6.5,180,0);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setPersistenceRequired();
        mob.setCustomName(Component.literal(switch(stage) {
            case "candy" -> "Sugarplum Sentinel";
            case "floral" -> "Petalbound Guardian";
            case "elemental" -> "Moonwater Warden";
            default -> "Roseglass Sentinel";
        }));
        mob.setCustomNameVisible(false);
        if (mob.getType()==EntityType.ZOMBIE) mob.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));
        level.addFreshEntity(mob);
        if (!StellarEngine.assign(mob,traits)) {mob.discard();throw new IllegalStateException("Preset rejected visual fixture traits");}
        MobState state=StellarEngine.state(mob);
        state.theme=stage;state.save(mob);
        subjects.put(player.getUUID(),mob);
        position(player);
        reply.addProperty("operation", "explicit synthetic miniboss assignment; no AI; no existing world entities");
        reply.addProperty("manuallyInjectedDisabledState", false);
        describe(mob,reply);
        StellarEngine.hud(player);
    }
    private static void describe(Mob mob,JsonObject reply) {
        MobState state=StellarEngine.state(mob);
        reply.addProperty("entityId",mob.getId());
        reply.addProperty("entityType",net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
        reply.addProperty("health",mob.getHealth());reply.addProperty("maximumHealth",mob.getMaxHealth());
        reply.addProperty("theme",state.theme);
        JsonArray traits=new JsonArray(),disabled=new JsonArray();
        state.traits.forEach(t->traits.add(t.id()));state.disabled.forEach(t->disabled.add(t.id()));
        reply.add("traits",traits);reply.add("disabled",disabled);
    }
    /** Shared with headless server startup; this method loads no client classes. */
    static JsonObject productionArtifact() {
        if (artifactIdentity != null) return artifactIdentity;
        try {
            var information=net.neoforged.fml.ModList.get().getModFileById("stellarmobs");
            if(information==null)throw new IllegalStateException("Production mod is not loaded");
            Path loaded=information.getFile().getFilePath();
            if(!Files.isRegularFile(loaded)||!loaded.getFileName().toString().endsWith(".jar"))
                throw new IllegalStateException("Production mod was not loaded from a packaged JAR");
            String actual=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(loaded)));
            String expected=System.getenv("STELLAR_TEST_JAR_SHA256");
            if(expected!=null && !expected.equalsIgnoreCase(actual))
                throw new IllegalStateException("Loaded production JAR does not match the workflow test JAR hash");
            JsonObject identity=new JsonObject();
            identity.addProperty("loadedJar",loaded.getFileName().toString());
            identity.addProperty("loadedJarSha256",actual);
            identity.addProperty("matchedWorkflowJar",expected!=null && actual.equalsIgnoreCase(expected));
            artifactIdentity=identity;
            return identity;
        } catch(Exception ex) {throw new IllegalStateException("Cannot verify loaded production JAR: "+ex.getMessage(),ex);}
    }

    /** This class is loaded only by the evidence mod's client-side constructor branch. */
    public static final class Client {
        private record Step(String filename,String scenario,String stage,String tab,String selection,int scale,int frame) { }
        private static final List<Step> STEPS=List.of(
            new Step("01-pink-active-frame0.png","Pink miniboss HUD; active original trait icons; animation frame 0","pink",null,null,2,0),
            new Step("02-pink-active-frame1.png","Pink miniboss HUD; active original trait icons; animation frame 1",null,null,null,2,1),
            new Step("03-pink-active-frame2.png","Pink miniboss HUD; active original trait icons; animation frame 2",null,null,null,2,2),
            new Step("04-pink-active-frame3.png","Pink miniboss HUD; active original trait icons; animation frame 3",null,null,null,2,3),
            new Step("05-alchemist-faded.png","Potion icon grayed after an actual synthetic damage hit fades Alchemist","fade_alchemist",null,null,2,-1),
            new Step("06-yoink-faded.png","Yoink icon grayed after a second actual synthetic damage hit","fade_yoink",null,null,2,-1),
            new Step("07-candy-hud.png","Candy theme; one directional trait in a focused miniboss bar","candy",null,null,2,-1),
            new Step("08-floral-golem-hud.png","Floral theme; synthetic iron golem with one focused bar","floral",null,null,2,-1),
            new Step("09-elemental-hud.png","Elemental theme; Blast Off and text-free Alchemist potion icon","elemental",null,null,2,-1),
            new Step("10-editor-world-scale2.png","Real permission-checked server editor; global settings; GUI scale 2",null,"WORLD",null,2,-1),
            new Step("11-editor-golem-scale2.png","Real entity portrait and per-entity statistics editor; GUI scale 2",null,"MOBS","minecraft:iron_golem",2,-1),
            new Step("12-editor-yoink-scale3.png","Real modifier browser and Yoink icon; fixed controls; GUI scale 3",null,"TRAITS","yoink",3,-1),
            new Step("13-editor-potions-scale3.png","Real loaded potion registry browser and weighting controls; GUI scale 3",null,"POTIONS",null,3,-1),
            new Step("14-editor-blastoff-scale4.png","Real Blast Off editor with bounded controls and pagination; GUI scale 4",null,"TRAITS","blast_off",4,-1),
            new Step("14a-editor-left-scale4.png","Real leftward trait icon and controls; direction is relative to mob-to-target axis; GUI scale 4",null,"TRAITS","sidestep_left",4,-1),
            new Step("14b-editor-right-scale4.png","Real rightward trait icon and controls; opposite of leftward; GUI scale 4",null,"TRAITS","sidestep_right",4,-1),
            new Step("15-editor-visuals-scale4.png","Real reduced/off presentation controls; GUI scale 4",null,"VISUALS",null,4,-1),
            new Step("16-hud-animation-off.png","Focused HUD with icon animation and ornaments disabled",null,null,"animation_off",2,0)
        );
        private static int index=-1,elapsed=0,settle=0,totalTicks=0;
        private static String phase="waiting_world";
        private static JsonObject scene=new JsonObject();
        private static final JsonArray captures=new JsonArray();
        private static boolean renderCapture=false,finished=false;
        private static Path directory;
        private static final JsonArray clientTransitions=new JsonArray();
        private static String lastClientState="",failureMessage;
        private static JsonObject failureDiagnostic;
        private static boolean diagnosticCapturePending=false,diagnosticWriteWarned=false;
        private static long failureDeadlineNanos,worldReadyNanos;
        private Client() { }
        public static void register() {
            clientReply=Client::reply;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(Client::tick);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(Client::render);
        }
        private static void reply(String text) {
            if (finished || failureMessage!=null || !"waiting_stage".equals(phase)) return;
            JsonObject reply=JsonParser.parseString(text).getAsJsonObject();
            if(reply.has("error")){fail("Server fixture: "+reply.get("error").getAsString());return;}
            if(!STEPS.get(index).stage.equals(reply.get("stage").getAsString())){fail("Unexpected stage acknowledgement");return;}
            scene=reply;phase="settling";settle=40;elapsed=0;
        }
        private static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
            if(finished || !Boolean.getBoolean("stellarmobs.evidence"))return;
            var mc=net.minecraft.client.Minecraft.getInstance();
            if(directory==null)directory=mc.gameDirectory.toPath().resolve("stellar-evidence");
            totalTicks++;elapsed++;
            recordClientState(mc);
            if(failureMessage!=null) {
                if(System.nanoTime()>=failureDeadlineNanos) {
                    failureDiagnostic.addProperty("status","capture_timed_out");
                    failureDiagnostic.addProperty("captureError","No completed framebuffer callback within 10 seconds");
                    stopAfterFailure();
                }
                return;
            }
            if(totalTicks>4800){fail("Visual harness timed out in "+phase);return;}
            if(mc.player==null || mc.level==null) {
                if("waiting_world".equals(phase))worldReadyNanos=0L;
                return;
            }
            if(mc.screen instanceof dev.anya.stellarmobs.client.StellarAdminScreen) {
                // A screen opening/resizing can ignore the first mouse move. Alternate
                // two real native positions on successive ticks, including async opens.
                org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),
                        mc.getWindow().getScreenWidth()-3-(totalTicks&1),mc.getWindow().getScreenHeight()-3);
            }
            // Fixed synthetic viewing pose. Normal client movement packets carry it
            // to the server; HUD selection still follows production targeting code.
            if(mc.screen==null){mc.player.setYRot(0);mc.player.setXRot(0);mc.player.yRotO=0;mc.player.xRotO=0;}
            if("waiting_world".equals(phase)) {
                if(worldReadyNanos==0L) {
                    worldReadyNanos=System.nanoTime();
                    System.out.println("STELLAR_VISUAL_WORLD_WARMUP seconds=20; waiting for normal startup toasts to expire");
                }
                if(System.nanoTime()-worldReadyNanos<20_000_000_000L)return;
                try{productionArtifact();}catch(RuntimeException ex){fail(ex.getMessage());return;}
                mc.options.pauseOnLostFocus=false;mc.options.hideGui=false;
                mc.options.tutorialStep=net.minecraft.client.tutorial.TutorialSteps.NONE;
                mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
                mc.options.fov().set(70);
                next();return;
            }
            if("waiting_editor".equals(phase)) {
                if(mc.screen instanceof dev.anya.stellarmobs.client.StellarAdminScreen screen){present(screen);phase="settling";settle=30;elapsed=0;}
                else if(elapsed>240)fail("No authorized editor response");
                return;
            }
            if("waiting_stage".equals(phase)){if(elapsed>240)fail("No stage acknowledgement");return;}
            if("settling".equals(phase) && --settle<=0){renderCapture=true;phase="capture_pending";elapsed=0;}
            if(("capture_pending".equals(phase)||"saving".equals(phase))&&elapsed>240)fail("Screenshot did not complete");
        }
        private static void next() {
            var mc=net.minecraft.client.Minecraft.getInstance();
            if(++index>=STEPS.size()){finish();return;}
            Step step=STEPS.get(index);elapsed=0;
            mc.options.guiScale().set(step.scale);mc.resizeDisplay();
            if((int)Math.round(mc.getWindow().getGuiScale())!=step.scale){fail("Requested GUI scale "+step.scale+" was clamped to "+mc.getWindow().getGuiScale());return;}
            if(step.tab!=null) {
                if(mc.screen instanceof dev.anya.stellarmobs.client.StellarAdminScreen screen){present(screen);phase="settling";settle=30;}
                else {mc.setScreen(null);dev.anya.stellarmobs.network.StellarNetwork.requestEditor();phase="waiting_editor";}
            } else {
                mc.setScreen(null);
                if("animation_off".equals(step.selection)){var settings=dev.anya.stellarmobs.client.StellarClient.settings();settings.animation=0;settings.particles=0;settings.details=false;}
                if(step.stage!=null){phase="waiting_stage";PacketDistributor.sendToServer(new StageRequest(step.stage));}
                else {phase="settling";settle=20;}
            }
            System.out.println("STELLAR_VISUAL_STEP "+step.filename+" "+step.scenario);
        }
        private static void present(dev.anya.stellarmobs.client.StellarAdminScreen screen) {
            Step step=STEPS.get(index);screen.showTab(step.tab);
            if(step.selection!=null){if("MOBS".equals(step.tab))screen.selectEntity(step.selection);if("TRAITS".equals(step.tab))screen.selectTrait(step.selection);}
        }
        private static void render(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
            if(finished)return;
            if(failureMessage!=null) {
                if(diagnosticCapturePending) captureFailure();
                return;
            }
            if(!renderCapture)return;
            Step step=STEPS.get(index);
            int frame=dev.anya.stellarmobs.client.StellarClient.frame();
            if(step.frame>=0 && frame!=step.frame)return;
            var mc=net.minecraft.client.Minecraft.getInstance();
            JsonObject mouse=mouseState(mc);
            if(step.tab!=null&&!mouse.get("parkedInMargin").getAsBoolean())return;
            renderCapture=false;phase="saving";elapsed=0;
            try{
                Files.createDirectories(directory);
                Files.deleteIfExists(directory.resolve("screenshots").resolve(step.filename));
            }catch(Exception ex){fail(ex.toString());return;}
            net.minecraft.client.Screenshot.grab(directory.toFile(),step.filename,mc.getMainRenderTarget(),message->mc.execute(()->saved(step,frame,mouse)));
        }
        private static void saved(Step step,int frame,JsonObject mouse) {
            if(finished||failureMessage!=null)return;
            try {
                Path file=directory.resolve("screenshots").resolve(step.filename);
                if(!Files.isRegularFile(file)||Files.size(file)<64)throw new IllegalStateException("Framebuffer image was not saved");
                var mc=net.minecraft.client.Minecraft.getInstance();
                JsonObject entry=new JsonObject();entry.addProperty("file","screenshots/"+step.filename);entry.addProperty("scenario",step.scenario);
                entry.addProperty("sha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))));
                entry.addProperty("guiScaleRequested",step.scale);entry.addProperty("guiScaleActual",mc.getWindow().getGuiScale());
                entry.addProperty("width",mc.getWindow().getWidth());entry.addProperty("height",mc.getWindow().getHeight());
                entry.addProperty("guiWidth",mc.getWindow().getGuiScaledWidth());entry.addProperty("guiHeight",mc.getWindow().getGuiScaledHeight());
                entry.addProperty("animationFrame",frame);entry.addProperty("screen",mc.screen==null?"in-game":mc.screen.getClass().getName());
                entry.add("mouseAtCapture",mouse);
                entry.addProperty("mechanicsScope",step.stage!=null&&step.stage.startsWith("fade_")?"synthetic real damage event; see server acknowledgement":"visual demonstration; not a headless test screenshot");
                entry.add("serverScene",scene.deepCopy());captures.add(entry);writeManifest("running",null);next();
            } catch(Exception ex){fail(ex.toString());}
        }
        private static JsonObject manifest(String status,String error) {
            JsonObject result=new JsonObject();result.addProperty("status",status);
            result.addProperty("scope","Original framebuffer captures from a separate hosted visual demonstration. Synthetic generated world and actors; no player data or third-party resource packs. Headless mechanics tests are separate.");
            result.addProperty("minecraft","1.21.1");result.addProperty("neoforge","21.1.249");
            result.addProperty("commit",Objects.toString(System.getenv("GITHUB_SHA"),System.getProperty("stellarmobs.commit","unknown")));
            result.addProperty("githubRunId",Objects.toString(System.getenv("GITHUB_RUN_ID"),System.getProperty("stellarmobs.runId","unknown")));
            result.addProperty("githubRunAttempt",Objects.toString(System.getenv("GITHUB_RUN_ATTEMPT"),"unknown"));
            result.addProperty("testJarSha256",Objects.toString(System.getenv("STELLAR_TEST_JAR_SHA256"),"not supplied by workflow"));
            result.addProperty("runtime","Configured packaged production JAR plus isolated evidence source set; loader file and hash checked at execution before screenshots");
            if(artifactIdentity!=null)result.add("loadedProductionArtifact",artifactIdentity.deepCopy());
            result.addProperty("expectedScreenshots",STEPS.size());result.addProperty("capturedScreenshots",captures.size());result.add("captures",captures.deepCopy());
            result.add("clientState",clientState(net.minecraft.client.Minecraft.getInstance()));
            result.add("clientTransitions",clientTransitions.deepCopy());
            if(failureDiagnostic!=null)result.add("failureDiagnostic",failureDiagnostic.deepCopy());
            if(error!=null)result.addProperty("error",error);
            return result;
        }
        private static JsonObject clientState(net.minecraft.client.Minecraft mc) {
            JsonObject state=new JsonObject();
            state.addProperty("tick",totalTicks);state.addProperty("phase",phase);
            state.addProperty("screen",mc.screen==null?"none":mc.screen.getClass().getName());
            state.addProperty("screenTitle",mc.screen==null?"":mc.screen.getTitle().getString());
            state.addProperty("overlay",mc.getOverlay()==null?"none":mc.getOverlay().getClass().getName());
            state.addProperty("hasPlayer",mc.player!=null);state.addProperty("hasLevel",mc.level!=null);
            state.addProperty("hasConnection",mc.getConnection()!=null);
            state.add("mouse",mouseState(mc));
            return state;
        }
        private static JsonObject mouseState(net.minecraft.client.Minecraft mc) {
            double x=mc.mouseHandler.xpos(),y=mc.mouseHandler.ypos();
            int w=mc.getWindow().getScreenWidth(),h=mc.getWindow().getScreenHeight();
            JsonObject mouse=new JsonObject();mouse.addProperty("x",x);mouse.addProperty("y",y);
            mouse.addProperty("guiX",x*mc.getWindow().getGuiScaledWidth()/Math.max(1,w));
            mouse.addProperty("guiY",y*mc.getWindow().getGuiScaledHeight()/Math.max(1,h));
            mouse.addProperty("parkedInMargin",x>=w-8&&x<w&&y>=h-8&&y<h);
            return mouse;
        }
        private static void recordClientState(net.minecraft.client.Minecraft mc) {
            JsonObject state=clientState(mc);
            String key=phase+"|"+state.get("screen")+"|"+state.get("overlay")+"|"+state.get("hasPlayer")+"|"+state.get("hasLevel");
            boolean changed=!key.equals(lastClientState);
            if(!changed && totalTicks%200!=0)return;
            lastClientState=key;
            if(changed && clientTransitions.size()<128)clientTransitions.add(state.deepCopy());
            System.out.println("STELLAR_VISUAL_CLIENT_STATE "+state);
            // Persist transitions even if an external timeout kills the process before fail().
            JsonObject diagnostic=new JsonObject();
            diagnostic.addProperty("scope","Client startup and screen diagnostics only; not successful UI or mechanics evidence");
            diagnostic.add("current",state);diagnostic.add("transitions",clientTransitions.deepCopy());
            try {
                Files.createDirectories(directory.resolve("diagnostics"));
                Files.writeString(directory.resolve("diagnostics/client-state.json"),StellarConfig.GSON.toJson(diagnostic));
            } catch(Exception ex) {
                if(!diagnosticWriteWarned){diagnosticWriteWarned=true;System.err.println("STELLAR_VISUAL_DIAGNOSTIC_WRITE_FAILED "+ex);}
            }
        }
        private static void writeManifest(String status,String error)throws Exception {
            Files.createDirectories(directory);Files.writeString(directory.resolve("manifest.json"),StellarConfig.GSON.toJson(manifest(status,error)));
        }
        private static void finish() {
            try{writeManifest("complete",null);Files.writeString(directory.resolve("visual-complete.json"),StellarConfig.GSON.toJson(manifest("complete",null)));}
            catch(Exception ex){fail(ex.toString());return;}
            finished=true;System.out.println("STELLAR_VISUAL_COMPLETE screenshots="+captures.size());net.minecraft.client.Minecraft.getInstance().stop();
        }
        private static void fail(String message) {
            if(finished||failureMessage!=null)return;
            failureMessage=message;renderCapture=false;
            var mc=net.minecraft.client.Minecraft.getInstance();
            if(directory==null)directory=mc.gameDirectory.toPath().resolve("stellar-evidence");
            failureDiagnostic=clientState(mc);
            failureDiagnostic.addProperty("scope","Failure framebuffer for troubleshooting only; excluded from successful mod screenshots and headless test evidence");
            failureDiagnostic.addProperty("productionArtifactVerified",artifactIdentity!=null);
            failureDiagnostic.addProperty("status","capture_pending");
            failureDiagnostic.addProperty("failure",message);
            diagnosticCapturePending=true;
            failureDeadlineNanos=System.nanoTime()+10_000_000_000L;
            phase="failure_capture";
            System.err.println("STELLAR_VISUAL_FAILED "+message);
            try{writeManifest("failed",message);}catch(Exception ignored){}
            // The next real rendered frame is captured; stopping here would lose the async PNG write.
        }
        private static void captureFailure() {
            diagnosticCapturePending=false;
            var mc=net.minecraft.client.Minecraft.getInstance();
            Path diagnosticDirectory=directory.resolve("diagnostics");
            try {
                Files.createDirectories(diagnosticDirectory);
                Files.deleteIfExists(diagnosticDirectory.resolve("screenshots/failure.png"));
                failureDiagnostic.add("framebufferState",clientState(mc));
                failureDiagnostic.addProperty("width",mc.getWindow().getWidth());
                failureDiagnostic.addProperty("height",mc.getWindow().getHeight());
                failureDiagnostic.addProperty("guiScaleActual",mc.getWindow().getGuiScale());
                failureDiagnostic.addProperty("status","saving");
                net.minecraft.client.Screenshot.grab(diagnosticDirectory.toFile(),"failure.png",mc.getMainRenderTarget(),message->mc.execute(Client::savedFailure));
            } catch(Exception ex) {
                failureDiagnostic.addProperty("status","capture_failed");
                failureDiagnostic.addProperty("captureError",ex.toString());
                stopAfterFailure();
            }
        }
        private static void savedFailure() {
            if(finished)return;
            try {
                Path file=directory.resolve("diagnostics/screenshots/failure.png");
                if(!Files.isRegularFile(file)||Files.size(file)<64)throw new IllegalStateException("Diagnostic framebuffer image was not saved");
                failureDiagnostic.addProperty("status","captured");
                failureDiagnostic.addProperty("file","diagnostics/screenshots/failure.png");
                failureDiagnostic.addProperty("sha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))));
                System.err.println("STELLAR_VISUAL_FAILURE_FRAMEBUFFER "+failureDiagnostic);
            } catch(Exception ex) {
                failureDiagnostic.addProperty("status","capture_failed");
                failureDiagnostic.addProperty("captureError",ex.toString());
            }
            stopAfterFailure();
        }
        private static void stopAfterFailure() {
            if(finished)return;
            finished=true;diagnosticCapturePending=false;phase="failed";
            try{writeManifest("failed",failureMessage);}catch(Exception ex){System.err.println("STELLAR_VISUAL_FAILURE_MANIFEST_WRITE_FAILED "+ex);}
            net.minecraft.client.Minecraft.getInstance().stop();
        }
    }
}
