package io.github.gwmandrona.dfworlds.guide;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What to do next, from the first day to the end of an age. The steps are in {@code dfworlds/guide/walkthrough.txt}.
 * Nobody has to follow them: they get ticked off in any order.
 */
public record Walkthrough(List<Stage> stages) {
	/** As many as fit on one page of the journal. */
	public static final int MOST_STEPS = 6;
	private static final Walkthrough WAY = parse(GuideText.load("walkthrough"));

	/** @param icon the id of an item */
	public record Stage(String title, String icon, List<Step> steps) {
		public boolean isDone(Set<String> done) {
			return steps.stream().allMatch(step -> step.isDone(done));
		}
	}

	/**
	 * @param marks any one of them is enough
	 * @param page  the page that explains it
	 */
	public record Step(String title, List<Mark> marks, String page, String how) {
		public boolean isDone(Set<String> done) {
			return marks.stream().anyMatch(mark -> done.contains(mark.toString()));
		}
	}

	public static Walkthrough way() {
		return WAY;
	}

	static Walkthrough parse(String text) {
		return new Walkthrough(GuideText.parse("walkthrough", text, Set.of("done", "page")).stream()
			.map(part -> new Stage(part.title(), part.icon(), part.entries().stream().map(Walkthrough::step).toList())).toList());
	}

	private static Step step(GuideText.Entry entry) {
		List<Mark> marks = Mark.list(entry.field("done", ""));
		if (marks.isEmpty() || entry.sections().getFirst().blocks().size() != 1 || !(entry.sections().getFirst().blocks().getFirst() instanceof Guide.Text how)) {
			throw new IllegalArgumentException("The step \"" + entry.title() + "\" needs a line \"done:\" and one paragraph");
		}
		return new Step(entry.title(), marks, entry.field("page", ""), how.words());
	}

	/** The first stage with something left to do, or the last one. */
	public int current(Set<String> done) {
		for (int i = 0; i < stages.size(); i++) {
			if (!stages.get(i).isDone(done)) {
				return i;
			}
		}
		return stages.size() - 1;
	}

	/** Everything that has to be noticed for this and for the {@link Guide}. */
	public static Set<Mark> watched() {
		Set<Mark> all = new LinkedHashSet<>(Guide.book().marks());
		WAY.stages.forEach(stage -> stage.steps().forEach(step -> all.addAll(step.marks())));
		return all;
	}
}
