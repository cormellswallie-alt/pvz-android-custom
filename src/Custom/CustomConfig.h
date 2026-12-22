/*
 * Custom gameplay configuration & stats override engine for PvZ-Android.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

#ifndef __PVZ_CUSTOM_CONFIG_H__
#define __PVZ_CUSTOM_CONFIG_H__

#include <cstdint>
#include <string>
#include <vector>
#include "../ConstEnums.h"

namespace PvzCustom
{

enum class CustomGameplayMode : int32_t
{
	CLASSIC = 0,         // 原版玩法 + 自定义数值
	RANDOM_BLINDBOX = 1, // 随机植物盲盒
	TURBO_FRENZY = 2,    // 狂暴极速模式
	HARDCORE_HORDE = 3,  // 极限尸潮模式
	SANDBOX_FUN = 4      // 爽玩沙盒模式
};

enum class ZombieSpawnPoolMode : int32_t
{
	VANILLA = 0,         // 原版出怪池
	ALL_STARS = 1,       // 全图鉴大乱斗（自动按地形适配）
	BASIC_SWARM = 2,     // 纯基础尸潮（普僵/路障/铁桶/撑杆）
	ELITE_ARMOR = 3,     // 高甲精英团（铁桶/铁门/橄榄/舞王/冰车/扶梯/巨人）
	GARGANTUAR_RUSH = 4, // 巨人狂潮（巨人/红眼巨人/小鬼/投篮车）
	CUSTOM_SELECTION = 5 // 自定义自由勾选出怪种类
};

enum class PlantBonusEffect : int32_t
{
	NONE = 0,            // 无附加特效
	CHILL = 1,           // 寒冰减速
	BUTTER = 2,          // 黄油定身
	FIREBALL = 3,        // 烈焰火球（豌豆类自动升级火球+溅射）
	KNOCKBACK = 4,       // 距离衰减击退
	HYPNOTIZE = 5        // 25% 概率魅惑僵尸
};

enum class PlantGrowthTriggerMode : int32_t
{
	ON_KILL = 0,         // 本株植物击杀僵尸叠层（默认推荐）
	ON_HIT = 1,          // 本株植物命中僵尸叠层（每次命中成长）
	ON_GLOBAL_KILL = 2,  // 全场击杀，全阵存活植物同步叠层
	ON_ATTACK = 3        // 按攻击轮次叠层（每次开火成长）
};

enum class PlantGrowthFormulaMode : int32_t
{
	COMPOUND_CURRENT = 0,    // 按当前值复利乘倍 + 可选固定加值（原版算法）
	ADD_BASE_RATIO = 1,      // 每次增加原基础值的指定比例（线性平滑，非当前值比例）
	ADD_REF_VALUE_RATIO = 2  // 每次增加某个指定参考值的比例
};

constexpr int64_t MAX_ZOMBIE_HP = 100000000000LL;        // 1000 亿
constexpr int64_t MAX_PLANT_HP = 100000000000LL;         // 1000 亿
constexpr int64_t MAX_DAMAGE_VALUE = 1000000000000LL;    // 1 万亿
constexpr int64_t MAX_SUN_VALUE = 1000000000LL;          // 10 亿
constexpr int64_t MAX_PLANT_COST = 1000000LL;            // 100 万
constexpr int64_t MAX_PLANT_REGEN = 10000000000LL;       // 100 亿 HP/s
constexpr int32_t MAX_CUSTOM_WAVES = 10000;              // 1 万波
constexpr int32_t INFINITE_PIERCE_SENTINEL = 9999;       // 9999 = 无限穿透

struct PlantStatOverride
{
	int64_t cost = -1;                  // -1 = 未单独覆盖，0..1000000 = 指定阳光花费
	int32_t refreshTime = -1;           // -1 = 未单独覆盖，0..3000000 = 冷却(厘秒, 100 = 1秒)
	int64_t maxHealth = -1;             // -1 = 未单独覆盖，10..1000亿 = 指定生命值
	double damageMult = -1.0;           // <0 = 继承全局，0.1..1亿 = 单体基础伤害倍率
	double fireRateMult = -1.0;         // <0 = 继承全局，0.1..10万 = 单体基础攻速倍率
	double attackIntervalSec = -1.0;    // <0 = 继承全局，0 = 原版间隔，0.0001..500.0 = 固定攻击间隔(秒)

	// Advanced dynamic scaling & combat overrides (<0 or <=0 = inherit global)
	double fireRateScalePerShot = -1.0;     // <0 = 继承全局，1.0..1000.0 = 每层攻速复利乘倍
	double fireRateAddPerShot = -1.0;       // <0 = 继承全局，0.0..100000.0 = 每层攻速固定增量
	double maxFireRateMult = -1.0;          // <0 = 继承全局，1.0..1000000.0 = 动态攻速上限
	double damageScalePerShot = -1.0;       // <0 = 继承全局，1.0..1000.0 = 每层伤害复利乘倍
	double damageAddPerShot = -1.0;         // <0 = 继承全局，0.0..10亿 = 每层伤害固定增量
	double maxDamageMult = -1.0;            // <0 = 继承全局，1.0..1000亿 = 动态伤害上限
	int32_t growthTriggerMode = -1;         // <0 = 继承全局，0=本株击杀，1=本株命中，2=全场击杀，3=攻击轮次
	int32_t growthFormulaMode = -1;         // <0 = 继承全局，0=当前值复利，1=原基础值比例，2=指定参考值比例
	double fireRateBasePctPerStack = -1.0;  // <0 = 继承全局，0..1000000 = 攻速每层增加原基础值(%)
	double damageBasePctPerStack = -1.0;    // <0 = 继承全局，0..1亿 = 伤害每层增加原基础值(%)
	double fireRateRefValue = -1.0;         // <0 = 继承全局，0.01..1000万 = 攻速参考基数值
	double fireRateRefPctPerStack = -1.0;   // <0 = 继承全局，0..1000000 = 攻速每层增加参考值(%)
	double damageRefValue = -1.0;           // <0 = 继承全局，0.01..1000亿 = 伤害参考基数值
	double damageRefPctPerStack = -1.0;     // <0 = 继承全局，0..1亿 = 伤害每层增加参考值(%)
	double growthCooldownSec = -1.0;        // <0 = 继承全局，0.0..3000.0 = 两次叠层最小冷却(秒)
	int32_t shotsPerStack = 0;              // <=0 = 继承全局，1..10000 = 每触发N次(击杀/命中/攻击)叠1层

	int32_t critChancePct = -1;         // <0 = 继承全局，0..100 = 暴击率(%)
	double critDamageMult = -1.0;       // <0 = 继承全局，1.5..100000.0 = 暴击伤害倍率
	int32_t multishotCount = 0;         // <=0 = 继承全局，1..1000 = 单次连发子弹数
	int32_t pierceCount = -1;           // <0 = 继承全局，0..9999 = 穿透次数(9999=无限穿透)
	int32_t splashRadius = -1;          // <0 = 继承全局，0..20000 = 额外溅射半径(像素)
	int32_t splashDamagePct = -1;       // <0 = 继承全局，0..10000 = 额外溅射伤害百分比
	int32_t bonusEffect = -1;           // <0 = 继承全局，0..5 = PlantBonusEffect
	int64_t regenPerSec = -1;           // <0 = 继承全局，0..100亿 = 每秒自动回血
	int32_t explodeOnDeath = -1;        // -1 = 继承全局，0 = 关闭，1 = 开启阵亡自爆
	int32_t slotEnabled = -1;           // 配置槽2专用：-1 = 继承全局副配置开关，0 = 强制关闭，1 = 独立开启
};

struct ZombieStatOverride
{
	int64_t bodyHealth = -1;    // -1 = 未单独覆盖，10..1000亿 = 指定本体生命值
	double hpMult = -1.0;       // <0 = 未单独覆盖，0.1..5亿 = 单体生命/防具倍率
	double speedMult = -1.0;    // <0 = 未单独覆盖，0.1..600 = 单体移速倍率
	double damageMult = -1.0;   // <0 = 未单独覆盖，0.1..10亿 = 单体啃咬伤害倍率
};

struct EffectivePlantAdvancedStats
{
	double baseFireRateMult = 1.0;
	double attackIntervalSec = 0.0;         // 0 = 关闭(按原版间隔), 0.0001..500.0 = 自定义基础攻击间隔(秒)
	double fireRateScalePerShot = 1.0;
	double fireRateAddPerShot = 0.0;
	double maxFireRateMult = 100.0;

	double baseDamageMult = 1.0;
	double damageScalePerShot = 1.0;
	double damageAddPerShot = 0.0;
	double maxDamageMult = 500.0;
	int32_t growthTriggerMode = 0;          // 0=ON_KILL, 1=ON_HIT, 2=ON_GLOBAL_KILL, 3=ON_ATTACK
	int32_t growthFormulaMode = 0;          // 0=COMPOUND_CURRENT, 1=ADD_BASE_RATIO, 2=ADD_REF_VALUE_RATIO
	double fireRateBasePctPerStack = 0.0;
	double damageBasePctPerStack = 0.0;
	double fireRateRefValue = 1.0;
	double fireRateRefPctPerStack = 0.0;
	double damageRefValue = 1.0;
	double damageRefPctPerStack = 0.0;
	int32_t growthCooldownTicks = 0;
	int32_t shotsPerStack = 1;

	int32_t critChancePct = 0;
	double critDamageMult = 2.0;
	int32_t multishotCount = 1;
	int32_t pierceCount = 0;
	int32_t splashRadius = 0;
	int32_t splashDamagePct = 50;
	int32_t bonusEffect = 0;
	int32_t bonusEffect2 = 0;           // 副配置独立特效（可与主特效同时生效）
	int64_t regenPerSec = 0;
	bool explodeOnDeath = false;
	bool slot2Active = false;
};

struct PendingZombieSpawn
{
	int32_t row = -1;                   // -1 = 随机启用路，0..5 = 指定第 1..6 路
	int32_t zombieType = 0;             // ZombieType 枚举值
	int32_t count = 1;                  // 派遣数量 1..10000
};

struct CustomGameplayConfig
{
	static constexpr int MAX_PLANT_TYPES = 53;
	static constexpr int MAX_ZOMBIE_TYPES = 33;
	static constexpr int MAX_SPAWN_ROWS = 6;

	bool enabled = true;
	bool stretchFullscreen = false;     // 兼容旧配置标志（displayScaleMode == 3 时为 true）
	int32_t displayScaleMode = 0;       // 0=智能宽屏16:10(推荐), 1=舒适宽屏16:9, 2=原版4:3(零拉伸), 3=全屏铺满拉伸
	int32_t renderBackend = 0; // 0 Vulkan with fallback, 1 GLES
	int32_t renderSharpness = 1;        // 0=关闭(原版柔化), 1=标准高清锐化(推荐), 2=超清强锐化(CAS), 3=极致像素锐利
	int32_t targetFps = 120;            // 0=无上限(解锁极限帧率), 30..1000=目标帧率(默认120)
	int32_t vsyncMode = 0;              // 0=低延迟高精度限帧(推荐), 1=自适应垂直同步, 2=强制垂直同步
	bool renderInterpolation = true;    // 高帧率动态补帧插值（丝滑动画与弹道）
	bool showFpsOverlay = true;         // 屏幕角落实时显示当前帧率(FPS)
	int32_t gameplayMode = static_cast<int32_t>(CustomGameplayMode::CLASSIC);

	// Level & Gameplay Rules
	int64_t initialSun = -1;            // -1 = vanilla, else 0..10亿
	bool unlimitedSun = false;          // true = 无限阳光（种植不扣阳光且始终允许种植）
	int64_t sunCap = 9990;              // 9990..10亿
	double gameSpeed = 1.0;             // 0.1..500.0
	bool autoCollectSun = false;        // Auto collect sun & coins
	bool noCooldown = false;            // Instant seed refresh
	double cooldownMult = 1.0;          // 0.001..300.0
	double sunDropIntervalMult = 1.0;   // 0.01..300.0 (lower = faster sky sun)
	int64_t sunValuePercent = 100;      // 10..1000000 (%)
	int32_t seedSlotsOverride = 0;      // 0 = vanilla, 6..10 = override

	// Detailed Level Configuration
	int32_t exactWaveCount = 0;         // 0 = use waveCountMult, 1..10000 = exact total wave count
	double waveCountMult = 1.0;         // 0.2..500.0
	double waveDensityMult = 1.0;       // 0.2..1000.0 (zombie points per wave)
	double firstWaveDelayMult = 1.0;    // 0.01..300.0
	double waveIntervalMult = 1.0;      // 0.01..300.0
	int32_t zombieSpawnPoolMode = 0;    // 0..5 ZombieSpawnPoolMode
	uint64_t customZombieMask = 0;      // Bitmask of selected ZombieType when mode == CUSTOM_SELECTION
	int32_t customMapBackground = -1;   // -1 = 跟随关卡原地图，0..5 = 白天/黑夜/泳池/迷雾/屋顶/僵王夜屋顶
	int32_t customSpawnRowMask = 63;    // Bit 0..5 对应第 1..6 路是否允许出怪（默认 63 = 全路开启）
	uint64_t rowZombieMasks[MAX_SPAWN_ROWS] = {}; // 每路独立指定僵尸种类位掩码（0 = 跟随全局出怪池）
	bool pauseZombieSpawning = false;   // 暂停自动刷怪波次（手动实时派遣依然有效）
	bool showPlantStackHud = true;      // 对局界面在植物后方实时显示叠层数与叠层效果
	bool freePlantAnywhere = false;     // 无视水池/屋顶/墓碑/弹坑/冰道/未铺草地限制自由种植
	bool disableFog = false;            // 迷雾关卡永久去雾
	bool disableGraves = false;         // 禁止生成墓碑
	bool infiniteMowers = false;        // 无限小推车（全行配置且触发后立即补车）

	// Global Plant Base Multipliers (ultra-high limits)
	double plantCostMult = 1.0;         // 0.0..500.0
	double plantHpMult = 1.0;           // 0.1..1亿
	double plantDamageMult = 1.0;       // 0.1..1亿
	double plantFireRateMult = 1.0;     // 0.1..10万
	double plantAttackIntervalSec = 0.0; // 0.0 = 关闭(原版), 0.0001..500.0 = 趣味攻击间隔(秒)

	// Global Plant Advanced Mechanics
	double plantFireRateScalePerShot = 1.0; // 1.0..1000.0
	double plantFireRateAddPerShot = 0.0;   // 0.0..100000.0
	double plantMaxFireRateMult = 100.0;    // 1.0..1000000.0
	double plantDamageScalePerShot = 1.0;   // 1.0..1000.0
	double plantDamageAddPerShot = 0.0;     // 0.0..10亿
	double plantMaxDamageMult = 500.0;      // 1.0..1000亿
	int32_t plantGrowthTriggerMode = 0;     // 0=本株击杀, 1=本株命中, 2=全场击杀, 3=攻击轮次
	int32_t plantGrowthFormulaMode = 0;     // 0=当前值复利, 1=原基础值比例, 2=指定参考值比例
	double plantFireRateBasePctPerStack = 0.0; // 0..1000000 (%)
	double plantDamageBasePctPerStack = 0.0;   // 0..1亿 (%)
	double plantFireRateRefValue = 1.0;        // 0.01..1000万
	double plantFireRateRefPctPerStack = 0.0;  // 0..1000000 (%)
	double plantDamageRefValue = 1.0;          // 0.01..1000亿
	double plantDamageRefPctPerStack = 0.0;    // 0..1亿 (%)
	double plantGrowthCooldownSec = 0.0;    // 0.0..3000.0
	int32_t plantShotsPerStack = 1;         // 1..10000
	int32_t plantCritChancePct = 0;         // 0..100
	double plantCritDamageMult = 2.0;       // 1.5..100000.0
	int32_t plantMultishotCount = 1;        // 1..1000
	int32_t plantPierceCount = 0;           // 0..9999 (9999 = infinite)
	int32_t plantSplashRadius = 0;          // 0..20000
	int32_t plantSplashDamagePct = 50;      // 0..10000
	int32_t plantBonusEffect = 0;           // 0..5
	int64_t plantRegenPerSec = 0;           // 0..100亿
	bool plantExplodeOnDeath = false;

	// Global Zombie Multipliers
	double zombieHpMult = 1.0;          // 0.1..5亿 (普通僵尸可直达1000亿)
	double zombieSpeedMult = 1.0;       // 0.1..600.0
	double zombieDamageMult = 1.0;      // 0.1..10亿

	// Per-unit Overrides & Dual-Config Slot 2
	bool plantSlot2Enabled = false;     // 全局植物叠加配置 2 总开关
	PlantStatOverride globalPlantSlot2; // 全局植物配置 2（与配置 1 同时叠加生效）
	PlantStatOverride plants[MAX_PLANT_TYPES];
	PlantStatOverride plantsSlot2[MAX_PLANT_TYPES];
	ZombieStatOverride zombies[MAX_ZOMBIE_TYPES];
};

// Lifecycle & Sync (thread-safe across Android UI thread and SDL game thread)
void LoadCustomConfigFromDisk(const std::string& appDataDir);
bool ApplyCustomConfigJson(const std::string& jsonStr, bool persistToDisk);
std::string ExportCustomConfigJson();
void SyncCustomConfigToGameThread();

// Instant in-game helper actions (queued from UI thread, executed on game thread)
void RequestAddSun(int64_t amount);
void RequestRefreshCooldowns();
void RequestSkipToNextWave();
void RequestKillAllZombies();
void RequestClearZombiesInRow(int32_t row);
void RequestSpawnZombies(int32_t row, int32_t zombieType, int32_t count);
void RequestSetPauseZombieSpawning(bool paused);
void RequestHealAllPlants();
void RequestRestartLevel();

int64_t ConsumePendingAddSun();
bool ConsumePendingRefreshCooldowns();
bool ConsumePendingSkipToNextWave();
bool ConsumePendingKillAllZombies();
int32_t ConsumePendingClearZombiesRow(); // -2 = none, -1 = all rows, 0..5 = specific row
std::vector<PendingZombieSpawn> ConsumePendingZombieSpawns();
bool ConsumePendingHealAllPlants();
bool ConsumePendingRestartLevel();
bool ConsumePendingViewportRefresh();
bool ConsumePendingFramePacingRefresh();
bool ConsumePendingLevelRulesRefresh();

// Hot-path queries (game thread only, reads lock-free snapshot)
const CustomGameplayConfig& GetActiveConfig();
uint32_t GetActiveConfigRevision();
bool IsCustomActive();
bool IsStretchFullscreenEnabled();
int32_t GetEffectiveDisplayScaleMode();
int32_t GetEffectiveRenderSharpness();
int32_t GetEffectiveTargetFps();
int32_t GetEffectiveVsyncMode();
bool IsRenderInterpolationEnabled();
bool IsShowFpsOverlayEnabled();

// Render-thread interpolation & live FPS stats (game thread only)
void SetRenderInterpolationAlpha(float alpha, bool active);
float GetRenderInterpolationAlpha();
bool IsRenderInterpolationActive();
void SetLivePerfStats(double fps, double frameMs);
double GetLiveFps();
double GetLiveFrameMs();
CustomGameplayMode GetEffectiveGameplayMode();
float GetEffectiveGameSpeed();
bool IsAutoCollectEnabled();
bool IsNoCooldownEnabled();
bool IsUnlimitedSunEnabled();
int64_t GetEffectiveSunCap();
bool IsFreePlantAnywhereEnabled();
bool IsDisableFogEnabled();
bool IsDisableGravesEnabled();
bool IsInfiniteMowersEnabled();
ZombieSpawnPoolMode GetEffectiveZombieSpawnPoolMode();
uint64_t GetCustomZombieMask();
bool IsCustomZombieTypeSelected(ZombieType zombieType);
int32_t GetEffectiveCustomMapBackground();
int32_t GetEffectiveCustomSpawnRowMask();
bool IsCustomSpawnRowEnabled(int32_t row);
bool HasAnyCustomRowZombieRule();
uint64_t GetCustomRowZombieMask(int32_t row);
ZombieType PickCustomZombieForRow(int32_t row, ZombieType fallbackType);
bool IsPauseZombieSpawningEnabled();
bool IsShowPlantStackHudEnabled();
double GetEffectiveWaveDensityMultiplier();

int64_t GetEffectiveInitialSun(int64_t vanillaSun);
int64_t GetEffectiveSunValue(int64_t vanillaValue);
int32_t GetEffectiveSunDropCountdown(int32_t vanillaCountdown);
int32_t GetEffectiveSeedSlots(int32_t vanillaSlots, int32_t maxAvailable);
int32_t GetEffectiveWaveCount(int32_t vanillaWaves, int32_t maxWaves);
int32_t GetEffectiveWavePoints(int32_t vanillaPoints);
int32_t GetEffectiveFirstWaveCountdown(int32_t vanillaCountdown);
int32_t GetEffectiveWaveIntervalCountdown(int32_t vanillaCountdown);

int64_t GetEffectivePlantCost(SeedType seedType, int64_t vanillaCost);
int32_t GetEffectivePlantRefreshTime(SeedType seedType, int32_t vanillaRefresh);
int64_t GetEffectivePlantMaxHealth(SeedType seedType, int64_t vanillaHp);
int32_t GetEffectivePlantLaunchRate(SeedType seedType, int32_t vanillaRate);
int64_t GetEffectivePlantDamage(SeedType sourceSeedType, int64_t vanillaDamage);

EffectivePlantAdvancedStats GetEffectivePlantSlotStats(SeedType seedType, int32_t slotIndex, bool* outSlotActive = nullptr);
EffectivePlantAdvancedStats GetEffectivePlantAdvancedStats(SeedType seedType);
bool HasEffectivePlantGrowth(const EffectivePlantAdvancedStats& stats);
double GetEffectivePlantAttackIntervalTicks(SeedType seedType, int32_t vanillaLaunchRate, int32_t shotCount1, bool* outIsCustomInterval = nullptr, int32_t shotCount2 = 0);
double GetEffectivePlantFireRateMultiplier(SeedType seedType, int32_t shotCount1, int32_t shotCount2 = 0);
double GetEffectivePlantDamageMultiplier(SeedType seedType, int32_t shotCount1, bool rollCrit, bool* outIsCrit = nullptr, int32_t shotCount2 = 0);

int64_t GetEffectiveZombieHealth(ZombieType zombieType, int64_t vanillaHp, bool isBody);
float GetEffectiveZombieSpeedMultiplier(ZombieType zombieType);
float GetEffectiveZombieSpeed(ZombieType zombieType, float vanillaVelX);
int64_t GetEffectiveZombieBiteDamage(ZombieType zombieType, int64_t vanillaDamage);

// Compact ASCII HUD formatter (K/M/B/T) safe on all English & Chinese resource packs
std::string FormatCompactDouble(double val);
std::string FormatCompactInt64(int64_t val);

SeedType MaybeTransformBlindboxPlant(SeedType requestedType, bool isPoolSquare, bool isRoofStage);

} // namespace PvzCustom

#endif
