/*
 * Plant / Zombie catalog with vanilla reference values & gameplay presets.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import org.json.JSONException;
import org.json.JSONObject;

public final class CustomConfigCatalog {
    private CustomConfigCatalog() {}

    public static final String[] GAMEPLAY_MODE_NAMES = {
        "原版玩法 + 自定义数值",
        "随机盲盒植物模式",
        "狂暴极速模式 (高节奏+快攻速)",
        "极限尸潮模式 (高压多波次)",
        "爽玩沙盒模式 (高阳光+无CD+10槽)"
    };

    public static final String[] GAMEPLAY_MODE_DESCS = {
        "保留原版全部机制，仅应用你自定义的关卡、植物与僵尸数值。",
        "种下任意常规植物都会随机变身为 39 种合法植物之一（自动保留睡莲/花盆/南瓜/墓碑吞噬者等地形卡防卡死）。",
        "自动叠加至少 1.5x 游戏倍速、1.5x 阳光收益、更快天降阳光、0.65x 冷却、1.25x 射速与 1.25x 刷怪密度。",
        "僵尸生命额外 +25%、移速 +15%、刷怪点数 1.5x、总波数至少 1.25x，适合高难度策略挑战。",
        "开局至少 2000 阳光、默认开启无冷却、自动收集阳光与 10 卡槽，适合测试自定义数值和娱乐爽玩。"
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

    public static JSONObject buildPreset(int presetId) {
        JSONObject c = CustomConfigBridge.createDefaultConfig();
        try {
            switch (presetId) {
                case 0: // 原版默认
                    c.put("enabled", false);
                    break;
                case 1: // 休闲爽玩
                    c.put("enabled", true);
                    c.put("gameplayMode", 0);
                    c.put("initialSun", 500);
                    c.put("gameSpeed", 1.5);
                    c.put("autoCollectSun", true);
                    c.put("cooldownMult", 0.5);
                    c.put("sunValuePercent", 150);
                    c.put("seedSlotsOverride", 10);
                    c.put("plantDamageMult", 1.5);
                    c.put("plantHpMult", 1.5);
                    break;
                case 2: // 随机盲盒狂欢
                    c.put("enabled", true);
                    c.put("gameplayMode", 1);
                    c.put("initialSun", 300);
                    c.put("gameSpeed", 1.25);
                    c.put("autoCollectSun", true);
                    c.put("cooldownMult", 0.6);
                    c.put("sunDropIntervalMult", 0.75);
                    c.put("seedSlotsOverride", 9);
                    break;
                case 3: // 2倍速狂暴高爆
                    c.put("enabled", true);
                    c.put("gameplayMode", 2);
                    c.put("initialSun", 400);
                    c.put("gameSpeed", 2.0);
                    c.put("autoCollectSun", true);
                    c.put("cooldownMult", 0.4);
                    c.put("sunValuePercent", 200);
                    c.put("waveDensityMult", 1.5);
                    c.put("plantFireRateMult", 1.8);
                    c.put("plantDamageMult", 1.3);
                    break;
                case 4: // 极限尸潮地狱
                    c.put("enabled", true);
                    c.put("gameplayMode", 3);
                    c.put("initialSun", 200);
                    c.put("gameSpeed", 1.25);
                    c.put("autoCollectSun", true);
                    c.put("seedSlotsOverride", 10);
                    c.put("waveDensityMult", 2.0);
                    c.put("waveCountMult", 1.5);
                    c.put("zombieHpMult", 1.5);
                    c.put("zombieSpeedMult", 1.25);
                    c.put("zombieDamageMult", 1.5);
                    break;
                default:
                    break;
            }
        } catch (JSONException ignored) {}
        return c;
    }
}
