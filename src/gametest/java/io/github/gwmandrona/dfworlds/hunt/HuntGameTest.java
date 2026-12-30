package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.alchemy.AlchemyScenes;
import io.github.gwmandrona.dfworlds.alchemy.Brewing;
import io.github.gwmandrona.dfworlds.alchemy.Form;
import io.github.gwmandrona.dfworlds.alchemy.Vial;
import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Behemoth;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Watches, strikes, lures, follows and cuts up beasts. */
public class HuntGameTest {
	private static void check(boolean condition, String message) {
		// Fails this test alone. Any other exception would end the whole run.
		if (!condition) throw new GameTestAssertException(Component.literal(message), 0);
	}

	private static ServerPlayer hunter(GameTestHelper helper, double x, double z) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, x, z);
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		return player;
	}

	private static void leave(ServerPlayer player) { player.level().getServer().getPlayerList().remove(player); }

	private static Mob beast(GameTestHelper helper, EntityType<? extends Mob> type, double x, double z, double health) {
		Mob mob = helper.spawn(type, new Vec3(x, 1, z));
		mob.setBaby(false);
		mob.setNoAi(true);
		mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
		mob.setHealth((float) health);
		return mob;
	}

	private static void hold(ServerPlayer player, Item item) { player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item)); }

	/** What a blow of 10 with this really does, without armor. */
	private static float blow(ServerPlayer player, LivingEntity victim, Item with) {
		hold(player, with);
		DamageSource source = player.damageSources().playerAttack(player);
		return Wounds.damageTo(victim, player.level(), source, 10);
	}

	private static void hit(ServerPlayer player, Mob victim, float damage) {
		victim.setInvulnerableTime(0);
		victim.hurtServer(player.level(), player.damageSources().playerAttack(player), damage);
	}

	@GameTest(environment = "dfworlds-test:hunt")
	public void everyMonsterHasAPage(GameTestHelper helper) {
		Set<String> exempt = Set.of("minecraft:ender_dragon", "minecraft:wither", "minecraft:warden", "minecraft:giant", "minecraft:illusioner",
			// People, and a thing of wood that nobody can hurt.
			"minecraft:evoker", "minecraft:pillager", "minecraft:vindicator", "minecraft:piglin", "minecraft:piglin_brute", "minecraft:creaking");
		List<String> missing = new ArrayList<>();
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
			if (type.create(helper.getLevel(), EntitySpawnReason.LOAD) instanceof net.minecraft.world.entity.monster.Enemy && Species.ofBody(BuiltInRegistries.ENTITY_TYPE.getKey(type).toShortString()) == null && !exempt.contains(id)) missing.add(id);
		}
		for (Species species : Species.ALL) for (String body : species.bodies()) {
			if (!body.contains(" ")) check(BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(body)), "No such creature: " + body);
		}
		missing.removeAll(List.of("dfworlds:behemoth", "dfworlds:legendary_beast"));
		check(missing.isEmpty(), "No page about " + missing);
		for (Part part : Part.values()) check(!new ItemStack(Hunt.item(part)).getHoverName().getString().contains("dfworlds"), part + " has no name");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:hunt")
	public void theRightWeaponAndMetalDoMore(GameTestHelper helper) {
		ServerPlayer player = hunter(helper, 1, 1);
		Mob bones = beast(helper, EntityTypes.SKELETON, 4, 4, 400);
		check(blow(player, bones, Items.DIAMOND_SHOVEL) > blow(player, bones, Items.DIAMOND_SWORD) * 1.3F, "A shovel does no more to bones than a sword");
		check(blow(player, bones, Items.TRIDENT) < 8, "A trident does too much to bones");
		Species species = Quarries.of(bones);
		Metal bane = Quarries.world(helper.getLevel()).bane(species);
		List<Item> swords = List.of(Items.COPPER_SWORD, Items.IRON_SWORD, Items.GOLDEN_SWORD, BuiltInRegistries.ITEM.getValue(Identifier.parse("dfworlds:bronze_sword")), BuiltInRegistries.ITEM.getValue(Identifier.parse("dfworlds:silver_sword")));
		for (Item sword : swords) {
			hold(player, sword);
			hit(player, bones, 5);
			boolean burns = Wounds.metalsOf(new ItemStack(sword)).contains(bane);
			if (burns) check(Wounds.isReeling(bones), "Its bane does not make it reel");
			if (burns) break;
			check(!Wounds.isReeling(bones), "Anything makes it reel");
		}
		check(HuntersBook.of(player).knows(species, Fact.BANE), "The player did not learn the bane");
		float before = bones.getHealth();
		bones.heal(50);
		check(bones.getHealth() == before, "It heals while it reels");
		check(Wounds.damageTo(player, player.level(), bones.damageSources().mobAttack(bones), 10) == 7, "It hits as hard as ever");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:hunt")
	public void everyOpeningCanBeMet(GameTestHelper helper) {
		ServerPlayer player = hunter(helper, 4, 2);
		ServerLevel level = helper.getLevel();
		Mob wolf = beast(helper, EntityTypes.POLAR_BEAR, 4, 4, 100);
		DamageSource source = player.damageSources().playerAttack(player);
		Vec3 to = player.position().subtract(wolf.position());
		float toward = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
		wolf.yBodyRot = toward;
		check(!Wounds.isOpen(level, wolf, player, source, Opening.BACK), "Its front is its back");
		wolf.yBodyRot = toward + 180;
		check(Wounds.isOpen(level, wolf, player, source, Opening.BACK), "Its back is not its back");
		check(!Wounds.isOpen(level, wolf, player, source, Opening.RECOVERING), "It recovers from nothing");
		Wounds.struck(wolf);
		check(Wounds.isOpen(level, wolf, player, source, Opening.RECOVERING), "It does not recover");
		check(!Wounds.isOpen(level, wolf, player, source, Opening.UNAWARE), "It does not see somebody who stands before it");
		player.setShiftKeyDown(true);
		player.setPose(net.minecraft.world.entity.Pose.CROUCHING);
		check(Wounds.isOpen(level, wolf, player, source, Opening.UNAWARE), "Nobody can sneak up to it");
		player.setShiftKeyDown(false);
		player.setPose(net.minecraft.world.entity.Pose.STANDING);
		player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, wolf.position().add(0, wolf.getBbHeight() * 0.95, 0));
		check(Wounds.isOpen(level, wolf, player, source, Opening.HEAD), "The head is no head");
		player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, wolf.position().add(0, 0.1, 0));
		check(!Wounds.isOpen(level, wolf, player, source, Opening.HEAD), "The feet are a head");
		check(!Wounds.isOpen(level, wolf, player, source, Opening.ABOVE), "Standing is falling");
		player.setOnGround(false);
		player.fallDistance = 1;
		check(Wounds.isOpen(level, wolf, player, source, Opening.ABOVE), "Falling is not falling");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:hunt")
	public void watchingTeaches(GameTestHelper helper) {
		ServerPlayer player = hunter(helper, 4, 0.5);
		Mob cow = beast(helper, EntityTypes.COW, 4, 6, 10);
		Species species = Quarries.of(cow);
		player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, cow.getEyePosition());
		for (int i = 0; i < Bestiary.HABITS - 1; i++) HuntersBook.watch(player);
		check(!HuntersBook.of(player).knows(species, Fact.HABITS), "Learned too fast");
		HuntersBook.watch(player);
		check(HuntersBook.of(player).knows(species, Fact.HABITS), "Watching teaches nothing");
		for (int i = Bestiary.HABITS; i < Bestiary.OPENING; i++) HuntersBook.watch(player);
		check(HuntersBook.of(player).knows(species, Fact.OPENING), "Watching does not show the weak moment");
		List<Entry> page = HuntPayloads.entries(player);
		check(page.size() == 1 && page.getFirst().canTrack() && page.getFirst().known() == 4, "The journal says " + page);
		HuntersBook.follow(player, species.id());
		check(Tracks.nearest(player, species) == cow, "The tracks lead elsewhere");
		HuntersBook.forget(player);
		check(HuntPayloads.entries(player).isEmpty() && HuntersBook.quarry(player).isEmpty(), "The next character knows it all");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:hunt", maxTicks = 120)
	public void bodiesStayForAKnife(GameTestHelper helper) {
		ServerPlayer player = hunter(helper, 1, 1);
		Mob without = beast(helper, EntityTypes.COW, 5, 1, 10);
		hold(player, Items.IRON_SWORD);
		hit(player, without, 100);
		check(!without.isAlive(), "It lives");
		player.getInventory().add(new ItemStack(Hunt.KNIFE));
		Mob with = beast(helper, EntityTypes.COW, 5, 5, 10);
		hit(player, with, 100);
		helper.runAfterDelay(60, () -> {
			check(without.isRemoved(), "A body stays without a knife");
			check(!with.isRemoved(), "The body is gone");
			hold(player, Hunt.KNIFE);
			int cuts = 0;
			for (int i = 0; i < 10 && Carcasses.stays(with); i++) {
				player.getCooldowns().removeCooldown(BuiltInRegistries.ITEM.getKey(Hunt.KNIFE));
				check(!Carcasses.cut(player, with).isEmpty(), "Nothing was cut out");
				cuts++;
			}
			check(cuts >= 3, "Only " + cuts + " cuts in a body killed with one blow");
			check(player.getInventory().contains(stack -> stack.getItem() instanceof PartItem), "No parts in the pack");
		});
		helper.runAfterDelay(64, () -> {
			check(with.isRemoved(), "An empty body stays");
			leave(player);
			helper.succeed();
		});
	}

	@GameTest(environment = "dfworlds-test:hunt_bait", maxTicks = 700)
	public void baitDrawsBeasts(GameTestHelper helper) {
		CreatureGameTest.sendAway(helper);
		CreatureGameTest.prepare(helper);
		CreatureGameTest.keepRunning(helper, 8);
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) helper.setBlock(x, 0, z, Blocks.GRASS_BLOCK);
		Mob cow = helper.spawn(EntityTypes.COW, new Vec3(1.5, 1, 4.5));
		cow.setBaby(false);
		Mob wolf = helper.spawn(EntityTypes.WOLF, new Vec3(1.5, 1, 1.5));
		// Or it would eat the cow instead.
		wolf.setNoAi(true);
		ItemEntity bait = Baits.lay(helper.getLevel(), helper.absoluteVec(new Vec3(6.5, 1, 6.5)), new ItemStack(Hunt.GREEN_BAIT));
		boolean[] ate = {false};
		helper.onEachTick(() -> {
			ate[0] |= Baits.isEating(cow);
			check(!Baits.isEating(wolf), "A wolf eats grain");
		});
		helper.succeedWhen(() -> {
			check(ate[0], "The cow does not come");
			check(bait.isRemoved(), "The bait is still there");
			check(!Baits.isEating(cow), "It eats forever");
		});
	}

	@GameTest(environment = "dfworlds-test:hunt")
	public void aBlowEndsTheMeal(GameTestHelper helper) {
		ServerPlayer player = hunter(helper, 1, 1);
		Mob pig = beast(helper, EntityTypes.PIG, 4, 4, 40);
		pig.setNoAi(false);
		Baits.lay(helper.getLevel(), pig.position(), new ItemStack(Hunt.GREEN_BAIT));
		helper.succeedWhen(() -> {
			if (!pig.entityTags().contains("struck")) {
				check(Baits.isEating(pig), "It does not eat");
				pig.addTag("struck");
				hold(player, Items.WOODEN_SWORD);
				check(Wounds.isOpen(helper.getLevel(), pig, player, player.damageSources().playerAttack(player), Opening.EATING), "It watches its back while it eats");
				hit(player, pig, 1);
			}
			check(!Baits.isEating(pig), "It goes on eating");
			leave(player);
		});
	}

	@GameTest(environment = "dfworlds-test:hunt")
	public void partsWorkOnGear(GameTestHelper helper) {
		ServerPlayer player = hunter(helper, 1, 1);
		ItemStack sword = new ItemStack(Items.IRON_SWORD), chest = new ItemStack(Items.IRON_CHESTPLATE);
		player.setItemInHand(InteractionHand.OFF_HAND, sword);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Hunt.item(Part.FANG)));
		player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
		check(!sword.has(Fitting.TYPE), "It holds without sinew");
		player.getInventory().add(new ItemStack(Hunt.item(Part.SINEW), 3));
		player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
		check(sword.has(Fitting.TYPE) && player.getMainHandItem().isEmpty(), "The fang was not bound");
		Mob cow = beast(helper, EntityTypes.COW, 5, 5, 100);
		player.setItemInHand(InteractionHand.MAIN_HAND, sword);
		DamageSource source = player.damageSources().playerAttack(player);
		cow.yBodyRot = 0;
		float well = Wounds.damageTo(cow, helper.getLevel(), source, 10);
		cow.setHealth(20);
		check(Math.abs(Wounds.damageTo(cow, helper.getLevel(), source, 10) / well - 1.2) < 0.01, "The fang does nothing");
		check(!Fittings.fits(Part.FANG, chest) && !Fittings.fits(Part.SINEW, sword) && Fittings.fits(Part.SINEW, new ItemStack(Items.BOW)), "Parts fit anywhere");
		for (EquipmentSlot slot : List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS)) {
			ItemStack piece = new ItemStack(slot == EquipmentSlot.CHEST ? Items.IRON_CHESTPLATE : Items.IRON_LEGGINGS);
			piece.set(Fitting.TYPE, new Fitting(Part.GREAT_HEART));
			player.setItemSlot(slot, piece);
		}
		Fittings.tick(player);
		check(player.getMaxHealth() == 24, "Two hearts make " + player.getMaxHealth());
		ItemStack boots = new ItemStack(Items.IRON_BOOTS);
		boots.set(Fitting.TYPE, new Fitting(Part.GREAT_FEATHER));
		player.setItemSlot(EquipmentSlot.FEET, boots);
		check(Math.abs(Wounds.damageTo(player, helper.getLevel(), player.damageSources().fall(), 10) - 8.5F) < 0.01F, "The feather does not help");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:hunt")
	public void theRightBrewMakesItReel(GameTestHelper helper) {
		ServerPlayer player = hunter(helper, 1, 1);
		Mob cow = beast(helper, EntityTypes.COW, 4, 4, 100);
		Species species = Quarries.of(cow);
		Virtue weak = Quarries.world(helper.getLevel()).frailty(species);
		Virtue other = Quarries.world(helper.getLevel()).suspects(species).stream().filter(v -> v != weak).findFirst().orElseThrow();
		Brewing.harm(helper.getLevel(), player, cow, AlchemyScenes.brew(Form.FLASK, other, 1).get(Vial.TYPE));
		check(!Wounds.isReeling(cow) && !HuntersBook.of(player).knows(species, Fact.FRAILTY), "Any brew works");
		Brewing.harm(helper.getLevel(), player, cow, AlchemyScenes.brew(Form.FLASK, weak, 1).get(Vial.TYPE));
		check(Wounds.isReeling(cow) && HuntersBook.of(player).knows(species, Fact.FRAILTY), "The right brew does nothing");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:hunt")
	public void huntersTeachAndWrite(GameTestHelper helper) {
		ServerPlayer player = hunter(helper, 1, 1);
		Species wolf = Species.of("wolf");
		HuntersBook.study(player, wolf, Bestiary.HABITS);
		HuntersBook.follow(player, "wolf");
		check(!HuntersTalk.answer(player, "prey").contains("Wolf") && HuntersBook.of(player).count(wolf) == 2, "They teach for nothing");
		Money.give(player, Coins.silver(40));
		check(HuntersTalk.answer(player, "prey").startsWith("Wolf") && HuntersBook.of(player).knows(wolf, Fact.OPENING), "They took the money and said nothing");
		HuntersTalk.answer(player, "lesson");
		check(HuntersBook.of(player).knows(wolf, Fact.FRAILTY), "The lesson was about something else");
		ItemStack page = HuntersPage.about(helper.getLevel(), Species.of("zombie"), new Random(3));
		check(HuntersPage.read(player, page.get(HuntersPage.TYPE)).isEmpty() && HuntersBook.of(player).count(Species.of("zombie")) >= 3, "The page taught nothing");
		check(!HuntersPage.read(player, page.get(HuntersPage.TYPE)).isEmpty(), "The page teaches twice");
		for (int i = 0; i < 30; i++) check(HuntersPage.create(helper.getLevel(), new Random(i)).get(HuntersPage.TYPE).about() != null, "A page about nothing");
		check(!Alchemy.worldName(helper.getLevel()).isBlank(), "This world has no name");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:hunt")
	public void aBeastOfItsOwnKind(GameTestHelper helper) {
		ServerPlayer player = hunter(helper, 1, 1);
		Behemoth beast = Behemoth.TYPE.create(helper.getLevel(), EntitySpawnReason.EVENT);
		beast.setForm(io.github.gwmandrona.dfworlds.beast.Forms.any(77));
		beast.setNoAi(true);
		beast.snapTo(helper.absoluteVec(new Vec3(5, 1, 5)));
		helper.getLevel().addFreshEntity(beast);
		Species species = Quarries.of(beast);
		check(species != null && species.id().startsWith("lone:"), "It is " + species);
		HuntersBook.study(player, species, 200);
		Species again = HuntersBook.of(player).species(species.id());
		check(again != null && again.id().equals(species.id()) && again.parts().equals(species.parts()), "The book forgot what it is");
		HuntCommands.learnAll(player);
		for (Entry entry : HuntPayloads.entries(player)) check(entry.lines().stream().noneMatch(line -> line.text().isBlank()), "Nothing about " + entry.title());
		beast.discard();
		leave(player);
		helper.succeed();
	}
}
