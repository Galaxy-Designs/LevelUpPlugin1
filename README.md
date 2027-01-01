# LevelUpPlugin 1.1.0 — Paper 26.4.1

This source project targets the Paper 26.4.1 API and Java 25. Paper's current developer instructions specify Java 25 and the Paper API dependency range `[26.4.1.build,)`.

## Important server safety note

Paper 26.4.1 is an ALPHA channel build. Keep a complete backup of your live world, player data, server configuration, and plugins before changing server software or installing experimental plugins. This project has been updated for the API target but has **not** been compiled or runtime-tested in this environment.

## Requirements

- Paper 26.4.1
- Java 25
- Vault
- A Vault-compatible economy provider, such as EssentialsX Economy
- WorldGuard and WorldEdit for region restrictions

## Build with GitHub Actions

Upload the contents of this folder to the root of your GitHub repository. The repository root must contain `.github/`, `src/`, and `pom.xml`.

Open Actions → Build LevelUpPlugin → Run workflow. After a successful run, download the `LevelUpPlugin-JAR-Paper-26.4.1` artifact. The build workflow also checks that `plugin.yml` is present inside the resulting JAR.

## Features

- `/levelup` purchases the next level.
- Starting price defaults to 500; each next purchase multiplies the prior price by 1.5.
- Vault withdraws money from the economy provider (e.g. EssentialsX Economy).
- Level prefix in chat, tab list, and player nametag via scoreboard team prefix.
- WorldGuard region minimum-level checks configured by region ID.
- `/levelup set <player> <level>` and `/levelup reload` for admins.
- Levels persist in `plugins/LevelUpPlugin/levels.yml`.

## Example configuration

```yaml
starting-level: 0
max-level: 0
base-cost: 500.0
cost-multiplier: 1.5
cost-decimal-places: 2

name-prefix: '&7[%level%] '
chat-format: '&7[%level%] &f%player%&7: %message%'

region-min-levels:
  level10_room: 10
  level20_room: 20
```

Vault is only the economy bridge; it does not store balances. EssentialsX Economy (or another Vault-compatible provider) stores the money.


## TAB + PlaceholderAPI integration

Install PlaceholderAPI alongside Vault, EssentialsX, WorldEdit, and WorldGuard.
LevelUpPlugin registers these PlaceholderAPI placeholders when PlaceholderAPI is present:

- `%levelup_level%` — player's numeric level
- `%levelup_tag%` — configured, color-coded level tag

In TAB's `plugins/TAB/groups.yml`, add this to `_DEFAULT_` so the level appears after the name:

```yaml
_DEFAULT_:
  tabsuffix: ' %levelup_tag%'
```

Make sure `tablist-name-formatting.enabled` is `true` in TAB's `config.yml`.
Restart the server after installing/updating the plugins. If the `_DEFAULT_` section
already exists, add only the `tabsuffix` line under it rather than creating a duplicate.


## Version 1.3.1 chat integration

This update preserves the existing LevelUpPlugin features and PlaceholderAPI expansion
(`%levelup_level%` and `%levelup_tag%`). It additionally resolves PlaceholderAPI tokens
inside the configured chat format, including `%luckperms_prefix%`, when PlaceholderAPI
and the LuckPerms expansion are installed.

Example:
```yaml
chat-format: '%luckperms_prefix% %tag% &f%player%&7: %message%'
```


## Version 1.3.2 WorldGuard fix

Region entry checks now compare the actual WorldGuard region IDs at the old and new
locations. A player is denied when they newly enter a configured region whose minimum
level exceeds their level. This handles overlapping regions and regions with equal
minimum levels more reliably. Existing level storage and other integrations are retained.


## TaN nation colour placeholder (v1.3.2 update)

When Towns & Nations 1.0.7 and PlaceholderAPI are installed, LevelUpPlugin also
registers `%levelup_nation_colored_name%`. It returns the online player's current
nation name using TaN's `getColoredName()` value, or an empty string if the
player is offline, has no nation, or TaN is unavailable.

Example TAB scoreboard line:

```yaml
- "&7Nation: %levelup_nation_colored_name%"
```

The placeholder is resolved by PlaceholderAPI; no change to TAB itself is needed.


## Version 1.3.3 custom resource-pack font in chat

The chat renderer now applies an Adventure font key directly to the `%tag%`
component. This lets the LevelUp tag use the same resource-pack font as TAB
without changing the font or styling of the player's name, rank, nation, or
message.

Default configuration:

```yaml
chat-tag-font: 'craftnkill:small'
chat-format: '%luckperms_prefix% %tag% &f%player%&7: %message%'
```

The font key `craftnkill:small` corresponds to the MiniMessage form
`<font:craftnkill:small>...</font>`. The resource pack must provide that font
key and players must have the pack enabled. Set `chat-tag-font: ''` to disable
the custom font for the chat level tag.

All existing LevelUp, Vault, PlaceholderAPI, TAB, Towns & Nations nation-colour,
and WorldGuard behaviour is retained.


## Version 1.3.4 — extensible chat component fonts

The chat renderer now supports independent resource-pack fonts for chat components.
Configure `chat-fonts` using the exact placeholder token used in `chat-format`.
Built-in tokens include `%level%`, `%tag%`, `%player%`, and `%message%`.
Resolvable PlaceholderAPI tokens (such as `%luckperms_prefix%`) can also be added.
The Towns & Nations coloured nation-name component can be configured with
`%tan_player_nation_name%`. Add more token/font mappings without editing Java,
provided the placeholder is supported and appears in `chat-format`.

Example:

```yaml
chat-fonts:
  enabled: true
  '%tag%': 'craftnkill:small'
  '%player%': 'craftnkill:player'
  '%luckperms_prefix%': 'craftnkill:rank'
  '%tan_player_nation_name%': 'craftnkill:nation'
  '%message%': 'minecraft:default'
```

Font keys must exist in the clients' resource pack. Empty or omitted values use
the normal font. The build workflow uploads a ZIP containing the JAR and SHA-256
checksum, rather than uploading a bare executable JAR.
