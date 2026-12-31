package incursion;

import incursion.core.Rules;
import incursion.core.Rules.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Server-authoritative state of the single active incursion. Never places or breaks blocks. */
public class IncursionEvent {
    private static final String FLIGHT_TAG = "incursion_flight";

    private static final class Node {
        NodeEntity entity; Domain domain; float health = Rules.NODE_HP; int index;
        int frozen, drone, streak; double phase; UUID streakOwner; Vec3 pull = Vec3.ZERO, pos = Vec3.ZERO;
        boolean sealed() { return health <= 0; }
    }

    private final Map<UUID, Loadout> loadouts = new HashMap<>();
    private final Map<UUID, Long> readyAt = new HashMap<>();
    private final Set<UUID> joined = new HashSet<>(), charged = new HashSet<>();
    private final List<Node> nodes = new ArrayList<>();
    private final Random random = new Random();

    private boolean active;
    private ServerLevel level;
    private UUID controller;
    private ShardEntity shard;
    private Crisis crisis = Crisis.SURGE;
    private Outcome outcome = Outcome.NONE;
    private double anchorX, anchorZ, contactY;
    private int seed, lastSeed, elapsed, resolving, hold, stallBudget, rally, locked, strikeTimer;
    private float overload;
    private long ticks;
    private Vec3 strike;

    private static Path disabledFile() { return FabricLoader.getInstance().getConfigDir().resolve("incursion.disabled"); }

    void tell(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    void setDisabled(MinecraftServer server, boolean off) {
        try {
            if (off) { stop(server); if (!Files.exists(disabledFile())) Files.createFile(disabledFile()); }
            else Files.deleteIfExists(disabledFile());
        } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    private boolean mayControl(ServerPlayer p) { return p.getUUID().equals(controller) || p.hasPermissions(2); }

    void equip(ServerPlayer p, int a, int b) {
        Ability[] all = Ability.values();
        if (a < 0 || a >= all.length || b >= all.length || a == b) return;
        loadouts.put(p.getUUID(), new Loadout(all[a], b < 0 ? null : all[b]));
        charged.remove(p.getUUID());
        // Changing loadout costs 3 seconds, so menu swapping cannot skip cooldowns.
        if (active) { join(p); readyAt.merge(p.getUUID(), ticks + 60, Math::max); }
        sync(p, false);
    }

    void start(ServerPlayer p, Crisis chosen, Integer fixedSeed) {
        if (Files.exists(disabledFile())) { tell(p, "Incursions are disabled"); return; }
        if (p.serverLevel() != p.server.overworld()) { tell(p, "Incursions only strike the Overworld"); return; }
        if (active && !mayControl(p)) { tell(p, "Another player is controlling this incursion"); return; }
        stop(p.server);
        level = p.serverLevel();
        seed = fixedSeed != null ? fixedSeed : random.nextInt();
        lastSeed = seed;
        crisis = chosen != null ? chosen : Crisis.values()[random.nextInt(Crisis.values().length)];
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : flat.normalize();
        anchorX = p.getX() + flat.x * 55; anchorZ = p.getZ() + flat.z * 55;
        contactY = surfaceMax(p) + 30;
        controller = p.getUUID();
        active = true; outcome = Outcome.NONE;
        elapsed = resolving = hold = rally = locked = 0; strikeTimer = 200; strike = null;
        stallBudget = 1200; overload = 0; readyAt.clear(); charged.clear();
        join(p);
        long near = level.players().stream().filter(this::near).count();
        int count = 6 + (int) Math.min(4, Math.max(0, near - 1));
        for (int i = 0; i < count; i++) {
            Node n = new Node(); n.index = i; n.domain = crisis.nodeDomain(i); nodes.add(n);
        }
        spawnMissing();
        sound(p.position(), SoundEvents.END_PORTAL_SPAWN, 1f, 0.6f);
    }

    /** Highest ground under the collision zone, so tall Amplified terrain never swallows the objective. */
    private int surfaceMax(ServerPlayer p) {
        int max = (int) p.getY();
        for (int dx = -48; dx <= 48; dx += 4) for (int dz = -48; dz <= 48; dz += 4) {
            int x = (int) anchorX + dx, z = (int) anchorZ + dz;
            level.getChunk(x >> 4, z >> 4);   // load it once so the height is real
            max = Math.max(max, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
        }
        return max;
    }

    void requestStop(ServerPlayer p) {
        if (!active) return;
        if (!mayControl(p)) { tell(p, "Only the controller or an operator can stop it"); return; }
        stop(p.server);
    }

    void replay(ServerPlayer p) { start(p, crisis, lastSeed); }

    void reset(MinecraftServer server) {
        stop(server);
        loadouts.clear();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sync(p, false);
    }

    void stop(MinecraftServer server) {
        if (shard != null) shard.discard();
        for (Node n : nodes) if (n.entity != null) n.entity.discard();
        shard = null; nodes.clear();
        boolean was = active;
        active = false;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            restoreFlight(p);
            if (was) sync(p, false);
        }
        joined.clear(); controller = null;
    }

    private void join(ServerPlayer p) {
        joined.add(p.getUUID());
        if (!p.getAbilities().mayfly) {
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
            p.addTag(FLIGHT_TAG);   // saved with the player, so a crash cannot leave flight on
        }
    }

    void restoreFlight(ServerPlayer p) {
        if (!p.removeTag(FLIGHT_TAG)) return;
        if (!p.isCreative() && !p.isSpectator()) {
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600));
        }
    }

