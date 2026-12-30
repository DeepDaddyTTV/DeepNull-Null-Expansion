# Liquid XP

Liquid XP is experience as a fluid. 20 mB are 1 XP point, so a bucket holds 50 points.

![Liquid XP flowing and in a basin](images/liquid-xp.png)

## Getting It

It comes out of a [DrainNull](DrainNull): fill a bucket at the tank in its screen, right-click a docked one with a bucket, or connect a pipe to the dock. There is no recipe for it.

## In the World

Place it with a bucket, and pick it up again the same way. It flows, glows, and breaks your fall. Two sources next to each other don't make a third one, so it never multiplies.

A bucket of it in a dispenser is placed too.

## With Other Mods

The DrainNull takes the liquid XP of other mods, at the rate those mods use, so no XP is lost or made.

| Game | Mods share | This one |
| --- | --- | --- |
| NeoForge | 20 mB for each point | The same, so it carries their tag `c:experience`. Machines that take any fluid with that tag take this one |
| Fabric | 10 mB for each point | 20 mB, so it doesn't carry the tag. Other mods would count each point twice |

On Fabric, a **Push** side of the dock gives a tank that refuses Liquid XP the kind it does take, such as Energized Power's. For pipes and buckets, set [`liquid_xp_output`](Configuration#drainnull) to the other mod's fluid.

A [DampNull](https://deepdaddyttv.github.io/DeepNull-Reforged/) and other tanks can hold it like any fluid.
