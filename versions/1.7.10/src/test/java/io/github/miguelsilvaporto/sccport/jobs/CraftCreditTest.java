package io.github.miguelsilvaporto.sccport.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CraftCreditTest {

    public static final class QuestBook {

        final List<String> seen = new ArrayList<String>();

        @SubscribeEvent
        public void crafted(PlayerEvent.ItemCraftedEvent event) {
            for (int i = 0; i < event.craftMatrix.getSizeInventory(); i++) {
                assertEquals(null, event.craftMatrix.getStackInSlot(i));
            }
            seen.add("craft " + event.crafting.stackSize);
        }

        @SubscribeEvent
        public void smelted(PlayerEvent.ItemSmeltedEvent event) {
            seen.add("smelt " + event.smelting.stackSize);
        }
    }

    private static EntityPlayer player() throws Exception {
        java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (EntityPlayer) ((sun.misc.Unsafe) field.get(null))
            .allocateInstance(net.minecraft.entity.player.EntityPlayerMP.class);
    }

    @Test
    void aQuestBookSeesEveryStepOfAnOrder() throws Exception {
        QuestBook book = new QuestBook();
        FMLCommonHandler.instance()
            .bus()
            .register(book);
        try {
            EntityPlayer player = player();
            ItemKey key = ItemKey.of(new ItemStack(new Item(), 1, 0));
            CraftCredit.made(player, CraftCredit.TABLE, key, 3L, 2L);
            CraftCredit.made(player, "minecraft:furnace", key, 8L, 1L);
            CraftCredit.made(player, "gregtech:gt.recipe.macerator", key, 8L, 1L);
            CraftCredit.made(null, CraftCredit.TABLE, key, 1L, 1L);
            CraftCredit.made(player, CraftCredit.TABLE, null, 1L, 1L);
            CraftCredit.made(player, CraftCredit.TABLE, key, Long.MAX_VALUE, 64L);
            assertEquals(Arrays.asList("craft 6", "smelt 8", "craft 1048576"), book.seen);
        } finally {
            FMLCommonHandler.instance()
                .bus()
                .unregister(book);
        }
    }
}
