package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.ui.Payloads;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What client and server tell each other about a lock that somebody works on. Only the server knows the right order. */
public final class LockPayloads {
	/** @param pin counted from the left, or -1 if they let go */
	public record Push(int pin) implements CustomPacketPayload {
		public static final Type<Push> TYPE = new Type<>(GuildModule.id("lock_push"));
		public static final StreamCodec<FriendlyByteBuf, Push> CODEC = StreamCodec.of((buffer, push) -> buffer.writeByte(push.pin), buffer -> new Push(buffer.readByte()));

		@Override
		public Type<Push> type() { return TYPE; }
	}

	/**
	 * @param set    for each pin whether it is up
	 * @param pushed the last one, or -1
	 * @param words  what the fingers feel
	 * @param left   how much the tools can still take
	 * @param over   true if there is nothing more to push
	 */
	public record Lock(List<Boolean> set, int pushed, String words, int left, boolean over) implements CustomPacketPayload {
		public static final Type<Lock> TYPE = new Type<>(GuildModule.id("lock"));
		public static final StreamCodec<FriendlyByteBuf, Lock> CODEC = StreamCodec.of((buffer, lock) -> {
			Payloads.writeList(buffer, lock.set, FriendlyByteBuf::writeBoolean);
			buffer.writeByte(lock.pushed);
			buffer.writeUtf(lock.words);
			buffer.writeVarInt(lock.left);
			buffer.writeBoolean(lock.over);
		}, buffer -> new Lock(Payloads.readList(buffer, FriendlyByteBuf::readBoolean), buffer.readByte(), buffer.readUtf(), buffer.readVarInt(), buffer.readBoolean()));

		@Override
		public Type<Lock> type() { return TYPE; }
	}

	private LockPayloads() {}

	static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Push.TYPE, Push.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Lock.TYPE, Lock.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Push.TYPE, (push, context) -> Thievery.push(context.player(), push.pin()));
	}
}
