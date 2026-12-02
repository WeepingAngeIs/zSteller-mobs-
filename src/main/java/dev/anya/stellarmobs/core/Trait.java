package dev.anya.stellarmobs.core;

import java.util.Arrays;
import java.util.Optional;

/** Original trait catalogue; legacy identifiers are provenance, not dependencies. */
public enum Trait {
    BERSERK("berserk", "Berserk", "Bounded extra melee damage.", "candy", true),
    BLAST_OFF("blast_off", "Blast Off", "Lift the current eligible target; never a nearby bystander.", "elemental", true),
    YOINK("yoink", "Yoink", "Pull the current target belly-first along a clear path.", "pink", true),
    PUSH("push", "Push", "Push the current target away along a clear path.", "elemental", true),
    SIDESTEP_LEFT("sidestep_left", "Leftward", "Push left, viewed from the mob toward its current target.", "candy", true),
    SIDESTEP_RIGHT("sidestep_right", "Rightward", "Push right, viewed from the mob toward its current target.", "candy", true),
    ALCHEMIST("alchemist", "Alchemist", "Random validated registry potion; bounded splash can help or harm.", "floral", true),
    DISARM("disarm", "Disarm", "Relocate the attacking hand stack; fail safely when storage is unverified.", "pink", true),
    CLOAKING("cloaking", "Cloaking", "Brief invisibility, with a bounded cooldown.", "elemental", true),
    DARKNESS("darkness", "Darkness", "Brief blindness on a successful hostile hit.", "elemental", true),
    EXHAUST("exhaust", "Exhaust", "Bounded exhaustion for an eligible player target.", "candy", true),
    FIERY("fiery", "Fiery", "Brief target ignition; never places fire blocks.", "elemental", true),
    GRAVITY("gravity", "Gravity", "Bounded slowing of the current target.", "elemental", true),
    LIFESTEAL("lifesteal", "Lifesteal", "Heal a bounded share of dealt damage.", "floral", true),
    POISONOUS("poisonous", "Poisonous", "Brief poison on a successful hostile hit.", "floral", true),
    QUICKSAND("quicksand", "Quicksand", "Brief slowing; leaves terrain unchanged.", "candy", true),
    REGEN("regen", "Regen", "Slow, capped regeneration during combat.", "floral", true),
    SAPPER("sapper", "Sapper", "Brief hunger on a successful hostile hit.", "candy", true),
    SPRINT("sprint", "Sprint", "Brief speed during combat.", "pink", true),
    STORM("storm", "Storm", "Bounded magic strike against the current eligible target.", "elemental", true),
    VENGEANCE("vengeance", "Vengeance", "Bounded reflected damage without recursion.", "pink", true),
    WEAKNESS("weakness", "Weakness", "Brief weakness on a successful hostile hit.", "floral", true),
    WITHER("wither", "Wither", "Brief wither on a successful hostile hit.", "elemental", true),
    WEBBER("webber", "Webber", "Bounded slowing without placing farmable web blocks.", "floral", true),
    BULWARK("bulwark", "Bulwark", "Bounded incoming damage reduction.", "candy", true),
    UNYIELDING("unyielding", "Unyielding", "Knockback resistance while this trait remains active.", "floral", true),
    CHOKE("choke", "Choke", "Unavailable: legacy air manipulation requires parity review.", "elemental", false),
    ENDER("ender", "Ender", "Unavailable: teleport protection integrations require verification.", "elemental", false),
    GHASTLY("ghastly", "Ghastly", "Unavailable: explosive projectile and claims parity are not verified.", "elemental", false),
    NINJA("ninja", "Ninja", "Unavailable: teleport and reflection parity are not verified.", "pink", false),
    RUST("rust", "Rust", "Unavailable: destructive equipment wear is excluded pending explicit parity approval.", "candy", false),
    ONE_UP("one_up", "1UP", "One recovery below 25% health. Gray after use or fade; opt in explicitly.", "candy", true);

    private final String id, title, description, theme;
    private final boolean implemented;
    Trait(String id, String title, String description, String theme, boolean implemented) {
        this.id=id; this.title=title; this.description=description; this.theme=theme; this.implemented=implemented;
    }
    public String id() { return id; }
    public String title() { return title; }
    public String description() { return description; }
    public String theme() { return theme; }
    public boolean implemented() { return implemented; }
    public boolean directional() { return this==BLAST_OFF || this==YOINK || this==PUSH || this==SIDESTEP_LEFT || this==SIDESTEP_RIGHT; }
    public static Optional<Trait> byId(String id) { return Arrays.stream(values()).filter(t -> t.id.equals(id)).findFirst(); }
}
