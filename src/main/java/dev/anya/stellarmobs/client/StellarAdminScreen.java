package dev.anya.stellarmobs.client;

import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.core.Trait;
import dev.anya.stellarmobs.network.StellarNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import java.util.*;
import java.util.function.Consumer;

/** A bounded, paged editor: navigation and actions always have their own fixed rows. */
public final class StellarAdminScreen extends Screen {
    public enum Tab {WORLD("World"),MOBS("Mobs"),TRAITS("Traits"),POTIONS("Potions"),VISUALS("Visuals");final String title;Tab(String title){this.title=title;}}
    private record Setting(String label,String help,String value,Consumer<String> apply,List<String> options) {}
    private record Label(String text,String help,int x,int y,int maxWidth) {}
    private StellarConfig config;
    private Tab tab=Tab.WORLD;
    private String message;
    private boolean messageGood=true,waiting=false,dirty=false,needsRebuild=false;
    private int waitTicks=0,fieldPage=0,fieldPages=1;
    private int px,py,pw,ph,cy,bottom,footerY;
    private String selectedEntity="minecraft:zombie",selectedPotion="minecraft:poison";
    private Trait selectedTrait=Trait.ALCHEMIST;
    private final EnumMap<Tab,String> queries=new EnumMap<>(Tab.class);
    private final List<Label> labels=new ArrayList<>();
    private final Set<String> inputErrors=new HashSet<>();
    private EditBox search;
    private Button applyButton;
    private LivingEntity portrait;
    private String portraitId="";
    private boolean portraitFailed=false;
    private final List<String> entityIds=new ArrayList<>(),potionIds=new ArrayList<>();
    private List<String> browserIds=List.of();
    private List<Trait> browserTraits=List.of();

    public StellarAdminScreen(StellarConfig authorizedConfig,String message) {
        super(Component.literal("Stellar Mobs — server rules"));this.config=authorizedConfig.copy();this.message=message;
        for(Tab t:Tab.values())queries.put(t,"");
        BuiltInRegistries.ENTITY_TYPE.keySet().stream().map(Object::toString).filter(id->!id.equals("minecraft:player")).sorted().forEach(entityIds::add);
        // Use the server's supported-registry validation, without hiding valid entries an admin denied.
        dev.anya.stellarmobs.core.PotionPool.discover(new StellarConfig.PotionRule()).stream().map(e->e.id().toString()).forEach(potionIds::add);
    }
    public void serverMessage(String text,boolean good){message=text;messageGood=good;waiting=false;waitTicks=0;if(applyButton!=null)applyButton.active=true;}
    public void serverAccepted(StellarConfig accepted,String text){config=accepted.copy();dirty=false;serverMessage(text,true);rebuild();}
    /** Pure presentation hooks useful to a hosted client harness; they never authorize or save rules. */
    public void showTab(String name){try{tab=Tab.valueOf(name.toUpperCase(Locale.ROOT));fieldPage=0;rebuild();}catch(IllegalArgumentException ignored){}}
    public void selectEntity(String id){if(entityIds.contains(id)){selectedEntity=id;portraitId="";rebuild();}}
    public void selectTrait(String id){Trait.byId(id).ifPresent(t->{selectedTrait=t;rebuild();});}
    public void setFieldPage(int page){fieldPage=Math.clamp(page,0,Math.max(0,fieldPages-1));rebuild();}

