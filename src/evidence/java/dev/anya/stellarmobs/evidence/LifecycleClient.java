package dev.anya.stellarmobs.evidence;

import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import dev.anya.stellarmobs.client.StellarAdminScreen;
import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.network.StellarNetwork;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.*;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Original framebuffers from the normal production HUD and read-only K editor.
 * No Apply/Reload repetition, presentation helper or production rebuild. */
public final class LifecycleClient {
    private static final String SUBJECT="ac18b3a21bd16e5c75e120bacc0143d8cdeee96e016779fc60dfcdc2f45626a1";
    private static final int BOOT=Integer.getInteger("stellarmobs.evidence.lifecycle.boot",1);
    private static final boolean LEGACY="infernal12113".equals(System.getenv("STELLAR_LIFECYCLE_PROFILE"));
    private static final Deque<Step> steps=new ArrayDeque<>();
    private static final JsonArray captures=new JsonArray(),events=new JsonArray();
    private static Path directory;
    private static JsonObject identity,state,lastReply,lastEditor,hud=new JsonObject();
    private static Step current;
    private static Capture capture;
    private static long started,warmup,lastPoll,editorSerial;
    private static int ticks;
    private static boolean configured,finished,polling,captureWritten,failing;
    private static String phase="waiting_world",failure;
    private static long failureDeadline;
    private record Capture(String filename,String scenario,long earliest,boolean diagnostic) {}
    private static final class Step {
        final String name;final long limit;final Runnable start,finish;final BooleanSupplier ready;long began;
        Step(String n,long ms,Runnable s,BooleanSupplier r,Runnable f){name=n;limit=ms*1_000_000L;start=s;ready=r;finish=f;}
    }
    private LifecycleClient() {}
    public static void register(){LifecycleEvidence.clientResponse=LifecycleClient::response;NeoForge.EVENT_BUS.addListener(LifecycleClient::tick);NeoForge.EVENT_BUS.addListener(LifecycleClient::render);}
    private static void tick(ClientTickEvent.Post ignored) {
        if(finished)return;
        Minecraft mc=Minecraft.getInstance();if(directory==null)directory=mc.gameDirectory.toPath().resolve("lifecycle-evidence");
        if(started==0)started=System.nanoTime();ticks++;
        try {
            if(failing){if(System.nanoTime()>failureDeadline)stopFailed();return;}
            require(System.nanoTime()-started<480_000_000_000L,"Bounded client lifecycle window expired in "+phase);
            if(mc.player==null||mc.level==null)return;
            if(mc.screen!=null)GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),mc.getWindow().getScreenWidth()-3-(ticks&1),mc.getWindow().getScreenHeight()-3);
            else {mc.player.setYRot(0);mc.player.setXRot(0);mc.player.yRotO=0;mc.player.xRotO=0;}
            if(!configured){
                // Observe an early server failure before its normal diagnostic
                // shutdown; do not spend the whole client timeout at disconnect.
                if(System.nanoTime()-lastPoll>1_000_000_000L){lastPoll=System.nanoTime();LifecycleEvidence.request("status");}
                if(warmup==0)warmup=System.nanoTime();if(System.nanoTime()-warmup<20_000_000_000L)return;configure(mc);plan();configured=true;
            }
            if(polling&&System.nanoTime()-lastPoll>1_000_000_000L){lastPoll=System.nanoTime();LifecycleEvidence.request("status");}
            if(current==null){if(steps.isEmpty()){finish();return;}current=steps.removeFirst();current.began=System.nanoTime();phase=current.name;log("step_started",phase);current.start.run();}
            require(System.nanoTime()-current.began<current.limit,"Lifecycle client step timed out: "+phase);
            if(current.ready.getAsBoolean()){current.finish.run();log("step_completed",phase);current=null;}
        }catch(Throwable e){fail(e.toString());}
    }
    private static void configure(Minecraft mc) {
        require("true".equals(System.getenv("GITHUB_ACTIONS"))&&"StellarLifecycle".equals(mc.player.getGameProfile().getName()),"Not the authorized synthetic hosted client");
        identity=VisualEvidence.productionArtifact().deepCopy();require(identity.get("matchedWorkflowJar").getAsBoolean()&&SUBJECT.equals(identity.get("loadedJarSha256").getAsString()),"Client did not load the exact test.2 JAR");
        mc.options.pauseOnLostFocus=false;mc.options.hideGui=false;mc.options.tutorialStep=net.minecraft.client.tutorial.TutorialSteps.NONE;
        mc.options.fov().set(70);mc.options.guiScale().set(2);mc.resizeDisplay();
        require(mc.getWindow().getWidth()==1280&&mc.getWindow().getHeight()==960&&Math.round(mc.getWindow().getGuiScale())==2,"Unexpected framebuffer or GUI scale");
        Consumer<String> productionEditor=StellarNetwork.editorHandler;
        StellarNetwork.editorHandler=json->{try{lastEditor=JsonParser.parseString(json).getAsJsonObject();editorSerial++;}catch(RuntimeException e){fail(e.toString());}finally{productionEditor.accept(json);}};
        Consumer<String> productionHud=StellarNetwork.hudHandler;
        StellarNetwork.hudHandler=json->{try{hud=JsonParser.parseString(json).getAsJsonObject();}catch(RuntimeException e){fail(e.toString());}finally{productionHud.accept(json);}};
    }
    private static void response(String json) {
        try {lastReply=JsonParser.parseString(json).getAsJsonObject();require(lastReply.get("ok").getAsBoolean(),"Server observation failed: "+lastReply);state=lastReply.getAsJsonObject("state").deepCopy();require(state.getAsJsonArray("errors").isEmpty(),"Server reported errors");}
        catch(Throwable e){fail(e.toString());}
    }
    private static void plan() {
        String expected=BOOT==1?"ready_active":"ready_after_restart";
        step("observe_"+expected,360000,()->{polling=true;lastPoll=0;},()->state!=null&&expected.equals(state.get("stage").getAsString()),()->{
            polling=false;require(state.get("boot").getAsInt()==BOOT,"Wrong server boot");
            require(state.getAsJsonObject("metadata").getAsJsonObject("loadedProductionArtifact").get("loadedJarSha256").getAsString().equals(SUBJECT),"Client/server candidate mismatch");
            require(state.getAsJsonObject("config").get("blockWhenLegacyInstalled").getAsBoolean(),"Legacy protection changed");
            require(state.getAsJsonObject("selected").get("stellarOwned").getAsBoolean()!=LEGACY,"Unexpected subject ownership");
        });
        awaitHud(BOOT==2&&!LEGACY);
        screenshot(BOOT==1?"01-natural-subject.png":"01-after-process-restart.png",LEGACY?"Actual published Infernal Mobs subject; Stellar legacy guard prevents a second assignment or HUD":"Naturally assigned subject through the production focused HUD");
        if(BOOT==1) {
            action("prepare_persistence","prepare_persistence","ready_persisted");
            if(!LEGACY){awaitHud(true);screenshot("02-state-before-restart.png","Actual damage preparation left regen faded and its icon gray; state will be saved by normal shutdown");}
        }
        long[] before={0};
        step("read_only_production_k_editor",15000,()->{
            require(Minecraft.getInstance().screen==null,"Read-only K requires normal gameplay");before[0]=editorSerial;
            KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_K));log("key_input","Production registered K mapping; snapshot only");
        },()->editorSerial>before[0]&&Minecraft.getInstance().screen instanceof StellarAdminScreen,()->{
            require(!lastEditor.has("error")&&lastEditor.getAsJsonObject("config").equals(state.getAsJsonObject("config")),"Read-only editor snapshot differs from persisted server rules");
            require(lastEditor.getAsJsonObject("config").equals(state.getAsJsonObject("disk").getAsJsonObject("config")),"Read-only snapshot differs from saved file");
        });
        screenshot("03-persisted-rules.png","Read-only production K editor showing the server snapshot; Apply and Reload are not exercised again");
        step("close_editor_with_escape",5000,()->{
            var screen=Minecraft.getInstance().screen;require(screen instanceof StellarAdminScreen,"Expected production editor");
            screen.afterKeyboardAction();if(!ClientHooks.onScreenKeyPressedPre(screen,GLFW.GLFW_KEY_ESCAPE,0,0)&&!screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0))ClientHooks.onScreenKeyPressedPost(screen,GLFW.GLFW_KEY_ESCAPE,0,0);
        },()->Minecraft.getInstance().screen==null,()->{});
        action("normal_save_and_stop","finish","complete");
    }
    private static void awaitHud(boolean faded) {
        step("wait_for_production_hud_"+(faded?"faded":"active"),15000,()->{},()->{
            if(!hud.has("entityId"))return false;
            if(LEGACY)return hud.get("entityId").getAsInt()==-1&&hud.getAsJsonArray("traits").isEmpty();
            if(hud.get("entityId").getAsInt()!=state.getAsJsonObject("selected").get("entityId").getAsInt())return false;
            Set<String> disabled=new TreeSet<>();hud.getAsJsonArray("disabled").forEach(v->disabled.add(v.getAsString()));
            return hud.getAsJsonArray("traits").equals(state.getAsJsonObject("selected").getAsJsonArray("traits"))&&disabled.equals(faded?Set.of("regen"):Set.of());
        },()->{});
    }
    private static void action(String name,String action,String stage) {
        step(name,15000,()->{lastReply=null;LifecycleEvidence.request(action);log("fixture_request",action);},()->lastReply!=null&&action.equals(lastReply.get("action").getAsString())&&stage.equals(state.get("stage").getAsString()),()->{});
    }
    private static void screenshot(String file,String scenario){step("capture_"+file,15000,()->{captureWritten=false;capture=new Capture(file,scenario,System.nanoTime()+500_000_000L,false);},()->captureWritten,()->{});}
    private static void render(RenderFrameEvent.Post ignored) {
        if(finished||capture==null||System.nanoTime()<capture.earliest)return;
        Minecraft mc=Minecraft.getInstance();if(!capture.diagnostic&&mc.screen!=null&&!mouse(mc).get("parkedInMargin").getAsBoolean())return;
        Capture pending=capture;capture=null;
        try {
            Path output=pending.diagnostic?directory.resolve("diagnostics"):directory;Files.createDirectories(output);
            JsonObject entry=new JsonObject();entry.addProperty("file",(pending.diagnostic?"diagnostics/":"")+"screenshots/"+pending.filename);entry.addProperty("scenario",pending.scenario);
            entry.addProperty("originalFramebuffer",true);entry.addProperty("diagnosticOnly",pending.diagnostic);entry.addProperty("boot",BOOT);entry.addProperty("clientTick",ticks);
            entry.addProperty("width",mc.getWindow().getWidth());entry.addProperty("height",mc.getWindow().getHeight());entry.addProperty("guiScaleActual",mc.getWindow().getGuiScale());
            entry.addProperty("screen",mc.screen==null?"in-game":mc.screen.getClass().getName());entry.add("mouseAtCapture",mouse(mc));entry.add("visibleWidgets",widgets(mc));entry.add("latestProductionHud",hud.deepCopy());
            if(state!=null)entry.add("latestServerObservation",state.deepCopy());if(lastEditor!=null)entry.add("latestProductionEditorReply",lastEditor.deepCopy());
            Screenshot.grab(output.toFile(),pending.filename,mc.getMainRenderTarget(),message->mc.execute(()->{
                try {Path file=directory.resolve(entry.get("file").getAsString());require(Files.isRegularFile(file)&&Files.size(file)>64,"Original framebuffer not saved");entry.addProperty("sha256",sha(Files.readAllBytes(file)));captures.add(entry);write(failing?"failed":"running");captureWritten=true;}
                catch(Throwable e){fail(e.toString());}
                if(pending.diagnostic)stopFailed();
            }));
        }catch(Throwable e){if(pending.diagnostic)stopFailed();else fail(e.toString());}
    }
    private static JsonObject mouse(Minecraft mc){JsonObject v=new JsonObject();double x=mc.mouseHandler.xpos(),y=mc.mouseHandler.ypos();v.addProperty("x",x);v.addProperty("y",y);v.addProperty("parkedInMargin",x>=mc.getWindow().getScreenWidth()-8&&y>=mc.getWindow().getScreenHeight()-8);return v;}
    private static JsonArray widgets(Minecraft mc){JsonArray a=new JsonArray();if(mc.screen instanceof StellarAdminScreen)for(var child:mc.screen.children())if(child instanceof AbstractWidget w){JsonObject v=new JsonObject();v.addProperty("text",w.getMessage().getString());v.addProperty("x",w.getX());v.addProperty("y",w.getY());v.addProperty("width",w.getWidth());v.addProperty("height",w.getHeight());v.addProperty("active",w.active);v.addProperty("visible",w.visible);if(w instanceof EditBox e)v.addProperty("value",e.getValue());a.add(v);}return a;}
    private static void step(String name,long ms,Runnable start,BooleanSupplier ready,Runnable finish){steps.add(new Step(name,ms,start,ready,finish));}
    private static void log(String kind,String message){JsonObject e=new JsonObject();e.addProperty("kind",kind);e.addProperty("message",message);e.addProperty("phase",phase);e.addProperty("clientTick",ticks);events.add(e);System.out.println("STELLAR_LIFECYCLE_CLIENT "+e);}
    private static String sha(byte[] data)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));}
    private static JsonObject manifest(String status){JsonObject v=new JsonObject();v.addProperty("status",status);v.addProperty("scope","Original real-client framebuffers for naturally spawned mobs and a separate server process restart; K is read-only and previous Apply/Reload evidence is reused.");v.addProperty("boot",BOOT);v.addProperty("profile",System.getenv("STELLAR_LIFECYCLE_PROFILE"));v.addProperty("commit",System.getenv("GITHUB_SHA"));v.addProperty("run",System.getenv("GITHUB_RUN_ID"));v.addProperty("attempt",System.getenv("GITHUB_RUN_ATTEMPT"));v.addProperty("phase",phase);v.addProperty("javaRuntime",System.getProperty("java.runtime.version"));v.addProperty("expectedScreenshots",BOOT==1&&!LEGACY?3:2);v.add("captures",captures.deepCopy());v.add("events",events.deepCopy());if(identity!=null)v.add("loadedProductionArtifact",identity.deepCopy());if(state!=null)v.add("serverState",state.deepCopy());if(failure!=null)v.addProperty("error",failure);return v;}
    private static void write(String status)throws Exception{Files.createDirectories(directory);Files.writeString(directory.resolve("client-"+BOOT+".json"),StellarConfig.GSON.toJson(manifest(status)));}
    private static void finish(){try{require(captures.size()==(BOOT==1&&!LEGACY?3:2),"Missing original screenshots");require(state!=null&&state.get("stage").getAsString().equals("complete"),"Server observations incomplete");phase="complete";write("passed");Files.writeString(directory.resolve("client-"+BOOT+"-complete.json"),StellarConfig.GSON.toJson(manifest("passed")));finished=true;System.out.println("STELLAR_LIFECYCLE_CLIENT_COMPLETE boot="+BOOT+" screenshots="+captures.size());Minecraft.getInstance().stop();}catch(Throwable e){fail(e.toString());}}
    private static void fail(String error){if(finished||failing)return;failing=true;failure=error;System.err.println("STELLAR_LIFECYCLE_CLIENT_FAILED "+error);failureDeadline=System.nanoTime()+10_000_000_000L;capture=new Capture("failure.png","Failure diagnostic only: "+error,System.nanoTime(),true);try{write("failed");}catch(Exception ignored){}}
    private static void stopFailed(){if(finished)return;finished=true;phase="failed";try{write("failed");}catch(Exception ignored){}Minecraft.getInstance().stop();}
    private static void require(boolean pass,String message){if(!pass)throw new IllegalStateException(message);}
}
