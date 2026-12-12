# Vein Miner

Vein Miner is a server-side Fabric and NeoForge mod for Minecraft 26.3 that mines connected ore and tree blocks when a player breaks a block.

## Features

- Global and per-player block and block category matching (`#vein_miner:ores` and `#vein_miner:trees`) - those tags include `#c:ores`, `#c:storage_blocks/raw_iron`, `#c:storage_blocks/raw_copper`, and `#minecraft:logs`
- Works with directly adjacent faces (6), faces + edges (18), or faces + edges + corners (3x3 - 26)
- Groups normal + deepslate + raw ore variants and log + wood variants
- Durability and exhaustion costs
- Fast leaf decay
- Accounts for spawn protection, world border, unloaded chunks and statistics correctly

## Requirements

- Minecraft 26.3
- Java 25+
- [Fabric Loader](https://fabricmc.net/use/) 0.19.5+ with [Fabric API](https://modrinth.com/mod/fabric-api) ([download the latest release](https://modrinth.com/mod/fabric-api/versions)), or [NeoForge](https://neoforged.net/) 26.3.0.99+
- [BrainageLib](https://github.com/brainage04/BrainageLib) 2.0.0+ and below 3.0.0 ([download the latest release](https://github.com/brainage04/BrainageLib/releases/latest))

## Commands

### Player commands

- `/veinminer [help | status | toggle | enable | disable]` - without an argument or with `status`, shows global and personal state plus relevant help
- `/veinminer mode while_sneaking | while_not_sneaking | always | never` (default: `while_sneaking`)
- `/veinminer whitelist` - shows whether your personal whitelist is on and how many blocks it holds, and while it is on Vein Miner mines only the blocks on it for you
- `/veinminer whitelist enable | disable | clear | list [<page>]`
- `/veinminer whitelist add | remove <block>`

Adding the first personal block enables the personal whitelist filter. Clearing it leaves an empty filter enabled, which intentionally prevents all vein mining until the player disables the filter or adds another allowed block.

### Operator commands

Operator-only controls are under `/veinminer admin`:

- `/veinminer admin [enable | disable | toggle | reload]` - without an argument, shows the server settings, and `reload` reads the config file again
- `/veinminer admin default_mode while_sneaking | while_not_sneaking | always | never` - the mode players start with, until they pick their own
- `/veinminer admin adjacency faces | faces_edges | faces_edges_corners` - which neighbouring blocks count as connected, as in Features (default: `faces_edges_corners`)
- `/veinminer admin limit ore | tree | other <blocks>` - the most blocks one break can mine, counting the block you broke (defaults: 128, 256 and 64)
- `/veinminer admin durability cost <points>` - the durability each extra block costs the tool (default: 1)
- `/veinminer admin durability minimum_remaining <points>` - the durability the tool keeps, so mining stops before it drops below this (default: 1)
- `/veinminer admin durability protect_tool enable | disable` - when disabled, vein mining carries on even if the tool would break
- `/veinminer admin exhaustion <amount>` - the hunger exhaustion each extra block adds (default: 0.005)
- `/veinminer admin better_ores enable | disable` - when enabled, mining an ore also mines its deepslate, normal, and matching raw ore block variants
- `/veinminer admin better_trees enable | disable` - when enabled, mining a log also mines the same tree's wood and stripped blocks
- `/veinminer admin fast_leaf_decay enable | disable`
- `/veinminer admin fast_leaf_decay multiplier <amount>` - how many times faster leaves left without a tree decay, from 1 to 1000 (default: 100)
- `/veinminer admin selection blocks allow add | remove <block>` - edits the blocks everyone can vein mine, besides the allowed tags
- `/veinminer admin selection blocks deny add | remove <block>` - edits the blocks nobody can vein mine, which win over allowed blocks and tags
- `/veinminer admin selection blocks allow | deny list [<page>]`
- `/veinminer admin selection blocks allow clear`
- `/veinminer admin selection tags allow | deny add | remove <tag-id>`
- `/veinminer admin selection tags allow | deny list [<page>]`

Vein Miner also uses BrainageLib's `/servermods` commands, listed in [BrainageLib's README](https://github.com/brainage04/BrainageLib#commands).

## Config

Global config is stored in `config/vein_miner.json`.

Per-player config is stored per world in `<world>/vein-miner-players.json`. Removing a block from the global policy does not erase it from player lists - it just remains inactive unless an operator allows it again.

## Compatibility

When [Telekinesis](https://github.com/brainage04/Telekinesis) is installed, drops and experience from both the original block and every connected block go directly to the breaking player. Inventory overflow is dropped at that player's feet. Vein Miner continues to use normal world drops and experience orbs when Telekinesis is absent.

## Documentation

- [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md)
- [Releases](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/RELEASE.md)
- [Modrinth publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/MODRINTH.md)
- [CurseForge publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/CURSEFORGE.md)
- [Development](docs/DEVELOPMENT.md) - builds and tests
