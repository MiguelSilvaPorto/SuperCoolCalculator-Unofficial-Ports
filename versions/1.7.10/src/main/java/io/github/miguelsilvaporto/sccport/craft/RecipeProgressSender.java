package io.github.miguelsilvaporto.sccport.craft;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Tells the players how far the recipe scan is: a few times a second while it runs, and whoever joins later. */
public final class RecipeProgressSender {

    public static final int MESSAGE_ID = 20;
    static final int EVERY_TICKS = 5;

    private RecipeProgress sent;
    private int wait;

    /** After the preparer has done its part of the tick. */
    public void tick() {
        RecipePreparer preparer = RecipePreparer.current();
        if (preparer == null) {
            sent = null;
            return;
        }
        RecipeProgress now = preparer.progress();
        if (due(now)) {
            SccPort.network.sendToAll(new RecipeProgressMessage(now));
        }
    }

    boolean due(RecipeProgress now) {
        wait--;
        if (now.equals(sent) || sent != null && now.state == sent.state && wait > 0) {
            return false;
        }
        sent = now;
        wait = EVERY_TICKS;
        return true;
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        RecipePreparer preparer = RecipePreparer.current();
        if (preparer != null && event.player instanceof EntityPlayerMP) {
            SccPort.network.sendTo(new RecipeProgressMessage(preparer.progress()), (EntityPlayerMP) event.player);
        }
    }
}
