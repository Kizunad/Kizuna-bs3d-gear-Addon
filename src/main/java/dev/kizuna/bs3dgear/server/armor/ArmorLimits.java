package dev.kizuna.bs3dgear.server.armor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 护甲相加的上限：零件按部位封顶，零件韧性全身合计封顶，全身护甲与韧性再封顶。
 * 服务端启动时读 config/bs3d_gear/armor.json，文件不存在时写出默认值。
 */
public record ArmorLimits(Map<ArmorPart, Double> pieceArmor, double pieceToughness,
                          double totalArmor, double totalToughness) {
    public static final String FILE_NAME = "armor.json";
    private static final int VERSION = 1;
    private static final double HEAD_PIECES = 1.0;
    private static final double BODY_PIECES = 2.0;
    private static final double ARMS_PIECES = 2.0;
    private static final double LEGS_PIECES = 1.0;
    private static final double FEET_PIECES = 1.0;
    private static final double PIECE_TOUGHNESS = 1.0;
    private static final double TOTAL_ARMOR = 24.0;
    private static final double TOTAL_TOUGHNESS = 14.0;
    public static final ArmorLimits DEFAULTS = new ArmorLimits(
            Map.of(ArmorPart.HEAD, HEAD_PIECES, ArmorPart.BODY, BODY_PIECES, ArmorPart.ARMS, ARMS_PIECES,
                    ArmorPart.LEGS, LEGS_PIECES, ArmorPart.FEET, FEET_PIECES),
            PIECE_TOUGHNESS, TOTAL_ARMOR, TOTAL_TOUGHNESS);
    private static final Set<String> KEYS = Set.of("version", "piece_armor", "piece_toughness",
            "total_armor", "total_toughness");
    private static final String DEFAULT_TEXT = """
            {
              "version": 1,
              "piece_armor": {"head": 1.0, "body": 2.0, "arms": 2.0, "legs": 1.0, "feet": 1.0},
              "piece_toughness": 1.0,
              "total_armor": 24.0,
              "total_toughness": 14.0
            }
            """;

    public ArmorLimits {
        if (pieceArmor.keySet().size() != ArmorPart.values().length) {
            throw new IllegalArgumentException("零件护甲上限必须覆盖五个部位");
        }
        for (double value : pieceArmor.values()) {
            requireLimit(value);
        }
        requireLimit(pieceToughness);
        requireLimit(totalArmor);
        requireLimit(totalToughness);
        pieceArmor = Map.copyOf(pieceArmor);
    }

    public double pieceArmor(ArmorPart part) {
        return pieceArmor.get(part);
    }

    public static ArmorLimits load(Path directory) {
        // 读取失败就拒绝启动，不能悄悄退回默认值，免得管理员以为改动已生效。
        Path file = directory.resolve(FILE_NAME);
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(directory);
                Files.writeString(file, DEFAULT_TEXT);
            }
            return parse(Files.readString(file), file.toString());
        } catch (IOException failure) {
            throw new UncheckedIOException("无法读取 " + file, failure);
        }
    }

    static ArmorLimits parse(String text, String location) {
        JsonObject document;
        try {
            document = JsonParser.parseString(text).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException invalid) {
            throw new IllegalArgumentException(location + "：不是 JSON 对象", invalid);
        }
        requireKeys(document.keySet(), KEYS, location);
        if (number(document, "version", location) != VERSION) {
            throw new IllegalArgumentException(location + "：version 必须为 " + VERSION);
        }
        if (!(document.get("piece_armor") instanceof JsonObject pieceTable)) {
            throw new IllegalArgumentException(location + "：piece_armor 必须是对象");
        }
        var pieces = new EnumMap<ArmorPart, Double>(ArmorPart.class);
        for (ArmorPart part : ArmorPart.values()) {
            pieces.put(part, number(pieceTable, part.name().toLowerCase(Locale.ROOT), location));
        }
        requireKeys(pieceTable.keySet(), Set.of("head", "body", "arms", "legs", "feet"), location);
        return new ArmorLimits(pieces,
                number(document, "piece_toughness", location),
                number(document, "total_armor", location),
                number(document, "total_toughness", location));
    }

    private static void requireKeys(Set<String> actual, Set<String> expected, String location) {
        if (!actual.equals(expected)) {
            throw new IllegalArgumentException(location + "：键必须正好是 " + expected + "，实际 " + actual);
        }
    }

    private static double number(JsonObject document, String key, String location) {
        JsonElement value = document.get(key);
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
            throw new IllegalArgumentException(location + "：缺少数值 " + key);
        }
        return primitive.getAsDouble();
    }

    private static void requireLimit(double value) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException("护甲上限必须是非负有限数：" + value);
        }
    }
}
