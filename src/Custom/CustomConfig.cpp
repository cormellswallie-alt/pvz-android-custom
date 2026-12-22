/*
 * Custom gameplay configuration & stats override engine for PvZ-Android.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

#include "CustomConfig.h"

#include <algorithm>
#include <atomic>
#include <cctype>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <fstream>
#include <iomanip>
#include <limits>
#include <mutex>
#include <random>
#include <sstream>
#include <vector>

namespace PvzCustom
{

namespace
{

std::mutex gConfigMutex;
CustomGameplayConfig gStagedConfig;
CustomGameplayConfig gActiveConfig;
std::atomic<uint64_t> gStagedVersion{1};
uint64_t gActiveVersion = 0;
std::string gConfigFilePath;

std::atomic<int64_t> gPendingAddSun{0};
std::atomic<bool> gPendingRefreshCooldowns{false};
std::atomic<bool> gPendingSkipToNextWave{false};
std::atomic<bool> gPendingKillAllZombies{false};
std::atomic<int32_t> gPendingClearZombiesRow{-2};
std::vector<PendingZombieSpawn> gPendingZombieSpawns;
std::atomic<bool> gPendingHealAllPlants{false};
std::atomic<bool> gPendingRestartLevel{false};
std::atomic<bool> gPendingViewportRefresh{false};
std::atomic<bool> gPendingFramePacingRefresh{false};
std::atomic<bool> gPendingLevelRulesRefresh{false};

float gRenderInterpAlpha = 1.0f;
bool gRenderInterpActive = false;
double gLiveFps = 0.0;
double gLiveFrameMs = 0.0;

inline int64_t SafeRoundI64(double v, int64_t lo, int64_t hi)
{
	if (!std::isfinite(v))
		return lo;
	double clamped = std::clamp(v, static_cast<double>(lo), static_cast<double>(hi));
	int64_t rounded = static_cast<int64_t>(std::llround(clamped));
	return std::clamp<int64_t>(rounded, lo, hi);
}

inline int32_t SafeRoundI32(double v, int32_t lo, int32_t hi)
{
	return static_cast<int32_t>(SafeRoundI64(v, static_cast<int64_t>(lo), static_cast<int64_t>(hi)));
}

inline double SafeClampD(double v, double lo, double hi, double fallback)
{
	if (!std::isfinite(v))
		return fallback;
	return std::clamp(v, lo, hi);
}

std::string FormatJsonDouble(double v)
{
	if (!std::isfinite(v))
		return "0";
	double av = std::abs(v);
	char buf[64];
	if (av >= 1e5 || (av >= 1.0 && std::abs(v - std::round(v)) < 1e-6))
	{
		if (av < 9e15 && std::abs(v - std::round(v)) < 1e-6)
		{
			std::snprintf(buf, sizeof(buf), "%.0f", std::round(v));
			return std::string(buf);
		}
		std::snprintf(buf, sizeof(buf), "%.2f", v);
	}
	else if (av > 0.0 && av < 0.1)
	{
		std::snprintf(buf, sizeof(buf), "%.4f", v);
	}
	else
	{
		std::snprintf(buf, sizeof(buf), "%.3f", v);
	}
	std::string s(buf);
	if (s.find('.') != std::string::npos)
	{
		while (!s.empty() && s.back() == '0') s.pop_back();
		if (!s.empty() && s.back() == '.') s.pop_back();
	}
	if (s == "-0") s = "0";
	return s;
}

// ---- Minimal self-contained JSON parser ----
class MiniJsonParser
{
public:
	explicit MiniJsonParser(const std::string& src) : mSrc(src), mPos(0) {}

	void SkipWs()
	{
		while (mPos < mSrc.size() && std::isspace(static_cast<unsigned char>(mSrc[mPos])))
			++mPos;
	}

	bool Consume(char ch)
	{
		SkipWs();
		if (mPos < mSrc.size() && mSrc[mPos] == ch)
		{
			++mPos;
			return true;
		}
		return false;
	}

	bool ParseString(std::string& out)
	{
		SkipWs();
		if (mPos >= mSrc.size() || mSrc[mPos] != '"')
			return false;
		++mPos;
		out.clear();
		while (mPos < mSrc.size())
		{
			char c = mSrc[mPos++];
			if (c == '"')
				return true;
			if (c == '\\' && mPos < mSrc.size())
			{
				char esc = mSrc[mPos++];
				switch (esc)
				{
				case '"': out.push_back('"'); break;
				case '\\': out.push_back('\\'); break;
				case '/': out.push_back('/'); break;
				case 'n': out.push_back('\n'); break;
				case 'r': out.push_back('\r'); break;
				case 't': out.push_back('\t'); break;
				default: out.push_back(esc); break;
				}
			}
			else
			{
				out.push_back(c);
			}
		}
		return false;
	}

	bool ParseBool(bool& out)
	{
		SkipWs();
		if (mSrc.compare(mPos, 4, "true") == 0)
		{
			mPos += 4;
			out = true;
			return true;
		}
		if (mSrc.compare(mPos, 5, "false") == 0)
		{
			mPos += 5;
			out = false;
			return true;
		}
		return false;
	}

	bool ParseNumber(double& out)
	{
		SkipWs();
		if (mPos >= mSrc.size())
			return false;
		const char* start = mSrc.c_str() + mPos;
		char* end = nullptr;
		double val = std::strtod(start, &end);
		if (end == start)
			return false;
		mPos = static_cast<size_t>(end - mSrc.c_str());
		out = val;
		return true;
	}

	bool SkipValue()
	{
		SkipWs();
		if (mPos >= mSrc.size())
			return false;
		char c = mSrc[mPos];
		if (c == '"')
		{
			std::string dummy;
			return ParseString(dummy);
		}
		if (c == '{')
		{
			++mPos;
			if (Consume('}'))
				return true;
			while (mPos < mSrc.size())
			{
				std::string key;
				if (!ParseString(key) || !Consume(':') || !SkipValue())
					return false;
				if (Consume('}'))
					return true;
				if (!Consume(','))
					return false;
			}
			return false;
		}
		if (c == '[')
		{
			++mPos;
			if (Consume(']'))
				return true;
			while (mPos < mSrc.size())
			{
				if (!SkipValue())
					return false;
				if (Consume(']'))
					return true;
				if (!Consume(','))
					return false;
			}
			return false;
		}
		if (c == 't' && mSrc.compare(mPos, 4, "true") == 0)
		{
			mPos += 4;
			return true;
		}
		if (c == 'f' && mSrc.compare(mPos, 5, "false") == 0)
		{
			mPos += 5;
			return true;
		}
		if (c == 'n' && mSrc.compare(mPos, 4, "null") == 0)
		{
			mPos += 4;
			return true;
		}
		double num = 0.0;
		return ParseNumber(num);
	}

private:
	const std::string& mSrc;
	size_t mPos;
};

bool HasPlantOverride(const PlantStatOverride& p)
{
	return p.cost != -1 || p.refreshTime != -1 || p.maxHealth != -1 ||
		p.damageMult >= 0.0 || p.fireRateMult >= 0.0 || p.attackIntervalSec >= 0.0 ||
		p.fireRateScalePerShot >= 0.0 || p.fireRateAddPerShot >= 0.0 || p.maxFireRateMult >= 0.0 ||
		p.damageScalePerShot >= 0.0 || p.damageAddPerShot >= 0.0 || p.maxDamageMult >= 0.0 ||
		p.growthTriggerMode >= 0 || p.growthFormulaMode >= 0 ||
		p.fireRateBasePctPerStack >= 0.0 || p.damageBasePctPerStack >= 0.0 ||
		p.fireRateRefValue >= 0.0 || p.fireRateRefPctPerStack >= 0.0 ||
		p.damageRefValue >= 0.0 || p.damageRefPctPerStack >= 0.0 ||
		p.growthCooldownSec >= 0.0 || p.shotsPerStack > 0 ||
		p.critChancePct >= 0 || p.critDamageMult >= 0.0 ||
		p.multishotCount > 0 || p.pierceCount >= 0 ||
		p.splashRadius >= 0 || p.splashDamagePct >= 0 ||
		p.bonusEffect >= 0 || p.regenPerSec >= 0 || p.explodeOnDeath >= 0 ||
		p.slotEnabled >= 0;
}

void ClampPlantOverride(PlantStatOverride& p)
{
	if (p.cost >= 0) p.cost = std::clamp<int64_t>(p.cost, 0, MAX_PLANT_COST);
	if (p.refreshTime >= 0) p.refreshTime = std::clamp(p.refreshTime, 0, 3000000);
	if (p.maxHealth >= 0) p.maxHealth = std::clamp<int64_t>(p.maxHealth, 10, MAX_PLANT_HP);
	if (p.damageMult >= 0.0) p.damageMult = SafeClampD(p.damageMult, 0.1, 100000000.0, 1.0);
	if (p.fireRateMult >= 0.0) p.fireRateMult = SafeClampD(p.fireRateMult, 0.1, 100000.0, 1.0);
	if (p.attackIntervalSec >= 0.0)
		p.attackIntervalSec = (p.attackIntervalSec > 0.00001) ? SafeClampD(p.attackIntervalSec, 0.0001, 500.0, 0.0) : 0.0;

	if (p.fireRateScalePerShot >= 0.0) p.fireRateScalePerShot = SafeClampD(p.fireRateScalePerShot, 1.0, 1000.0, 1.0);
	if (p.fireRateAddPerShot >= 0.0) p.fireRateAddPerShot = SafeClampD(p.fireRateAddPerShot, 0.0, 100000.0, 0.0);
	if (p.maxFireRateMult >= 0.0) p.maxFireRateMult = SafeClampD(p.maxFireRateMult, 1.0, 1000000.0, 100.0);
	if (p.damageScalePerShot >= 0.0) p.damageScalePerShot = SafeClampD(p.damageScalePerShot, 1.0, 1000.0, 1.0);
	if (p.damageAddPerShot >= 0.0) p.damageAddPerShot = SafeClampD(p.damageAddPerShot, 0.0, 1000000000.0, 0.0);
	if (p.maxDamageMult >= 0.0) p.maxDamageMult = SafeClampD(p.maxDamageMult, 1.0, 100000000000.0, 500.0);
	if (p.growthTriggerMode >= 0) p.growthTriggerMode = std::clamp(p.growthTriggerMode, 0, 3);
	if (p.growthFormulaMode >= 0) p.growthFormulaMode = std::clamp(p.growthFormulaMode, 0, 2);
	if (p.fireRateBasePctPerStack >= 0.0) p.fireRateBasePctPerStack = SafeClampD(p.fireRateBasePctPerStack, 0.0, 1000000.0, 0.0);
	if (p.damageBasePctPerStack >= 0.0) p.damageBasePctPerStack = SafeClampD(p.damageBasePctPerStack, 0.0, 100000000.0, 0.0);
	if (p.fireRateRefValue >= 0.0) p.fireRateRefValue = SafeClampD(p.fireRateRefValue, 0.01, 10000000.0, 1.0);
	if (p.fireRateRefPctPerStack >= 0.0) p.fireRateRefPctPerStack = SafeClampD(p.fireRateRefPctPerStack, 0.0, 1000000.0, 0.0);
	if (p.damageRefValue >= 0.0) p.damageRefValue = SafeClampD(p.damageRefValue, 0.01, 100000000000.0, 1.0);
	if (p.damageRefPctPerStack >= 0.0) p.damageRefPctPerStack = SafeClampD(p.damageRefPctPerStack, 0.0, 100000000.0, 0.0);
	if (p.growthCooldownSec >= 0.0) p.growthCooldownSec = SafeClampD(p.growthCooldownSec, 0.0, 3000.0, 0.0);
	if (p.shotsPerStack > 0) p.shotsPerStack = std::clamp(p.shotsPerStack, 1, 10000);

	if (p.critChancePct >= 0) p.critChancePct = std::clamp(p.critChancePct, 0, 100);
	if (p.critDamageMult >= 0.0) p.critDamageMult = SafeClampD(p.critDamageMult, 1.5, 100000.0, 2.0);
	if (p.multishotCount > 0) p.multishotCount = std::clamp(p.multishotCount, 1, 1000);
	if (p.pierceCount >= 0) p.pierceCount = std::clamp(p.pierceCount, 0, INFINITE_PIERCE_SENTINEL);
	if (p.splashRadius >= 0) p.splashRadius = std::clamp(p.splashRadius, 0, 20000);
	if (p.splashDamagePct >= 0) p.splashDamagePct = std::clamp(p.splashDamagePct, 0, 10000);
	if (p.bonusEffect >= 0) p.bonusEffect = std::clamp(p.bonusEffect, 0, 5);
	if (p.regenPerSec >= 0) p.regenPerSec = std::clamp<int64_t>(p.regenPerSec, 0, MAX_PLANT_REGEN);
	if (p.explodeOnDeath >= 0) p.explodeOnDeath = std::clamp(p.explodeOnDeath, 0, 1);
	if (p.slotEnabled >= 0) p.slotEnabled = std::clamp(p.slotEnabled, 0, 1);
}

void ClampConfig(CustomGameplayConfig& c)
{
	c.displayScaleMode = std::clamp(c.displayScaleMode, 0, 3);
	c.stretchFullscreen = (c.displayScaleMode == 3);
	c.renderSharpness = std::clamp(c.renderSharpness, 0, 3);
	if (c.targetFps != 0)
		c.targetFps = std::clamp(c.targetFps, 30, 1000);
	c.vsyncMode = std::clamp(c.vsyncMode, 0, 2);
	c.gameplayMode = std::clamp(c.gameplayMode, 0, 4);
	if (c.initialSun != -1)
		c.initialSun = std::clamp<int64_t>(c.initialSun, 0, MAX_SUN_VALUE);
	c.sunCap = std::clamp<int64_t>(c.sunCap, 9990, MAX_SUN_VALUE);
	c.gameSpeed = SafeClampD(c.gameSpeed, 0.1, 500.0, 1.0);
	c.cooldownMult = SafeClampD(c.cooldownMult, 0.001, 300.0, 1.0);
	c.sunDropIntervalMult = SafeClampD(c.sunDropIntervalMult, 0.01, 300.0, 1.0);
	c.sunValuePercent = std::clamp<int64_t>(c.sunValuePercent, 10, 1000000);
	if (c.seedSlotsOverride != 0)
		c.seedSlotsOverride = std::clamp(c.seedSlotsOverride, 6, 10);

	if (c.exactWaveCount != 0)
		c.exactWaveCount = std::clamp(c.exactWaveCount, 1, MAX_CUSTOM_WAVES);
	c.waveCountMult = SafeClampD(c.waveCountMult, 0.2, 500.0, 1.0);
	c.waveDensityMult = SafeClampD(c.waveDensityMult, 0.2, 1000.0, 1.0);
	c.firstWaveDelayMult = SafeClampD(c.firstWaveDelayMult, 0.01, 300.0, 1.0);
	c.waveIntervalMult = SafeClampD(c.waveIntervalMult, 0.01, 300.0, 1.0);
	c.zombieSpawnPoolMode = std::clamp(c.zombieSpawnPoolMode, 0, 5);
	if (c.customMapBackground < -1 || c.customMapBackground > 5)
		c.customMapBackground = -1;
	c.customSpawnRowMask = std::clamp(c.customSpawnRowMask, 0, 63);

	c.plantCostMult = SafeClampD(c.plantCostMult, 0.0, 500.0, 1.0);
	c.plantHpMult = SafeClampD(c.plantHpMult, 0.1, 100000000.0, 1.0);
	c.plantDamageMult = SafeClampD(c.plantDamageMult, 0.1, 100000000.0, 1.0);
	c.plantFireRateMult = SafeClampD(c.plantFireRateMult, 0.1, 100000.0, 1.0);
	c.plantAttackIntervalSec = (c.plantAttackIntervalSec > 0.00001)
		? SafeClampD(c.plantAttackIntervalSec, 0.0001, 500.0, 0.0)
		: 0.0;

	c.plantFireRateScalePerShot = SafeClampD(c.plantFireRateScalePerShot, 1.0, 1000.0, 1.0);
	c.plantFireRateAddPerShot = SafeClampD(c.plantFireRateAddPerShot, 0.0, 100000.0, 0.0);
	c.plantMaxFireRateMult = SafeClampD(c.plantMaxFireRateMult, 1.0, 1000000.0, 100.0);
	c.plantDamageScalePerShot = SafeClampD(c.plantDamageScalePerShot, 1.0, 1000.0, 1.0);
	c.plantDamageAddPerShot = SafeClampD(c.plantDamageAddPerShot, 0.0, 1000000000.0, 0.0);
	c.plantMaxDamageMult = SafeClampD(c.plantMaxDamageMult, 1.0, 100000000000.0, 500.0);
	c.plantGrowthTriggerMode = std::clamp(c.plantGrowthTriggerMode, 0, 3);
	c.plantGrowthFormulaMode = std::clamp(c.plantGrowthFormulaMode, 0, 2);
	c.plantFireRateBasePctPerStack = SafeClampD(c.plantFireRateBasePctPerStack, 0.0, 1000000.0, 0.0);
	c.plantDamageBasePctPerStack = SafeClampD(c.plantDamageBasePctPerStack, 0.0, 100000000.0, 0.0);
	c.plantFireRateRefValue = SafeClampD(c.plantFireRateRefValue, 0.01, 10000000.0, 1.0);
	c.plantFireRateRefPctPerStack = SafeClampD(c.plantFireRateRefPctPerStack, 0.0, 1000000.0, 0.0);
	c.plantDamageRefValue = SafeClampD(c.plantDamageRefValue, 0.01, 100000000000.0, 1.0);
	c.plantDamageRefPctPerStack = SafeClampD(c.plantDamageRefPctPerStack, 0.0, 100000000.0, 0.0);
	c.plantGrowthCooldownSec = SafeClampD(c.plantGrowthCooldownSec, 0.0, 3000.0, 0.0);
	c.plantShotsPerStack = std::clamp(c.plantShotsPerStack, 1, 10000);
	c.plantCritChancePct = std::clamp(c.plantCritChancePct, 0, 100);
	c.plantCritDamageMult = SafeClampD(c.plantCritDamageMult, 1.5, 100000.0, 2.0);
	c.plantMultishotCount = std::clamp(c.plantMultishotCount, 1, 1000);
	c.plantPierceCount = std::clamp(c.plantPierceCount, 0, INFINITE_PIERCE_SENTINEL);
	c.plantSplashRadius = std::clamp(c.plantSplashRadius, 0, 20000);
	c.plantSplashDamagePct = std::clamp(c.plantSplashDamagePct, 0, 10000);
	c.plantBonusEffect = std::clamp(c.plantBonusEffect, 0, 5);
	c.plantRegenPerSec = std::clamp<int64_t>(c.plantRegenPerSec, 0, MAX_PLANT_REGEN);

	c.zombieHpMult = SafeClampD(c.zombieHpMult, 0.1, 500000000.0, 1.0);
	c.zombieSpeedMult = SafeClampD(c.zombieSpeedMult, 0.1, 600.0, 1.0);
	c.zombieDamageMult = SafeClampD(c.zombieDamageMult, 0.1, 1000000000.0, 1.0);

	ClampPlantOverride(c.globalPlantSlot2);
	for (int i = 0; i < CustomGameplayConfig::MAX_PLANT_TYPES; ++i)
	{
		ClampPlantOverride(c.plants[i]);
		ClampPlantOverride(c.plantsSlot2[i]);
	}
	for (int i = 0; i < CustomGameplayConfig::MAX_ZOMBIE_TYPES; ++i)
	{
		auto& z = c.zombies[i];
		if (z.bodyHealth >= 0) z.bodyHealth = std::clamp<int64_t>(z.bodyHealth, 10, MAX_ZOMBIE_HP);
		if (z.hpMult >= 0.0) z.hpMult = SafeClampD(z.hpMult, 0.1, 500000000.0, 1.0);
		if (z.speedMult >= 0.0) z.speedMult = SafeClampD(z.speedMult, 0.1, 600.0, 1.0);
		if (z.damageMult >= 0.0) z.damageMult = SafeClampD(z.damageMult, 0.1, 1000000000.0, 1.0);
	}
}

bool ParsePlantOverrideObj(MiniJsonParser& p, PlantStatOverride& out)
{
	if (!p.Consume('{')) return false;
	if (p.Consume('}')) return true;
	while (true)
	{
		std::string k;
		if (!p.ParseString(k) || !p.Consume(':')) return false;
		double num = 0.0;
		bool bVal = false;
		if (k == "cost" && p.ParseNumber(num)) out.cost = SafeRoundI64(num, -1, MAX_PLANT_COST);
		else if (k == "refreshTime" && p.ParseNumber(num)) out.refreshTime = SafeRoundI32(num, -1, 3000000);
		else if (k == "maxHealth" && p.ParseNumber(num)) out.maxHealth = SafeRoundI64(num, -1, MAX_PLANT_HP);
		else if (k == "damageMult" && p.ParseNumber(num)) out.damageMult = num;
		else if (k == "fireRateMult" && p.ParseNumber(num)) out.fireRateMult = num;
		else if (k == "attackIntervalSec" && p.ParseNumber(num)) out.attackIntervalSec = num;
		else if (k == "fireRateScalePerShot" && p.ParseNumber(num)) out.fireRateScalePerShot = num;
		else if (k == "fireRateAddPerShot" && p.ParseNumber(num)) out.fireRateAddPerShot = num;
		else if (k == "maxFireRateMult" && p.ParseNumber(num)) out.maxFireRateMult = num;
		else if (k == "damageScalePerShot" && p.ParseNumber(num)) out.damageScalePerShot = num;
		else if (k == "damageAddPerShot" && p.ParseNumber(num)) out.damageAddPerShot = num;
		else if (k == "maxDamageMult" && p.ParseNumber(num)) out.maxDamageMult = num;
		else if (k == "growthTriggerMode" && p.ParseNumber(num)) out.growthTriggerMode = SafeRoundI32(num, -1, 3);
		else if (k == "growthFormulaMode" && p.ParseNumber(num)) out.growthFormulaMode = SafeRoundI32(num, -1, 2);
		else if (k == "fireRateBasePctPerStack" && p.ParseNumber(num)) out.fireRateBasePctPerStack = num;
		else if (k == "damageBasePctPerStack" && p.ParseNumber(num)) out.damageBasePctPerStack = num;
		else if (k == "fireRateRefValue" && p.ParseNumber(num)) out.fireRateRefValue = num;
		else if (k == "fireRateRefPctPerStack" && p.ParseNumber(num)) out.fireRateRefPctPerStack = num;
		else if (k == "damageRefValue" && p.ParseNumber(num)) out.damageRefValue = num;
		else if (k == "damageRefPctPerStack" && p.ParseNumber(num)) out.damageRefPctPerStack = num;
		else if (k == "growthCooldownSec" && p.ParseNumber(num)) out.growthCooldownSec = num;
		else if (k == "shotsPerStack" && p.ParseNumber(num)) out.shotsPerStack = SafeRoundI32(num, 0, 10000);
		else if (k == "critChancePct" && p.ParseNumber(num)) out.critChancePct = SafeRoundI32(num, -1, 100);
		else if (k == "critDamageMult" && p.ParseNumber(num)) out.critDamageMult = num;
		else if (k == "multishotCount" && p.ParseNumber(num)) out.multishotCount = SafeRoundI32(num, 0, 1000);
		else if (k == "pierceCount" && p.ParseNumber(num)) out.pierceCount = SafeRoundI32(num, -1, INFINITE_PIERCE_SENTINEL);
		else if (k == "splashRadius" && p.ParseNumber(num)) out.splashRadius = SafeRoundI32(num, -1, 20000);
		else if (k == "splashDamagePct" && p.ParseNumber(num)) out.splashDamagePct = SafeRoundI32(num, -1, 10000);
		else if (k == "bonusEffect" && p.ParseNumber(num)) out.bonusEffect = SafeRoundI32(num, -1, 5);
		else if (k == "regenPerSec" && p.ParseNumber(num)) out.regenPerSec = SafeRoundI64(num, -1, MAX_PLANT_REGEN);
		else if (k == "explodeOnDeath")
		{
			if (p.ParseBool(bVal)) out.explodeOnDeath = bVal ? 1 : 0;
			else if (p.ParseNumber(num)) out.explodeOnDeath = SafeRoundI32(num, -1, 1);
			else if (!p.SkipValue()) return false;
		}
		else if (k == "slotEnabled")
		{
			if (p.ParseBool(bVal)) out.slotEnabled = bVal ? 1 : 0;
			else if (p.ParseNumber(num)) out.slotEnabled = SafeRoundI32(num, -1, 1);
			else if (!p.SkipValue()) return false;
		}
		else if (!p.SkipValue()) return false;

		if (p.Consume('}')) return true;
		if (!p.Consume(',')) return false;
	}
}

bool ParseZombieOverrideObj(MiniJsonParser& p, ZombieStatOverride& out)
{
	if (!p.Consume('{')) return false;
	if (p.Consume('}')) return true;
	while (true)
	{
		std::string k;
		if (!p.ParseString(k) || !p.Consume(':')) return false;
		double num = 0.0;
		if (k == "bodyHealth" && p.ParseNumber(num)) out.bodyHealth = SafeRoundI64(num, -1, MAX_ZOMBIE_HP);
		else if (k == "hpMult" && p.ParseNumber(num)) out.hpMult = num;
		else if (k == "speedMult" && p.ParseNumber(num)) out.speedMult = num;
		else if (k == "damageMult" && p.ParseNumber(num)) out.damageMult = num;
		else if (!p.SkipValue()) return false;

		if (p.Consume('}')) return true;
		if (!p.Consume(',')) return false;
	}
}

bool ParseConfigJson(const std::string& jsonStr, CustomGameplayConfig& out)
{
	CustomGameplayConfig parsed; // defaults
	MiniJsonParser p(jsonStr);
	if (!p.Consume('{'))
		return false;
	if (p.Consume('}'))
	{
		out = parsed;
		return true;
	}

	bool hasDisplayScaleModeKey = false;
	bool hasStretchFullscreenKey = false;
	bool legacyStretchVal = true;

	while (true)
	{
		std::string key;
		if (!p.ParseString(key) || !p.Consume(':'))
			return false;

		bool bVal = false;
		double dVal = 0.0;

		if (key == "enabled" && p.ParseBool(bVal)) parsed.enabled = bVal;
		else if (key == "stretchFullscreen" && p.ParseBool(bVal)) { parsed.stretchFullscreen = bVal; hasStretchFullscreenKey = true; legacyStretchVal = bVal; }
		else if (key == "displayScaleMode" && p.ParseNumber(dVal)) { parsed.displayScaleMode = SafeRoundI32(dVal, 0, 3); hasDisplayScaleModeKey = true; }
		else if (key == "renderBackend" && p.ParseNumber(dVal)) parsed.renderBackend = SafeRoundI32(dVal, 0, 1);
		else if (key == "renderSharpness" && p.ParseNumber(dVal)) parsed.renderSharpness = SafeRoundI32(dVal, 0, 3);
		else if (key == "targetFps" && p.ParseNumber(dVal)) parsed.targetFps = SafeRoundI32(dVal, 0, 1000);
		else if (key == "vsyncMode" && p.ParseNumber(dVal)) parsed.vsyncMode = SafeRoundI32(dVal, 0, 2);
		else if (key == "renderInterpolation" && p.ParseBool(bVal)) parsed.renderInterpolation = bVal;
		else if (key == "showFpsOverlay" && p.ParseBool(bVal)) parsed.showFpsOverlay = bVal;
		else if (key == "gameplayMode" && p.ParseNumber(dVal)) parsed.gameplayMode = SafeRoundI32(dVal, 0, 4);
		else if (key == "initialSun" && p.ParseNumber(dVal)) parsed.initialSun = SafeRoundI64(dVal, -1, MAX_SUN_VALUE);
		else if (key == "unlimitedSun" && p.ParseBool(bVal)) parsed.unlimitedSun = bVal;
		else if (key == "sunCap" && p.ParseNumber(dVal)) parsed.sunCap = SafeRoundI64(dVal, 9990, MAX_SUN_VALUE);
		else if (key == "gameSpeed" && p.ParseNumber(dVal)) parsed.gameSpeed = dVal;
		else if (key == "autoCollectSun" && p.ParseBool(bVal)) parsed.autoCollectSun = bVal;
		else if (key == "noCooldown" && p.ParseBool(bVal)) parsed.noCooldown = bVal;
		else if (key == "cooldownMult" && p.ParseNumber(dVal)) parsed.cooldownMult = dVal;
		else if (key == "sunDropIntervalMult" && p.ParseNumber(dVal)) parsed.sunDropIntervalMult = dVal;
		else if (key == "sunValuePercent" && p.ParseNumber(dVal)) parsed.sunValuePercent = SafeRoundI64(dVal, 10, 1000000);
		else if (key == "seedSlotsOverride" && p.ParseNumber(dVal)) parsed.seedSlotsOverride = SafeRoundI32(dVal, 0, 10);

		else if (key == "exactWaveCount" && p.ParseNumber(dVal)) parsed.exactWaveCount = SafeRoundI32(dVal, 0, MAX_CUSTOM_WAVES);
		else if (key == "waveDensityMult" && p.ParseNumber(dVal)) parsed.waveDensityMult = dVal;
		else if (key == "waveCountMult" && p.ParseNumber(dVal)) parsed.waveCountMult = dVal;
		else if (key == "firstWaveDelayMult" && p.ParseNumber(dVal)) parsed.firstWaveDelayMult = dVal;
		else if (key == "waveIntervalMult" && p.ParseNumber(dVal)) parsed.waveIntervalMult = dVal;
		else if (key == "zombieSpawnPoolMode" && p.ParseNumber(dVal)) parsed.zombieSpawnPoolMode = SafeRoundI32(dVal, 0, 5);
		else if (key == "customZombieTypes")
		{
			if (!p.Consume('[')) return false;
			parsed.customZombieMask = 0;
			if (!p.Consume(']'))
			{
				while (true)
				{
					double zId = 0.0;
					if (!p.ParseNumber(zId)) return false;
					int idx = SafeRoundI32(zId, -1, CustomGameplayConfig::MAX_ZOMBIE_TYPES);
					if (idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
						parsed.customZombieMask |= (1ULL << idx);
					if (p.Consume(']')) break;
					if (!p.Consume(',')) return false;
				}
			}
		}
		else if (key == "customMapBackground" && p.ParseNumber(dVal)) parsed.customMapBackground = SafeRoundI32(dVal, -1, 5);
		else if (key == "customSpawnRowMask" && p.ParseNumber(dVal)) parsed.customSpawnRowMask = SafeRoundI32(dVal, 0, 63);
		else if (key == "rowZombieTypes")
		{
			if (!p.Consume('{')) return false;
			for (int r = 0; r < CustomGameplayConfig::MAX_SPAWN_ROWS; ++r)
				parsed.rowZombieMasks[r] = 0;
			if (!p.Consume('}'))
			{
				while (true)
				{
					std::string rowKey;
					if (!p.ParseString(rowKey) || !p.Consume(':')) return false;
					int rIdx = std::atoi(rowKey.c_str());
					if (!p.Consume('[')) return false;
					uint64_t mask = 0;
					if (!p.Consume(']'))
					{
						while (true)
						{
							double zId = 0.0;
							if (!p.ParseNumber(zId)) return false;
							int zi = SafeRoundI32(zId, -1, CustomGameplayConfig::MAX_ZOMBIE_TYPES);
							if (zi >= 0 && zi < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
								mask |= (1ULL << zi);
							if (p.Consume(']')) break;
							if (!p.Consume(',')) return false;
						}
					}
					if (rIdx >= 0 && rIdx < CustomGameplayConfig::MAX_SPAWN_ROWS)
						parsed.rowZombieMasks[rIdx] = mask;
					if (p.Consume('}')) break;
					if (!p.Consume(',')) return false;
				}
			}
		}
		else if (key == "pauseZombieSpawning" && p.ParseBool(bVal)) parsed.pauseZombieSpawning = bVal;
		else if (key == "showPlantStackHud" && p.ParseBool(bVal)) parsed.showPlantStackHud = bVal;
		else if (key == "freePlantAnywhere" && p.ParseBool(bVal)) parsed.freePlantAnywhere = bVal;
		else if (key == "disableFog" && p.ParseBool(bVal)) parsed.disableFog = bVal;
		else if (key == "disableGraves" && p.ParseBool(bVal)) parsed.disableGraves = bVal;
		else if (key == "infiniteMowers" && p.ParseBool(bVal)) parsed.infiniteMowers = bVal;

		else if (key == "plantCostMult" && p.ParseNumber(dVal)) parsed.plantCostMult = dVal;
		else if (key == "plantHpMult" && p.ParseNumber(dVal)) parsed.plantHpMult = dVal;
		else if (key == "plantDamageMult" && p.ParseNumber(dVal)) parsed.plantDamageMult = dVal;
		else if (key == "plantFireRateMult" && p.ParseNumber(dVal)) parsed.plantFireRateMult = dVal;
		else if (key == "plantAttackIntervalSec" && p.ParseNumber(dVal)) parsed.plantAttackIntervalSec = dVal;

		else if (key == "plantFireRateScalePerShot" && p.ParseNumber(dVal)) parsed.plantFireRateScalePerShot = dVal;
		else if (key == "plantFireRateAddPerShot" && p.ParseNumber(dVal)) parsed.plantFireRateAddPerShot = dVal;
		else if (key == "plantMaxFireRateMult" && p.ParseNumber(dVal)) parsed.plantMaxFireRateMult = dVal;
		else if (key == "plantDamageScalePerShot" && p.ParseNumber(dVal)) parsed.plantDamageScalePerShot = dVal;
		else if (key == "plantDamageAddPerShot" && p.ParseNumber(dVal)) parsed.plantDamageAddPerShot = dVal;
		else if (key == "plantMaxDamageMult" && p.ParseNumber(dVal)) parsed.plantMaxDamageMult = dVal;
		else if (key == "plantGrowthTriggerMode" && p.ParseNumber(dVal)) parsed.plantGrowthTriggerMode = SafeRoundI32(dVal, 0, 3);
		else if (key == "plantGrowthFormulaMode" && p.ParseNumber(dVal)) parsed.plantGrowthFormulaMode = SafeRoundI32(dVal, 0, 2);
		else if (key == "plantFireRateBasePctPerStack" && p.ParseNumber(dVal)) parsed.plantFireRateBasePctPerStack = dVal;
		else if (key == "plantDamageBasePctPerStack" && p.ParseNumber(dVal)) parsed.plantDamageBasePctPerStack = dVal;
		else if (key == "plantFireRateRefValue" && p.ParseNumber(dVal)) parsed.plantFireRateRefValue = dVal;
		else if (key == "plantFireRateRefPctPerStack" && p.ParseNumber(dVal)) parsed.plantFireRateRefPctPerStack = dVal;
		else if (key == "plantDamageRefValue" && p.ParseNumber(dVal)) parsed.plantDamageRefValue = dVal;
		else if (key == "plantDamageRefPctPerStack" && p.ParseNumber(dVal)) parsed.plantDamageRefPctPerStack = dVal;
		else if (key == "plantGrowthCooldownSec" && p.ParseNumber(dVal)) parsed.plantGrowthCooldownSec = dVal;
		else if (key == "plantShotsPerStack" && p.ParseNumber(dVal)) parsed.plantShotsPerStack = SafeRoundI32(dVal, 1, 10000);
		else if (key == "plantCritChancePct" && p.ParseNumber(dVal)) parsed.plantCritChancePct = SafeRoundI32(dVal, 0, 100);
		else if (key == "plantCritDamageMult" && p.ParseNumber(dVal)) parsed.plantCritDamageMult = dVal;
		else if (key == "plantMultishotCount" && p.ParseNumber(dVal)) parsed.plantMultishotCount = SafeRoundI32(dVal, 1, 1000);
		else if (key == "plantPierceCount" && p.ParseNumber(dVal)) parsed.plantPierceCount = SafeRoundI32(dVal, 0, INFINITE_PIERCE_SENTINEL);
		else if (key == "plantSplashRadius" && p.ParseNumber(dVal)) parsed.plantSplashRadius = SafeRoundI32(dVal, 0, 20000);
		else if (key == "plantSplashDamagePct" && p.ParseNumber(dVal)) parsed.plantSplashDamagePct = SafeRoundI32(dVal, 0, 10000);
		else if (key == "plantBonusEffect" && p.ParseNumber(dVal)) parsed.plantBonusEffect = SafeRoundI32(dVal, 0, 5);
		else if (key == "plantRegenPerSec" && p.ParseNumber(dVal)) parsed.plantRegenPerSec = SafeRoundI64(dVal, 0, MAX_PLANT_REGEN);
		else if (key == "plantExplodeOnDeath" && p.ParseBool(bVal)) parsed.plantExplodeOnDeath = bVal;

		else if (key == "zombieHpMult" && p.ParseNumber(dVal)) parsed.zombieHpMult = dVal;
		else if (key == "zombieSpeedMult" && p.ParseNumber(dVal)) parsed.zombieSpeedMult = dVal;
		else if (key == "zombieDamageMult" && p.ParseNumber(dVal)) parsed.zombieDamageMult = dVal;
		else if (key == "plantSlot2Enabled" && p.ParseBool(bVal)) parsed.plantSlot2Enabled = bVal;
		else if (key == "globalPlantSlot2")
		{
			PlantStatOverride ov;
			if (!ParsePlantOverrideObj(p, ov)) return false;
			parsed.globalPlantSlot2 = ov;
		}
		else if (key == "plants")
		{
			if (!p.Consume('{')) return false;
			if (!p.Consume('}'))
			{
				while (true)
				{
					std::string idKey;
					if (!p.ParseString(idKey) || !p.Consume(':')) return false;
					int idx = std::atoi(idKey.c_str());
					PlantStatOverride ov;
					if (!ParsePlantOverrideObj(p, ov)) return false;
					if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES)
						parsed.plants[idx] = ov;
					if (p.Consume('}')) break;
					if (!p.Consume(',')) return false;
				}
			}
		}
		else if (key == "plantsSlot2")
		{
			if (!p.Consume('{')) return false;
			if (!p.Consume('}'))
			{
				while (true)
				{
					std::string idKey;
					if (!p.ParseString(idKey) || !p.Consume(':')) return false;
					int idx = std::atoi(idKey.c_str());
					PlantStatOverride ov;
					if (!ParsePlantOverrideObj(p, ov)) return false;
					if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES)
						parsed.plantsSlot2[idx] = ov;
					if (p.Consume('}')) break;
					if (!p.Consume(',')) return false;
				}
			}
		}
		else if (key == "zombies")
		{
			if (!p.Consume('{')) return false;
			if (!p.Consume('}'))
			{
				while (true)
				{
					std::string idKey;
					if (!p.ParseString(idKey) || !p.Consume(':')) return false;
					int idx = std::atoi(idKey.c_str());
					ZombieStatOverride ov;
					if (!ParseZombieOverrideObj(p, ov)) return false;
					if (idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
						parsed.zombies[idx] = ov;
					if (p.Consume('}')) break;
					if (!p.Consume(',')) return false;
				}
			}
		}
		else
		{
			if (!p.SkipValue())
				return false;
		}

		if (p.Consume('}'))
			break;
		if (!p.Consume(','))
			return false;
	}

	if (!hasDisplayScaleModeKey && hasStretchFullscreenKey && !legacyStretchVal)
	{
		// Honor explicit legacy 4:3 preference; legacy stretchFullscreen=true upgrades to Smart 16:10 (0)
		parsed.displayScaleMode = 2;
	}
	ClampConfig(parsed);
	out = parsed;
	return true;
}

void WritePlantOverrideJson(std::ostringstream& os, const PlantStatOverride& p)
{
	os << "{\"cost\": " << p.cost
	   << ", \"refreshTime\": " << p.refreshTime
	   << ", \"maxHealth\": " << p.maxHealth
	   << ", \"damageMult\": " << FormatJsonDouble(p.damageMult)
	   << ", \"fireRateMult\": " << FormatJsonDouble(p.fireRateMult)
	   << ", \"attackIntervalSec\": " << FormatJsonDouble(p.attackIntervalSec)
	   << ", \"fireRateScalePerShot\": " << FormatJsonDouble(p.fireRateScalePerShot)
	   << ", \"fireRateAddPerShot\": " << FormatJsonDouble(p.fireRateAddPerShot)
	   << ", \"maxFireRateMult\": " << FormatJsonDouble(p.maxFireRateMult)
	   << ", \"damageScalePerShot\": " << FormatJsonDouble(p.damageScalePerShot)
	   << ", \"damageAddPerShot\": " << FormatJsonDouble(p.damageAddPerShot)
	   << ", \"maxDamageMult\": " << FormatJsonDouble(p.maxDamageMult)
	   << ", \"growthTriggerMode\": " << p.growthTriggerMode
	   << ", \"growthFormulaMode\": " << p.growthFormulaMode
	   << ", \"fireRateBasePctPerStack\": " << FormatJsonDouble(p.fireRateBasePctPerStack)
	   << ", \"damageBasePctPerStack\": " << FormatJsonDouble(p.damageBasePctPerStack)
	   << ", \"fireRateRefValue\": " << FormatJsonDouble(p.fireRateRefValue)
	   << ", \"fireRateRefPctPerStack\": " << FormatJsonDouble(p.fireRateRefPctPerStack)
	   << ", \"damageRefValue\": " << FormatJsonDouble(p.damageRefValue)
	   << ", \"damageRefPctPerStack\": " << FormatJsonDouble(p.damageRefPctPerStack)
	   << ", \"growthCooldownSec\": " << FormatJsonDouble(p.growthCooldownSec)
	   << ", \"shotsPerStack\": " << p.shotsPerStack
	   << ", \"critChancePct\": " << p.critChancePct
	   << ", \"critDamageMult\": " << FormatJsonDouble(p.critDamageMult)
	   << ", \"multishotCount\": " << p.multishotCount
	   << ", \"pierceCount\": " << p.pierceCount
	   << ", \"splashRadius\": " << p.splashRadius
	   << ", \"splashDamagePct\": " << p.splashDamagePct
	   << ", \"bonusEffect\": " << p.bonusEffect
	   << ", \"regenPerSec\": " << p.regenPerSec
	   << ", \"explodeOnDeath\": " << p.explodeOnDeath
	   << ", \"slotEnabled\": " << p.slotEnabled
	   << "}";
}

std::string SerializeConfigJson(const CustomGameplayConfig& c)
{
	std::ostringstream os;
	os << "{\n";
	os << "  \"enabled\": " << (c.enabled ? "true" : "false") << ",\n";
	os << "  \"stretchFullscreen\": " << (c.stretchFullscreen ? "true" : "false") << ",\n";
	os << "  \"displayScaleMode\": " << c.displayScaleMode << ",\n";
	os << "  \"renderBackend\": " << c.renderBackend << ",\n";
	os << "  \"renderSharpness\": " << c.renderSharpness << ",\n";
	os << "  \"targetFps\": " << c.targetFps << ",\n";
	os << "  \"vsyncMode\": " << c.vsyncMode << ",\n";
	os << "  \"renderInterpolation\": " << (c.renderInterpolation ? "true" : "false") << ",\n";
	os << "  \"showFpsOverlay\": " << (c.showFpsOverlay ? "true" : "false") << ",\n";
	os << "  \"gameplayMode\": " << c.gameplayMode << ",\n";
	os << "  \"initialSun\": " << c.initialSun << ",\n";
	os << "  \"unlimitedSun\": " << (c.unlimitedSun ? "true" : "false") << ",\n";
	os << "  \"sunCap\": " << c.sunCap << ",\n";
	os << "  \"gameSpeed\": " << FormatJsonDouble(c.gameSpeed) << ",\n";
	os << "  \"autoCollectSun\": " << (c.autoCollectSun ? "true" : "false") << ",\n";
	os << "  \"noCooldown\": " << (c.noCooldown ? "true" : "false") << ",\n";
	os << "  \"cooldownMult\": " << FormatJsonDouble(c.cooldownMult) << ",\n";
	os << "  \"sunDropIntervalMult\": " << FormatJsonDouble(c.sunDropIntervalMult) << ",\n";
	os << "  \"sunValuePercent\": " << c.sunValuePercent << ",\n";
	os << "  \"seedSlotsOverride\": " << c.seedSlotsOverride << ",\n";

	os << "  \"exactWaveCount\": " << c.exactWaveCount << ",\n";
	os << "  \"waveCountMult\": " << FormatJsonDouble(c.waveCountMult) << ",\n";
	os << "  \"waveDensityMult\": " << FormatJsonDouble(c.waveDensityMult) << ",\n";
	os << "  \"firstWaveDelayMult\": " << FormatJsonDouble(c.firstWaveDelayMult) << ",\n";
	os << "  \"waveIntervalMult\": " << FormatJsonDouble(c.waveIntervalMult) << ",\n";
	os << "  \"zombieSpawnPoolMode\": " << c.zombieSpawnPoolMode << ",\n";
	os << "  \"customZombieTypes\": [";
	bool firstCustomZ = true;
	for (int i = 0; i < CustomGameplayConfig::MAX_ZOMBIE_TYPES; ++i)
	{
		if (c.customZombieMask & (1ULL << i))
		{
			if (!firstCustomZ) os << ", ";
			firstCustomZ = false;
			os << i;
		}
	}
	os << "],\n";
	os << "  \"customMapBackground\": " << c.customMapBackground << ",\n";
	os << "  \"customSpawnRowMask\": " << c.customSpawnRowMask << ",\n";
	os << "  \"rowZombieTypes\": {";
	bool firstRowZ = true;
	for (int r = 0; r < CustomGameplayConfig::MAX_SPAWN_ROWS; ++r)
	{
		if (c.rowZombieMasks[r] == 0)
			continue;
		if (!firstRowZ) os << ", ";
		firstRowZ = false;
		os << "\"" << r << "\": [";
		bool firstInRow = true;
		for (int zi = 0; zi < CustomGameplayConfig::MAX_ZOMBIE_TYPES; ++zi)
		{
			if (c.rowZombieMasks[r] & (1ULL << zi))
			{
				if (!firstInRow) os << ", ";
				firstInRow = false;
				os << zi;
			}
		}
		os << "]";
	}
	os << "},\n";
	os << "  \"pauseZombieSpawning\": " << (c.pauseZombieSpawning ? "true" : "false") << ",\n";
	os << "  \"showPlantStackHud\": " << (c.showPlantStackHud ? "true" : "false") << ",\n";
	os << "  \"freePlantAnywhere\": " << (c.freePlantAnywhere ? "true" : "false") << ",\n";
	os << "  \"disableFog\": " << (c.disableFog ? "true" : "false") << ",\n";
	os << "  \"disableGraves\": " << (c.disableGraves ? "true" : "false") << ",\n";
	os << "  \"infiniteMowers\": " << (c.infiniteMowers ? "true" : "false") << ",\n";

	os << "  \"plantCostMult\": " << FormatJsonDouble(c.plantCostMult) << ",\n";
	os << "  \"plantHpMult\": " << FormatJsonDouble(c.plantHpMult) << ",\n";
	os << "  \"plantDamageMult\": " << FormatJsonDouble(c.plantDamageMult) << ",\n";
	os << "  \"plantFireRateMult\": " << FormatJsonDouble(c.plantFireRateMult) << ",\n";
	os << "  \"plantAttackIntervalSec\": " << FormatJsonDouble(c.plantAttackIntervalSec) << ",\n";

	os << "  \"plantFireRateScalePerShot\": " << FormatJsonDouble(c.plantFireRateScalePerShot) << ",\n";
	os << "  \"plantFireRateAddPerShot\": " << FormatJsonDouble(c.plantFireRateAddPerShot) << ",\n";
	os << "  \"plantMaxFireRateMult\": " << FormatJsonDouble(c.plantMaxFireRateMult) << ",\n";
	os << "  \"plantDamageScalePerShot\": " << FormatJsonDouble(c.plantDamageScalePerShot) << ",\n";
	os << "  \"plantDamageAddPerShot\": " << FormatJsonDouble(c.plantDamageAddPerShot) << ",\n";
	os << "  \"plantMaxDamageMult\": " << FormatJsonDouble(c.plantMaxDamageMult) << ",\n";
	os << "  \"plantGrowthTriggerMode\": " << c.plantGrowthTriggerMode << ",\n";
	os << "  \"plantGrowthFormulaMode\": " << c.plantGrowthFormulaMode << ",\n";
	os << "  \"plantFireRateBasePctPerStack\": " << FormatJsonDouble(c.plantFireRateBasePctPerStack) << ",\n";
	os << "  \"plantDamageBasePctPerStack\": " << FormatJsonDouble(c.plantDamageBasePctPerStack) << ",\n";
	os << "  \"plantFireRateRefValue\": " << FormatJsonDouble(c.plantFireRateRefValue) << ",\n";
	os << "  \"plantFireRateRefPctPerStack\": " << FormatJsonDouble(c.plantFireRateRefPctPerStack) << ",\n";
	os << "  \"plantDamageRefValue\": " << FormatJsonDouble(c.plantDamageRefValue) << ",\n";
	os << "  \"plantDamageRefPctPerStack\": " << FormatJsonDouble(c.plantDamageRefPctPerStack) << ",\n";
	os << "  \"plantGrowthCooldownSec\": " << FormatJsonDouble(c.plantGrowthCooldownSec) << ",\n";
	os << "  \"plantShotsPerStack\": " << c.plantShotsPerStack << ",\n";
	os << "  \"plantCritChancePct\": " << c.plantCritChancePct << ",\n";
	os << "  \"plantCritDamageMult\": " << FormatJsonDouble(c.plantCritDamageMult) << ",\n";
	os << "  \"plantMultishotCount\": " << c.plantMultishotCount << ",\n";
	os << "  \"plantPierceCount\": " << c.plantPierceCount << ",\n";
	os << "  \"plantSplashRadius\": " << c.plantSplashRadius << ",\n";
	os << "  \"plantSplashDamagePct\": " << c.plantSplashDamagePct << ",\n";
	os << "  \"plantBonusEffect\": " << c.plantBonusEffect << ",\n";
	os << "  \"plantRegenPerSec\": " << c.plantRegenPerSec << ",\n";
	os << "  \"plantExplodeOnDeath\": " << (c.plantExplodeOnDeath ? "true" : "false") << ",\n";

	os << "  \"zombieHpMult\": " << FormatJsonDouble(c.zombieHpMult) << ",\n";
	os << "  \"zombieSpeedMult\": " << FormatJsonDouble(c.zombieSpeedMult) << ",\n";
	os << "  \"zombieDamageMult\": " << FormatJsonDouble(c.zombieDamageMult) << ",\n";
	os << "  \"plantSlot2Enabled\": " << (c.plantSlot2Enabled ? "true" : "false") << ",\n";
	os << "  \"globalPlantSlot2\": ";
	if (HasPlantOverride(c.globalPlantSlot2))
		WritePlantOverrideJson(os, c.globalPlantSlot2);
	else
		os << "{}";
	os << ",\n";

	os << "  \"plants\": {";
	bool firstPlant = true;
	for (int i = 0; i < CustomGameplayConfig::MAX_PLANT_TYPES; ++i)
	{
		const auto& p = c.plants[i];
		if (!HasPlantOverride(p))
			continue;
		if (!firstPlant) os << ",";
		firstPlant = false;
		os << "\n    \"" << i << "\": ";
		WritePlantOverrideJson(os, p);
	}
	os << (firstPlant ? "},\n" : "\n  },\n");

	os << "  \"plantsSlot2\": {";
	bool firstPlant2 = true;
	for (int i = 0; i < CustomGameplayConfig::MAX_PLANT_TYPES; ++i)
	{
		const auto& p = c.plantsSlot2[i];
		if (!HasPlantOverride(p))
			continue;
		if (!firstPlant2) os << ",";
		firstPlant2 = false;
		os << "\n    \"" << i << "\": ";
		WritePlantOverrideJson(os, p);
	}
	os << (firstPlant2 ? "},\n" : "\n  },\n");

	os << "  \"zombies\": {";
	bool firstZombie = true;
	for (int i = 0; i < CustomGameplayConfig::MAX_ZOMBIE_TYPES; ++i)
	{
		const auto& z = c.zombies[i];
		if (z.bodyHealth == -1 && z.hpMult < 0.0 && z.speedMult < 0.0 && z.damageMult < 0.0)
			continue;
		if (!firstZombie) os << ",";
		firstZombie = false;
		os << "\n    \"" << i << "\": {"
		   << "\"bodyHealth\": " << z.bodyHealth
		   << ", \"hpMult\": " << FormatJsonDouble(z.hpMult)
		   << ", \"speedMult\": " << FormatJsonDouble(z.speedMult)
		   << ", \"damageMult\": " << FormatJsonDouble(z.damageMult)
		   << "}";
	}
	os << (firstZombie ? "}\n" : "\n  }\n");
	os << "}\n";
	return os.str();
}

double ComputeDynamicMultiplier(
	int32_t formulaMode,
	double baseMult,
	double scalePerShot,
	double addPerShot,
	double basePctPerStack,
	double refValue,
	double refPctPerStack,
	double maxMult,
	int32_t stackCount)
{
	double safeBase = std::max(0.1, baseMult);
	double safeMax = std::max(safeBase, maxMult);
	if (stackCount <= 0)
		return safeBase;

	switch (static_cast<PlantGrowthFormulaMode>(std::clamp(formulaMode, 0, 2)))
	{
	case PlantGrowthFormulaMode::ADD_BASE_RATIO:
	{
		// Algorithm 1: Add a fixed proportion of the ORIGINAL base value per stack (linear, no runaway compounding)
		double step = safeBase * (std::max(0.0, basePctPerStack) / 100.0);
		double result = safeBase + step * static_cast<double>(stackCount);
		return std::clamp(result, 0.1, safeMax);
	}
	case PlantGrowthFormulaMode::ADD_REF_VALUE_RATIO:
	{
		// Algorithm 2: Add a fixed proportion of a user-chosen reference value per stack
		double step = std::max(0.0, refValue) * (std::max(0.0, refPctPerStack) / 100.0);
		double result = safeBase + step * static_cast<double>(stackCount);
		return std::clamp(result, 0.1, safeMax);
	}
	case PlantGrowthFormulaMode::COMPOUND_CURRENT:
	default:
	{
		// Algorithm 0 (Classic): effective = base * (scale ^ stacks) + add * stacks
		double multPart = safeBase;
		if (scalePerShot > 1.0001)
		{
			double logTarget = std::log(std::max(safeMax + 10.0, 2.0) / std::max(safeBase, 0.01));
			double maxSteps = logTarget / std::log(scalePerShot);
			if (static_cast<double>(stackCount) > maxSteps + 2.0)
				return safeMax;
			multPart = safeBase * std::pow(scalePerShot, static_cast<double>(stackCount));
		}
		double addPart = (addPerShot > 0.0) ? (addPerShot * static_cast<double>(stackCount)) : 0.0;
		return std::clamp(multPart + addPart, 0.1, safeMax);
	}
	}
}

} // namespace

void LoadCustomConfigFromDisk(const std::string& appDataDir)
{
	std::lock_guard<std::mutex> lock(gConfigMutex);
	std::string base = appDataDir;
	if (!base.empty() && base.back() != '/' && base.back() != '\\')
		base.push_back('/');
	gConfigFilePath = base + "custom_gameplay.json";

	std::ifstream ifs(gConfigFilePath);
	if (ifs.is_open())
	{
		std::ostringstream ss;
		ss << ifs.rdbuf();
		CustomGameplayConfig loaded;
		if (ParseConfigJson(ss.str(), loaded))
		{
			gStagedConfig = loaded;
		}
	}
	gActiveConfig = gStagedConfig;
	gStagedVersion.fetch_add(1, std::memory_order_release);
	gActiveVersion = gStagedVersion.load(std::memory_order_acquire);
}

bool ApplyCustomConfigJson(const std::string& jsonStr, bool persistToDisk)
{
	CustomGameplayConfig parsed;
	if (!ParseConfigJson(jsonStr, parsed))
		return false;

	std::lock_guard<std::mutex> lock(gConfigMutex);
	bool viewportChanged = (gStagedConfig.displayScaleMode != parsed.displayScaleMode)
		|| (gStagedConfig.stretchFullscreen != parsed.stretchFullscreen);
	bool framePacingChanged = (gStagedConfig.targetFps != parsed.targetFps)
		|| (gStagedConfig.vsyncMode != parsed.vsyncMode)
		|| (gStagedConfig.renderSharpness != parsed.renderSharpness)
		|| (gStagedConfig.renderInterpolation != parsed.renderInterpolation)
		|| (gStagedConfig.showFpsOverlay != parsed.showFpsOverlay);
	gStagedConfig = parsed;
	gStagedVersion.fetch_add(1, std::memory_order_release);
	if (viewportChanged)
		gPendingViewportRefresh.store(true, std::memory_order_release);
	if (framePacingChanged)
		gPendingFramePacingRefresh.store(true, std::memory_order_release);
	// Always trigger a live board level-rules refresh so mid-game edits take effect immediately
	gPendingLevelRulesRefresh.store(true, std::memory_order_release);

	if (persistToDisk && !gConfigFilePath.empty())
	{
		std::ofstream ofs(gConfigFilePath, std::ios::trunc);
		if (ofs.is_open())
		{
			ofs << SerializeConfigJson(parsed);
		}
	}
	return true;
}

std::string ExportCustomConfigJson()
{
	std::lock_guard<std::mutex> lock(gConfigMutex);
	return SerializeConfigJson(gStagedConfig);
}

void SyncCustomConfigToGameThread()
{
	uint64_t ver = gStagedVersion.load(std::memory_order_acquire);
	if (ver != gActiveVersion)
	{
		std::lock_guard<std::mutex> lock(gConfigMutex);
		gActiveConfig = gStagedConfig;
		gActiveVersion = gStagedVersion.load(std::memory_order_relaxed);
	}
}

void RequestAddSun(int64_t amount)
{
	if (amount != 0)
		gPendingAddSun.fetch_add(amount, std::memory_order_relaxed);
}

void RequestRefreshCooldowns()
{
	gPendingRefreshCooldowns.store(true, std::memory_order_release);
}

void RequestSkipToNextWave()
{
	gPendingSkipToNextWave.store(true, std::memory_order_release);
}

void RequestKillAllZombies()
{
	gPendingKillAllZombies.store(true, std::memory_order_release);
}

void RequestClearZombiesInRow(int32_t row)
{
	if (row < 0)
		gPendingClearZombiesRow.store(-1, std::memory_order_release);
	else
		gPendingClearZombiesRow.store(std::clamp(row, 0, CustomGameplayConfig::MAX_SPAWN_ROWS - 1), std::memory_order_release);
}

void RequestSpawnZombies(int32_t row, int32_t zombieType, int32_t count)
{
	PendingZombieSpawn req;
	req.row = (row < 0) ? -1 : std::clamp(row, 0, CustomGameplayConfig::MAX_SPAWN_ROWS - 1);
	req.zombieType = std::clamp(zombieType, 0, CustomGameplayConfig::MAX_ZOMBIE_TYPES - 1);
	req.count = std::clamp(count, 1, 10000);
	std::lock_guard<std::mutex> lock(gConfigMutex);
	if (gPendingZombieSpawns.size() < 64)
		gPendingZombieSpawns.push_back(req);
}

void RequestSetPauseZombieSpawning(bool paused)
{
	std::lock_guard<std::mutex> lock(gConfigMutex);
	gStagedConfig.pauseZombieSpawning = paused;
	gStagedVersion.fetch_add(1, std::memory_order_release);
	if (!gConfigFilePath.empty())
	{
		std::ofstream ofs(gConfigFilePath, std::ios::trunc);
		if (ofs.is_open())
		{
			ofs << SerializeConfigJson(gStagedConfig);
		}
	}
}

void RequestHealAllPlants()
{
	gPendingHealAllPlants.store(true, std::memory_order_release);
}

void RequestRestartLevel()
{
	gPendingRestartLevel.store(true, std::memory_order_release);
}

int64_t ConsumePendingAddSun()
{
	return gPendingAddSun.exchange(0, std::memory_order_acq_rel);
}

bool ConsumePendingRefreshCooldowns()
{
	return gPendingRefreshCooldowns.exchange(false, std::memory_order_acq_rel);
}

bool ConsumePendingSkipToNextWave()
{
	return gPendingSkipToNextWave.exchange(false, std::memory_order_acq_rel);
}

bool ConsumePendingKillAllZombies()
{
	return gPendingKillAllZombies.exchange(false, std::memory_order_acq_rel);
}

int32_t ConsumePendingClearZombiesRow()
{
	return gPendingClearZombiesRow.exchange(-2, std::memory_order_acq_rel);
}

std::vector<PendingZombieSpawn> ConsumePendingZombieSpawns()
{
	std::lock_guard<std::mutex> lock(gConfigMutex);
	std::vector<PendingZombieSpawn> out;
	out.swap(gPendingZombieSpawns);
	return out;
}

bool ConsumePendingHealAllPlants()
{
	return gPendingHealAllPlants.exchange(false, std::memory_order_acq_rel);
}

bool ConsumePendingRestartLevel()
{
	return gPendingRestartLevel.exchange(false, std::memory_order_acq_rel);
}

bool ConsumePendingViewportRefresh()
{
	return gPendingViewportRefresh.exchange(false, std::memory_order_acq_rel);
}

bool ConsumePendingFramePacingRefresh()
{
	return gPendingFramePacingRefresh.exchange(false, std::memory_order_acq_rel);
}

bool ConsumePendingLevelRulesRefresh()
{
	return gPendingLevelRulesRefresh.exchange(false, std::memory_order_acq_rel);
}

const CustomGameplayConfig& GetActiveConfig()
{
	return gActiveConfig;
}

uint32_t GetActiveConfigRevision()
{
	return static_cast<uint32_t>(gActiveVersion);
}

bool IsCustomActive()
{
	return gActiveConfig.enabled;
}

bool IsStretchFullscreenEnabled()
{
	return gActiveConfig.displayScaleMode == 3;
}

int32_t GetEffectiveDisplayScaleMode()
{
	return std::clamp(gActiveConfig.displayScaleMode, 0, 3);
}

int32_t GetEffectiveRenderSharpness()
{
	return std::clamp(gActiveConfig.renderSharpness, 0, 3);
}

int32_t GetEffectiveTargetFps()
{
	if (gActiveConfig.targetFps <= 0)
		return 0;
	return std::clamp(gActiveConfig.targetFps, 30, 1000);
}

int32_t GetEffectiveVsyncMode()
{
	return std::clamp(gActiveConfig.vsyncMode, 0, 2);
}

bool IsRenderInterpolationEnabled()
{
	return gActiveConfig.renderInterpolation;
}

bool IsShowFpsOverlayEnabled()
{
	return gActiveConfig.showFpsOverlay;
}

void SetRenderInterpolationAlpha(float alpha, bool active)
{
	gRenderInterpAlpha = std::clamp(alpha, 0.0f, 1.0f);
	gRenderInterpActive = active && gActiveConfig.renderInterpolation;
}

float GetRenderInterpolationAlpha()
{
	return gRenderInterpAlpha;
}

bool IsRenderInterpolationActive()
{
	return gRenderInterpActive;
}

void SetLivePerfStats(double fps, double frameMs)
{
	gLiveFps = fps;
	gLiveFrameMs = frameMs;
}

double GetLiveFps()
{
	return gLiveFps;
}

double GetLiveFrameMs()
{
	return gLiveFrameMs;
}

CustomGameplayMode GetEffectiveGameplayMode()
{
	if (!gActiveConfig.enabled)
		return CustomGameplayMode::CLASSIC;
	return static_cast<CustomGameplayMode>(gActiveConfig.gameplayMode);
}

float GetEffectiveGameSpeed()
{
	if (!gActiveConfig.enabled)
		return 1.0f;
	double speed = gActiveConfig.gameSpeed;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY && speed < 1.5)
		speed = 1.5;
	return static_cast<float>(SafeClampD(speed, 0.1, 500.0, 1.0));
}

bool IsAutoCollectEnabled()
{
	if (!gActiveConfig.enabled)
		return false;
	return gActiveConfig.autoCollectSun || GetEffectiveGameplayMode() == CustomGameplayMode::SANDBOX_FUN;
}

bool IsNoCooldownEnabled()
{
	if (!gActiveConfig.enabled)
		return false;
	return gActiveConfig.noCooldown || GetEffectiveGameplayMode() == CustomGameplayMode::SANDBOX_FUN;
}

bool IsUnlimitedSunEnabled()
{
	if (!gActiveConfig.enabled)
		return false;
	return gActiveConfig.unlimitedSun;
}

int64_t GetEffectiveSunCap()
{
	if (!gActiveConfig.enabled)
		return 9990;
	return std::clamp<int64_t>(gActiveConfig.sunCap, 9990, MAX_SUN_VALUE);
}

bool IsFreePlantAnywhereEnabled()
{
	return gActiveConfig.enabled && gActiveConfig.freePlantAnywhere;
}

bool IsDisableFogEnabled()
{
	return gActiveConfig.enabled && gActiveConfig.disableFog;
}

bool IsDisableGravesEnabled()
{
	return gActiveConfig.enabled && gActiveConfig.disableGraves;
}

bool IsInfiniteMowersEnabled()
{
	return gActiveConfig.enabled && gActiveConfig.infiniteMowers;
}

ZombieSpawnPoolMode GetEffectiveZombieSpawnPoolMode()
{
	if (!gActiveConfig.enabled)
		return ZombieSpawnPoolMode::VANILLA;
	return static_cast<ZombieSpawnPoolMode>(std::clamp(gActiveConfig.zombieSpawnPoolMode, 0, 5));
}

uint64_t GetCustomZombieMask()
{
	return gActiveConfig.customZombieMask;
}

bool IsCustomZombieTypeSelected(ZombieType zombieType)
{
	int idx = static_cast<int>(zombieType);
	if (idx < 0 || idx >= CustomGameplayConfig::MAX_ZOMBIE_TYPES)
		return false;
	return (gActiveConfig.customZombieMask & (1ULL << idx)) != 0;
}

int32_t GetEffectiveCustomMapBackground()
{
	if (!gActiveConfig.enabled)
		return -1;
	if (gActiveConfig.customMapBackground < 0 || gActiveConfig.customMapBackground > 5)
		return -1;
	return gActiveConfig.customMapBackground;
}

int32_t GetEffectiveCustomSpawnRowMask()
{
	if (!gActiveConfig.enabled)
		return 63;
	return std::clamp(gActiveConfig.customSpawnRowMask, 0, 63);
}

bool IsCustomSpawnRowEnabled(int32_t row)
{
	if (!gActiveConfig.enabled)
		return true;
	if (row < 0 || row >= CustomGameplayConfig::MAX_SPAWN_ROWS)
		return false;
	return (gActiveConfig.customSpawnRowMask & (1 << row)) != 0;
}

bool HasAnyCustomRowZombieRule()
{
	if (!gActiveConfig.enabled)
		return false;
	for (int r = 0; r < CustomGameplayConfig::MAX_SPAWN_ROWS; ++r)
	{
		if (gActiveConfig.rowZombieMasks[r] != 0)
			return true;
	}
	return false;
}

uint64_t GetCustomRowZombieMask(int32_t row)
{
	if (!gActiveConfig.enabled || row < 0 || row >= CustomGameplayConfig::MAX_SPAWN_ROWS)
		return 0;
	return gActiveConfig.rowZombieMasks[row];
}

ZombieType PickCustomZombieForRow(int32_t row, ZombieType fallbackType)
{
	uint64_t mask = GetCustomRowZombieMask(row);
	if (mask == 0)
		return fallbackType;
	int candidates[CustomGameplayConfig::MAX_ZOMBIE_TYPES];
	int count = 0;
	for (int i = 0; i < CustomGameplayConfig::MAX_ZOMBIE_TYPES; ++i)
	{
		if (mask & (1ULL << i))
			candidates[count++] = i;
	}
	if (count <= 0)
		return fallbackType;
	thread_local std::mt19937 rowRng{std::random_device{}()};
	std::uniform_int_distribution<int> dist(0, count - 1);
	return static_cast<ZombieType>(candidates[dist(rowRng)]);
}

bool IsPauseZombieSpawningEnabled()
{
	return gActiveConfig.pauseZombieSpawning;
}

bool IsShowPlantStackHudEnabled()
{
	return gActiveConfig.enabled && gActiveConfig.showPlantStackHud;
}

double GetEffectiveWaveDensityMultiplier()
{
	if (!gActiveConfig.enabled)
		return 1.0;
	double mult = gActiveConfig.waveDensityMult;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::HARDCORE_HORDE)
		mult *= 1.5;
	else if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
		mult *= 1.25;
	return SafeClampD(mult, 0.2, 1500.0, 1.0);
}

int64_t GetEffectiveInitialSun(int64_t vanillaSun)
{
	if (!gActiveConfig.enabled)
		return vanillaSun;
	int64_t cap = GetEffectiveSunCap();
	if (gActiveConfig.initialSun >= 0)
		return std::clamp<int64_t>(gActiveConfig.initialSun, 0, cap);
	if (GetEffectiveGameplayMode() == CustomGameplayMode::SANDBOX_FUN)
		return std::min<int64_t>(cap, std::max<int64_t>(vanillaSun, 2000));
	if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
		return std::min<int64_t>(cap, std::max<int64_t>(vanillaSun, 250));
	return vanillaSun;
}

int64_t GetEffectiveSunValue(int64_t vanillaValue)
{
	if (!gActiveConfig.enabled || vanillaValue <= 0)
		return vanillaValue;
	int64_t pct = gActiveConfig.sunValuePercent;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY && pct == 100)
		pct = 150;
	return SafeRoundI64(static_cast<double>(vanillaValue) * (static_cast<double>(pct) / 100.0), 5, MAX_SUN_VALUE);
}

int32_t GetEffectiveSunDropCountdown(int32_t vanillaCountdown)
{
	if (!gActiveConfig.enabled || vanillaCountdown <= 0)
		return vanillaCountdown;
	double mult = gActiveConfig.sunDropIntervalMult;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
		mult *= 0.7;
	return SafeRoundI32(static_cast<double>(vanillaCountdown) * mult, 5, 3000000);
}

int32_t GetEffectiveSeedSlots(int32_t vanillaSlots, int32_t maxAvailable)
{
	if (!gActiveConfig.enabled)
		return vanillaSlots;
	int32_t target = gActiveConfig.seedSlotsOverride;
	if (target == 0 && GetEffectiveGameplayMode() == CustomGameplayMode::SANDBOX_FUN)
		target = 10;
	if (target >= 6)
		return std::min(std::clamp(target, 6, 10), std::max(vanillaSlots, maxAvailable));
	return vanillaSlots;
}

int32_t GetEffectiveWaveCount(int32_t vanillaWaves, int32_t maxWaves)
{
	if (!gActiveConfig.enabled || vanillaWaves <= 0)
		return vanillaWaves;
	if (gActiveConfig.exactWaveCount > 0)
		return std::clamp(gActiveConfig.exactWaveCount, 1, maxWaves);
	double mult = gActiveConfig.waveCountMult;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::HARDCORE_HORDE && mult < 1.25)
		mult = 1.25;
	return SafeRoundI32(static_cast<double>(vanillaWaves) * mult, 1, maxWaves);
}

int32_t GetEffectiveWavePoints(int32_t vanillaPoints)
{
	if (!gActiveConfig.enabled || vanillaPoints <= 0)
		return vanillaPoints;
	double mult = gActiveConfig.waveDensityMult;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::HARDCORE_HORDE)
		mult *= 1.5;
	else if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
		mult *= 1.25;
	return SafeRoundI32(static_cast<double>(vanillaPoints) * mult, 1, 100000000);
}

int32_t GetEffectiveFirstWaveCountdown(int32_t vanillaCountdown)
{
	if (!gActiveConfig.enabled || vanillaCountdown <= 0)
		return vanillaCountdown;
	return SafeRoundI32(static_cast<double>(vanillaCountdown) * gActiveConfig.firstWaveDelayMult, 10, 3000000);
}

int32_t GetEffectiveWaveIntervalCountdown(int32_t vanillaCountdown)
{
	if (!gActiveConfig.enabled || vanillaCountdown <= 0)
		return vanillaCountdown;
	return SafeRoundI32(static_cast<double>(vanillaCountdown) * gActiveConfig.waveIntervalMult, 10, 3000000);
}

int64_t GetEffectivePlantCost(SeedType seedType, int64_t vanillaCost)
{
	if (!gActiveConfig.enabled)
		return vanillaCost;
	int64_t res = vanillaCost;
	bool hasDirect = false;
	int idx = static_cast<int>(seedType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES && gActiveConfig.plants[idx].cost >= 0)
	{
		res = gActiveConfig.plants[idx].cost;
		hasDirect = true;
	}
	else if (std::abs(gActiveConfig.plantCostMult - 1.0) >= 0.0001)
	{
		int64_t raw = SafeRoundI64(static_cast<double>(vanillaCost) * gActiveConfig.plantCostMult, 0, MAX_PLANT_COST);
		res = std::clamp<int64_t>(((raw + 2) / 5) * 5, 0, MAX_PLANT_COST);
	}

	bool s2Active = false;
	GetEffectivePlantSlotStats(seedType, 1, &s2Active);
	if (s2Active)
	{
		int64_t s2Cost = -1;
		if (gActiveConfig.plantSlot2Enabled && gActiveConfig.globalPlantSlot2.cost >= 0)
			s2Cost = gActiveConfig.globalPlantSlot2.cost;
		if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES && gActiveConfig.plantsSlot2[idx].cost >= 0)
			s2Cost = gActiveConfig.plantsSlot2[idx].cost;
		if (s2Cost >= 0)
			res = hasDirect ? std::min<int64_t>(res, s2Cost) : s2Cost;
	}
	return std::clamp<int64_t>(res, 0, MAX_PLANT_COST);
}

int32_t GetEffectivePlantRefreshTime(SeedType seedType, int32_t vanillaRefresh)
{
	if (!gActiveConfig.enabled)
		return vanillaRefresh;
	if (IsNoCooldownEnabled())
		return 0;
	int32_t res = vanillaRefresh;
	bool hasDirect = false;
	int idx = static_cast<int>(seedType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES && gActiveConfig.plants[idx].refreshTime >= 0)
	{
		res = gActiveConfig.plants[idx].refreshTime;
		hasDirect = true;
	}
	else
	{
		double mult = gActiveConfig.cooldownMult;
		if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
			mult *= 0.65;
		res = SafeRoundI32(static_cast<double>(vanillaRefresh) * mult, 0, 3000000);
	}

	bool s2Active = false;
	GetEffectivePlantSlotStats(seedType, 1, &s2Active);
	if (s2Active)
	{
		int32_t s2Cd = -1;
		if (gActiveConfig.plantSlot2Enabled && gActiveConfig.globalPlantSlot2.refreshTime >= 0)
			s2Cd = gActiveConfig.globalPlantSlot2.refreshTime;
		if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES && gActiveConfig.plantsSlot2[idx].refreshTime >= 0)
			s2Cd = gActiveConfig.plantsSlot2[idx].refreshTime;
		if (s2Cd >= 0)
			res = hasDirect ? std::min(res, s2Cd) : s2Cd;
	}
	return std::max(0, res);
}

int64_t GetEffectivePlantMaxHealth(SeedType seedType, int64_t vanillaHp)
{
	if (!gActiveConfig.enabled || vanillaHp <= 0)
		return vanillaHp;
	int64_t res = vanillaHp;
	int idx = static_cast<int>(seedType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES && gActiveConfig.plants[idx].maxHealth > 0)
	{
		res = gActiveConfig.plants[idx].maxHealth;
	}
	else
	{
		res = SafeRoundI64(static_cast<double>(vanillaHp) * gActiveConfig.plantHpMult, 10, MAX_PLANT_HP);
	}

	bool s2Active = false;
	GetEffectivePlantSlotStats(seedType, 1, &s2Active);
	if (s2Active)
	{
		int64_t s2Hp = -1;
		if (gActiveConfig.plantSlot2Enabled && gActiveConfig.globalPlantSlot2.maxHealth > 0)
			s2Hp = gActiveConfig.globalPlantSlot2.maxHealth;
		if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES && gActiveConfig.plantsSlot2[idx].maxHealth > 0)
			s2Hp = gActiveConfig.plantsSlot2[idx].maxHealth;
		if (s2Hp > 0)
			res = std::max<int64_t>(res, s2Hp);
	}
	return std::clamp<int64_t>(res, 10, MAX_PLANT_HP);
}

static void ApplyPlantOverrideToEffective(EffectivePlantAdvancedStats& s, const PlantStatOverride& ov)
{
	if (ov.fireRateMult > 0.0) s.baseFireRateMult = ov.fireRateMult;
	if (ov.attackIntervalSec >= 0.0) s.attackIntervalSec = ov.attackIntervalSec;
	if (ov.fireRateScalePerShot >= 1.0) s.fireRateScalePerShot = ov.fireRateScalePerShot;
	if (ov.fireRateAddPerShot >= 0.0) s.fireRateAddPerShot = ov.fireRateAddPerShot;
	if (ov.maxFireRateMult >= 1.0) s.maxFireRateMult = ov.maxFireRateMult;

	if (ov.damageMult > 0.0) s.baseDamageMult = ov.damageMult;
	if (ov.damageScalePerShot >= 1.0) s.damageScalePerShot = ov.damageScalePerShot;
	if (ov.damageAddPerShot >= 0.0) s.damageAddPerShot = ov.damageAddPerShot;
	if (ov.maxDamageMult >= 1.0) s.maxDamageMult = ov.maxDamageMult;
	if (ov.growthTriggerMode >= 0) s.growthTriggerMode = std::clamp(ov.growthTriggerMode, 0, 3);
	if (ov.growthFormulaMode >= 0) s.growthFormulaMode = std::clamp(ov.growthFormulaMode, 0, 2);
	if (ov.fireRateBasePctPerStack >= 0.0) s.fireRateBasePctPerStack = ov.fireRateBasePctPerStack;
	if (ov.damageBasePctPerStack >= 0.0) s.damageBasePctPerStack = ov.damageBasePctPerStack;
	if (ov.fireRateRefValue >= 0.01) s.fireRateRefValue = ov.fireRateRefValue;
	if (ov.fireRateRefPctPerStack >= 0.0) s.fireRateRefPctPerStack = ov.fireRateRefPctPerStack;
	if (ov.damageRefValue >= 0.01) s.damageRefValue = ov.damageRefValue;
	if (ov.damageRefPctPerStack >= 0.0) s.damageRefPctPerStack = ov.damageRefPctPerStack;
	if (ov.growthCooldownSec >= 0.0) s.growthCooldownTicks = SafeRoundI32(ov.growthCooldownSec * 100.0, 0, 300000);
	if (ov.shotsPerStack > 0) s.shotsPerStack = std::clamp(ov.shotsPerStack, 1, 10000);

	if (ov.critChancePct >= 0) s.critChancePct = ov.critChancePct;
	if (ov.critDamageMult >= 1.5) s.critDamageMult = ov.critDamageMult;
	if (ov.multishotCount > 0) s.multishotCount = ov.multishotCount;
	if (ov.pierceCount >= 0) s.pierceCount = ov.pierceCount;
	if (ov.splashRadius >= 0) s.splashRadius = ov.splashRadius;
	if (ov.splashDamagePct >= 0) s.splashDamagePct = ov.splashDamagePct;
	if (ov.bonusEffect >= 0) s.bonusEffect = ov.bonusEffect;
	if (ov.regenPerSec >= 0) s.regenPerSec = ov.regenPerSec;
	if (ov.explodeOnDeath >= 0) s.explodeOnDeath = (ov.explodeOnDeath != 0);
}

EffectivePlantAdvancedStats GetEffectivePlantSlotStats(SeedType seedType, int32_t slotIndex, bool* outSlotActive)
{
	EffectivePlantAdvancedStats s;
	if (outSlotActive) *outSlotActive = false;
	if (!gActiveConfig.enabled)
		return s;

	int idx = static_cast<int>(seedType);
	if (slotIndex == 0)
	{
		if (outSlotActive) *outSlotActive = true;
		s.baseFireRateMult = gActiveConfig.plantFireRateMult;
		s.attackIntervalSec = gActiveConfig.plantAttackIntervalSec;
		s.fireRateScalePerShot = gActiveConfig.plantFireRateScalePerShot;
		s.fireRateAddPerShot = gActiveConfig.plantFireRateAddPerShot;
		s.maxFireRateMult = gActiveConfig.plantMaxFireRateMult;

		s.baseDamageMult = gActiveConfig.plantDamageMult;
		s.damageScalePerShot = gActiveConfig.plantDamageScalePerShot;
		s.damageAddPerShot = gActiveConfig.plantDamageAddPerShot;
		s.maxDamageMult = gActiveConfig.plantMaxDamageMult;
		s.growthTriggerMode = std::clamp(gActiveConfig.plantGrowthTriggerMode, 0, 3);
		s.growthFormulaMode = std::clamp(gActiveConfig.plantGrowthFormulaMode, 0, 2);
		s.fireRateBasePctPerStack = gActiveConfig.plantFireRateBasePctPerStack;
		s.damageBasePctPerStack = gActiveConfig.plantDamageBasePctPerStack;
		s.fireRateRefValue = gActiveConfig.plantFireRateRefValue;
		s.fireRateRefPctPerStack = gActiveConfig.plantFireRateRefPctPerStack;
		s.damageRefValue = gActiveConfig.plantDamageRefValue;
		s.damageRefPctPerStack = gActiveConfig.plantDamageRefPctPerStack;
		s.growthCooldownTicks = SafeRoundI32(gActiveConfig.plantGrowthCooldownSec * 100.0, 0, 300000);
		s.shotsPerStack = std::clamp(gActiveConfig.plantShotsPerStack, 1, 10000);

		s.critChancePct = gActiveConfig.plantCritChancePct;
		s.critDamageMult = gActiveConfig.plantCritDamageMult;
		s.multishotCount = gActiveConfig.plantMultishotCount;
		s.pierceCount = gActiveConfig.plantPierceCount;
		s.splashRadius = gActiveConfig.plantSplashRadius;
		s.splashDamagePct = gActiveConfig.plantSplashDamagePct;
		s.bonusEffect = gActiveConfig.plantBonusEffect;
		s.regenPerSec = gActiveConfig.plantRegenPerSec;
		s.explodeOnDeath = gActiveConfig.plantExplodeOnDeath;

		if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES)
		{
			ApplyPlantOverrideToEffective(s, gActiveConfig.plants[idx]);
		}
		if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
			s.baseFireRateMult *= 1.25;

		s.maxFireRateMult = std::max(s.maxFireRateMult, s.baseFireRateMult);
		s.maxDamageMult = std::max(s.maxDamageMult, s.baseDamageMult);
		return s;
	}

	// Slot 2 (secondary simultaneous plant config)
	bool active = gActiveConfig.plantSlot2Enabled;
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES)
	{
		const auto& ov2 = gActiveConfig.plantsSlot2[idx];
		if (ov2.slotEnabled == 0)
			active = false;
		else if (ov2.slotEnabled == 1)
			active = true;
		else if (HasPlantOverride(ov2))
			active = true;
	}
	if (!active)
		return s;

	if (outSlotActive) *outSlotActive = true;
	if (gActiveConfig.plantSlot2Enabled)
	{
		ApplyPlantOverrideToEffective(s, gActiveConfig.globalPlantSlot2);
	}
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES)
	{
		ApplyPlantOverrideToEffective(s, gActiveConfig.plantsSlot2[idx]);
	}
	s.slot2Active = true;
	s.maxFireRateMult = std::max(s.maxFireRateMult, s.baseFireRateMult);
	s.maxDamageMult = std::max(s.maxDamageMult, s.baseDamageMult);
	return s;
}

EffectivePlantAdvancedStats GetEffectivePlantAdvancedStats(SeedType seedType)
{
	EffectivePlantAdvancedStats s1 = GetEffectivePlantSlotStats(seedType, 0, nullptr);
	bool slot2Active = false;
	EffectivePlantAdvancedStats s2 = GetEffectivePlantSlotStats(seedType, 1, &slot2Active);
	if (!slot2Active)
		return s1;

	EffectivePlantAdvancedStats out = s1;
	out.slot2Active = true;
	out.baseFireRateMult = SafeClampD(s1.baseFireRateMult * s2.baseFireRateMult, 0.1, 1000000.0, 1.0);
	out.baseDamageMult = SafeClampD(s1.baseDamageMult * s2.baseDamageMult, 0.1, 100000000000.0, 1.0);
	out.maxFireRateMult = std::max({s1.maxFireRateMult, s2.maxFireRateMult, out.baseFireRateMult});
	out.maxDamageMult = std::max({s1.maxDamageMult, s2.maxDamageMult, out.baseDamageMult});

	if (s1.attackIntervalSec >= 0.00009 && s2.attackIntervalSec >= 0.00009)
		out.attackIntervalSec = std::min(s1.attackIntervalSec, s2.attackIntervalSec);
	else if (s2.attackIntervalSec >= 0.00009)
		out.attackIntervalSec = s2.attackIntervalSec;

	out.multishotCount = std::clamp(s1.multishotCount + std::max(0, s2.multishotCount - 1), 1, 1000);
	out.pierceCount = (s1.pierceCount >= INFINITE_PIERCE_SENTINEL || s2.pierceCount >= INFINITE_PIERCE_SENTINEL)
		? INFINITE_PIERCE_SENTINEL
		: std::min(INFINITE_PIERCE_SENTINEL - 1, s1.pierceCount + s2.pierceCount);
	out.critChancePct = std::min(100, s1.critChancePct + s2.critChancePct);
	out.critDamageMult = (s2.critChancePct > 0 || s2.critDamageMult > 2.001)
		? std::max(s1.critDamageMult, s2.critDamageMult)
		: s1.critDamageMult;
	out.splashRadius = std::max(s1.splashRadius, s2.splashRadius);
	if (s2.splashRadius > 0 && (s1.splashRadius <= 0 || s2.splashDamagePct > s1.splashDamagePct))
		out.splashDamagePct = s2.splashDamagePct;

	if (out.bonusEffect == 0)
	{
		out.bonusEffect = s2.bonusEffect;
		out.bonusEffect2 = 0;
	}
	else if (s2.bonusEffect > 0 && s2.bonusEffect != out.bonusEffect)
	{
		out.bonusEffect2 = s2.bonusEffect;
	}

	out.regenPerSec = std::min<int64_t>(MAX_PLANT_REGEN * 2, s1.regenPerSec + s2.regenPerSec);
	out.explodeOnDeath = s1.explodeOnDeath || s2.explodeOnDeath;
	return out;
}

bool HasEffectivePlantGrowth(const EffectivePlantAdvancedStats& s)
{
	switch (static_cast<PlantGrowthFormulaMode>(std::clamp(s.growthFormulaMode, 0, 2)))
	{
	case PlantGrowthFormulaMode::ADD_BASE_RATIO:
		return s.fireRateBasePctPerStack > 0.0001 || s.damageBasePctPerStack > 0.0001;
	case PlantGrowthFormulaMode::ADD_REF_VALUE_RATIO:
		return (s.fireRateRefValue > 0.0001 && s.fireRateRefPctPerStack > 0.0001) ||
			(s.damageRefValue > 0.0001 && s.damageRefPctPerStack > 0.0001);
	case PlantGrowthFormulaMode::COMPOUND_CURRENT:
	default:
		return s.fireRateScalePerShot > 1.0001 || s.fireRateAddPerShot > 0.0001 ||
			s.damageScalePerShot > 1.0001 || s.damageAddPerShot > 0.0001;
	}
}

double GetEffectivePlantFireRateMultiplier(SeedType seedType, int32_t shotCount1, int32_t shotCount2)
{
	if (!gActiveConfig.enabled)
		return 1.0;
	EffectivePlantAdvancedStats s1 = GetEffectivePlantSlotStats(seedType, 0, nullptr);
	double val1 = ComputeDynamicMultiplier(
		s1.growthFormulaMode,
		s1.baseFireRateMult,
		s1.fireRateScalePerShot,
		s1.fireRateAddPerShot,
		s1.fireRateBasePctPerStack,
		s1.fireRateRefValue,
		s1.fireRateRefPctPerStack,
		s1.maxFireRateMult,
		shotCount1);

	bool s2Active = false;
	EffectivePlantAdvancedStats s2 = GetEffectivePlantSlotStats(seedType, 1, &s2Active);
	if (!s2Active)
		return SafeClampD(val1, 0.1, 1000000.0, 1.0);

	double val2 = ComputeDynamicMultiplier(
		s2.growthFormulaMode,
		s2.baseFireRateMult,
		s2.fireRateScalePerShot,
		s2.fireRateAddPerShot,
		s2.fireRateBasePctPerStack,
		s2.fireRateRefValue,
		s2.fireRateRefPctPerStack,
		s2.maxFireRateMult,
		shotCount2);
	double maxCap = std::min(1000000.0, std::max({s1.maxFireRateMult, s2.maxFireRateMult, val1}) * std::max(1.0, val2));
	return SafeClampD(val1 * val2, 0.1, maxCap, 1.0);
}

double GetEffectivePlantAttackIntervalTicks(SeedType seedType, int32_t vanillaLaunchRate, int32_t shotCount1, bool* outIsCustomInterval, int32_t shotCount2)
{
	if (outIsCustomInterval) *outIsCustomInterval = false;
	if (!gActiveConfig.enabled)
		return static_cast<double>(std::max(1, vanillaLaunchRate));

	EffectivePlantAdvancedStats s = GetEffectivePlantAdvancedStats(seedType);
	if (s.attackIntervalSec >= 0.00009)
	{
		if (outIsCustomInterval) *outIsCustomInterval = true;
		double baseTicks = SafeClampD(s.attackIntervalSec, 0.0001, 500.0, 0.5) * 100.0;
		double curRate = GetEffectivePlantFireRateMultiplier(seedType, shotCount1, shotCount2);
		double growthRatio = std::max(1.0, curRate / std::max(0.1, s.baseFireRateMult));
		return std::max(1e-5, baseTicks / growthRatio);
	}

	double rateMult = GetEffectivePlantFireRateMultiplier(seedType, shotCount1, shotCount2);
	return std::max(1e-5, static_cast<double>(std::max(1, vanillaLaunchRate)) / std::max(0.1, rateMult));
}

double GetEffectivePlantDamageMultiplier(SeedType seedType, int32_t shotCount1, bool rollCrit, bool* outIsCrit, int32_t shotCount2)
{
	if (outIsCrit) *outIsCrit = false;
	if (!gActiveConfig.enabled)
		return 1.0;
	EffectivePlantAdvancedStats s1 = GetEffectivePlantSlotStats(seedType, 0, nullptr);
	double val = ComputeDynamicMultiplier(
		s1.growthFormulaMode,
		s1.baseDamageMult,
		s1.damageScalePerShot,
		s1.damageAddPerShot,
		s1.damageBasePctPerStack,
		s1.damageRefValue,
		s1.damageRefPctPerStack,
		s1.maxDamageMult,
		shotCount1);

	bool s2Active = false;
	EffectivePlantAdvancedStats s2 = GetEffectivePlantSlotStats(seedType, 1, &s2Active);
	if (s2Active)
	{
		double val2 = ComputeDynamicMultiplier(
			s2.growthFormulaMode,
			s2.baseDamageMult,
			s2.damageScalePerShot,
			s2.damageAddPerShot,
			s2.damageBasePctPerStack,
			s2.damageRefValue,
			s2.damageRefPctPerStack,
			s2.maxDamageMult,
			shotCount2);
		double maxCap = std::min(1000000000000.0, std::max({s1.maxDamageMult, s2.maxDamageMult, val}) * std::max(1.0, val2));
		val = SafeClampD(val * val2, 0.1, maxCap, 1.0);
	}

	EffectivePlantAdvancedStats combined = GetEffectivePlantAdvancedStats(seedType);
	if (rollCrit && combined.critChancePct > 0)
	{
		thread_local std::mt19937 critRng{std::random_device{}()};
		std::uniform_int_distribution<int> dist(0, 99);
		if (dist(critRng) < combined.critChancePct)
		{
			val *= combined.critDamageMult;
			if (outIsCrit) *outIsCrit = true;
		}
	}
	return SafeClampD(val, 0.1, 1000000000000.0, 1.0);
}

int32_t GetEffectivePlantLaunchRate(SeedType seedType, int32_t vanillaRate)
{
	if (!gActiveConfig.enabled || vanillaRate <= 0)
		return vanillaRate;
	double rateMult = GetEffectivePlantFireRateMultiplier(seedType, 0);
	return SafeRoundI32(static_cast<double>(vanillaRate) / std::max(0.1, rateMult), 1, 1000000);
}

int64_t GetEffectivePlantDamage(SeedType sourceSeedType, int64_t vanillaDamage)
{
	if (!gActiveConfig.enabled || vanillaDamage <= 0)
		return vanillaDamage;
	double mult = GetEffectivePlantDamageMultiplier(sourceSeedType, 0, false, nullptr);
	return SafeRoundI64(static_cast<double>(vanillaDamage) * mult, 1, MAX_DAMAGE_VALUE);
}

int64_t GetEffectiveZombieHealth(ZombieType zombieType, int64_t vanillaHp, bool isBody)
{
	if (!gActiveConfig.enabled || vanillaHp <= 0)
		return vanillaHp;
	int idx = static_cast<int>(zombieType);
	if (isBody && idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
	{
		if (gActiveConfig.zombies[idx].bodyHealth > 0)
			return std::clamp<int64_t>(gActiveConfig.zombies[idx].bodyHealth, 10, MAX_ZOMBIE_HP);
	}
	double mult = gActiveConfig.zombieHpMult;
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
	{
		if (gActiveConfig.zombies[idx].hpMult > 0.0)
			mult = gActiveConfig.zombies[idx].hpMult;
	}
	if (GetEffectiveGameplayMode() == CustomGameplayMode::HARDCORE_HORDE)
		mult *= 1.25;
	return SafeRoundI64(static_cast<double>(vanillaHp) * mult, 10, MAX_ZOMBIE_HP);
}

float GetEffectiveZombieSpeedMultiplier(ZombieType zombieType)
{
	if (!gActiveConfig.enabled)
		return 1.0f;
	double mult = gActiveConfig.zombieSpeedMult;
	int idx = static_cast<int>(zombieType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
	{
		if (gActiveConfig.zombies[idx].speedMult > 0.0)
			mult = gActiveConfig.zombies[idx].speedMult;
	}
	if (GetEffectiveGameplayMode() == CustomGameplayMode::HARDCORE_HORDE)
		mult *= 1.15;
	return static_cast<float>(SafeClampD(mult, 0.1, 600.0, 1.0));
}

float GetEffectiveZombieSpeed(ZombieType zombieType, float vanillaVelX)
{
	return vanillaVelX * GetEffectiveZombieSpeedMultiplier(zombieType);
}

int64_t GetEffectiveZombieBiteDamage(ZombieType zombieType, int64_t vanillaDamage)
{
	if (!gActiveConfig.enabled || vanillaDamage <= 0)
		return vanillaDamage;
	double mult = gActiveConfig.zombieDamageMult;
	int idx = static_cast<int>(zombieType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
	{
		if (gActiveConfig.zombies[idx].damageMult > 0.0)
			mult = gActiveConfig.zombies[idx].damageMult;
	}
	return SafeRoundI64(static_cast<double>(vanillaDamage) * mult, 1, MAX_ZOMBIE_HP);
}

std::string FormatCompactDouble(double val)
{
	if (!std::isfinite(val))
		return "0";
	double av = std::abs(val);
	const char* suffix = "";
	double scaled = val;
	if (av >= 1e12) { scaled = val / 1e12; suffix = "T"; }
	else if (av >= 1e9) { scaled = val / 1e9; suffix = "B"; }
	else if (av >= 1e6) { scaled = val / 1e6; suffix = "M"; }
	else if (av >= 1e4) { scaled = val / 1e3; suffix = "K"; }

	char buf[32];
	double as = std::abs(scaled);
	if (as >= 100.0)
		std::snprintf(buf, sizeof(buf), "%.0f", scaled);
	else if (as >= 10.0)
		std::snprintf(buf, sizeof(buf), "%.1f", scaled);
	else
		std::snprintf(buf, sizeof(buf), "%.2f", scaled);

	std::string s(buf);
	if (s.find('.') != std::string::npos)
	{
		while (!s.empty() && s.back() == '0') s.pop_back();
		if (!s.empty() && s.back() == '.') s.pop_back();
	}
	return s + suffix;
}

std::string FormatCompactInt64(int64_t val)
{
	if (val >= -9999 && val <= 9999)
		return std::to_string(val);
	return FormatCompactDouble(static_cast<double>(val));
}

SeedType MaybeTransformBlindboxPlant(SeedType requestedType, bool isPoolSquare, bool isRoofStage)
{
	if (!gActiveConfig.enabled || GetEffectiveGameplayMode() != CustomGameplayMode::RANDOM_BLINDBOX)
		return requestedType;

	// Preserve terrain, support, and special layer plants so players never soft-lock
	switch (requestedType)
	{
	case SeedType::SEED_LILYPAD:
	case SeedType::SEED_FLOWERPOT:
	case SeedType::SEED_GRAVEBUSTER:
	case SeedType::SEED_INSTANT_COFFEE:
	case SeedType::SEED_PUMPKINSHELL:
	case SeedType::SEED_IMITATER:
	case SeedType::SEED_NONE:
		return requestedType;
	default:
		break;
	}

	if (static_cast<int>(requestedType) >= static_cast<int>(SeedType::NUM_SEEDS_IN_CHOOSER))
		return requestedType;

	static constexpr SeedType kSafeCommonPool[] = {
		SeedType::SEED_PEASHOOTER,
		SeedType::SEED_SUNFLOWER,
		SeedType::SEED_CHERRYBOMB,
		SeedType::SEED_WALLNUT,
		SeedType::SEED_SNOWPEA,
		SeedType::SEED_CHOMPER,
		SeedType::SEED_REPEATER,
		SeedType::SEED_PUFFSHROOM,
		SeedType::SEED_SUNSHROOM,
		SeedType::SEED_FUMESHROOM,
		SeedType::SEED_HYPNOSHROOM,
		SeedType::SEED_SCAREDYSHROOM,
		SeedType::SEED_ICESHROOM,
		SeedType::SEED_DOOMSHROOM,
		SeedType::SEED_SQUASH,
		SeedType::SEED_THREEPEATER,
		SeedType::SEED_JALAPENO,
		SeedType::SEED_TORCHWOOD,
		SeedType::SEED_TALLNUT,
		SeedType::SEED_PLANTERN,
		SeedType::SEED_CACTUS,
		SeedType::SEED_BLOVER,
		SeedType::SEED_SPLITPEA,
		SeedType::SEED_STARFRUIT,
		SeedType::SEED_MAGNETSHROOM,
		SeedType::SEED_CABBAGEPULT,
		SeedType::SEED_KERNELPULT,
		SeedType::SEED_GARLIC,
		SeedType::SEED_UMBRELLA,
		SeedType::SEED_MARIGOLD,
		SeedType::SEED_MELONPULT,
		SeedType::SEED_GATLINGPEA,
		SeedType::SEED_TWINSUNFLOWER,
		SeedType::SEED_GLOOMSHROOM,
		SeedType::SEED_WINTERMELON,
		SeedType::SEED_GOLD_MAGNET
	};

	static constexpr SeedType kGroundOnlyExtra[] = {
		SeedType::SEED_POTATOMINE,
		SeedType::SEED_SPIKEWEED,
		SeedType::SEED_SPIKEROCK
	};

	constexpr int kCommonCount = static_cast<int>(sizeof(kSafeCommonPool) / sizeof(kSafeCommonPool[0]));
	constexpr int kGroundExtraCount = static_cast<int>(sizeof(kGroundOnlyExtra) / sizeof(kGroundOnlyExtra[0]));

	thread_local std::mt19937 rng{std::random_device{}()};
	if (!isPoolSquare && !isRoofStage)
	{
		std::uniform_int_distribution<int> dist(0, kCommonCount + kGroundExtraCount - 1);
		int pick = dist(rng);
		if (pick < kCommonCount)
			return kSafeCommonPool[pick];
		return kGroundOnlyExtra[pick - kCommonCount];
	}

	std::uniform_int_distribution<int> dist(0, kCommonCount - 1);
	return kSafeCommonPool[dist(rng)];
}

} // namespace PvzCustom
