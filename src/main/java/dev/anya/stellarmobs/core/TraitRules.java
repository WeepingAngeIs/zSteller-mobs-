package dev.anya.stellarmobs.core;

import java.util.*;

/** Shared by spawn, explicit admin assignment, import review, and persistence repair. */
public final class TraitRules {
    private TraitRules() {}
    public static boolean compatible(Collection<Trait> existing,Trait add) {
        if (!add.implemented() || existing.contains(add)) return false;
        if(add.directional() && existing.stream().anyMatch(Trait::directional))return false;
        if(add==Trait.WEBBER && (existing.contains(Trait.BLAST_OFF)||existing.contains(Trait.GRAVITY)))return false;
        if((add==Trait.BLAST_OFF||add==Trait.GRAVITY)&&existing.contains(Trait.WEBBER))return false;
        if(add==Trait.DISARM && existing.contains(Trait.STORM) || add==Trait.STORM && existing.contains(Trait.DISARM))return false;
        return true;
    }
    public static List<Trait> normalize(Collection<Trait> input) {
        List<Trait> out=new ArrayList<>();
        for(Trait t:input)if(out.size()<12 && compatible(out,t))out.add(t);
        return List.copyOf(out);
    }
    public static List<Trait> parseAssignment(String ids) {
        List<Trait> out=new ArrayList<>();
        for(String id:ids.split(",")) {
            Trait t=Trait.byId(id.strip()).orElseThrow(()->new IllegalArgumentException("Unknown trait: "+id));
            if(!compatible(out,t))throw new IllegalArgumentException("Unavailable or incompatible trait: "+t.title());
            out.add(t); if(out.size()>12)throw new IllegalArgumentException("At most 12 traits");
        }
        return List.copyOf(out);
    }
}
