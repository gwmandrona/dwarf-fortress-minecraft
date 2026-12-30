package io.github.gwmandrona.dfworlds.smithing;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.smithing.CruciblePayloads.Deed;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.trade.Appraisal;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;

/** Melts alloys, makes things of them, and fights with them. */
public class AlloyGameTest {
	private static final BlockPos POT = new BlockPos(3, 2, 3);

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	private static ServerPlayer smith(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		return CreatureGameTest.survivor(helper, 5.5, 3.5);
	}

	private static CrucibleBlockEntity pot(GameTestHelper helper, boolean hot) {
		helper.setBlock(POT.below(), hot ? Blocks.MAGMA_BLOCK : Blocks.STONE);
		helper.setBlock(POT, Metals.CRUCIBLE);
		return (CrucibleBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(POT));
	}

	private static ItemStack bars(Addition addition, int count) {
		return new ItemStack(Cast.itemOf(addition.bar()), count);
	}

	/** Two that stand this far apart in this world. */
	private static Addition[] pair(Ring ring, int distance) {
		for (Addition a : Addition.values()) {
			for (Addition b : Addition.values()) {
				if (ring.distance(a, b) == distance) {
					return new Addition[] {a, b};
				}
			}
		}
		throw new IllegalStateException("No such pair");
	}

