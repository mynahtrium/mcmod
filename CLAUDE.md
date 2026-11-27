# Direct Combat: context for agents

NeoForge mod for **Minecraft 1.21.1** (NeoForge 21.1.268, ModDevGradle 2.0.149, Java 21, Parchment 2024.11.17). Mod id `directcombat`, package `com.mynahtrium.directcombat`. The owner plans to port it to other versions later. The player-facing feature list is in `README.md`; read that first.

## What the mod does

1. **Mob gear progression.** Humanoid mobs spawn with tools, armor and off-hand items. Gear quality comes from a tier (0–5) built from distance to world spawn, world day count, and the nearest player's advancement count. Creepers and other non-humanoid mobs get nothing.
2. **Directional combat.** In combat stance the mouse drives the arm instead of the camera. Hold LMB to swing the weapon and RMB to move the shield. With a bow, hold both and pull the mouse back to draw.
3. **Mob defence.** Mobs block (raising their shield visibly), parry, counter-attack, and telegraph where their next strike will land. When weapons meet they lock in a **clash**, decided by a mouse-direction QTE.
4. **Shields and armor.** Axes split shields into a Broken Shield plus a Shield Fragment (craft them back together). Some weapons pierce weak armor. Leather armor burns.

## Where things are

| Path | Contents |
|---|---|
| `combat/ServerCombat` | Server combat core: damage-event pipeline (`onIncomingDamage`, `onShieldBlock`), mob block/parry/counter, strike telegraphs, mob guard raising, bow draw (`ArrowLooseEvent`), piercing, leather fire, tick scheduler |
| `combat/Clash` | Clash lock and the QTE (server side): sides, deadlines, outcomes, openings |
| `combat/WeaponProfile` | Item roles, weights, pierce and armor hardness, all read from config |
| `combat/ShieldBreaker` | Turns a shield into a broken shield and drops the fragment |
| `progression/MobGear`, `AdvancementCounter` | Tier rolling and equipping (on `EntityJoinLevelEvent`, once per mob, flagged in persistent data) |
| `config/DCConfig` | Common config: progression, combat, equipment, mob gear, clash |
| `config/DCClientConfig` | Client config: sensitivities, auto stance, box size |
| `config/ItemRules`, `Equipment`, `DefaultGear` | Parse the config item lists into a cached snapshot (rebuilt on `ModConfigEvent`) |
| `client/ClientCombat`, `Arm` | Mouse-to-arm spring physics, swing hit detection, bow draw, arm-state packets |
| `client/ClientClash` | Clash QTE (client side) |
| `client/CombatHud` | Replaces the crosshair: combat box, weapon tip, shield square, bow landing point, telegraphs, QTE |
| `client/CombatView` | Maps between the combat box, screen pixels and world rays; arrow trajectory |
| `client/MobGuardPose` | Raised-shield arm pose for mobs |
| `client/ParryEffects` | Perfect parry: white flash, client-side entity freeze (`ParryPayload`) |
| `mixin/*` | `MouseHandler.turnPlayer` redirect (mouse capture), first-person arm offset, broken-shield walk speed, mob shield pose (after `setupAnim` in `LivingEntityRenderer.render`), illager arm accessor |
| `network/*` | Payloads, registered in `Network` (protocol "1") |

**Key concept: the combat box.** Positions are x and y in [-1, 1], with +x to the player's right and +y up. Weapon tip, shield position, mob strike positions and clash points all use it. Between two players, positions are mirrored on x. 1 box unit equals 30° of mouse movement.

**Trust model.** The client decides when a swing crosses an entity (`MeleeHitPayload`) and reports arm state about 20 times a second (`ArmStatePayload`). The server clamps the values, checks reach, and computes all damage. Damage multiplier = speed × weight ÷ 8, clamped by config.

## Status

- **Branch:** `claude/minecraft-combat-mod-q6r197`. Everything is committed and pushed. There is no PR.
- **Verified:** `./gradlew build` passes, and the dedicated server boots cleanly (rechecked after adding perfect parry; the `[parry]` config section generates). Mob gearing was verified on a live server via RCON summons: tiers scale, creepers are skipped, config pools are used.
- **Not verified in game:** everything client-side (mouse capture, swings, HUD, bow draw, clash QTE, mob shield pose, first-person arm movement), and perfect parry (timing window, time stop, white flash). The owner said they'll do client testing themselves. Don't launch the client unless asked.
- **Needs tuning:** feel constants are untuned guesses:
  - `Arm` stiffness (320/weight) and speed cap
  - `ServerCombat.MIN_SWING_SPEED` (2.5) and `REFERENCE_MOMENTUM` (8)
  - `ClientClash.PUSH_DISTANCE` (0.4)
  - draw rate in `ClientCombat.handleTurn`
  - perfect parry: window 4 ticks, freeze 5 ticks, flash 60 ms + 140 ms fade (`ParryEffects`)
- **Placeholder art:** the textures (`broken_shield.png`, `shield_fragment.png`) are generated 16×16 pixel art.
- **Possible follow-ups (none requested yet):**
  - mob shield/parry chances by mob type
  - the trinket pool in config (still hard-coded in `MobGear.TRINKETS`)
  - armor piece count per tier (hard-coded formula)
  - crossbow mechanics (still vanilla)
  - syncing server equipment config to clients (clients use their local common config for weight feel)

## Working in this repo

- **Build:** `./gradlew build` (needs Java 21, the system default; Gradle fails on Java 25). Decompiled MC+NeoForge sources: `./gradlew createMinecraftArtifacts` writes `build/moddev/artifacts/neoforge-21.1.268-sources.jar`. Unzip it to check signatures before writing mixins or event code.
- **Server testing:** `./gradlew runServer` uses `run/`. It needs `run/eula.txt` (`eula=true`). Gradle does not forward stdin, so enable RCON in `run/server.properties` (`enable-rcon=true`, `rcon.password=…`, `rcon.port=25575`) and send commands with a small Python RCON client. Delete `run/` afterwards; it is gitignored anyway.
- **Client in this container:** Xvfb, Mesa and python-xlib (XTest) are available if a headless client run is ever needed. There is no audio device; the OpenAL error is harmless.
- **Defaults rule:** new tunables go in config, and defaults must keep current behaviour. The owner asked for all offense/defense tools to be configurable.
- **Don't import client classes in common code:** payload handlers reach client code only through lambdas in `Network`.
- **README:** update `README.md` when behaviour changes. Commit messages end with the session's attribution lines.
