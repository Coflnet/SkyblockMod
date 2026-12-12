package com.coflnet.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScoreboardParserTest {
    @Test void extractsPurseAndModernAreaGlyph() {
        var values = ScoreboardParser.getRelevantLines(new String[]{
                "SKYBLOCK", "Purse: 12,345,678", "  The Garden", "www.hypixel.net"});
        assertEquals("Purse: 12,345,678", values.left());
        assertEquals("  The Garden", values.right());
    }

    @Test void extractsMotesAndRiftLocation() {
        var values = ScoreboardParser.getRelevantLines(new String[]{
                "SKYBLOCK", "Motes: 1,234", " \u0444 Wizard Tower", "www.hypixel.net"});
        assertEquals("Motes: 1,234", values.left());
        assertEquals(" \u0444 Wizard Tower", values.right());
    }

    @Test void extractsLegacyGlyphAndPiggy() {
        var values = ScoreboardParser.getRelevantLines(new String[]{"Piggy: 7", " \u23E3 Hub"});
        assertEquals("Piggy: 7", values.left());
        assertEquals(" \u23E3 Hub", values.right());
    }

    @Test void indentedNonAreaLineDoesNotReplaceTheLocation() {
        var values = ScoreboardParser.getRelevantLines(new String[]{
                "Purse: 5", " \uE067 Hub", "  Objective line"});
        assertEquals(" \uE067 Hub", values.right());
    }

    @Test void additiveMotesLineIsStillReportedAsLeftValue() {
        var values = ScoreboardParser.getRelevantLines(new String[]{"Motes: 1,234 (+5)"});
        assertEquals("Motes: 1,234 (+5)", values.left());
    }

    @Test void recognizesFormattedHypixelFooter() {
        assertTrue(ScoreboardParser.containsHypixelFooter(
                new String[]{"§ewww.§6hypixel§e.net "}));
        assertFalse(ScoreboardParser.containsHypixelFooter(new String[]{"www.hypixel.net§x"}));
        assertFalse(ScoreboardParser.containsHypixelFooter(new String[]{"www.example.net"}));
    }
}
