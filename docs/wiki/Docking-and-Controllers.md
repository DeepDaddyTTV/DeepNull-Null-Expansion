# Docking and Controllers

Every Null here fits in DeepNull Reforged's [Docking Station](https://deepdaddyttv.github.io/DeepNull-Reforged/Docking-Station/). Right-click the dock to open the Null inside.

## What Each Null Does in a Dock

| Null | In a dock |
| --- | --- |
| [DripNull](DripNull) | You can change into its loadouts and back |
| [DexNull](DexNull) | Its upgrades keep working |
| [DIYNull](DIYNull) | You can add, take and sort tools. Take it out to turn it into one. |
| [DepotNull](DepotNull) | Hoppers and pipes put items in and take them out |
| [DrinkNull](DrinkNull) | Hoppers and pipes put potions in and take them out. It can [brew](Auto-Brew-Upgrade) more. |
| [DeskNull](DeskNull) | Up to Gold, hoppers and pipes put books in and take them out. From Diamond up they only put books in. |
| [DrainNull](DrainNull) | Pipes fill it with liquid XP and take it out |
| [DiscNull](DiscNull) | It plays for everyone nearby. Hoppers and pipes put discs in and take them out. |
| [DraftNull](DraftNull) | You can import, export and change builds. Take it out to place one. |

Shift+right-click a docked Null with one of its [upgrades](Upgrades) to install it.

## Dock Sides and Dock Access

A docked Null's screen has two more tabs, the same as a DeepNull's:

- **Dock Sides** sets what each side of the dock does. A side set to Pull takes things from the block next to it, a side set to Push hands them over, and a blocked side does neither.
- **Dock Access** sets who can use the dock.

The DraftNull has no Dock Sides, because hoppers and pipes have no use for it.

## Working With Other Nulls

Some upgrades of a docked DexNull or DrinkNull use the other Nulls around it. They look in:

- docks that touch its own dock
- docks linked to the same Null Controller

| Upgrade | Takes | Gives |
| --- | --- | --- |
| [Net](Net-Upgrade) | Bait from a DeepNull | |
| [Breeding](Breeding-Upgrade) | Food from a DeepNull | |
| [Milk](Milk-Upgrade) | | Milk to a DampNull |
| [Shear](Shear-Upgrade) | | Wool to a DeepNull |
| [Farm](Farm-Upgrade) | XP from a DrainNull, without energy | Drops to a DeepNull or DepotNull |
| [Duplicator](Duplicator-Upgrade) | XP from a DrainNull, without energy | |
| [Auto-Brew](Auto-Brew-Upgrade) | Bottles and ingredients from a DeepNull, water from a DampNull | |

## From a Null Controller

A dock with one of these Nulls can be linked to a Null Controller like any other, and you can open the Null from the Controller's screen. A **Back** button then takes you back to the Controller.