    @Override protected void init() {
        clearWidgets();labels.clear();inputErrors.clear();
        pw=Math.min(width-40,560);ph=Math.min(height-48,340);px=(width-pw)/2;py=(height-ph)/2;
        cy=py+52;footerY=py+ph-24;bottom=footerY-15;
        int tabW=(pw-20)/Tab.values().length;
        for(int i=0;i<Tab.values().length;i++) {
            Tab choice=Tab.values()[i];
            button(px+10+i*tabW,py+28,tabW-3,18,choice.title,choice==tab,b->{tab=choice;fieldPage=0;rebuild();},"Open "+choice.title.toLowerCase(Locale.ROOT)+" settings");
        }
        int formX=px+14,formY=cy+12,formW=pw-28;
        if(tab==Tab.WORLD||tab==Tab.VISUALS)formY=cy+captionHeight()+3;
        if(tab==Tab.MOBS||tab==Tab.TRAITS||tab==Tab.POTIONS) {
            browser();formY=cy+41;
            int previewW=pw>=450?100:60;
            formX=px+previewW+24;formW=pw-previewW-38;
        }
        List<Setting> settings=settingsForTab();
        int columns=formW>=200?2:1;
        int rows=Math.max(1,(bottom-formY)/33);
        int perPage=Math.max(1,columns*rows);
        fieldPages=Math.max(1,(settings.size()+perPage-1)/perPage);fieldPage=Math.clamp(fieldPage,0,fieldPages-1);
        int gap=10,colW=(formW-gap*(columns-1))/columns;
        int start=fieldPage*perPage,end=Math.min(settings.size(),start+perPage);
        for(int i=start;i<end;i++) {
            int n=i-start,x=formX+(n%columns)*(colW+gap),y=formY+(n/columns)*33;
            setting(settings.get(i),x,y,colW);
        }
        button(px+10,footerY,19,18,"<",false,b->{fieldPage=Math.max(0,fieldPage-1);rebuild();},"Previous settings page").active=fieldPage>0;
        button(px+77,footerY,19,18,">",false,b->{fieldPage=Math.min(fieldPages-1,fieldPage+1);rebuild();},"Next settings page").active=fieldPage+1<fieldPages;
        int reloadW=pw<400?22:54;
        button(px+106,footerY,reloadW,18,pw<400?"R":"Reload",false,b->{waiting=true;waitTicks=0;message="Requesting current server rules…";StellarNetwork.requestEditor();},"Reload the server snapshot; discards unsubmitted edits");
        applyButton=button(px+pw-129,footerY,65,18,"Apply",true,b->apply(),"Validate and submit these rules; requires server permission");
        button(px+pw-58,footerY,48,18,"Close",false,b->onClose(),"Close without submitting any remaining edits");
        applyButton.active=!waiting;
    }

