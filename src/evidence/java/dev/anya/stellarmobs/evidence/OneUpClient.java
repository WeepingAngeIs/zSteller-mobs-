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

/** Genuine production screen/HUD framebuffers. K, tabs, search and visual options
 * use normal input dispatch. A single new-trait opt-in Apply is observed; the old
 * Apply/Reload regression is not rerun. No replacement HUD or staged image. */
public final class OneUpClient {
    private static final int BOOT=Integer.getInteger("stellarmobs.evidence.oneup.boot",1);
    private static final Deque<Step> steps=new ArrayDeque<>();
    private static final JsonArray captures=new JsonArray(),events=new JsonArray();
    private static Path directory;
    private static JsonObject identity,state,lastReply,lastEditor,hud=new JsonObject();
    private static Step current;private static Capture capture;
    private static long start,warmup,lastPoll,editorSerial;
    private static int ticks;private static boolean configured,finished,polling,captured,failing;
    private static String phase="waiting_world",failure;private static long failureDeadline;
    private record Capture(String file,String scenario,int frame,long earliest,boolean diagnostic){}
    private static final class Step{
        final String name;final long limit;final Runnable start,finish;final BooleanSupplier ready;long began;
        Step(String n,long ms,Runnable s,BooleanSupplier r,Runnable f){name=n;limit=ms*1_000_000;start=s;ready=r;finish=f;}
    }
    private OneUpClient(){}
    public static void register(){OneUpEvidence.clientResponse=OneUpClient::response;NeoForge.EVENT_BUS.addListener(OneUpClient::tick);NeoForge.EVENT_BUS.addListener(OneUpClient::render);}
    private static void tick(ClientTickEvent.Post ignored){
        if(finished)return;Minecraft mc=Minecraft.getInstance();if(directory==null)directory=mc.gameDirectory.toPath().resolve("one-up-evidence");if(start==0)start=System.nanoTime();ticks++;
        try{
            if(failing){if(System.nanoTime()>failureDeadline)stopFailed();return;}
            require(System.nanoTime()-start<360_000_000_000L,"Bounded client window expired in "+phase);
            if(mc.player==null||mc.level==null)return;
            if(mc.screen!=null)GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),mc.getWindow().getScreenWidth()-3-(ticks&1),mc.getWindow().getScreenHeight()-3);
            else{mc.player.setYRot(0);mc.player.setXRot(0);mc.player.yRotO=0;mc.player.xRotO=0;}
            if(!configured){if(System.nanoTime()-lastPoll>1_000_000_000){lastPoll=System.nanoTime();OneUpEvidence.request("status");}if(warmup==0)warmup=System.nanoTime();if(System.nanoTime()-warmup<20_000_000_000L)return;configure(mc);plan();configured=true;}
            if(polling&&System.nanoTime()-lastPoll>500_000_000){lastPoll=System.nanoTime();OneUpEvidence.request("status");}
            if(current==null){if(steps.isEmpty()){finish();return;}current=steps.removeFirst();current.began=System.nanoTime();phase=current.name;log("step_started",phase);current.start.run();}
            require(System.nanoTime()-current.began<current.limit,"Step timed out: "+phase);
            if(current.ready.getAsBoolean()){current.finish.run();log("step_completed",phase);current=null;}
        }catch(Throwable x){fail(x.toString());}
    }
    private static void configure(Minecraft mc){
        require("true".equals(System.getenv("GITHUB_ACTIONS"))&&"StellarOneUp".equals(mc.player.getGameProfile().getName()),"Wrong hosted fixture client");
        identity=VisualEvidence.productionArtifact().deepCopy();require(identity.get("matchedWorkflowJar").getAsBoolean(),"Missing exact runtime JAR hash");
        mc.options.pauseOnLostFocus=false;mc.options.hideGui=false;mc.options.tutorialStep=net.minecraft.client.tutorial.TutorialSteps.NONE;mc.options.fov().set(70);scale(2);
        require(mc.getWindow().getWidth()==1280&&mc.getWindow().getHeight()==960&&StellarClient.animationMode()==2,"Wrong framebuffer or fresh animation default");
        Consumer<String> editor=StellarNetwork.editorHandler;StellarNetwork.editorHandler=j->{try{lastEditor=JsonParser.parseString(j).getAsJsonObject();editorSerial++;}finally{editor.accept(j);}};
        Consumer<String> renderer=StellarNetwork.hudHandler;StellarNetwork.hudHandler=j->{try{hud=JsonParser.parseString(j).getAsJsonObject();}finally{renderer.accept(j);}};
    }
    private static void response(String json){try{lastReply=JsonParser.parseString(json).getAsJsonObject();require(lastReply.get("ok").getAsBoolean(),"Server fixture failed: "+lastReply);state=lastReply.getAsJsonObject("state").deepCopy();require(state.getAsJsonArray("errors").isEmpty(),"Server errors present");}catch(Throwable x){fail(x.toString());}}
    private static void plan(){
        if(BOOT==1){
            waitStage("ready_missing_rule");openEditor();searchOneUp();
            immediate("missing_rule_shows_off",()->{require(button("Off").active,"Omitted trait did not default Off in actual editor");require(widgets().stream().noneMatch(w->w.getMessage().getString().equals("Range blocks")||w.getMessage().getString().equals("Strength")),"Irrelevant self-recovery controls still appear");});
            screenshot("00-imported-missing-rule-off.png","Actual K editor shows omitted 1UP rule Off; no implicit enablement",0);
            immediate("explicit_one_up_opt_in",()->click(button("Off")));
            long[] before={0};step("apply_only_new_trait_opt_in",15000,()->{before[0]=editorSerial;click(button("Apply"));},()->editorSerial>before[0],()->require(lastEditor.has("config")&&!lastEditor.has("error")&&lastEditor.get("message").getAsString().startsWith("Saved.")&&lastEditor.getAsJsonObject("config").get("revision").getAsLong()==2&&lastEditor.getAsJsonObject("config").getAsJsonObject("traits").getAsJsonObject("one_up").get("enabled").getAsBoolean(),"Real op-2 Apply did not acknowledge explicit 1UP opt-in"));
            closeEditor();action("editor_opt_in_saved","ready_active");awaitHud();
            for(int f=0;f<4;f++)screenshot("0"+(f+1)+"-active-frame-"+f+".png","Original active 1UP heart/arrow, full four-frame animation at GUI scale 2",f);
            action("below_threshold","awaiting_recovery");waitStage("ready_spent");awaitHud();
            screenshot("05-used-charge-gray.png","Normal server tick healed once; spent 1UP icon is gray",0);
            action("fade_before_use","awaiting_fade_suppression");waitStage("ready_faded");awaitHud();
            immediate("gui_scale_3",()->scale(3));screenshot("06-hit-faded-gray-gui3.png","Actual accepted damage faded unused 1UP; subsequent normal ticks cannot heal",1);
            immediate("gui_scale_2",()->scale(2));openEditor();searchOneUp();
            screenshot("07-one-up-editor-gui2.png","Production K editor, Traits tab and normal search input; new capability available with readable labeling",0);
            immediate("gui_scale_4_editor",()->scale(4));
            screenshot("08-one-up-editor-gui4.png","Production 1UP editor at GUI scale 4; browser, icon and fixed controls remain visible",1);
            closeEditor();immediate("gui_scale_2_animation",()->scale(2));openEditor();
            immediate("animation_off_via_real_widget",()->{click(button("Visuals"));click(button("Full"));require(StellarClient.animationMode()==0,"Actual visual setting did not switch Full to Off");});closeEditor();
            screenshot("09-animation-off-gray.png","Actual local Off setting freezes the new icon at frame zero",0);
            openEditor();immediate("animation_reduced_via_real_widget",()->{click(button("Visuals"));Button off=widgets().stream().filter(w->w instanceof Button&&w.getMessage().getString().equals("Off")).sorted(Comparator.comparingInt(AbstractWidget::getY).thenComparingInt(AbstractWidget::getX)).map(w->(Button)w).findFirst().orElseThrow();click(off);require(StellarClient.animationMode()==1,"Actual visual setting did not switch Off to Reduced");});closeEditor();
            screenshot("10-animation-reduced-gray.png","Actual Reduced setting slows the new four-frame icon loop",1);
        }else{
            waitStage("ready_after_restart");awaitHud();
            screenshot("01-faded-after-real-restart.png","Original production HUD after a second server JVM loaded the unused faded charge",0);
            action("exercise_saved_charges","awaiting_saved_charge_exercise");waitStage("ready_reused");awaitHud();
            immediate("gui_scale_4_saved_charge",()->scale(4));screenshot("02-unused-charge-spent-after-restart.png","Previously unused saved charge healed once after restart; spent/faded controls stayed inactive",2);
        }
        action("finish","complete");
    }
    private static void searchOneUp(){
        immediate("traits_tab_click",()->click(button("Traits")));
        immediate("search_actual_trait_browser",()->{EditBox search=widgets().stream().filter(w->w instanceof EditBox&&w.getMessage().getString().equals("Search Traits")).map(w->(EditBox)w).findFirst().orElseThrow();click(search);for(char c:"1UP".toCharArray())character(c);require(search.getValue().equals("1UP"),"Search keystrokes did not reach real EditBox");});
    }
    private static void waitStage(String stage){step("observe_"+stage,45000,()->{polling=true;lastPoll=0;},()->state!=null&&stage.equals(state.get("stage").getAsString()),()->{polling=false;require(state.get("boot").getAsInt()==BOOT,"Wrong boot");require(state.getAsJsonObject("metadata").getAsJsonObject("loadedProductionArtifact").get("loadedJarSha256").equals(identity.get("loadedJarSha256")),"Client/server candidate mismatch");require(state.getAsJsonObject("config").get("blockWhenLegacyInstalled").getAsBoolean(),"Legacy guard changed");});}
    private static void action(String action,String expected){step("request_"+action,15000,()->{lastReply=null;OneUpEvidence.request(action);},()->lastReply!=null&&action.equals(lastReply.get("action").getAsString()),()->require(expected.equals(state.get("stage").getAsString()),"Unexpected stage for "+action));}
    private static void awaitHud(){step("production_hud_matches_subject",15000,()->{},()->state!=null&&state.has("selected")&&hud.has("entityId")&&hud.get("entityId").equals(state.getAsJsonObject("selected").get("entityId"))&&hud.get("traits").equals(state.getAsJsonObject("selected").get("traits"))&&hud.get("disabled").equals(state.getAsJsonObject("selected").get("disabled"))&&Float.floatToIntBits(hud.get("health").getAsFloat())==Float.floatToIntBits(state.getAsJsonObject("selected").get("health").getAsFloat()),()->{});}
    private static void openEditor(){long[] before={0};step("production_k_editor",15000,()->{require(Minecraft.getInstance().screen==null,"K requires normal gameplay");before[0]=editorSerial;KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_K));},()->editorSerial>before[0]&&Minecraft.getInstance().screen instanceof StellarAdminScreen,()->require(lastEditor.has("config")&&!lastEditor.has("error")&&lastEditor.get("config").equals(state.get("config")),"Read-only K snapshot differs from server rules"));}
    private static void closeEditor(){step("escape_closes_editor",5000,()->key(GLFW.GLFW_KEY_ESCAPE),()->Minecraft.getInstance().screen==null,()->{});}
    private static void scale(int scale){Minecraft mc=Minecraft.getInstance();mc.options.guiScale().set(scale);mc.resizeDisplay();require(Math.round(mc.getWindow().getGuiScale())==scale,"Requested GUI scale not applied");}
    private static StellarAdminScreen screen(){require(Minecraft.getInstance().screen instanceof StellarAdminScreen,"Production editor is not open");return (StellarAdminScreen)Minecraft.getInstance().screen;}
    private static List<AbstractWidget> widgets(){List<AbstractWidget> result=new ArrayList<>();for(var c:screen().children())if(c instanceof AbstractWidget w)result.add(w);return result;}
    private static Button button(String text){return widgets().stream().filter(w->w instanceof Button&&w.getMessage().getString().equals(text)).map(w->(Button)w).findFirst().orElseThrow(()->new IllegalStateException("Missing button "+text));}
    private static void click(AbstractWidget w){
        require(w.active&&w.visible,"Hidden/disabled input");Screen s=screen();double x=w.getX()+w.getWidth()/2.0,y=w.getY()+w.getHeight()/2.0;log("actual_widget_click",w.getMessage().getString());s.afterMouseAction();boolean handled=ClientHooks.onScreenMouseClickedPre(s,x,y,0);
        if(!handled){handled=s.mouseClicked(x,y,0);handled=ClientHooks.onScreenMouseClickedPost(s,x,y,0,handled);}require(handled,"Widget did not handle normal mouse input");
        if(Minecraft.getInstance().screen==s&&!ClientHooks.onScreenMouseReleasedPre(s,x,y,0)){boolean released=s.mouseReleased(x,y,0);ClientHooks.onScreenMouseReleasedPost(s,x,y,0,released);}
    }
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
    private static JsonArray widgetState(Minecraft mc){JsonArray a=new JsonArray();if(mc.screen instanceof StellarAdminScreen)for(AbstractWidget w:widgets()){JsonObject j=new JsonObject();j.addProperty("text",w.getMessage().getString());j.addProperty("x",w.getX());j.addProperty("y",w.getY());j.addProperty("width",w.getWidth());j.addProperty("height",w.getHeight());j.addProperty("active",w.active);j.addProperty("visible",w.visible);if(w instanceof EditBox b)j.addProperty("value",b.getValue());a.add(j);}return a;}
    private static void log(String kind,String value){JsonObject j=new JsonObject();j.addProperty("kind",kind);j.addProperty("value",value);j.addProperty("phase",phase);j.addProperty("clientTick",ticks);events.add(j);System.out.println("STELLAR_ONE_UP_CLIENT "+j);}
    private static JsonObject manifest(String status){JsonObject j=new JsonObject();j.addProperty("status",status);j.addProperty("scope","Original production HUD/editor framebuffers. Automated normal input dispatch; fixture-controlled assignment, health and accepted damage. No natural spawn, human-play, Store It, backpack, Better Combat or legacy coexistence claim.");j.addProperty("boot",BOOT);j.addProperty("commit",System.getenv("GITHUB_SHA"));j.addProperty("run",System.getenv("GITHUB_RUN_ID"));j.addProperty("attempt",System.getenv("GITHUB_RUN_ATTEMPT"));j.addProperty("javaRuntime",System.getProperty("java.runtime.version"));j.addProperty("phase",phase);j.addProperty("expectedScreenshots",BOOT==1?11:2);j.add("captures",captures.deepCopy());j.add("events",events.deepCopy());if(identity!=null)j.add("loadedProductionArtifact",identity.deepCopy());if(state!=null)j.add("serverState",state.deepCopy());if(failure!=null)j.addProperty("error",failure);return j;}
    private static void write(String status)throws Exception{Files.createDirectories(directory);Files.writeString(directory.resolve("client-"+BOOT+".json"),StellarConfig.GSON.toJson(manifest(status)));}
    private static void finish(){try{require(captures.size()==(BOOT==1?11:2)&&"complete".equals(state.get("stage").getAsString()),"Incomplete real client observations");phase="complete";write("passed");Files.writeString(directory.resolve("client-"+BOOT+"-complete.json"),StellarConfig.GSON.toJson(manifest("passed")));finished=true;System.out.println("STELLAR_ONE_UP_CLIENT_COMPLETE boot="+BOOT+" screenshots="+captures.size());Minecraft.getInstance().stop();}catch(Throwable x){fail(x.toString());}}
    private static void fail(String message){if(finished||failing)return;failing=true;failure=message;failureDeadline=System.nanoTime()+10_000_000_000L;capture=new Capture("failure.png","Failure diagnostic only: "+message,0,System.nanoTime(),true);System.err.println("STELLAR_ONE_UP_CLIENT_FAILED "+message);try{write("failed");}catch(Exception ignored){}}
    private static void stopFailed(){if(finished)return;finished=true;phase="failed";try{write("failed");}catch(Exception ignored){}Minecraft.getInstance().stop();}
    private static void require(boolean value,String message){if(!value)throw new IllegalStateException(message);}
}
