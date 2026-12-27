# Machine bug hunt

Short report of the machine packages (`vault`, `order`, `controller`, `forge`, `gear`, and the
read-only `tier` review). Only defects with a failing-then-passing test are listed as fixed;
unproven worries are under "Suspicions". `tier/` and the shared language files were reserved by
`upgrades-recipes` and were not edited.

## Fixed bugs

| Severity | Defect | Repair and test |
|---|---|---|
| High | Filled Item/Fluid/Energy Storage block items stacked to 64 normal item stacks. Two identical filled block items could merge and be placed repeatedly, duplicating the saved store (and their NBT contents could be lost on splitting). | `ItemVaultStorage` now sets max stack size 1. `VaultItemStackLimitTest.everyStorageBlockItemStacksOnlyToOne`. |
| High | Breaking a Storage block with a player dropped an empty block item and destroyed the contents: Forge 1.7.10 removes the block and its tile entity before `harvestBlock`/`getDrops`. | `BlockVaultStorage.removedByPlayer` takes the drop while the tile still exists (creative-empty still drops nothing); `harvestBlock` is a no-op so it cannot drop twice. `VaultBlockDropsTest.breakingByPlayerDropsTheStoredContentsOnce`. |
| Medium | Creative pick-block on a filled Storage block returned a plain empty block item instead of the item carrying the store. | `BlockVaultStorage.getPickBlock` returns the first `VaultStorage.dropStacks` item when non-empty. `VaultPickBlockTest.pickBlockKeepsTheStore`. |
| High | Clicking Max while a Confirm was waiting for a plan left `confirmWhenReady` set; when the max answer and the new plan arrived, the dialog ordered the max amount without the user pressing Confirm. | `OrderDialogModel.pressButton("max")` clears `confirmWhenReady`. `OrderDialogModelTest.clickingMaxCancelsAPendingConfirmInsteadOfOrderingTheNewAmount`. |
| High | After a failed Max request, `canConfirm()` was false but `confirm()`/Enter still accepted the old plan or armed auto-confirm and ordered the old amount. | `OrderDialogModel.confirm()` refuses while `maxErrorKey != null` or `previewAmount() <= 0`. `OrderDialogModelTest.failedMaxDisablesConfirmEvenWhenTheOldPlanStillFits`. |
| High | Controller action packets at far or unloaded coordinates called `world.getTileEntity` first, allowing a crafted packet to force a chunk/tile lookup; packet length was unbounded and trailing bytes were accepted. | `ControllerActionMessage` validates shape/length/trailing bytes and the handler checks loaded/block-exists and 64-block reach before `getTileEntity`. `ControllerActionMessageTest.farOrUnloadedActionsNeverAskForATileEntity`. |
| High | When `storage.give` refused a stone after a refused upgrade swap, `UpgradeRun` only set `giveBackFailed` and dropped the stone; nothing retried or saved it. A network that later accepted the stone never got it back, and reload/restart lost it. | `UpgradeRun` keeps pending returns in `giveBacks`, retries them on every run tick (also after the run ends), saves/loads them under NBT `GiveBacks`; the controller keeps billing while returns are pending. `UpgradeRunTest.refusedStoneIsRetriedUntilStorageTakesItBackAndSurvivesSave`. |
| High | Ember autosmelt in `GearEvents.onHarvestDrops` did not require enough energy for the smelt check and built/committed transformed drops before confirming payment; large results (`result.count * drop.count`) were also written into one over-sized stack, truncating the count. | The handler checks `hasEnergy(FE_SMELT)`, keeps a separate processed list until `StellarGear.use` succeeds, guards null results, and splits output into legal max-stack chunks. `GearHarvestDropsTest.autosmeltDoesNothingWithoutEnoughEnergy` and `autosmeltSplitsLargeOutputsInsteadOfCuttingThem`. |
| High | After logout, a stale terminal container still passed `openTerminal`; async order and plan completion callbacks also ignored that the player had disconnected, so a completed order could execute/deliver into a detached inventory. | `OrderValidation.openTerminal` requires a live `playerNetServerHandler`; `OrderServer` plan and order `Done` callbacks check `isOnline(player)` before sending/executing. `OrderOfflineValidationTest.offlinePlayerWithStaleTerminalWindowIsRejected` (entry validation; the completion guard is a companion check). |
| Medium | Replacing a Star Anvil or Star Forge block with another tile left the old container interactable because `canInteractWith` only checked the block type; the old container could write into a detached tile. `TileEntityStarForge.isUseableByPlayer` had the same weakness. | Both containers now also require `world.getTileEntity(pos) == tile`; `TileEntityStarForge.isUseableByPlayer` checks tile identity. `ForgeStaleContainerTest.replacingTheTileClosesTheOldContainer`. |
| Low | `TileEntityStarAnvil.getStackInSlotOnClosing` and `TileEntityStarForge.getStackInSlotOnClosing` removed a stack without `markDirty`, so a save could miss the removal. | Both mark dirty when they actually remove a stack. `ForgeStaleContainerTest.removingAStackOnCloseMarksTheTileForSaving`. |
| Medium | `ForgeActionMessage` trusted any open `ContainerStarAnvil` matching the coordinates, even if its block/tile was replaced, and a truncated packet threw `IndexOutOfBoundsException` in `fromBytes`. | The message validates exactly 20 bytes and catches malformed reads; the handler validates side/context and requires `container.canInteractWith(player)` before `handleAction`. `ForgeActionMessageTest.truncatedPacketsDoNotThrow` and `staleAnvilWindowCannotApplyActions`. |

