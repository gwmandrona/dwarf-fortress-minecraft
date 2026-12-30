package io.github.gwmandrona.dfworlds.story;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.property.Holding;
import io.github.gwmandrona.dfworlds.story.Parcels.Parcel;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks which land towns can sell. */
class ParcelsTest {
	private static DfWorld sample;
	private static History history;

	@BeforeAll
	static void load(@TempDir Path empty) {
		sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
		history = new History(sample);
	}

	@Test
	void landLiesClearOfEverythingThatWasThere() {
		int towns = 0;
		for (Site site : sample.sites()) {
			TownPlan plan = TownPlan.of(history, new Residents(history), site);
			List<Parcel> all = Parcels.of(plan, false, 0);
			assertEquals(all, Parcels.of(plan, false, 0), "Different each time");
			if (plan.fate().kind() == SiteFate.Kind.WILD || plan.plots().stream().noneMatch(p -> p.use() == TownPlan.Use.HOME)) {
				assertTrue(all.isEmpty(), "Somebody sells land in " + site);
				continue;
			}
			towns++;
			assertTrue(all.stream().filter(p -> p.kind() == Holding.Kind.PLOT).count() >= 8, "Too little land in " + site);
			assertTrue(all.stream().anyMatch(p -> p.kind() == Holding.Kind.ESTATE), "No large land in " + site);
			for (Parcel parcel : all) {
				for (TownPlan.Plot plot : plan.plots()) {
					if (!plan.underground() || plot.use() == TownPlan.Use.GATE) assertFalse(parcel.overlaps(plot), parcel + " and " + plot + " in " + site);
				}
				assertFalse(Math.abs(parcel.x()) <= parcel.kind().reach() && Math.abs(parcel.z()) <= parcel.kind().reach(), "Somebody sells the square");
			}
			assertTrue(Parcels.of(plan, false, 3).stream().allMatch(p -> p.ring() <= 3), "Land behind the wall");
		}
		assertTrue(towns > 10);
	}

	@Test
	void housesFitOnTheSmallestPlot() {
		for (Site site : sample.sites()) {
			TownPlan plan = TownPlan.of(history, new Residents(history), site);
			for (Parcel parcel : Parcels.of(plan, false, 0)) {
				TownPlan.Plot house = Parcels.house(plan, parcel.x(), parcel.z());
				assertTrue(house.reachX() < Holding.Kind.PLOT.reach() && house.reachZ() < Holding.Kind.PLOT.reach());
				assertEquals(162, Parcels.floorOf(house));
			}
		}
	}
}
