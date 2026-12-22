package io.github.gwmandrona.dfworlds.model;

/**
 * Something that happened.
 *
 * <p>The two export files name types and fields differently, so both spellings are kept. For a death, {@code type} is
 * "hf died" with the field "hfid", and {@code plusType} is "hist_figure_died" with the field "victim_hf". Use
 * {@link Fields#firstIntOf} to read either.
 *
 * @param type      from legends.xml, or an empty string
 * @param plusType  from legends_plus.xml, or an empty string
 */
public record HistoricalEvent(int id, String type, String plusType, int year, int seconds72, Fields fields) {
	public boolean isType(String either) {
		return type.equals(either) || plusType.equals(either);
	}
}
