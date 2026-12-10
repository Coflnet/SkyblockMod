package com.coflnet.core;

import java.util.Collections;
import java.util.List;

/**
 * Parsed, validated content pushed to one of the 1-3 permanent HUD "info
 * displays". Immutable value holder produced by {@link InfoDisplayPayloadParser};
 * has no Minecraft dependency so it can be built and unit tested off the game
 * thread.
 */
public final class InfoDisplayPayload {
    public final int id;
    public final String title;
    public final List<InfoDisplayLine> lines;
    public final int ttlSeconds;
    public final boolean clear;

    public InfoDisplayPayload(int id, String title, List<InfoDisplayLine> lines, int ttlSeconds, boolean clear) {
        this.id = id;
        this.title = title;
        this.lines = lines == null ? Collections.emptyList() : List.copyOf(lines);
        this.ttlSeconds = ttlSeconds;
        this.clear = clear;
    }

    /** One clickable segment of a line, with its own hover and click action. */
    public static final class InfoDisplayPart {
        public final String text;
        public final String hover;
        public final String onClick;

        public InfoDisplayPart(String text, String hover, String onClick) {
            this.text = text == null ? "" : text;
            this.hover = hover;
            this.onClick = onClick;
        }
    }

    /**
     * One line of display content; either a plain string or a TextElement-like object.
     * A line always holds at least one part: a plain line is a single part carrying the
     * line's own text, hover and onClick. When the payload sent {@code parts}, {@link #text}
     * is the joined part text and the renderer uses only {@link #parts}.
     */
    public static final class InfoDisplayLine {
        public final String text;
        public final String hover;
        public final String onClick;
        public final List<InfoDisplayPart> parts;

        public InfoDisplayLine(String text, String hover, String onClick) {
            this.text = text == null ? "" : text;
            this.hover = hover;
            this.onClick = onClick;
            this.parts = List.of(new InfoDisplayPart(this.text, hover, onClick));
        }

        /** A line made of several independently clickable parts; line-level hover/onClick are kept but ignored for rendering. */
        public InfoDisplayLine(List<InfoDisplayPart> parts, String hover, String onClick) {
            this.parts = List.copyOf(parts);
            StringBuilder joined = new StringBuilder();
            for (InfoDisplayPart part : this.parts) {
                joined.append(part.text);
            }
            this.text = joined.toString();
            this.hover = hover;
            this.onClick = onClick;
        }
    }
}
