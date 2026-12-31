package incursion.core;

/** Game rules with no Minecraft imports, so they can be tested with plain Java. */
public final class Rules {
    private Rules() {}

    public static final int DURATION = 4800;      // ticks (4 minutes)
    public static final float NODE_HP = 100f;
    public static final int PULSE_PERIOD = 80, PULSE_OPEN = 32;

    public enum Domain { ENERGY, DIMENSION, REALITY, TIME, MIND, PRECISION }

    /** The unique practical effect of an ability. */
    public enum Trick { NOVA, RAMP, RALLY, CHAIN, TRANSMUTE, PORTAL, REWIND, WARD, FREEZE, PULL,
        HOMING, RECOIL, UNIVERSAL, SACRIFICE, PHASE, DRONE, ABSORB, ANCHOR }

    public enum Ability {
        SENTRY("Sentry's Powers", Domain.ENERGY, Trick.NOVA, 14, 36, 22, 30, 0xFFD840, "Burst also hits neighboring nodes"),
        TEN_RINGS("The Ten Rings", Domain.ENERGY, Trick.RAMP, 9, 14, 9, 28, 0x30E0C0, "Repeat hits on one node grow stronger"),
        CHARLES("Charles' Boost", Domain.MIND, Trick.RALLY, 9, 30, 10, 40, 0xC060FF, "All players hit 25% harder for 8s"),
        THOR("Thor's Lightning", Domain.ENERGY, Trick.CHAIN, 12, 28, 18, 34, 0x80C0FF, "Arcs to the two nearest other nodes"),
        SCARLET("Scarlet Reality", Domain.REALITY, Trick.TRANSMUTE, 11, 30, 18, 32, 0xE01030, "Rewrites the node into a Reality node"),
        STRANGE("Dimensional Magic", Domain.DIMENSION, Trick.PORTAL, 12, 28, 14, 30, 0xFF8C10, "Far target: portal there instead"),
        LOKI("Loki's Time Control", Domain.TIME, Trick.REWIND, 10, 40, 16, 30, 0x30C040, "Rewinds the collision clock 4s"),
        ODINFORCE("Odinforce", Domain.ENERGY, Trick.WARD, 16, 44, 20, 32, 0xF0F0A0, "Heavy strike; wards the whole team"),
        TIME_STONE("Time Stone", Domain.TIME, Trick.FREEZE, 8, 36, 14, 32, 0x00FF60, "Freezes a node and holds it open 6s"),
        SPACE_STONE("Space Stone", Domain.DIMENSION, Trick.PULL, 11, 28, 14, 56, 0x2050FF, "Long reach; drags the node to you"),
        MIND_STONE("Mind Stone", Domain.MIND, Trick.HOMING, 12, 26, 12, 40, 0xFFE000, "Very forgiving aim"),
        POWER_STONE("Power Stone", Domain.ENERGY, Trick.RECOIL, 24, 50, 30, 28, 0xA000E0, "Huge hit that throws you back"),
        REALITY_STONE("Reality Stone", Domain.REALITY, Trick.UNIVERSAL, 9, 32, 24, 30, 0xFF3030, "Counts as a match on any node"),
        SOUL_STONE("Soul Stone", Domain.MIND, Trick.SACRIFICE, 22, 34, 16, 28, 0xFF7000, "Costs 2 hearts for a massive hit"),
        QUANTUM("Quantum Technology", Domain.PRECISION, Trick.PHASE, 11, 24, 14, 36, 0x00E8FF, "Partly passes through closed pulses"),
        TECH("Multiversal Tech", Domain.PRECISION, Trick.DRONE, 7, 30, 10, 48, 0xC0C0C0, "Leaves a drone that drains the node"),
        ABSORB("Energy Absorption", Domain.DIMENSION, Trick.ABSORB, 8, 24, -28, 30, 0x602080, "Lowers overload; charges next hit"),
        ANCHOR("Reality Anchoring", Domain.REALITY, Trick.ANCHOR, 9, 40, 6, 34, 0x8090A0, "Holds the falling world for 5s");

        public final String label, help;
        public final Domain domain;
        public final Trick trick;
        public final int damage, cooldown, strain, range, color;

        Ability(String label, Domain domain, Trick trick, int damage, int cooldown, int strain, int range, int color, String help) {
            this.label = label; this.domain = domain; this.trick = trick; this.damage = damage;
            this.cooldown = cooldown; this.strain = strain; this.range = range; this.color = color; this.help = help;
        }
    }

