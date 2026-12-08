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
                {"version": 1, "piece_armor": {"head": 2, "body": 3, "arms": 1.5, "legs": 1, "feet": 1},
                 "piece_toughness": 0.5, "total_armor": 30, "total_toughness": 20}
                """);
        var limits = ArmorLimits.load(directory);
        assertEquals(3.0, limits.pieceArmor(ArmorPart.BODY));
        assertEquals(1.5, limits.pieceArmor(ArmorPart.ARMS));
        assertEquals(0.5, limits.pieceToughness());
        assertEquals(30.0, limits.totalArmor());
    }

    @Test
    void unknownMissingOrNegativeValuesAreRejected() {
        String valid = """
                {"version": 1, "piece_armor": {"head": 1, "body": 2, "arms": 2, "legs": 1, "feet": 1},
                 "piece_toughness": 1, "total_armor": 24, "total_toughness": 14%s}
                """;
        assertThrows(IllegalArgumentException.class, () -> ArmorLimits.parse(valid.formatted(", \"extra\": 1"), "t"));
        assertThrows(IllegalArgumentException.class, () -> ArmorLimits.parse(
                valid.formatted("").replace("\"total_armor\": 24, ", ""), "t"));
        assertThrows(IllegalArgumentException.class, () -> ArmorLimits.parse(
                valid.formatted("").replace("\"total_armor\": 24", "\"total_armor\": -1"), "t"));
        assertThrows(IllegalArgumentException.class, () -> ArmorLimits.parse(
                valid.formatted("").replace("\"feet\": 1", "\"feet\": 1, \"hands\": 1"), "t"));
        assertThrows(IllegalArgumentException.class, () -> ArmorLimits.parse(
                valid.formatted("").replace("\"arms\": 2, ", ""), "t"));
    }
}
