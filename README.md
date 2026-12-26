# Kizuna BS3D Gear Addon

Minecraft 26.2 / Fabric / Java 25 的穿搭附属。物品、穿脱、层冲突、保存和公开外观同步复用 Backpack and Storage 3D；本仓负责 Bong 穿搭资产、物品模型、PA 刚性绑定和原版模型回退。

当前包含 G2 服务端接线：穿戴物的护甲、韧性、击退抗性、耐久、修补、附魔用原版物品组件登记（见下文「护甲数据」），战装四件按铁甲给值，与原版同区装备双向互斥；Weights 统计每个实际穿搭栈一次并提供有效负重。披风、头巾尾、项链和腰带挂件均保持静态。

## 安装与物品

- 客户端与服务端安装同版 `kizuna-bs3d-gear-addon-0.1.0-SNAPSHOT.jar`，并同步安装含 G2 互斥与装备通知的 BS3D（业务协议 v8 / 玩家保存格式 4）。
- 客户端还需 BS3D client、Inventory UI client/server、owo 及各自依赖；专用服务端需 BS3D server 和 Inventory UI server。Fabric API 两端必需。
- Players Animation 必装（`fabric.mod.json` 的 `depends`）。穿搭按当前实体的 `EntityFrame` 跟随骨骼；该实体这一帧没有 PA 帧时使用原版 `ModelPart`。生产 JAR 不内嵌 PA。
- 不与旧 `kpa_bs3d_swing` 同装，清单明确拒绝重复挂接。合并边界见 [迁移说明](docs/migration.md)。
- 生存里在工作台用原版材料合成 16 件正式装备（成套护具不在这里合成：缝法和定打由 Kizuna Meridian Forge 提供，山贼拼凑甲两处都没有，只在创造栏和 `/give` 里有），背包里第一次进了主材料时配方书解锁，见下文「合成配方」；也可在独立的 **Gear 装备** 创造栏取得。将手中或容器内装备拖到 BS3D 人物模型即可穿戴；右键模型打开“脱掉 XXX”列表，选择后取回合法原版主背包槽位。独立背包页、工作台和安装新版 Vanilla Addon 后的原版菜单共用交互，满背包等拒绝保留原物品。

| 物品 ID（`bs3d_gear:`） | 外观 / 层 |
|---|---|
| `can_bu_tou_jin` | 残布头巾 / head |
| `xiu_pian_hu_mu` | 锈片护目 / eyes |
| `cu_bu_mian_jin` | 粗布面巾 / face，头部和胸部拆段 |
| `shou_ya_xiang_lian` | 兽牙项链 / neck |
| `gu_pian_jian_jia` | 骨片肩甲 / left_shoulder，绑带跟胸、甲片跟左上臂 |
| `pi_sheng_hu_wan` | 皮绳护腕 / 左右腕，跟左右前臂 |
| `cu_bu_bang_tui` | 粗布绑腿 / 左右腿，跟左右小腿 |
| `ku_cao_guo_jiao` | 枯草裹脚 / 左右脚 |
| `cu_ma_dou_peng` | 粗麻斗篷 / cape，头罩、左右肩、胸背拆段 |
| `war_helm` | 战盔 / armor_head |
| `war_chest` | 战甲 / armor_body，胸与双上臂拆段 |
| `war_legs` | 战裙与战靴 / armor_legs + armor_feet |
| `war_cloak` | 战披风 / cape |
| `war_suit` | 战装组合模型 / 四个甲层 + cape，原子占用 |
| `feng_tie_ma_bu_chen` | 缝铁麻布衬 / armor_body，胸与双上臂拆段；护甲数据样品，模型由 `scripts/make_armor_models.py` 生成 |
| `tie_bi_jia` | 铁臂甲 / armor_arms，左右上臂、左右前臂四段（前臂段带手背护板）；模型由 `scripts/make_armor_models.py` 生成 |

八套成套护具共 30 件，盔、身、臂、腿各占一层，可以混搭，都不占脚位：