    private void browser() {
        String query=queries.getOrDefault(tab,"");
        int searchW=Math.max(90,pw-142);
        search=new EditBox(font,px+14,cy+14,searchW,18,Component.literal("Search "+tab.title));
        search.setHint(Component.literal(tab==Tab.POTIONS?"Search registry potions…":tab==Tab.MOBS?"Search entity registry…":"Search traits…"));
        search.setMaxLength(128);search.setValue(query);search.setResponder(value->{queries.put(tab,value);fieldPage=0;filter();needsRebuild=true;});addRenderableWidget(search);
        filter();
        button(px+pw-118,cy+14,22,18,"<",false,b->cycle(-1),"Previous matching "+(tab==Tab.TRAITS?"trait":"registry entry"));
        button(px+pw-38,cy+14,22,18,">",false,b->cycle(1),"Next matching entry. Mouse wheel also browses.");
    }
    private void filter() {
        String q=queries.getOrDefault(tab,"").toLowerCase(Locale.ROOT).trim();
        if(tab==Tab.TRAITS) {
            browserTraits=Arrays.stream(Trait.values()).filter(t->t.id().contains(q)||t.title().toLowerCase(Locale.ROOT).contains(q)).toList();
            if(!browserTraits.isEmpty()&&!browserTraits.contains(selectedTrait))selectedTrait=browserTraits.getFirst();
        } else if(tab==Tab.MOBS) {
            browserIds=entityIds.stream().filter(id->id.contains(q)||BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id)).getDescription().getString().toLowerCase(Locale.ROOT).contains(q)).toList();
            if(!browserIds.isEmpty()&&!browserIds.contains(selectedEntity)){selectedEntity=browserIds.getFirst();portraitId="";}
        } else if(tab==Tab.POTIONS) {
            browserIds=potionIds.stream().filter(id->id.contains(q)).toList();
            if(!browserIds.isEmpty()&&!browserIds.contains(selectedPotion))selectedPotion=browserIds.getFirst();
        }
    }
    private void cycle(int delta) {
        if(tab==Tab.TRAITS&&!browserTraits.isEmpty())selectedTrait=browserTraits.get(Math.floorMod(browserTraits.indexOf(selectedTrait)+delta,browserTraits.size()));
        else if(tab==Tab.MOBS&&!browserIds.isEmpty()){selectedEntity=browserIds.get(Math.floorMod(browserIds.indexOf(selectedEntity)+delta,browserIds.size()));portraitId="";}
        else if(tab==Tab.POTIONS&&!browserIds.isEmpty())selectedPotion=browserIds.get(Math.floorMod(browserIds.indexOf(selectedPotion)+delta,browserIds.size()));
        fieldPage=0;rebuild();
    }
    private List<Setting> settingsForTab() {
        List<Setting> s=new ArrayList<>();
        switch(tab) {
            case WORLD -> {
                choice(s,"New spawn rules","Affects eligible newly spawned mobs only. Existing saves are never automatically converted.",on(config.enabled),List.of("Off","On"),v->config.enabled=isOn(v));
                number(s,"Spawn chance","Probability 0–1 of an eligible new spawn becoming a miniboss.",config.spawnChance,v->config.spawnChance=v);
                number(s,"Ultra chance","Nested tier chance, conditional on becoming a miniboss.",config.ultraChance,v->config.ultraChance=v);
                number(s,"Infernal chance","Nested tier chance, conditional on the ultra roll.",config.infernalChance,v->config.infernalChance=v);
                integer(s,"Minimum traits","Base minimum trait count (1–12).",config.minTraits,v->config.minTraits=v);
                integer(s,"Maximum traits","Base maximum trait count (1–12).",config.maxTraits,v->config.maxTraits=v);
                choice(s,"Hostile mobs only","Keep ordinary passive mobs outside random assignment.",on(config.hostileOnly),List.of("Off","On"),v->config.hostileOnly=isOn(v));
                choice(s,"Player-built golems","Explicit opt-in for newly created player-built iron golems.",on(config.includePlayerCreatedGolems),List.of("Off","On"),v->config.includePlayerCreatedGolems=isOn(v));
                integer(s,"Active mob cap","Maximum tracked active Stellar mobs in each level.",config.maxActivePerLevel,v->config.maxActivePerLevel=v);
                integer(s,"Effects per tick","Shared per-level budget for expensive trait mechanics.",config.maxEffectsPerTick,v->config.maxEffectsPerTick=v);
                number(s,"Damage cap","Maximum damage added by an individual effect.",config.maxEffectDamage,v->config.maxEffectDamage=v);
                number(s,"Health cap","Upper bound on assigned miniboss maximum health.",config.maxHealth,v->config.maxHealth=v);
                number(s,"Trait health factor","Source preset health factor used with the assigned trait count. Separate from entity base health and multiplier.",config.healthFactor,v->config.healthFactor=v);
                choice(s,"Legacy safeguard","Blocks random assignment when the old Infernal mods are installed.",on(config.blockWhenLegacyInstalled),List.of("Off","On"),v->config.blockWhenLegacyInstalled=isOn(v));
                choice(s,"HUD theme","Original miniboss bar style.",config.theme,List.of("pink","candy","floral","elemental"),v->config.theme=v);
            }
            case MOBS -> {
                if(browserIds.isEmpty())break;
                StellarConfig.EntityRule r=config.entities.computeIfAbsent(selectedEntity,id->new StellarConfig.EntityRule());
                number(s,"Base health","Absolute base health before trait scaling; -1 preserves the entity's base health.",r.baseHealth,v->r.baseHealth=v);
                number(s,"Health ×","Multiplier for newly assigned mobs; current mobs keep their saved state.",r.healthMultiplier,v->r.healthMultiplier=v);
                number(s,"Damage ×","Attack damage multiplier for newly assigned mobs.",r.damageMultiplier,v->r.damageMultiplier=v);
                number(s,"Speed ×","Movement-speed multiplier, bounded to 0.1–3.",r.speedMultiplier,v->r.speedMultiplier=v);
                number(s,"Armor +","Armor added to newly assigned mobs, bounded to 0–30.",r.armorBonus,v->r.armorBonus=v);
                number(s,"Spawn chance","Use -1 to inherit the global chance; otherwise 0–1.",r.spawnChance,v->r.spawnChance=v);
                choice(s,"Entity enabled","Allow this entity type to receive new random traits.",on(r.enabled),List.of("Off","On"),v->r.enabled=isOn(v));
                choice(s,"Trait filters","Open the modifier browser with this entity selected.","Open",List.of("Open"),v->{tab=Tab.TRAITS;fieldPage=0;});
            }
            case TRAITS -> {
                if(browserTraits.isEmpty())break;
                StellarConfig.TraitRule r=config.traits.computeIfAbsent(selectedTrait.id(),id->config.trait(selectedTrait));
                StellarConfig.EntityRule er=config.entities.computeIfAbsent(selectedEntity,id->new StellarConfig.EntityRule());
                choice(s,"Global state",selectedTrait.implemented()?"Enable this implemented modifier for new assignments.":selectedTrait.description(),on(r.enabled),List.of("Off","On"),v->r.enabled=selectedTrait.implemented()&&isOn(v));
                String mode=er.deny.contains(selectedTrait.id())?"Denied":er.allow.contains(selectedTrait.id())?"Allowed":"Inherit";
                choice(s,"For selected mob","Entity: "+selectedEntity+". Allowed entries form a whitelist; unlisted traits are excluded once that whitelist is nonempty. Deny wins.",mode,List.of("Inherit","Allowed","Denied"),v->{er.allow.remove(selectedTrait.id());er.deny.remove(selectedTrait.id());if(v.equals("Allowed"))er.allow.add(selectedTrait.id());if(v.equals("Denied"))er.deny.add(selectedTrait.id());});
                number(s,"Proc chance","Probability 0–1 for an eligible trigger after cooldown.",r.chance,v->r.chance=v);
                integer(s,"Cooldown ticks","20 ticks = 1 second; each ability has its own bounded cooldown.",r.cooldownTicks,v->r.cooldownTicks=v);
                number(s,"Selection weight","Relative weight during random trait selection; zero excludes this trait.",r.weight,v->r.weight=v);
                if(selectedTrait!=Trait.ONE_UP) {
                    number(s,"Range blocks","Current-target range bound; never selects a bystander.",r.range,v->r.range=v);
                    number(s,"Strength","Bounded effect-strength setting; mechanical caps still apply.",r.strength,v->r.strength=v);
                }
            }
            case POTIONS -> {
                if(browserIds.isEmpty())break;
                StellarConfig.PotionRule r=config.potions;
                String mode=r.deny.contains(selectedPotion)?"Denied":r.allow.contains(selectedPotion)?"Allowed":"Inherit";
                choice(s,"Pool rule","Allowed entries form a whitelist. Denied entries are excluded. Only registry potions with registered effects can enter the runtime pool.",mode,List.of("Inherit","Allowed","Denied"),v->{r.allow.remove(selectedPotion);r.deny.remove(selectedPotion);if(v.equals("Allowed"))r.allow.add(selectedPotion);if(v.equals("Denied"))r.deny.add(selectedPotion);});
                number(s,"Potion weight","Relative random-selection weight for this loaded registry potion.",r.weights.getOrDefault(selectedPotion,1.0),v->r.weights.put(selectedPotion,v));
                number(s,"Splash radius","Maximum radius in blocks, bounded to four.",r.radius,v->r.radius=v);
                integer(s,"Target cap","Maximum eligible entities affected by one splash.",r.maxTargets,v->r.maxTargets=v);
                integer(s,"Duration cap","Maximum effect duration in ticks; 20 ticks = 1 second.",r.maxDurationTicks,v->r.maxDurationTicks=v);
                integer(s,"Amplifier cap","Zero-based maximum amplifier for splashed effects.",r.maxAmplifier,v->r.maxAmplifier=v);
            }
            case VISUALS -> {
                ClientSettings p=StellarClient.settings();
                choice(s,"Animation","Client preference. Off freezes icons at frame one; Reduced slows the four-frame loop.",List.of("Off","Reduced","Full").get(p.animation),List.of("Off","Reduced","Full"),v->{p.animation=List.of("Off","Reduced","Full").indexOf(v);saveLocal();});
                choice(s,"Ornaments","Client preference for cosmetic bar particles and ornaments.",List.of("Off","Reduced","Full").get(p.particles),List.of("Off","Reduced","Full"),v->{p.particles=List.of("Off","Reduced","Full").indexOf(v);saveLocal();});
                choice(s,"Focused HUD","Show one miniboss bar selected by the server.",on(p.hud),List.of("Off","On"),v->{p.hud=isOn(v);saveLocal();});
                choice(s,"Hold Shift details","Optional readable trait names under the HUD while Shift is held. Icons remain text-free by default.",on(p.details),List.of("Off","On"),v->{p.details=isOn(v);saveLocal();});
            }
        }
        return s;
    }
    private void saveLocal(){boolean ok=StellarClient.settings().save();message=ok?"Presentation preferences saved on this client":"Could not save presentation preferences";messageGood=ok;}
    private static String on(boolean v){return v?"On":"Off";}
    private static boolean isOn(String v){return "On".equals(v);}
    private void number(List<Setting> s,String label,String help,double value,Consumer<Double> setter){s.add(new Setting(label,help,Double.toString(value),text->{double v=Double.parseDouble(text);if(!Double.isFinite(v))throw new IllegalArgumentException();setter.accept(v);},List.of()));}
    private void integer(List<Setting> s,String label,String help,int value,Consumer<Integer> setter){s.add(new Setting(label,help,Integer.toString(value),text->setter.accept(Integer.parseInt(text)),List.of()));}
    private void choice(List<Setting> s,String label,String help,String value,List<String> choices,Consumer<String> setter){s.add(new Setting(label,help,value,setter,choices));}
    private void setting(Setting setting,int x,int y,int w) {
        labels.add(new Label(setting.label,setting.help,x,y,w));
        if(setting.options.isEmpty()) {
            EditBox field=new EditBox(font,x,y+11,w,18,Component.literal(setting.label));field.setMaxLength(32);field.setValue(setting.value);
            field.setTooltip(Tooltip.create(Component.literal(setting.help)));
            field.setResponder(text->{try{setting.apply.accept(text);inputErrors.remove(setting.label);field.setTextColor(0xFFFFFF);dirty=true;}catch(RuntimeException ex){inputErrors.add(setting.label);field.setTextColor(0xFFB0C0);}updateApply();});
            addRenderableWidget(field);
        } else button(x,y+11,w,18,setting.value,false,b->{int n=setting.options.indexOf(setting.value);setting.apply.accept(setting.options.get(Math.floorMod(n+1,setting.options.size())));if(tab!=Tab.VISUALS)dirty=true;rebuild();},setting.help);
    }
    private Button button(int x,int y,int w,int h,String title,boolean accent,Button.OnPress action,String tooltip) {
        Button b=new PetalButton(x,y,w,h,Component.literal(title),action,accent);b.setTooltip(Tooltip.create(Component.literal(tooltip)));return addRenderableWidget(b);
    }
    private void apply(){
        if(waiting)return;
        if(!inputErrors.isEmpty()){serverMessage("Correct invalid fields before applying",false);return;}
        List<String> errors=config.validate();
        if(!errors.isEmpty()){serverMessage(errors.getFirst(),false);return;}
        waiting=true;waitTicks=0;message="Waiting for server validation…";messageGood=true;updateApply();StellarNetwork.saveConfig(config.copy());
    }
    private void updateApply(){if(applyButton!=null)applyButton.active=!waiting&&inputErrors.isEmpty();}
    private void rebuild(){if(minecraft!=null)init();}
    @Override public void tick(){
        if(needsRebuild){needsRebuild=false;boolean focused=search!=null&&search.isFocused();int cursor=search==null?0:search.getCursorPosition();rebuild();if(focused&&search!=null){setFocused(search);search.setCursorPosition(Math.min(cursor,search.getValue().length()));}}
        if(waiting&&++waitTicks>200)serverMessage("Server response timed out. Reload before retrying.",false);
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public boolean mouseScrolled(double mouseX,double mouseY,double horizontal,double vertical){
        if(mouseX>=px&&mouseX<px+pw&&mouseY>=cy&&mouseY<bottom&&Math.abs(vertical)>0) {
            if(tab==Tab.TRAITS||tab==Tab.MOBS||tab==Tab.POTIONS)cycle(vertical>0?-1:1);
            else {fieldPage=Math.clamp(fieldPage+(vertical>0?-1:1),0,fieldPages-1);rebuild();}
            return true;
        }
        return super.mouseScrolled(mouseX,mouseY,horizontal,vertical);
    }
    @Override public void renderBackground(GuiGraphics g,int mouseX,int mouseY,float partialTick) {
        // Keep the live world clear outside the compact panel. Screen.render()
        // also calls this hook; neither pass should blur or dim the whole world.
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partialTick) {
        g.fillGradient(px,py,px+pw,py+ph,0xFF272137,0xFF171F31);
        g.fill(px,py,px+pw,py+2,0xFFF4B5D5);g.fill(px,py+ph-1,px+pw,py+ph,0xFF8CBECB);
        g.fill(px,py,px+1,py+ph,0xFF69536F);g.fill(px+pw-1,py,px+pw,py+ph,0xFF69536F);
        star(g,px+13,py+12,0xFFF5C9E0);
        g.drawString(font,"STELLAR MOBS",px+26,py+9,0xFFFFEEF8,false);
        String rev="Server · r"+config.revision+(dirty?" *":"");g.drawString(font,rev,px+pw-font.width(rev)-12,py+10,0xFFB9BDD3,false);
        g.fill(px+9,cy-3,px+pw-9,bottom+2,0xA912192A);
        renderSection(g,mouseX,mouseY);
        for(Label l:labels)g.drawString(font,font.plainSubstrByWidth(l.text,l.maxWidth),l.x,l.y,0xFFDFD6E8,false);
        g.drawCenteredString(font,(fieldPage+1)+" / "+fieldPages,px+53,footerY+5,0xFFCEC7DE);
        String status=inputErrors.isEmpty()?message:"Invalid number: "+inputErrors.iterator().next();
        if(status==null)status="";
        g.drawString(font,font.plainSubstrByWidth(status,pw-24),px+12,footerY-10,messageGood&&inputErrors.isEmpty()?0xFFAFC8C5:0xFFFFB1C4,false);
        super.render(g,mouseX,mouseY,partialTick);
        for(Label l:labels)if(mouseX>=l.x&&mouseX<l.x+l.maxWidth&&mouseY>=l.y&&mouseY<l.y+10)help(g,l.help,mouseX,mouseY);
        if(mouseY>=footerY-11&&mouseY<footerY-1&&mouseX>px&&mouseX<px+pw&&!status.isEmpty())help(g,status,mouseX,mouseY);
    }
    private void help(GuiGraphics g,String text,int mouseX,int mouseY) {
        g.renderTooltip(font,font.split(Component.literal(text),Math.min(220,pw-32)),mouseX,mouseY);
    }
    private String sectionCaption() {
        return tab==Tab.WORLD?(config.enabled?"New spawns · editable server preset":"New spawns paused · review preset before enabling")
                :"Your display · saved independently of server rules";
    }
    private int captionHeight(){return font.split(Component.literal(sectionCaption()),pw-28).size()*font.lineHeight;}
    private void renderSection(GuiGraphics g,int mouseX,int mouseY) {
        if(tab==Tab.WORLD||tab==Tab.VISUALS) {
            g.drawWordWrap(font,Component.literal(sectionCaption()),px+14,cy,pw-28,tab==Tab.VISUALS||config.enabled?0xFFA7DFCC:0xFFF2C7DA);
            if(tab==Tab.WORLD&&mouseX>px+12&&mouseX<px+pw-12&&mouseY>=cy&&mouseY<cy+captionHeight())help(g,config.provenance,mouseX,mouseY);
        } else {
            String title=tab==Tab.MOBS?selectedEntity:tab==Tab.POTIONS?selectedPotion:selectedTrait.title()+(selectedTrait.implemented()?"":" · unavailable");
            int size=tab==Tab.TRAITS?browserTraits.size():browserIds.size();
            if(size==0)title="No matching entries";
            g.drawString(font,font.plainSubstrByWidth(title,pw-28),px+14,cy,0xFFFFD5E9,false);
            int index=tab==Tab.TRAITS?browserTraits.indexOf(selectedTrait):browserIds.indexOf(tab==Tab.MOBS?selectedEntity:selectedPotion);
            String page=(size==0?0:index+1)+" / "+size;
            g.drawCenteredString(font,page,px+pw-67,cy+19,0xFFBFBAD2);
            int previewW=pw>=450?100:60,previewY=cy+41,previewH=bottom-previewY;
            g.fill(px+14,previewY,px+14+previewW,Math.max(previewY,bottom),0xFF24243B);
            if(size==0)return;
            if(tab==Tab.MOBS)renderPortrait(g,px+14,previewY,previewW,previewH,mouseX,mouseY);
            else {
                String id=tab==Tab.POTIONS?"alchemist":selectedTrait.id();
                int scale=previewH>=55?2:1;
                TraitIcons.draw(g,id,px+14+(previewW-16*scale)/2,previewY+Math.max(3,(Math.min(previewH,80)-16*scale)/2),scale,StellarClient.frame(),tab==Tab.TRAITS&&!selectedTrait.implemented());
                if(previewH>100&&tab==Tab.TRAITS) {
                    g.drawWordWrap(font,Component.literal(selectedTrait.implemented()?"Original trait":"Unavailable"),px+19,previewY+80,previewW-10,selectedTrait.implemented()?0xFFA7DFCC:0xFFFFB1C4);
                    if(previewH>135)g.drawWordWrap(font,Component.literal("Mob: "+selectedEntity),px+19,previewY+107,previewW-10,0xFFB6B6CC);
                }
                if(mouseX>=px+14&&mouseX<px+14+previewW&&mouseY>=previewY&&mouseY<bottom) {
                    String info=tab==Tab.POTIONS?"Loaded potion: "+selectedPotion+". Effects are bounded and filtered by the server.":selectedTrait.title()+" — "+selectedTrait.description()+" Entity filter: "+selectedEntity;
                    help(g,info,mouseX,mouseY);
                }
            }
        }
    }
    private void renderPortrait(GuiGraphics g,int x,int y,int w,int h,int mouseX,int mouseY) {
        if(h<20)return;
        if(!selectedEntity.equals(portraitId)) {
            portraitId=selectedEntity;portrait=null;portraitFailed=false;
            try{if(minecraft!=null&&minecraft.level!=null){Entity e=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(selectedEntity)).create(minecraft.level);if(e instanceof LivingEntity living)portrait=living;}}
            catch(RuntimeException | LinkageError ex){portraitFailed=true;}
        }
        if(portrait!=null&&!portraitFailed) {
            try {
                int scale=Math.max(8,(int)(Math.min(w-12,h-10)/Math.max(1.4,portrait.getBbHeight())));
                InventoryScreen.renderEntityInInventoryFollowsMouse(g,x+2,y+2,x+w-2,y+h-2,scale,0.0f,mouseX,mouseY,portrait);
            } catch(RuntimeException | LinkageError ex){portraitFailed=true;}
        }
        if(portrait==null||portraitFailed)g.drawWordWrap(font,Component.literal("Portrait unavailable"),x+5,y+8,w-10,0xFFAAA8BD);
    }
    private static void star(GuiGraphics g,int x,int y,int c){g.fill(x-4,y,x+5,y+1,c);g.fill(x,y-4,x+1,y+5,c);g.fill(x-1,y-1,x+2,y+2,c);}

    private static final class PetalButton extends Button {
        private final boolean accent;
        private PetalButton(int x,int y,int w,int h,Component label,OnPress action,boolean accent){super(x,y,w,h,label,action,DEFAULT_NARRATION);this.accent=accent;}
        @Override public void renderWidget(GuiGraphics g,int mouseX,int mouseY,float partialTick) {
            int edge=!active?0xFF42445C:accent?0xFFF3B6D6:isHoveredOrFocused()?0xFFB0E0E1:0xFF6B607E;
            int background=!active?0xFF25283A:accent?0xFF754D6A:isHoveredOrFocused()?0xFF3E405D:0xFF303149;
            g.fill(getX()+1,getY(),getX()+width-1,getY()+height,edge);g.fill(getX(),getY()+1,getX()+width,getY()+height-1,edge);
            g.fill(getX()+1,getY()+1,getX()+width-1,getY()+height-1,background);
            var f=Minecraft.getInstance().font;String text=f.plainSubstrByWidth(getMessage().getString(),Math.max(1,width-6));
            g.drawCenteredString(f,text,getX()+width/2,getY()+(height-8)/2,active?0xFFFFEDF7:0xFF858697);
        }
    }
}
