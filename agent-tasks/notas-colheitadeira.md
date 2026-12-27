# Sky Harvester on 1.7.10: what must not be lost (asked for by the user)

- **The beam to the Singularity bends**, as if the black hole pulled it through space. The user calls this the most important detail. Original:
  `client/star/SkyHarvesterRenderer.java`, `far(...)` and `renderBeams(...)`. Straight from the lens to 24 blocks, then an arc of 10 pieces from 24 to 256
  blocks: sideways offset `sin(t * PI) * 7 * (0.75 + 0.25 * sin(time * 0.05))`, sideways direction = `direction x up`. It breathes slowly (about 6 seconds).
- With the Singularity lens every beam gets a dark core (`#140A1E`) with a thin bright line in the middle.
- The original skips the far part with some shader packs (`Shaders.skyEffectsAllowed()`): check with Angelica.
- Proof: pictures of the original and of the port from the same place, at the same time of day, at several moments, side by side.
# Star Quarry (also asked for by the user)

- The mined blocks visibly fly out of the hole into the star, or into the black hole with the Singularity tier. Original: `StarQuarryRenderer.java` (lasers, flying blocks,`n  `drawStar`, `drawHole`) and `VoxelHole.java`. This effect must be kept.
- 1.7.10 has no depth below y=0, GregTech ores are tile entities or metadata: drops must come from the block itself with the right tool, and break events must be fired.


# Animated textures

The original has 347 animated block textures (`.png.mcmeta`). Each block we take over must bring its `.mcmeta` with it (cable, connector front, controller, monitors, storages).