| 套 | 物品 ID（`bs3d_gear:`） |
|---|---|
| 镖师号衣 | `biao_mao` 毡帽、`biao_hao_kan` 号坎、`biao_hu_wan` 护腕、`biao_bang_tui` 绑腿 |
| 山贼拼凑甲 | `shan_zei_kui` 破皮盔、`tie_pian_hu_xin` 铁片护心、`shan_zei_chan_shou` 缠手、`shou_pi_pi_jian` 兽皮披肩（cape 层，和斗篷、披风互斥，可以和身甲同穿） |
| 皮甲 | `pi_jia_kui`、`pi_jia_shen`、`pi_jia_bi`、`pi_jia_tui` |
| 棉甲 | `mian_jia_kui`、`mian_jia_shen`、`mian_jia_bi`、`mian_jia_tui` |
| 锁子甲 | `suo_zi_dou_mou` 兜鍪、`suo_zi_shan` 甲衫 |
| 官兵札甲 | `zha_jia_kui`、`zha_jia_shen`、`zha_jia_bi`、`zha_jia_qun` |
| 山文甲 | `shan_wen_kui`、`shan_wen_shen`、`shan_wen_bi`、`shan_wen_qun` |
| 藤甲 | `teng_kui`、`teng_shen`、`teng_bi`、`teng_tui` |

同部位的护甲和耐久按料分档：山贼拼凑 < 皮 < 棉甲 < 锁子甲 < 札甲 < 山文甲，藤甲和皮甲同档、更轻。每件都不低于同部位的原版皮甲、不高于下界合金（原版没有臂甲，臂按胸甲的三分之二折）；札甲在铁和钻石之间，带 1 点韧性，山文甲带 2 点。长处是护得全：臂甲护上臂、前臂和手，原版四件护不到前臂和手。越护身越沉，山贼的比皮甲轻。数值、重量、修补材料都在 `scripts/make_armor_sets.py` 的 `ITEMS`、`MATERIALS` 里。

普通外观实际为 9 件。原挑选文档的“gear 11 件”包含已移交 BS3D 的枯藤腰带和未选骨灯挂杆；加 War 五个选定源模型后为 14 件；再加自制的缝铁麻布衬、铁臂甲，本仓共 16 件。WarChest 属于 War 套；WarSuit 保留所选组合模型，与其单件因相同占层互斥。

## 护甲数据

穿戴物在 BS3D 物品清单里加一条 `optional_fields { id: "bs3d_gear:components" json: '…' }`，JSON 就是原版物品组件的写法，只收四种：

- `minecraft:attribute_modifiers`：槽组写 `armor`，属性只能是 `minecraft:armor`、`minecraft:armor_toughness`、`minecraft:knockback_resistance`，运算只能是 `add_value`；
- `minecraft:max_damage`：耐久；
- `minecraft:repairable`：铁砧修补材料；
- `minecraft:enchantable`：附魔能力。能上哪些附魔照原版看物品标签，物品要进 `data/minecraft/tags/item/enchantable/` 下对应部位的 `head_armor`、`chest_armor`、`leg_armor`、`foot_armor`（这四个合起来就是 `armor`），有耐久的再进 `durability`。

写法不对或用了别的组件，启动时整份拒绝。重量照 Weights 另加 `optional_fields { id: "bs3d_weights:weight" json: '{"grams":4000}' }`。别的附属（鬼市、城镇商人）在自己的清单里这样登记即可，不改 Gear 代码。

部位不用另写，从物品声明的层推：占了任一甲层（`armor_head`、`armor_body`、`armor_arms`、`armor_legs`、`armor_feet`）的是「甲」，只占外观层的是「零件」。零件归部位：头（head、eyes、face）、身（neck、cape）、臂（左右肩、左右腕）、腿（左右腿）、脚（左右脚）。带护甲的零件，外观层必须同属一个部位，且不能给击退抗性。臂甲没有原版槽，附魔按胸甲算（进 `chest_armor` 标签）。

装了 Damage（硬依赖）时，挨打按命中部位读 `GearArmor.parts` 和 `GearArmor.span`，经 `GearDamageArmor` 交给 Damage 结算：

- 头、身、腿、脚：该部位的读数；Gear 在这部位只有零件时，原版槽里那件照样算进去。
- 颈：Damage 把颈归头槽。颈零件（护颈、挂在颈上的护心镜）归身组、按身的上限封顶，颈挨打时再加在头的读数上；头挨打不算颈零件。
- 上臂：臂甲加肩零件。没有臂甲时由身甲加肩零件保护；有臂甲时取臂甲和身甲两边较强的一边，戴臂甲不会让上臂变弱。
- 前臂和手：臂甲加腕零件；都没有时不受保护（身甲不护前臂和手）。
- 臂的零件上限按段各自套：上臂的肩零件、前臂的腕零件各自不过 `piece_armor.arms`。界面读的整条臂 `parts().get(ARMS)` 是肩、腕零件合起来封顶，所以单段读数不会超过整条臂。

相加：甲全额计入；零件按部位合计后封顶，零件韧性全身合计封顶；甲加零件再按部位封一道（默认是下界合金同部位的护甲、钻石的韧性），原版甲和零件叠穿也算在内；全身护甲、韧性最后再封顶。衣裳（`cloth_body`、`cloth_legs` 层）是零件，能穿在甲里面。上限在服务端 `config/bs3d_gear/armor.json`，不存在时按默认值写出，改后重启生效：

