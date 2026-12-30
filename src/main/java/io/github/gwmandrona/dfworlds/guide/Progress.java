package io.github.gwmandrona.dfworlds.guide;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.story.Milestones;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * What each player has come across. It opens sealed parts of the {@link Guide}, points out pages that have become useful,
 * and ticks off the {@link Walkthrough}.
 */
public final class Progress {
	/** Everything any of the player's characters has come across. What somebody knows, they know. */
	private static final AttachmentType<Set<String>> KNOWN = set("guide_known");
	/** The same for the character they are now. */
	private static final AttachmentType<Set<String>> DONE = set("guide_done");
	private static final AttachmentType<Set<String>> READ = set("guide_read");

	private static final int CHECK_TICKS = 20;
	/** What history remembers is looked up only once in this many checks. */
	private static final int SELDOM = 10;
	/** Time between two pages that are pointed out, so that nobody is buried in them. The latest comes first. */
	private static final int PAUSE = 60 * 20;
	private static final double SIGHT = 32, NEAR = 8;

	private static final Set<String> WATCHED = Walkthrough.watched().stream().map(Mark::toString).collect(Collectors.toUnmodifiableSet());

	/** A player who respawns is a new object, and is told everything again. */
	private static final Map<ServerPlayer, Watch> WATCHES = new WeakHashMap<>();

	private static final class Watch {
		private int checks;
		private boolean told;
		private long nextHint;
		private final Deque<String> hints = new ArrayDeque<>();
	}

	private Progress() {
	}

