package io.github.gwmandrona.dfworlds.hunt;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;

/** Keeps the {@link Bestiary} of each player, and fills it while they watch. It survives death, but another character has their own. */
public final class HuntersBook {
	private static final AttachmentType<List<String>> BOOK = AttachmentRegistry.create(Hunt.id("bestiary"), builder -> builder.persistent(Codec.STRING.listOf()).copyOnDeath());
	/** The id of the kind that a player follows. */
	private static final AttachmentType<String> QUARRY = AttachmentRegistry.create(Hunt.id("quarry"), builder -> builder.persistent(Codec.STRING).copyOnDeath());
	private static final double SIGHT = 32, FAR_SIGHT = 72, UNSEEN = 12;
	private static final int DISCOVERY = 60;

	private HuntersBook() {}

	/** A copy. Changes count only if they are made through {@link #change}. */
	public static Bestiary of(ServerPlayer player) { return Bestiary.read(player.getAttachedOrElse(BOOK, List.of())); }

	/** Changes what a player knows. */
	static <T> T change(ServerPlayer player, Function<Bestiary, T> what) {
		Bestiary book = of(player);
		T answer = what.apply(book);
		List<String> now = book.write();
		if (!now.equals(player.getAttached(BOOK))) player.setAttached(BOOK, now);
		return answer;
	}

	public static void forget(ServerPlayer player) {
		player.removeAttached(BOOK);
		player.removeAttached(QUARRY);
	}

	public static String quarry(ServerPlayer player) { return player.getAttachedOrElse(QUARRY, ""); }

	/** @param id an empty text to follow nothing */
	public static void follow(ServerPlayer player, String id) {
		if (id.isEmpty()) player.removeAttached(QUARRY);
		else player.setAttached(QUARRY, id);
	}

	static void study(ServerPlayer player, Species species, int points) { change(player, book -> news(player, species, book.study(species, points))); }

	/** Tells a player what they have just understood. @return whether there was anything */
	static boolean news(ServerPlayer player, Species species, List<Fact> learned) {
		boolean any = false;
		for (Fact fact : learned) {
			// There would be no end to it.
			if (fact == Fact.LOOKS) continue;
			player.sendSystemMessage(Component.literal(Pages.news(Quarries.world(player.level()), species, fact)).withStyle(ChatFormatting.GOLD));
			if (EverydaySkills.learns(player)) PlayerSkills.practice(player, Skill.HUNTER, DISCOVERY);
			if (fact == Fact.OPENING || fact == Fact.BANE || fact == Fact.FRAILTY) Progress.did(player, Milestone.KNOWS_WEAKNESS);
			any = true;
		}
		if (any) player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.7F, 1.1F);
		return any;
	}

	/** Tells somebody a fact. @return false if they know it */
	static boolean teach(ServerPlayer player, Species species, Fact fact) { return change(player, book -> book.learn(species, fact)); }

	/** Somebody tells a player how to hurt a beast. */
	public static void teachWeakness(ServerPlayer player, Species species) {
		change(player, book -> news(player, species, java.util.stream.Stream.of(Fact.OPENING, Fact.BANE, Fact.FRAILTY).filter(fact -> book.learn(species, fact)).toList()));
	}

	/** Called once a second. */
	static void watch(ServerPlayer player) {
		if (player.isSpectator() || !player.isAlive() || !CreatureModule.isDfLevel(player.level())) return;
		boolean scoping = player.isScoping();
		if (!(ProjectileUtil.getHitResultOnViewVector(player, e -> e instanceof Mob && e.isPickable() && !e.isPassengerOfSameVehicle(player), scoping ? FAR_SIGHT : SIGHT) instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Mob beast)) return;
		if (!beast.isAlive()) {
			Carcasses.look(player, beast);
			return;
		}
		Species species = Quarries.of(beast);
		if (species == null) return;
		boolean hidden = beast.getTarget() != player && (player.isCrouching() || scoping && player.distanceTo(beast) > UNSEEN);
		int points = (scoping ? 2 : 1) * (hidden ? 2 : 1);
		boolean told = change(player, book -> news(player, species, book.study(species, points)));
		double progress = scoping || player.isCrouching() ? of(player).progress(species) : -1;
		if (!told && progress >= 0) {
			int full = (int) (progress * 8);
			player.sendOverlayMessage(Component.literal("You study the " + species.title() + "  ").append(Component.literal("■".repeat(full)).withStyle(ChatFormatting.GOLD)).append(Component.literal("■".repeat(8 - full)).withStyle(ChatFormatting.DARK_GRAY)));
		}
	}
}
