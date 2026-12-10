package com.coflnet.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InfoDisplayPayloadParserTest {
    @Test void parsesMinimalPayload() throws InfoDisplayPayloadParser.ParseException {
        InfoDisplayPayload payload = InfoDisplayPayloadParser.parse("{\"id\":1}");
        assertEquals(1, payload.id);
        assertNull(payload.title);
        assertTrue(payload.lines.isEmpty());
        assertEquals(0, payload.ttlSeconds);
        assertFalse(payload.clear);
    }

    @Test void parsesMixedPlainAndObjectLines() throws InfoDisplayPayloadParser.ParseException {
        InfoDisplayPayload payload = InfoDisplayPayloadParser.parse(
                "{\"id\":2,\"title\":\"§6Flips\",\"lines\":[\"§aplain line\","
                        + "{\"text\":\"clickable\",\"hover\":\"hover text\",\"onClick\":\"suggest:/foo\"}],\"ttl\":30}");
        assertEquals(2, payload.id);
        assertEquals("§6Flips", payload.title);
        assertEquals(2, payload.lines.size());
        assertEquals("§aplain line", payload.lines.get(0).text);
        assertNull(payload.lines.get(0).hover);
        assertEquals("clickable", payload.lines.get(1).text);
        assertEquals("hover text", payload.lines.get(1).hover);
        assertEquals("suggest:/foo", payload.lines.get(1).onClick);
        assertEquals(30, payload.ttlSeconds);
    }

    @Test void parsesClearFlag() throws InfoDisplayPayloadParser.ParseException {
        InfoDisplayPayload payload = InfoDisplayPayloadParser.parse("{\"id\":3,\"clear\":true}");
        assertEquals(3, payload.id);
        assertTrue(payload.clear);
    }

    @Test void rejectsIdOutOfRange() {
        InfoDisplayPayloadParser.ParseException ex = assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse("{\"id\":4}"));
        assertTrue(ex.getMessage().contains("id"));

        assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse("{\"id\":0}"));
    }

    @Test void rejectsMissingId() {
        assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse("{\"title\":\"no id\"}"));
    }

    @Test void rejectsMalformedJson() {
        assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse("{not json"));
        assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse(""));
        assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse(null));
        assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse("[1,2,3]"));
    }

    @Test void ttlDefaultsToPermanentAndNegativeIsClamped() throws InfoDisplayPayloadParser.ParseException {
        assertEquals(0, InfoDisplayPayloadParser.parse("{\"id\":1}").ttlSeconds);
        assertEquals(0, InfoDisplayPayloadParser.parse("{\"id\":1,\"ttl\":-5}").ttlSeconds);
        assertEquals(60, InfoDisplayPayloadParser.parse("{\"id\":1,\"ttl\":60}").ttlSeconds);
    }

    @Test void capsLineCountAndLength() throws InfoDisplayPayloadParser.ParseException {
        StringBuilder linesJson = new StringBuilder("[");
        for (int i = 0; i < 40; i++) {
            if (i > 0) linesJson.append(",");
            linesJson.append("\"line").append(i).append("\"");
        }
        linesJson.append("]");
        InfoDisplayPayload payload = InfoDisplayPayloadParser.parse("{\"id\":1,\"lines\":" + linesJson + "}");
        assertEquals(InfoDisplayPayloadParser.MAX_LINES, payload.lines.size());

        String longText = "x".repeat(500);
        InfoDisplayPayload capped = InfoDisplayPayloadParser.parse("{\"id\":1,\"lines\":[\"" + longText + "\"]}");
        assertEquals(InfoDisplayPayloadParser.MAX_LINE_LENGTH, capped.lines.get(0).text.length());
    }

    @Test void rejectsNonArrayLines() {
        assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse("{\"id\":1,\"lines\":\"not an array\"}"));
    }

    @Test void rejectsInvalidLineEntry() {
        // A nested array is neither a primitive (plain string) nor an object ({"text":...}).
        assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse("{\"id\":1,\"lines\":[[1,2]]}"));
    }

    @Test void rejectsNonStringTextFieldsAndKeepsOversizedNumbersOutOfRange() throws InfoDisplayPayloadParser.ParseException {
        // Gson throws unchecked exceptions for these shapes; callers only handle ParseException.
        assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse("{\"id\":1,\"title\":{}}"));
        assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse("{\"id\":1,\"lines\":[{\"text\":[1,2]}]}"));
        // 2^32 + 1 used to be narrowed to the valid id 1.
        assertThrows(InfoDisplayPayloadParser.ParseException.class,
                () -> InfoDisplayPayloadParser.parse("{\"id\":4294967297}"));
        // 3e9 seconds used to wrap negative and become 0, which means permanent.
        assertEquals(Integer.MAX_VALUE, InfoDisplayPayloadParser.parse("{\"id\":1,\"ttl\":3000000000}").ttlSeconds);
    }

    private static InfoDisplayPayload.InfoDisplayLine firstLine(String lineJson) throws InfoDisplayPayloadParser.ParseException {
        return InfoDisplayPayloadParser.parse("{\"id\":1,\"lines\":[" + lineJson + "]}").lines.get(0);
    }

    @Test void parsesParts() throws InfoDisplayPayloadParser.ParseException {
        InfoDisplayPayload.InfoDisplayLine line = firstLine("{\"text\":\"Skip Snooze More\",\"onClick\":\"/old\",\"parts\":["
                + "{\"text\":\"[Skip] \",\"hover\":\"h1\",\"onClick\":\"/skip\"},"
                + "{\"text\":\"[Snooze 2h] \",\"onClick\":\"/snooze\"},"
                + "{\"text\":\"[More]\",\"hover\":\"h3\"}]}");
        assertEquals(3, line.parts.size());
        assertEquals("[Skip] ", line.parts.get(0).text);
        assertEquals("h1", line.parts.get(0).hover);
        assertEquals("/skip", line.parts.get(0).onClick);
        assertNull(line.parts.get(1).hover);
        assertEquals("/snooze", line.parts.get(1).onClick);
        assertNull(line.parts.get(2).onClick);
        assertEquals("[Skip] [Snooze 2h] [More]", line.text);
    }

    @Test void plainLinesFallBackToASinglePart() throws InfoDisplayPayloadParser.ParseException {
        InfoDisplayPayload.InfoDisplayLine plain = firstLine("\"hello\"");
        assertEquals(1, plain.parts.size());
        assertEquals("hello", plain.parts.get(0).text);

        InfoDisplayPayload.InfoDisplayLine object = firstLine("{\"text\":\"t\",\"hover\":\"h\",\"onClick\":\"/c\"}");
        assertEquals(1, object.parts.size());
        assertEquals("t", object.parts.get(0).text);
        assertEquals("h", object.parts.get(0).hover);
        assertEquals("/c", object.parts.get(0).onClick);
    }

    @Test void nullAndEmptyPartsMeanNoParts() throws InfoDisplayPayloadParser.ParseException {
        for (String parts : new String[]{"null", "[]"}) {
            InfoDisplayPayload.InfoDisplayLine line = firstLine("{\"text\":\"fallback\",\"onClick\":\"/c\",\"parts\":" + parts + "}");
            assertEquals(1, line.parts.size());
            assertEquals("fallback", line.parts.get(0).text);
            assertEquals("/c", line.parts.get(0).onClick);
        }
    }

    @Test void capsPartCount() throws InfoDisplayPayloadParser.ParseException {
        StringBuilder parts = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            parts.append(i > 0 ? "," : "").append("{\"text\":\"p").append(i).append("\"}");
        }
        InfoDisplayPayload.InfoDisplayLine line = firstLine("{\"parts\":[" + parts + "]}");
        assertEquals(InfoDisplayPayloadParser.MAX_PARTS, line.parts.size());
        assertEquals("p7", line.parts.get(7).text);
    }

    @Test void truncatesJoinedLengthFromTheLastParts() throws InfoDisplayPayloadParser.ParseException {
        String a = "a".repeat(150);
        String b = "b".repeat(150);
        InfoDisplayPayload.InfoDisplayLine line = firstLine("{\"parts\":[{\"text\":\"" + a + "\"},{\"text\":\"" + b
                + "\"},{\"text\":\"c\"}]}");
        assertEquals(InfoDisplayPayloadParser.MAX_LINE_LENGTH, line.text.length());
        assertEquals(150, line.parts.get(0).text.length());
        assertEquals(50, line.parts.get(1).text.length());
        assertEquals("", line.parts.get(2).text);
    }

    @Test void rejectsMalformedParts() {
        String[] bad = {
                "{\"parts\":\"x\"}",
                "{\"parts\":{}}",
                "{\"parts\":[\"plain\"]}",
                "{\"parts\":[{\"hover\":\"no text\"}]}",
                "{\"parts\":[{\"text\":[1]}]}",
                "{\"parts\":[{\"text\":\"t\",\"onClick\":{}}]}"
        };
        for (String line : bad) {
            assertThrows(InfoDisplayPayloadParser.ParseException.class, () -> firstLine(line), line);
        }
    }

    @Test void malformedPartPastTheCapStillFails() {
        StringBuilder parts = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            parts.append("{\"text\":\"p\"},");
        }
        parts.append("{\"hover\":\"ninth has no text\"}");
        assertThrows(InfoDisplayPayloadParser.ParseException.class, () -> firstLine("{\"parts\":[" + parts + "]}"));
    }

    @Test void keepsLineLevelFieldsWhenPartsArePresent() throws InfoDisplayPayloadParser.ParseException {
        InfoDisplayPayload.InfoDisplayLine line = firstLine("{\"text\":\"legacy\",\"hover\":\"lh\",\"onClick\":\"/lc\","
                + "\"parts\":[{\"text\":\"a\"}]}");
        assertEquals("a", line.text); // joined part text
        assertEquals("lh", line.hover);
        assertEquals("/lc", line.onClick);
        assertEquals(1, line.parts.size());
    }

    @Test void capsHoverLengthWithoutFailing() throws InfoDisplayPayloadParser.ParseException {
        String longHover = "h".repeat(InfoDisplayPayloadParser.MAX_HOVER_LENGTH + 500);
        InfoDisplayPayload.InfoDisplayLine line = firstLine("{\"text\":\"t\",\"hover\":\"" + longHover
                + "\",\"parts\":[{\"text\":\"a\",\"hover\":\"" + longHover + "\"}]}");
        assertEquals(InfoDisplayPayloadParser.MAX_HOVER_LENGTH, line.hover.length());
        assertEquals(InfoDisplayPayloadParser.MAX_HOVER_LENGTH, line.parts.get(0).hover.length());
    }
}
