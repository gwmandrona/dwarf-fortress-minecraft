package io.github.gwmandrona.dfworlds.guild;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Locks, pockets, and what a town does about it. What thieves take is hidden behind locks, apart from what lies in a chest for all to see. */
public final class Thievery {
	/** Days until there is something behind a lock again, and until somebody has something in their pocket again. */
	private static final int REFILLS = 4, FORGETS = 1;
	/** Silver from fences in a day. The piece that goes beyond it is still bought. */
	static final int FENCES = 24;
	private static final double REACH = 5, FRISK = 4;
	private static final int PRACTICE = 4;
	/** Ticks between two looks into the same bag. */
	private static final int LOOKS = 200;
	private static final AttachmentType<Long> PICKED = AttachmentRegistry.createPersistent(GuildModule.id("picked"), Codec.LONG);

	/** Somebody works on a lock. */
	private static final class Session {
		private final BlockPos pos;
		private final int owner;
		private final Tumblers lock;

		private Session(BlockPos pos, int owner, Tumblers lock) {
			this.pos = pos;
			this.owner = owner;
			this.lock = lock;
		}
	}

	private static final Map<UUID, Session> SESSIONS = new HashMap<>();
	private static final Map<UUID, Long> FRISKED = new HashMap<>();

	private Thievery() {}

