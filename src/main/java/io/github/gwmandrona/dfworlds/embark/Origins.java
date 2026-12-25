package io.github.gwmandrona.dfworlds.embark;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.Optional;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Where each player's character comes from. Saved with the player, and kept through death. */
public final class Origins {
	/**
	 * @param civId the civilization the character belongs to
	 * @param race creature id of its people in upper case
	 */
	public record Origin(int siteId, int civId, String race) {
		private static final Origin NONE = new Origin(-1, -1, "");
		private static final Codec<Origin> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("site").forGetter(Origin::siteId),
			Codec.INT.fieldOf("civilization").forGetter(Origin::civId),
			Codec.STRING.fieldOf("race").forGetter(Origin::race)
		).apply(i, Origin::new));
	}

	private static final AttachmentType<Origin> ORIGIN = AttachmentRegistry.create(id("origin"),
		builder -> builder.persistent(Origin.CODEC).copyOnDeath());
	/** Set on a new player until they have chosen, so that leaving halfway brings the choice back next time. */
	private static final AttachmentType<Boolean> CHOOSING = AttachmentRegistry.create(id("choosing_origin"),
		builder -> builder.persistent(Codec.BOOL).copyOnDeath());

	private Origins() {
	}

	/** Loads the class, which registers its data. */
	static void init() {
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}

	/** Empty for an outsider, and for anyone who never chose. */
	public static Optional<Origin> of(ServerPlayer player) {
		return Optional.ofNullable(player.getAttached(ORIGIN)).filter(origin -> origin.siteId() >= 0);
	}

	public static boolean isChoosing(ServerPlayer player) {
		return player.hasAttached(CHOOSING);
	}

	static void startChoosing(ServerPlayer player) {
		player.setAttached(CHOOSING, true);
	}

	static void forget(ServerPlayer player) {
		player.removeAttached(ORIGIN);
	}

	/** @param origin null for an outsider */
	static void choose(ServerPlayer player, Origin origin) {
		player.setAttached(ORIGIN, origin == null ? Origin.NONE : origin);
		player.removeAttached(CHOOSING);
	}
}
