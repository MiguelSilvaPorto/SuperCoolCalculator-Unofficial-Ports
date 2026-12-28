package io.github.miguelsilvaporto.sccport.order;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/**
 * Client to server: tree, recipe page, ingredient option list and fixed choice requests for the
 * open terminal. Every field and length is validated again on the server.
 */
public final class OrderTreeRequestMessage implements IMessage {

    public static final byte OP_TREE = 0;
    public static final byte OP_RECIPES = 1;
    public static final byte OP_FIX_RECIPE = 2;
    public static final byte OP_FIX_INGREDIENT = 3;
    public static final byte OP_INGREDIENT = 4;
    public static final byte OP_RULE = 5;
    public static final int MAX_RULE_OP_CHARS = 4096;

    public static final byte CHOICE_AUTO = 0;
    public static final byte CHOICE_ITEM = 1;
    public static final byte CHOICE_ANY = 2;

    private int x;
    private int y;
    private int z;
    private int nonce;
    private byte operation;
    private ItemStack rootTarget;
    private boolean rootPresent;
    private int rootAmount;
    private ItemStack item;
    private boolean itemPresent;
    private int page;
    private int pageSize;
    private String recipeId;
    private String ingredientKey;
    private String ruleOp;
    private byte choiceKind;
    private ItemStack choiceItem;
    private boolean choicePresent;
    private boolean valid = true;

    public OrderTreeRequestMessage() {}

