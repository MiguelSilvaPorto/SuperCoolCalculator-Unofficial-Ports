/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tells the rider's game that his ride began,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), cosmos/GravityLift.java (Start).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public final class LiftRideMessage implements IMessage {

    private LiftRide ride;

    public LiftRideMessage() {}

    public LiftRideMessage(LiftRide ride) {
        this.ride = ride;
    }

    public LiftRide ride() {
        return ride;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        ride = new LiftRide(
            buf.readInt(),
            buf.readInt(),
            buf.readInt(),
            buf.readInt(),
            buf.readDouble(),
            buf.readBoolean(),
            buf.readLong());
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(ride.x);
        buf.writeInt(ride.z);
        buf.writeInt(ride.passMin);
        buf.writeInt(ride.passMax);
        buf.writeDouble(ride.targetY);
        buf.writeBoolean(ride.up);
        buf.writeLong(ride.until);
    }

    public static final class Handler implements IMessageHandler<LiftRideMessage, IMessage> {

        @Override
        public IMessage onMessage(LiftRideMessage message, MessageContext context) {
            GravityMod.proxy.ride(message.ride);
            return null;
        }
    }
}
