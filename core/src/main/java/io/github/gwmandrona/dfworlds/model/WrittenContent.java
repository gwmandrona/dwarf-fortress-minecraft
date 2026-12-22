package io.github.gwmandrona.dfworlds.model;

/** A book, poem or other text. */
public record WrittenContent(int id, String title, String type, int authorId) {
}
