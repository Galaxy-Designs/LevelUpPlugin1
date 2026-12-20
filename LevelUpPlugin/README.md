# LevelUpPlugin

A Paper 1.21.4 plugin that lets players buy levels with the server's Vault economy, displays `[level]` in chat, the tab list, and above players' heads, and enforces minimum levels for WorldGuard regions.

## Requirements

- Paper 1.21.4
- Java 21
- Vault
- A Vault-compatible economy provider (for example EssentialsX Economy)
- WorldGuard 7.x (and its required WorldEdit dependency)

Vault is the economy API/bridge; it does not store balances itself. Install an economy provider such as EssentialsX with its economy module enabled. The plugin withdraws from the player's existing balance through Vault.

## Build

From this directory, run:

```bash
mvn clean package
```

The jar will be created in `target/LevelUpPlugin-1.0.0.jar`. Put it in the server's `plugins` folder alongside Vault, WorldGuard, WorldEdit, and your economy provider, then restart.

## Player commands

- `/levelup` — purchase the next level.

## Admin commands

- `/levelup set <player> <level>` — set a player's level.
- `/levelup reload` — reload `config.yml` and refresh online name prefixes.

Permissions:

- `levelup.use` (default: true)
- `levelup.admin` (default: op)
- `levelup.bypass` (default: op) — bypasses WorldGuard minimum-level checks.

## Configuration

```yaml
starting-level: 0
max-level: 0 # 0 = unlimited
base-cost: 500.0
cost-multiplier: 1.5
cost-decimal-places: 2

name-prefix: '&7[%level%] '
chat-format: '&7[%level%] &f%player%&7: %message%'

region-min-levels:
  level10_room: 10
  level20_room: 20
  level30_room: 30
```

The price for the next level is `base-cost * cost-multiplier ^ current-level`, rounded to `cost-decimal-places`. With the defaults, level 1 costs 500, level 2 costs 750, level 3 costs 1125, and so on. The amount is checked and withdrawn through Vault only after a successful balance check.

`name-prefix` controls the scoreboard-team prefix used for the tab list and overhead name. `chat-format` controls chat and supports `%level%`, `%player%`, and `%message%`. Formatting codes use `&` (for example `&7` for gray).

For WorldGuard restrictions, create regions using WorldGuard as usual, then add each region ID under `region-min-levels`. Region IDs are case-sensitive. If regions overlap, the highest configured minimum level applies. Players below the requirement are prevented from moving into the region and receive the configured denial message. Players with `levelup.bypass` bypass this restriction.

## Notes

- Player levels are stored in `plugins/LevelUpPlugin/levels.yml` by UUID.
- New players use `starting-level`; existing stored levels are retained.
- The scoreboard-team prefix is used for both tab and overhead name display. Other plugins that also manage scoreboard teams or chat formatting may need compatible configuration to avoid conflicts.
