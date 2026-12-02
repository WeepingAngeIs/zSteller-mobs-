package dev.anya.stellarmobs.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.anya.stellarmobs.core.Trait;
import java.util.*;

/** Server-owned editable preset. Unverified pack rules never silently become an active preset. */
public final class StellarConfig {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public int schema = 1;
    public long revision = 0;
    public String preset = "unyielding-review-required";
    public String provenance = "Upstream baseline only; actual Unyielding config and mob saves not supplied.";
    public boolean enabled = false;
    public boolean hostileOnly = true;
    public boolean includePlayerCreatedGolems = false;
    public boolean blockWhenLegacyInstalled = true;
    public double spawnChance = 1.0 / 15.0;
    public double ultraChance = 1.0 / 7.0;
    public double infernalChance = 1.0 / 7.0;
    public int minTraits = 2, maxTraits = 4;
    public int maxActivePerLevel = 64;
    public int maxEffectsPerTick = 8;
    public double maxEffectDamage = 10;
    public double maxHealth = 2048;
    public double healthFactor = 1;
    public Set<String> deniedDimensions = new TreeSet<>();
    public Set<String> deniedPersistentTags = new TreeSet<>(Set.of("affixes"));
    public Map<String,Double> unresolvedClassHealth = new TreeMap<>();
    public Map<String,Boolean> unresolvedClassAllowed = new TreeMap<>();
    public Map<String,Boolean> unresolvedClassForced = new TreeMap<>();
    public String theme = "pink";
    public Map<String, EntityRule> entities = new TreeMap<>();
    public Map<String, TraitRule> traits = new LinkedHashMap<>();
    public PotionRule potions = new PotionRule();
    public LootRule loot = new LootRule();
    public StellarConfig() {
        for (Trait t : Trait.values()) {
            TraitRule rule = new TraitRule(); rule.enabled=t.implemented();
            if (t == Trait.BLAST_OFF) {rule.cooldownTicks=240;rule.strength=0.8;}
            if (t == Trait.YOINK) {rule.cooldownTicks=200;rule.strength=0.45;}
            if (t == Trait.ALCHEMIST) {rule.cooldownTicks=160;rule.chance=0.45;}
            if (t == Trait.DISARM) {rule.cooldownTicks=200;rule.chance=0.15;}
            // A newly available ability must not silently expand an existing pool.
            if (t == Trait.ONE_UP) rule.enabled=false;
            traits.put(t.id(),rule);
        }
    }
    public static final class EntityRule {
        public boolean enabled = true;
        public double spawnChance = -1;
        public double baseHealth = -1;
        public double healthMultiplier = 1, damageMultiplier = 1, speedMultiplier = 1, armorBonus = 0;
        public Set<String> allow = new TreeSet<>(), deny = new TreeSet<>();
    }
    public static final class TraitRule {
        public boolean enabled = true;
        public double chance = 1, weight = 1, range = 8, strength = 1;
        public int cooldownTicks = 100;
    }
    public static final class PotionRule {
        public Set<String> allow = new TreeSet<>(), deny = new TreeSet<>();
        public Map<String, Double> weights = new TreeMap<>();
        public double radius = 3;
        public int maxTargets = 8, maxDurationTicks = 160, maxAmplifier = 1;
    }
    public static final class LootRule {
        public boolean enabled = true;
        public int bonusExperience = 25;
        public List<String> elite = new ArrayList<>(), ultra = new ArrayList<>(), infernal = new ArrayList<>();
    }
    public StellarConfig copy() { return GSON.fromJson(GSON.toJson(this),StellarConfig.class); }
    public EntityRule rule(String entity) { return entities.getOrDefault(entity,new EntityRule()); }
    public TraitRule trait(Trait t) {
        TraitRule configured=traits.get(t.id());if(configured!=null)return configured;
        TraitRule fallback=new TraitRule();if(t==Trait.ONE_UP)fallback.enabled=false;return fallback;
    }
    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        if (schema!=1) errors.add("Unsupported schema");
        if (preset==null || preset.length()>128 || provenance==null || provenance.length()>4096) errors.add("Invalid preset metadata");
        range(errors,"spawnChance",spawnChance,0,1); range(errors,"ultraChance",ultraChance,0,1); range(errors,"infernalChance",infernalChance,0,1);
        range(errors,"minTraits",minTraits,1,12); range(errors,"maxTraits",maxTraits,minTraits,12);
        range(errors,"maxActivePerLevel",maxActivePerLevel,1,256); range(errors,"maxEffectsPerTick",maxEffectsPerTick,1,32);
        range(errors,"maxEffectDamage",maxEffectDamage,0,20); range(errors,"maxHealth",maxHealth,1,2048);
        range(errors,"healthFactor",healthFactor,0.1,8);
        if(deniedDimensions==null || deniedPersistentTags==null || deniedDimensions.size()>128 || deniedPersistentTags.size()>128)errors.add("Invalid exclusions");
        if(unresolvedClassHealth==null || unresolvedClassAllowed==null || unresolvedClassForced==null)errors.add("Missing source mappings");
        if (!Set.of("pink","candy","floral","elemental").contains(Objects.toString(theme,""))) errors.add("Invalid theme");
        if (entities==null || entities.size()>1024 || traits==null || traits.size()>64 || potions==null) {errors.add("Invalid rule collections"); return errors;}
        for (var entry : entities.entrySet()) {
            EntityRule r=entry.getValue();
            if (!id(entry.getKey()) || r==null) {errors.add("Invalid entity rule");continue;}
            if (r.spawnChance!=-1) range(errors,"entity chance",r.spawnChance,0,1);
            if (r.baseHealth!=-1) range(errors,"base health",r.baseHealth,1,2048);
            range(errors,"health multiplier",r.healthMultiplier,0.1,32); range(errors,"damage multiplier",r.damageMultiplier,0,8);
            range(errors,"speed multiplier",r.speedMultiplier,0.1,3);range(errors,"armor bonus",r.armorBonus,0,30);
            validateTraits(errors,r.allow); validateTraits(errors,r.deny);
        }
        for (var entry:traits.entrySet()) {
            TraitRule r=entry.getValue();
            if (Trait.byId(entry.getKey()).isEmpty() || r==null) {errors.add("Unknown trait rule");continue;}
            range(errors,"trait chance",r.chance,0,1);range(errors,"trait weight",r.weight,0,100);
            range(errors,"trait cooldown",r.cooldownTicks,20,72000);range(errors,"trait range",r.range,1,16);range(errors,"trait strength",r.strength,0,2);
        }
        range(errors,"potion radius",potions.radius,0.5,4);range(errors,"potion targets",potions.maxTargets,1,16);
        range(errors,"potion duration",potions.maxDurationTicks,1,600);range(errors,"potion amplifier",potions.maxAmplifier,0,2);
        if (potions.allow==null || potions.deny==null || potions.weights==null || potions.allow.size()>512 || potions.deny.size()>512 || potions.weights.size()>512) errors.add("Invalid potion rules");
        else {for(String k:potions.allow)if(!id(k))errors.add("Invalid potion id");for(String k:potions.deny)if(!id(k))errors.add("Invalid potion id");for(var e:potions.weights.entrySet()){if(!id(e.getKey())||e.getValue()==null)errors.add("Invalid potion weight");else range(errors,"potion weight",e.getValue(),0,100);}}
        if(loot==null)errors.add("Missing loot rules");
        else {
            range(errors,"bonus experience",loot.bonusExperience,0,250);
            int bytes=0;
            for(List<String> table:Arrays.asList(loot.elite,loot.ultra,loot.infernal)) {
                if(table==null || table.size()>128){errors.add("Invalid loot table");continue;}
                for(String entry:table){if(entry==null){errors.add("Null loot entry");continue;}int size=entry.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;bytes+=size;if(size>8192)errors.add("Loot entry exceeds 8 KiB");}
            }
            if(bytes>65536)errors.add("Loot data exceeds 64 KiB");
        }
        return errors;
    }
    private static void validateTraits(List<String> errors,Set<String> ids) {if(ids==null || ids.size()>64){errors.add("Invalid trait set");return;}for(String s:ids)if(Trait.byId(s).isEmpty())errors.add("Unknown trait "+s);}
    private static void range(List<String> errors,String name,double v,double min,double max) {if(!Double.isFinite(v)||v<min||v>max)errors.add(name+" out of range ["+min+", "+max+"]");}
    public static boolean id(String value) {return value!=null && value.length()<=256 && value.matches("[a-z0-9_.-]+:[a-z0-9_/.-]+");}
}
