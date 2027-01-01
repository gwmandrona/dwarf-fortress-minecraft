package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.guild.Thievery;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.story.Property;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;

/** Attacks, killings and theft. A civilization only holds against a player what one of its people saw. */
public final class Crime {
	private static final double WITNESS_RANGE = 24;
	/** One beating is one assault, however many blows it takes. */
	private static final int SAME_ASSAULT_TICKS = 600;

	/** The civilization that owns what is inside a container. */
	private static final AttachmentType<Integer> OWNER =
		AttachmentRegistry.createPersistent(CreatureData.id("owner"), Codec.INT);

	/** Someone saw a player do something. Called after it has changed what the civilization thinks of them. */
	@FunctionalInterface
	public interface Witnessed {
		void seen(ServerPlayer player, int civId, Reputation.Deed deed);
	}

	public static final Event<Witnessed> WITNESSED = EventFactory.createArrayBacked(Witnessed.class, listeners -> (player, civId, deed) -> {
		for (Witnessed listener : listeners) {
			listener.seen(player, civId, deed);
		}
	});

	private record OpenContainer(AbstractContainerMenu menu, Container container, int owner, Map<Item, Integer> before) {
	}

	private static final Map<ServerPlayer, OpenContainer> OPEN = new WeakHashMap<>();
	private static final Map<LivingEntity, Long> LAST_ASSAULT = new WeakHashMap<>();
	/** Townspeople who attacked a player without being hurt first, and whom they attacked. */
	private static final Map<LivingEntity, UUID> AGGRESSORS = new WeakHashMap<>();

	private Crime() {
	}

	/** Makes taking things from this container theft. */
	public static void markOwned(BlockEntity container, int civId) {
		container.setAttached(OWNER, civId);
	}

	/** Whoever has this container now may take what is in it. */
	public static void release(BlockEntity container) {
		container.removeAttached(OWNER);
	}

	/** The people who mind if this player takes things from here, or -1. */
	private static int ownerOf(ServerPlayer player, BlockEntity block) {
		return isOwned(block) ? block.getAttached(OWNER) : Property.guardedAgainst(player, block.getBlockPos());
	}

	/** True if taking things from this block is theft. */
	public static boolean isOwned(BlockEntity block) {
		return block.hasAttached(OWNER);
	}

	/** The civilization that this belongs to. Only for what {@link #isOwned}. */
	public static int ownerOf(BlockEntity block) { return block.getAttached(OWNER); }

	/** The player took something out of this block by other means than its own screen. */
	public static void took(ServerPlayer player, BlockEntity from) {
		if (isOwned(from) && CreatureModule.isDfLevel(player.level())) {
			report(player, from.getAttached(OWNER), Reputation.Deed.THEFT, null);
		}
	}

	/** The player took what a trader of this civilization had with them. */
	public static void robbed(ServerPlayer player, int civId) {
		hold(player, civId, Reputation.Deed.THEFT);
	}

