package dev.kizuna.bs3dgear;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 行头包的预期数值，从生成的清单逐件读出：件数随各窗口交包变，不另抄一份。 */
final class GearAttire {
    private static final String CATALOG = "/bs3d/gear/attire.txtpb";
    private static final Pattern ID = Pattern.compile("(?m)^ {2}id: \"bs3d_gear:([a-z0-9_]+)\"");
    private static final Pattern ARMOR = Pattern.compile("\"minecraft:armor\",\"amount\":([0-9.]+)");
    private static final Pattern GRAMS = Pattern.compile("\"grams\":([0-9]+)");
    static final List<Piece> PIECES = read();
    private static final Map<String, Piece> BY_ID = PIECES.stream()
            .collect(Collectors.toUnmodifiableMap(Piece::id, Function.identity()));

    private GearAttire() {}

    static boolean contains(String id) {
        return BY_ID.containsKey(id);
    }

    static Piece piece(String id) {
        return BY_ID.get(id);
    }

    private static List<Piece> read() {
        String text;
        try (var input = GearAttire.class.getResourceAsStream(CATALOG)) {
            text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        List<Piece> pieces = new ArrayList<>();
        for (String item : text.split("(?m)^items \\{")) {
            var id = ID.matcher(item);
            var grams = GRAMS.matcher(item);
            if (id.find() && grams.find()) {
                var armor = ARMOR.matcher(item);
                pieces.add(new Piece(id.group(1), armor.find() ? Double.parseDouble(armor.group(1)) : 0,
                        Long.parseLong(grams.group(1)), item.contains("creative_tab")));
            }
        }
        return List.copyOf(pieces);
    }

    /** inTab：有图标、进创造标签页的正式件。 */
    record Piece(String id, double armor, long grams, boolean inTab) {}
}
