package io.github.gwmandrona.dfworlds.kitchen;

import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** What the client and server say to each other about cooking. A client only hears of recipes that its player knows. */
public final class KitchenPayloads {
	private KitchenPayloads() {}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Pot.TYPE, Pot.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Book.TYPE, Book.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
	}

	public enum Deed {
		/** Puts in one of what is in this slot of the pack. */
		PUT,
		/** Takes out one thing by its place. */
		TAKE_OUT, COOK, COLLECT,
		/** Puts in what the recipe with this key takes. */
		FILL, LEAVE,
		/** Asks for the cookbook, away from any pot. */
		BOOK
	}

	/** @param recipe only for {@link Deed#FILL} */
	public record Act(BlockPos pos, Deed deed, int number, String recipe) implements CustomPacketPayload {
		public static final Type<Act> TYPE = new Type<>(Cookery.id("kitchen_act"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((buffer, act) -> {
			buffer.writeBlockPos(act.pos);
			buffer.writeEnum(act.deed);
			buffer.writeVarInt(act.number);
			buffer.writeUtf(act.recipe, 100);
		}, buffer -> new Act(buffer.readBlockPos(), buffer.readEnum(Deed.class), buffer.readVarInt(), buffer.readUtf(100)));

		@Override
		public Type<Act> type() { return TYPE; }
	}

	/**
	 * What a pot looks like now.
	 *
	 * @param expected what will come out as far as the player knows, or nothing
	 * @param work     how much is done, from 0 to 1. 0 if there is no fire.
	 * @param opens    true if the player just came to it
	 */
	public record Pot(BlockPos pos, List<ItemStack> parts, ItemStack made, ItemStack expected, float work, String word, boolean opens) implements CustomPacketPayload {
		public static final Type<Pot> TYPE = new Type<>(Cookery.id("cooking_pot"));
		private static final StreamCodec<RegistryFriendlyByteBuf, List<ItemStack>> STACKS = ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list());
		public static final StreamCodec<RegistryFriendlyByteBuf, Pot> CODEC = StreamCodec.of((buffer, p) -> {
			buffer.writeBlockPos(p.pos);
			STACKS.encode(buffer, p.parts);
			ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, p.made);
			ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, p.expected);
			buffer.writeFloat(p.work);
			buffer.writeUtf(p.word);
			buffer.writeBoolean(p.opens);
		}, b -> new Pot(b.readBlockPos(), STACKS.decode(b), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readFloat(), b.readUtf(), b.readBoolean()));

		@Override
		public Type<Pot> type() { return TYPE; }
	}

	/** @param opens true if the player wants to read it now */
	public record Book(List<Recipe> recipes, boolean opens) implements CustomPacketPayload {
		public static final Type<Book> TYPE = new Type<>(Cookery.id("cookbook"));
		private static final StreamCodec<RegistryFriendlyByteBuf, List<Recipe>> RECIPES = ByteBufCodecs.fromCodecWithRegistries(Codecs.RECIPE.listOf());
		public static final StreamCodec<RegistryFriendlyByteBuf, Book> CODEC = StreamCodec.of((buffer, b) -> {
			RECIPES.encode(buffer, b.recipes);
			buffer.writeBoolean(b.opens);
		}, b -> new Book(RECIPES.decode(b), b.readBoolean()));

		@Override
		public Type<Book> type() { return TYPE; }
	}

	static void sendBook(ServerPlayer player, boolean opens) {
		if (ServerPlayNetworking.canSend(player, Book.TYPE)) ServerPlayNetworking.send(player, new Book(Cookbook.of(player), opens));
	}
}
