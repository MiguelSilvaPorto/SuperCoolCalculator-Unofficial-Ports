/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item of the Job Accelerator: stack tooltip from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), x/assets/scc/lang/en_us.json and pt_br.json (scc.tip.job_accelerator).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.accelerator;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.parts.ItemPartsBlock;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;

public class ItemJobAccelerator extends ItemPartsBlock {

    public ItemJobAccelerator(Block block) {
        super(block);
        setHasSubtypes(false);
    }

    @Override
    protected String[] tips() {
        return new String[] { "scc.tip.job_accelerator" };
    }

    @Override
    public int getMetadata(int damage) {
        return 0;
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, int metadata) {
        if (!SccSecurity.checkJoin(player, world, x, y, z)) {
            return false;
        }
        return super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, metadata);
    }
}
