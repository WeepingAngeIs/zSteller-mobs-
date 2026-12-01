package dev.anya.stellarmobs.network;
import java.util.*;
public final class HudSnapshot {
    public int entityId=-1;
    public String name="", theme="pink";
    public float health=0, maxHealth=1;
    public List<String> traits=new ArrayList<>(), disabled=new ArrayList<>();
}
