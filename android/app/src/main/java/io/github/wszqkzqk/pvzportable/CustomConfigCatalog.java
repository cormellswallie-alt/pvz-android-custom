/*
 * Plant / Zombie catalog with vanilla reference values & rich gameplay presets.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import org.json.JSONException;
import org.json.JSONObject;

public final class CustomConfigCatalog {
    private CustomConfigCatalog() {}

    public static final String[] DISPLAY_SCALE_MODE_NAMES = {
        "智能宽屏 16:10（推荐 · 防过度拉伸）",
        "舒适宽屏 16:9（窄黑边 · 轻度宽屏）",
        "原版比例 4:3（零拉伸 · 像素原比例）",
        "强力全屏铺满（拉伸占满全屏含挖孔区）"
    };

    public static final String[] DISPLAY_SCALE_MODE_DESCS = {
        "将画面比例限幅在 16:10（相比 20:9 全屏拉伸将水平畸变从 +67% 降至仅 +20%），植物僵尸比例自然且大幅减少横向模糊。",
        "将画面比例限幅在 16:9，在全面屏手机上仅留极窄黑边且画面不会严重压扁，兼顾大屏沉浸与清晰度。",
        "严格保持 4:3 原版画面比例（0% 拉伸变形），清晰度最高，适合追求原汁原味比例的玩家。",
        "强制拉伸铺满整个手机屏幕（含挖孔区），无任何黑边，但在 20:9/21:9 超宽屏上会出现明显横向拉伸。"
    };

    public static final String[] RENDER_SHARPNESS_NAMES = {
        "关闭（原版柔化 · 启用高精度 UV + 32 位真彩）",
        "标准高清锐化（推荐 · Sharp-Bilinear 无拖影）",
        "超清强锐化（CAS 对比度自适应锐化 · 边缘更锐利）",
        "极致像素锐利（近邻采样 · 零模糊像素风）"
    };

    public static final String[] RENDER_SHARPNESS_DESCS = {
        "采用原版双线性采样，但仍全局启用 highp 高精度纹理坐标与 32 位 RGBA8888 贴图消除低精度发糊。",
        "实时 GPU Sharp-Bilinear 清晰放大，将 800×600 素材在 1080p/2K 屏上的模糊过渡压缩至约 1 物理像素，几乎零性能开销！",
        "在 Sharp-Bilinear 基础上叠加 5 点 CAS 局部对比度锐化（严格限域不串色），让草坪、字体与植物线条呈现高清重制观感。",
        "使用硬件近邻采样（GL_NEAREST），彻底去除一切插值柔和感，线条锐利极致。"
    };

    public static final int[] TARGET_FPS_VALUES = { 60, 90, 120, 144, 165, 240, 0 };

    public static final String[] TARGET_FPS_NAMES = {
        "60 FPS（标准省电）",
        "90 FPS（流畅高刷）",
        "120 FPS（高刷推荐）",
        "144 FPS（电竞高刷）",
        "165 FPS（极速高刷）",
        "240 FPS（超高帧率）",
        "无上限（解锁极限帧率）"
    };

    public static final String[] VSYNC_MODE_NAMES = {
        "低延迟高精度限帧（推荐 · 防止垂直同步掉半帧）",
        "自适应垂直同步（Adaptive VSync）",
        "强制垂直同步（VSync · 严格对齐屏幕刷新）"
    };

    public static final String[] GAMEPLAY_MODE_NAMES = {
        "原版玩法 + 自定义数值",
        "随机盲盒植物模式",
        "狂暴极速模式 (高节奏+快攻速)",
        "极限尸潮模式 (高压多波次)",
        "爽玩沙盒模式 (高阳光+无CD+10槽)"
    };

    public static final String[] GAMEPLAY_MODE_DESCS = {
        "保留原版全部机制，仅应用你自定义的关卡、植物与僵尸数值。",
        "种下任意常规植物都会随机变身为合法植物之一（自动保留睡莲/花盆/南瓜/墓碑吞噬者等地形卡防卡死）。",
        "自动叠加至少 1.5x 游戏倍速、1.5x 阳光收益、更快天降阳光、0.65x 冷却、1.25x 射速与 1.25x 刷怪密度。",
        "僵尸生命额外 +25%、移速 +15%、刷怪点数 1.5x、总波数至少 1.25x，适合高难度策略挑战。",
        "开局至少 2000 阳光、默认开启无冷却、自动收集阳光与 10 卡槽，适合测试高阶自定义数值与爽玩。"
    };

    public static final String[] MAP_BACKGROUND_NAMES = {
        "跟随原版关卡地图",
        "☀️ 白天草坪（5 路）",
        "🌙 黑夜草坪（5 路）",
        "🌊 白天泳池（6 路）",
        "🌫️ 迷雾泳池（6 路）",
        "🏠 白天屋顶（5 路）",
        "🌩️ 黑夜屋顶 / 僵王（5 路）"
    };

    public static final String[] DISPATCH_ROW_NAMES = {
        "🎲 随机启用路",
        "第 1 路（最上行）",
        "第 2 路",
        "第 3 路",
        "第 4 路",
        "第 5 路",
        "第 6 路（泳池最下行）"
    };

    public static final String[] SLOT2_UNIT_STATE_NAMES = {
        "继承全局叠加配置 2 开关",
        "关闭本植物的配置 2",
        "✅ 独立开启本植物的配置 2（与配置 1 同时生效）"
    };

    public static final String[] ZOMBIE_POOL_NAMES = {
        "原版关卡出怪池",
        "全图鉴大乱斗（自动按地形适配）",
        "纯基础尸潮（割草爽刷）",
        "高甲精英团（铁桶/橄榄/舞王/冰车/巨人）",
        "巨人狂潮（巨人/红眼巨人/小鬼/投篮车）",
        "🎯 自定义勾选出怪种类（自由多选）"
    };

    public static final String[] ZOMBIE_POOL_DESCS = {
        "遵循当前关卡原本允许出现的僵尸种类与出场波次。",
        "从第 1 波起即混合刷出当前地形支持的全部僵尸（含巨人/气球/矿工/橄榄球等），保存后立即生效！",
        "仅刷出普通、路障、撑杆、铁桶、读报僵尸，适合搭配高密度与连发穿透弹幕割草。",
        "从第 1 波起即由重甲与精英僵尸压阵（铁桶/铁门/橄榄球/舞王/冰车/扶梯/投篮车/巨人）。",
        "极限火力试炼场：第 1 波起即高频刷出巨人、红眼巨人、小鬼、投篮车与橄榄球僵尸。",
        "在下方自由勾选想刷出的僵尸种类，本关剩余波次将严格只刷你勾选的僵尸（自动跳过当前地形禁行怪）。"
    };

    // All 28 directly spawnable combat ZombieType IDs for custom pool multi-select
    public static final int[] SPAWNABLE_ZOMBIE_IDS = {
        0, 2, 3, 4, 5, 6, 7, 8, 11, 12, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 32,
        26, 27, 28, 29, 30, 31
    };

    public static final String[] BONUS_EFFECT_NAMES = {
        "无附加特效（原版）",
        "❄️ 寒冰减速",
        "🧈 黄油定身",
        "🔥 烈焰火球（豌豆升级火球溅射）",
        "💨 距离衰减击退（越近越强，越远递减）",
        "💜 概率魅惑（25% 令僵尸反水）"
    };

    public static final String[] BONUS_EFFECT_UNIT_NAMES = {
        "继承全局设置",
        "无附加特效（原版）",
        "❄️ 寒冰减速",
        "🧈 黄油定身",
        "🔥 烈焰火球（豌豆升级火球溅射）",
        "💨 距离衰减击退（越近越强，越远递减）",
        "💜 概率魅惑（25% 令僵尸反水）"
    };

    public static final String[] GROWTH_TRIGGER_NAMES = {
        "💀 击杀僵尸叠层（本株击杀）",
        "🎯 命中僵尸叠层（本株每次命中）",
        "☠️ 全场击杀叠层（全队同步）",
        "🔥 按攻击轮次叠层（每次开火）"
    };

    public static final String[] GROWTH_TRIGGER_UNIT_NAMES = {
        "继承全局触发方式",
        "💀 击杀僵尸叠层（本株击杀）",
        "🎯 命中僵尸叠层（本株每次命中）",
        "☠️ 全场击杀叠层（全队同步）",
        "🔥 按攻击轮次叠层（每次开火）"
    };

    public static final String[] GROWTH_FORMULA_NAMES = {
        "📈 当前值复利乘倍（经典：当前值×倍率 + 固定加值）",
        "📊 原基础值比例递增（线性：每层 +原基础值×N%）",
        "🎯 指定参考值比例递增（自定义：每层 +参考值×N%）"
    };

    public static final String[] GROWTH_FORMULA_UNIT_NAMES = {
        "继承全局叠层算法",
        "📈 当前值复利乘倍（经典）",
        "📊 原基础值比例递增（+原基础值×N%）",
        "🎯 指定参考值比例递增（+参考值×N%）"
    };

    public static final class PlantInfo {
        public final int id;
        public final String name;
        public final int baseCost;
        public final float baseCooldownSec;
        public final int baseHp;

        public PlantInfo(int id, String name, int baseCost, float baseCooldownSec, int baseHp) {
            this.id = id;
            this.name = name;
            this.baseCost = baseCost;
            this.baseCooldownSec = baseCooldownSec;
            this.baseHp = baseHp;
        }
    }

    public static final class ZombieInfo {
        public final int id;
        public final String name;
        public final int baseBodyHp;
        public final String armorNote;

        public ZombieInfo(int id, String name, int baseBodyHp, String armorNote) {
            this.id = id;
            this.name = name;
            this.baseBodyHp = baseBodyHp;
            this.armorNote = armorNote;
        }
    }

    public static final class PresetInfo {
        public final int id;
        public final String title;
        public final String tag;
        public final String desc;
        public final int accentColor;

        public PresetInfo(int id, String title, String tag, String desc, int accentColor) {
            this.id = id;
            this.title = title;
            this.tag = tag;
            this.desc = desc;
            this.accentColor = accentColor;
        }
    }

    public static final PresetInfo[] PRESETS = {
        new PresetInfo(0, "🌿 原版纯净默认", "原版", "关闭全部数值覆写，恢复原版数值（保留全屏铺满去黑边）。", 0xFF66BB6A),
        new PresetInfo(1, "🔥 越杀越快·叠层加特林", "推荐", "每击杀 1 只僵尸攻速 ×1.2（最高 100x）、伤害 +0.25x，双连发 + 自动收阳光。", 0xFFFF7043),
        new PresetInfo(2, "⚡ 烈焰穿透·三连弹幕", "爽玩", "基础 5x 攻速 + 3连发 + 无限穿透 + 烈焰火球 + 60px 溅射 + 无CD。", 0xFFFFCA28),
        new PresetInfo(3, "💥 击杀叠伤·黄油核爆", "高伤", "每击杀 1 只僵尸伤害 ×1.5（最高 500x）+ 50% 暴击 4倍伤害 + 黄油定身。", 0xFFAB47BC),
        new PresetInfo(4, "🛡️ 自由地形·不死堡垒", "沙盒", "无视地形自由种植 + 无限阳光 + 无限小推车 + 去雾无墓碑 + 每秒回血300 + 阵亡自爆。", 0xFF26C6DA),
        new PresetInfo(5, "🎲 随机盲盒狂欢", "娱乐", "种下常规植物随机变身 + 1.25x 倍速 + 自动收集 + 9 卡槽。", 0xFF42A5F5),
        new PresetInfo(6, "💀 巨人狂潮试炼场", "高压", "巨人狂潮出怪池 + 3x 密度 + 20 波 + 5000 初始阳光 + 10 槽 + 无限推车，专测极限火力！", 0xFFEF5350),
        new PresetInfo(7, "🎯 命中比例叠层·极速趣味", "新增", "命中僵尸即叠层 + 按原基础值每层+12%攻速/+15%伤害（平滑不爆炸）+ 0.25s 攻击间隔。", 0xFF26A69A)
    };

    // Matches SeedType 0..48 in src/ConstEnums.h
    public static final PlantInfo[] PLANTS = {
        new PlantInfo(0,  "豌豆射手",     100, 7.5f,  300),
        new PlantInfo(1,  "向日葵",       50,  7.5f,  300),
        new PlantInfo(2,  "樱桃炸弹",     150, 50.0f, 300),
        new PlantInfo(3,  "坚果墙",       50,  30.0f, 4000),
        new PlantInfo(4,  "土豆雷",       25,  30.0f, 300),
        new PlantInfo(5,  "寒冰射手",     175, 7.5f,  300),
        new PlantInfo(6,  "大嘴花",       150, 7.5f,  300),
        new PlantInfo(7,  "双发射手",     200, 7.5f,  300),
        new PlantInfo(8,  "小喷菇",       0,   7.5f,  300),
        new PlantInfo(9,  "阳光菇",       25,  7.5f,  300),
        new PlantInfo(10, "大喷菇",       75,  7.5f,  300),
        new PlantInfo(11, "墓碑吞噬者",   75,  7.5f,  300),
        new PlantInfo(12, "魅惑菇",       75,  30.0f, 300),
        new PlantInfo(13, "胆小菇",       25,  7.5f,  300),
        new PlantInfo(14, "寒冰菇",       75,  50.0f, 300),
        new PlantInfo(15, "毁灭菇",       125, 50.0f, 300),
        new PlantInfo(16, "睡莲",         25,  7.5f,  300),
        new PlantInfo(17, "窝瓜",         50,  30.0f, 300),
        new PlantInfo(18, "三线射手",     325, 7.5f,  300),
        new PlantInfo(19, "缠绕海草",     25,  30.0f, 300),
        new PlantInfo(20, "火爆辣椒",     125, 50.0f, 300),
        new PlantInfo(21, "地刺",         100, 7.5f,  300),
        new PlantInfo(22, "火炬树桩",     175, 7.5f,  300),
        new PlantInfo(23, "高坚果",       125, 30.0f, 8000),
        new PlantInfo(24, "海蘑菇",       0,   30.0f, 300),
        new PlantInfo(25, "路灯花",       25,  30.0f, 300),
        new PlantInfo(26, "仙人掌",       125, 7.5f,  300),
        new PlantInfo(27, "三叶草",       100, 7.5f,  300),
        new PlantInfo(28, "裂荚射手",     125, 7.5f,  300),
        new PlantInfo(29, "杨桃",         125, 7.5f,  300),
        new PlantInfo(30, "南瓜头",       125, 30.0f, 4000),
        new PlantInfo(31, "磁力菇",       100, 7.5f,  300),
        new PlantInfo(32, "卷心菜投手",   100, 7.5f,  300),
        new PlantInfo(33, "花盆",         25,  7.5f,  300),
        new PlantInfo(34, "玉米投手",     100, 7.5f,  300),
        new PlantInfo(35, "咖啡豆",       75,  7.5f,  300),
        new PlantInfo(36, "大蒜",         50,  7.5f,  400),
        new PlantInfo(37, "叶子保护伞",   100, 7.5f,  300),
        new PlantInfo(38, "金盏花",       50,  30.0f, 300),
        new PlantInfo(39, "西瓜投手",     300, 7.5f,  300),
        new PlantInfo(40, "机枪射手",     250, 50.0f, 300),
        new PlantInfo(41, "双子向日葵",   150, 50.0f, 300),
        new PlantInfo(42, "忧郁蘑菇",     150, 50.0f, 300),
        new PlantInfo(43, "香蒲",         225, 50.0f, 300),
        new PlantInfo(44, "冰瓜",         200, 50.0f, 300),
        new PlantInfo(45, "吸金磁",       50,  50.0f, 300),
        new PlantInfo(46, "地刺王",       125, 50.0f, 450),
        new PlantInfo(47, "玉米加农炮",   500, 50.0f, 300),
        new PlantInfo(48, "模仿者",       0,   7.5f,  300)
    };

    // Matches ZombieType 0..32 in src/ConstEnums.h
    public static final ZombieInfo[] ZOMBIES = {
        new ZombieInfo(0,  "普通僵尸",       270,   "无防具"),
        new ZombieInfo(1,  "旗帜僵尸",       270,   "无防具"),
        new ZombieInfo(2,  "路障僵尸",       270,   "路障 +370"),
        new ZombieInfo(3,  "撑杆僵尸",       500,   "无防具"),
        new ZombieInfo(4,  "铁桶僵尸",       270,   "铁桶 +1100"),
        new ZombieInfo(5,  "读报僵尸",       270,   "报纸 +150"),
        new ZombieInfo(6,  "铁栅门僵尸",     270,   "铁门 +1100"),
        new ZombieInfo(7,  "橄榄球僵尸",     270,   "头盔 +1400"),
        new ZombieInfo(8,  "舞王僵尸",       500,   "无防具"),
        new ZombieInfo(9,  "伴舞僵尸",       270,   "无防具"),
        new ZombieInfo(10, "鸭子救生圈僵尸", 270,   "无防具"),
        new ZombieInfo(11, "潜水僵尸",       270,   "无防具"),
        new ZombieInfo(12, "冰车僵尸",       1350,  "载具本体"),
        new ZombieInfo(13, "雪橇僵尸小队",   270,   "雪橇 +300"),
        new ZombieInfo(14, "海豚骑士僵尸",   500,   "无防具"),
        new ZombieInfo(15, "玩偶匣僵尸",     500,   "无防具"),
        new ZombieInfo(16, "气球僵尸",       270,   "气球 +20"),
        new ZombieInfo(17, "矿工僵尸",       270,   "矿工帽 +100"),
        new ZombieInfo(18, "跳跳僵尸",       500,   "无防具"),
        new ZombieInfo(19, "僵尸雪人",       1350,  "无防具"),
        new ZombieInfo(20, "蹦极僵尸",       450,   "无防具"),
        new ZombieInfo(21, "扶梯僵尸",       500,   "梯子 +500"),
        new ZombieInfo(22, "投篮车僵尸",     850,   "载具本体"),
        new ZombieInfo(23, "巨人僵尸",       3000,  "无防具"),
        new ZombieInfo(24, "小鬼僵尸",       270,   "无防具"),
        new ZombieInfo(25, "僵王博士",       40000, "Boss"),
        new ZombieInfo(26, "豌豆射手僵尸",   270,   "植物僵尸"),
        new ZombieInfo(27, "坚果墙僵尸",     1100,  "植物僵尸"),
        new ZombieInfo(28, "火爆辣椒僵尸",   500,   "植物僵尸"),
        new ZombieInfo(29, "机枪射手僵尸",   270,   "植物僵尸"),
        new ZombieInfo(30, "窝瓜僵尸",       270,   "植物僵尸"),
        new ZombieInfo(31, "高坚果僵尸",     2200,  "植物僵尸"),
        new ZombieInfo(32, "红眼巨人僵尸",   6000,  "无防具")
    };

    public static PlantInfo findPlant(int id) {
        for (PlantInfo p : PLANTS) {
            if (p.id == id) return p;
        }
        return null;
    }

    public static ZombieInfo findZombie(int id) {
        for (ZombieInfo z : ZOMBIES) {
            if (z.id == id) return z;
        }
        return null;
    }

    public static JSONObject buildSlot2Template(int tplId) {
        JSONObject ov = new JSONObject();
        try {
            ov.put("slotEnabled", 1);
            switch (tplId) {
                case 0: // 命中叠伤（原基础比例 +15%）
                    ov.put("growthTriggerMode", 1);
                    ov.put("growthFormulaMode", 1);
                    ov.put("damageBasePctPerStack", 15.0);
                    ov.put("maxDamageMult", 500.0);
                    ov.put("shotsPerStack", 1);
                    ov.put("growthCooldownSec", 0.0);
                    break;
                case 1: // 击杀叠攻速（参考值比例 +0.3x/杀）
                    ov.put("growthTriggerMode", 0);
                    ov.put("growthFormulaMode", 2);
                    ov.put("fireRateRefValue", 3.0);
                    ov.put("fireRateRefPctPerStack", 10.0);
                    ov.put("maxFireRateMult", 200.0);
                    ov.put("shotsPerStack", 1);
                    ov.put("growthCooldownSec", 0.0);
                    break;
                case 2: // 寒冰减速 + 2连发 + 穿透2只
                    ov.put("bonusEffect", 1);
                    ov.put("multishotCount", 2);
                    ov.put("pierceCount", 2);
                    break;
                case 3: // 距离衰减击退 + 40%暴击(3x) + 溅射60px
                    ov.put("bonusEffect", 4);
                    ov.put("critChancePct", 40);
                    ov.put("critDamageMult", 3.0);
                    ov.put("splashRadius", 60);
                    ov.put("splashDamagePct", 60);
                    break;
                default:
                    break;
            }
        } catch (JSONException ignored) {}
        return ov;
    }

    public static JSONObject buildPreset(int presetId) {
        JSONObject c = CustomConfigBridge.createDefaultConfig();
        try {
            switch (presetId) {
                case 0: // 原版纯净默认
                    c.put("enabled", false);
                    c.put("displayScaleMode", 0);
                    c.put("stretchFullscreen", false);
                    break;
                case 1: // 越射越快·叠层加特林
                    c.put("enabled", true);
                    c.put("gameplayMode", 0);
                    c.put("initialSun", 500);
                    c.put("autoCollectSun", true);
                    c.put("cooldownMult", 0.5);
                    c.put("seedSlotsOverride", 10);
                    c.put("plantFireRateMult", 1.0);
                    c.put("plantFireRateScalePerShot", 1.2);
                    c.put("plantMaxFireRateMult", 100.0);
                    c.put("plantDamageAddPerShot", 0.25);
                    c.put("plantGrowthTriggerMode", 0);
                    c.put("plantGrowthCooldownSec", 0.0);
                    c.put("plantShotsPerStack", 1);
                    c.put("plantMultishotCount", 2);
                    break;
                case 2: // 烈焰穿透·三连弹幕
                    c.put("enabled", true);
                    c.put("gameplayMode", 0);
                    c.put("initialSun", 1000);
                    c.put("autoCollectSun", true);
                    c.put("noCooldown", true);
                    c.put("seedSlotsOverride", 10);
                    c.put("plantFireRateMult", 5.0);
                    c.put("plantDamageMult", 2.0);
                    c.put("plantMultishotCount", 3);
                    c.put("plantPierceCount", 9999);
                    c.put("plantSplashRadius", 60);
                    c.put("plantSplashDamagePct", 60);
                    c.put("plantBonusEffect", 3);
                    break;
                case 3: // 叠伤暴击·黄油核爆
                    c.put("enabled", true);
                    c.put("gameplayMode", 0);
                    c.put("initialSun", 600);
                    c.put("autoCollectSun", true);
                    c.put("cooldownMult", 0.5);
                    c.put("plantFireRateMult", 2.0);
                    c.put("plantDamageScalePerShot", 1.5);
                    c.put("plantMaxDamageMult", 500.0);
                    c.put("plantGrowthTriggerMode", 0);
                    c.put("plantGrowthCooldownSec", 0.0);
                    c.put("plantShotsPerStack", 1);
                    c.put("plantCritChancePct", 50);
                    c.put("plantCritDamageMult", 4.0);
                    c.put("plantBonusEffect", 2);
                    break;
                case 4: // 自由地形·不死堡垒
                    c.put("enabled", true);
                    c.put("gameplayMode", 4);
                    c.put("initialSun", 5000);
                    c.put("unlimitedSun", true);
                    c.put("sunCap", 99990);
                    c.put("autoCollectSun", true);
                    c.put("noCooldown", true);
                    c.put("seedSlotsOverride", 10);
                    c.put("freePlantAnywhere", true);
                    c.put("disableFog", true);
                    c.put("disableGraves", true);
                    c.put("infiniteMowers", true);
                    c.put("plantHpMult", 5.0);
                    c.put("plantRegenPerSec", 300);
                    c.put("plantExplodeOnDeath", true);
                    break;
                case 5: // 随机盲盒狂欢
                    c.put("enabled", true);
                    c.put("gameplayMode", 1);
                    c.put("initialSun", 400);
                    c.put("gameSpeed", 1.25);
                    c.put("autoCollectSun", true);
                    c.put("cooldownMult", 0.5);
                    c.put("sunDropIntervalMult", 0.7);
                    c.put("seedSlotsOverride", 9);
                    break;
                case 6: // 巨人狂潮试炼场
                    c.put("enabled", true);
                    c.put("gameplayMode", 0);
                    c.put("initialSun", 5000);
                    c.put("sunCap", 99990);
                    c.put("autoCollectSun", true);
                    c.put("cooldownMult", 0.3);
                    c.put("seedSlotsOverride", 10);
                    c.put("exactWaveCount", 20);
                    c.put("waveDensityMult", 3.0);
                    c.put("firstWaveDelayMult", 0.6);
                    c.put("waveIntervalMult", 0.7);
                    c.put("zombieSpawnPoolMode", 4);
                    c.put("infiniteMowers", true);
                    c.put("plantFireRateMult", 4.0);
                    c.put("plantFireRateScalePerShot", 1.08);
                    c.put("plantMaxFireRateMult", 150.0);
                    c.put("plantGrowthTriggerMode", 2);
                    c.put("plantGrowthCooldownSec", 0.0);
                    c.put("plantShotsPerStack", 1);
                    c.put("plantDamageMult", 3.0);
                    c.put("plantPierceCount", 3);
                    break;
                case 7: // 命中比例叠层·极速趣味
                    c.put("enabled", true);
                    c.put("gameplayMode", 0);
                    c.put("initialSun", 800);
                    c.put("autoCollectSun", true);
                    c.put("cooldownMult", 0.5);
                    c.put("seedSlotsOverride", 10);
                    c.put("plantAttackIntervalSec", 0.25);
                    c.put("plantFireRateMult", 1.0);
                    c.put("plantDamageMult", 1.0);
                    c.put("plantGrowthTriggerMode", 1);
                    c.put("plantGrowthFormulaMode", 1);
                    c.put("plantFireRateBasePctPerStack", 12.0);
                    c.put("plantDamageBasePctPerStack", 15.0);
                    c.put("plantMaxFireRateMult", 100.0);
                    c.put("plantMaxDamageMult", 300.0);
                    c.put("plantGrowthCooldownSec", 0.0);
                    c.put("plantShotsPerStack", 1);
                    break;
                default:
                    break;
            }
        } catch (JSONException ignored) {}
        return c;
    }
}
