package io.github.miguelsilvaporto.sccport.proxy;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import cpw.mods.fml.common.FMLCommonHandler;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorAnswerMessage;
import io.github.miguelsilvaporto.sccport.controller.ControllerSyncMessage;
import io.github.miguelsilvaporto.sccport.forge.Forge;
import io.github.miguelsilvaporto.sccport.gear.Gear;
import io.github.miguelsilvaporto.sccport.order.OrderAvailableMessage;
import io.github.miguelsilvaporto.sccport.order.OrderBookSyncPayload;
import io.github.miguelsilvaporto.sccport.order.OrderCraftableMessage;
import io.github.miguelsilvaporto.sccport.order.OrderIngredientMessage;
import io.github.miguelsilvaporto.sccport.order.OrderPlanMessage;
import io.github.miguelsilvaporto.sccport.order.OrderRecentMessage;
import io.github.miguelsilvaporto.sccport.order.OrderRecipesMessage;
import io.github.miguelsilvaporto.sccport.order.OrderResultMessage;
import io.github.miguelsilvaporto.sccport.order.OrderTreeMessage;
import io.github.miguelsilvaporto.sccport.security.SecurityView;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.sparks.SparkMessage;
import io.github.miguelsilvaporto.sccport.sparks.SparkNetwork;
import io.github.miguelsilvaporto.sccport.sparks.UpgradeFxMessage;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidListMessage;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidNetwork;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalReadingMessage;
import io.github.miguelsilvaporto.sccport.tier.UpgradeFxServer;

/** Server side proxy; never loads client-only classes. */
public class CommonProxy {

    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    public void handleTerminalList(TerminalListMessage message) {}

    public void handleTerminalDelta(TerminalDeltaMessage message) {}

    public void handleTerminalReading(TerminalReadingMessage message) {}

    public void handleTerminalLayout(TerminalLayoutSyncMessage message) {}

    public void handleNetCheck(io.github.miguelsilvaporto.sccport.terminal.network.NetCheckReplyMessage message) {}

    public void handleLocate(io.github.miguelsilvaporto.sccport.terminal.network.LocateReplyMessage message) {}

    public void handleMachineOverview(
        io.github.miguelsilvaporto.sccport.terminal.network.MachineOverviewReplyMessage message) {}

    public void handleHoleInfo(io.github.miguelsilvaporto.sccport.terminal.network.HoleInfoMessage message) {}

    public void handleOrderPlan(OrderPlanMessage message) {}

    public void handleOrderResult(OrderResultMessage message) {}

    public void handleJobDetail(io.github.miguelsilvaporto.sccport.jobs.JobDetailResponseMessage message) {}

    public void handleJobToast(io.github.miguelsilvaporto.sccport.jobs.JobToastMessage message) {}

    public void handleJobNotice(io.github.miguelsilvaporto.sccport.jobs.JobNoticeMessage message) {}

    public void handleOrderCraftable(OrderCraftableMessage message) {}

    public void handleOrderAvailable(OrderAvailableMessage message) {}

    public void handleOrderRecent(OrderRecentMessage message) {}

    public void handleOrderTree(OrderTreeMessage message) {}

    public void handleOrderRecipes(OrderRecipesMessage message) {}

    public void handleOrderIngredient(OrderIngredientMessage message) {}

    /** Client side order list / farm watch update; the server proxy ignores packets. */
    public void handleOrderBookSync(OrderBookSyncPayload message) {}

    public void handleTerminalFluidList(TerminalFluidListMessage message) {}

    public void handleControllerSync(ControllerSyncMessage message) {}

    public void openController(World world, int x, int y, int z) {}

    /** Client side Security Terminal view update; the server proxy ignores packets. */
    public void handleSecurityView(SecurityView view) {}

    /** Client side tag editor view update; the server proxy ignores packets. */
    public void handleTagView(io.github.miguelsilvaporto.sccport.tag.TagViewMessage message) {}

    public void openStarChart() {}

    public void openSurvey(net.minecraft.item.ItemStack stack) {}

    public void handleRecipeProgress(io.github.miguelsilvaporto.sccport.craft.RecipeProgress progress) {}

    /** Client side report trigger; the server proxy has no client file to write. */
    public void handleDiagnosticsReport() {}

    /** Client side cost calculator answer; the server proxy ignores packets. */
    public void handleCalculatorAnswer(CalculatorAnswerMessage message) {}

    public void handleSparkMessage(SparkMessage message) {}

    public void handleUpgradeFxMessage(UpgradeFxMessage message) {}

    /** Client side action-bar line; the server proxy ignores it. */
    public void handleNotice(String json) {}

    public void showActionBar(net.minecraft.util.IChatComponent component) {}

    /** All blocks and items of the mod exist now. */
    public void postInit() {}

    public void preInit() {
        SparkNetwork.init();
        FMLCommonHandler.instance()
            .bus()
            .register(new UpgradeFxServer());
        Gear.init();
        Forge.init();
        Sky.init();
        io.github.miguelsilvaporto.sccport.cradle.Cradle.init();
        TerminalFluidNetwork.register();
        io.github.miguelsilvaporto.sccport.block.TransferBootstrap.register();
        io.github.miguelsilvaporto.sccport.achievement.SccAchievements.init();
        io.github.miguelsilvaporto.sccport.achievement.SccAchievementEvents achievementEvents = new io.github.miguelsilvaporto.sccport.achievement.SccAchievementEvents();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(achievementEvents);
        FMLCommonHandler.instance()
            .bus()
            .register(achievementEvents);
    }
}
