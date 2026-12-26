package dev.kizuna.bs3dgear.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

final class DialogTextTest {
    /** 默认对话框正文 200 像素，两边各留 4。 */
    private static final int WIDTH = 192;
    /** 汉字和全角标点 9 像素，其余按 6 像素算。 */
    private static final ToIntFunction<String> MEASURE = text -> text.codePoints().map(code -> code > 0x2000 ? 9 : 6).sum();
    private static final String NO_START = "，。；：、！？）」』”’";

    @Test
    void punctuationMovesDownWithTheWordBeforeIt() {
        assertEquals(List.of("一二三四", "五，六七"), DialogText.lines("一二三四五，六七", 45, MEASURE));
    }

    @Test
    void lastLineKeepsThreeCharacters() {
        assertEquals(List.of("一二三四", "五六七"), DialogText.lines("一二三四五六七", 54, MEASURE));
    }

    @Test
    void blankLinesSurvive() {
        assertEquals(List.of(""), DialogText.lines("", WIDTH, MEASURE));
    }

    /** 本仓每一条说明都按图鉴的宽度折一遍，断在哪里都守规矩，字一个不少。 */
    @Test
    void everyDescriptionBreaksCleanly() {
        var words = JsonParser.parseReader(new InputStreamReader(DialogTextTest.class.getResourceAsStream(
                "/assets/bs3d_gear/lang/zh_cn.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        int checked = 0;
        for (var entry : words.entrySet()) {
            if (!entry.getKey().endsWith(".description")) {
                continue;
            }
            String text = entry.getValue().getAsString();
            var lines = DialogText.lines(text, WIDTH, MEASURE);
            assertEquals(text, String.join("", lines), entry.getKey());
            for (String line : lines) {
                assertTrue(MEASURE.applyAsInt(line) <= WIDTH, line);
                assertTrue(NO_START.indexOf(line.charAt(0)) < 0, line);
            }
            assertTrue(lines.size() == 1
                    || lines.getLast().codePoints().filter(Character::isLetterOrDigit).count() >= 3, lines.toString());
            checked++;
        }
        assertTrue(checked > 300, "只查到 " + checked + " 条说明");
    }
}
