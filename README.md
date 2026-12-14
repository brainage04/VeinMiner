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

Operator-only controls are under `/veinminer config`, and changes apply at once:

- `/veinminer config [status]` - shows every setting
- `/veinminer config enabled [status|enable|disable|toggle]` - shows or turns Vein Miner on or off for the whole server
- `/veinminer config reload` - reads `config/vein_miner.json` and `config/vein-miner-players.json` again, keeping the current settings, and leaving the file untouched until a reload succeeds, for a file that cannot be read
- `/veinminer config default_mode [status|while_sneaking|while_not_sneaking|always|never]` - the mode players start with, until they pick their own
- `/veinminer config adjacency [status|faces|faces_edges|faces_edges_corners]` - which neighbouring blocks count as connected, as in Features
- `/veinminer config limit ore|tree|other [status|<blocks>]` - the most blocks one break can mine, counting the block you broke
- `/veinminer config durability cost [status|<points>]` - the durability each extra block costs the tool
- `/veinminer config durability minimum_remaining [status|<points>]` - the durability the tool keeps, so mining stops before it drops below this
- `/veinminer config durability protect_tool [status|enable|disable|toggle]` - when disabled, vein mining carries on even if the tool would break
- `/veinminer config exhaustion [status|<amount>]` - the hunger exhaustion each extra block adds
- `/veinminer config better_ores [status|enable|disable|toggle]` - when enabled, mining an ore also mines its deepslate, normal, and matching raw ore block variants
- `/veinminer config better_trees [status|enable|disable|toggle]` - when enabled, mining a log also mines the same tree's wood and stripped blocks
- `/veinminer config fast_leaf_decay [status|enable|disable|toggle]`
- `/veinminer config fast_leaf_decay multiplier [status|<amount>]` - how many times faster leaves left without a tree decay, from 1 to 1000
- `/veinminer config limit|durability|selection [status]` - shows that group of settings
- `/veinminer config selection blocks allow|deny add|remove <block>` - edits the blocks everyone can vein mine besides the allowed tags (`allow`), or the blocks nobody can vein mine, which win over allowed blocks and tags (`deny`)
- `/veinminer config selection blocks allow|deny list [<page>]`
- `/veinminer config selection blocks allow clear`
- `/veinminer config selection tags allow|deny add|remove <tag-id>`
- `/veinminer config selection tags allow|deny list [<page>]`

Vein Miner also appears in [BrainageLib's `/servermods` help](https://github.com/brainage04/BrainageLib#commands).

## Config

Global config is stored in `config/vein_miner.json`. Each key is named after the command that sets it, with the words joined by underscores:

- **enabled**: `enabled` (default: enabled)
- **default_mode**: `default_mode` (default: `while_sneaking`)
- **adjacency**: `adjacency` (default: `faces_edges_corners`)
- **limit_ore**, **limit_tree**, **limit_other**: `limit ore`, `limit tree`, `limit other` (defaults: 128, 256 and 64)
- **durability_cost**: `durability cost` (default: 1)
- **durability_minimum_remaining**: `durability minimum_remaining` (default: 1)
- **durability_protect_tool**: `durability protect_tool` (default: enabled)
- **exhaustion**: `exhaustion` (default: 0.005)
- **better_ores**: `better_ores` (default: enabled)
- **better_trees**: `better_trees` (default: enabled)
- **fast_leaf_decay**: `fast_leaf_decay` (default: enabled)
- **fast_leaf_decay_multiplier**: `fast_leaf_decay multiplier` (default: 100)
- **selection_blocks_allow**, **selection_blocks_deny**: `selection blocks allow`, `selection blocks deny`
- **selection_tags_allow**, **selection_tags_deny**: `selection tags allow`, `selection tags deny`

A key that is not listed here makes the file fail to load, and the current settings stay in effect. A failed reload keeps the settings in effect. A failed load at startup runs on the defaults, and the file stays untouched so nothing is lost.

A 1.0.1 `vein_miner.json` uses the old camelCase keys and fails to load. Rename it as a backup, start the server so the mod writes a new file, then enter your old settings with `/veinminer config`.

Per-player config, including each player's personal whitelist, is stored in `config/vein-miner-players.json`. Removing a block from the global policy does not erase it from player lists - it just remains inactive unless an operator allows it again.

## Compatibility

When [Telekinesis](https://github.com/brainage04/Telekinesis) is installed, drops and experience from both the original block and every connected block go directly to the breaking player. Inventory overflow is dropped at that player's feet. Vein Miner continues to use normal world drops and experience orbs when Telekinesis is absent.

## Documentation

- [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md)
- [Releases](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/RELEASE.md)
- [Modrinth publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/MODRINTH.md)
- [CurseForge publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/CURSEFORGE.md)
- [Development](docs/DEVELOPMENT.md) - builds and tests
