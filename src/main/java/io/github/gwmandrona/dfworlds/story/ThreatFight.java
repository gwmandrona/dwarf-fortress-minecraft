package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.creature.Foes;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.doom.Defiance;
import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.doom.DoomData;
import io.github.gwmandrona.dfworlds.doom.DoomModule;
import io.github.gwmandrona.dfworlds.hunt.Wounds;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.model.Entity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The fight at the seat of the great threat. It wakes when somebody comes close, and calls its host when it is hurt. Whoever does not want to kill it can bind it with
 * four shards, or lay it to rest with the right thing on its altar. Both mean to hold out for a while. Nobody is there any more once all players have left.
 */
final class ThreatFight {
	/** Blocks from the middle: where it wakes, where players still count, and how near they have to stay to the altar. */
	private static final int WAKES = 15, ARENA = 44, ALTAR = 9;
	/** Ticks. */
	private static final int GIVES_UP = 200, REST = 600, SHIELDED = 500, OPEN = 300, WARNING = 30, PAUSE = 170, WAVES = 240, SLIPS = 140;
	private static final int CROWD = 16, SOLDIERS = 8;
	private static final Map<LivingEntity, ThreatFight> FIGHTS = new WeakHashMap<>();

	/** Where a blow will land, and when. */
	private record Mark(Vec3 at, double radius, long when) {}

	private enum Vigil { NONE, BIND, APPEASE }

	private final Threat threat;
	private final ServerLevel level;
	private final DoomData data;
	private final ThreatPlaces places;
	private Mob foe;
	private ServerBossEvent bar;
	private final List<Mob> host = new ArrayList<>(), soldiers = new ArrayList<>();
	private final List<Mark> marks = new ArrayList<>();
	private Vigil vigil = Vigil.NONE;
	private int vigilLeft, away, alone, phase;
	private long restsUntil, openUntil, shieldedUntil, nextBlow, nextWave, toldAt;

	ThreatFight(Threat threat, ServerLevel level, DoomData data, ThreatPlaces places) {
		this.threat = threat;
		this.level = level;
		this.data = data;
		this.places = places;
	}

	boolean isOn() { return foe != null; }
	boolean isFoe(Mob mob) { return mob != null && mob == foe; }
	/** For tests. */
	Mob foe() { return foe; }
	/** Ticks until it is bound or at rest, or -1. */
	int vigilLeft() { return vigil == Vigil.NONE ? -1 : vigilLeft; }

	private BlockPos middle() { return data.place(DoomData.SEAT); }
	private long now() { return level.getGameTime(); }

	static float damageTo(LivingEntity victim, float damage) {
		ThreatFight fight = FIGHTS.get(victim);
		return fight == null || fight.foe != victim ? damage : damage * fight.share();
	}

	/** What part of a blow gets through right now. */
	private float share() {
		if (vigil == Vigil.APPEASE) return 0;
		if (now() < openUntil) return 1;
		boolean shielded = now() < shieldedUntil;
		if (now() - toldAt > 200 && (shielded || threat.doom() != null && threat.doom().exposed() < 0.9)) {
			toldAt = now();
			people().forEach(p -> p.sendOverlayMessage(Component.literal(shielded ? "Its host shields it. Strike them down first, or use a shard." : "Its footholds take the edge off every blow.")));
		}
		return (shielded ? 0.1F : 1) * (threat.doom() == null ? 1 : (float) threat.doom().exposed());
	}

	private double distance(net.minecraft.world.entity.Entity who) { return Math.hypot(who.getX() - middle().getX() - 0.5, who.getZ() - middle().getZ() - 0.5); }

	private List<ServerPlayer> people() {
		return middle() == null ? List.of() : level.players().stream().filter(p -> p.isAlive() && !p.isSpectator() && Math.abs(p.getY() - middle().getY()) < 32 && distance(p) < ARENA).toList();
	}

