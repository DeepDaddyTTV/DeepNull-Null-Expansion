# DeepNull: Null Expansion

An optional add-on for [DeepNull Reforged](https://github.com/DeepDaddyTTV/DeepNull-Reforged) that adds more Nulls. It needs DeepNull Reforged 5.0.0 or newer.

In development, nothing is released yet:

- **DripNull** stores armor and gear loadouts and swaps between them.
- **DexNull** captures mobs and releases them again.
- **DIYNull** holds tools and wrenches and turns into the one that fits the block you pick.

## Building

The add-on compiles against DeepNull Reforged, which is built from source until 5.0.0 is released:

```
./scripts/get-deepnull.sh
./gradlew build
```

`./gradlew runGameTestServer` runs the in-game tests.
