# Direct Combat

A NeoForge mod for Minecraft **1.21.1**. You fight by moving your arm with the mouse. Mobs carry gear that improves the further you travel, the more days pass and the more advancements you earn.

## Building

```
./gradlew build          # jar in build/libs/
./gradlew runClient      # dev client
./gradlew runServer      # dev server
```

Requires Java 21. The mod must be installed on both client and server.

## Combat

**Combat stance** turns on by itself while you hold a sword, axe, trident, mace or bow. Press **R** (rebindable) to toggle it by hand for anything else. While in stance, left click no longer breaks blocks.

The crosshair becomes a square **combat box**. Holding a button hands the mouse over to that arm, and the camera stops turning:

| Input | What it does |
|---|---|
| Hold **LMB** + move mouse | Moves your weapon. The red/white cross is the weapon tip. Sweep it across a mob fast enough and it hits. |
| Hold **RMB** with a shield + move mouse | Moves your shield. The blue square is the area it covers. |
| Hold **both** | Swings both. They keep to their own sides: shield on the left, weapon on the right. |
| Bow: hold **RMB + LMB**, pull mouse **back** | Draws the string. Moving sideways still aims. Once fully drawn, the mouse aims normally. Release either button to shoot. The crosshair shows where the arrow will land. |

- **Weight and physics.** The item follows your mouse on a spring. Heavy items (axe, mace, netherite) lag, overshoot and hit harder at the same speed. Damage scales with momentum (speed × weight), from 0.3× for a weak swing to 1.75× for a hard one. The vanilla attack cooldown still applies.
- **Mobs defend.** Geared mobs with a shield can block hits from the front. When they do, they visibly raise the shield and keep it up for a moment (about 0.8 s). While it's up it stops anything from the front, so wait it out, hit from the side, or split it with an axe. Mobs with a weapon can parry. Both get better at higher tiers, and also when you repeat the same swing direction on the same mob. A blocked or parried hit bounces your weapon back, and the mob counter-attacks soon after.
- **Strike telegraphs.** A red diamond in the combat box shows where a mob's next strike will land. Orange means a counter-attack. Hold your shield over it to block, or sweep your weapon through it to parry.
- **Clashes.** Weapons that meet lock together and start a quick-time event. That happens when:
  - your swing lands where a mob's strike is coming from;
  - you hold your weapon still in the path of a strike (sweeping it through fast is a parry instead);
  - a mob's parry catches your blade (sometimes);
  - two players' weapons meet.

  An arrow appears in the combat box. Push the mouse that way before the timer runs out, while your opponent shoves your weapon back. Pushing the wrong way fails. Higher-tier mobs mean more pushes (up to 3) and less time, and heavier enemy weapons push back harder. Neither fighter can hurt the other while locked.
  - **Win:** the opponent is staggered and you get an opening. Your next hit within 2 seconds deals 1.5× and can't be blocked or parried. A flawless win can knock the weapon out of a mob's hand.
  - **Lose:** you're thrown back and the mob counter-attacks.
  - **PvP:** both players get their own arrows, and the first to finish wins.
- **Perfect parry.** Raise your shield, or press LMB with your weapon in the strike's path, within 0.2 s of a hit landing (the window is `[parry] windowTicks`). The hit does nothing and costs no durability. The attacker is thrown back and slowed, and you get the same opening as a clash win. Time also stops for 0.25 s for every mob, arrow and item within 30 blocks, and everyone nearby sees a white flash. Players are never frozen. A shield perfect parry also stops arrows. This is separate from the ordinary sweep parry.
- **Shields block directionally.** A block only works if the incoming strike falls inside the shield's square.
- **Axes split shields.** A hard axe hit (players) or an unlucky one (mobs, 30%) splits a shield. It becomes a **Broken Shield**, a **Shield Fragment** drops on the ground, and 25% of the hit gets through. A broken shield split again is destroyed.
- **Broken shields** cover less area, move faster and slow you down less while blocking. Each block knocks you back a little. Put one in a crafting grid with a Shield Fragment to get a full shield back, with its banner and enchantments kept.
- **Armor piercing.** Pickaxes, tridents and crossbow bolts go through leather, gold and chainmail. Swords and axes go through leather and gold.
- **Leather burns.** Fire damage can set leather pieces smoldering, which keeps you burning and wears the leather down. Standing in or next to fire, lava, magma or a lit campfire can ignite it.

## Mob gear progression

Zombies (and their variants), skeletons (and theirs), piglins, vindicators, pillagers and vexes all spawn with tools, armor and off-hand items. Creepers and other non-humanoid mobs are left alone. Each mob gets a tier:

```
tier ≈ distance from spawn / 1500  +  days / 30  +  nearest player's advancements / 20
```

The score is then randomised, and it is capped at 5. Tiers run 0 wood/leather, 1 stone/chain/gold, 2 iron, 3 iron/diamond, 4 diamond, 5 netherite. Higher tiers also bring more armor pieces, enchantments and better off-hand loot. A nether block counts as 8 overworld blocks. Gear only ever upgrades what a mob spawned with. Mobs from world generation and older saves are geared once, the first time they load.

Data-pack tags:
- `directcombat:geared` adds entity types.
- `directcombat:no_gear` excludes entity types.

## Configuration

- `config/directcombat-common.toml`:
  - `[progression]`, `[combat]`, `[clash]`, `[parry]`: tier rates, drop chances, shield coverage, block/parry chances, the axe-split threshold, swing damage, clash timing, perfect parry window, stun, time-stop radius and length.
  - `[equipment]`: every offense and defense tool. This covers what counts as a melee weapon, clash tool, bow, shield, broken shield or shield splitter, plus item weights, material weight multipliers, pierce levels, armor hardness and which armor burns. Entries can be an item id (`minecraft:iron_sword`), a tag (`#minecraft:axes`) or a pattern (`minecraft:netherite_*`). In `entry=value` lists, the first match wins.
  - `[mobGear]`: weapon and armor pools for each tier (`item=weight`, with armor given as a set prefix like `minecraft:iron`), shield items and chances, skeleton melee and drowned trident chances, axe-only/sword-only mobs, and enchant chances. Which mobs can carry shields is the `directcombat:shield_users` entity tag.
- `config/directcombat-client.toml`: arm and draw sensitivity, auto stance, combat box size, telegraphs on/off, parry flash on/off.

## Code layout

| Path | Contents |
|---|---|
| `combat/Clash` | Weapon locks and the clash QTE (server side) |
| `combat/ServerCombat` | Damage, blocks, parries, counters, shield coverage, axe splitting, bow draw, piercing, burning leather |
| `combat/WeaponProfile` | Item weight, pierce level, armor hardness |
| `progression/MobGear` | Tier calculation and equipment tables |
| `client/ClientCombat`, `client/Arm` | Mouse-driven arm physics and swing hit detection |
| `client/ClientClash` | Clash QTE input (client side) |
| `client/CombatHud` | Crosshair replacement |
| `client/ParryEffects` | Perfect parry flash and client-side time stop |
| `client/MobGuardPose` | Raised-shield arm pose for mobs |
| `mixin/` | Mouse capture, first-person arm offset, broken-shield walk speed, mob shield pose |