	void tick() {
		if (!data.isBuilt(DoomData.SEAT)) return;
		if (foe == null) {
			if (now() % 10 == 0 && now() >= restsUntil && level.getDifficulty() != Difficulty.PEACEFUL && people().stream().anyMatch(p -> distance(p) < WAKES && p.getY() > middle().getY() - 4)) wake();
			return;
		}
		if (foe.isRemoved() || level.getDifficulty() == Difficulty.PEACEFUL) {
			close();
			return;
		}
		List<ServerPlayer> people = people();
		away = people.isEmpty() ? away + 1 : 0;
		if (away > GIVES_UP) {
			close();
			return;
		}
		if (people.isEmpty() || !foe.isAlive()) return;
		if (now() % 5 == 0) show(people);
		if (distance(foe) > ThreatPlaces.SEAT + 3 || foe.getY() < middle().getY() - 5) bring();
		if (vigil != Vigil.NONE) hold(people);
		if (foe == null || vigil == Vigil.APPEASE) return;
		if ((foe.getTarget() == null || !foe.getTarget().isAlive()) && now() % 10 == 0) people.stream().filter(p -> !p.isCreative()).min(Comparator.comparingDouble(foe::distanceToSqr)).ifPresent(foe::setTarget);
		phases();
		blows(people);
	}

	// --- Beginning and end -------------------------------------------------------------------------------------------

	/** It rises, with everyone who fights on either side. */
	boolean wake() {
		Doom doom = threat.doom();
		if (doom == null || foe != null || middle() == null) return false;
		List<ServerPlayer> people = people();
		BlockPos stand = ThreatPlaces.stand(middle()), pos = threat.footing(stand, 0, 4);
		foe = Foes.spawnFoe(level, pos == null ? stand : pos, doom, doom.health() * (1 + 0.5 * Math.max(0, people.size() - 1)));
		if (foe == null) return false;
		FIGHTS.put(foe, this);
		bar = new ServerBossEvent(foe.getUUID(), Component.literal(threat.foeName() + ", " + doom.title()), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_6);
		phase = 0;
		away = 0;
		openUntil = shieldedUntil = 0;
		nextBlow = now() + PAUSE;
		for (ServerPlayer player : people) Threat.announce(player, threat.foeName(), Names.sentences(doom.title()));
		level.playSound(null, foe.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 5, 0.6F);
		wave(2 + doom.stage());
		rally(doom);
		if (data.lit() == 4) begin(Vigil.BIND);
		return true;
	}

	/** Those who swore to fight are there. */
	private void rally(Doom doom) {
		for (int ally : doom.allies().stream().sorted().toList()) {
			String race = threat.story().history().entity(ally).map(Entity::race).orElse("");
			// Goblins keep their word, but they do not fight beside anyone.
			if (race.isEmpty() || race.equalsIgnoreCase("GOBLIN")) continue;
			for (int i = 0; i < 2 && soldiers.size() < SOLDIERS; i++) {
				BlockPos pos = threat.footing(middle().offset(0, 1, 14), 0, 7);
				Mob soldier = pos == null ? null : NamedCreatures.spawnSoldier(level, pos, null, ally, race);
				if (soldier == null) continue;
				Loot.markWorthless(soldier);
				soldier.setTarget(foe);
				soldiers.add(soldier);
			}
		}
		if (!soldiers.isEmpty()) people().forEach(p -> Threat.say(p, "Your allies are here. They keep their word.", ChatFormatting.GREEN));
	}