| 键 | 默认 | 含义 |
|---|---|---|
| `piece_armor.head` / `body` / `arms` / `legs` / `feet` | 1 / 3 / 2 / 2 / 1 | 该部位零件护甲合计上限 |
| `part_armor.head` / `body` / `arms` / `legs` / `feet` | 3 / 8 / 5.33 / 6 / 3 | 该部位甲加零件的总上限 |
| `part_toughness` | 2 | 每个部位的韧性上限 |
| `piece_toughness` | 1 | 零件韧性全身合计上限 |
| `total_armor` | 24 | 全身护甲上限 |
| `total_toughness` | 8 | 全身韧性上限 |

行头一把尺：衣袍 3、裤 2、鞋 1、帽巾 1，护腕箭袖 2；数值写在 `model-source/outfits/outfits.json` 和 `model-source/attire/<组>/outfits.json`，没有护甲就不写耐久和修补，写了生成脚本会报错。

带护甲的零件，物品提示里统一加一句「同部位叠多了白穿」的提醒（`tooltip.bs3d_gear.piece_cap`）。

挨打时，身上有耐久的穿戴物照原版护甲的算法掉耐久（每 4 点伤害 1 点，至少 1 点，耐久附魔照算），碎了从层上卸下销毁，播碎裂声和碎屑。没有护甲的行头（玉佩、念珠、胡须、挂件、手持物、披风）是装饰，不带耐久，打不碎。保护、火焰保护、爆炸保护、弹射物保护、摔落保护和荆棘把身上穿戴物也算进去；一件穿戴物覆盖几个部位也只算一次，附魔看它覆盖的部位里有没有对得上的槽（摔落保护只认脚）。经验修补只修原版装备槽里的东西，身上穿戴物要脱下来拿在手里才修得到。

战装四件的组件由 `scripts/import_bong_wear.py` 生成进 `items.txtpb`，护甲值与原来按铁甲算的一样（战盔 2、战甲 6、战裙与战靴 7、战装套装 15），耐久单件照同部位铁甲、跨几个甲层的照铁胸甲一倍半，铁锭修补。鬼市三件铁货护甲相同，是带血旧货，耐久约七成（115、170、250）。物品默认组件在启动时生成，旧存档里的战装没有存这几项，读出来就是新的默认值。

## 合成配方

配方在 `src/main/resources/data/bs3d_gear/recipe/`，解锁照原版 `recipes/` 进度，在 `advancement/recipes/combat/`：背包里进了解锁材料，或已经有这份配方，就发进配方书。布料件用羊毛和线，骨件用骨头；有铁甲防御的三件比同部位的原版铁甲多一块皮革内衬，战裙与战靴同时给护腿和靴子的防御，用 13 铁（四块铁锭加一块铁块）；战装套装由四件无序合成。配方与材料是占位，可直接改 JSON。

| 名称 | 物品 ID | 配方（每行一排，`·` 为空格） | 解锁材料 |
|---|---|---|---|
| 残布头巾 | `bs3d_gear:can_bu_tou_jin` | `WWW` / `W·W`；W 任意羊毛 | 任意羊毛 |
| 粗布绑腿 | `bs3d_gear:cu_bu_bang_tui` | `WSW` / `W·W` / `W·W`；W 任意羊毛，S 线 | 任意羊毛 |
| 粗布面巾 | `bs3d_gear:cu_bu_mian_jin` | `SWS` / `WWW`；S 线，W 任意羊毛 | 任意羊毛 |
| 粗麻斗篷 | `bs3d_gear:cu_ma_dou_peng` | `S·S` / `WWW` / `WWW`；S 线，W 任意羊毛 | 任意羊毛 |
| 骨片肩甲 | `bs3d_gear:gu_pian_jian_jia` | `BBB` / `SLS`；B 骨头，S 线，L 皮革 | 骨头 |
| 枯草裹脚 | `bs3d_gear:ku_cao_guo_jiao` | `S·S` / `W·W` / `W·W`；S 线，W 小麦 | 小麦 |
| 皮绳护腕 | `bs3d_gear:pi_sheng_hu_wan` | `L·L` / `S·S`；L 皮革，S 线 | 皮革 |
| 兽牙项链 | `bs3d_gear:shou_ya_xiang_lian` | `SSS` / `B·B` / `·B·`；S 线，B 骨头 | 骨头 |
| 锈片护目 | `bs3d_gear:xiu_pian_hu_mu` | `SSS` / `N·N`；S 线，N 铁粒 | 铁粒 |
| 战盔 | `bs3d_gear:war_helm` | `III` / `ILI`；I 铁锭，L 皮革 | 铁锭 |
| 战甲 | `bs3d_gear:war_chest` | `ILI` / `III` / `III`；I 铁锭，L 皮革 | 铁锭 |
| 战裙与战靴 | `bs3d_gear:war_legs` | `IBI` / `I·I` / `L·L`；I 铁锭，B 铁块，L 皮革 | 铁锭 |
| 战披风 | `bs3d_gear:war_cloak` | `N·N` / `WWW` / `WWW`；N 铁粒，W 任意羊毛 | 任意羊毛 |
| 缝铁麻布衬 | `bs3d_gear:feng_tie_ma_bu_chen` | `W·W` / `IWI` / `WSW`；W 任意羊毛，I 铁锭，S 线 | 铁锭 |
| 铁臂甲 | `bs3d_gear:tie_bi_jia` | `I·I` / `L·L` / `I·I`；I 铁锭，L 皮革 | 铁锭 |
| 战装套装 | `bs3d_gear:war_suit` | 无序：战盔 + 战甲 + 战裙与战靴 + 战披风 | 战甲 |

