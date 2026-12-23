package io.github.gwmandrona.dfworlds.faith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.faith.Devotion.Answer;
import io.github.gwmandrona.dfworlds.faith.Devotion.Fortune;
import java.util.List;
import org.junit.jupiter.api.Test;

class DevotionTest {
	@Test
	void prayerIsHeardOnceADayAndBlessesFromTheSecondDay() {
		Devotion.Prayer first = Devotion.NONE.pray(4);
		assertEquals(Answer.HEARD, first.answer());
		assertEquals(Answer.SILENCE, first.after().pray(4).answer());
		assertEquals(first.after(), first.after().pray(4).after());
		assertEquals(Answer.BLESSING, first.after().pray(5).answer());
	}

	@Test
	void wordsAloneNeverMakeSomeoneChosen() {
		Devotion devotion = Devotion.NONE;
		for (int day = 0; day < 100; day++) devotion = devotion.pray(day).after();
		assertEquals("favors you", devotion.describe(100));
		assertEquals(Answer.GREAT_BLESSING, devotion.offer(20, 100).pray(100).answer());
	}

	@Test
	void offeringsAtoneAndLiftACurse() {
		Devotion cursed = Devotion.NONE.pray(1).after().pray(2).after().offend(30, 2);
		assertEquals("has cursed you", cursed.describe(2));
		assertEquals(Answer.ANGER, cursed.pray(3).answer());
		Devotion better = cursed.offer(20, 3);
		assertTrue(better.isCursed(3) && better.isAngry());
		Devotion good = better.offer(20, 4);
		assertFalse(good.isCursed(4) || good.isAngry());
		assertEquals(20, good.givenOn(4));
		assertEquals(0, good.givenOn(5));
		assertEquals(Answer.FORGIVENESS, better.offer(8, 4).pray(4).answer());
	}

	@Test
	void aCurseEndsByItselfButTheAngerStays() {
		Devotion cursed = Devotion.NONE.offend(30, 2);
		assertTrue(cursed.isCursed(4));
		assertFalse(cursed.isCursed(5));
		assertEquals("is angry with you", cursed.describe(5));
	}

	@Test
	void theDieWarnsOnceAndThenCurses() {
		Devotion.Cast first = Devotion.NONE.cast(12, 10);
		assertEquals(Fortune.BLESSING, first.fortune());
		Devotion.Cast second = first.after().cast(20, 16);
		assertEquals(Fortune.WARNING, second.fortune());
		assertEquals(Fortune.MIRACLE, second.after().cast(20, 17).fortune());
		Devotion.Cast third = second.after().cast(20, 16);
		assertEquals(Fortune.CURSED, third.fortune());
		assertTrue(third.after().isCursed(16) && third.after().isAngry());
		assertEquals(Fortune.REFUSED, third.after().cast(20, 17).fortune());
	}

	@Test
	void everyRollOfTheDieMeansSomething() {
		for (int roll = 1; roll <= 20; roll++) {
			Devotion.Cast cast = Devotion.NONE.cast(roll, 3);
			assertEquals(cast.fortune() == Fortune.DOOM, cast.after().isCursed(3));
			assertFalse(List.of(Fortune.REFUSED, Fortune.WARNING, Fortune.CURSED).contains(cast.fortune()));
		}
		assertEquals(Answer.FORGIVENESS, Devotion.NONE.cast(1, 3).after().pray(3).answer());
	}

	@Test
	void godsTakeNoMoreThanEarnsFavor() {
		assertEquals(new Offering(2, 20), Offering.of(Domain.likedBy(List.of("war")), "diamond", 5, 0));
		assertEquals(new Offering(4, 1), Offering.of(Domain.likedBy(List.of("plants")), "wheat", 7, 0));
		assertEquals(new Offering(64, 16), Offering.of(Domain.likedBy(List.of("plants")), "wheat", 64, 0));
		assertEquals(new Offering(1, 1), Offering.of(Domain.likedBy(List.of("metals")), "diamond", 5, 19));
		assertEquals(Offering.NONE, Offering.of(Domain.likedBy(List.of("plants")), "wheat", 3, 0));
		assertEquals(Offering.NONE, Offering.of(Domain.likedBy(List.of("war")), "wheat", 64, 0));
		assertEquals(Offering.NONE, Offering.of(Domain.likedBy(List.of("war")), "diamond", 64, Offering.DAILY));
	}

	@Test
	void everythingAGodLikesIsWorthOffering() {
		for (String sphere : List.of("war", "metals", "plants", "water", "sun", "death", "wind", "mercy", "music")) {
			List<String> liked = Domain.likedBy(List.of(sphere));
			assertTrue(liked.size() >= 5, sphere);
			for (String item : liked) assertTrue(Offering.of(liked, item, 64, 0).favor() > 0, sphere + " " + item);
		}
		List<String> both = Domain.likedBy(List.of("sun", "agriculture"));
		assertTrue(both.subList(0, 8).containsAll(List.of("candle", "bread")) && both.contains("wheat"), both.toString());
	}

	@Test
	void everySphereBelongsToOneDomain() {
		// All spheres of the game, from the Dwarf Fortress wiki.
		String all = "agriculture animals art balance beauty birth blight boundaries caverns chaos charity children coasts consolation courage "
			+ "crafts creation dance darkness dawn day death deformity depravity discipline disease dreams dusk duty earth family fame fate "
			+ "fertility festivals fire fish fishing food forgiveness fortresses freedom gambling games generosity happiness healing "
			+ "hospitality hunting inspiration jealousy jewels justice labor lakes laws lies light lightning longevity love loyalty luck lust "
			+ "marriage mercy metals minerals misery mist moon mountains muck murder music nature night nightmares oaths oceans order painting "
			+ "peace persuasion plants poetry pregnancy rain rainbows rebirth revelry revenge rivers rulership rumors sacrifice salt "
			+ "scholarship seasons silence sky song speech stars storms strength suicide sun theft thralldom thunder torture trade travelers "
			+ "treachery trees trickery truth twilight valor victory volcanos war water wealth weather wind wisdom writing youth";
		for (String sphere : all.split(" ")) {
			long domains = java.util.Arrays.stream(Domain.values()).filter(d -> d.covers(sphere)).count();
			assertEquals(1, domains, sphere);
		}
		assertEquals(Domain.EARTH, Domain.of(List.of("MOUNTAINS", "metals")));
		assertEquals(Domain.FIRE, Domain.of(List.of("sun", "agriculture")));
		assertEquals(Domain.NATURE, Domain.of(List.of("sun", "agriculture", "food")));
		assertEquals(Domain.MERCY, Domain.of(List.of()));
	}
}
