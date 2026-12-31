import incursion.core.Rules;
import incursion.core.Rules.*;

public class RulesTest {
    static int checks = 0;
    static void check(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what); }

    public static void main(String[] args) {
        Ability[] all = Ability.values();
        check(all.length == 18, "18 abilities");
        check(java.util.Arrays.stream(all).map(a -> a.trick).distinct().count() == 18, "unique effects");
        int pairs = 0; int[] rel = new int[4];
        for (int i = 0; i < 18; i++) for (int j = i + 1; j < 18; j++) {
            Loadout l = new Loadout(all[i], all[j]); pairs++; rel[l.relation().ordinal()]++;
            check(l.damage() > 0 && l.cooldown() > 0 && l.range() > 0, "stats " + l);
            for (Domain d : Domain.values())
                check(Rules.hit(l, d, true, 5) < Rules.NODE_HP, "one cast never seals " + l);
            check(Rules.hit(l, Domain.ENERGY, true, l.range() + 1) == 0, "range " + l);
        }
        check(pairs == 153, "153 pairs");
        Loadout q = new Loadout(Ability.THOR, null);
        check(Rules.hit(q, Domain.TIME, false, 5) < Rules.hit(q, Domain.TIME, true, 5), "timing matters");
        check(Rules.outcome(6, 6, 100) == Outcome.SUCCESS, "success");
        check(Rules.outcome(3, 6, Rules.DURATION) == Outcome.PARTIAL, "partial");
        check(Rules.outcome(2, 6, Rules.DURATION) == Outcome.FAILURE, "failure");
        check(Rules.outcome(5, 6, 100) == Outcome.NONE, "still running");
        check(Rules.stage(0) == Stage.DETECTION && Rules.stage(Rules.DURATION) == Stage.RESOLUTION, "stages");
        // Rough winnability: casting time only (no flight or missed shots), 6 nodes, every loadout.
        int worst = 0;
        for (Crisis c : Crisis.values()) for (int i = 0; i < 18; i++) for (int j = i; j < 18; j++) {
            Loadout l = new Loadout(all[i], i == j ? null : all[j]);
            int ticks = 0;
            for (int n = 0; n < 6; n++) {
                float per = Rules.hit(l, c.nodeDomain(n), true, 5);
                ticks += (int) Math.ceil(Rules.NODE_HP / per) * l.cooldown();
            }
            worst = Math.max(worst, ticks);
        }
        check(worst < Rules.DURATION, "slowest loadout has time: " + worst);
        System.out.println("PASS " + checks + " checks; pairs=" + pairs + " resonance=" + rel[1] + " conflict=" + rel[2]
            + " balance=" + rel[3] + "; slowest perfect-aim cast time=" + worst / 20 + "s of " + Rules.DURATION / 20 + "s");
    }
}
