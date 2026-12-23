package dev.kizuna.bs3dgear.server.armor;

import com.google.gson.GsonBuilder;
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
 * 护甲相加的上限：零件按部位封顶，零件韧性全身合计封顶；甲层加零件按部位再封一道，最后封全身合计。
 * 部位总封顶默认等于原版下界合金同部位的护甲（臂没有原版甲，按胸甲的三分之二折），韧性默认到钻石为止。
 * 服务端启动时读 config/bs3d_gear/armor.json，文件不存在时写出默认值，旧版文件补上新键后写回。
 */
public record ArmorLimits(Map<ArmorPart, Double> pieceArmor, double pieceToughness,
                          Map<ArmorPart, Double> partArmor, double partToughness,
                          double totalArmor, double totalToughness) {
    public static final String FILE_NAME = "armor.json";
    private static final int VERSION = 2;
    private static final double HEAD_PIECES = 1.0;
    private static final double BODY_PIECES = 3.0;
    private static final double ARMS_PIECES = 2.0;
    private static final double LEGS_PIECES = 2.0;
    private static final double FEET_PIECES = 1.0;
    private static final double PIECE_TOUGHNESS = 1.0;
    private static final double HEAD_TOTAL = 3.0;
    private static final double BODY_TOTAL = 8.0;
    private static final double ARMS_TOTAL = 5.33;
    private static final double LEGS_TOTAL = 6.0;
    private static final double FEET_TOTAL = 3.0;
    private static final double PART_TOUGHNESS = 2.0;
    private static final double TOTAL_ARMOR = 24.0;
    private static final double TOTAL_TOUGHNESS = 8.0;
    public static final ArmorLimits DEFAULTS = new ArmorLimits(
            Map.of(ArmorPart.HEAD, HEAD_PIECES, ArmorPart.BODY, BODY_PIECES, ArmorPart.ARMS, ARMS_PIECES,
                    ArmorPart.LEGS, LEGS_PIECES, ArmorPart.FEET, FEET_PIECES),
            PIECE_TOUGHNESS,
            Map.of(ArmorPart.HEAD, HEAD_TOTAL, ArmorPart.BODY, BODY_TOTAL, ArmorPart.ARMS, ARMS_TOTAL,
                    ArmorPart.LEGS, LEGS_TOTAL, ArmorPart.FEET, FEET_TOTAL),
            PART_TOUGHNESS, TOTAL_ARMOR, TOTAL_TOUGHNESS);
    private static final Set<String> KEYS = Set.of("version", "piece_armor", "piece_toughness",
            "part_armor", "part_toughness", "total_armor", "total_toughness");
    private static final String DEFAULT_TEXT = """
            {
              "version": 2,
              "piece_armor": {"head": 1.0, "body": 3.0, "arms": 2.0, "legs": 2.0, "feet": 1.0},
              "piece_toughness": 1.0,
              "part_armor": {"head": 3.0, "body": 8.0, "arms": 5.33, "legs": 6.0, "feet": 3.0},
              "part_toughness": 2.0,
              "total_armor": 24.0,
              "total_toughness": 8.0
            }
            """;
    // 版本 1 的默认值；升级时只换掉管理员没动过的。
    private static final double OLD_BODY_PIECES = 2.0;
    private static final double OLD_LEGS_PIECES = 1.0;
    private static final double OLD_TOTAL_TOUGHNESS = 14.0;

    public ArmorLimits {
        requireParts(pieceArmor);
        requireParts(partArmor);
        requireLimit(pieceToughness);
        requireLimit(partToughness);
        requireLimit(totalArmor);
        requireLimit(totalToughness);
        pieceArmor = Map.copyOf(pieceArmor);
        partArmor = Map.copyOf(partArmor);
    }

    public double pieceArmor(ArmorPart part) {
        return pieceArmor.get(part);
    }

    /** 一个部位甲层加零件的总上限。 */
    public double partArmor(ArmorPart part) {
        return partArmor.get(part);
    }

    public static ArmorLimits load(Path directory) {
        // 读取失败就拒绝启动，不能悄悄退回默认值，免得管理员以为改动已生效。
        Path file = directory.resolve(FILE_NAME);
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(directory);
                Files.writeString(file, DEFAULT_TEXT);
            }
            String text = Files.readString(file);
            String upgraded = upgrade(text);
            if (!upgraded.equals(text)) {
                Files.writeString(file, upgraded);
            }
            return parse(upgraded, file.toString());
        } catch (IOException failure) {
            throw new UncheckedIOException("无法读取 " + file, failure);
        }
    }

    /** 版本 1 的文件补上部位总封顶；没动过的旧默认值换成新默认值，改过的照留。别的版本和坏文件原样交给解析去报错。 */
    static String upgrade(String text) {
        JsonObject document;
        try {
            document = JsonParser.parseString(text).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException invalid) {
            return text;
        }
        if (!isNumber(document, "version", 1)) {
            return text;
        }
        var defaults = JsonParser.parseString(DEFAULT_TEXT).getAsJsonObject();
        var defaultPieces = defaults.getAsJsonObject("piece_armor");
        if (document.get("piece_armor") instanceof JsonObject pieces) {
            if (isNumber(pieces, "body", OLD_BODY_PIECES)) {
                pieces.add("body", defaultPieces.get("body"));
            }
            if (isNumber(pieces, "legs", OLD_LEGS_PIECES)) {
                pieces.add("legs", defaultPieces.get("legs"));
            }
        }
        if (isNumber(document, "total_toughness", OLD_TOTAL_TOUGHNESS)) {
            document.add("total_toughness", defaults.get("total_toughness"));
        }
        for (String key : Set.of("version", "part_armor", "part_toughness")) {
            document.add(key, defaults.get(key));
        }
        return new GsonBuilder().setPrettyPrinting().create().toJson(document) + "\n";
    }

    private static boolean isNumber(JsonObject document, String key, double expected) {
        return document.get(key) instanceof JsonPrimitive primitive && primitive.isNumber()
                && primitive.getAsDouble() == expected;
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
        return new ArmorLimits(parts(document, "piece_armor", location),
                number(document, "piece_toughness", location),
                parts(document, "part_armor", location),
                number(document, "part_toughness", location),
                number(document, "total_armor", location),
                number(document, "total_toughness", location));
    }

    private static Map<ArmorPart, Double> parts(JsonObject document, String key, String location) {
        if (!(document.get(key) instanceof JsonObject table)) {
            throw new IllegalArgumentException(location + "：" + key + " 必须是对象");
        }
        var values = new EnumMap<ArmorPart, Double>(ArmorPart.class);
        for (ArmorPart part : ArmorPart.values()) {
            values.put(part, number(table, part.name().toLowerCase(Locale.ROOT), location));
        }
        requireKeys(table.keySet(), Set.of("head", "body", "arms", "legs", "feet"), location);
        return values;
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

    private static void requireParts(Map<ArmorPart, Double> values) {
        if (values.size() != ArmorPart.values().length) {
            throw new IllegalArgumentException("按部位的护甲上限必须覆盖五个部位");
        }
        for (double value : values.values()) {
            requireLimit(value);
        }
    }

    private static void requireLimit(double value) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException("护甲上限必须是非负有限数：" + value);
        }
    }
}
