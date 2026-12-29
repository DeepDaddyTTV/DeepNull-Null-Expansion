<p align="center">
  <img src="./artwork/null_expansion_logo.png" alt="DeepNull: Null Expansion" width="820">
</p>

<p align="center">
  An optional add-on for <a href="https://github.com/DeepDaddyTTV/DeepNull-Reforged">DeepNull Reforged</a> that adds more Nulls.
</p>

<p align="center">
  <a href="https://deepdaddyttv.github.io/DeepNull-Null-Expansion/"><b>Wiki</b></a> ·
  <a href="https://github.com/DeepDaddyTTV/DeepNull-Null-Expansion/issues"><b>Issues</b></a> ·
  <a href="https://github.com/DeepDaddyTTV/DeepNull-Reforged"><b>DeepNull Reforged</b></a>
</p>

> [!NOTE]
> Null Expansion is in development for Minecraft 1.21.1 on Fabric. Nothing is released yet.

## The Nulls

<table>
  <tr>
    <td align="center" width="33%"><img src="./docs/site/media/nulls/drip-diamond.png" alt="" width="96"><br><a href="./docs/wiki/DripNull.md"><b>DripNull</b></a></td>
    <td align="center" width="33%"><img src="./docs/site/media/nulls/dex-emerald.png" alt="" width="96"><br><a href="./docs/wiki/DexNull.md"><b>DexNull</b></a></td>
    <td align="center" width="33%"><img src="./docs/site/media/nulls/diy-gold.png" alt="" width="96"><br><a href="./docs/wiki/DIYNull.md"><b>DIYNull</b></a></td>
  </tr>
  <tr>
    <td valign="top">Stores up to 9 sets of armor and gear, and swaps your whole outfit at once.</td>
    <td valign="top">Catches mobs and lets them out again. Upgrades net, breed, shear, copy and farm them for you.</td>
    <td valign="top">Holds up to 20 tools and wrenches, and turns into the one that fits the block you pick.</td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="./docs/site/media/nulls/depot-iron.png" alt="" width="96"><br><a href="./docs/wiki/DepotNull.md"><b>DepotNull</b></a></td>
    <td align="center" width="33%"><img src="./docs/site/media/nulls/drink-creative.png" alt="" width="96"><br><a href="./docs/wiki/DrinkNull.md"><b>DrinkNull</b></a></td>
    <td align="center" width="33%"><img src="./docs/site/media/nulls/desk-diamond.png" alt="" width="96"><br><a href="./docs/wiki/DeskNull.md"><b>DeskNull</b></a></td>
  </tr>
  <tr>
    <td valign="top">Stores tools, armor and everything else that doesn't stack in one searchable list.</td>
    <td valign="top">Stores potions. Upgrades drink, throw and brew them for you.</td>
    <td valign="top">Stores enchanted books. From Diamond up it makes new ones with the enchantments you pick.</td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="./docs/site/media/nulls/drain-emerald.png" alt="" width="96"><br><a href="./docs/wiki/DrainNull.md"><b>DrainNull</b></a></td>
    <td align="center" width="33%"><img src="./docs/site/media/nulls/disc-redstone.png" alt="" width="96"><br><a href="./docs/wiki/DiscNull.md"><b>DiscNull</b></a></td>
    <td align="center" width="33%"><img src="./docs/site/media/nulls/draft-diamond.png" alt="" width="96"><br><a href="./docs/wiki/DraftNull.md"><b>DraftNull</b></a></td>
  </tr>
  <tr>
    <td valign="top">Stores XP, collects orbs, and is spent like your own levels while you carry it.</td>
    <td valign="top">Stores music discs and plays them while you walk around, or for everyone nearby in a dock.</td>
    <td valign="top">Stores whole builds, shows them in the world and places them. Reads Building Gadgets codes.</td>
  </tr>
</table>

![A DIYNull, a DexNull and a DripNull in Docking Stations](./docs/wiki/images/nulls-docked.png)

## Works With What You Have

- They fit in the Docking Station and can be opened from a Null Controller.
- Docked Nulls work together: a DexNull sends its drops to a DeepNull, and a DrinkNull brews with what is in one.
- You can color and trim them in the Null Workbench.
- Their screens follow the theme you picked in DeepNull Reforged.

## Requirements

- Minecraft 1.21.1
- Fabric Loader 0.18.5 or newer, and Fabric API
- DeepNull Reforged 5.0.0 or newer, which isn't released yet either

## Building

The add-on compiles against DeepNull Reforged, which is built from source until 5.0.0 is released:

```
./scripts/get-deepnull.sh
./gradlew build
```

`./gradlew runGameTestServer` runs the in-game tests, and `python docs/site/build.py` builds the wiki (it needs `markdown` and `pillow`).

The logo is two Blockbench models, [`logo_deepnull.bbmodel`](./artwork/logo_deepnull.bbmodel) and [`logo_null_expansion.bbmodel`](./artwork/logo_null_expansion.bbmodel).

## License

[MIT](./LICENSE). Use it in modpacks, fork it, credit appreciated.
