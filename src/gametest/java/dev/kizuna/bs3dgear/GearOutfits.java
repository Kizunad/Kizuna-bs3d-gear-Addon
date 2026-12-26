package dev.kizuna.bs3dgear;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 江湖行头的预期数值（没护甲的是装饰，不带耐久，记 0），和 model-source/outfits/outfits.json 分开写，改数值时两边都要过一眼。 */
final class GearOutfits {
    static final List<Piece> PIECES = List.of(
            new Piece("dou_li", 1, 55, 500),
            new Piece("wei_mao", 1, 55, 600),
            new Piece("suo_yi", 0, 0, 2200),
            new Piece("cao_xie", 1, 60, 300),
            new Piece("jin_zhuang_shang", 3, 80, 900),
            new Piece("jin_zhuang_ku", 2, 75, 700),
            new Piece("yao_dai", 0, 0, 400),
            new Piece("pi_xue", 1, 91, 1200),
            new Piece("dao_pao", 3, 80, 1300),
            new Piece("dao_guan", 1, 55, 200),
            new Piece("fu_chen", 0, 0, 400),
            new Piece("seng_yi", 3, 80, 1400),
            new Piece("nian_zhu", 0, 0, 300),
            new Piece("seng_xie", 1, 65, 500),
            new Piece("chang_shan", 3, 80, 1100),
            new Piece("fang_jin", 1, 55, 200),
            new Piece("zhe_shan", 0, 0, 200),
            new Piece("pi_feng_xuan", 0, 0, 1500),
            new Piece("pi_feng_zhu", 0, 0, 1700),
            new Piece("pi_feng_cang", 0, 0, 1600),
            new Piece("meng_mian_jin", 0, 0, 100),
            new Piece("mo_e", 0, 0, 100),
            new Piece("hu_e", 1, 77, 400),
            new Piece("ru_qun", 3, 80, 1200),
            new Piece("pi_bo", 0, 0, 100),
            new Piece("xiu_xie", 1, 65, 200),
            new Piece("fa_zan", 0, 0, 100),
            new Piece("po_zhan_mao", 1, 55, 300),
            new Piece("bai_na_yi", 3, 80, 1600),
            new Piece("cao_sheng_dai", 0, 0, 600),
            new Piece("lou_zhi_xie", 1, 60, 300),
            new Piece("lie_hu_mao", 1, 66, 600),
            new Piece("lie_hu_ao", 3, 104, 3200),
            new Piece("lie_hu_jian_xiu", 2, 85, 700),
            new Piece("shou_pi_xue", 1, 85, 1100),
            new Piece("gua_pi_mao", 1, 55, 200),
            new Piece("chou_shan", 3, 80, 1400),
            new Piece("yu_pei", 0, 0, 300),
            new Piece("yun_tou_lv", 1, 65, 500),
            new Piece("xuan_duan_gua", 3, 80, 800),
            new Piece("lian_gong_gua", 3, 80, 800),
            new Piece("shui_nang", 0, 0, 600),
            new Piece("fa_yi", 3, 80, 1600),
            new Piece("hun_yuan_jin", 1, 55, 200),
            new Piece("tao_jian_sui", 0, 0, 300),
            new Piece("yue_bai_qun", 3, 80, 1200),
            new Piece("zhai_xiu_qi_zhuang", 3, 88, 1300),
            new Piece("xiang_nang", 0, 0, 100),
            new Piece("hui_lang_ao", 3, 104, 3600),
            new Piece("hu_xi_pi_ku", 2, 95, 1500),
            new Piece("shou_ya_lian", 0, 0, 200),
            new Piece("hei_qi_dou_li", 1, 66, 800),
            new Piece("you_zhi_pi_feng", 0, 0, 700),
            new Piece("yu_lou", 0, 0, 500),
            new Piece("hui_bu_zhi_duo", 3, 80, 1300),
            new Piece("seng_mao", 1, 55, 200),
            new Piece("bu_da_lian", 0, 0, 400),
            new Piece("qing_jin", 3, 80, 1100),
            new Piece("dong_po_jin", 1, 55, 200),
            new Piece("bi_dai", 0, 0, 300),
            new Piece("bai_hu_pi_feng", 0, 0, 2100),
            new Piece("mu_mian_ju", 0, 0, 300),
            new Piece("lang_tou_kou", 0, 0, 200),
            new Piece("ma_dai_yi", 3, 70, 1000),
            new Piece("po_cao_mao", 1, 45, 200),
            new Piece("da_gou_bang", 0, 0, 1100),
            new Piece("mo_lv_chou_shan", 3, 80, 1500),
            new Piece("yuan_wai_mao", 1, 55, 300),
            new Piece("suan_pan", 0, 0, 500));
    private static final Map<String, Piece> BY_ID = PIECES.stream()
            .collect(Collectors.toMap(Piece::id, Function.identity()));

    private GearOutfits() {}

    static boolean contains(String id) {
        return BY_ID.containsKey(id);
    }

    static Piece piece(String id) {
        return BY_ID.get(id);
    }

    record Piece(String id, double armor, int durability, long grams) {}
}
