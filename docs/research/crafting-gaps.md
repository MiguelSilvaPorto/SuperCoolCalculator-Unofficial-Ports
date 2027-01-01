# Crafting: what the original 1.7.3 does and the port does not

Compared on 2027-01-01 by texts, settings and the code of the crafting window, the planner and the crafter. Mods that do
not exist for 1.7.10 are left out. Checked in the code only, not in a running original.

| Part | Original 1.7.3 | Port | State |
| --- | --- | --- | --- |
| Several recipes for the same grid | A chooser at the result; the grid remembers the choice | A small box below the result goes through the different results; the grid remembers the choice | Done |
| Ordering by command | `/scc order <item> <amount>` with a linked wireless terminal | `/scc order <item> [amount]` with a linked wireless terminal | Done |
| Why something cannot be made | Says for each missing thing: raw material, no machine (and which), needs a crafter, needs a first piece | Says for each missing thing: raw material, no machine (and which), or nothing stored to make it from. It does not yet name the one raw material at the root | Mostly done |
| Amount reserved by orders | Shown apart in the terminal's tooltip and count, can be switched off | Shown with the free amount in the tooltip of the terminal; no switch | Done |
| Enchanted items as ingredients | Off, can be switched on | Off, a switch in the order window; plain ones first, renamed ones never | Done |
| Reusing empty containers in an order | A switch in the order window that shows what it saves | Always reused. A switch could only turn the saving off | Different on purpose |
| Ordering what is missing for a recipe from the recipe viewer | Ctrl and the plus: fills the grid and orders the rest | Shift and the plus opens the order window for the result, as the user wished; Ctrl belongs to NEI | Different on purpose |
| Remembered answers for the plus | Kept with what they used | The same since 2027-01-01 | Done |
| Choice among accepted items when a recipe is pulled | The one there is most of, player's inventory included | The same since 2027-01-01 | Done |
| The plus of a stored item | Everything with a recipe has one | Only with "ingredients in stock" off; otherwise it is proved first | Different on purpose |