    void leave(ServerPlayer p) {
        restoreFlight(p);
        joined.remove(p.getUUID());
        if (active && p.getUUID().equals(controller)) controller = joined.stream().findFirst().orElse(null);
    }

    private boolean near(ServerPlayer p) {
        double dx = p.getX() - anchorX, dz = p.getZ() - anchorZ;
        return p.serverLevel() == level && p.isAlive() && !p.isSpectator() && dx * dx + dz * dz < 200 * 200;
    }

    private List<ServerPlayer> fighters() {
        return level.players().stream().filter(p -> joined.contains(p.getUUID()) && near(p)).toList();
    }

    private int sealedCount() { return (int) nodes.stream().filter(Node::sealed).count(); }

    private double shardY() {
        float t = elapsed / (float) Rules.DURATION;
        double y = contactY + (t < 0.4f ? 90 * (1 - t / 0.4f) : 0) - (t > 0.75f ? 16 * (t - 0.75f) : 0) + sealedCount() * 1.5;
        if (outcome == Outcome.SUCCESS) y += resolving * 1.2;
        if (outcome == Outcome.PARTIAL) y += Math.min(resolving, 100) * 0.3;
        if (outcome == Outcome.FAILURE) y -= Math.min(resolving, 40) * 0.6;
        return y;
    }

    private void spawnMissing() {
        if (!level.hasChunk((int) anchorX >> 4, (int) anchorZ >> 4)) return;
        if (shard == null || shard.isRemoved()) {
            shard = new ShardEntity(Incursion.SHARD, level);
            shard.setPos(anchorX, shardY(), anchorZ);
            shard.getEntityData().set(ShardEntity.THEME, crisis.ordinal());
            shard.getEntityData().set(ShardEntity.SEED, seed);
            level.addFreshEntity(shard);
        }
        for (Node n : nodes) {
            if (n.entity != null && !n.entity.isRemoved()) continue;
            n.pos = nodePos(n);
            if (!level.hasChunk((int) n.pos.x >> 4, (int) n.pos.z >> 4)) continue;
            n.entity = new NodeEntity(Incursion.NODE, level);
            n.entity.setPos(n.pos.x, n.pos.y, n.pos.z);
            level.addFreshEntity(n.entity);
        }
    }

    private Vec3 nodePos(Node n) {
        double angle = n.index * Math.PI * 2 / nodes.size() + n.phase;
        double r = 18 + (n.index % 2) * 5;
        return new Vec3(anchorX + Math.cos(angle) * r, shardY() - 24 + Math.sin(ticks * 0.05 + n.index) * 1.5, anchorZ + Math.sin(angle) * r).add(n.pull);
    }