## Verification and mutation checks

- Targeted tests were run after every repair (see commit history).
- Mutation checks: each repair was temporarily broken and the new tests were run. All 14 new
  test methods failed against the broken code: the combined run had 13 failures in 36 tests
  (the 22 pre-existing tests in those classes passed), and the isolated
  `ControllerActionMessageTest` mutation failed its single test. The production tree was then
  restored with `git checkout --` before the final build.
- Final command in `versions/1.7.10`: `./gradlew spotlessApply build --console=plain` succeeded.
  Parsed `build/test-results/test/*.xml`: **164 suites, 826 tests, 0 failures, 0 errors,
  0 skipped**.
- `python scripts/agents.py conflicts`: `main` and `hunt-machines` have no conflict; the
  command still exits 1 because unrelated open tasks (`processing-block`, `more-terminals`,
  `transfer-finish`) conflict with `main` in their own reserved/joined files.
- `python scripts/agents.py check`: reports the reserved `tier/`, `SccPort.java`, language and
  `upgrades-recipes` files as changed against `main`; those changes come from earlier commits
  already in this branch history (the branch is 110 commits ahead of `main`), not from this
  task's 13 commits (12 code commits plus this report). `git diff --name-only 04f0457..HEAD`
  contains only files under `vault`, `order`, `controller`, `forge`, `gear`, and
  `docs/research/hunt-machines.md`, with no reserved paths.

## Attacked without a finding

- Vault storage: item/fluid/energy store conservation and random tests, NBT round-trips,
  split/place chains, capacity/flow rules, energy bridge, drain and pick/place handling,
  explosion drops through `getDrops`; existing tests pass after the fixes above.
- Orders: plan/result/recent/craftable codecs (magic, version, varint/varlong, trailing bytes,
  size limits), rate limiter rollover, recent order ordering/caps/dedupe, planner/max planner
  with tools/fluids/cycles, executor conservation, delivery and worker drain; no additional
  proven failure.
- Controller: config parsing/commands, energy reserve/transfer, controller election and
  network join, upgrade plans/stones/target logic, NBT round-trips and packet action bounds;
  no additional proven failure.
- Forge: recipe ingredients/Ore Dictionary/registry fallbacks, Star Forge structure/energy/
  charge/abort/events/NBT/slot automation/drain, Star Anvil upgrade/resonance/module rules and
  NBT, material metadata/rarities/tooltips/language/textures, power scan/controller draw; no
  additional proven failure.
- Gear: tier/effect/module tables and recipes, language/textures, area/vein/hit-face/mining
  filters, module budget/load/cap/install/remove, Exo hull math and protection, core heat/solar/
  night vision/fall, blade attribute/reach/hit cost, bow draw/power and ability energy checks;
  no additional proven failure beyond autosmelt.
- Tier: read only under the `upgrades-recipes` reservation; no files changed or behavior claims.

## Suspicions (not proven, no code changed)

- `BlockVaultStorage.getPickBlock` returns only the first `dropStacks` item. If a very large
  item/fluid store splits into several compressed-NBT block items, a creative pick-block copy
  carries only the first part; the single-`ItemStack` pick-block API cannot return the rest.
- Direct `world.setBlockToAir` or another mod removing a Storage block without going through
  Forge's player-break/explosion/drop hooks still bypasses the stored-content drop; vanilla
  survival break and explosion paths are covered.
- The new `OrderServer` completion-callback `isOnline` guard is not directly covered by an
  integration test (it needs a ready `RecipePreparer` and a live network fixture); the offline
  request entry check is covered by `OrderOfflineValidationTest`.
- Order request/recent packets and controller actions have no per-player rate limit (only plan
  requests have `PLAN_LIMIT`); floods are bounded by network queue memory, not measured.
- `ControllerConfig.requireController`, `orderTimeout` and `orderTimeoutMax` are parsed,
  commanded and saved, but no runtime caller reads them; this is a feature gap, not a proven
  crash/duplication.
- `GearEvents` Red Harvest runtime only heals on kill; Looting +1 remains an exposed helper
  (`GearModules.looting`) because 1.7.10 has no dynamic enchantment hook, matching the
  documented port limitation. Flight/wings/event horizon/plasma arc/gravity/time-stop shield
  effects remain study-only in this package (the separate `gear-effects` task owns those).
- `ForgeLang`/`GearLang` load from package-private resource domains through
  `LanguageRegistry`; the missing shared keys for container names (`container.star_forge`,
  `container.star_anvil`) are not referenced by the GUI titles (which use dedicated keys), so
  no user-visible missing text was proven.
- `TileEntityStarForge` NBT does not persist the plasma-bolt `boltHits` set or gravity
  `pulsed` flag; a chunk unload/reload can reset pierce/pulse state for an in-flight arrow.
