package dev.kizuna.bs3dgear.client;

import dev.kizuna.inventoryui.scene.SceneText;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * 原版对话框（暂停菜单里的各页图鉴都是它）正文的折行：标点不落在行首，末行不孤零零剩一两个字。
 * 原版只认空格，中文折到哪个字算哪个字。
 */
public final class DialogText {
    /** 一段折成几行时，末行至少留这么多字，标点不算。 */
    private static final int MIN_LAST_LINE = 3;

    private DialogText() {}

    /** 按对话框正文的宽度先折好；带样式或能点的字原样返回，免得丢了颜色和点击。 */
    public static Component wrap(Component text, int width, Font font) {
        boolean styled = text.visit((style, part) -> style.isEmpty() ? Optional.empty() : Optional.of(true), Style.EMPTY)
                .isPresent();
        if (styled) {
            return text;
        }
        int inner = width - FocusableTextWidget.DEFAULT_PADDING * 2;
        return Component.literal(String.join("\n", text.getString().lines()
                .flatMap(paragraph -> lines(paragraph, inner, font::width).stream()).toList()));
    }

    /** 折一段。末行太短就把整段收窄一点重折，让上一行带几个字下来；收到一半还不行就照原样。 */
    static List<String> lines(String paragraph, int width, ToIntFunction<String> measure) {
        if (paragraph.isBlank()) {
            // 空行是作者留的段距，不能折没了。
            return List.of("");
        }
        List<String> widest = SceneText.wrap(paragraph, width, measure);
        List<String> lines = widest;
        for (int narrower = width - 1; shortEnd(lines) && narrower > width / 2; narrower--) {
            lines = SceneText.wrap(paragraph, narrower, measure);
        }
        return shortEnd(lines) ? widest : lines;
    }

    private static boolean shortEnd(List<String> lines) {
        return lines.size() > 1
                && lines.getLast().codePoints().filter(Character::isLetterOrDigit).count() < MIN_LAST_LINE;
    }
}
