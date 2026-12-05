/*
 * Custom gameplay configuration & stats override engine for PvZ-Android.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

#ifndef __PVZ_CUSTOM_CONFIG_H__
#define __PVZ_CUSTOM_CONFIG_H__

#include <cstdint>
#include <string>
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

struct PlantStatOverride
{
	int32_t cost = -1;          // -1 = 未单独覆盖，>=0 = 指定阳光花费
	int32_t refreshTime = -1;   // -1 = 未单独覆盖，>=0 = 冷却(厘秒, 100 = 1秒)
	int32_t maxHealth = -1;     // -1 = 未单独覆盖，>0 = 指定生命值
	float damageMult = -1.0f;   // <0 = 未单独覆盖，>0 = 单体伤害倍率
	float fireRateMult = -1.0f; // <0 = 未单独覆盖，>0 = 单体射速倍率
};

struct ZombieStatOverride
{
	int32_t bodyHealth = -1;    // -1 = 未单独覆盖，>0 = 指定本体生命值
	float hpMult = -1.0f;       // <0 = 未单独覆盖，>0 = 单体生命/防具倍率
	float speedMult = -1.0f;    // <0 = 未单独覆盖，>0 = 单体移速倍率
	float damageMult = -1.0f;   // <0 = 未单独覆盖，>0 = 单体啃咬伤害倍率
};

struct CustomGameplayConfig
{
	static constexpr int MAX_PLANT_TYPES = 53;
	static constexpr int MAX_ZOMBIE_TYPES = 33;

	bool enabled = true;
	bool stretchFullscreen = true;      // true = 全屏铺满去除手机左右黑边, false = 4:3 原比例
	int32_t gameplayMode = static_cast<int32_t>(CustomGameplayMode::CLASSIC);

	// Level & Gameplay Rules
	int32_t initialSun = -1;            // -1 = vanilla, else 0..9990
	float gameSpeed = 1.0f;             // 0.5..4.0
	bool autoCollectSun = false;        // Auto collect sun & coins
	bool noCooldown = false;            // Instant seed refresh
	float cooldownMult = 1.0f;          // 0.1..3.0
	float sunDropIntervalMult = 1.0f;   // 0.2..3.0 (lower = faster sky sun)
	int32_t sunValuePercent = 100;      // 50..400 (%)
	int32_t seedSlotsOverride = 0;      // 0 = vanilla, 6..10 = override
	float waveDensityMult = 1.0f;       // 0.3..4.0 (zombie points per wave)
	float waveCountMult = 1.0f;         // 0.5..2.0 (number of waves)

	// Global Plant Multipliers
	float plantCostMult = 1.0f;         // 0.0..3.0
	float plantHpMult = 1.0f;           // 0.2..10.0
	float plantDamageMult = 1.0f;       // 0.2..10.0
	float plantFireRateMult = 1.0f;     // 0.2..5.0

	// Global Zombie Multipliers
	float zombieHpMult = 1.0f;          // 0.2..10.0
	float zombieSpeedMult = 1.0f;       // 0.2..4.0
	float zombieDamageMult = 1.0f;      // 0.2..10.0

	// Per-unit Overrides
	PlantStatOverride plants[MAX_PLANT_TYPES];
	ZombieStatOverride zombies[MAX_ZOMBIE_TYPES];
};

// Lifecycle & Sync (thread-safe across Android UI thread and SDL game thread)
void LoadCustomConfigFromDisk(const std::string& appDataDir);
bool ApplyCustomConfigJson(const std::string& jsonStr, bool persistToDisk);
std::string ExportCustomConfigJson();
void SyncCustomConfigToGameThread();

// Instant in-game helper actions (queued from UI thread, executed on game thread)
void RequestAddSun(int32_t amount);
void RequestRefreshCooldowns();
int32_t ConsumePendingAddSun();
bool ConsumePendingRefreshCooldowns();
bool ConsumePendingViewportRefresh();

// Hot-path queries (game thread only, reads lock-free snapshot)
const CustomGameplayConfig& GetActiveConfig();
bool IsCustomActive();
bool IsStretchFullscreenEnabled();
CustomGameplayMode GetEffectiveGameplayMode();
float GetEffectiveGameSpeed();
bool IsAutoCollectEnabled();
bool IsNoCooldownEnabled();

int32_t GetEffectiveInitialSun(int32_t vanillaSun);
int32_t GetEffectiveSunValue(int32_t vanillaValue);
int32_t GetEffectiveSunDropCountdown(int32_t vanillaCountdown);
int32_t GetEffectiveSeedSlots(int32_t vanillaSlots, int32_t maxAvailable);
int32_t GetEffectiveWaveCount(int32_t vanillaWaves, int32_t maxWaves);
int32_t GetEffectiveWavePoints(int32_t vanillaPoints);

int32_t GetEffectivePlantCost(SeedType seedType, int32_t vanillaCost);
int32_t GetEffectivePlantRefreshTime(SeedType seedType, int32_t vanillaRefresh);
int32_t GetEffectivePlantMaxHealth(SeedType seedType, int32_t vanillaHp);
int32_t GetEffectivePlantLaunchRate(SeedType seedType, int32_t vanillaRate);
int32_t GetEffectivePlantDamage(SeedType sourceSeedType, int32_t vanillaDamage);

int32_t GetEffectiveZombieHealth(ZombieType zombieType, int32_t vanillaHp, bool isBody);
float GetEffectiveZombieSpeed(ZombieType zombieType, float vanillaVelX);
int32_t GetEffectiveZombieBiteDamage(ZombieType zombieType, int32_t vanillaDamage);

SeedType MaybeTransformBlindboxPlant(SeedType requestedType, bool isPoolSquare, bool isRoofStage);

} // namespace PvzCustom

#endif