`GearRecipeGameTest` 在真服务器加载数据包后逐件检查：同名配方存在；用配方每格的第一种材料摆满工作台，原版选中的就是这份配方并产出本物品；解锁进度存在、发这份配方；新玩家背包里进了进度写的主材料后配方书里出现它。随本仓 `runGametest` 一起跑。

## 资产和坐标

唯一导入入口为 `scripts/import_bong_wear.py`。源模型随仓放在 `bong-source/`，取自固定 Bong 提交、路径照原仓，导入时逐文件核对 Git blob，不需要 Bong 仓。来源、清理和署名见 [资产说明](docs/assets.md)。

```bash
python3 "scripts/import_bong_wear.py"
python3 "scripts/import_bong_wear.py" --check
python3 -m unittest discover -s "scripts/tests"
```

脚本生成 14 个 `.bbmodel`、穿戴清单、物品入口/展示模型、中英翻译、来源记录及 [骨枢轴叠加三视图](docs/generated/rig-overlays.svg)。不随 Bong 导入的文字（自制护甲的名字、说明、零件提示）写在 `scripts/armor_lang.json`，由导入脚本并进语言文件。不要手改生成文件。

自制护甲（缝铁麻布衬、铁臂甲）不走 Bong 导入：`scripts/make_armor_models.py` 按脚本里写的方块和配色生成 `.bbmodel`（贴图内嵌）和物品模型 JSON，`--check` 核对是否漂移；物品登记在手写的 `bs3d/gear/armor.txtpb`。

成套护具由 `scripts/make_armor_sets.py` 生成：源文件在 `model-source/sets/<id>/`（`design.json` 写模型空间绝对像素和每面贴图矩形，`texture.png` 一格对一像素），输出 `.bbmodel`、`bs3d/gear/sets.txtpb`、物品模型 JSON，并把条目补进附魔标签；名字和说明写在 `scripts/armor_lang.json`。`--check` 随 `check` 一起跑。

别的附属在 BS3D 清单里登记的穿戴物（比如医疗附属的夹板、绷带）也由本仓的刚性绑定画，资产照同样的原坐标分段约定、随那个附属的 JAR 分发；没有护甲组件的不算甲也不算零件读数。可绑的骨见 `rig.json`，手掌、拇指、两组手指和脚趾都有，手套、指套能跟着手指屈伸。要按使用磨耐久（比如出招磨拳套），服务端调 `GearCombat.wearDown(player, id, amount)`，`id` 从 `WornGear.read` 取。

gear 沿 X 镜像，包含旋转和逐面 UV；War 不镜像。每个顶层段减去 `rig.json` 中的骨枢轴。渲染使用 PA 全局姿态增量 × 骨枢轴 × 像素转换；PA 帧已含原版姿态，不再重复乘原版部件。回退只用对应部件矩阵加枢轴差值。世界渲染和物品预览共用分段校验；错误覆盖只停用该件，重载后按新资源实例恢复。

## 构建与验证

