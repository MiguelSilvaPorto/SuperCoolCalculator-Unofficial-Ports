# Seen in the real game at ad93d7f, to correct after the round with the lights

1. Filter window and "more" menu: texts and lines are much too dark. GL lighting or colour is left on after the items were drawn. The category menu is fine.
2. Category menu: "Ferramentas e Armaduras" is wider than the menu. The width must follow the longest text in the chosen language.
3. The enchanted book in the category menu has a violet square behind it: the glint is drawn with the depth test off. Items need the depth test, only the counts go without it.
- The blue separator between list and inventory is drawn 4 px too high: the original `StarFx.section` draws at y + 4, `SccGui.section` draws at y. Found by the user in a picture.

- After window-size and terminal-fluids are done: join the fluid rows into GuiTerminal (30 lines in terminal-fluids.md), connect the engine, prove water and lava in the game with a real tank.