	private void wave(int count) {
		host.removeIf(m -> !m.isAlive());
		nextWave = now() + WAVES;
		List<ServerPlayer> people = people();
		for (int i = 0; i < count && host.size() < CROWD; i++) {
			Mob mob = threat.spawn(middle().above(), 10, ThreatPlaces.SEAT - 4, people.isEmpty() ? null : people.get(level.getRandom().nextInt(people.size())));
			if (mob == null) continue;
			Loot.markWorthless(mob);
			level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY(0.5), mob.getZ(), 12, 0.4, 0.6, 0.4, 0.02);
			host.add(mob);
		}
	}

	/** Everyone who belongs to the fight is gone. The land stays as it is. */
	void close() {
		if (vigil == Vigil.APPEASE && threat.doom() != null) giveBack();
		vigil = Vigil.NONE;
		marks.clear();
		host.stream().filter(Mob::isAlive).forEach(Mob::discard);
		soldiers.stream().filter(Mob::isAlive).forEach(Mob::discard);
		host.clear();
		soldiers.clear();
		if (bar != null) bar.removeAllPlayers();
		bar = null;
		Mob body = foe;
		foe = null;
		if (body != null && body.isAlive()) body.discard();
		restsUntil = now() + (body == null ? 0 : 100);
	}

	void slain(ServerPlayer slayer) { finish(Defiance.Kind.SLAY, slayer); }

	private void finish(Defiance.Kind how, ServerPlayer first) {
		List<ServerPlayer> people = people();
		ServerPlayer hero = first != null ? first : people.isEmpty() ? null : people.getFirst();
		int stage = threat.doom() == null ? 1 : threat.doom().stage();
		Vec3 at = foe == null ? Vec3.atCenterOf(middle().above(2)) : foe.position();
		if (how != Defiance.Kind.SLAY) level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1.5, at.z, 120, 1, 1.5, 1, 0.15);
		vigil = Vigil.NONE;
		close();
		restsUntil = now() + REST;
		if (!threat.defy(hero, Defiance.of(how))) return;
		ExperienceOrb.award(level, at, 600 + 100 * stage);
		for (ServerPlayer player : people) {
			Threat.pay(player, 100 + 20 * stage);
			Loot.tryOut(player, stage >= 4 ? Tier.UNIQUE : Tier.STORIED);
		}
	}

	// --- How it fights -----------------------------------------------------------------------------------------------

	private void bring() {
		BlockPos pos = threat.footing(ThreatPlaces.stand(middle()), 0, 5);
		if (pos == null) pos = ThreatPlaces.stand(middle());
		level.sendParticles(ParticleTypes.POOF, foe.getX(), foe.getY(0.5), foe.getZ(), 30, 1, 1, 1, 0.05);
		foe.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		foe.getNavigation().stop();
	}

	/** At two thirds and at one third of its strength, its host comes to shield it. */
	private void phases() {
		float left = foe.getHealth() / foe.getMaxHealth();
		host.removeIf(m -> !m.isAlive());
		if (phase < 2 && left < (phase == 0 ? 0.67F : 0.34F)) {
			phase++;
			wave(3 + threat.doom().stage() / 2 + people().size());
			if (!host.isEmpty()) shieldedUntil = now() + SHIELDED;
			level.playSound(null, foe.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 24, 0.7F);
			people().forEach(p -> Threat.say(p, threat.foeName() + " calls " + threat.doom().origin().host() + ".", ChatFormatting.RED));
		}
		if (shieldedUntil > now() && host.isEmpty()) shieldedUntil = 0;
	}

	private ParticleOptions dust() {
		return new DustParticleOptions(switch (threat.doom().origin()) {
			case BEAST -> 0xC08040;
			case DEMON -> 0xFF4010;
			case SORCERER -> 0x30E0C0;
			case KING -> 0xB0C0FF;
			case GOD -> 0xFFE070;
		}, 1.8F);
	}

	/** Blows that one can see coming: the ground glows where they land. */
	private void blows(List<ServerPlayer> people) {
		Doom doom = threat.doom();
		for (Mark mark : List.copyOf(marks)) {
			if (now() % 4 == 0) ring(mark);
			if (now() < mark.when) continue;
			marks.remove(mark);
			land(mark, doom, people);
		}
		if (now() < nextBlow || Wounds.isReeling(foe)) return;
		nextBlow = now() + PAUSE - 15 * phase - 5 * doom.stage();
		switch (doom.origin()) {
			case BEAST -> marks.add(new Mark(foe.position(), 6.5, now() + WARNING));
			case KING -> {
				// A line of blows, from its blade to whoever it looks at.
				Vec3 to = foe.getTarget() == null ? foe.position() : foe.getTarget().position(), way = to.subtract(foe.position()).multiply(1, 0, 1).normalize();
				for (int i = 1; i <= 5; i++) marks.add(new Mark(foe.position().add(way.scale(3.2 * i)), 2, now() + WARNING + 4 * i));
			}
			default -> people.forEach(p -> {
				marks.add(new Mark(p.position(), 2.8, now() + WARNING));
				if (phase > 0) marks.add(new Mark(p.position().add(level.getRandom().nextInt(9) - 4, 0, level.getRandom().nextInt(9) - 4), 2.8, now() + WARNING + 15));
			});
		}
		level.playSound(null, foe.blockPosition(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 3, 0.7F);
	}

	private void ring(Mark mark) {
		ParticleOptions dust = dust();
		int dots = (int) (mark.radius * 6);
		for (int i = 0; i < dots; i++) {
			double angle = Math.PI * 2 * i / dots;
			level.sendParticles(dust, mark.at.x + Math.cos(angle) * mark.radius, mark.at.y + 0.15, mark.at.z + Math.sin(angle) * mark.radius, 1, 0, 0, 0, 0);
		}
	}

	private void land(Mark mark, Doom doom, List<ServerPlayer> people) {
		Vec3 at = mark.at;
		ParticleOptions burst = switch (doom.origin()) {
			case BEAST -> ParticleTypes.CAMPFIRE_COSY_SMOKE;
			case DEMON -> ParticleTypes.FLAME;
			case SORCERER -> ParticleTypes.SOUL_FIRE_FLAME;
			case KING -> ParticleTypes.SWEEP_ATTACK;
			case GOD -> ParticleTypes.ELECTRIC_SPARK;
		};
		SoundEvent sound = switch (doom.origin()) {
			case BEAST -> SoundEvents.MACE_SMASH_GROUND_HEAVY;
			case DEMON -> SoundEvents.FIRECHARGE_USE;
			case SORCERER -> SoundEvents.EVOKER_FANGS_ATTACK;
			case KING -> SoundEvents.PLAYER_ATTACK_SWEEP;
			case GOD -> SoundEvents.TRIDENT_THUNDER.value();
		};
		level.sendParticles(burst, at.x, at.y + 0.4, at.z, 40, mark.radius / 2, 0.3, mark.radius / 2, 0.06);
		level.playSound(null, at.x, at.y, at.z, sound, SoundSource.HOSTILE, 1.5F, 0.8F);
		if (doom.origin() == io.github.gwmandrona.dfworlds.doom.Origin.GOD && EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT) instanceof net.minecraft.world.entity.LightningBolt bolt) {
			bolt.setVisualOnly(true);
			bolt.snapTo(at);
			level.addFreshEntity(bolt);
		}
		Wounds.struck(foe);
		for (ServerPlayer player : people) {
			if (Math.hypot(player.getX() - at.x, player.getZ() - at.z) > mark.radius || Math.abs(player.getY() - at.y) > 3) continue;
			if (!player.hurtServer(level, level.damageSources().mobAttack(foe), 6 + doom.stage())) continue;
			switch (doom.origin()) {
				case BEAST -> {
					player.push(0, 0.7, 0);
					player.syncVelocity = true;
				}
				case DEMON -> player.igniteForSeconds(4);
				case SORCERER -> player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 2));
				case KING -> player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
				case GOD -> player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0));
			}
		}
	}

	private void show(List<ServerPlayer> people) {
		bar.setProgress(Math.clamp(vigil == Vigil.APPEASE ? 1 - vigilLeft / (threat.doom().vigil() * 20F) : foe.getHealth() / foe.getMaxHealth(), 0F, 1F));
		bar.setColor(vigil == Vigil.APPEASE ? BossEvent.BossBarColor.GREEN : now() < openUntil ? BossEvent.BossBarColor.YELLOW : now() < shieldedUntil ? BossEvent.BossBarColor.WHITE : BossEvent.BossBarColor.RED);
		List.copyOf(bar.getPlayers()).stream().filter(p -> !people.contains(p)).forEach(bar::removePlayer);
		people.forEach(bar::addPlayer);
	}

	// --- Other ways --------------------------------------------------------------------------------------------------

	private void begin(Vigil what) {
		vigil = what;
		vigilLeft = threat.doom().vigil() * 20;
		alone = 0;
		nextWave = now() + 60;
		if (what == Vigil.APPEASE) {
			marks.clear();
			foe.setTarget(null);
			foe.removeAllEffects();
		}
		String line = what == Vigil.BIND ? "Four shards burn at once, and chains of light close around " + threat.foeName() + ". Stay, and hold out." : threat.foeName() + " stands still, and looks at what lies on the altar. Stay beside it, whatever comes.";
		people().forEach(p -> Threat.say(p, line, ChatFormatting.AQUA));
		level.playSound(null, middle(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 3, 0.7F);
	}

	private void hold(List<ServerPlayer> people) {
		boolean stays = people.stream().anyMatch(p -> distance(p) < (vigil == Vigil.APPEASE ? ALTAR : ThreatPlaces.SEAT));
		alone = stays ? 0 : alone + 1;
		if (vigil == Vigil.APPEASE) {
			foe.setTarget(null);
			foe.getNavigation().stop();
			foe.getLookControl().setLookAt(Vec3.atCenterOf(ThreatPlaces.heart(middle(), DoomData.SEAT)));
			if (alone > SLIPS) {
				giveBack();
				vigil = Vigil.NONE;
				people.forEach(p -> Threat.say(p, "Nobody stood by the altar. " + threat.foeName() + " turns away from it, in anger.", ChatFormatting.RED));
				return;
			}
		}
		if (!stays) return;
		if (now() >= nextWave) wave(2 + people.size());
		if (now() % 10 == 0) {
			for (int i = 0; i < 4; i++) {
				Vec3 from = Vec3.atCenterOf(vigil == Vigil.BIND ? ThreatPlaces.anchor(middle(), i) : ThreatPlaces.heart(middle(), DoomData.SEAT)), to = foe.position().add(0, foe.getBbHeight() / 2, 0);
				for (double part = 0; part < 1; part += 0.1) {
					Vec3 at = from.lerp(to, part);
					level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 1, 0, 0, 0, 0);
				}
				if (vigil == Vigil.APPEASE) break;
			}
			if (vigil == Vigil.BIND) foe.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 1, false, false));
		}
		if (now() % 20 == 0) people.forEach(p -> p.sendOverlayMessage(Component.literal((vigil == Vigil.BIND ? "The chains close. " : "It listens. ") + vigilLeft / 20 + " seconds")));
		if (--vigilLeft <= 0) finish(vigil == Vigil.BIND ? Defiance.Kind.BIND : Defiance.Kind.APPEASE, null);
	}

	private void giveBack() {
		BlockPos altar = ThreatPlaces.heart(middle(), DoomData.SEAT).above();
		level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level, altar.getX() + 0.5, altar.getY() + 0.3, altar.getZ() + 0.5, DoomModule.token(threat.doom()), 0, 0.1, 0));
	}

	private int anchorAt(BlockPos pos) {
		for (int i = 0; i < 4; i++) if (ThreatPlaces.anchor(middle(), i).equals(pos)) return i;
		return -1;
	}

	/** The anchors and the altar. */
	boolean isPartOfSeat(BlockPos pos) { return middle() != null && (anchorAt(pos) >= 0 || ThreatPlaces.heart(middle(), DoomData.SEAT).equals(pos)); }

	/** A player uses something on a block. True if that meant something here. */
	boolean use(ServerPlayer player, BlockPos pos, ItemStack held) {
		if (threat.doom() == null || !data.isBuilt(DoomData.SEAT) || !isPartOfSeat(pos)) return false;
		int anchor = anchorAt(pos);
		if (anchor < 0) {
			if (!held.is(DoomModule.TOKEN)) {
				player.sendOverlayMessage(Component.literal("An altar. Something belongs on it."));
			} else if (held.getOrDefault(DoomModule.MADE_FOR, -1) != threat.doom().id()) {
				player.sendOverlayMessage(Component.literal("This was made for someone else."));
			} else if (vigil != Vigil.APPEASE && (foe != null || wake())) {
				held.consume(1, player);
				begin(Vigil.APPEASE);
			}
			return true;
		}
		if (data.isLit(anchor) || !held.is(DoomModule.SHARD)) {
			player.sendOverlayMessage(Component.literal(data.isLit(anchor) ? data.lit() + " of 4 anchors burn." : "An anchor. It waits for a shard of a heart."));
			return true;
		}
		held.consume(1, player);
		data.light(anchor);
		places.light(middle(), anchor, true);
		level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 2, 0.8F);
		player.sendOverlayMessage(Component.literal(data.lit() + " of 4 anchors burn."));
		if (data.lit() == 4 && foe != null && vigil == Vigil.NONE) begin(Vigil.BIND);
		return true;
	}

	/** A shard breaks near it: it reels, and nothing shields it for a while. False if it is not near. */
	boolean shake(ServerPlayer player) {
		if (foe == null || !foe.isAlive() || vigil == Vigil.APPEASE || player.distanceTo(foe) > 32) return false;
		openUntil = now() + OPEN;
		shieldedUntil = 0;
		marks.clear();
		Wounds.stagger(foe);
		level.sendParticles(ParticleTypes.SONIC_BOOM, foe.getX(), foe.getY(0.6), foe.getZ(), 1, 0, 0, 0, 0);
		level.playSound(null, foe.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 4, 0.5F);
		people().forEach(p -> Threat.say(p, "The shard bursts, and " + threat.foeName() + " reels. Strike now!", ChatFormatting.GOLD));
		return true;
	}
}
