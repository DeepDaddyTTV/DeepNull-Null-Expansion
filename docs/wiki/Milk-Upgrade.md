# Milk Upgrade

The Milk Upgrade milks the animals stored in a [DexNull](DexNull) and puts the milk in a DampNull.

## How It Works

- It runs every 10 seconds and takes up to 8 buckets.
- Only adults give milk, and each one gives up to a bucket each time.
- Animals from other mods that give a different fluid work too, with one bucket of that fluid each time.

## Where the Milk Goes

| DexNull | Milk goes to |
| --- | --- |
| Carried | The DampNulls you carry |
| Docked | DampNulls in docks next to it, or linked to the same Null Controller |

A DampNull that already holds the fluid is filled first. Without room, it waits.

## Crafting
