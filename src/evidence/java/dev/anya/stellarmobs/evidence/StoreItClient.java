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

/** Original unedited client frames and normal mouse/keyboard input. The actual
 * native backpack UI and vanilla attack packet path are exercised. */
public final class StoreItClient {
    private static final int BOOT=Integer.getInteger("stellarmobs.evidence.storeit.boot",1);
    private static final Deque<Step> steps=new ArrayDeque<>();
    private static final JsonArray captures=new JsonArray(),events=new JsonArray();
    private static Path directory;
    private static JsonObject identity,dependency,state,lastReply,lastEditor,hud=new JsonObject();
    private static Step current;private static Capture capture;
    private static long start,warmup,lastPoll,editorSerial;
    private static int ticks;private static boolean configured,finished,polling,captured,failing;
    private static String phase="waiting_world",failure;private static long failureDeadline;
    private record Capture(String file,String scenario,int frame,long earliest,boolean diagnostic){}
    private static final class Step{
        final String name;final long limit;final Runnable start,finish;final BooleanSupplier ready;long began;
        Step(String n,long ms,Runnable s,BooleanSupplier r,Runnable f){name=n;limit=ms*1_000_000;start=s;ready=r;finish=f;}
    }
    private StoreItClient(){}
    public static void register(){StoreItEvidence.clientResponse=StoreItClient::response;NeoForge.EVENT_BUS.addListener(StoreItClient::tick);NeoForge.EVENT_BUS.addListener(StoreItClient::render);}
    private static void tick(ClientTickEvent.Post ignored){
        if(finished)return;Minecraft mc=Minecraft.getInstance();if(directory==null)directory=mc.gameDirectory.toPath().resolve("store-it-evidence");if(start==0)start=System.nanoTime();ticks++;
        try{
            if(failing){if(System.nanoTime()>failureDeadline)stopFailed();return;}
            require(System.nanoTime()-start<360_000_000_000L,"Bounded client window expired in "+phase);
            if(mc.player==null||mc.level==null)return;
            if(mc.screen!=null)GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),mc.getWindow().getScreenWidth()-3-(ticks&1),mc.getWindow().getScreenHeight()-3);
            else{mc.player.setYRot(0);mc.player.setXRot(0);mc.player.yRotO=0;mc.player.xRotO=0;}
            if(!configured){if(System.nanoTime()-lastPoll>1_000_000_000){lastPoll=System.nanoTime();StoreItEvidence.request("status");}if(warmup==0)warmup=System.nanoTime();if(System.nanoTime()-warmup<20_000_000_000L)return;configure(mc);plan();configured=true;}
            if(polling&&System.nanoTime()-lastPoll>500_000_000){lastPoll=System.nanoTime();StoreItEvidence.request("status");}
            if(current==null){if(steps.isEmpty()){finish();return;}current=steps.removeFirst();current.began=System.nanoTime();phase=current.name;log("step_started",phase);current.start.run();}
            require(System.nanoTime()-current.began<current.limit,"Step timed out: "+phase);
            if(current.ready.getAsBoolean()){current.finish.run();log("step_completed",phase);current=null;}
        }catch(Throwable x){fail(x.toString());}
    }
    private static void configure(Minecraft mc){
        require("true".equals(System.getenv("GITHUB_ACTIONS"))&&"StellarStoreIt".equals(mc.player.getGameProfile().getName()),"Wrong hosted fixture client");
        identity=VisualEvidence.productionArtifact().deepCopy();require(identity.get("matchedWorkflowJar").getAsBoolean(),"Missing exact runtime JAR hash");
        mc.options.pauseOnLostFocus=false;mc.options.hideGui=false;mc.options.tutorialStep=net.minecraft.client.tutorial.TutorialSteps.NONE;mc.options.fov().set(70);scale(2);
        require(mc.getWindow().getWidth()==1280&&mc.getWindow().getHeight()==960&&StellarClient.animationMode()==2,"Wrong framebuffer or fresh animation default");
        dependency=StoreItEvidence.dependencyIdentity();
        Consumer<String> renderer=StellarNetwork.hudHandler;StellarNetwork.hudHandler=j->{try{hud=JsonParser.parseString(j).getAsJsonObject();}finally{renderer.accept(j);}};
    }
    private static void response(String json){try{lastReply=JsonParser.parseString(json).getAsJsonObject();require(lastReply.get("ok").getAsBoolean(),"Server fixture failed: "+lastReply);state=lastReply.getAsJsonObject("state").deepCopy();require(state.getAsJsonArray("errors").isEmpty(),"Server errors present");}catch(Throwable x){fail(x.toString());}}
    private static void plan(){
        if(BOOT==1){
            waitStage("ready_prepare");action("prepare","ready_first");waitHand(true);openBag();
            screenshot("00-native-backpack-contents.png","Actual Store It backpack UI; native slots contain named, potion and durability/component controls",0);closeScreen();
            action("arm_first","await_first");attack();waitStage("moved_first");waitHand(false);openInventory();
            screenshot("01-exact-backpack-in-slot9.png","Actual vanilla attack moved the exact native bag and all contents to ordinary inventory slot 9",0);closeScreen();
            action("prepare_full","ready_full");waitHand(true);action("arm_full","await_full");attack();waitStage("held_full");openInventory();
            screenshot("02-full-inventory-keeps-exact-hand.png","Actual second attack with full ordinary inventory leaves exact bag in hand; no item drop",0);closeScreen();openBag();
            screenshot("03-native-contents-after-refusal.png","Native Store It UI still reads all contents after the full-inventory refusal",0);closeScreen();
        }else{
            waitStage("ready_after_restart");waitHand(true);openBag();
            screenshot("00-native-contents-after-restart.png","Actual native backpack UI after normal client logout, server save and a new server JVM",0);closeScreen();openInventory();
            screenshot("01-exact-full-inventory-after-restart.png","Saved player inventory and native bag identity/components loaded unchanged",0);closeScreen();
            action("free_retry_slot","ready_retry");action("arm_retry","await_retry");attack();waitStage("moved_retry");waitHand(false);openInventory();
            screenshot("02-safe-retry-after-restart.png","A later actual attack successfully relocates the same bag after fixture preparation frees one eligible slot",0);closeScreen();
        }
        action("finish","complete");
    }
    private static void waitStage(String stage){step("observe_"+stage,45000,()->{polling=true;lastPoll=0;},()->state!=null&&stage.equals(state.get("stage").getAsString()),()->{polling=false;require(state.get("boot").getAsInt()==BOOT,"Wrong boot");require(state.getAsJsonObject("metadata").getAsJsonObject("loadedProductionArtifact").get("loadedJarSha256").equals(identity.get("loadedJarSha256")),"Client/server candidate mismatch");require(state.getAsJsonObject("metadata").get("storeIt").equals(dependency),"Client/server Store It dependency mismatch");});}
    private static void action(String action,String expected){step("request_"+action,15000,()->{lastReply=null;StoreItEvidence.request(action);},()->lastReply!=null&&action.equals(lastReply.get("action").getAsString()),()->require(expected.equals(state.get("stage").getAsString()),"Unexpected stage for "+action));}
    private static void waitHand(boolean present){step("observe_client_hand_"+present,10000,()->{},()->{var stack=Minecraft.getInstance().player.getMainHandItem();return present?net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("anyastorage:backpack"):stack.isEmpty();},()->{});}
    private static void openBag(){step("actual_right_click_native_backpack",15000,()->{require(Minecraft.getInstance().screen==null,"Item use requires normal gameplay");KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(GLFW.GLFW_MOUSE_BUTTON_RIGHT));},()->Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> && Minecraft.getInstance().player.containerMenu!=Minecraft.getInstance().player.inventoryMenu,()->log("native_container_opened",Minecraft.getInstance().player.containerMenu.getClass().getName()));}
    private static void openInventory(){step("actual_e_inventory",10000,()->{require(Minecraft.getInstance().screen==null,"Inventory key requires normal gameplay");KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_E));},()->Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen,()->{});}
    private static void closeScreen(){step("actual_escape_closes_container",10000,()->key(GLFW.GLFW_KEY_ESCAPE),()->Minecraft.getInstance().screen==null,()->{});}
    private static void attack(){step("actual_left_click_current_crosshair_subject",10000,()->{},()->Minecraft.getInstance().screen==null&&Minecraft.getInstance().hitResult instanceof net.minecraft.world.phys.EntityHitResult hit&&hit.getEntity().getId()==state.get("subjectId").getAsInt(),()->{log("actual_mouse_attack_input","MOUSE_LEFT once; normal vanilla packet path");KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(GLFW.GLFW_MOUSE_BUTTON_LEFT));});}
    private static void scale(int scale){Minecraft mc=Minecraft.getInstance();mc.options.guiScale().set(scale);mc.resizeDisplay();require(Math.round(mc.getWindow().getGuiScale())==scale,"Requested GUI scale not applied");}
    private static Screen screen(){Screen s=Minecraft.getInstance().screen;require(s!=null,"No active screen");return s;}
    private static List<AbstractWidget> widgets(){List<AbstractWidget> result=new ArrayList<>();if(Minecraft.getInstance().screen!=null)for(var c:screen().children())if(c instanceof AbstractWidget w)result.add(w);return result;}
    private static void key(int k){Screen s=screen();s.afterKeyboardAction();if(!ClientHooks.onScreenKeyPressedPre(s,k,0,0)&&!s.keyPressed(k,0,0))ClientHooks.onScreenKeyPressedPost(s,k,0,0);if(!ClientHooks.onScreenKeyReleasedPre(s,k,0,0)&&!s.keyReleased(k,0,0))ClientHooks.onScreenKeyReleasedPost(s,k,0,0);}
    private static void character(char c){Screen s=screen();if(!ClientHooks.onScreenCharTypedPre(s,c,0)&&!s.charTyped(c,0))ClientHooks.onScreenCharTypedPost(s,c,0);}
    private static void immediate(String name,Runnable action){step(name,5000,action,()->true,()->{});}
    private static void step(String name,long ms,Runnable start,BooleanSupplier ready,Runnable finish){steps.add(new Step(name,ms,start,ready,finish));}
    private static void screenshot(String name,String scenario,int frame){step("capture_"+name,15000,()->{captured=false;capture=new Capture(name,scenario,frame,System.nanoTime()+500_000_000,false);},()->captured,()->{});}
    private static void render(RenderFrameEvent.Post ignored){
        if(finished||capture==null||System.nanoTime()<capture.earliest)return;Minecraft mc=Minecraft.getInstance();Capture pending=capture;
        if(!pending.diagnostic&&(StellarClient.frame()!=pending.frame||mc.screen!=null&&!mouse(mc).get("parkedInMargin").getAsBoolean()))return;capture=null;
        try{
            Path out=pending.diagnostic?directory.resolve("diagnostics"):directory;Files.createDirectories(out);JsonObject j=new JsonObject();j.addProperty("file",(pending.diagnostic?"diagnostics/":"")+"screenshots/"+pending.file);j.addProperty("scenario",pending.scenario);j.addProperty("originalFramebuffer",true);j.addProperty("diagnosticOnly",pending.diagnostic);j.addProperty("boot",BOOT);j.addProperty("clientTick",ticks);j.addProperty("frame",StellarClient.frame());j.addProperty("animationMode",StellarClient.animationMode());
            j.addProperty("width",mc.getWindow().getWidth());j.addProperty("height",mc.getWindow().getHeight());j.addProperty("guiScaleActual",mc.getWindow().getGuiScale());j.addProperty("screen",mc.screen==null?"in-game":mc.screen.getClass().getName());j.add("mouseAtCapture",mouse(mc));j.add("visibleWidgets",widgetState(mc));j.add("latestProductionHud",hud.deepCopy());if(state!=null)j.add("latestServerObservation",state.deepCopy());if(lastEditor!=null)j.add("latestProductionEditorReply",lastEditor.deepCopy());
            Screenshot.grab(out.toFile(),pending.file,mc.getMainRenderTarget(),message->mc.execute(()->{try{Path p=directory.resolve(j.get("file").getAsString());require(Files.isRegularFile(p)&&Files.size(p)>64,"Framebuffer not written");j.addProperty("sha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p))));captures.add(j);write(failing?"failed":"running");captured=true;}catch(Throwable x){fail(x.toString());}if(pending.diagnostic)stopFailed();}));
        }catch(Throwable x){if(pending.diagnostic)stopFailed();else fail(x.toString());}
    }
    private static JsonObject mouse(Minecraft mc){JsonObject j=new JsonObject();j.addProperty("x",mc.mouseHandler.xpos());j.addProperty("y",mc.mouseHandler.ypos());j.addProperty("parkedInMargin",mc.mouseHandler.xpos()>=mc.getWindow().getScreenWidth()-8&&mc.mouseHandler.ypos()>=mc.getWindow().getScreenHeight()-8);return j;}
    private static JsonArray widgetState(Minecraft mc){JsonArray a=new JsonArray();if(mc.screen!=null)for(AbstractWidget w:widgets()){JsonObject j=new JsonObject();j.addProperty("text",w.getMessage().getString());j.addProperty("x",w.getX());j.addProperty("y",w.getY());j.addProperty("width",w.getWidth());j.addProperty("height",w.getHeight());j.addProperty("active",w.active);j.addProperty("visible",w.visible);if(w instanceof EditBox b)j.addProperty("value",b.getValue());a.add(j);}return a;}
    private static void log(String kind,String value){JsonObject j=new JsonObject();j.addProperty("kind",kind);j.addProperty("value",value);j.addProperty("phase",phase);j.addProperty("clientTick",ticks);events.add(j);System.out.println("STELLAR_STORE_IT_CLIENT "+j);}
    private static JsonObject manifest(String status){JsonObject j=new JsonObject();j.addProperty("status",status);j.addProperty("scope","Original native Store It and vanilla inventory framebuffers. Automated normal mouse/keyboard input sends real vanilla item-use and attack packets. Fixture-controlled item and subject preparation; no worn-backpack insertion, protected-drop, Better Combat, Rust or full-pack claim.");j.addProperty("boot",BOOT);j.addProperty("commit",System.getenv("GITHUB_SHA"));j.addProperty("run",System.getenv("GITHUB_RUN_ID"));j.addProperty("attempt",System.getenv("GITHUB_RUN_ATTEMPT"));j.addProperty("javaRuntime",System.getProperty("java.runtime.version"));j.addProperty("phase",phase);j.addProperty("expectedScreenshots",BOOT==1?4:3);j.add("captures",captures.deepCopy());j.add("events",events.deepCopy());if(identity!=null)j.add("loadedProductionArtifact",identity.deepCopy());if(dependency!=null)j.add("storeIt",dependency.deepCopy());if(state!=null)j.add("serverState",state.deepCopy());if(failure!=null)j.addProperty("error",failure);return j;}
    private static void write(String status)throws Exception{Files.createDirectories(directory);Files.writeString(directory.resolve("client-"+BOOT+".json"),StellarConfig.GSON.toJson(manifest(status)));}
    private static void finish(){try{require(captures.size()==(BOOT==1?4:3)&&"complete".equals(state.get("stage").getAsString()),"Incomplete real client observations");phase="complete";write("passed");Files.writeString(directory.resolve("client-"+BOOT+"-complete.json"),StellarConfig.GSON.toJson(manifest("passed")));finished=true;System.out.println("STELLAR_STORE_IT_CLIENT_COMPLETE boot="+BOOT+" screenshots="+captures.size());Minecraft.getInstance().stop();}catch(Throwable x){fail(x.toString());}}
    private static void fail(String message){if(finished||failing)return;failing=true;failure=message;failureDeadline=System.nanoTime()+10_000_000_000L;capture=new Capture("failure.png","Failure diagnostic only: "+message,0,System.nanoTime(),true);System.err.println("STELLAR_STORE_IT_CLIENT_FAILED "+message);try{write("failed");}catch(Exception ignored){}}
    private static void stopFailed(){if(finished)return;finished=true;phase="failed";try{write("failed");}catch(Exception ignored){}Minecraft.getInstance().stop();}
    private static void require(boolean value,String message){if(!value)throw new IllegalStateException(message);}
}
