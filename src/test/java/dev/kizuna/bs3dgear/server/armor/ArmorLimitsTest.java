package dev.kizuna.bs3dgear.server.armor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArmorLimitsTest {
    @Test
    void missingFileWritesDefaultsThatReadBackUnchanged(@TempDir Path directory) {
        assertEquals(ArmorLimits.DEFAULTS, ArmorLimits.load(directory));
        assertEquals(ArmorLimits.DEFAULTS, ArmorLimits.load(directory));
    }

    @Test
    void editedLimitsAreRead(@TempDir Path directory) throws IOException {
        Files.writeString(directory.resolve(ArmorLimits.FILE_NAME), """
                {"version": 2, "piece_armor": {"head": 2, "body": 3, "arms": 1.5, "legs": 1, "feet": 1},
                 "part_armor": {"head": 4, "body": 9, "arms": 6, "legs": 7, "feet": 3}, "part_toughness": 1.5,
                 "piece_toughness": 0.5, "total_armor": 30, "total_toughness": 20}
                """);
        var limits = ArmorLimits.load(directory);
        assertEquals(3.0, limits.pieceArmor(ArmorPart.BODY));
        assertEquals(1.5, limits.pieceArmor(ArmorPart.ARMS));
        assertEquals(0.5, limits.pieceToughness());
        assertEquals(9.0, limits.partArmor(ArmorPart.BODY));
        assertEquals(1.5, limits.partToughness());
        assertEquals(30.0, limits.totalArmor());
    }

    @Test
    void defaultPartLimitsAreNetheriteArmorAndDiamondToughness() {
        var limits = ArmorLimits.DEFAULTS;
        assertEquals(3.0, limits.partArmor(ArmorPart.HEAD));
        assertEquals(8.0, limits.partArmor(ArmorPart.BODY));
        assertEquals(5.33, limits.partArmor(ArmorPart.ARMS));
        assertEquals(6.0, limits.partArmor(ArmorPart.LEGS));
        assertEquals(3.0, limits.partArmor(ArmorPart.FEET));
        assertEquals(2.0, limits.partToughness());
    }

    @Test
    void untouchedOldFileUpgradesToTheNewDefaultsAndIsWrittenBack(@TempDir Path directory) throws IOException {
        Path file = directory.resolve(ArmorLimits.FILE_NAME);
        Files.writeString(file, """
                {"version": 1, "piece_armor": {"head": 1.0, "body": 2.0, "arms": 2.0, "legs": 1.0, "feet": 1.0},
                 "piece_toughness": 1.0, "total_armor": 24.0, "total_toughness": 14.0}
                """);
        assertEquals(ArmorLimits.DEFAULTS, ArmorLimits.load(directory));
        String written = Files.readString(file);
        assertEquals(ArmorLimits.DEFAULTS, ArmorLimits.load(directory));
        assertEquals(written, Files.readString(file));
    }

    @Test
    void editedOldValuesSurviveTheUpgrade(@TempDir Path directory) throws IOException {
        Files.writeString(directory.resolve(ArmorLimits.FILE_NAME), """
                {"version": 1, "piece_armor": {"head": 0.5, "body": 2.5, "arms": 2, "legs": 1, "feet": 1},
                 "piece_toughness": 1, "total_armor": 18, "total_toughness": 6}
                """);
        var limits = ArmorLimits.load(directory);
        assertEquals(0.5, limits.pieceArmor(ArmorPart.HEAD));
        assertEquals(2.5, limits.pieceArmor(ArmorPart.BODY));
        assertEquals(2.0, limits.pieceArmor(ArmorPart.LEGS));
        assertEquals(18.0, limits.totalArmor());
        assertEquals(6.0, limits.totalToughness());
        assertEquals(8.0, limits.partArmor(ArmorPart.BODY));
    }

    @Test
    void unknownMissingOrNegativeValuesAreRejected() {
        String valid = """
                {"version": 2, "piece_armor": {"head": 1, "body": 3, "arms": 2, "legs": 2, "feet": 1},
                 "part_armor": {"head": 3, "body": 8, "arms": 5, "legs": 6, "feet": 3}, "part_toughness": 2,
                 "piece_toughness": 1, "total_armor": 24, "total_toughness": 14%s}
                """;
        assertThrows(IllegalArgumentException.class, () -> ArmorLimits.parse(valid.formatted(", \"extra\": 1"), "t"));
        assertThrows(IllegalArgumentException.class, () -> ArmorLimits.parse(
                valid.formatted("").replace("\"total_armor\": 24, ", ""), "t"));
        assertThrows(IllegalArgumentException.class, () -> ArmorLimits.parse(
                valid.formatted("").replace("\"total_armor\": 24", "\"total_armor\": -1"), "t"));
        assertThrows(IllegalArgumentException.class, () -> ArmorLimits.parse(
                valid.formatted("").replace("\"feet\": 3", "\"feet\": 3, \"hands\": 1"), "t"));
        assertThrows(IllegalArgumentException.class, () -> ArmorLimits.parse(
                valid.formatted("").replace("\"arms\": 5, ", ""), "t"));
    }
}
