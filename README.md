# Incursion 1.0.0
Minecraft Java **1.21.1**, **Fabric Loader 0.16.14+**, **Fabric API 0.116.1+1.21.1**, Java 21.

**Status: source only. It has never been compiled or run in Minecraft.**

## Build
Without installing tools: put this folder's contents (including `.github`) in a new GitHub repo, open
Actions > build > Run workflow, then download the `incursion-jar` artifact and unzip it.

Locally: install JDK 21 and Gradle 8.14, then run `gradle build` here. The jar is in `build/libs/`
(use the one without `-sources`). The first build needs internet access.

## Install
Make a 1.21.1 Fabric instance. Put Fabric API and the built jar in `mods/`. On a server, every player
needs both too. Back up any world you care about before trying it.

## Play
1. `/incursion give` (or creative Tools tab) for the Incursion Gauntlet.
2. **Sneak + right-click**: choose one or two powers, pick a crisis, press Start.
3. Look about 55 blocks ahead. The other world descends; fly up (double-jump) to the glowing nodes under it.
4. **Aim at a node and right-click** to cast. Seal every node within 4 minutes.

**Outcomes.** All sealed: the world retreats, and you get the "Two Worlds, Still Standing" advancement and 500 XP.
At least half: it hangs there, stabilized, and you get 100 XP. Fewer: it drives down, with shockwave, darkness and knockback.

**Stages:** detection, instability (rift blasts begin), collision (the hanging mountain reaches your ground),
critical (it sinks further, blasts come faster), resolution.

## Nodes
Color shows type: orange glow = energy, purple crying obsidian = dimension, red = reality, gold = time,
amethyst = mind, diamond = precision. A matching power hits about 3x harder than a mismatch.
Gold (time) nodes turn black when shielded; wait for gold. Precision nodes move fastest.
Within 60% of your range you hit harder. A red sphere means a blast is coming: move.

## Combining powers
A pair fires both effects on each cast, covers both powers' types, and uses the longer range and cooldown.
Damage is 65% of the two added together, then:
- **Resonance** (same type): +25% damage, +40% overload.
- **Conflict** (time/energy, reality/precision, dimension/mind): -20% damage, +20% overload, tighter aim.
- **Balance** (anything else): no modifier.

If the bar at the top fills, backlash knocks you back, disables powers for 5 seconds and costs 10 seconds of clock.
Time rewind and anchoring share a 60-second limit per run. Swapping powers costs 3 seconds.

## Replay and multiplayer
Six crises (`/incursion start surge|tear|rewrite|tempo|hive|fracture`), each favoring one node type.
`Replay last` repeats the crisis and terrain seed.
Whoever starts is controller; the controller or an operator can stop it. Others join by equipping powers on
their own Gauntlet. Extra players nearby at the start add up to 4 nodes.

## Stop, reset, disable, uninstall
`/incursion stop`, `/incursion reset` (also clears loadouts), `/incursion disable` / `enable` (operator).
The mod places and breaks no blocks, and its entities are not saved. It only damages participating players
(rift blasts, Soul Stone). To uninstall: stop the event, quit, and remove the jar. Any Gauntlet is lost.

## Known limitations
- The other world is a drawn model, about 120 blocks wide. You can pass through it; it is not real terrain.
- Large block models redrawn each frame may lower FPS, especially during the collision and critical stages.
- It may need render distance 10+ to look right. Shaders and Sodium/Iris are unconsidered.
- One incursion at a time, Overworld only. Events do not survive a restart.
- Some weak single powers against the wrong crisis are close to unwinnable. Pair them.
- Balance is untuned by real play.

## Abilities
| Power | Type | Effect | Range |
|---|---|---|---|
| Sentry's Powers | energy | Burst also hits neighboring nodes | 30 |
| The Ten Rings | energy | Repeat hits on one node grow stronger | 28 |
| Charles' Boost | mind | All players hit 25% harder for 8s | 40 |
| Thor's Lightning | energy | Arcs to the two nearest other nodes | 34 |
| Scarlet Reality | reality | Rewrites the node into a Reality node | 32 |
| Dimensional Magic | dimension | Far target: portal there instead | 30 |
| Loki's Time Control | time | Rewinds the collision clock 4s | 30 |
| Odinforce | energy | Heavy strike; wards the whole team | 32 |
| Time Stone | time | Freezes a node and holds it open 6s | 32 |
| Space Stone | dimension | Long reach; drags the node to you | 56 |
| Mind Stone | mind | Very forgiving aim | 40 |
| Power Stone | energy | Huge hit that throws you back | 28 |
| Reality Stone | reality | Counts as a match on any node | 30 |
| Soul Stone | mind | Costs 2 hearts for a massive hit | 28 |
| Quantum Technology | precision | Partly passes through closed pulses | 36 |
| Multiversal Tech | precision | Leaves a drone that drains the node | 48 |
| Energy Absorption | dimension | Lowers overload; charges next hit | 30 |
| Reality Anchoring | reality | Holds the falling world for 5s | 34 |

## What was tested
| Check | Result |
|---|---|
| Plain Java rule tests (`test/RulesTest.java`): 18 abilities, 153 pairs, no unboosted one-cast seal, range, timing, success/partial/failure thresholds | Passed |
| Perfect-aim casting time for every loadout and crisis (6 nodes, no flight) | All under 240 s; slowest 228 s |
| Compiling against Minecraft and Fabric | **Not done** (download servers blocked) |
| Anything in game | **Not done** |

## In-game checklist
- [ ] Start and win one run with one power
- [ ] Runs with a resonance pair, a conflict pair and a balance pair
- [ ] Let one run fail, and one end partial
- [ ] Stop, reset, replay; flight is removed afterward, also after quitting mid-event
- [ ] Two players: only the controller can stop; both can seal nodes
- [ ] Visibility and reaching nodes in a normal world and an Amplified world
