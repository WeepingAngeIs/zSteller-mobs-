package dev.anya.stellarmobs.core;

/** No tick hook calls this rule. A failed damage-hit roll alone starts the cooldown. */
public final class FadeRule {
    public static final int FAILURE_COOLDOWN=600;
    public enum Outcome { INELIGIBLE, FAILED, DISABLED }
    public record Result(Outcome outcome,long nextAttempt) {}
    public static Result roll(long tick,long nextAttempt,double health,double maximum,int activeCount,double random) {
        if(activeCount==0 || !Double.isFinite(health) || !Double.isFinite(maximum) || health<=0 || maximum<=0 || health/maximum>=0.30 || tick<nextAttempt)
            return new Result(Outcome.INELIGIBLE,nextAttempt);
        if(random<0.25)return new Result(Outcome.DISABLED,tick);
        return new Result(Outcome.FAILED,tick+FAILURE_COOLDOWN);
    }
}
