# Development

This page covers only what differs from [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md).

VeinMiner has no client-side production code.

The server GameTests live in `common/src/gametest`. `fabric/src/gametest` and `neoforge/src/gametest` register them and supply each loader's stand-in for another mod's break listener. Three NeoForge-only tests cover another mod refusing or releasing the original break. The Fabric client GameTest's film (scenes, captions and shots) lives in `fabric/src/recording`: each feature is filmed with it off, then on, the last one a vein mined together with Telekinesis, and the MinecraftModConventions runtime rules judge plain runs as well as recordings. After the film, the client GameTest checks spawn protection on its dedicated server, the only server type that has spawn protection.

`:fabric:test` runs the unit tests. `VeinSearchTest` checks the vein search in `VeinSearch` with examples and jqwik properties: a vein never holds more blocks than its cap, never asks for a block whose 3x3 chunk area is not loaded, and is the whole connected region when the cap leaves room. `:fabric:pitest` runs mutation tests on `VeinSearch` against them. It is not part of `check`, and the report is written to `fabric/build/reports/pitest`.

The `telekinesis` integration GameTest suite (`common/src/telekinesis`, registered by `fabric/src/telekinesis` and `neoforge/src/telekinesis`) mines a vein with [Telekinesis](https://github.com/brainage04/Telekinesis) loaded: the drops and experience go to the miner, nothing stays in the world, and the tool pays VeinMiner's durability cost. With the miner's Telekinesis turned off, the drops land in the world. Telekinesis is built from the commit pinned as `telekinesis_commit` in `gradle.properties` and is loaded in this suite's runs (`:fabric:runTelekinesisGameTest`, `:neoforge:runTelekinesisGameTest` and their production runs, all part of `runAllGameTests`) and in the film, never in the other server GameTests or the release JARs.

BrainageLib's test fixtures (`brainagelib-gametest`) are not on Maven Central. `ci_prepare_siblings` in `gradle.properties` makes CI clone BrainageLib at commit `c98812c7974046f8e0bdb5a1c896675bc939c9f0` beside the checkout, as `../BrainageLib`, and publish it to its local repo. A local build needs the same:

```shell
git clone https://github.com/brainage04/BrainageLib.git ../BrainageLib
git -C ../BrainageLib checkout c98812c7974046f8e0bdb5a1c896675bc939c9f0
../BrainageLib/gradlew -p ../BrainageLib publishAllPublicationsToLocalRepository
```
