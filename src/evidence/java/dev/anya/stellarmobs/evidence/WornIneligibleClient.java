package dev.anya.stellarmobs.evidence;

import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import dev.anya.stellarmobs.client.*;
import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.network.StellarNetwork;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Original unedited game frames. Real vanilla mouse attacks and the installed
 * native backpack key/packet path exercise identity refusal; setup is synthetic. */
public final class WornIneligibleClient {
    private static final int BOOT=Integer.getInteger("stellarmobs.evidence.wornineligible.boot",1);
    private static final Deque<Step> steps=new ArrayDeque<>();
    private static final JsonArray captures=new JsonArray(),events=new JsonArray();
    private static Path directory;
    private static JsonObject identity,dependency,state,lastReply,hud=new JsonObject();
    private static Step current;private static Capture capture;
    private static long start,warmup,lastPoll;
    private static int ticks;private static boolean configured,finished,polling,captured,failing;
    private static String phase="waiting_world",failure,nativeWarning;private static long failureDeadline;
    private static KeyMapping nativeBagKey;
    private static final String EXPECTED_WARNING="Duplicate backpack identity detected. Separate the duplicate before opening; contents were not changed.";
    private record Capture(String file,String scenario,int frame,long earliest,boolean diagnostic){}
    private static final class Step{
        final String name;final long limit;final Runnable start,finish;final BooleanSupplier ready;long began;
        Step(String n,long ms,Runnable s,BooleanSupplier r,Runnable f){name=n;limit=ms*1_000_000;start=s;ready=r;finish=f;}
    }
    private WornIneligibleClient(){}
    public static void register(){WornIneligibleEvidence.clientResponse=WornIneligibleClient::response;NeoForge.EVENT_BUS.addListener(WornIneligibleClient::tick);NeoForge.EVENT_BUS.addListener(WornIneligibleClient::render);NeoForge.EVENT_BUS.addListener(WornIneligibleClient::chat);}
    private static void tick(ClientTickEvent.Post ignored){
        if(finished)return;Minecraft mc=Minecraft.getInstance();if(directory==null)directory=mc.gameDirectory.toPath().resolve("worn-ineligible-evidence");if(start==0)start=System.nanoTime();ticks++;
        try{
            if(failing){if(System.nanoTime()>failureDeadline)stopFailed();return;}
            require(System.nanoTime()-start<360_000_000_000L,"Bounded client window expired in "+phase);
            if(mc.player==null||mc.level==null)return;
            if(mc.screen!=null)GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),mc.getWindow().getScreenWidth()-3-(ticks&1),mc.getWindow().getScreenHeight()-3);
            else{mc.player.setYRot(0);mc.player.setXRot(0);mc.player.yRotO=0;mc.player.xRotO=0;}
            if(!configured){if(System.nanoTime()-lastPoll>1_000_000_000){lastPoll=System.nanoTime();WornIneligibleEvidence.request("status");}if(warmup==0)warmup=System.nanoTime();if(System.nanoTime()-warmup<20_000_000_000L)return;configure(mc);plan();configured=true;}
            if(polling&&System.nanoTime()-lastPoll>500_000_000){lastPoll=System.nanoTime();WornIneligibleEvidence.request("status");}
            if(current==null){if(steps.isEmpty()){finish();return;}current=steps.removeFirst();current.began=System.nanoTime();phase=current.name;log("step_started",phase);current.start.run();}
            require(System.nanoTime()-current.began<current.limit,"Step timed out: "+phase);
            if(current.ready.getAsBoolean()){current.finish.run();log("step_completed",phase);current=null;}
        }catch(Throwable x){fail(x.toString());}
    }
    private static void configure(Minecraft mc){
        require("true".equals(System.getenv("GITHUB_ACTIONS"))&&"StellarBadBag".equals(mc.player.getGameProfile().getName()),"Wrong hosted fixture client");
        identity=VisualEvidence.productionArtifact().deepCopy();require(identity.get("matchedWorkflowJar").getAsBoolean(),"Missing exact runtime JAR hash");
        mc.options.pauseOnLostFocus=false;mc.options.hideGui=false;mc.options.tutorialStep=net.minecraft.client.tutorial.TutorialSteps.NONE;mc.options.fov().set(70);scale(2);
        require(mc.getWindow().getWidth()==1280&&mc.getWindow().getHeight()==960&&StellarClient.animationMode()==2,"Wrong framebuffer or fresh animation default");
        dependency=WornIneligibleEvidence.dependencies();
        configureNativeBagKey(mc);
        Consumer<String> renderer=StellarNetwork.hudHandler;StellarNetwork.hudHandler=j->{try{hud=JsonParser.parseString(j).getAsJsonObject();}finally{renderer.accept(j);}};
    }
    private static void response(String json){try{lastReply=JsonParser.parseString(json).getAsJsonObject();require(lastReply.get("ok").getAsBoolean(),"Server fixture failed: "+lastReply);state=lastReply.getAsJsonObject("state").deepCopy();require(state.getAsJsonArray("errors").isEmpty(),"Server errors present");}catch(Throwable x){fail(x.toString());}}
    private static void plan(){
        if(BOOT==1){waitStage("ready_prepare");action("prepare","ready_invalid");}else waitStage("ready_invalid");
        waitHand(true);action("arm","await_refusal");attack();waitStage("refused");openInventory();
        screenshot("00-ineligible-worn-bag-keeps-exact-hand.png",BOOT==1?"After actual attack, seven stars stay in hand; both distinct bags and contents are unchanged":"After new server JVM and another actual attack, seven stars and both ineligible bags remain unchanged",0);closeScreen();
        nativeOpenAttempt();action("verify_native_denial","verified_native_denial");
        screenshot("01-native-duplicate-identity-warning.png","Actual native backpack key reports its own duplicate-identity warning; no menu or storage transaction opens",-1);
        action("finish","complete");
    }
    private static void configureNativeBagKey(Minecraft mc){
        var matches=Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals("key.anyastorage.bag")).toList();require(matches.size()==1,"Exact native bag key unavailable");nativeBagKey=matches.getFirst();
        try{
            Object conflict=Class.forName("dev.anya.storage.Client").getMethod("bagConflict").invoke(null);
            if(conflict!=null||nativeBagKey.isUnbound()){
                boolean rebound=false;
                for(int code:new int[]{GLFW.GLFW_KEY_F8,GLFW.GLFW_KEY_F9,GLFW.GLFW_KEY_F10}){
                    var key=InputConstants.Type.KEYSYM.getOrCreate(code);
                    if(Arrays.stream(mc.options.keyMappings).noneMatch(k->k!=nativeBagKey&&!k.isUnbound()&&k.getKey().equals(key))){
                        String before=nativeBagKey.getKey().getName();nativeBagKey.setKey(key);KeyMapping.resetMapping();mc.options.save();
                        log("synthetic_fixture_key_preference","Native bag key "+before+" -> "+key.getName()+" to isolate identity refusal; only this disposable client changed");rebound=true;break;
                    }
                }require(rebound,"No unoccupied fixture key for native bag action");
            }
            require(Class.forName("dev.anya.storage.Client").getMethod("bagConflict").invoke(null)==null,"Native key conflict remains");
            log("native_key_verified",nativeBagKey.getName()+"="+nativeBagKey.getKey().getName());
        }catch(ReflectiveOperationException x){throw new IllegalStateException("Exact native key API unavailable",x);}
    }
    private static void chat(ClientChatReceivedEvent e){
        String text=e.getMessage().getString();if(text.contains(EXPECTED_WARNING)){nativeWarning=text;log("actual_native_identity_warning",text);}
    }
    private static void nativeOpenAttempt(){step("actual_native_bag_key_denial",15000,()->{
        require(Minecraft.getInstance().screen==null,"Native bag key requires normal gameplay");nativeWarning=null;log("actual_native_bag_key_input",nativeBagKey.getKey().getName()+" once; native key handler and packet");KeyMapping.click(nativeBagKey.getKey());
    },()->nativeWarning!=null,()->{require(Minecraft.getInstance().screen==null&&Minecraft.getInstance().player.containerMenu==Minecraft.getInstance().player.inventoryMenu,"Ineligible native bag opened a menu");require(nativeWarning.contains(EXPECTED_WARNING),"Wrong native denial cause");});}
    private static void waitStage(String stage){step("observe_"+stage,45000,()->{polling=true;lastPoll=0;},()->state!=null&&stage.equals(state.get("stage").getAsString()),()->{polling=false;require(state.get("boot").getAsInt()==BOOT,"Wrong boot");require(state.getAsJsonObject("metadata").getAsJsonObject("loadedProductionArtifact").get("loadedJarSha256").equals(identity.get("loadedJarSha256")),"Client/server candidate mismatch");require(state.getAsJsonObject("metadata").get("dependencies").equals(dependency),"Client/server Store It dependency mismatch");});}
    private static void action(String action,String expected){step("request_"+action,15000,()->{lastReply=null;WornIneligibleEvidence.request(action);},()->lastReply!=null&&action.equals(lastReply.get("action").getAsString()),()->require(expected.equals(state.get("stage").getAsString()),"Unexpected stage for "+action));}
    private static void waitHand(boolean present){step("observe_client_hand_"+present,10000,()->{},()->{var stack=Minecraft.getInstance().player.getMainHandItem();return present?net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("minecraft:diamond"):stack.isEmpty();},()->{});}
    private static void openInventory(){step("actual_e_inventory",10000,()->{require(Minecraft.getInstance().screen==null,"Inventory key requires normal gameplay");KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_E));},()->Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen,()->{});}
    private static void closeScreen(){step("actual_escape_closes_container",10000,()->key(GLFW.GLFW_KEY_ESCAPE),()->Minecraft.getInstance().screen==null,()->{});}
    private static void attack(){step("actual_left_click_current_crosshair_subject",10000,()->{},()->Minecraft.getInstance().screen==null&&Minecraft.getInstance().hitResult instanceof net.minecraft.world.phys.EntityHitResult hit&&hit.getEntity().getId()==state.get("subjectId").getAsInt(),()->{log("actual_mouse_attack_input","MOUSE_LEFT once; normal vanilla packet path");KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(GLFW.GLFW_MOUSE_BUTTON_LEFT));});}
    private static void scale(int scale){Minecraft mc=Minecraft.getInstance();mc.options.guiScale().set(scale);mc.resizeDisplay();require(Math.round(mc.getWindow().getGuiScale())==scale,"Requested GUI scale not applied");}
    private static Screen screen(){Screen s=Minecraft.getInstance().screen;require(s!=null,"No active screen");return s;}
    private static List<AbstractWidget> widgets(){List<AbstractWidget> result=new ArrayList<>();if(Minecraft.getInstance().screen!=null)for(var c:screen().children())if(c instanceof AbstractWidget w)result.add(w);return result;}
    private static void key(int k){Screen s=screen();s.afterKeyboardAction();if(!ClientHooks.onScreenKeyPressedPre(s,k,0,0)&&!s.keyPressed(k,0,0))ClientHooks.onScreenKeyPressedPost(s,k,0,0);if(!ClientHooks.onScreenKeyReleasedPre(s,k,0,0)&&!s.keyReleased(k,0,0))ClientHooks.onScreenKeyReleasedPost(s,k,0,0);}
    private static void step(String name,long ms,Runnable start,BooleanSupplier ready,Runnable finish){steps.add(new Step(name,ms,start,ready,finish));}
    private static void screenshot(String name,String scenario,int frame){step("capture_"+name,15000,()->{captured=false;capture=new Capture(name,scenario,frame,System.nanoTime()+500_000_000,false);},()->captured,()->{});}
    private static void render(RenderFrameEvent.Post ignored){
        if(finished||capture==null||System.nanoTime()<capture.earliest)return;Minecraft mc=Minecraft.getInstance();Capture pending=capture;
        // Container evidence does not depend on a HUD animation phase or cursor parking.
        // Vanilla InventoryScreen may recenter its pointer; record that actual state.
        if(!pending.diagnostic&&(pending.frame<0?mc.screen!=null:!(mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)))return;capture=null;
        try{
            Path out=pending.diagnostic?directory.resolve("diagnostics"):directory;Files.createDirectories(out);JsonObject j=new JsonObject();j.addProperty("file",(pending.diagnostic?"diagnostics/":"")+"screenshots/"+pending.file);j.addProperty("scenario",pending.scenario);j.addProperty("originalFramebuffer",true);j.addProperty("diagnosticOnly",pending.diagnostic);j.addProperty("boot",BOOT);j.addProperty("clientTick",ticks);j.addProperty("frame",StellarClient.frame());j.addProperty("animationMode",StellarClient.animationMode());
            j.addProperty("width",mc.getWindow().getWidth());j.addProperty("height",mc.getWindow().getHeight());j.addProperty("guiScaleActual",mc.getWindow().getGuiScale());j.addProperty("screen",mc.screen==null?"in-game":mc.screen.getClass().getName());j.add("mouseAtCapture",mouse(mc));j.add("visibleWidgets",widgetState(mc));j.add("latestProductionHud",hud.deepCopy());if(nativeWarning!=null)j.addProperty("actualNativeWarning",nativeWarning);if(state!=null)j.add("latestServerObservation",state.deepCopy());
            Screenshot.grab(out.toFile(),pending.file,mc.getMainRenderTarget(),message->mc.execute(()->{try{Path p=directory.resolve(j.get("file").getAsString());require(Files.isRegularFile(p)&&Files.size(p)>64,"Framebuffer not written");j.addProperty("sha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p))));captures.add(j);write(failing?"failed":"running");captured=true;}catch(Throwable x){fail(x.toString());}if(pending.diagnostic)stopFailed();}));
        }catch(Throwable x){if(pending.diagnostic)stopFailed();else fail(x.toString());}
    }
    private static JsonObject mouse(Minecraft mc){JsonObject j=new JsonObject();j.addProperty("x",mc.mouseHandler.xpos());j.addProperty("y",mc.mouseHandler.ypos());j.addProperty("parkedInMargin",mc.mouseHandler.xpos()>=mc.getWindow().getScreenWidth()-8&&mc.mouseHandler.ypos()>=mc.getWindow().getScreenHeight()-8);return j;}
    private static JsonArray widgetState(Minecraft mc){JsonArray a=new JsonArray();if(mc.screen!=null)for(AbstractWidget w:widgets()){JsonObject j=new JsonObject();j.addProperty("text",w.getMessage().getString());j.addProperty("x",w.getX());j.addProperty("y",w.getY());j.addProperty("width",w.getWidth());j.addProperty("height",w.getHeight());j.addProperty("active",w.active);j.addProperty("visible",w.visible);if(w instanceof EditBox b)j.addProperty("value",b.getValue());a.add(j);}return a;}
    private static void log(String kind,String value){JsonObject j=new JsonObject();j.addProperty("kind",kind);j.addProperty("value",value);j.addProperty("phase",phase);j.addProperty("clientTick",ticks);events.add(j);System.out.println("STELLAR_WORN_INELIGIBLE_CLIENT "+j);}
    private static JsonObject manifest(String status){JsonObject j=new JsonObject();j.addProperty("status",status);j.addProperty("scope","Original actual-client frames for exact test.4 ineligible native worn identity before and after a normal new-server-JVM reload. One real mouse attack and one real native bag-key action in each boot. Synthetic equipment, duplicate-identity and preference setup; no passing full-bag/transfer/1UP rerun. Native warning is received from the actual installed mod, not injected. No separate headless suite, crash injection, concurrent-player or full-pack claim.");j.addProperty("boot",BOOT);j.addProperty("commit",System.getenv("GITHUB_SHA"));j.addProperty("run",System.getenv("GITHUB_RUN_ID"));j.addProperty("attempt",System.getenv("GITHUB_RUN_ATTEMPT"));j.addProperty("javaRuntime",System.getProperty("java.runtime.version"));j.addProperty("phase",phase);j.addProperty("expectedScreenshots",2);j.add("captures",captures.deepCopy());j.add("events",events.deepCopy());if(nativeWarning!=null)j.addProperty("actualNativeWarning",nativeWarning);if(identity!=null)j.add("loadedProductionArtifact",identity.deepCopy());if(dependency!=null)j.add("dependencies",dependency.deepCopy());if(state!=null)j.add("serverState",state.deepCopy());if(failure!=null)j.addProperty("error",failure);return j;}
    private static void write(String status)throws Exception{Files.createDirectories(directory);Files.writeString(directory.resolve("client-"+BOOT+".json"),StellarConfig.GSON.toJson(manifest(status)));}
    private static void finish(){try{require(captures.size()==(2)&&"complete".equals(state.get("stage").getAsString()),"Incomplete real client observations");phase="complete";write("passed");Files.writeString(directory.resolve("client-"+BOOT+"-complete.json"),StellarConfig.GSON.toJson(manifest("passed")));finished=true;System.out.println("STELLAR_WORN_INELIGIBLE_CLIENT_COMPLETE boot="+BOOT+" screenshots="+captures.size());Minecraft.getInstance().stop();}catch(Throwable x){fail(x.toString());}}
    private static void fail(String message){if(finished||failing)return;failing=true;failure=message;failureDeadline=System.nanoTime()+10_000_000_000L;capture=new Capture("failure.png","Failure diagnostic only: "+message,0,System.nanoTime(),true);System.err.println("STELLAR_WORN_INELIGIBLE_CLIENT_FAILED "+message);try{write("failed");}catch(Exception ignored){}}
    private static void stopFailed(){if(finished)return;finished=true;phase="failed";try{write("failed");}catch(Exception ignored){}Minecraft.getInstance().stop();}
    private static void require(boolean value,String message){if(!value)throw new IllegalStateException(message);}
}
