package dev.kizuna.bs3dgear.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

final class DressSkinsTest {
    private static final int PALE = 0xfff0c8a0;
    private static final int TANNED = 0xff906040;
    private static final int CLOTH = 0xff304878;
    private static final int HAIR = 0xff201810;
    /** 头左上角、头第二层、身子、手背各取一点。 */
    private static final int HEAD = 10 * DressSkins.SIZE + 10;
    private static final int HAT = 10 * DressSkins.SIZE + 42;
    private static final int BODY = 24 * DressSkins.SIZE + 24;
    private static final int HAND = 30 * DressSkins.SIZE + 46;

    @Test
    void faceIsOwnClothesAreTheDressAndHandsTakeOwnTone() {
        int[] merged = DressSkins.merge(own(), clothes(), false);
        assertEquals(TANNED, merged[HEAD], "脸要用自己的");
        assertEquals(HAIR, merged[HAT], "没戴帽子，头发第二层要留着");
        assertEquals(CLOTH, merged[BODY], "身上要用行头配套的");
        assertEquals(TANNED, merged[HAND], "露出来的手要照自己的肤色");
    }

    @Test
    void hatClearsOnlyTheHairLayer() {
        int[] merged = DressSkins.merge(own(), clothes(), true);
        assertEquals(0, merged[HAT], "戴了帽子，头发第二层要清掉");
        assertEquals(TANNED, merged[HEAD]);
    }

    private static int[] own() {
        int[] skin = filled(TANNED);
        skin[HAT] = HAIR;
        return skin;
    }

    private static int[] clothes() {
        int[] skin = filled(PALE);
        skin[BODY] = CLOTH;
        return skin;
    }

    private static int[] filled(int color) {
        int[] skin = new int[DressSkins.SIZE * DressSkins.SIZE];
        Arrays.fill(skin, color);
        return skin;
    }
}
