package io.github.gwmandrona.dfworlds.blight;

import io.github.gwmandrona.dfworlds.creature.Behemoth;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Turned;
import io.github.gwmandrona.dfworlds.creature.Wildlife;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.story.LivingGameTest;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.WildsScenes;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Stands in the rain, in the clouds and among the dead of the evil lands of the sample world. */
public class CursedGameTest {
	private static void check(boolean condition, String message) {
		// Fails this test alone. Any other exception would end the whole run.
		if (!condition) throw new net.minecraft.gametest.framework.GameTestAssertException(Component.literal(message), 0);
	}

	/** Someone on open cursed land of this kind, where nothing goes on yet. */
	private static ServerPlayer visit(GameTestHelper helper, Predicate<Blight> kind) {
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		level.getGameRules().set(WorldSettings.CURSED_LANDS, true, level.getServer());
		CursedLands.calm(level);
		BlockPos middle = WildsScenes.land(level, biome -> !biome.contains("ocean"), tile -> CursedLands.at(level, tile).filter(kind).isPresent());
		force(level, middle, true);
		ServerPlayer player = CreatureGameTest.survivor(helper, 2, 2);
		// Nothing can hurt a player whose game is still loading.
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		// A flat yard, so that no tree is in the way. Its ground is bare earth.
		BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, middle);
		for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-9, 0, -9), ground.offset(9, 12, 9))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-9, -2, -9), ground.offset(9, -1, 9))) level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
		put(player, level, ground);
		player.hasChangedDimension();
		hush(player);
		return player;
	}

	/** Ends what goes on, and puts off what the land would do by itself. When that is due depends on how long the tests before this one took. */
	private static void hush(ServerPlayer player) {
		CursedLands.call(player, null, 0);
		Blight.Kind any = CursedLands.at(player.level(), player.getBlockX(), player.getBlockZ()).orElseThrow().kinds().iterator().next();
		check(CursedLands.call(player, any, 1000000) == null, "The land does not wait");
	}

	private static void put(ServerPlayer player, ServerLevel level, BlockPos at) { player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 0, 0, true); }

	private static void force(ServerLevel level, BlockPos middle, boolean on) {
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				level.setChunkForced((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z, on);
				if (on) level.getChunk((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z);
			}
		}
	}

	private static void leave(ServerPlayer player, BlockPos middle) {
		ServerLevel level = player.level();
		level.getEntitiesOfClass(Mob.class, new AABB(middle).inflate(48)).forEach(Mob::discard);
		level.getServer().getPlayerList().remove(player);
		level.getGameRules().set(WorldSettings.CURSED_LANDS, false, level.getServer());
		CursedLands.calm(level);
		force(level, middle, false);
		LivingGameTest.startOverWithoutDeeds(level);
	}

	private static <T extends Mob> T add(ServerLevel level, EntityType<T> type, BlockPos at) {
		T mob = type.create(level, null, at, EntitySpawnReason.EVENT, false, false);
		mob.setNoAi(true);
		check(level.addFreshEntity(mob), "No room for " + type);
		return mob;
	}

	private static void roof(ServerLevel level, BlockPos at, boolean on) {
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-2, 3, -2), at.offset(2, 3, 2))) level.setBlockAndUpdate(pos, (on ? Blocks.STONE : Blocks.AIR).defaultBlockState());
	}

	private static List<Mob> dead(ServerLevel level, BlockPos at) {
		return level.getEntitiesOfClass(Mob.class, new AABB(at).inflate(40), mob -> mob.isAlive() && mob.entityTags().contains(Turned.RISEN_TAG));
	}

	@GameTest(environment = "dfworlds-test:cursed_cloud", maxTicks = 3000)
	public void aCloudTurnsWhoeverStaysInIt(GameTestHelper helper) {
		ServerPlayer player = visit(helper, blight -> blight.cloud() != null && blight.cloud().harm() == Harm.HUSKS);
		ServerLevel level = player.level();
		BlockPos middle = player.blockPosition();
		// A player who is hurt by nothing else, and cannot die of this yet.
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 4));
		String word = CursedLands.at(level, middle.getX(), middle.getZ()).orElseThrow().word();
		Animal wild = add(level, EntityTypes.COW, middle.offset(4, 0, 0)), pet = add(level, EntityTypes.COW, middle.offset(-4, 0, 0)), inside = add(level, EntityTypes.SHEEP, middle.offset(0, 0, 7));
		Wildlife.setWild(wild, true);
		Wildlife.setWild(inside, true);
		pet.setCustomName(Component.literal("Daisy"));
		Mob villager = add(level, EntityTypes.VILLAGER, middle.offset(-4, 0, 3)), goblin = add(level, EntityTypes.PILLAGER, middle.offset(4, 0, 3));
		check(MobRoles.of(goblin) == Role.GOBLIN && Turned.canTurn(goblin), "No goblin to turn");
		goblin.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		roof(level, middle.offset(0, 0, 7), true);
		// The first husk goes for everyone else at once, and this is only about the cloud.
		for (Mob each : List.of(pet, inside, villager, wild, goblin)) each.setPermanentlyInvulnerable(true);
		double[] amount = new double[1];
		helper.startSequence()
			.thenExecute(() -> check(CursedLands.call(player, Blight.Kind.CLOUD, 60) == null, "No cloud comes"))
			.thenWaitUntil(() -> helper.assertTrue(!CursedLands.murks(level).isEmpty(), "No cloud gathers"))
			.thenExecute(() -> {
				Murk murk = CursedLands.murks(level).getFirst();
				long now = level.getGameTime();
				double away = Math.hypot(murk.x(now) - player.getX(), murk.z(now) - player.getZ());
				check(away > 28, "It came out of nowhere, " + away + " blocks away");
				check(Exposed.amountOn(player) == 0, "It works from afar");
				// The long way it takes is not for a test.
				CursedLands.place(level, middle, murk.color());
			})
			.thenWaitUntil(() -> helper.assertTrue(wild.isRemoved() && goblin.isRemoved() && Exposed.isTurning(player), "Nothing happens in the cloud: " + Exposed.amountOn(player)))
			.thenExecute(() -> {
				check(!pet.isRemoved() && !villager.isRemoved(), "It took an animal with a name or a villager");
				check(!inside.isRemoved(), "It took someone under a roof");
				List<Mob> husks = level.getEntitiesOfClass(Mob.class, new AABB(middle).inflate(20), mob -> mob.isAlive() && mob.hasCustomName() && mob.getCustomName().getString().toLowerCase().endsWith(" " + word));
				check(husks.size() == 2 && husks.stream().allMatch(husk -> MobRoles.of(husk) == Role.UNDEAD), "Husks: " + husks);
				check(husks.stream().anyMatch(husk -> husk instanceof Behemoth) && husks.stream().anyMatch(husk -> husk.getMainHandItem().is(Items.IRON_SWORD)), "They are not who they were: " + husks);
				husks.forEach(Mob::discard);
				check(player.hasEffect(MobEffects.WEAKNESS), "Nobody feels it");
				roof(level, middle, true);
				amount[0] = Exposed.amountOn(player);
			})
			.thenIdle(140)
			.thenExecute(() -> {
				check(Exposed.amountOn(player) < amount[0], "A roof does not help");
				roof(level, middle, false);
				player.removeAllEffects();
				player.setHealth(3);
			})
			.thenWaitUntil(() -> helper.assertTrue(player.isDeadOrDying(), "Whoever stays does not die, at " + Exposed.amountOn(player) + " and " + player.getHealth()))
			.thenWaitUntil(() -> helper.assertTrue(dead(level, middle).stream().anyMatch(mob -> mob.getName().getString().startsWith(player.getName().getString())), "The body stays down"))
			.thenExecute(() -> leave(player, middle))
			.thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:cursed_rain", maxTicks = 3000)
	public void aHoodARoofAndWaterHelpAgainstTheRain(GameTestHelper helper) {
		ServerPlayer player = visit(helper, blight -> blight.rain() != null && blight.rain().harm() != Harm.NONE);
		ServerLevel level = player.level();
		BlockPos middle = player.blockPosition(), pool = middle.offset(5, 0, 5);
		double[] amount = new double[1];
		int[] worn = new int[1];
		check(!CursedLands.isUnsafe(level, middle.getX(), middle.getZ()) || CursedLands.next(level, CursedLands.at(level, middle.getX(), middle.getZ()).orElseThrow()).isPresent(), "It rains without a reason");
		level.setBlockAndUpdate(pool.below(), Blocks.WATER.defaultBlockState());
		check(CursedLands.call(player, Blight.Kind.RAIN, 100) == null, "No rain comes");
		check(CursedLands.isUnsafe(level, middle.getX(), middle.getZ()), "Nobody sees it coming");
		player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Growths.HOOD));
		helper.startSequence()
			.thenIdle(70)
			.thenExecute(() -> check(Exposed.amountOn(player) == 0, "It hurts before it falls"))
			.thenWaitUntil(() -> helper.assertTrue(Exposed.amountOn(player) > 0, "It does not rain"))
			.thenExecute(() -> amount[0] = Exposed.amountOn(player))
			.thenIdle(100)
			.thenExecute(() -> {
				double hooded = Exposed.amountOn(player) - amount[0];
				worn[0] = player.getItemBySlot(EquipmentSlot.HEAD).getDamageValue();
				check(hooded > 0 && worn[0] >= 5, "The hood is not used: " + hooded + ", " + worn[0]);
				player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
				amount[0] = Exposed.amountOn(player);
				worn[0] = (int) (hooded * 10_000);
			})
			.thenIdle(100)
			.thenExecute(() -> {
				double bare = Exposed.amountOn(player) - amount[0];
				check(bare * 10_000 > worn[0] * 2, "A hood is no better than nothing: " + worn[0] + " and " + bare * 10_000);
			})
			.thenWaitUntil(() -> helper.assertTrue(Exposed.amountOn(player) >= Exposure.FELT, "It never gets bad"))
			.thenWaitUntil(() -> helper.assertTrue(!player.getActiveEffects().isEmpty() || player.getHealth() < player.getMaxHealth(), "It does nothing"))
			.thenExecute(() -> {
				check(CursedLands.conditions(player).size() == 1, "The screen does not tell");
				roof(level, pool, true);
				put(player, level, pool.below());
			})
			.thenIdle(120)
			.thenExecute(() -> {
				check(Exposed.amountOn(player) == 0, "Water does not wash it off: " + Exposed.amountOn(player));
				check(player.isAlive(), "Rain has killed someone");
				put(player, level, middle);
				hush(player);
				level.getGameRules().set(WorldSettings.CURSED_LANDS, false, level.getServer());
				check(CursedLands.call(player, Blight.Kind.RAIN, 0) != null && CursedLands.brief(player).isEmpty(), "Turning it off does nothing");
				leave(player, middle);
			})
			.thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:cursed_dead", maxTicks = 5000)
	public void theDeadGetUpUnlessSomeoneBuriesThem(GameTestHelper helper) {
		ServerPlayer player = visit(helper, Blight::restless);
		ServerLevel level = player.level();
		BlockPos middle = player.blockPosition();
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 4));
		BlockPos left = middle.offset(6, 0, 0), right = middle.offset(-6, 0, 0), fire = middle.offset(0, 0, 7);
		helper.startSequence()
			.thenExecute(() -> {
				for (BlockPos at : List.of(left, right, fire)) {
					Animal cow = add(level, EntityTypes.COW, at);
					Wildlife.setWild(cow, true);
					if (at == fire) cow.igniteForSeconds(10);
					cow.hurtServer(level, level.damageSources().playerAttack(player), 1000);
				}
				check(Restless.waiting(level, left) == 1 && Restless.waiting(level, right) == 1, "Nobody will get up");
				check(Restless.waiting(level, fire) == 0 || !fire.closerThan(left, 8), "Fire does not help");
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SHOVEL));
				var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(right.below()), net.minecraft.core.Direction.UP, right.below(), false);
				net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(player, level, InteractionHand.MAIN_HAND, hit);
				check(Restless.waiting(level, right) == 0, "A shovel does not help");
			})
			.thenIdle(Restless.LIES - 20)
			.thenExecute(() -> check(dead(level, middle).isEmpty(), "They get up too soon"))
			.thenWaitUntil(() -> helper.assertTrue(!dead(level, middle).isEmpty(), "Nobody gets up"))
			.thenExecute(() -> {
				List<Mob> up = dead(level, middle);
				check(up.size() == 1 && up.getFirst() instanceof Behemoth && up.getFirst().blockPosition().closerThan(left, 4), "The wrong ones got up: " + up);
				up.getFirst().hurtServer(level, level.damageSources().playerAttack(player), 1000);
				check(Restless.waiting(level, left) == 0, "It gets up for ever");
				check(CursedLands.call(player, Blight.Kind.RISING, 20) == null, "The ground stays quiet");
			})
			.thenWaitUntil(() -> helper.assertTrue(dead(level, middle).size() >= 3, "Nobody comes out of the ground"))
			.thenExecute(() -> {
				Mob one = dead(level, middle).getFirst();
				check(one.canAttack(player), "The dead are friendly");
				Growths.GUTTER_CRUOR.finishUsingItem(new ItemStack(Growths.GUTTER_CRUOR), level, player);
				// They may have turned on some animal by now.
				check(!one.canAttack(player) && one.getTarget() != player, "The dead are not fooled: " + one.canAttack(player) + ", " + one.getTarget());
				check(CursedLands.conditions(player).size() == 1, "The screen does not tell");
				one.setLastHurtByMob(player);
				check(one.canAttack(player), "They do not even fight back");
			})
			.thenIdle(400)
			.thenExecute(() -> {
				check(dead(level, middle).size() <= 6, "Too many came: " + dead(level, middle).size());
				hush(player);
			})
			.thenWaitUntil(() -> helper.assertTrue(dead(level, middle).isEmpty(), "They stay up"))
			.thenExecute(() -> {
				int grown = Growths.sprout(level, player);
				check(grown == 3, "Only " + grown + " barbs grow");
				leave(player, middle);
			})
			.thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:cursed_towns")
	public void townsNearbyKnowWhatIsWrong(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		level.getGameRules().set(WorldSettings.CURSED_LANDS, true, level.getServer());
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		int near = 0, hoods = 0;
		for (StoryLevel.PlacedSite town : story.places()) {
			if (!Neighbors.has(level, town)) continue;
			near++;
			if (Neighbors.needsHoods(level, town)) hoods++;
			String told = Neighbors.tell(level, town);
			if (near <= 3) System.out.println("Cursed: " + town.site().name() + " (" + town.site().type() + "): " + told);
			check(told.startsWith("A curse lies on ") && !told.contains("null"), told);
		}
		System.out.println("Cursed: " + near + " of " + story.places().size() + " places know a cursed land, " + hoods + " sell hoods");
		check(near > 0 && hoods > 0 && near < story.places().size(), near + " places, " + hoods + " with hoods");
		level.getGameRules().set(WorldSettings.CURSED_LANDS, false, level.getServer());
		check(story.places().stream().noneMatch(town -> Neighbors.has(level, town)), "People talk about it although it is turned off");
		helper.succeed();
	}
}
