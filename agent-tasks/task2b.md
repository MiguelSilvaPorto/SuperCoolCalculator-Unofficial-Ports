# Task: second round of the storage terminal (Minecraft 1.7.10, Forge)

The terminal of commit 4987970 was checked in a real client: every click rule, search, a list of 1,109 entries and forged packets work and conserve
items. Keep that behaviour and its tests. The user now wants the port to look and play **like the original 1.7.3**. Read only, for comparison:
`C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/` (`client/screen/NetworkTerminalScreen.java`, `TerminalList.java`, `TerminalScreen.java`, `TerminalFilters.java`,
`network/TerminalMenu.java`, `TerminalDeltaPayload.java`, `TerminalItemPayload.java`, `TerminalResyncPayload.java`) and `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/x/assets/scc/`
(`textures/gui/network.png`, `textures/block/terminal_*.png`, `lang`).

1. **Send only what changed.** Today the whole list goes out at each change, up to twice a second plus once per click: 65 KB for 1,109 entries. The server
   is reached over the internet. Full list when the screen opens (compressed), afterwards only added, changed and removed entries; a full list again when
   the client notices a gap. The result must always equal the full list: test it with 500 random change steps, including removed entries and a lost message.
2. One click must not list the whole network several times: today the click, the count and the sync each read everything. Read once where possible.
3. An item whose data cannot be encoded (for example a string over 64 KB) must not make the whole list disappear, and must not write a log line twice
   a second: leave out that entry, log once.
