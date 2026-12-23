package dev.kizuna.bs3dgear;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 六套成套护具的预期数值，和 scripts/make_armor_sets.py 分开写，改数值时两边都要过一眼。 */
final class GearSets {
    static final List<Piece> PIECES = List.of(
            new Piece("biao_mao", Suit.ESCORT, 1, 55, 300),
            new Piece("biao_hao_kan", Suit.ESCORT, 3, 80, 900),
            new Piece("biao_hu_wan", Suit.ESCORT, 2, 65, 600),
            new Piece("biao_bang_tui", Suit.ESCORT, 2, 75, 700),
            new Piece("shan_zei_kui", Suit.BANDIT, 1, 55, 600),
            new Piece("shou_pi_pi_jian", Suit.BANDIT, 0.5, 55, 1500),
            new Piece("tie_pian_hu_xin", Suit.BANDIT, 3, 80, 2200),
            new Piece("shan_zei_chan_shou", Suit.BANDIT, 2, 65, 500),
            new Piece("pi_jia_kui", Suit.LEATHER, 1.25, 77, 900),
            new Piece("pi_jia_shen", Suit.LEATHER, 3.5, 112, 3500),
            new Piece("pi_jia_bi", Suit.LEATHER, 2.25, 91, 1200),
            new Piece("pi_jia_tui", Suit.LEATHER, 2.5, 105, 2200),
            new Piece("mian_jia_kui", Suit.BRIGANDINE, 2, 165, 1800),
            new Piece("mian_jia_shen", Suit.BRIGANDINE, 5.25, 240, 6500),
            new Piece("mian_jia_bi", Suit.BRIGANDINE, 3.5, 195, 2400),
            new Piece("mian_jia_tui", Suit.BRIGANDINE, 4.25, 225, 3600),
            new Piece("suo_zi_dou_mou", Suit.MAIL, 2.25, 187, 2000),
            new Piece("suo_zi_shan", Suit.MAIL, 6, 272, 8000),
            new Piece("zha_jia_kui", Suit.LAMELLAR, 2.5, 264, 2600),
            new Piece("zha_jia_shen", Suit.LAMELLAR, 7, 384, 9500),
            new Piece("zha_jia_bi", Suit.LAMELLAR, 4.5, 312, 3800),
            new Piece("zha_jia_qun", Suit.LAMELLAR, 5.5, 360, 6000));
    private static final Map<String, Piece> BY_ID = PIECES.stream()
            .collect(Collectors.toMap(Piece::id, Function.identity()));

    private GearSets() {}

    static boolean contains(String id) {
        return BY_ID.containsKey(id);
    }

    static Piece piece(String id) {
        return BY_ID.get(id);
    }

    /** 按护身本事从弱到强排；镖师号衣是制服，不参加比较。 */
    enum Suit { ESCORT, BANDIT, LEATHER, BRIGANDINE, MAIL, LAMELLAR }

    record Piece(String id, Suit suit, double armor, int durability, long grams) {
        /** 只有札甲带韧性，介于铁（0）和钻石（2）之间。 */
        double toughness() {
            return suit == Suit.LAMELLAR ? 1 : 0;
        }
    }
}
