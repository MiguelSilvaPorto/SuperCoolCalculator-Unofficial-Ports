# Rules for machines that hold tools or moulds (from the user's own reports, fixed in SCC 1.4.6)

Reports 182 and 180 by the user, both must be tests with invented machines and, on GTNH, with the real AE2 Inscriber (and Extruder, Forming Press with shapes and moulds):

1. A press, mould, shape or programmed circuit is a tool: never consumed. Send it only when it is not already in the machine. Never more than one.
2. When the next recipe needs another tool or none, take the old one back to storage first. Must work with a single machine.
3. The result comes only from the output slot. A press in the press slot is never the result, even when the recipe makes the same press (iron block + press).
4. A step is done only when the result came out, never earlier; nothing may stay behind in the machine (the iron block did).
5. Do not insert while an Inscriber is pressing (`Ae2Inscribers.smashing` in the original).
6. A tool that is already in the machine counts as available for the order (report 422, open in 1.7.3, fixed in the next version).
7. Recipes that need their own result (8 potatoes + 1 poisonous potato = 4): net gain per run, runs = ceil(needed / net gain), one is reserved as a seed and
   counted as returned. Without a seed: a clear message naming the item. Net gain of 0 or less: never use the recipe.
# Rules for the Stellar Distributor (wireless energy), from the user's report 193 and what they added

8. A machine with its own buffer must never be taken for a battery (or a trash can) and left without power. The original first asked only "does it give energy back?" and skipped
   Industrial Foregoing machines and the Garden Cloche; 1.4.7 counts a small buffer (up to 25,000 FE, both ways on the same sides) as a machine. A limit alone is a guess and can fail for others.
9. So ours needs: the known rules, plus a choice per block **and** per block type made by the player (feed always / never / decide yourself), with the reason shown in the list.
10. A linked block is always fed, whatever we think it is, and is kept full steadily, not only after it ran down to 0.
11. The batteries that feed the network must stay out of the loop.
12. On 1.7.10 test with RF machines of several mods, GregTech (EU, voltage and amperage, never explode a machine), battery buffers, and capacitor banks.