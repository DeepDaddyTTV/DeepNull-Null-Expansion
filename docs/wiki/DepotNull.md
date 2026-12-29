# DepotNull

The DepotNull stores the things that don't stack: tools, armor, weapons, buckets, saddles and so on. Equal items share one place with a count.

![The DepotNull screen](images/depotnull-screen.png)

## Items by Tier

| Tier | Items in total |
| --- | ---: |
| Redstone | 64 |
| Lapis | 128 |
| Iron | 256 |
| Gold | 512 |
| Diamond | 1,024 |
| Emerald | 4,096 |
| Creative | 4,096 |

## Storing and Taking

Right-click with the DepotNull to open it.

- Shift-click your own items to store them.
- Click an item in the list to pick it up, or Shift-click it to send it to your inventory.
- Search by name, enchantment or anything else in the tooltip.
- The tabs show only tools, weapons, armor or the rest, and the sort button orders the list by type, durability or enchantment.

## What It Takes

It takes everything that doesn't stack, with a few exceptions:

- Books and potions stay out. They have the [DeskNull](DeskNull) and the [DrinkNull](DrinkNull).
- Nulls, shulker boxes and filled containers never go in.

Pack makers can change what every DepotNull takes. See [Configuration](Configuration#depotnull).

## Upgrades

| Upgrade | From | What it does |
| --- | --- | --- |
| Filter | Iron | Adds a list of 9 items it also takes, and one of 9 it leaves out |
| Fuzzy | Redstone | Adds a list of 9 items whose worn copies it destroys |
| [Ender](Ender-Upgrade) | Redstone | Shares its items with another DepotNull |

Filter and Fuzzy are the upgrades from DeepNull Reforged. Set their lists with the **Configure Filter** button on the Upgrades page. Click a slot there with an item, which isn't used up.

![The DepotNull's three lists](images/depotnull-filter.png)

Fuzzy is made for mob farms, where most bows and armor come in worn. It only destroys an item that:

- is on the list
- is worn, but not enchanted, named or trimmed
- comes in through a hopper or pipe
- is already stored at least once

## Crafting