	static void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().is(GuildModule.TOOLS) || player.isSpectator()) return InteractionResult.PASS;
			BlockEntity block = level.getBlockEntity(hit.getBlockPos());
			if (!(block instanceof Container)) return InteractionResult.PASS;
			if (!(player instanceof ServerPlayer thief)) return InteractionResult.SUCCESS;
			return begin(thief, block) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !(entity instanceof Villager victim) || !player.isCrouching() || !player.getMainHandItem().isEmpty() || player.isSpectator()) return InteractionResult.PASS;
			if (!(player instanceof ServerPlayer thief) || !isPocket(thief, victim)) return InteractionResult.PASS;
			pick(thief, victim);
			return InteractionResult.SUCCESS;
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0) return;
			server.getPlayerList().getPlayers().forEach(player -> {
				if (SESSIONS.containsKey(player.getUUID()) && !isAt(player, SESSIONS.get(player.getUUID()))) stop(player, "You let go of the lock.");
				search(player);
			});
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			SESSIONS.remove(handler.player.getUUID());
			FRISKED.remove(handler.player.getUUID());
		});
	}

	private static Optional<StoryLevel.PlacedSite> townOf(ServerPlayer player) { return StoryModule.storyOf(player.level()).flatMap(story -> story.placeAt(player.getBlockX(), player.getBlockZ())); }

	// --- Being seen ----------------------------------------------------------------------------------------------------------

	/** Blocks from which others would see this player steal. */
	public static double sight(ServerPlayer player, double usual) {
		long day = GuildData.today(player.level());
		int heat = townOf(player).map(place -> GuildData.of(player).heat(place.site().id(), day)).orElse(0);
		double sight = Heat.sight(usual, heat, player.isCrouching(), player.level().getMaxLocalRawBrightness(player.blockPosition()), Secrets.has(player, Secret.SOFT_STEPS));
		return player.isCrouching() ? Math.max(3, sight * PlayerSkills.visibility(player)) : sight;
	}

	/** Called for every theft. @return whether anybody can say who it was */
	public static boolean stole(ServerPlayer player, boolean seen) {
		long day = GuildData.today(player.level());
		if (seen && GuildData.of(player).canVanish(day)) {
			GuildData.change(player, m -> {
				m.vanish(day);
				return null;
			});
			player.level().sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1, player.getZ(), 40, 0.5, 0.8, 0.5, 0.02);
			player.sendOverlayMessage(Component.literal("They saw smoke, and nothing else."));
			seen = false;
		}
		warm(player, seen ? Heat.SEEN : Heat.UNSEEN);
		if (!seen) {
			Progress.did(player, Milestone.STOLE_UNSEEN);
			if (EverydaySkills.learns(player)) PlayerSkills.practice(player, Skill.AMBUSHER, PRACTICE);
			invite(player);
		}
		return seen;
	}

	private static void warm(ServerPlayer player, int heat) {
		long day = GuildData.today(player.level());
		townOf(player).ifPresent(place -> GuildData.change(player, m -> {
			m.setHeat(place.site().id(), day, m.heat(place.site().id(), day) + heat);
			return null;
		}));
	}

	/** Those who live from it notice who is good at it. */
	private static void invite(ServerPlayer player) {
		if (GuildData.of(player).knowsAnyDen()) return;
		int from = townOf(player).map(place -> place.site().id()).orElse(-1);
		if (from < 0) return;
		StoryModule.guilds(player.level()).stream().filter(c -> c.guild().craft().isSecret()).flatMap(c -> c.houses().stream().map(h -> Map.entry(h, c)))
			.min(Comparator.comparingInt(e -> GuildModule.distance(player.level(), from, e.getKey()))).ifPresent(den -> {
				GuildData.change(player, m -> m.showDen(den.getValue().guild().id()));
				player.sendSystemMessage(Component.literal("Somebody has put a note in your pocket: \"Nicely done. Knock at the old storehouse in " + GuildModule.townName(player.level(), den.getKey()) + ". " + den.getValue().guild().title() + ".\"")
					.withStyle(ChatFormatting.GOLD));
				Progress.did(player, Milestone.FOUND_DEN);
			});
	}

	// --- Locks ---------------------------------------------------------------------------------------------------------------

	private static boolean isAt(ServerPlayer player, Session session) {
		return player.isAlive() && player.getMainHandItem().is(GuildModule.TOOLS) && Vec3.atCenterOf(session.pos).closerThan(player.position(), REACH + 1) && player.level().getBlockEntity(session.pos) instanceof Container;
	}

	/** The guild whose chest this is, or null. */
	private static Chapter houseOf(ServerPlayer player, BlockPos pos) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		int site = townOf(player).map(place -> place.site().id()).orElse(-1);
		if (story == null || site < 0) return null;
		for (Craft craft : Craft.values()) if (GuildModule.houseAt(story, site, craft).filter(h -> GuildModule.chestOf(h).equals(pos)).isPresent()) return GuildModule.chapterAt(player.level(), site, craft);
		return null;
	}

	/** Which rival's book lies here, or null. In a town where their house does not stand yet, any lock can hide it. */
	private static Chapter ledgerIn(ServerPlayer player, BlockPos pos) {
		int site = townOf(player).map(place -> place.site().id()).orElse(-1);
		for (GuildTask task : GuildData.of(player).tasks()) {
			if (task.kind() != GuildTask.Kind.LEDGER || task.target() != site || GuildWork.isReady(player, task)) continue;
			Chapter mine = GuildModule.chapter(player.level(), task.guild()), rival = mine == null ? null : GuildModule.chapter(player.level(), mine.guild().rival());
			if (rival == null || !rival.houses().contains(site)) continue;
			Optional<StoryLevel.PlacedPlot> house = StoryModule.storyOf(player.level()).flatMap(story -> GuildModule.houseAt(story, site, rival.guild().craft()));
			if (house.isEmpty() || GuildModule.chestOf(house.get()).equals(pos)) return rival;
		}
		return null;
	}

	/** Puts the tools into a lock. False if this belongs to nobody, and opens as usual. */
	static boolean begin(ServerPlayer player, BlockEntity block) {
		if (!CreatureModule.isDfLevel(player.level()) || !Crime.isOwned(block)) return false;
		BlockPos pos = block.getBlockPos();
		int left = GuildData.of(player.level()).locked(pos.asLong(), GuildData.today(player.level()), REFILLS);
		if (left > 0 && ledgerIn(player, pos) == null) {
			player.sendOverlayMessage(Component.literal("Nothing is left behind this lock. Look again in " + left + (left == 1 ? " day." : " days.")));
			return true;
		}
		Session session = new Session(pos, Crime.ownerOf(block), new Tumblers(Math.clamp(Tumblers.FEWEST + rich(player) + (houseOf(player, pos) == null ? 0 : 1), Tumblers.FEWEST, Tumblers.MOST), player.getRandom().nextLong()));
		SESSIONS.put(player.getUUID(), session);
		show(player, session, -1, "Push the pins up in the right order. A wrong one drops the last that is up.", false);
		return true;
	}

	/** How well people live here, from 0 to 2. */
	private static int rich(ServerPlayer player) {
		return townOf(player).map(place -> switch (place.site().type().toLowerCase(Locale.ROOT)) {
			case "town", "city", "castle", "fortress", "mountain halls", "tower", "dark fortress" -> 2;
			case "hamlet", "camp" -> 0;
			default -> 1;
		}).orElse(0);
	}

	private static void show(ServerPlayer player, Session session, int pushed, String words, boolean over) {
		if (ServerPlayNetworking.canSend(player, LockPayloads.Lock.TYPE)) {
			ItemStack tools = player.getMainHandItem();
			ServerPlayNetworking.send(player, new LockPayloads.Lock(session.lock.pinsSet(), pushed, words, tools.is(GuildModule.TOOLS) ? tools.getMaxDamage() - tools.getDamageValue() : 0, over));
		} else {
			player.sendOverlayMessage(Component.literal(words));
		}
	}

	private static void stop(ServerPlayer player, String words) {
		Session session = SESSIONS.remove(player.getUUID());
		if (session != null) show(player, session, -1, words, true);
	}

	/** For tests: the pin that has to go up next in the lock before somebody, or -1. */
	static int next(ServerPlayer player) { return SESSIONS.containsKey(player.getUUID()) ? SESSIONS.get(player.getUUID()).lock.next() : -1; }

	/** The number comes from the client, so nothing about it is certain. */
	static void push(ServerPlayer player, int pin) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null) return;
		if (pin < 0) {
			SESSIONS.remove(player.getUUID());
			return;
		}
		if (pin >= session.lock.pins()) return;
		if (!isAt(player, session)) {
			stop(player, "You let go of the lock.");
			return;
		}
		// Every scratch is a chance to be seen.
		if (Crime.isWatched(player, session.owner) && Crime.steal(player, session.owner)) {
			stop(player, "Somebody saw you!");
			return;
		}
		ServerLevel level = player.level();
		Tumblers.Answer answer = session.lock.push(pin);
		switch (answer) {
			case SET -> {
				level.playSound(null, session.pos, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS, 0.4F, 1.6F);
				show(player, session, pin, "It holds.", false);
			}
			case ALREADY -> show(player, session, pin, "That one is up.", false);
			case LEFT, RIGHT -> {
				level.playSound(null, session.pos, SoundEvents.TRIPWIRE_CLICK_OFF, SoundSource.PLAYERS, 0.5F, 0.7F);
				if (!Secrets.has(player, Secret.QUICK_FINGERS) || player.getRandom().nextInt(4) == 0) player.getMainHandItem().hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
				if (player.getMainHandItem().isEmpty()) stop(player, "Your tools broke.");
				else show(player, session, pin, answer == Tumblers.Answer.LEFT ? "It falls back. The next one is farther left." : "It falls back. The next one is farther right.", false);
			}
			case OPEN -> open(player, session);
		}
	}

	private static void open(ServerPlayer player, Session session) {
		ServerLevel level = player.level();
		level.playSound(null, session.pos, SoundEvents.CHEST_OPEN, SoundSource.PLAYERS, 0.4F, 1.4F);
		long day = GuildData.today(level);
		List<ItemStack> found = new ArrayList<>();
		Chapter rival = ledgerIn(player, session.pos);
		if (rival != null) found.add(LedgerItem.of(rival.guild()));
		if (GuildData.of(level).locked(session.pos.asLong(), day, REFILLS) == 0) {
			found.add(loot(player, new Random(player.getRandom().nextLong())));
			if (Secrets.works(player, Secret.SHARP_EYE, 3)) found.add(loot(player, new Random(player.getRandom().nextLong())));
			GuildData.of(level).open(session.pos.asLong(), day, REFILLS);
		}
		String what = String.join(" and ", found.stream().map(s -> s.getHoverName().getString().toLowerCase(Locale.ROOT)).toList());
		found.forEach(stack -> Purse.give(player, stack));
		Progress.did(player, Milestone.PICKED_LOCK);
		Crime.steal(player, session.owner);
		stop(player, "It is open. Behind a false bottom lies: " + what + ".");
	}

	private static ItemStack loot(ServerPlayer player, Random dice) {
		int site = townOf(player).map(place -> place.site().id()).orElse(-1);
		return ValuableItem.stack(Valuable.of(dice, rich(player)), site, site < 0 ? "" : GuildModule.townName(player.level(), site));
	}

	// --- Pockets -------------------------------------------------------------------------------------------------------------

	/** True for townspeople who look the other way, or sleep. */
	private static boolean isPocket(ServerPlayer player, Villager victim) {
		if (!CreatureModule.isDfLevel(player.level()) || victim.isBaby() || !victim.isAlive() || MobRoles.civilizationOf(victim) < 0 || MobRoles.of(victim) != Role.CITIZEN || townOf(player).isEmpty()) return false;
		Vec3 to = player.position().subtract(victim.position()).multiply(1, 0, 1).normalize(), ahead = Vec3.directionFromRotation(0, victim.getYHeadRot());
		return victim.isSleeping() || to.dot(ahead) < -0.2;
	}

	static void pick(ServerPlayer player, Villager victim) {
		long day = GuildData.today(player.level());
		Long before = victim.getAttached(PICKED);
		if (before != null && day - before < FORGETS && day >= before) {
			player.sendOverlayMessage(Component.literal("These pockets are empty."));
			return;
		}
		victim.setAttached(PICKED, day);
		double luck = 0.55 + (Secrets.has(player, Secret.QUICK_FINGERS) ? 0.25 : 0) + PlayerSkills.of(player).bonus(Skill.AMBUSHER) * 0.4 + (victim.isSleeping() ? 0.15 : 0);
		if (player.getRandom().nextDouble() >= luck) {
			victim.getLookControl().setLookAt(player);
			player.level().playSound(null, victim.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1, 1);
			player.sendOverlayMessage(Component.literal("They feel your hand!"));
			warm(player, Heat.SEEN);
			Crime.robbed(player, MobRoles.civilizationOf(victim));
			return;
		}
		int copper = 3 + player.getRandom().nextInt(10);
		Money.give(player, copper);
		ItemStack more = player.getRandom().nextInt(12) == 0 ? loot(player, new Random(player.getRandom().nextLong())) : ItemStack.EMPTY;
		Purse.give(player, more);
		player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.4F, 1.5F);
		player.sendOverlayMessage(Component.literal("You take " + Coins.words(copper) + (more.isEmpty() ? "" : " and something precious") + "."));
		if (Crime.isWatched(player, MobRoles.civilizationOf(victim), victim)) {
			Crime.steal(player, MobRoles.civilizationOf(victim), victim);
			return;
		}
		warm(player, Heat.POCKET);
		Progress.did(player, Milestone.STOLE_UNSEEN);
		if (EverydaySkills.learns(player)) PlayerSkills.practice(player, Skill.AMBUSHER, PRACTICE);
		invite(player);
	}

	// --- The law -------------------------------------------------------------------------------------------------------------

	/** Slots with something that was stolen in this town. */
	private static List<Integer> stolen(ServerPlayer player, int site) {
		List<Integer> slots = new ArrayList<>();
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ValuableItem.Loot loot = player.getInventory().getItem(slot).get(ValuableItem.TYPE);
			if (loot != null && loot.site() == site) slots.add(slot);
		}
		return slots;
	}

	/** Where a town talks about thieves, its guards look into bags. @return whether they took something */
	static boolean search(ServerPlayer player) {
		if (!CreatureModule.isDfLevel(player.level()) || player.isSpectator() || player.isCreative()) return false;
		StoryLevel.PlacedSite place = townOf(player).orElse(null);
		if (place == null) return false;
		int site = place.site().id();
		if (GuildData.of(player).heat(site, GuildData.today(player.level())) < Heat.SEARCH) return false;
		List<Integer> stolen = stolen(player, site);
		if (stolen.isEmpty()) return false;
		List<Mob> guards = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(FRISK * 3), mob -> mob.isAlive() && MobRoles.of(mob) == Role.GUARD && mob.hasLineOfSight(player));
		if (guards.isEmpty()) return false;
		long now = player.level().getGameTime();
		if (guards.stream().noneMatch(guard -> guard.distanceTo(player) <= FRISK)) {
			if (now % 100 < 20) player.sendOverlayMessage(Component.literal("A guard is looking at your bag."));
			return false;
		}
		Long last = FRISKED.get(player.getUUID());
		if (last != null && now - last < LOOKS && now >= last) return false;
		FRISKED.put(player.getUUID(), now);
		LivingEntity guard = guards.stream().min(Comparator.comparingDouble(g -> g.distanceToSqr(player))).orElseThrow();
		stolen.forEach(slot -> player.getInventory().setItem(slot, ItemStack.EMPTY));
		player.sendSystemMessage(Component.literal("\"Stop. What have we here?\" The guard takes " + (stolen.size() == 1 ? "what you stole" : "all that you stole") + " in this town.").withStyle(ChatFormatting.RED));
		player.level().playSound(null, guard.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1, 0.8F);
		Crime.robbed(player, MobRoles.civilizationOf(guard));
		return true;
	}

	/** Sells what was stolen. Somebody who knows the piece may live around the corner, so for things from the same town there is only half. */
	static String fence(ServerPlayer player, int here) {
		long day = GuildData.today(player.level());
		int silver = 0, pieces = 0;
		boolean full = false, local = false;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ValuableItem.Loot loot = player.getInventory().getItem(slot).get(ValuableItem.TYPE);
			if (loot == null) continue;
			if (GuildData.of(player).fenced(day) >= FENCES) {
				full = true;
				break;
			}
			double worth = loot.worth() * (Secrets.has(player, Secret.SILVER_TONGUE) ? 1.2 : 1) * (loot.site() == here ? 0.5 : 1);
			local |= loot.site() == here;
			int pay = Math.max(1, (int) Math.round(worth));
			player.getInventory().setItem(slot, ItemStack.EMPTY);
			GuildData.change(player, m -> {
				m.fence(day, pay);
				return null;
			});
			silver += pay;
			pieces++;
		}
		if (pieces == 0) return full ? "I have no coin left today. Come back tomorrow, and do not show that around." : "You have nothing for me. I take what lies behind locks: rings, cups, small boxes. The rest you can sell anywhere.";
		Money.give(player, Coins.silver(silver));
		Progress.did(player, Milestone.SOLD_TO_FENCE);
		return "Lovely. " + Coins.silverWords(silver) + " for " + (pieces == 1 ? "it" : "all of it") + "." + (local ? " It would have been twice as much in another town. Here somebody might know it." : "") + (full ? " For more I have no coin left today." : "");
	}
}