    public enum Relation { SINGLE, RESONANCE, CONFLICT, BALANCE }

    public static Relation relation(Ability a, Ability b) {
        if (b == null) return Relation.SINGLE;
        if (a.domain == b.domain) return Relation.RESONANCE;
        if (opposed(a.domain, b.domain) || opposed(b.domain, a.domain)) return Relation.CONFLICT;
        return Relation.BALANCE;
    }

    private static boolean opposed(Domain a, Domain b) {
        return (a == Domain.TIME && b == Domain.ENERGY) || (a == Domain.REALITY && b == Domain.PRECISION)
            || (a == Domain.DIMENSION && b == Domain.MIND);
    }

    public record Loadout(Ability a, Ability b) {
        public Loadout {
            if (a == null || a == b) throw new IllegalArgumentException("need one ability or two distinct ones");
        }
        public Relation relation() { return Rules.relation(a, b); }
        public boolean has(Trick t) { return a.trick == t || (b != null && b.trick == t); }
        public float damage() {
            if (b == null) return a.damage;
            float base = (a.damage + b.damage) * 0.65f;
            return switch (relation()) { case RESONANCE -> base * 1.25f; case CONFLICT -> base * 0.8f; default -> base; };
        }
        public int cooldown() { return b == null ? a.cooldown : Math.max(a.cooldown, b.cooldown); }
        public int range() { return b == null ? a.range : Math.max(a.range, b.range); }
        public float strain() {
            if (b == null) return a.strain;
            float s = (a.strain + b.strain) * 0.75f;
            if (s < 0) return s;
            return switch (relation()) { case RESONANCE -> s * 1.4f; case CONFLICT -> s * 1.2f; default -> s; };
        }
        /** Minimum cosine between the look direction and the node. */
        public double aimCos() {
            if (has(Trick.HOMING)) return 0.90;
            return relation() == Relation.CONFLICT ? 0.985 : 0.97;
        }
        public boolean matches(Domain d) { return has(Trick.UNIVERSAL) || a.domain == d || (b != null && b.domain == d); }
    }

    public static boolean pulseOpen(long tick) { return Math.floorMod(tick, (long) PULSE_PERIOD) < PULSE_OPEN; }

    /** Damage of one cast. TIME nodes are pulse nodes: they only fully open on a rhythm. */
    public static float hit(Loadout l, Domain node, boolean open, double distance) {
        if (distance > l.range()) return 0;
        float d = l.damage() * (l.matches(node) ? 2.0f : 0.6f);
        if (node == Domain.TIME && !open) d *= l.has(Trick.PHASE) ? 0.5f : 0.1f;
        if (distance > l.range() * 0.6) d *= 0.7f;            // closer is stronger
        return d;
    }

    public enum Crisis {
        SURGE("Energy Surge", Domain.ENERGY), TEAR("Dimensional Tear", Domain.DIMENSION),
        REWRITE("Reality Rewrite", Domain.REALITY), TEMPO("Broken Tempo", Domain.TIME),
        HIVE("Hive Mind", Domain.MIND), FRACTURE("Fine Fracture", Domain.PRECISION);
        public final String label; public final Domain focus;
        Crisis(String label, Domain focus) { this.label = label; this.focus = focus; }
        /** Four of every six nodes use the focus domain; the rest vary. */
        public Domain nodeDomain(int i) {
            return i % 3 != 2 ? focus : Domain.values()[(focus.ordinal() + 1 + i / 3) % 6];
        }
    }

    public enum Stage { DETECTION, INSTABILITY, COLLISION, CRITICAL, RESOLUTION }

    public static Stage stage(int elapsed) {
        float t = elapsed / (float) DURATION;
        return t < 0.15f ? Stage.DETECTION : t < 0.40f ? Stage.INSTABILITY : t < 0.75f ? Stage.COLLISION : t < 1 ? Stage.CRITICAL : Stage.RESOLUTION;
    }

    public enum Outcome { NONE, SUCCESS, PARTIAL, FAILURE }

    public static Outcome outcome(int sealed, int total, int elapsed) {
        if (sealed >= total) return Outcome.SUCCESS;
        if (elapsed < DURATION) return Outcome.NONE;
        return sealed * 2 >= total ? Outcome.PARTIAL : Outcome.FAILURE;
    }
}