	/** Everyone who sees the player with the dead and minds. Their civilizations hold it against the player. */
	static List<Mob> sawNecromancy(ServerPlayer player) {
		ExportedWorld export = ExportedWorld.of(player.level());
		List<Mob> witnesses = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(WITNESS_RANGE), mob -> {
			Role role = MobRoles.of(mob);
			// Goblins see nothing wrong with it.
			return mob.isAlive() && !isGoblin(export, MobRoles.civilizationOf(mob)) && (role == Role.CITIZEN || role == Role.GUARD || role == Role.SOLDIER) && MobRoles.civilizationOf(mob) != Allegiance.NO_CIV
				&& !Companions.isCompanionOf(mob, player) && mob.hasLineOfSight(player);
		});
		witnesses.stream().map(mob -> Standing.peopleOf(player.level(), MobRoles.civilizationOf(mob))).distinct()
			.forEach(civ -> hold(player, civ, Reputation.Deed.NECROMANCY));
		return witnesses;
	}

	private static boolean isGoblin(ExportedWorld export, int groupId) {
		Entity group = export.lookup().civilizationOf(export.world().entity(groupId));
		return group != null && group.race().equals("GOBLIN");
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (source.getEntity() instanceof ServerPlayer player && taken > 0 && isVictim(victim, player) && !(victim.isAlive() && Challenge.isStray(player, victim))) {
				assault(player, victim);
			}
			if (victim instanceof ServerPlayer player && taken > 0 && source.getEntity() instanceof LivingEntity attacker
					&& MobRoles.of(attacker) == Role.CITIZEN && !LAST_ASSAULT.containsKey(attacker)) {
				AGGRESSORS.put(attacker, player.getUUID());
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (source.getEntity() instanceof ServerPlayer player && CreatureModule.isDfLevel(player.level())) {
				killed(player, victim);
			}
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer thief && CreatureModule.isDfLevel(thief.level())
					&& blockEntity != null && ownerOf(thief, blockEntity) >= 0 && (blockEntity instanceof Container container && !container.isEmpty()
						|| blockEntity instanceof LecternBlockEntity lectern && lectern.hasBook())) {
				if (!isOwned(blockEntity)) {
					Property.robbed(thief, pos);
				}
				report(thief, ownerOf(thief, blockEntity), Reputation.Deed.THEFT, null);
			}
			return true;
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(Crime::watchContainer));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			// Named people are handled where their conversations are.
			if (player instanceof ServerPlayer visitor && entity instanceof Villager villager
					&& CreatureModule.isDfLevel(visitor.level()) && !NamedCreatures.isNamedFigure(villager)
					&& Standing.isEnemy(visitor, MobRoles.civilizationOf(villager))) {
				visitor.sendOverlayMessage(Component.literal("They want nothing to do with you."));
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});
	}

	/** True if hurting this creature is a crime, not self-defense or war. */
	static boolean isVictim(LivingEntity victim, ServerPlayer player) {
		Role role = MobRoles.of(victim);
		return CreatureModule.isDfLevel(player.level())
			// Whoever strikes a vampire was right, whatever name they went by.
			&& !victim.entityTags().contains(Curses.MASK_TAG)
			&& (role == Role.CITIZEN || role == Role.GUARD)
			&& MobRoles.civilizationOf(victim) != Allegiance.NO_CIV
			&& !player.getUUID().equals(AGGRESSORS.get(victim))
			// Guards of a town that the player's army attacks are soldiers like others.
			&& !(role == Role.GUARD && Soldiers.isFoe(player, MobRoles.civilizationOf(victim)))
			&& !(victim instanceof Mob mob && mob.getTarget() == player && Standing.isEnemy(player, MobRoles.civilizationOf(victim)));
	}

	private static void assault(ServerPlayer player, LivingEntity victim) {
		long now = victim.level().getGameTime();
		Long last = LAST_ASSAULT.get(victim);
		if (last != null && now - last < SAME_ASSAULT_TICKS) {
			return;
		}
		// A victim who dies from the first blow cannot tell anyone.
		if (victim.isAlive() || isSeen(player, MobRoles.civilizationOf(victim), victim)) {
			LAST_ASSAULT.put(victim, now);
			hold(player, MobRoles.civilizationOf(victim), Reputation.Deed.ASSAULT);
		}
	}

	private static void killed(ServerPlayer player, LivingEntity victim) {
		int civ = MobRoles.civilizationOf(victim);
		if (isVictim(victim, player) || Surrender.hasSurrendered(victim)) {
			report(player, civ, Reputation.Deed.MURDER, victim);
		}
		Role role = MobRoles.of(victim);
		if (role == null || Surrender.hasSurrendered(victim)) {
			return;
		}
		if (role == Role.SOLDIER) {
			report(player, civ, Reputation.Deed.KILLED_SOLDIER, victim);
		}
		if (role == Role.SOLDIER || role.isGoblinSide()) {
			Standing.pleaseEnemiesOf(player, civ);
		}
	}

	/** Drinking someone's blood. They sleep through it, so only others can tell. */
	public static void drankFrom(ServerPlayer player, LivingEntity victim) {
		if (isVictim(victim, player)) {
			report(player, MobRoles.civilizationOf(victim), Reputation.Deed.ASSAULT, victim);
		}
	}

	/** Breaking the altar of a temple. */
	public static void desecrated(ServerPlayer player, int civId) {
		report(player, civId, Reputation.Deed.DESECRATION, null);
	}

	/** True if somebody would see the player steal now. */
	public static boolean isWatched(ServerPlayer player, int civId) { return isWatched(player, civId, null); }

	/** The same, without the one it is taken from. */
	public static boolean isWatched(ServerPlayer player, int civId, LivingEntity victim) { return isSeen(player, civId, victim, Thievery.sight(player, WITNESS_RANGE)); }

	/** The player stole something. True if it is held against them. */
	public static boolean steal(ServerPlayer player, int civId) { return report(player, civId, Reputation.Deed.THEFT, null); }

	public static boolean steal(ServerPlayer player, int civId, LivingEntity victim) { return report(player, civId, Reputation.Deed.THEFT, victim); }

	private static boolean report(ServerPlayer player, int civId, Reputation.Deed deed, LivingEntity victim) {
		boolean seen = deed == Reputation.Deed.THEFT ? Thievery.stole(player, isWatched(player, civId, victim)) : isSeen(player, civId, victim);
		if (seen) {
			hold(player, civId, deed);
		}
		return seen;
	}

	private static void hold(ServerPlayer player, int civId, Reputation.Deed deed) {
		Standing.change(player, civId, deed.change());
		WITNESSED.invoker().seen(player, civId, deed);
	}

	private static boolean isSeen(ServerPlayer player, int civId, LivingEntity victim) { return isSeen(player, civId, victim, WITNESS_RANGE); }

	private static boolean isSeen(ServerPlayer player, int civId, LivingEntity victim, double range) {
		return !player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(range),
			mob -> mob != victim && mob.isAlive() && MobRoles.civilizationOf(mob) == civId && mob.hasLineOfSight(player)).isEmpty();
	}

	/** Compares an owned container's contents from when a player opens it to when they close it. */
	private static void watchContainer(ServerPlayer player) {
		OpenContainer open = OPEN.get(player);
		AbstractContainerMenu menu = player.containerMenu;
		if (open != null && open.menu() != menu) {
			OPEN.remove(player);
			Map<Item, Integer> after = contents(open.container());
			boolean tookSomething = open.before().entrySet().stream()
				.anyMatch(entry -> after.getOrDefault(entry.getKey(), 0) < entry.getValue());
			if (tookSomething) {
				if (open.container() instanceof BlockEntity block && !isOwned(block)) {
					Property.robbed(player, block.getBlockPos());
				}
				report(player, open.owner(), Reputation.Deed.THEFT, null);
			}
			open = null;
		}
		if (open == null && menu != player.inventoryMenu && !menu.slots.isEmpty()
				&& menu.slots.getFirst().container instanceof BlockEntity block
				&& block.getLevel() instanceof ServerLevel level && CreatureModule.isDfLevel(level) && ownerOf(player, block) >= 0) {
			Container container = menu.slots.getFirst().container;
			OPEN.put(player, new OpenContainer(menu, container, ownerOf(player, block), contents(container)));
		}
	}

	private static Map<Item, Integer> contents(Container container) {
		Map<Item, Integer> counts = new HashMap<>();
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (!stack.isEmpty()) {
				counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
			}
		}
		return counts;
	}
}