不需要维护者用的 kz 脚本。装好 JDK 25，把 [Kizuna-Meridian-Mod-Framework](https://github.com/Kizunad/Kizuna-Meridian-Mod-Framework) 和本仓克隆到同一个目录，在本仓目录运行：

```sh
python3 ../Kizuna-Meridian-Mod-Framework/scripts/siblings.py
./gradlew test build
```

`siblings.py` 克隆缺的兄弟仓，并编好编译时要读的别的仓 JAR；提 PR 的约定见[参与开发](https://github.com/Kizunad/Kizuna-Meridian-Mod-Framework/blob/main/CONTRIBUTING.md)。`check` 会核对生成资源和仓内 `bong-source/` 的固定版本 Bong 源模型是否一致，不需要 Bong 仓。

真实客户端测试（`runClientTest`）先串行运行本仓 GameTest 生成隔离世界，复制世界后进入客户端。`-PgearTestEula` 指向本机已有的、已接受的 EULA 文件，测试不会替你接受协议；`-PgearTestRun=<名字>` 每次换一个新名字，保留历史日志和世界。没有显示器时可以套 `xvfb-run -a -s "-screen 0 1280x960x24"`。

```sh
./gradlew --no-daemon --console=plain \
  -PgearTestEula=/path/to/eula.txt \
  -PgearTestRun=pa-review runClientTest
```

报告位于 `build/clienttest/<run>/junit.txt`、`result.txt`，截图为每件 REST/BENT × 正/侧/背三视角，共 28 张、84 视图。必须同时满足 Gradle 退出 0、JUnit 全过、成功标记及截图检查；单独有截图或标记不算通过。

G3 的披风链重建与物理、G4 的跨关节蒙皮/细臂精调/游泳鞘翅/完整第一人称及联网实机验收尚未交付。


## 防御与负重

WarHelm 为铁头盔 2 点、WarChest 为铁胸甲 6 点、WarLegs（含靴）为腿脚 7 点、
WarSuit 四区共 15 点，韧性随原版铁材质为 0；WarCloak 和其余外观件防御为 0。
属性由服务端真实穿戴栈推导，同一区多个模型段不重复叠加；穿脱、重连和死亡复活重算。
WarChest 保留既有 War 套资源，本轮未新增单件类型，也未新增耐久、附魔或套装效果。

负重需安装对应版本 Weights；Human 运动负荷由 Meridian Burden 消费 Weights 的公开读数。
Gear 生产包不硬依赖这两个附属。现有系数不变。五件 Bong 容器采用原定义克数，
Gear 穿搭、其余容器／腰带和原版盔甲缺少认可自重，暂沿用既有数据包或默认 100 g 回退；
这不是最终平衡值，完整缺项见 Weights Wiki 的「穿搭与容器重量来源」。

## 模型穿脱交互验证

`runClientTest` 增加 `-PgearModelEquipmentTest` 后验证独立创造栏、全部 Gear 与 BS3D 装备的模型拖入、右键卸装、重复点击、完整列表滚动、满背包拒绝、工作台嵌入输入，以及 Vanilla Addon 的 E 页、箱子页与创造库存页。Vanilla 仅作为客户端测试依赖，不进入 Gear 生产依赖。使用新的 `gearTestRun`，截图、`equipment-checks.txt` 和 `result.txt` 保存在同目录；原有骨骼渲染测试入口不变。所有 Gradle 调用外层须持有 `/tmp/kizuna-gradle.lock` 的阻塞 `flock`，拿锁后检查全机 wrapper 进程，调用使用 `--no-daemon`。

## 图鉴

暂停菜单里有三页：「护具图鉴」（`data/bs3d_gear/dialog/armor_guide.json`，手写，加新护具时在 `body` 里添一条）、「江湖行头图鉴」和「人物行头图鉴」（由 `scripts/make_guides.py` 按套生成）。图标、名字和说明直接用物品自己的；没有图标的件不列。套名写在 `scripts/guide_lang.json` 和 `scripts/armor_lang.json`。

图鉴页是原版对话框。客户端把所有对话框正文按中文规矩折行（`DialogText`：标点不落行首，末行不少于三个字），正文后面垫原版选项列表的暗底；装了本附属，别的附属的图鉴页也一起生效。说明里「占某某位」的叫法照 BS3D 的穿戴层名（`WearableLayers.label`）。标题旁的黄色三角是原版自带的「这是自定义界面」提示。

## 整身行头

`GearDress.get(人物 ID).wear(生物)` 在服务端给用玩家身体模型的生物一次穿齐，有一件穿不上就恢复原样并抛异常。客户端自动把它自己的脸和这一身配套的皮肤合成一张。管理员指令：`/bs3d_gear dress spawn <人>` 放一个穿好的假人，`wear <生物> <人>` 给生物穿，`give <玩家> <人>` 把一身放进背包。

游戏内实拍：客户端验收加 `-PgearAttireFilm`，帧写到运行目录的 `attire/`。