	private static ItemStack craft(ServerLevel level, String pattern, ItemStack bar) {
		List<ItemStack> grid = new ArrayList<>();
		for (char c : pattern.toCharArray()) {
			grid.add(c == 'X' ? bar.copyWithCount(1) : c == '/' ? new ItemStack(Items.STICK) : ItemStack.EMPTY);
		}
		CraftingInput input = CraftingInput.of(3, 3, grid);
		return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level).map(found -> ((CraftingRecipe) found.value()).assemble(input)).orElse(ItemStack.EMPTY);
	}

	@GameTest(environment = "dfworlds-test:alloys", maxTicks = 700)
	public void metalsMeltTogether(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		ServerLevel level = helper.getLevel();
		Ring ring = Melting.ring(level);
		Addition[] friends = pair(ring, 1);
		CrucibleBlockEntity pot = pot(helper, false);
		player.getInventory().clearContent();
		player.getInventory().setItem(0, new ItemStack(Metals.item("steel_ingot"), 20));
		player.getInventory().setItem(1, bars(friends[0], 5));
		player.getInventory().setItem(2, bars(friends[1], 3));
		player.getInventory().setItem(3, new ItemStack(Items.DIRT));
		Melting.forget(player);
		Melting.work(player, pot, Deed.PUT, 0);
		check(pot.at(0).getCount() == 16 && player.getInventory().getItem(0).getCount() == 4, "It does not hold 16 bars");
		Melting.work(player, pot, Deed.PUT, 3);
		check(!pot.word().isEmpty() && player.getInventory().getItem(3).getCount() == 1, "Dirt went in");
		Melting.work(player, pot, Deed.PUT, 1);
		check(pot.at(1).getCount() == 4 && player.getInventory().getItem(1).getCount() == 1, "It takes " + pot.at(1).getCount());
		Melting.work(player, pot, Deed.PUT, 2);
		Melting.work(player, pot, Deed.MELT, 0);
		check(!pot.isMelting(), "Three bars are enough for 16");
		player.getInventory().setItem(2, bars(friends[1], 1));
		Melting.work(player, pot, Deed.PUT, 2);
		Melting.work(player, pot, Deed.MELT, 0);
		check(!pot.isMelting() && pot.word().contains("cold"), "It melts without a fire: " + pot.word());
		helper.setBlock(POT.below(), Blocks.MAGMA_BLOCK);
		Melting.work(player, pot, Deed.MELT, 0);
		check(pot.isMelting(), "It does not melt: " + pot.word());
		check(helper.getBlockState(POT).getValue(CrucibleBlock.CONTENTS) == CrucibleBlock.Contents.MOLTEN, "It does not look molten");
		check(pot.takeOut(0).isEmpty(), "Hot metal can be taken out");
		helper.startSequence().thenIdle(CrucibleBlockEntity.WORK + 5).thenExecute(() -> {
			ItemStack made = pot.at(3);
			Alloy alloy = ring.melt(Metal.STEEL, friends[0], friends[1]);
			check(made.getCount() == 16 && made.is(Metals.item("steel_ingot")) && Cast.of(made) != null && Cast.of(made).name().equals(alloy.name()), "Made " + made + ", " + pot.word());
			check(pot.at(0).isEmpty() && pot.at(1).isEmpty() && pot.at(2).isEmpty(), "Something is left");
			check(Melting.notes(player).made().equals(List.of(alloy.name())) && Melting.notes(player).distance(friends[0], friends[1]) == 1, "Nothing was written down");
			check(Cast.metalsOf(made).equals(java.util.Set.of("steel", friends[0].title(), friends[1].title())), "It holds " + Cast.metalsOf(made));
			Melting.work(player, pot, Deed.TAKE_OUT, 3);
			ItemStack mine = player.getInventory().getNonEquipmentItems().stream().filter(s -> Cast.of(s) != null).findFirst().orElseThrow();
			check(pot.put(mine) != null, "An alloy goes into another");
			player.getInventory().clearContent();
			// Now two that hate each other.
			Addition[] foes = pair(ring, Ring.OPPOSITE);
			pot.put(new ItemStack(Items.IRON_INGOT, 4));
			pot.put(bars(foes[0], 1));
			pot.put(bars(foes[1], 1));
			pot.melt(player);
			check(pot.isMelting(), pot.word());
		}).thenIdle(CrucibleBlockEntity.WORK + 5).thenExecute(() -> {
			check(pot.at(3).getCount() == 4 && Cast.of(pot.at(3)) == null, "The iron is gone, or is an alloy");
			check(!Melting.view(player, pot, false).things().get(3).isEmpty(), "The screen does not show it");
			Assay notes = Melting.notes(player);
			Addition[] foes = pair(ring, Ring.OPPOSITE);
			notes.learnTrait(foes[0]);
			notes.learnTrait(foes[1]);
			check(Melting.hunch(ring, notes, Metal.IRON, foes[0], foes[1]).startsWith("Careful"), "Nobody warns the player");
			Melting.forget(player);
			check(Melting.notes(player).facts().isEmpty(), "The next character knows it all");
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:alloys")
	public void alloysPassIntoWhatIsMadeOfThem(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		ServerLevel level = helper.getLevel();
		Ring ring = Melting.ring(level);
		Addition[] friends = pair(ring, 1);
		for (Metal metal : Metal.values()) {
			if (!metal.takesAdditions()) {
				continue;
			}
			ItemStack bar = Cast.bars(ring.melt(metal, friends[0], friends[1]), 1);
			ItemStack sword = craft(level, " X  X  / ", bar), plate = craft(level, "X XXXXXXX", bar);
			for (ItemStack made : List.of(sword, plate)) {
				check(Cast.of(made) != null && Cast.of(made).base() == metal, metal + " gives " + made);
				check(Traits.level(made, ring.trait(friends[0])) >= 2 && Traits.level(made, ring.trait(friends[1])) >= 2, "Traits are missing: " + Traits.of(made));
				check(made.get(DataComponents.ITEM_MODEL).equals(Metals.id("alloy_" + (made == sword ? "sword" : "chestplate"))), "It looks like " + made.get(DataComponents.ITEM_MODEL));
			}
			check(plate.get(DataComponents.EQUIPPABLE).assetId().orElseThrow().identifier().equals(Metals.id("alloy")), "It is worn like plain metal");
			check(craft(level, " X  X  / ", new ItemStack(Cast.itemOf(metal.bar()))).get(Cast.TYPE) == null, "Plain metal turned into an alloy");
			for (Arms arms : Arms.values()) {
				ItemStack stamped = Cast.of(bar).stamp(new ItemStack(Cast.itemOf(metal.itemOf(arms))));
				check(!stamped.is(Items.AIR) && Cast.of(stamped) != null && stamped.is(Forge.METALWORK), "No " + metal + " " + arms);
			}
		}
		ItemStack silver = new ItemStack(Metals.item("silver_sword"));
		check(Traits.level(silver, Trait.HALLOWED) == 2 && Traits.grant(silver, Grant.MAKER, Trait.HALLOWED, 1) == silver && Traits.level(silver, Trait.HALLOWED) == 3, "Traits do not add up");
		// A worn out one of a rich alloy, mended with another.
		Cast rich = Cast.of(ring.melt(Metal.STEEL, Addition.ZINC, Addition.ZINC));
		ItemStack pick = Workmanship.mark(rich.stamp(new ItemStack(Metals.item("steel_pickaxe"))), Quality.MASTERWORK, "Urist");
		check(pick.getMaxDamage() == (int) Math.round(Quality.MASTERWORK.durability(900) * 0.75), "It lasts for " + pick.getMaxDamage());
		RegistryOps<com.google.gson.JsonElement> ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
		Chronicle.invent(pick, "Stonebite", new Random(1));
		ItemStack loaded = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, pick).getOrThrow()).getOrThrow();
		check(ItemStack.isSameItemSameComponents(pick, loaded), "Something is lost when it is saved");
		double plain = Appraisal.of(level, new ItemStack(Metals.item("steel_sword"))).worth(), better = Appraisal.of(level, rich.stamp(new ItemStack(Metals.item("steel_sword")))).worth();
		check(better > plain, "Nobody pays for an alloy");
		player.discard();
		helper.succeed();
	}

	private static Mob dummy(GameTestHelper helper, EntityType<? extends Mob> type) {
		Mob mob = (Mob) helper.spawn(type, new BlockPos(5, 1, 5));
		mob.setNoAi(true);
		mob.setSilent(true);
		mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400);
		mob.setHealth(400);
		mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			mob.setItemSlot(slot, ItemStack.EMPTY);
		}
		return mob;
	}

	/** What one full blow does. */
	private static float blow(Player player, LivingEntity victim, ItemStack weapon) {
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, weapon);
		victim.setHealth(victim.getMaxHealth());
		victim.damageCooldownTime = 0;
		float damage = 1;
		for (var modifier : attack(weapon)) {
			damage += (float) modifier.doubleValue();
		}
		player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(damage);
		victim.hurtServer((ServerLevel) victim.level(), weapon.getDamageSource(player), damage);
		return victim.getMaxHealth() - victim.getHealth();
	}

	private static List<Double> attack(ItemStack weapon) {
		List<Double> all = new ArrayList<>();
		weapon.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
			if (attribute.is(Attributes.ATTACK_DAMAGE)) {
				all.add(modifier.amount());
			}
		});
		return all;
	}

	private static ItemStack of(String name) {
		return new ItemStack(Metals.item(name));
	}

	@GameTest(environment = "dfworlds-test:blows")
	public void everyWeaponStrikesInItsOwnWay(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		Mob dead = dummy(helper, EntityTypes.HUSK);
		dead.setTarget(player);
		dead.setLastHurtByMob(player);
		// Face to face.
		player.snapTo(dead.getX(), dead.getY(), dead.getZ() + 1.5, 180, 0);
		dead.setYHeadRot(0);
		check(!Blows.isUnnoticed(player, dead), "It does not see the player");
		float sword = blow(player, dead, of("steel_sword")), seen = blow(player, dead, of("steel_dagger"));
		check(seen < sword, "A dagger does " + seen + ", a sword " + sword);
		dead.setYHeadRot(180);
		check(blow(player, dead, of("steel_dagger")) > 2.2 * seen, "A stab in the back is worth nothing");
		dead.setYHeadRot(0);
		check(blow(player, dead, of("silver_sword")) > sword, "Silver does nothing to the dead");
		Mob spider = dummy(helper, EntityTypes.SPIDER);
		spider.setTarget(player);
		spider.setLastHurtByMob(player);
		spider.setYHeadRot(0);
		player.snapTo(spider.getX(), spider.getY(), spider.getZ() + 1.5, 180, 0);
		check(blow(player, spider, of("silver_sword")) < sword, "Silver hurts spiders");

		dead.getAttribute(Attributes.ARMOR).setBaseValue(18);
		dead.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(4);
		player.snapTo(dead.getX(), dead.getY(), dead.getZ() + 1.5, 180, 0);
		float hammer = blow(player, dead, of("steel_war_hammer")), axe = blow(player, dead, of("steel_axe"));
		check(hammer > 1.3 * axe, "Through armor, a hammer does " + hammer + " and an axe " + axe);
		check(dead.hasEffect(MobEffects.SLOWNESS), "A hammer does not stagger");
		float keen = blow(player, dead, Traits.grant(of("steel_sword"), Grant.ALLOY, Trait.KEEN, 3)), dull = blow(player, dead, of("steel_sword"));
		check(keen > 1.2 * dull, "Keen does " + keen + " instead of " + dull);
		float least = 100, most = 0;
		for (int i = 0; i < 40; i++) {
			float flail = blow(player, dead, of("steel_flail"));
			least = Math.min(least, flail);
			most = Math.max(most, flail);
		}
		check(most > 1.8 * least, "A flail always does the same: " + least + " to " + most);
		blow(player, dead, Traits.grant(of("steel_sword"), Grant.ALLOY, Trait.SEARING, 1));
		check(dead.isOnFire(), "It does not burn");
		dead.clearFire();
		player.setHealth(5);
		blow(player, dead, Traits.grant(of("steel_sword"), Grant.ALLOY, Trait.THIRSTY, 3));
		check(player.getHealth() > 5, "Nobody is healed");
		check(of("steel_greatsword").is(ItemTags.SWORDS) && of("steel_greatsword").has(DataComponents.BLOCKS_ATTACKS), "A greatsword can neither sweep nor parry");
		check(of("steel_halberd").get(DataComponents.ATTACK_RANGE).maxReach() > 4, "A halberd is short");
		player.discard();
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:blows")
	public void shieldsDoNotStopFlails(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		Mob soldier = dummy(helper, EntityTypes.VINDICATOR), other = dummy(helper, EntityTypes.HUSK);
		other.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.SHIELD));
		other.snapTo(soldier.getX(), soldier.getY(), soldier.getZ() + 1.5, 180, 0);
		other.setYHeadRot(180);
		other.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
		helper.startSequence().thenIdle(10).thenExecute(() -> {
			check(other.isBlocking(), "The shield is down");
			for (String weapon : new String[] {"iron_dagger", "iron_flail"}) {
				soldier.setItemSlot(EquipmentSlot.MAINHAND, of(weapon));
				other.setHealth(400);
				other.damageCooldownTime = 0;
				other.hurtServer(helper.getLevel(), soldier.damageSources().mobAttack(soldier), 5);
				check(other.getHealth() == 400 == weapon.equals("iron_dagger"), weapon + " leaves " + other.getHealth());
			}
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:blows")
	public void weaponsEarnTheirNames(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		ServerLevel level = helper.getLevel();
		ItemStack axe = of("bronze_axe");
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, axe);
		for (int i = 0; i < 61; i++) {
			Mob zombie = (Mob) helper.spawn(EntityTypes.HUSK, new BlockPos(5, 1, 5));
			zombie.hurtServer(level, axe.getDamageSource(player), 500);
			check(zombie.isDeadOrDying(), "It lives");
			if (i == 5) {
				check(!axe.has(DataComponents.CUSTOM_NAME) && Chronicle.of(axe).total() == 6, "Six kills are " + Chronicle.of(axe).total());
				Mob made = (Mob) helper.spawn(EntityTypes.HUSK, new BlockPos(5, 1, 5));
				Loot.markWorthless(made);
				made.hurtServer(level, axe.getDamageSource(player), 500);
				check(Chronicle.of(axe).total() == 6, "Mobs from spawners bring renown");
			}
		}
		check(axe.has(DataComponents.CUSTOM_NAME) && axe.getHoverName().getString().equals(Chronicle.of(axe).name()), "It has no name after 61 kills");
		check(Traits.level(axe, Trait.HALLOWED) == 1, "It learned nothing: " + Traits.of(axe));
		player.discard();
		helper.killAllEntities();
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:alloys")
	public void findsAndEnemiesHaveThemToo(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		ServerLevel level = helper.getLevel();
		int special = 0, storied = 0;
		for (int seed = 0; seed < 120; seed++) {
			ItemStack find = Loot.find(level, player, player.blockPosition(), Tier.RARE, "an enemy", new Random(seed));
			special += Traits.of(find).grants().stream().anyMatch(g -> !g.source().equals(Grant.METAL)) ? 1 : 0;
			ItemStack great = Loot.find(level, player, player.blockPosition(), Tier.STORIED, "an enemy", new Random(seed));
			storied += Chronicle.of(great).total() > 0 && Chronicle.of(great).name().equals(great.getHoverName().getString()) ? 1 : 0;
		}
		check(special > 25 && storied > 40, special + " rare finds have traits, and " + storied + " storied ones a past");
		Mob leader = dummy(helper, EntityTypes.VINDICATOR), same = dummy(helper, EntityTypes.VINDICATOR);
		Arsenal.arm(level, leader, new ItemStack(Items.IRON_AXE), "DWARF", 77);
		Arsenal.arm(level, same, new ItemStack(Items.IRON_AXE), "DWARF", 77);
		ItemStack weapon = leader.getMainHandItem();
		check(ItemStack.isSameItemSameComponents(weapon, same.getMainHandItem()) && Chronicle.of(weapon).total() > 0 && Cast.metalsOf(weapon).contains("steel"), "A dwarven leader carries " + weapon);
		int other = 0;
		for (int i = 0; i < 60; i++) {
			Arsenal.arm(level, leader, new ItemStack(Items.IRON_AXE), "GOBLIN", -1);
			other += leader.getMainHandItem().is(Items.IRON_AXE) ? 0 : 1;
		}
		check(other > 8 && other < 45, other + " of 60 goblins carry something new");
		player.discard();
		leader.discard();
		same.discard();
		helper.succeed();
	}
}
