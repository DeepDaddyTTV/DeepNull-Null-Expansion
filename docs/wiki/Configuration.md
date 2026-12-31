# Configuration

The settings are in `config/nullexpansion-common.toml`. On a server, the server's file counts.

## Sizes

Every Null with a list or a tank has a `capacity` section with one number for each tier.

| Section | What it sets |
| --- | --- |
| `depot_null.capacity` | Items a DepotNull holds in total |
| `drink_null.capacity` | How many of each potion a DrinkNull holds |
| `desk_null.capacity` | Enchanted books up to Gold, plain books from Diamond |
| `drain_null.capacity` | XP points a DrainNull holds |
| `disc_null.capacity` | How many of each disc a DiscNull holds |
| `draft_null.capacity` | How many builds a DraftNull holds |
| `draft_null.size` | The largest build it takes, empty space included |

Making a number smaller never deletes anything. The Null only takes nothing new until there is room again.

## DexNull

| Setting | What it sets |
| --- | --- |
| `farm_speed` | Mobs a second for the [Farm Upgrade](Farm-Upgrade), one number for each tier from Gold |
| `duplicator_speed` | Copies a second for the [Duplicator Upgrade](Duplicator-Upgrade), one number for each tier from Diamond |
| `cost` | `AUTO` uses energy with an Energy Upgrade and XP without one. `ENERGY` and `XP` always use that one. |
| `farm_energy`, `farm_xp` | The cost of each farmed mob |
| `duplicator_energy`, `duplicator_xp` | The cost of each copy |
| `gold_energy` | How much FE a Gold DexNull holds |
| `beheading` | How much more often heads drop with the [Beheading Upgrade](Beheading-Upgrade). 0.3 is 30%. |
| `beheading_head_chance` | The chance for the head of a Zombie, Skeleton, Creeper or Piglin |

## DrinkNull

`brew_ticks` is how long the [Auto-Brew Upgrade](Auto-Brew-Upgrade) takes for one step, for Diamond, Emerald and Creative. A Brewing Stand takes 400 ticks.

## DepotNull

- `accept` lists items every DepotNull takes on top of the usual ones.
- `block` lists items no DepotNull takes. It wins over `accept` and over a Filter Upgrade.

Both take item IDs and tags, such as `"minecraft:ender_pearl"` or `"#minecraft:boats"`.

## DeskNull

`cost` is the XP price of a level I enchantment on a new book. Level II costs 4 times that, level III costs 9 times, and so on. Enchantments that are dearer in an anvil cost up to 4 times more. Set it to 0 to make books free.

## DrainNull

`liquid_xp` lists the fluids it takes as XP. The default, `"#c:experience"`, is the tag that mods share for them. A point is 20 mB of those on NeoForge and 10 mB on Fabric. Its own [Liquid XP](Liquid-XP) always goes in.

`liquid_xp_output` is the fluid it gives out, into buckets and pipes, and shows in its tank. Set it to another mod's liquid XP to have one kind in a modpack, such as `"othermod:liquid_xp"`. The DrainNull always takes this fluid too. When the game has no fluid with that ID, it gives out its own Liquid XP again, and the stored XP stays as it is.

`liquid_xp_rates` is for fluids that hold another amount of XP. Each entry is a fluid ID or a tag, `=`, and the mB for one point:

- `"othermod:liquid_xp=10"` makes a bucket of that fluid 100 points.
- `"#othermod:xp=25"` makes a bucket of every fluid with that tag 40 points.

The first entry that fits counts. Without one, a fluid is 20 mB for each point, and on Fabric 10 mB when it has the tag `c:experience`. The amount has to divide 20,000 evenly, such as 1, 5, 8, 10, 25, 40 or 50, so that a bucket loses nothing.

Energized Power has the usual rate of each loader. If you change that in its config, add an entry for `energizedpower:liquid_xp` here.

| Default entry | Why |
| --- | --- |
| `"cofh_core:experience=25"` on NeoForge | CoFH Core's fluid is 25 mB for each point |

## DraftNull

`speed` is how many blocks it places in a tick. The default is 256.

The block tag `nullexpansion:draft_null_ignored` lists blocks that are never copied or placed.

## Recipes

Every recipe is a normal data pack recipe under `nullexpansion`, so a data pack can change or remove it. The ones for the Null Workbench are in `nullexpansion:null_workbench/`.
