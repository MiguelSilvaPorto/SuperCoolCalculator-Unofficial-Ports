# Lessons for the next versions

Faults that only showed up while playing the 1.7.10 port in a large modpack. Read this before starting the port to
another Minecraft version, and check every row there: the code will differ, but the reason usually stays. Add a row
whenever a fault found in play is fixed.

"Test" names the 1.7.10 test to carry over. "Not covered" means that only play has shown it so far.

## Crashes

| What the player saw | Reason | Rule for every version | Test |
| --- | --- | --- | --- |
| The game closes as soon as ice comes into view | The check that hides faces between glass and glass facades used the side as an array index. Ice asks with `1 - side`, so values below zero arrive | Code added to a game class must accept every value other blocks pass to it. Try it with ice, glass, stained glass and glass of other mods | `FacadeGlassTest` |
| The game closes when a recipe is looked up while the Crafting Terminal is open | The recipe viewer calls methods that the optional adapter did not know, and the answer `null` was unpacked as a number | Optional adapters answer unknown methods with an empty list, false or 0, never with null for a plain number | `NeiAnswersTest` |

## Crafting

| What the player saw | Reason | Rule for every version | Test |
| --- | --- | --- | --- |
| A wooden pickaxe asks for a rare root although seven logs are stored | With one stick stored, sticks counted as nearer than planks, so the way over planks was left out as "taking something apart" | A shortcut may put a recipe last, but never leave it out. Test with none, one and enough of the product stored | `CraftPlannerTest.oneStoredPieceDoesNotHideTheWayToTheNextOne` |
| Every item has a plus, even those that cannot be made | What was not worked out in time was shown as makeable | Show only what was proved; keep the rest for the next pass | `AvailabilityCheckerTest.budgetExpiryOffersNothingThatIsNotProved` |
| After that, no item has a plus | For every item the recipes around it were collected again: seconds each with 72,000 recipes, as some items hold thousands of things and were compared one by one | The list and the orders share one finished recipe graph | `AvailabilityCheckerTest.theFinishedGraphIsHandedToThePlannerAndGivesTheSameAnswers` |
| Stored things that can also be made, such as planks, have no plus | They were asked last, and every change of the stock threw all answers away. The original remembers each answer with what it used | Keep an answer until the stock can have changed it: a yes while its plan is covered, a no while nothing useful came in | `AvailabilityCheckerTest.aChangedStockKeepsTheAnswersItCannotHaveChanged` |
| "Recipes are missing" in the recipe window | The simple recipe was 18th of 26, pages away | List first what can be made from the stock | `RecipeWindowOrderTest` |
| A quest "craft a wooden sword" stays open when the network made the sword | Quest books count the event of crafting by hand | A finished order raises the crafting or smelting event for the player who placed it, for every step | `CraftCreditTest` |

## Building and windows

