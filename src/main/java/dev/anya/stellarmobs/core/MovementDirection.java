package dev.anya.stellarmobs.core;

/** X east, Z south; left/right are viewed from mob toward target. */
public final class MovementDirection {
    public record Vector(double x,double y,double z) {public Vector {if(x==0)x=0;if(y==0)y=0;if(z==0)z=0;}}
    public static Vector resolve(Trait trait,double dx,double dz,double strength) {
        double length=Math.hypot(dx,dz),force=Math.max(0,Math.min(strength,trait==Trait.BLAST_OFF?0.9:0.6));
        if(trait==Trait.BLAST_OFF)return new Vector(0,force,0);
        if(length<0.001)return new Vector(0,0,0);
        dx/=length;dz/=length;
        return switch(trait) {
            case YOINK -> new Vector(-dx*force,0.08,-dz*force);
            case PUSH -> new Vector(dx*force,0.08,dz*force);
            case SIDESTEP_LEFT -> new Vector(dz*force,0.08,-dx*force);
            case SIDESTEP_RIGHT -> new Vector(-dz*force,0.08,dx*force);
            default -> new Vector(0,0,0);
        };
    }
}
