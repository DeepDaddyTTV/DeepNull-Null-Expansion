# Shear Upgrade

The Shear Upgrade shears the sheep stored in a [DexNull](DexNull) and puts the wool in a DeepNull.

## How It Works

- It runs every 30 seconds and shears up to 16 sheep.
- Only adults are sheared, and their wool grows back in between.
- It is for wool only, so mooshrooms stay as they are.

## Where the Wool Goes

| DexNull | Wool goes to |
| --- | --- |
| Carried | The DeepNulls you carry |
| Docked | DeepNulls in docks next to it, or linked to the same Null Controller |

A DeepNull that already holds that wool is filled first. Without room, it waits.

## Crafting