| What the player saw | Reason | Rule for every version | Test |
| --- | --- | --- | --- |
| Connectors, cable and terminals cannot share a block | The click opened the chest instead, and the client refused the place before the server was asked | Test placing in every order, on a chest, without sneaking, on client and server | `PartPlacingTest` |
| A connector placed alone already shows a cable | An addition of ours, not in the original | Compare the look with the original before adding to it | `everyWireRendererDrawsThePlannedWires` |
| Typing goes into the search field although it was not clicked | The field took keys without focus | Without focus a field leaves every key to the game and to other mods | `TerminalSearchFieldTest` |
| The recipe key does nothing over the row of recent orders | Two functions answered "what is under the mouse", and only one knew that row | One function for the tooltip, the recipe key and other mods | Not covered |
| A recipe pulled from the recipe viewer leaves the tool out, although the viewer marks it as present | Only the first accepted item was asked for, and only exactly that one | Choose among all accepted items the one there is most of; take the marks from the same choice; look into the player's inventory as well | `GridFillTest` |
| With the search sync on, typing in the recipe viewer does not search the terminal | The original only sends the text one way | Listen to both fields, and only to changes | `NeiSearchLinkTest` |
| Tools of a large mod show no wear in the terminal and the grid | That mod keeps the wear in its own data | Ask how each tool mod stores wear; draw the bar in every grid of ours | `ItemWearTest` |
| A held stack cannot be dragged over the crafting grid | The grid is drawn by the terminal, so the game's own dragging does not reach it | A grid of our own needs click, drag left and drag right | `CraftingGridLogicTest`, `CraftingMessagesTest` |
| The achievement notice is drawn wrongly when its icon is a block | The block was drawn without depth test | Look at each notice that has a block as its icon | Not covered |
| Items and names are misplaced on the Star Forge recipe page | Places were set for one kind of recipe only | Check every kind of recipe page | `NeiSlotPlacesTest` |
| Searching for a mod by the name players know ("@tinkers") finds nothing | Only the mod id was compared, and Tinkers' Construct is `TConstruct` | Compare the id and the shown name, with and without spaces and signs | `TerminalSearchTest` |
| Icons in the order tree have holes in the shape of other items | The items of the terminal behind stay in the depth buffer | Forget the depth before any window is drawn on top, in one place for all of them | Not covered |
| A machine that orders its own fuel tells every player again and again that it is done | An order without an owner was announced to everybody, and orders with machine steps lost the mark that silences them | Announce only what a player ordered; carry the mark through every kind of order; keep the rest in the list of ended orders | `JobNoticeRulesTest` |
| A cauldron in front of a Processing Calculator is not taken as a machine | Machines were found by their tile entity, and a cauldron has none; GregTech lists its washing for whole stacks only | Keep the items in the calculator, wash in lots with one level of water each, and plan for single pieces | `CauldronWashTest` |
| Upgrade tab said "Missing" although a click could forge the lens | The window showed the last answer of the planner, however old, and heard of a new one only when it asked again | Answers are forgotten after 8 s and the new state is sent to the window as soon as it is worked out | `MachineTiersTest` |
| With "Only with ingredients" off, the storage tiers and other machine products were not listed | Only crafting table results were sent as a full list; machine results came from the list of what can be made now | All results of the machines of the network are sent as a second list | `AvailableClientTest` |
| The survey box of a Star Quarry seems to walk along with the player | The reach of a high tier is a thousand blocks wide; the game cut its lines where the view ends, and the part of the original that pulls far lines closer was left out | Draw lines in short pieces and pull each far point closer on the same line of sight | `QuarrySurveyOverlayTest` |
| A flat item fills a quarter of the screen in the hand | 1.7.10 draws flat items larger than newer versions, for which the picture was made | Use the original model for flat tools too, together with the hand position that newer versions give every flat item through its parent; the first try left that out and made it worse | `ItemModelResourcesTest` |
| The Star Quarry lists every GregTech ore as "Empty Ore", and its filter refuses them | Only the name of the block was kept, and the number of an ore made by the world is 8000 higher than that of its item | Ask the block for the damage of its item, keep it in the key, and show one ore once for all its rocks | `BlockItemsTest` |
| Buttons of the controller window lie on top of a tip | The tip was drawn while the buttons were still being drawn, so the next ones covered it | The window keeps the tip and draws it after everything else | Not covered |
| The window for the order of upgrades did not look like the original | It had been rebuilt from its texts only: every group listed, a plus sign for the tick, two dashes for the arrows, no pictures, one cut line | Take a window from the drawing code of the original, not from its texts | Not covered |
| Items doubled when a block was raised to a higher tier (tool of a Breaking Calculator, jobs of a crafter, items in a Processing Calculator) | The game reports the old block as broken, which dropped or returned its contents, while the saved data also went into the new block | `TierUpgrades.swapping()`: no block drops or returns anything while it is exchanged | `TierUpgradesTest` |
| A Star Quarry stood still as soon as nobody was near | The chunk loading of the original (`QuarryChunks`) had been left out on purpose | It holds its own chunk and the one it digs in; unseen land is made with its eight neighbours first, or it would be dug before the ores are in it | `SkyQuarryEngineTest`, server probe |
| A large Star Quarry said it was done with most blocks still standing | `a + b >> 4 << 4` of the original means `(a + b) >> 4 << 4`; the port had put the brackets around `b` only, so chunks were passed over unless the area began at the edge of one | Brackets corrected; a quarry saved by an older version starts over | `SkyQuarryEngineTest.largeAreasAreDugOneChunkAfterTheOther` |
| A receiver in another dimension said "connected", but nothing passed (a quarry in the Nether kept its items) | The receiver looked for its transmitter in every world, the network scan only in its own | The scan follows the link into loaded dimensions; each world keeps its own network, which holds the storages and controllers of the other one as well | `WirelessScannerTest`, server probe |
| Items dragged over the crafting grid were divided on the screen and came back to the cursor on release | The message went out on the main channel, which does not know it and drops it without a word | It goes out on the channel of the crafting terminal | `MessageChannelTest` |
| The progress bar of the Growth Calculator jumped once a second | The client only showed the words of the server | The client counts on between two words | `GrowthShownTest` |
| Shift and a double click did not move all stacks of a kind into the network | The terminal handles shift clicks itself and never looked at the second click | The second shift click on a slot sends every stack of the same kind | `ShiftDoubleClickTest` |
| The crafting tree said "no recipe known" for a redstone block | The pack makes it only in a machine that is not on the network | The tree tells which machine makes it, like the order window | `OrderTreeTest` |
| Recipes came into the list one after another each time the terminal opened or a block was placed | All answers were thrown away with the window and with each new reading of the network | The answers of the last networks are kept and checked against the stock | `AvailabilityMemoryTest` |
| The miniature plant and the bar ran backwards again and again | The client ran ahead of a slow server and was set back; crops were sized anew for each picture | The client never goes back and waits for the harvest; one size for the whole life | `GrowthShownTest` |
| Leaves of the miniature plant flickered through each other | Back faces were not culled and lie on the front faces | Culling stays on, as for the world | seen in play |
| Furnace results only reached the network when the calculator had sent everything; orders failed meanwhile | What was taken out of the machine waited in the calculator until the next sending or the end | It is sent to the storage in the same tick | `ProcessingEngineTest` |
| The server printed an error about the wireless receivers at each start | The saved data had no constructor with its name | Added | server log |
| A storage block did not open with anything in the hand | The port read useWithoutItem of the original as "empty hand only"; there an item without a use on the block opens the window too | Opens whatever is held, except tools used on the block | seen in play |
| A long furnace step was marked Failed while the furnace still cooked, and the reason showed as a text key | Only finished results counted as progress; the job window drew the key | A machine that moves counts; the window translates | `ProcessingEngineTest` |
| Liquids ran into places already dug and the quarry had to run twice | Liquids were only taken when the cursor reached them, as in the original | With the fluid card the liquids of a slab are taken before its blocks | `SkyQuarryEngineTest` |
| The quarry dug flowing liquid that its source refilled | Source and flow were treated alike; a falling column counted as a source | Only sources are taken, the edge is still plugged | `SkyQuarryEngineTest` |
| The quarry with the fluid card threw liquids away | The line of the original that stores each source block was not ported | Stored in the fluid storage before the block is cleared | `SkyQuarryEngineTest` |

## How to test

- Small made-up recipe sets hid three of these faults. Also plan and list with the complete recipes of a large pack.
- Measure on a real server of that pack as well: the same check took far longer there than in a quick test.
- Walk through several biomes with each release candidate; a world of flat test squares has no ice.