    void tick(MinecraftServer server) {
        ticks++;
        if (!active) return;
        spawnMissing();
        if (outcome == Outcome.NONE) {
            if (hold > 0) hold--; else elapsed++;
            overload = Math.max(0, overload - 0.15f);
            if (rally > 0) rally--;
            if (locked > 0) locked--;
            for (Node n : nodes) if (n.drone > 0 && !n.sealed()) {
                n.drone--; damage(n, 0.25f);
                if (ticks % 5 == 0) particles(ParticleTypes.WAX_OFF, n.pos, 4, 2);
            }
            hazards();
            Outcome now = Rules.outcome(sealedCount(), nodes.size(), elapsed);
            if (now != Outcome.NONE) resolve(now);
        } else if (++resolving > 300) {
            stop(server);
            return;
        }
        if (shard != null) {
            shard.setPos(anchorX, shardY(), anchorZ);
            shard.getEntityData().set(ShardEntity.STAGE, (outcome == Outcome.NONE ? Rules.stage(elapsed) : Stage.RESOLUTION).ordinal());
        }
        for (Node n : nodes) {
            if (n.frozen > 0) n.frozen--;
            else n.phase += n.domain == Domain.PRECISION ? 0.02 : n.domain == Domain.DIMENSION ? 0.008 : 0.002;
            n.pull = n.pull.scale(0.98);
            if (n.entity == null) continue;
            n.pos = nodePos(n);
            n.entity.setPos(n.pos.x, n.pos.y, n.pos.z);
            n.entity.getEntityData().set(NodeEntity.DOMAIN, n.domain.ordinal());
            n.entity.getEntityData().set(NodeEntity.HEALTH, Math.max(0, n.health));
            n.entity.getEntityData().set(NodeEntity.OPEN, open(n));
        }
        // Grinding debris where the spire meets the ground.
        if (outcome == Outcome.NONE && Rules.stage(elapsed).ordinal() >= Stage.COLLISION.ordinal() && ticks % 4 == 0)
            particles(ParticleTypes.CAMPFIRE_COSY_SMOKE, new Vec3(anchorX, contactY - 28, anchorZ), 12, 9);
        if (ticks % 5 == 0) for (ServerPlayer p : server.getPlayerList().getPlayers()) sync(p, false);
    }

    private boolean open(Node n) { return n.domain != Domain.TIME || n.frozen > 0 || Rules.pulseOpen(ticks + n.index * 13L); }

    /** Telegraphed rift blasts: keep moving once the red sphere appears. */
    private void hazards() {
        Stage stage = Rules.stage(elapsed);
        if (stage == Stage.DETECTION) return;
        if (strike != null) {
            if (strikeTimer % 4 == 0) particles(new DustParticleOptions(new Vector3f(1, 0.1f, 0.1f), 3), strike, 40, 2);
            if (--strikeTimer <= 0) {
                particles(ParticleTypes.EXPLOSION_EMITTER, strike, 1, 0);
                sound(strike, SoundEvents.LIGHTNING_BOLT_THUNDER, 2f, 1.2f);
                for (ServerPlayer p : fighters()) if (p.position().distanceTo(strike) < 5) {
                    p.hurt(p.damageSources().magic(), 5);
                    push(p, p.position().subtract(strike).normalize().scale(1.4));
                }
                strike = null;
                strikeTimer = stage == Stage.CRITICAL ? 60 : stage == Stage.COLLISION ? 100 : 180;
            }
        } else if (--strikeTimer <= 0) {
            List<ServerPlayer> list = fighters();
            if (!list.isEmpty()) { strike = list.get(random.nextInt(list.size())).position(); strikeTimer = 30; }
            else strikeTimer = 40;
        }
    }

    void cast(ServerPlayer p) {
        if (!active || outcome != Outcome.NONE || !near(p)) { sync(p, true); return; }
        Loadout l = loadouts.get(p.getUUID());
        if (l == null) { sync(p, true); return; }
        join(p);
        if (locked > 0) { tell(p, "Overload backlash - powers offline"); return; }
        if (ticks < readyAt.getOrDefault(p.getUUID(), 0L)) return;

        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        Node target = null; double best = l.aimCos();
        for (Node n : nodes) {
            if (n.sealed() || n.entity == null) continue;
            Vec3 to = n.pos.add(0, 1.5, 0).subtract(eye);
            double distance = to.length();
            if (distance > 120) continue;
            // A node fills more of your view up close, so widen the cone by its size.
            double dot = to.normalize().dot(look) + Math.min(0.05, 1.5 / Math.max(distance * distance / 6, 1));
            if (dot > best) { best = dot; target = n; }
        }
        if (target == null) { tell(p, "Aim at a collision node"); return; }
        double distance = target.pos.add(0, 1.5, 0).distanceTo(eye);
        if (distance > l.range()) {
            if (l.has(Trick.PORTAL)) {
                particles(ParticleTypes.PORTAL, p.position(), 80, 1);
                Vec3 to = target.pos.add(eye.subtract(target.pos).normalize().scale(9));
                p.teleportTo(to.x, to.y - 1.5, to.z);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                sound(to, SoundEvents.ENDERMAN_TELEPORT, 1f, 0.8f);
                readyAt.put(p.getUUID(), ticks + 20);
            } else tell(p, "Out of range - fly closer (" + l.range() + " blocks)");
            return;
        }
        if (l.has(Trick.SACRIFICE) && !p.isCreative()) {
            if (p.getHealth() <= 4) { tell(p, "Too weak to pay the Soul Stone's price"); return; }
            p.hurt(p.damageSources().magic(), 4);
        }
        readyAt.put(p.getUUID(), ticks + l.cooldown());

        boolean open = open(target);
        float mult = rally > 0 ? 1.25f : 1f;
        if (charged.remove(p.getUUID())) mult *= 1.5f;
        if (l.has(Trick.RAMP)) {
            if (!p.getUUID().equals(target.streakOwner)) { target.streak = 0; target.streakOwner = p.getUUID(); }
            mult *= 1 + 0.1f * Math.min(10, target.streak++);
        }
        float dealt = Rules.hit(l, target.domain, open, distance) * mult;

        beam(l.a(), eye, target.pos.add(0, 1.5, 0), 0.4);
        if (l.b() != null) beam(l.b(), eye, target.pos.add(0, 1.5, 0), -0.4);
        damage(target, dealt);
        apply(l.a(), p, target, l);
        if (l.b() != null) apply(l.b(), p, target, l);
        if (!open) tell(p, "Node shielded - strike when it lights up");
        else if (!l.matches(target.domain)) tell(p, "Weak effect: this is a " + target.domain.name().toLowerCase() + " node");

        overload = Math.max(0, overload + l.strain());
        if (overload >= 100) backlash();
        sync(p, false);
    }