	private static AttachmentType<Set<String>> set(String name) {
		Codec<Set<String>> codec = Codec.STRING.listOf().xmap(LinkedHashSet::new, List::copyOf);
		return AttachmentRegistry.create(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name), builder -> builder.persistent(codec).copyOnDeath());
	}

	static void init() {
		GuidePayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(GuidePayloads.Read.TYPE, (read, context) -> {
			if (Guide.book().page(read.page()).isPresent()) {
				read(context.player(), read.page());
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if ((server.getTickCount() + player.getId()) % CHECK_TICKS == 0) {
					check(player);
				}
			}
		});
	}

	/** Something has happened to a player. Things that can be seen at any time later belong into {@link Milestones} instead. */
	public static void did(ServerPlayer player, Milestone milestone) {
		learn(player, Set.of(new Mark(Mark.Kind.DID, milestone.id()).toString()));
	}

	/** Everything this player has come across, as {@link Mark}s. */
	public static Set<String> known(ServerPlayer player) {
		return player.getAttachedOrElse(KNOWN, Set.of());
	}

	/** The same for the character they are now. */
	public static Set<String> done(ServerPlayer player) {
		return player.getAttachedOrElse(DONE, Set.of());
	}

	/** Looks at what is around the player and how they stand. Public for tests. */
	public static void check(ServerPlayer player) {
		if (player.isDeadOrDying() || player.isSpectator() || Origins.isChoosing(player) || !CreatureModule.isDfLevel(player.level()) && !Underworld.is(player.level())) {
			return;
		}
		Watch watch = WATCHES.computeIfAbsent(player, p -> new Watch());
		// Nobody needs to hear of all they have done before there was a guide.
		boolean silent = !player.hasAttached(KNOWN);
		Set<String> found = new HashSet<>();
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (!stack.isEmpty()) {
				found.add("item " + BuiltInRegistries.ITEM.getKey(stack.getItem()));
			}
		}
		seen(player, found);
		Milestones.of(player).forEach(milestone -> found.add("did " + milestone.id()));
		if (watch.checks++ % SELDOM == 0) {
			Milestones.remembered(player).forEach(milestone -> found.add("did " + milestone.id()));
		}
		learn(player, found);
		if (silent) {
			watch.hints.clear();
			if (!player.hasAttached(KNOWN)) {
				player.setAttached(KNOWN, Set.of());
			}
		}
		if (!watch.told) {
			tell(player);
		}
		hint(player, watch);
	}

	private static void seen(ServerPlayer player, Set<String> found) {
		HitResult hit = ProjectileUtil.getHitResultOnViewVector(player, entity -> entity.isAlive() && !entity.isSpectator() && !entity.isPassengerOfSameVehicle(player), SIGHT);
		if (hit instanceof EntityHitResult entity) {
			found.add("entity " + BuiltInRegistries.ENTITY_TYPE.getKey(entity.getEntity().getType()));
			if (entity.getEntity() instanceof LivingEntity body) {
				Role role = MobRoles.of(body);
				if (role != null) {
					found.add("role " + role.name());
				}
			}
		} else if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK && hit.getLocation().closerThan(player.getEyePosition(), NEAR)) {
			found.add("block " + BuiltInRegistries.BLOCK.getKey(player.level().getBlockState(block.getBlockPos()).getBlock()));
		}
	}

	private static void learn(ServerPlayer player, Collection<String> marks) {
		Set<String> known = known(player), done = done(player);
		List<String> forCharacter = marks.stream().filter(mark -> WATCHED.contains(mark) && !done.contains(mark)).toList();
		if (forCharacter.isEmpty()) {
			return;
		}
		player.setAttached(DONE, with(done, forCharacter));
		List<String> fresh = forCharacter.stream().filter(mark -> !known.contains(mark)).toList();
		if (!fresh.isEmpty()) {
			player.setAttached(KNOWN, with(known, fresh));
			Deque<String> hints = WATCHES.computeIfAbsent(player, p -> new Watch()).hints;
			Set<String> read = player.getAttachedOrElse(READ, Set.of());
			for (Guide.Page page : Guide.book().openedBy(fresh)) {
				// Whoever read it before it opened has not seen all of it.
				boolean more = page.sections().stream().flatMap(section -> section.seals().stream()).anyMatch(seal -> fresh.contains(seal.toString()));
				if (more) {
					forgetPage(player, page.id());
				}
				if ((more || !read.contains(page.id())) && !hints.contains(page.id())) {
					hints.add(page.id());
				}
			}
		}
		tell(player);
	}

	private static Set<String> with(Set<String> before, Collection<String> more) {
		Set<String> all = new LinkedHashSet<>(before);
		all.addAll(more);
		return all;
	}

	private static void hint(ServerPlayer player, Watch watch) {
		long now = player.level().getGameTime();
		if (watch.hints.isEmpty() || now < watch.nextHint || !ServerPlayNetworking.canSend(player, GuidePayloads.Hint.TYPE)) {
			return;
		}
		watch.nextHint = now + PAUSE;
		ServerPlayNetworking.send(player, new GuidePayloads.Hint(watch.hints.pollLast()));
	}

	private static void read(ServerPlayer player, String page) {
		Set<String> read = player.getAttachedOrElse(READ, Set.of());
		if (!read.contains(page)) {
			player.setAttached(READ, with(read, List.of(page)));
		}
		Watch watch = WATCHES.get(player);
		if (watch != null) {
			watch.hints.remove(page);
		}
	}

	private static void forgetPage(ServerPlayer player, String page) {
		Set<String> read = new LinkedHashSet<>(player.getAttachedOrElse(READ, Set.of()));
		if (read.remove(page)) {
			player.setAttached(READ, read);
		}
	}

	private static void tell(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, GuidePayloads.Now.TYPE)) {
			WATCHES.computeIfAbsent(player, p -> new Watch()).told = true;
			ServerPlayNetworking.send(player, new GuidePayloads.Now(new ArrayList<>(known(player)), new ArrayList<>(done(player)),
				new ArrayList<>(player.getAttachedOrElse(READ, Set.of()))));
		}
	}

	/** A new character begins the walkthrough again. What the player has learned stays with them. */
	static void forget(ServerPlayer player) {
		player.removeAttached(DONE);
		tell(player);
	}
}