    private OrderTreeRequestMessage(int x, int y, int z, int nonce, byte operation) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.nonce = nonce;
        this.operation = operation;
    }

    public static OrderTreeRequestMessage tree(int x, int y, int z, int nonce, ItemStack target, int amount) {
        OrderTreeRequestMessage message = new OrderTreeRequestMessage(x, y, z, nonce, OP_TREE);
        message.rootTarget = target == null ? null : target.copy();
        message.rootPresent = target != null && target.getItem() != null;
        message.rootAmount = amount;
        if (!message.rootPresent || !OrderValidation.validAmount(amount)) {
            message.valid = false;
        }
        return message;
    }

    public static OrderTreeRequestMessage recipes(int x, int y, int z, int nonce, ItemStack item, int page,
        int pageSize) {
        OrderTreeRequestMessage message = new OrderTreeRequestMessage(x, y, z, nonce, OP_RECIPES);
        message.item = item == null ? null : item.copy();
        message.itemPresent = item != null && item.getItem() != null;
        message.page = page;
        message.pageSize = pageSize;
        if (!message.itemPresent || page < 0 || pageSize < 1 || pageSize > OrderLimits.MAX_RECIPE_PAGE) {
            message.valid = false;
        }
        return message;
    }

    public static OrderTreeRequestMessage fixRecipe(int x, int y, int z, int nonce, ItemStack rootTarget,
        int rootAmount, ItemStack item, String recipeId) {
        OrderTreeRequestMessage message = new OrderTreeRequestMessage(x, y, z, nonce, OP_FIX_RECIPE);
        message.rootTarget = rootTarget == null ? null : rootTarget.copy();
        message.rootPresent = rootTarget != null && rootTarget.getItem() != null;
        message.rootAmount = rootAmount;
        message.item = item == null ? null : item.copy();
        message.itemPresent = item != null && item.getItem() != null;
        String normalized = recipeId == null ? null : recipeId.trim();
        if (normalized != null && normalized.isEmpty()) {
            normalized = null;
        }
        message.recipeId = normalized;
        if (!message.rootPresent || !message.itemPresent
            || !OrderValidation.validAmount(rootAmount)
            || (recipeId != null && recipeId.length() > OrderLimits.MAX_ID_CHARS)
            || (normalized != null && normalized.length() > OrderLimits.MAX_ID_CHARS)) {
            message.valid = false;
        }
        return message;
    }

    public static OrderTreeRequestMessage fixIngredient(int x, int y, int z, int nonce, ItemStack rootTarget,
        int rootAmount, ItemStack item, String ingredientKey, byte choiceKind, ItemStack choiceItem) {
        OrderTreeRequestMessage message = new OrderTreeRequestMessage(x, y, z, nonce, OP_FIX_INGREDIENT);
        message.rootTarget = rootTarget == null ? null : rootTarget.copy();
        message.rootPresent = rootTarget != null && rootTarget.getItem() != null;
        message.rootAmount = rootAmount;
        message.item = item == null ? null : item.copy();
        message.itemPresent = item != null && item.getItem() != null;
        message.ingredientKey = ingredientKey;
        message.choiceKind = choiceKind;
        message.choiceItem = choiceItem == null ? null : choiceItem.copy();
        message.choicePresent = choiceItem != null && choiceItem.getItem() != null;
        if (!message.rootPresent || !message.itemPresent
            || !OrderValidation.validAmount(rootAmount)
            || ingredientKey == null
            || ingredientKey.isEmpty()
            || ingredientKey.length() > OrderLimits.MAX_ID_CHARS
            || choiceKind < CHOICE_AUTO
            || choiceKind > CHOICE_ANY
            || (choiceKind == CHOICE_ITEM && !message.choicePresent)) {
            message.valid = false;
        }
        return message;
    }

    public static OrderTreeRequestMessage rule(int x, int y, int z, int nonce, ItemStack item, int page, int pageSize,
        String op) {
        OrderTreeRequestMessage message = new OrderTreeRequestMessage(x, y, z, nonce, OP_RULE);
        message.item = item == null ? null : item.copy();
        message.itemPresent = item != null && item.getItem() != null;
        message.page = page;
        message.pageSize = pageSize;
        message.ruleOp = op;
        if (!message.itemPresent || page < 0
            || pageSize < 1
            || pageSize > OrderLimits.MAX_RECIPE_PAGE
            || op == null
            || op.isEmpty()
            || op.length() > MAX_RULE_OP_CHARS) {
            message.valid = false;
        }
        return message;
    }

    public static OrderTreeRequestMessage ingredient(int x, int y, int z, int nonce, ItemStack item,
        String ingredientKey) {
        OrderTreeRequestMessage message = new OrderTreeRequestMessage(x, y, z, nonce, OP_INGREDIENT);
        message.item = item == null ? null : item.copy();
        message.itemPresent = item != null && item.getItem() != null;
        message.ingredientKey = ingredientKey;
        if (!message.itemPresent || ingredientKey == null
            || ingredientKey.isEmpty()
            || ingredientKey.length() > OrderLimits.MAX_ID_CHARS) {
            message.valid = false;
        }
        return message;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 21 || buf.readableBytes() > OrderLimits.MAX_REQUEST_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            nonce = buf.readInt();
            operation = buf.readByte();
            switch (operation) {
                case OP_TREE:
                    rootPresent = buf.readBoolean();
                    if (!rootPresent) {
                        valid = false;
                        return;
                    }
                    rootTarget = OrderPacketStacks.read(buf);
                    rootAmount = buf.readInt();
                    if (!OrderValidation.validAmount(rootAmount)) {
                        valid = false;
                        return;
                    }
                    break;
                case OP_RECIPES:
                    itemPresent = buf.readBoolean();
                    if (!itemPresent) {
                        valid = false;
                        return;
                    }
                    item = OrderPacketStacks.read(buf);
                    page = buf.readInt();
                    pageSize = buf.readInt();
                    if (page < 0 || pageSize < 1 || pageSize > OrderLimits.MAX_RECIPE_PAGE) {
                        valid = false;
                        return;
                    }
                    break;
                case OP_FIX_RECIPE:
                    if (!readRoot(buf) || !readItem(buf)) {
                        valid = false;
                        return;
                    }
                    if (buf.readBoolean()) {
                        recipeId = ByteBufUtils.readUTF8String(buf);
                        if (recipeId == null || recipeId.length() > OrderLimits.MAX_ID_CHARS) {
                            valid = false;
                            return;
                        }
                        if (recipeId.trim()
                            .isEmpty()) {
                            recipeId = null;
                        }
                    }
                    break;
                case OP_FIX_INGREDIENT:
                    if (!readRoot(buf) || !readItem(buf)) {
                        valid = false;
                        return;
                    }
                    ingredientKey = ByteBufUtils.readUTF8String(buf);
                    if (ingredientKey == null || ingredientKey.isEmpty()
                        || ingredientKey.length() > OrderLimits.MAX_ID_CHARS) {
                        valid = false;
                        return;
                    }
                    choiceKind = buf.readByte();
                    if (choiceKind < CHOICE_AUTO || choiceKind > CHOICE_ANY) {
                        valid = false;
                        return;
                    }
                    choicePresent = buf.readBoolean();
                    if (choicePresent) {
                        choiceItem = OrderPacketStacks.read(buf);
                    }
                    if (choiceKind == CHOICE_ITEM && !choicePresent) {
                        valid = false;
                        return;
                    }
                    break;
                case OP_INGREDIENT:
                    if (!readItem(buf)) {
                        valid = false;
                        return;
                    }
                    ingredientKey = ByteBufUtils.readUTF8String(buf);
                    if (ingredientKey == null || ingredientKey.isEmpty()
                        || ingredientKey.length() > OrderLimits.MAX_ID_CHARS) {
                        valid = false;
                        return;
                    }
                    break;
                case OP_RULE:
                    if (!readItem(buf)) {
                        valid = false;
                        return;
                    }
                    page = buf.readInt();
                    pageSize = buf.readInt();
                    if (page < 0 || pageSize < 1 || pageSize > OrderLimits.MAX_RECIPE_PAGE) {
                        valid = false;
                        return;
                    }
                    ruleOp = ByteBufUtils.readUTF8String(buf);
                    if (ruleOp == null || ruleOp.isEmpty() || ruleOp.length() > MAX_RULE_OP_CHARS) {
                        valid = false;
                        return;
                    }
                    break;
                default:
                    valid = false;
                    return;
            }
            if (buf.readableBytes() != 0) {
                valid = false;
            }
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    private boolean readRoot(ByteBuf buf) {
        rootPresent = buf.readBoolean();
        if (!rootPresent) {
            return false;
        }
        rootTarget = OrderPacketStacks.read(buf);
        rootAmount = buf.readInt();
        return OrderValidation.validAmount(rootAmount);
    }

    private boolean readItem(ByteBuf buf) {
        itemPresent = buf.readBoolean();
        if (!itemPresent) {
            return false;
        }
        item = OrderPacketStacks.read(buf);
        return true;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(nonce);
        buf.writeByte(operation);
        if (operation == OP_TREE) {
            buf.writeBoolean(rootTarget != null);
            OrderPacketStacks.write(buf, rootTarget);
            buf.writeInt(rootAmount);
        } else if (operation == OP_RECIPES) {
            buf.writeBoolean(item != null);
            OrderPacketStacks.write(buf, item);
            buf.writeInt(page);
            buf.writeInt(pageSize);
        } else if (operation == OP_FIX_RECIPE) {
            buf.writeBoolean(rootTarget != null);
            OrderPacketStacks.write(buf, rootTarget);
            buf.writeInt(rootAmount);
            buf.writeBoolean(item != null);
            OrderPacketStacks.write(buf, item);
            buf.writeBoolean(recipeId != null);
            if (recipeId != null) {
                ByteBufUtils.writeUTF8String(buf, recipeId);
            }
        } else if (operation == OP_FIX_INGREDIENT) {
            buf.writeBoolean(rootTarget != null);
            OrderPacketStacks.write(buf, rootTarget);
            buf.writeInt(rootAmount);
            buf.writeBoolean(item != null);
            OrderPacketStacks.write(buf, item);
            ByteBufUtils.writeUTF8String(buf, ingredientKey == null ? "" : ingredientKey);
            buf.writeByte(choiceKind);
            buf.writeBoolean(choiceItem != null);
            if (choiceItem != null) {
                OrderPacketStacks.write(buf, choiceItem);
            }
        } else if (operation == OP_INGREDIENT) {
            buf.writeBoolean(item != null);
            OrderPacketStacks.write(buf, item);
            ByteBufUtils.writeUTF8String(buf, ingredientKey == null ? "" : ingredientKey);
        } else if (operation == OP_RULE) {
            buf.writeBoolean(item != null);
            OrderPacketStacks.write(buf, item);
            buf.writeInt(page);
            buf.writeInt(pageSize);
            ByteBufUtils.writeUTF8String(buf, ruleOp == null ? "" : ruleOp);
        }
    }

    public boolean isValid() {
        return valid;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public int getNonce() {
        return nonce;
    }

    public byte getOperation() {
        return operation;
    }

    public ItemStack getRootTarget() {
        return rootTarget;
    }

    public int getRootAmount() {
        return rootAmount;
    }

    public ItemStack getItemStack() {
        return item;
    }

    public int getPage() {
        return page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public String getRecipeId() {
        return recipeId;
    }

    public String getIngredientKey() {
        return ingredientKey;
    }

    public String getRuleOp() {
        return ruleOp;
    }

    public byte getChoiceKind() {
        return choiceKind;
    }

    public ItemStack getChoiceItem() {
        return choiceItem;
    }
}
