# DraftNull

The DraftNull stores whole builds. It shows one in the world where you want it, and then places it from your own blocks. It also reads and writes Building Gadgets codes.

![The DraftNull screen](images/draftnull-screen.png)

## Size by Tier

| Tier | Builds | Largest build | For example |
| --- | ---: | ---: | --- |
| Redstone | 8 | 512 | 8 x 8 x 8 |
| Lapis | 12 | 4,096 | 16 x 16 x 16 |
| Iron | 16 | 13,824 | 24 x 24 x 24 |
| Gold | 32 | 32,768 | 32 x 32 x 32 |
| Diamond | 64 | 64,000 | 40 x 40 x 40 |
| Emerald | 128 | 100,000 | 46 x 46 x 46 |
| Creative | 128 | 100,000 | 46 x 46 x 46 |

The size is width times height times depth, empty space included. Long and thin builds are fine too, as long as no side is over 500 blocks.

## Getting Builds In

- **Import** stores the build from a [Blueprint](Blueprint) in the In slot. The Blueprint comes back as paper in the Out slot.
- **Paste code** stores a build from a Building Gadgets code you copied. Codes from Minecraft 1.12 up to today work.

## Getting Builds Out

- Put paper in the In slot, and a Blueprint of the selected build comes out. The build stays in the DraftNull.
- **Copy code** copies the build as a Building Gadgets code, to share it with others.

## Placing a Build

Pick a build and click **Place**. You then see it in the world, and it follows your crosshair.

![A cottage in the preview, with a box around it](images/draftnull-preview.png)

- **Right-click** places it.
- **Shift+right-click** opens the DraftNull.
- **Shift+Scroll** shows the next build.
- **Hold G** opens the menu.

The blocks come from your inventory and from the DeepNulls you carry. In Creative they are free. If you don't have enough, the DraftNull places what it can. Get the rest and right-click again to finish.

Blocks in the world are never replaced, apart from grass and the like. The ones in the way of the build are red.

## The Menu

The menu stays open for as long as you hold G. You can pick another key in Minecraft's controls. While you hold a DraftNull, that key only opens this menu, even if another mod uses the same key. Without a DraftNull in your hand, the other mod's key works as usual.

![The menu over an anchored build](images/draftnull-menu.png)

- **Anchor** fixes the build where it is, so you can walk around it. Its box turns green.
- **Rotate** and **Mirror** turn it.
- **Move** shifts an anchored build along the red, green or blue arrow. Hold Shift to move it 5 blocks at a time.
- **Stop placing** hides it. Pressing G shows it again.

## Swapping Blocks

From Diamond up, **Swap blocks** turns every block of one kind into another. Pick the old block on the left and the new one on the right.

![Swapping the blocks of a missing mod](images/draftnull-swap.png)

Blocks from a mod you don't have are red and come first. Until you swap them, they are left out when you place the build.

## What Is Copied

Only the blocks. What is inside a chest or written on a sign isn't, and neither are liquids or blocks that can't be broken. Crops are placed freshly planted, and farmland is placed as dirt. Kelp and seagrass only go in water that is already there. Tall seagrass costs 2 seagrass, and tall kelp and long vines cost one item for each block.

Doors, trapdoors and gates that were open because of a lever or redstone outside the copied area are placed closed. The preview shows them that way too.

## Crafting
