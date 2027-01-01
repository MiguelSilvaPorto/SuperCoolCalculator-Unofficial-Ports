package io.github.miguelsilvaporto.sccport.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventBus;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.IEventListener;
import cpw.mods.fml.common.eventhandler.ListenerList;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CraftCreditTest {

    /** Listens where every handler of the bus ends up; registering by annotation needs a started game. */
    private static final class QuestBook implements IEventListener {

        final List<String> seen = new ArrayList<String>();

        @Override
        public void invoke(Event event) {
            if (event instanceof PlayerEvent.ItemCraftedEvent) {
                PlayerEvent.ItemCraftedEvent crafted = (PlayerEvent.ItemCraftedEvent) event;
                for (int i = 0; i < crafted.craftMatrix.getSizeInventory(); i++) {
                    assertNull(crafted.craftMatrix.getStackInSlot(i));
                }
                seen.add("craft " + crafted.crafting.stackSize);
            } else if (event instanceof PlayerEvent.ItemSmeltedEvent) {
                seen.add("smelt " + ((PlayerEvent.ItemSmeltedEvent) event).smelting.stackSize);
            }
        }
    }

    private static int busId() throws Exception {
        java.lang.reflect.Field field = EventBus.class.getDeclaredField("busID");
        field.setAccessible(true);
        return field.getInt(
            FMLCommonHandler.instance()
                .bus());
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
        EntityPlayer player = player();
        Set<ListenerList> lists = Collections.newSetFromMap(new IdentityHashMap<ListenerList, Boolean>());
        lists.add(new PlayerEvent.ItemCraftedEvent(player, null, null).getListenerList());
        lists.add(new PlayerEvent.ItemSmeltedEvent(player, null).getListenerList());
        int bus = busId();
        for (ListenerList list : lists) {
            list.register(bus, EventPriority.NORMAL, book);
        }
        try {
            ItemKey key = ItemKey.of(new ItemStack(new Item(), 1, 0));
            CraftCredit.made(player, CraftCredit.TABLE, key, 3L, 2L);
            CraftCredit.made(player, "minecraft:furnace", key, 8L, 1L);
            CraftCredit.made(player, "gregtech:gt.recipe.macerator", key, 8L, 1L);
            CraftCredit.made(null, CraftCredit.TABLE, key, 1L, 1L);
            CraftCredit.made(player, CraftCredit.TABLE, null, 1L, 1L);
            CraftCredit.made(player, CraftCredit.TABLE, key, Long.MAX_VALUE, 64L);
            assertEquals(Arrays.asList("craft 6", "smelt 8", "craft 1048576"), book.seen);
        } finally {
            for (ListenerList list : lists) {
                list.unregister(bus, book);
            }
        }
    }
}