4. **Readable numbers:** they are drawn at half size and cannot be read at GUI scale 2. Use the size and place the original uses, at scales 1 to 4.
5. The texts "No storage network" and "Nothing found" are drawn over the slot lines and cannot be read: give them a plain background.
6. **Look of the original.** The user saw the current grey screen and said it is ugly: the original is dark blue with some green-blue (cyan) and gold. This
   point matters as much as the others. Take over, from 1.7.3:
   - the window: `client/**/SccGui.java` (colours: BG=#FF0E1219, PANEL=#FF161C27, HEADER=#FF1E2634, BORDER=#FF33405A, ROW_ALT=#14FFFFFF, ROW_HOVER=#30FFFFFF, TEXT=#FFE8EDF5, MUTED=#FF8D97AB, ACCENT=#FF5FC9F8, GOOD=#FF7BD88F, WARN=#FFF2C14E, BAD=#FFF07178, BASE_COLOR=#FFFFD479, MODAL_VEIL=#E6000000, FLASH_TO=#FFFFFFFF, CHASSIS_TOP=#FF2C3441, CHASSIS_BOT=#FF1C222B, CHASSIS_HI=#FF3E495B, CHASSIS_LO=#FF13181F, CHASSIS_EDGE=#FF0D1117, CHASSIS_PANEL=#FF0F141B, CHASSIS_PANEL_SHADE=#FF080B10, GLYPH=#FF63C8F0, GLYPH_ON=#FFA9E7FF, GLYPH_OFF=#FF4A5364, PANEL_SHADOW=#FF090C11, PANEL_INNER_HI=#FF232B3B, PANEL_INNER_LO=#FF0C0F15, WELL_LO=#FF0C1017, WELL_HI=#FF2A3346, TAB_SEL_FLAT=#FF255068, TAB_SEL_EDGE=#FF2E7EA3, TAB_SEL_HI=#FF4EA6CE, TAB_SEL_WASH=#2663C8F0, RAISED_SHADOW=#FF10141C, INSET_BG=#FF0D1218, HEADER_TOP=#FF242E3E, HEADER_BOT=#FF1A2230, HEADER_EDGE=#FF283246, HEADER_LINE=#FF2A3346, GRID_HOVER=#33FFFFFF, FLUID_FALLBACK=#FF3B6FA0, SCROLL_TRACK=#FF171D26, SCROLL_THUMB=#FF4A5568, COUNT_BG=#C00E1219, COUNT_TEXT=#FFF2F6FF, RESERVED=#FFFFB347, RESERVED_DIM=#FFA87A45, BADGE_BG=#D00E1219, BADGE_FLUID=#FF6FD4FF, BADGE_CHEM=#FF7CE38B, BADGE_CHEM_HI=#FFE6FFEA, BADGE_SOURCE=#FFD64DFF, BADGE_EXACT=#FFFFC24A, BTN_TOP=#FF2A3345, BTN_BOT=#FF1B2130, BTN_HOVER_TOP=#FF35405A, BTN_HOVER_BOT=#FF232A3A, BTN_SEL_TOP=#FF3A7CA5, BTN_SEL_BOT=#FF23516B, BTN_SEL_HOVER_TOP=#FF4791BE, BTN_SEL_HOVER_BOT=#FF2C6187, BTN_OFF_TOP=#FF1E2432, BTN_OFF_BOT=#FF171C27, BTN_SEL_TEXT=#FFFFFFFF, BTN_ALERT_BASE=#00161C27, SEARCH_SEL=#FF3C6BD0, SEARCH_SEL_TEXT=#FFFFFFFF, ROW_SELECTED=#2A5FC9F8, ROW_BTN=#FF232B3B, ROW_BTN_HOVER=#FF2E3849, BAD_HOVER=#FFFF9AA2, TREE_LINE=#FF2A3345, TREE_CRAFT=#FF4A7FB5, BAR_BG=#FF11161F, BAR_FILL=#FF4A9CC4, BAR_IDLE=#FF8A5A3A, BAR_TIGHT=#FFD86A5A, INFINITE=#FFE07BF0, SCREEN_BG=#F0080B10, PLATE_BG=#CC101620, PLATE_GOOD=#CC1E4A2A, ITEM_VEIL=#50FFFFFF, ITEM_SHADE=#D8000000, CHECK_ON=#FF14313F, CHECK_OFF=#FF1A2029, SLOT_BG=#FF161C25, SLOT_HI=#FF303A49, SLOT_LO=#FF0C1017, LIGHT_BG=#FF0A0E14, LIGHT_HI=#FF33405A, LIGHT_LO=#FF05070B, LIGHT_TEXT=#FFE8EDF5, HINT_TEXT=#FF7D879A, SLOT_FACE=#FF39414E, SLOT_EDGE_HI=#FF4E5867, SLOT_EDGE_LO=#FF20262E, TOOLTIP_WIDTH=#000000C8, BADGE_SOUL=#FF2DE0F0, AE2_TEXT=#FFC9A9FF, RS_TEXT=#FF8FD3FF), its frames, wells, buttons, scroll bar, title and the gui textures; the player inventory
     part too. Nothing of the grey vanilla look stays.
   - the terminal block: `x/assets/scc/models/block/terminal.json` with its real shape (elements, not a full cube) and the six `terminal_*` textures, the
     screen bright in the dark, right in all four directions, in the world and in the inventory. In 1.7.10 that needs an
     `ISimpleBlockRenderingHandler`. Neighbour blocks must not get holes (`isOpaqueCube`, `renderAsNormalBlock`, side culling).
   - titles, number format, tooltip and sort options as far as they concern listing, searching, storing and taking. Not the crafting parts, category
     filters, layout editor or wireless.
   - the recipe of the original (`x/data/scc/recipe/terminal.json`) instead of the one with the hub.
   List what differs in `docs/research/terminal-differences.md`.
7. Take commit 3b6b499 of `1.7.10/storage-network` into this branch with `git cherry-pick` (fix for a crash with fake players).
## Rules

- You work in your own git worktree. Another agent works on another branch at the same time: touch only the files your
  task needs. Change files only inside this worktree. No git push, no merge, no other branches, no git settings.
- Read `CONTRIBUTING.md`, `SCOPE.md`, `docs/WORKFLOW.md` and the `storage` package first. Reuse `ItemKey` and
  `StorageLogic`; do not copy them. Do not delete or weaken existing tests or any build check.
- Code, textures and texts of the original mod 1.7.3 may be used (MIT, XxRonaldxX). Keep the credit: a header in files that take over code, and `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt` listing the files copied. Nothing from a newer version.
- Do not start the game or a server: the reviewer does that. The computer is also running the game, so run one Gradle
  build at a time and prefer `./gradlew test --console=plain` while you work.
- At the end run `./gradlew spotlessApply build` in `versions/1.7.10` until it passes, and read
  `build/test-results/test/*.xml` for the number of tests that really ran. Do not commit `build`, `run`, `.gradle`.
- Tests must be able to fail: for each important rule, break the code on purpose, see the test fail, restore it.
- Commit on the current branch with a clear message.

## Final answer

What was done, the exact number of tests (run, failed, skipped), which defects you tried and which tests caught them,
bugs found, and an honest list of what you did NOT test. A passing build is not proof that it works in the game.