    /** Each ability's own practical effect. */
    private void apply(Ability a, ServerPlayer p, Node target, Loadout l) {
        Vec3 at = target.pos.add(0, 1.5, 0);
        switch (a.trick) {
            case NOVA -> {
                particles(ParticleTypes.FLASH, at, 3, 2);
                for (Node n : nodes) if (n != target && !n.sealed() && n.pos.distanceTo(target.pos) < 30)
                    damage(n, Rules.hit(l, n.domain, open(n), 0) * 0.5f);
                sound(at, SoundEvents.WARDEN_SONIC_BOOM, 1f, 1.4f);
            }
            case RAMP -> sound(at, SoundEvents.ANVIL_LAND, 0.5f, 1.6f);
            case RALLY -> {
                rally = 160;
                for (ServerPlayer f : fighters()) particles(ParticleTypes.ENCHANT, f.position().add(0, 1, 0), 30, 1);
                sound(at, SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 0.7f);
            }
            case CHAIN -> {
                nodes.stream().filter(n -> n != target && !n.sealed())
                    .sorted(Comparator.comparingDouble(n -> n.pos.distanceTo(target.pos))).limit(2).forEach(n -> {
                        beam(a, at, n.pos.add(0, 1.5, 0), 0);
                        damage(n, Rules.hit(l, n.domain, open(n), 0) * 0.4f);
                    });
                sound(at, SoundEvents.LIGHTNING_BOLT_THUNDER, 1f, 1.5f);
            }
            case TRANSMUTE -> { target.domain = Domain.REALITY; particles(ParticleTypes.WITCH, at, 40, 2); }
            case PORTAL -> particles(ParticleTypes.FLAME, at, 40, 2);
            case REWIND -> {
                int back = Math.min(80, Math.min(stallBudget, elapsed));
                elapsed -= back; stallBudget -= back;
                particles(ParticleTypes.REVERSE_PORTAL, at, 80, 3);
            }
            case WARD -> {
                for (ServerPlayer f : fighters()) {
                    f.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, 1));
                    particles(ParticleTypes.TOTEM_OF_UNDYING, f.position().add(0, 1, 0), 15, 0.5);
                }
                sound(at, SoundEvents.BEACON_ACTIVATE, 1.5f, 1.2f);
            }
            case FREEZE -> { target.frozen = 120; particles(ParticleTypes.HAPPY_VILLAGER, at, 50, 2.5); }
            case PULL -> {
                target.pull = target.pull.add(p.position().subtract(target.pos).normalize().scale(10));
                sound(at, SoundEvents.ENDERMAN_TELEPORT, 1f, 0.5f);
            }
            case HOMING -> particles(ParticleTypes.GLOW, at, 30, 2);
            case RECOIL -> {
                push(p, p.getLookAngle().scale(-1.6));
                particles(ParticleTypes.EXPLOSION, at, 5, 2);
            }
            case UNIVERSAL -> particles(ParticleTypes.CHERRY_LEAVES, at, 50, 3);
            case SACRIFICE -> particles(ParticleTypes.SOUL, p.position().add(0, 1, 0), 30, 0.5);
            case PHASE -> particles(ParticleTypes.ELECTRIC_SPARK, at, 40, 2);
            case DRONE -> target.drone = 160;
            case ABSORB -> { charged.add(p.getUUID()); beam(a, at, p.position().add(0, 1, 0), 0); }
            case ANCHOR -> {
                int add = Math.min(100 - hold, stallBudget);
                if (add > 0) { hold += add; stallBudget -= add; }
                for (int y = 0; y < 30; y += 2) particles(ParticleTypes.END_ROD, at.add(0, -y, 0), 1, 0);
            }
        }
    }

    private void damage(Node n, float amount) {
        if (n.sealed() || amount <= 0) return;
        n.health -= amount;
        if (n.sealed()) {
            particles(ParticleTypes.FIREWORK, n.pos.add(0, 1.5, 0), 100, 3);
            sound(n.pos, SoundEvents.BEACON_ACTIVATE, 3f, 1.8f);
        }
    }

    private void backlash() {
        overload = 40; locked = 100; elapsed = Math.min(Rules.DURATION - 1, elapsed + 200);
        for (ServerPlayer p : fighters()) push(p, p.position().subtract(anchorX, p.getY(), anchorZ).normalize().scale(1.8));
        sound(new Vec3(anchorX, contactY, anchorZ), SoundEvents.WARDEN_SONIC_BOOM, 4f, 0.5f);
    }

    private void resolve(Outcome result) {
        outcome = result; resolving = 0; strike = null;
        Vec3 center = new Vec3(anchorX, contactY - 20, anchorZ);
        for (ServerPlayer p : fighters()) {
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600));
            if (result == Outcome.SUCCESS) {
                var adv = p.server.getAdvancements().get(Incursion.id("world_saver"));
                if (adv != null) p.getAdvancements().award(adv, "done");
                p.giveExperiencePoints(500);
            } else if (result == Outcome.PARTIAL) p.giveExperiencePoints(100);
            else {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160));
                push(p, p.position().subtract(center).normalize().scale(2.5));
            }
        }
        if (result == Outcome.FAILURE) {
            for (int i = 0; i < 40; i++) particles(ParticleTypes.EXPLOSION_EMITTER,
                center.add(random.nextGaussian() * 18, -8, random.nextGaussian() * 18), 1, 0);
            sound(center, SoundEvents.LIGHTNING_BOLT_THUNDER, 6f, 0.5f);
        } else if (result == Outcome.PARTIAL) sound(center, SoundEvents.BEACON_DEACTIVATE, 5f, 0.6f);
        else sound(center, SoundEvents.END_PORTAL_SPAWN, 4f, 1.4f);
    }

    private void push(ServerPlayer p, Vec3 v) {
        p.push(v.x, v.y + 0.3, v.z);
        p.hurtMarked = true;   // sends the new velocity to the client
    }

    private void beam(Ability a, Vec3 from, Vec3 to, double bend) {
        var dust = new DustParticleOptions(new Vector3f((a.color >> 16 & 255) / 255f, (a.color >> 8 & 255) / 255f, (a.color & 255) / 255f), 2);
        Vec3 d = to.subtract(from);
        Vec3 side = d.cross(new Vec3(0, 1, 0)).normalize();
        int steps = (int) Math.min(80, d.length() * 2);
        for (int i = 3; i <= steps; i++) {
            double t = i / (double) steps;
            particles(dust, from.add(d.scale(t)).add(side.scale(Math.sin(t * Math.PI) * bend * 4)), 1, 0);
        }
    }

    private void particles(ParticleOptions type, Vec3 at, int count, double spread) {
        for (ServerPlayer p : level.players())
            level.sendParticles(p, type, true, at.x, at.y, at.z, count, spread, spread, spread, 0.02);
    }

    private void sound(Vec3 at, SoundEvent s, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, volume, pitch);
    }

    void sync(ServerPlayer p, boolean openScreen) {
        Loadout l = loadouts.get(p.getUUID());
        boolean show = active && near(p);
        ServerPlayNetworking.send(p, new Payloads.Status(openScreen, show,
            Rules.stage(elapsed).ordinal(), outcome.ordinal(), crisis.ordinal(), sealedCount(), nodes.size(),
            (Rules.DURATION - elapsed) / 20, (int) overload,
            (int) Math.max(0, readyAt.getOrDefault(p.getUUID(), 0L) - ticks),
            l == null ? -1 : l.a().ordinal(), l == null || l.b() == null ? -1 : l.b().ordinal(),
            !active || mayControl(p)));
    }
}
