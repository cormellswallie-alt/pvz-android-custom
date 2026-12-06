/*
 * Custom gameplay configuration & stats override engine for PvZ-Android.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

#include "CustomConfig.h"

#include <algorithm>
#include <atomic>
#include <cctype>
#include <cmath>
#include <cstdlib>
#include <fstream>
#include <iomanip>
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

std::atomic<int32_t> gPendingAddSun{0};
std::atomic<bool> gPendingRefreshCooldowns{false};
std::atomic<bool> gPendingSkipToNextWave{false};
std::atomic<bool> gPendingKillAllZombies{false};
std::atomic<int32_t> gPendingClearZombiesRow{-2};
std::vector<PendingZombieSpawn> gPendingZombieSpawns;
std::atomic<bool> gPendingHealAllPlants{false};
std::atomic<bool> gPendingRestartLevel{false};
std::atomic<bool> gPendingViewportRefresh{false};
std::atomic<bool> gPendingLevelRulesRefresh{false};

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
		p.damageMult >= 0.0f || p.fireRateMult >= 0.0f || p.attackIntervalSec >= 0.0f ||
		p.fireRateScalePerShot >= 0.0f || p.fireRateAddPerShot >= 0.0f || p.maxFireRateMult >= 0.0f ||
		p.damageScalePerShot >= 0.0f || p.damageAddPerShot >= 0.0f || p.maxDamageMult >= 0.0f ||
		p.growthTriggerMode >= 0 || p.growthFormulaMode >= 0 ||
		p.fireRateBasePctPerStack >= 0.0f || p.damageBasePctPerStack >= 0.0f ||
		p.fireRateRefValue >= 0.0f || p.fireRateRefPctPerStack >= 0.0f ||
		p.damageRefValue >= 0.0f || p.damageRefPctPerStack >= 0.0f ||
		p.growthCooldownSec >= 0.0f || p.shotsPerStack > 0 ||
		p.critChancePct >= 0 || p.critDamageMult >= 0.0f ||
		p.multishotCount > 0 || p.pierceCount >= 0 ||
		p.splashRadius >= 0 || p.splashDamagePct >= 0 ||
		p.bonusEffect >= 0 || p.regenPerSec >= 0 || p.explodeOnDeath >= 0 ||
		p.slotEnabled >= 0;
}

void ClampPlantOverride(PlantStatOverride& p)
{
	if (p.cost >= 0) p.cost = std::clamp(p.cost, 0, 5000);
	if (p.refreshTime >= 0) p.refreshTime = std::clamp(p.refreshTime, 0, 30000);
	if (p.maxHealth >= 0) p.maxHealth = std::clamp(p.maxHealth, 10, 999999);
	if (p.damageMult >= 0.0f) p.damageMult = std::clamp(p.damageMult, 0.1f, 100.0f);
	if (p.fireRateMult >= 0.0f) p.fireRateMult = std::clamp(p.fireRateMult, 0.1f, 100.0f);
	if (p.attackIntervalSec >= 0.0f)
		p.attackIntervalSec = (p.attackIntervalSec > 0.0001f) ? std::clamp(p.attackIntervalSec, 0.01f, 5.0f) : 0.0f;

	if (p.fireRateScalePerShot >= 0.0f) p.fireRateScalePerShot = std::clamp(p.fireRateScalePerShot, 1.0f, 5.0f);
	if (p.fireRateAddPerShot >= 0.0f) p.fireRateAddPerShot = std::clamp(p.fireRateAddPerShot, 0.0f, 50.0f);
	if (p.maxFireRateMult >= 0.0f) p.maxFireRateMult = std::clamp(p.maxFireRateMult, 1.0f, 500.0f);
	if (p.damageScalePerShot >= 0.0f) p.damageScalePerShot = std::clamp(p.damageScalePerShot, 1.0f, 5.0f);
	if (p.damageAddPerShot >= 0.0f) p.damageAddPerShot = std::clamp(p.damageAddPerShot, 0.0f, 500.0f);
	if (p.maxDamageMult >= 0.0f) p.maxDamageMult = std::clamp(p.maxDamageMult, 1.0f, 1000.0f);
	if (p.growthTriggerMode >= 0) p.growthTriggerMode = std::clamp(p.growthTriggerMode, 0, 3);
	if (p.growthFormulaMode >= 0) p.growthFormulaMode = std::clamp(p.growthFormulaMode, 0, 2);
	if (p.fireRateBasePctPerStack >= 0.0f) p.fireRateBasePctPerStack = std::clamp(p.fireRateBasePctPerStack, 0.0f, 1000.0f);
	if (p.damageBasePctPerStack >= 0.0f) p.damageBasePctPerStack = std::clamp(p.damageBasePctPerStack, 0.0f, 1000.0f);
	if (p.fireRateRefValue >= 0.0f) p.fireRateRefValue = std::clamp(p.fireRateRefValue, 0.01f, 10000.0f);
	if (p.fireRateRefPctPerStack >= 0.0f) p.fireRateRefPctPerStack = std::clamp(p.fireRateRefPctPerStack, 0.0f, 1000.0f);
	if (p.damageRefValue >= 0.0f) p.damageRefValue = std::clamp(p.damageRefValue, 0.01f, 10000.0f);
	if (p.damageRefPctPerStack >= 0.0f) p.damageRefPctPerStack = std::clamp(p.damageRefPctPerStack, 0.0f, 1000.0f);
	if (p.growthCooldownSec >= 0.0f) p.growthCooldownSec = std::clamp(p.growthCooldownSec, 0.0f, 30.0f);
	if (p.shotsPerStack > 0) p.shotsPerStack = std::clamp(p.shotsPerStack, 1, 100);

	if (p.critChancePct >= 0) p.critChancePct = std::clamp(p.critChancePct, 0, 100);
	if (p.critDamageMult >= 0.0f) p.critDamageMult = std::clamp(p.critDamageMult, 1.5f, 20.0f);
	if (p.multishotCount > 0) p.multishotCount = std::clamp(p.multishotCount, 1, 10);
	if (p.pierceCount >= 0) p.pierceCount = std::clamp(p.pierceCount, 0, 99);
	if (p.splashRadius >= 0) p.splashRadius = std::clamp(p.splashRadius, 0, 200);
	if (p.splashDamagePct >= 0) p.splashDamagePct = std::clamp(p.splashDamagePct, 0, 100);
	if (p.bonusEffect >= 0) p.bonusEffect = std::clamp(p.bonusEffect, 0, 5);
	if (p.regenPerSec >= 0) p.regenPerSec = std::clamp(p.regenPerSec, 0, 5000);
	if (p.explodeOnDeath >= 0) p.explodeOnDeath = std::clamp(p.explodeOnDeath, 0, 1);
	if (p.slotEnabled >= 0) p.slotEnabled = std::clamp(p.slotEnabled, 0, 1);
}

void ClampConfig(CustomGameplayConfig& c)
{
	c.gameplayMode = std::clamp(c.gameplayMode, 0, 4);
	if (c.initialSun != -1)
		c.initialSun = std::clamp(c.initialSun, 0, 99990);
	c.sunCap = std::clamp(c.sunCap, 9990, 99990);
	c.gameSpeed = std::clamp(c.gameSpeed, 0.5f, 5.0f);
	c.cooldownMult = std::clamp(c.cooldownMult, 0.05f, 3.0f);
	c.sunDropIntervalMult = std::clamp(c.sunDropIntervalMult, 0.1f, 3.0f);
	c.sunValuePercent = std::clamp(c.sunValuePercent, 50, 1000);
	if (c.seedSlotsOverride != 0)
		c.seedSlotsOverride = std::clamp(c.seedSlotsOverride, 6, 10);

	if (c.exactWaveCount != 0)
		c.exactWaveCount = std::clamp(c.exactWaveCount, 1, 100);
	c.waveCountMult = std::clamp(c.waveCountMult, 0.2f, 5.0f);
	c.waveDensityMult = std::clamp(c.waveDensityMult, 0.2f, 10.0f);
	c.firstWaveDelayMult = std::clamp(c.firstWaveDelayMult, 0.1f, 3.0f);
	c.waveIntervalMult = std::clamp(c.waveIntervalMult, 0.1f, 3.0f);
	c.zombieSpawnPoolMode = std::clamp(c.zombieSpawnPoolMode, 0, 5);
	if (c.customMapBackground < -1 || c.customMapBackground > 5)
		c.customMapBackground = -1;
	c.customSpawnRowMask = std::clamp(c.customSpawnRowMask, 0, 63);

	c.plantCostMult = std::clamp(c.plantCostMult, 0.0f, 5.0f);
	c.plantHpMult = std::clamp(c.plantHpMult, 0.1f, 100.0f);
	c.plantDamageMult = std::clamp(c.plantDamageMult, 0.1f, 100.0f);
	c.plantFireRateMult = std::clamp(c.plantFireRateMult, 0.1f, 100.0f);
	c.plantAttackIntervalSec = (c.plantAttackIntervalSec > 0.0001f)
		? std::clamp(c.plantAttackIntervalSec, 0.01f, 5.0f)
		: 0.0f;

	c.plantFireRateScalePerShot = std::clamp(c.plantFireRateScalePerShot, 1.0f, 5.0f);
	c.plantFireRateAddPerShot = std::clamp(c.plantFireRateAddPerShot, 0.0f, 50.0f);
	c.plantMaxFireRateMult = std::clamp(c.plantMaxFireRateMult, 1.0f, 500.0f);
	c.plantDamageScalePerShot = std::clamp(c.plantDamageScalePerShot, 1.0f, 5.0f);
	c.plantDamageAddPerShot = std::clamp(c.plantDamageAddPerShot, 0.0f, 500.0f);
	c.plantMaxDamageMult = std::clamp(c.plantMaxDamageMult, 1.0f, 1000.0f);
	c.plantGrowthTriggerMode = std::clamp(c.plantGrowthTriggerMode, 0, 3);
	c.plantGrowthFormulaMode = std::clamp(c.plantGrowthFormulaMode, 0, 2);
	c.plantFireRateBasePctPerStack = std::clamp(c.plantFireRateBasePctPerStack, 0.0f, 1000.0f);
	c.plantDamageBasePctPerStack = std::clamp(c.plantDamageBasePctPerStack, 0.0f, 1000.0f);
	c.plantFireRateRefValue = std::clamp(c.plantFireRateRefValue, 0.01f, 10000.0f);
	c.plantFireRateRefPctPerStack = std::clamp(c.plantFireRateRefPctPerStack, 0.0f, 1000.0f);
	c.plantDamageRefValue = std::clamp(c.plantDamageRefValue, 0.01f, 10000.0f);
	c.plantDamageRefPctPerStack = std::clamp(c.plantDamageRefPctPerStack, 0.0f, 1000.0f);
	c.plantGrowthCooldownSec = std::clamp(c.plantGrowthCooldownSec, 0.0f, 30.0f);
	c.plantShotsPerStack = std::clamp(c.plantShotsPerStack, 1, 100);
	c.plantCritChancePct = std::clamp(c.plantCritChancePct, 0, 100);
	c.plantCritDamageMult = std::clamp(c.plantCritDamageMult, 1.5f, 20.0f);
	c.plantMultishotCount = std::clamp(c.plantMultishotCount, 1, 10);
	c.plantPierceCount = std::clamp(c.plantPierceCount, 0, 99);
	c.plantSplashRadius = std::clamp(c.plantSplashRadius, 0, 200);
	c.plantSplashDamagePct = std::clamp(c.plantSplashDamagePct, 0, 100);
	c.plantBonusEffect = std::clamp(c.plantBonusEffect, 0, 5);
	c.plantRegenPerSec = std::clamp(c.plantRegenPerSec, 0, 5000);

	c.zombieHpMult = std::clamp(c.zombieHpMult, 0.1f, 50.0f);
	c.zombieSpeedMult = std::clamp(c.zombieSpeedMult, 0.1f, 6.0f);
	c.zombieDamageMult = std::clamp(c.zombieDamageMult, 0.1f, 50.0f);

	ClampPlantOverride(c.globalPlantSlot2);
	for (int i = 0; i < CustomGameplayConfig::MAX_PLANT_TYPES; ++i)
	{
		ClampPlantOverride(c.plants[i]);
		ClampPlantOverride(c.plantsSlot2[i]);
	}
	for (int i = 0; i < CustomGameplayConfig::MAX_ZOMBIE_TYPES; ++i)
	{
		auto& z = c.zombies[i];
		if (z.bodyHealth >= 0) z.bodyHealth = std::clamp(z.bodyHealth, 10, 999999);
		if (z.hpMult >= 0.0f) z.hpMult = std::clamp(z.hpMult, 0.1f, 50.0f);
		if (z.speedMult >= 0.0f) z.speedMult = std::clamp(z.speedMult, 0.1f, 6.0f);
		if (z.damageMult >= 0.0f) z.damageMult = std::clamp(z.damageMult, 0.1f, 50.0f);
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
		if (k == "cost" && p.ParseNumber(num)) out.cost = static_cast<int32_t>(std::lround(num));
		else if (k == "refreshTime" && p.ParseNumber(num)) out.refreshTime = static_cast<int32_t>(std::lround(num));
		else if (k == "maxHealth" && p.ParseNumber(num)) out.maxHealth = static_cast<int32_t>(std::lround(num));
		else if (k == "damageMult" && p.ParseNumber(num)) out.damageMult = static_cast<float>(num);
		else if (k == "fireRateMult" && p.ParseNumber(num)) out.fireRateMult = static_cast<float>(num);
		else if (k == "attackIntervalSec" && p.ParseNumber(num)) out.attackIntervalSec = static_cast<float>(num);
		else if (k == "fireRateScalePerShot" && p.ParseNumber(num)) out.fireRateScalePerShot = static_cast<float>(num);
		else if (k == "fireRateAddPerShot" && p.ParseNumber(num)) out.fireRateAddPerShot = static_cast<float>(num);
		else if (k == "maxFireRateMult" && p.ParseNumber(num)) out.maxFireRateMult = static_cast<float>(num);
		else if (k == "damageScalePerShot" && p.ParseNumber(num)) out.damageScalePerShot = static_cast<float>(num);
		else if (k == "damageAddPerShot" && p.ParseNumber(num)) out.damageAddPerShot = static_cast<float>(num);
		else if (k == "maxDamageMult" && p.ParseNumber(num)) out.maxDamageMult = static_cast<float>(num);
		else if (k == "growthTriggerMode" && p.ParseNumber(num)) out.growthTriggerMode = static_cast<int32_t>(std::lround(num));
		else if (k == "growthFormulaMode" && p.ParseNumber(num)) out.growthFormulaMode = static_cast<int32_t>(std::lround(num));
		else if (k == "fireRateBasePctPerStack" && p.ParseNumber(num)) out.fireRateBasePctPerStack = static_cast<float>(num);
		else if (k == "damageBasePctPerStack" && p.ParseNumber(num)) out.damageBasePctPerStack = static_cast<float>(num);
		else if (k == "fireRateRefValue" && p.ParseNumber(num)) out.fireRateRefValue = static_cast<float>(num);
		else if (k == "fireRateRefPctPerStack" && p.ParseNumber(num)) out.fireRateRefPctPerStack = static_cast<float>(num);
		else if (k == "damageRefValue" && p.ParseNumber(num)) out.damageRefValue = static_cast<float>(num);
		else if (k == "damageRefPctPerStack" && p.ParseNumber(num)) out.damageRefPctPerStack = static_cast<float>(num);
		else if (k == "growthCooldownSec" && p.ParseNumber(num)) out.growthCooldownSec = static_cast<float>(num);
		else if (k == "shotsPerStack" && p.ParseNumber(num)) out.shotsPerStack = static_cast<int32_t>(std::lround(num));
		else if (k == "critChancePct" && p.ParseNumber(num)) out.critChancePct = static_cast<int32_t>(std::lround(num));
		else if (k == "critDamageMult" && p.ParseNumber(num)) out.critDamageMult = static_cast<float>(num);
		else if (k == "multishotCount" && p.ParseNumber(num)) out.multishotCount = static_cast<int32_t>(std::lround(num));
		else if (k == "pierceCount" && p.ParseNumber(num)) out.pierceCount = static_cast<int32_t>(std::lround(num));
		else if (k == "splashRadius" && p.ParseNumber(num)) out.splashRadius = static_cast<int32_t>(std::lround(num));
		else if (k == "splashDamagePct" && p.ParseNumber(num)) out.splashDamagePct = static_cast<int32_t>(std::lround(num));
		else if (k == "bonusEffect" && p.ParseNumber(num)) out.bonusEffect = static_cast<int32_t>(std::lround(num));
		else if (k == "regenPerSec" && p.ParseNumber(num)) out.regenPerSec = static_cast<int32_t>(std::lround(num));
		else if (k == "explodeOnDeath")
		{
			if (p.ParseBool(bVal)) out.explodeOnDeath = bVal ? 1 : 0;
			else if (p.ParseNumber(num)) out.explodeOnDeath = static_cast<int32_t>(std::lround(num));
			else if (!p.SkipValue()) return false;
		}
		else if (k == "slotEnabled")
		{
			if (p.ParseBool(bVal)) out.slotEnabled = bVal ? 1 : 0;
			else if (p.ParseNumber(num)) out.slotEnabled = static_cast<int32_t>(std::lround(num));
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
		if (k == "bodyHealth" && p.ParseNumber(num)) out.bodyHealth = static_cast<int32_t>(std::lround(num));
		else if (k == "hpMult" && p.ParseNumber(num)) out.hpMult = static_cast<float>(num);
		else if (k == "speedMult" && p.ParseNumber(num)) out.speedMult = static_cast<float>(num);
		else if (k == "damageMult" && p.ParseNumber(num)) out.damageMult = static_cast<float>(num);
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

	while (true)
	{
		std::string key;
		if (!p.ParseString(key) || !p.Consume(':'))
			return false;

		bool bVal = false;
		double dVal = 0.0;

		if (key == "enabled" && p.ParseBool(bVal)) parsed.enabled = bVal;
		else if (key == "stretchFullscreen" && p.ParseBool(bVal)) parsed.stretchFullscreen = bVal;
		else if (key == "gameplayMode" && p.ParseNumber(dVal)) parsed.gameplayMode = static_cast<int32_t>(std::lround(dVal));
		else if (key == "initialSun" && p.ParseNumber(dVal)) parsed.initialSun = static_cast<int32_t>(std::lround(dVal));
		else if (key == "unlimitedSun" && p.ParseBool(bVal)) parsed.unlimitedSun = bVal;
		else if (key == "sunCap" && p.ParseNumber(dVal)) parsed.sunCap = static_cast<int32_t>(std::lround(dVal));
		else if (key == "gameSpeed" && p.ParseNumber(dVal)) parsed.gameSpeed = static_cast<float>(dVal);
		else if (key == "autoCollectSun" && p.ParseBool(bVal)) parsed.autoCollectSun = bVal;
		else if (key == "noCooldown" && p.ParseBool(bVal)) parsed.noCooldown = bVal;
		else if (key == "cooldownMult" && p.ParseNumber(dVal)) parsed.cooldownMult = static_cast<float>(dVal);
		else if (key == "sunDropIntervalMult" && p.ParseNumber(dVal)) parsed.sunDropIntervalMult = static_cast<float>(dVal);
		else if (key == "sunValuePercent" && p.ParseNumber(dVal)) parsed.sunValuePercent = static_cast<int32_t>(std::lround(dVal));
		else if (key == "seedSlotsOverride" && p.ParseNumber(dVal)) parsed.seedSlotsOverride = static_cast<int32_t>(std::lround(dVal));

		else if (key == "exactWaveCount" && p.ParseNumber(dVal)) parsed.exactWaveCount = static_cast<int32_t>(std::lround(dVal));
		else if (key == "waveDensityMult" && p.ParseNumber(dVal)) parsed.waveDensityMult = static_cast<float>(dVal);
		else if (key == "waveCountMult" && p.ParseNumber(dVal)) parsed.waveCountMult = static_cast<float>(dVal);
		else if (key == "firstWaveDelayMult" && p.ParseNumber(dVal)) parsed.firstWaveDelayMult = static_cast<float>(dVal);
		else if (key == "waveIntervalMult" && p.ParseNumber(dVal)) parsed.waveIntervalMult = static_cast<float>(dVal);
		else if (key == "zombieSpawnPoolMode" && p.ParseNumber(dVal)) parsed.zombieSpawnPoolMode = static_cast<int32_t>(std::lround(dVal));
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
					int idx = static_cast<int>(std::lround(zId));
					if (idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
						parsed.customZombieMask |= (1ULL << idx);
					if (p.Consume(']')) break;
					if (!p.Consume(',')) return false;
				}
			}
		}
		else if (key == "customMapBackground" && p.ParseNumber(dVal)) parsed.customMapBackground = static_cast<int32_t>(std::lround(dVal));
		else if (key == "customSpawnRowMask" && p.ParseNumber(dVal)) parsed.customSpawnRowMask = static_cast<int32_t>(std::lround(dVal));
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
							int zi = static_cast<int>(std::lround(zId));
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

		else if (key == "plantCostMult" && p.ParseNumber(dVal)) parsed.plantCostMult = static_cast<float>(dVal);
		else if (key == "plantHpMult" && p.ParseNumber(dVal)) parsed.plantHpMult = static_cast<float>(dVal);
		else if (key == "plantDamageMult" && p.ParseNumber(dVal)) parsed.plantDamageMult = static_cast<float>(dVal);
		else if (key == "plantFireRateMult" && p.ParseNumber(dVal)) parsed.plantFireRateMult = static_cast<float>(dVal);
		else if (key == "plantAttackIntervalSec" && p.ParseNumber(dVal)) parsed.plantAttackIntervalSec = static_cast<float>(dVal);

		else if (key == "plantFireRateScalePerShot" && p.ParseNumber(dVal)) parsed.plantFireRateScalePerShot = static_cast<float>(dVal);
		else if (key == "plantFireRateAddPerShot" && p.ParseNumber(dVal)) parsed.plantFireRateAddPerShot = static_cast<float>(dVal);
		else if (key == "plantMaxFireRateMult" && p.ParseNumber(dVal)) parsed.plantMaxFireRateMult = static_cast<float>(dVal);
		else if (key == "plantDamageScalePerShot" && p.ParseNumber(dVal)) parsed.plantDamageScalePerShot = static_cast<float>(dVal);
		else if (key == "plantDamageAddPerShot" && p.ParseNumber(dVal)) parsed.plantDamageAddPerShot = static_cast<float>(dVal);
		else if (key == "plantMaxDamageMult" && p.ParseNumber(dVal)) parsed.plantMaxDamageMult = static_cast<float>(dVal);
		else if (key == "plantGrowthTriggerMode" && p.ParseNumber(dVal)) parsed.plantGrowthTriggerMode = static_cast<int32_t>(std::lround(dVal));
		else if (key == "plantGrowthFormulaMode" && p.ParseNumber(dVal)) parsed.plantGrowthFormulaMode = static_cast<int32_t>(std::lround(dVal));
		else if (key == "plantFireRateBasePctPerStack" && p.ParseNumber(dVal)) parsed.plantFireRateBasePctPerStack = static_cast<float>(dVal);
		else if (key == "plantDamageBasePctPerStack" && p.ParseNumber(dVal)) parsed.plantDamageBasePctPerStack = static_cast<float>(dVal);
		else if (key == "plantFireRateRefValue" && p.ParseNumber(dVal)) parsed.plantFireRateRefValue = static_cast<float>(dVal);
		else if (key == "plantFireRateRefPctPerStack" && p.ParseNumber(dVal)) parsed.plantFireRateRefPctPerStack = static_cast<float>(dVal);
		else if (key == "plantDamageRefValue" && p.ParseNumber(dVal)) parsed.plantDamageRefValue = static_cast<float>(dVal);
		else if (key == "plantDamageRefPctPerStack" && p.ParseNumber(dVal)) parsed.plantDamageRefPctPerStack = static_cast<float>(dVal);
		else if (key == "plantGrowthCooldownSec" && p.ParseNumber(dVal)) parsed.plantGrowthCooldownSec = static_cast<float>(dVal);
		else if (key == "plantShotsPerStack" && p.ParseNumber(dVal)) parsed.plantShotsPerStack = static_cast<int32_t>(std::lround(dVal));
		else if (key == "plantCritChancePct" && p.ParseNumber(dVal)) parsed.plantCritChancePct = static_cast<int32_t>(std::lround(dVal));
		else if (key == "plantCritDamageMult" && p.ParseNumber(dVal)) parsed.plantCritDamageMult = static_cast<float>(dVal);
		else if (key == "plantMultishotCount" && p.ParseNumber(dVal)) parsed.plantMultishotCount = static_cast<int32_t>(std::lround(dVal));
		else if (key == "plantPierceCount" && p.ParseNumber(dVal)) parsed.plantPierceCount = static_cast<int32_t>(std::lround(dVal));
		else if (key == "plantSplashRadius" && p.ParseNumber(dVal)) parsed.plantSplashRadius = static_cast<int32_t>(std::lround(dVal));
		else if (key == "plantSplashDamagePct" && p.ParseNumber(dVal)) parsed.plantSplashDamagePct = static_cast<int32_t>(std::lround(dVal));
		else if (key == "plantBonusEffect" && p.ParseNumber(dVal)) parsed.plantBonusEffect = static_cast<int32_t>(std::lround(dVal));
		else if (key == "plantRegenPerSec" && p.ParseNumber(dVal)) parsed.plantRegenPerSec = static_cast<int32_t>(std::lround(dVal));
		else if (key == "plantExplodeOnDeath" && p.ParseBool(bVal)) parsed.plantExplodeOnDeath = bVal;

		else if (key == "zombieHpMult" && p.ParseNumber(dVal)) parsed.zombieHpMult = static_cast<float>(dVal);
		else if (key == "zombieSpeedMult" && p.ParseNumber(dVal)) parsed.zombieSpeedMult = static_cast<float>(dVal);
		else if (key == "zombieDamageMult" && p.ParseNumber(dVal)) parsed.zombieDamageMult = static_cast<float>(dVal);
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

	ClampConfig(parsed);
	out = parsed;
	return true;
}

void WritePlantOverrideJson(std::ostringstream& os, const PlantStatOverride& p)
{
	os << "{\"cost\": " << p.cost
	   << ", \"refreshTime\": " << p.refreshTime
	   << ", \"maxHealth\": " << p.maxHealth
	   << ", \"damageMult\": " << p.damageMult
	   << ", \"fireRateMult\": " << p.fireRateMult
	   << ", \"attackIntervalSec\": " << p.attackIntervalSec
	   << ", \"fireRateScalePerShot\": " << p.fireRateScalePerShot
	   << ", \"fireRateAddPerShot\": " << p.fireRateAddPerShot
	   << ", \"maxFireRateMult\": " << p.maxFireRateMult
	   << ", \"damageScalePerShot\": " << p.damageScalePerShot
	   << ", \"damageAddPerShot\": " << p.damageAddPerShot
	   << ", \"maxDamageMult\": " << p.maxDamageMult
	   << ", \"growthTriggerMode\": " << p.growthTriggerMode
	   << ", \"growthFormulaMode\": " << p.growthFormulaMode
	   << ", \"fireRateBasePctPerStack\": " << p.fireRateBasePctPerStack
	   << ", \"damageBasePctPerStack\": " << p.damageBasePctPerStack
	   << ", \"fireRateRefValue\": " << p.fireRateRefValue
	   << ", \"fireRateRefPctPerStack\": " << p.fireRateRefPctPerStack
	   << ", \"damageRefValue\": " << p.damageRefValue
	   << ", \"damageRefPctPerStack\": " << p.damageRefPctPerStack
	   << ", \"growthCooldownSec\": " << p.growthCooldownSec
	   << ", \"shotsPerStack\": " << p.shotsPerStack
	   << ", \"critChancePct\": " << p.critChancePct
	   << ", \"critDamageMult\": " << p.critDamageMult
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
	os << std::fixed << std::setprecision(2);
	os << "{\n";
	os << "  \"enabled\": " << (c.enabled ? "true" : "false") << ",\n";
	os << "  \"stretchFullscreen\": " << (c.stretchFullscreen ? "true" : "false") << ",\n";
	os << "  \"gameplayMode\": " << c.gameplayMode << ",\n";
	os << "  \"initialSun\": " << c.initialSun << ",\n";
	os << "  \"unlimitedSun\": " << (c.unlimitedSun ? "true" : "false") << ",\n";
	os << "  \"sunCap\": " << c.sunCap << ",\n";
	os << "  \"gameSpeed\": " << c.gameSpeed << ",\n";
	os << "  \"autoCollectSun\": " << (c.autoCollectSun ? "true" : "false") << ",\n";
	os << "  \"noCooldown\": " << (c.noCooldown ? "true" : "false") << ",\n";
	os << "  \"cooldownMult\": " << c.cooldownMult << ",\n";
	os << "  \"sunDropIntervalMult\": " << c.sunDropIntervalMult << ",\n";
	os << "  \"sunValuePercent\": " << c.sunValuePercent << ",\n";
	os << "  \"seedSlotsOverride\": " << c.seedSlotsOverride << ",\n";

	os << "  \"exactWaveCount\": " << c.exactWaveCount << ",\n";
	os << "  \"waveCountMult\": " << c.waveCountMult << ",\n";
	os << "  \"waveDensityMult\": " << c.waveDensityMult << ",\n";
	os << "  \"firstWaveDelayMult\": " << c.firstWaveDelayMult << ",\n";
	os << "  \"waveIntervalMult\": " << c.waveIntervalMult << ",\n";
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

	os << "  \"plantCostMult\": " << c.plantCostMult << ",\n";
	os << "  \"plantHpMult\": " << c.plantHpMult << ",\n";
	os << "  \"plantDamageMult\": " << c.plantDamageMult << ",\n";
	os << "  \"plantFireRateMult\": " << c.plantFireRateMult << ",\n";
	os << "  \"plantAttackIntervalSec\": " << c.plantAttackIntervalSec << ",\n";

	os << "  \"plantFireRateScalePerShot\": " << c.plantFireRateScalePerShot << ",\n";
	os << "  \"plantFireRateAddPerShot\": " << c.plantFireRateAddPerShot << ",\n";
	os << "  \"plantMaxFireRateMult\": " << c.plantMaxFireRateMult << ",\n";
	os << "  \"plantDamageScalePerShot\": " << c.plantDamageScalePerShot << ",\n";
	os << "  \"plantDamageAddPerShot\": " << c.plantDamageAddPerShot << ",\n";
	os << "  \"plantMaxDamageMult\": " << c.plantMaxDamageMult << ",\n";
	os << "  \"plantGrowthTriggerMode\": " << c.plantGrowthTriggerMode << ",\n";
	os << "  \"plantGrowthFormulaMode\": " << c.plantGrowthFormulaMode << ",\n";
	os << "  \"plantFireRateBasePctPerStack\": " << c.plantFireRateBasePctPerStack << ",\n";
	os << "  \"plantDamageBasePctPerStack\": " << c.plantDamageBasePctPerStack << ",\n";
	os << "  \"plantFireRateRefValue\": " << c.plantFireRateRefValue << ",\n";
	os << "  \"plantFireRateRefPctPerStack\": " << c.plantFireRateRefPctPerStack << ",\n";
	os << "  \"plantDamageRefValue\": " << c.plantDamageRefValue << ",\n";
	os << "  \"plantDamageRefPctPerStack\": " << c.plantDamageRefPctPerStack << ",\n";
	os << "  \"plantGrowthCooldownSec\": " << c.plantGrowthCooldownSec << ",\n";
	os << "  \"plantShotsPerStack\": " << c.plantShotsPerStack << ",\n";
	os << "  \"plantCritChancePct\": " << c.plantCritChancePct << ",\n";
	os << "  \"plantCritDamageMult\": " << c.plantCritDamageMult << ",\n";
	os << "  \"plantMultishotCount\": " << c.plantMultishotCount << ",\n";
	os << "  \"plantPierceCount\": " << c.plantPierceCount << ",\n";
	os << "  \"plantSplashRadius\": " << c.plantSplashRadius << ",\n";
	os << "  \"plantSplashDamagePct\": " << c.plantSplashDamagePct << ",\n";
	os << "  \"plantBonusEffect\": " << c.plantBonusEffect << ",\n";
	os << "  \"plantRegenPerSec\": " << c.plantRegenPerSec << ",\n";
	os << "  \"plantExplodeOnDeath\": " << (c.plantExplodeOnDeath ? "true" : "false") << ",\n";

	os << "  \"zombieHpMult\": " << c.zombieHpMult << ",\n";
	os << "  \"zombieSpeedMult\": " << c.zombieSpeedMult << ",\n";
	os << "  \"zombieDamageMult\": " << c.zombieDamageMult << ",\n";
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
		if (z.bodyHealth == -1 && z.hpMult < 0.0f && z.speedMult < 0.0f && z.damageMult < 0.0f)
			continue;
		if (!firstZombie) os << ",";
		firstZombie = false;
		os << "\n    \"" << i << "\": {"
		   << "\"bodyHealth\": " << z.bodyHealth
		   << ", \"hpMult\": " << z.hpMult
		   << ", \"speedMult\": " << z.speedMult
		   << ", \"damageMult\": " << z.damageMult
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
	bool viewportChanged = (gStagedConfig.stretchFullscreen != parsed.stretchFullscreen);
	gStagedConfig = parsed;
	gStagedVersion.fetch_add(1, std::memory_order_release);
	if (viewportChanged)
		gPendingViewportRefresh.store(true, std::memory_order_release);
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

void RequestAddSun(int32_t amount)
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
	req.count = std::clamp(count, 1, 100);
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

int32_t ConsumePendingAddSun()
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

bool ConsumePendingLevelRulesRefresh()
{
	return gPendingLevelRulesRefresh.exchange(false, std::memory_order_acq_rel);
}

const CustomGameplayConfig& GetActiveConfig()
{
	return gActiveConfig;
}

bool IsCustomActive()
{
	return gActiveConfig.enabled;
}

bool IsStretchFullscreenEnabled()
{
	return gActiveConfig.stretchFullscreen;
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
	float speed = gActiveConfig.gameSpeed;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY && speed < 1.5f)
		speed = 1.5f;
	return std::clamp(speed, 0.5f, 5.0f);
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

int32_t GetEffectiveSunCap()
{
	if (!gActiveConfig.enabled)
		return 9990;
	return std::clamp(gActiveConfig.sunCap, 9990, 99990);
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

float GetEffectiveWaveDensityMultiplier()
{
	if (!gActiveConfig.enabled)
		return 1.0f;
	float mult = gActiveConfig.waveDensityMult;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::HARDCORE_HORDE)
		mult *= 1.5f;
	else if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
		mult *= 1.25f;
	return std::clamp(mult, 0.2f, 15.0f);
}

int32_t GetEffectiveInitialSun(int32_t vanillaSun)
{
	if (!gActiveConfig.enabled)
		return vanillaSun;
	int32_t cap = GetEffectiveSunCap();
	if (gActiveConfig.initialSun >= 0)
		return std::clamp(gActiveConfig.initialSun, 0, cap);
	if (GetEffectiveGameplayMode() == CustomGameplayMode::SANDBOX_FUN)
		return std::min(cap, std::max(vanillaSun, 2000));
	if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
		return std::min(cap, std::max(vanillaSun, 250));
	return vanillaSun;
}

int32_t GetEffectiveSunValue(int32_t vanillaValue)
{
	if (!gActiveConfig.enabled || vanillaValue <= 0)
		return vanillaValue;
	int32_t pct = gActiveConfig.sunValuePercent;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY && pct == 100)
		pct = 150;
	int32_t result = static_cast<int32_t>(std::lround(vanillaValue * (pct / 100.0)));
	return std::max(5, result);
}

int32_t GetEffectiveSunDropCountdown(int32_t vanillaCountdown)
{
	if (!gActiveConfig.enabled || vanillaCountdown <= 0)
		return vanillaCountdown;
	float mult = gActiveConfig.sunDropIntervalMult;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
		mult *= 0.7f;
	int32_t result = static_cast<int32_t>(std::lround(vanillaCountdown * mult));
	return std::max(25, result);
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
	float mult = gActiveConfig.waveCountMult;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::HARDCORE_HORDE && mult < 1.25f)
		mult = 1.25f;
	int32_t scaled = static_cast<int32_t>(std::lround(vanillaWaves * mult));
	return std::clamp(scaled, 1, maxWaves);
}

int32_t GetEffectiveWavePoints(int32_t vanillaPoints)
{
	if (!gActiveConfig.enabled || vanillaPoints <= 0)
		return vanillaPoints;
	float mult = gActiveConfig.waveDensityMult;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::HARDCORE_HORDE)
		mult *= 1.5f;
	else if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
		mult *= 1.25f;
	int32_t scaled = static_cast<int32_t>(std::lround(vanillaPoints * mult));
	return std::max(1, scaled);
}

int32_t GetEffectiveFirstWaveCountdown(int32_t vanillaCountdown)
{
	if (!gActiveConfig.enabled || vanillaCountdown <= 0)
		return vanillaCountdown;
	int32_t scaled = static_cast<int32_t>(std::lround(vanillaCountdown * gActiveConfig.firstWaveDelayMult));
	return std::max(60, scaled);
}

int32_t GetEffectiveWaveIntervalCountdown(int32_t vanillaCountdown)
{
	if (!gActiveConfig.enabled || vanillaCountdown <= 0)
		return vanillaCountdown;
	int32_t scaled = static_cast<int32_t>(std::lround(vanillaCountdown * gActiveConfig.waveIntervalMult));
	return std::max(60, scaled);
}

int32_t GetEffectivePlantCost(SeedType seedType, int32_t vanillaCost)
{
	if (!gActiveConfig.enabled)
		return vanillaCost;
	int32_t res = vanillaCost;
	bool hasDirect = false;
	int idx = static_cast<int>(seedType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES && gActiveConfig.plants[idx].cost >= 0)
	{
		res = gActiveConfig.plants[idx].cost;
		hasDirect = true;
	}
	else if (std::abs(gActiveConfig.plantCostMult - 1.0f) >= 0.001f)
	{
		int32_t raw = static_cast<int32_t>(std::lround(vanillaCost * gActiveConfig.plantCostMult));
		res = std::clamp(((raw + 2) / 5) * 5, 0, 5000);
	}

	bool s2Active = false;
	GetEffectivePlantSlotStats(seedType, 1, &s2Active);
	if (s2Active)
	{
		int32_t s2Cost = -1;
		if (gActiveConfig.plantSlot2Enabled && gActiveConfig.globalPlantSlot2.cost >= 0)
			s2Cost = gActiveConfig.globalPlantSlot2.cost;
		if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES && gActiveConfig.plantsSlot2[idx].cost >= 0)
			s2Cost = gActiveConfig.plantsSlot2[idx].cost;
		if (s2Cost >= 0)
			res = hasDirect ? std::min(res, s2Cost) : s2Cost;
	}
	return std::clamp(res, 0, 5000);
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
		float mult = gActiveConfig.cooldownMult;
		if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
			mult *= 0.65f;
		res = std::max(0, static_cast<int32_t>(std::lround(vanillaRefresh * mult)));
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

int32_t GetEffectivePlantMaxHealth(SeedType seedType, int32_t vanillaHp)
{
	if (!gActiveConfig.enabled || vanillaHp <= 0)
		return vanillaHp;
	int32_t res = vanillaHp;
	int idx = static_cast<int>(seedType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES && gActiveConfig.plants[idx].maxHealth > 0)
	{
		res = gActiveConfig.plants[idx].maxHealth;
	}
	else
	{
		res = std::clamp(static_cast<int32_t>(std::lround(vanillaHp * gActiveConfig.plantHpMult)), 10, 999999);
	}

	bool s2Active = false;
	GetEffectivePlantSlotStats(seedType, 1, &s2Active);
	if (s2Active)
	{
		int32_t s2Hp = -1;
		if (gActiveConfig.plantSlot2Enabled && gActiveConfig.globalPlantSlot2.maxHealth > 0)
			s2Hp = gActiveConfig.globalPlantSlot2.maxHealth;
		if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES && gActiveConfig.plantsSlot2[idx].maxHealth > 0)
			s2Hp = gActiveConfig.plantsSlot2[idx].maxHealth;
		if (s2Hp > 0)
			res = std::max(res, s2Hp);
	}
	return std::clamp(res, 10, 999999);
}

static void ApplyPlantOverrideToEffective(EffectivePlantAdvancedStats& s, const PlantStatOverride& ov)
{
	if (ov.fireRateMult > 0.0f) s.baseFireRateMult = ov.fireRateMult;
	if (ov.attackIntervalSec >= 0.0f) s.attackIntervalSec = ov.attackIntervalSec;
	if (ov.fireRateScalePerShot >= 1.0f) s.fireRateScalePerShot = ov.fireRateScalePerShot;
	if (ov.fireRateAddPerShot >= 0.0f) s.fireRateAddPerShot = ov.fireRateAddPerShot;
	if (ov.maxFireRateMult >= 1.0f) s.maxFireRateMult = ov.maxFireRateMult;

	if (ov.damageMult > 0.0f) s.baseDamageMult = ov.damageMult;
	if (ov.damageScalePerShot >= 1.0f) s.damageScalePerShot = ov.damageScalePerShot;
	if (ov.damageAddPerShot >= 0.0f) s.damageAddPerShot = ov.damageAddPerShot;
	if (ov.maxDamageMult >= 1.0f) s.maxDamageMult = ov.maxDamageMult;
	if (ov.growthTriggerMode >= 0) s.growthTriggerMode = std::clamp(ov.growthTriggerMode, 0, 3);
	if (ov.growthFormulaMode >= 0) s.growthFormulaMode = std::clamp(ov.growthFormulaMode, 0, 2);
	if (ov.fireRateBasePctPerStack >= 0.0f) s.fireRateBasePctPerStack = ov.fireRateBasePctPerStack;
	if (ov.damageBasePctPerStack >= 0.0f) s.damageBasePctPerStack = ov.damageBasePctPerStack;
	if (ov.fireRateRefValue >= 0.01f) s.fireRateRefValue = ov.fireRateRefValue;
	if (ov.fireRateRefPctPerStack >= 0.0f) s.fireRateRefPctPerStack = ov.fireRateRefPctPerStack;
	if (ov.damageRefValue >= 0.01f) s.damageRefValue = ov.damageRefValue;
	if (ov.damageRefPctPerStack >= 0.0f) s.damageRefPctPerStack = ov.damageRefPctPerStack;
	if (ov.growthCooldownSec >= 0.0f) s.growthCooldownTicks = std::max(0, static_cast<int32_t>(std::lround(ov.growthCooldownSec * 100.0f)));
	if (ov.shotsPerStack > 0) s.shotsPerStack = std::clamp(ov.shotsPerStack, 1, 100);

	if (ov.critChancePct >= 0) s.critChancePct = ov.critChancePct;
	if (ov.critDamageMult >= 1.5f) s.critDamageMult = ov.critDamageMult;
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
		s.growthCooldownTicks = std::max(0, static_cast<int32_t>(std::lround(gActiveConfig.plantGrowthCooldownSec * 100.0f)));
		s.shotsPerStack = std::clamp(gActiveConfig.plantShotsPerStack, 1, 100);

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
			s.baseFireRateMult *= 1.25f;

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
	out.baseFireRateMult = std::clamp(s1.baseFireRateMult * s2.baseFireRateMult, 0.1f, 500.0f);
	out.baseDamageMult = std::clamp(s1.baseDamageMult * s2.baseDamageMult, 0.1f, 1000.0f);
	out.maxFireRateMult = std::max({s1.maxFireRateMult, s2.maxFireRateMult, out.baseFireRateMult});
	out.maxDamageMult = std::max({s1.maxDamageMult, s2.maxDamageMult, out.baseDamageMult});

	if (s1.attackIntervalSec >= 0.0099f && s2.attackIntervalSec >= 0.0099f)
		out.attackIntervalSec = std::min(s1.attackIntervalSec, s2.attackIntervalSec);
	else if (s2.attackIntervalSec >= 0.0099f)
		out.attackIntervalSec = s2.attackIntervalSec;

	out.multishotCount = std::clamp(s1.multishotCount + std::max(0, s2.multishotCount - 1), 1, 10);
	out.pierceCount = (s1.pierceCount >= 99 || s2.pierceCount >= 99)
		? 99
		: std::min(98, s1.pierceCount + s2.pierceCount);
	out.critChancePct = std::min(100, s1.critChancePct + s2.critChancePct);
	out.critDamageMult = (s2.critChancePct > 0 || s2.critDamageMult > 2.001f)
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

	out.regenPerSec = std::min(10000, s1.regenPerSec + s2.regenPerSec);
	out.explodeOnDeath = s1.explodeOnDeath || s2.explodeOnDeath;
	return out;
}

bool HasEffectivePlantGrowth(const EffectivePlantAdvancedStats& s)
{
	switch (static_cast<PlantGrowthFormulaMode>(std::clamp(s.growthFormulaMode, 0, 2)))
	{
	case PlantGrowthFormulaMode::ADD_BASE_RATIO:
		return s.fireRateBasePctPerStack > 0.0001f || s.damageBasePctPerStack > 0.0001f;
	case PlantGrowthFormulaMode::ADD_REF_VALUE_RATIO:
		return (s.fireRateRefValue > 0.0001f && s.fireRateRefPctPerStack > 0.0001f) ||
			(s.damageRefValue > 0.0001f && s.damageRefPctPerStack > 0.0001f);
	case PlantGrowthFormulaMode::COMPOUND_CURRENT:
	default:
		return s.fireRateScalePerShot > 1.0001f || s.fireRateAddPerShot > 0.0001f ||
			s.damageScalePerShot > 1.0001f || s.damageAddPerShot > 0.0001f;
	}
}

float GetEffectivePlantFireRateMultiplier(SeedType seedType, int32_t shotCount1, int32_t shotCount2)
{
	if (!gActiveConfig.enabled)
		return 1.0f;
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
		return static_cast<float>(std::clamp(val1, 0.1, 500.0));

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
	double maxCap = std::min(500.0, std::max({static_cast<double>(s1.maxFireRateMult), static_cast<double>(s2.maxFireRateMult), val1}));
	return static_cast<float>(std::clamp(val1 * val2, 0.1, maxCap));
}

float GetEffectivePlantAttackIntervalTicks(SeedType seedType, int32_t vanillaLaunchRate, int32_t shotCount1, bool* outIsCustomInterval, int32_t shotCount2)
{
	if (outIsCustomInterval) *outIsCustomInterval = false;
	if (!gActiveConfig.enabled)
		return static_cast<float>(std::max(1, vanillaLaunchRate));

	EffectivePlantAdvancedStats s = GetEffectivePlantAdvancedStats(seedType);
	if (s.attackIntervalSec >= 0.0099f)
	{
		if (outIsCustomInterval) *outIsCustomInterval = true;
		float baseTicks = std::clamp(s.attackIntervalSec, 0.01f, 5.0f) * 100.0f;
		float curRate = GetEffectivePlantFireRateMultiplier(seedType, shotCount1, shotCount2);
		float growthRatio = std::max(1.0f, curRate / std::max(0.1f, s.baseFireRateMult));
		return std::max(0.16f, baseTicks / growthRatio);
	}

	float rateMult = GetEffectivePlantFireRateMultiplier(seedType, shotCount1, shotCount2);
	return static_cast<float>(std::max(1, vanillaLaunchRate)) / std::max(0.1f, rateMult);
}

float GetEffectivePlantDamageMultiplier(SeedType seedType, int32_t shotCount1, bool rollCrit, bool* outIsCrit, int32_t shotCount2)
{
	if (outIsCrit) *outIsCrit = false;
	if (!gActiveConfig.enabled)
		return 1.0f;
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
		double maxCap = std::min(5000.0, std::max({static_cast<double>(s1.maxDamageMult), static_cast<double>(s2.maxDamageMult), val}));
		val = std::clamp(val * val2, 0.1, maxCap);
	}

	EffectivePlantAdvancedStats combined = GetEffectivePlantAdvancedStats(seedType);
	if (rollCrit && combined.critChancePct > 0)
	{
		thread_local std::mt19937 critRng{std::random_device{}()};
		std::uniform_int_distribution<int> dist(0, 99);
		if (dist(critRng) < combined.critChancePct)
		{
			val *= static_cast<double>(combined.critDamageMult);
			if (outIsCrit) *outIsCrit = true;
		}
	}
	return static_cast<float>(std::clamp(val, 0.1, 20000.0));
}

int32_t GetEffectivePlantLaunchRate(SeedType seedType, int32_t vanillaRate)
{
	if (!gActiveConfig.enabled || vanillaRate <= 0)
		return vanillaRate;
	float rateMult = GetEffectivePlantFireRateMultiplier(seedType, 0);
	int32_t result = static_cast<int32_t>(std::lround(vanillaRate / rateMult));
	return std::max(1, result);
}

int32_t GetEffectivePlantDamage(SeedType sourceSeedType, int32_t vanillaDamage)
{
	if (!gActiveConfig.enabled || vanillaDamage <= 0)
		return vanillaDamage;
	float mult = GetEffectivePlantDamageMultiplier(sourceSeedType, 0, false, nullptr);
	int32_t scaled = static_cast<int32_t>(std::lround(vanillaDamage * mult));
	return std::max(1, scaled);
}

int32_t GetEffectiveZombieHealth(ZombieType zombieType, int32_t vanillaHp, bool isBody)
{
	if (!gActiveConfig.enabled || vanillaHp <= 0)
		return vanillaHp;
	int idx = static_cast<int>(zombieType);
	if (isBody && idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
	{
		if (gActiveConfig.zombies[idx].bodyHealth > 0)
			return gActiveConfig.zombies[idx].bodyHealth;
	}
	float mult = gActiveConfig.zombieHpMult;
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
	{
		if (gActiveConfig.zombies[idx].hpMult > 0.0f)
			mult = gActiveConfig.zombies[idx].hpMult;
	}
	if (GetEffectiveGameplayMode() == CustomGameplayMode::HARDCORE_HORDE)
		mult *= 1.25f;
	int32_t scaled = static_cast<int32_t>(std::lround(vanillaHp * mult));
	return std::clamp(scaled, 10, 999999);
}

float GetEffectiveZombieSpeedMultiplier(ZombieType zombieType)
{
	if (!gActiveConfig.enabled)
		return 1.0f;
	float mult = gActiveConfig.zombieSpeedMult;
	int idx = static_cast<int>(zombieType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
	{
		if (gActiveConfig.zombies[idx].speedMult > 0.0f)
			mult = gActiveConfig.zombies[idx].speedMult;
	}
	if (GetEffectiveGameplayMode() == CustomGameplayMode::HARDCORE_HORDE)
		mult *= 1.15f;
	return std::clamp(mult, 0.1f, 6.0f);
}

float GetEffectiveZombieSpeed(ZombieType zombieType, float vanillaVelX)
{
	return vanillaVelX * GetEffectiveZombieSpeedMultiplier(zombieType);
}

int32_t GetEffectiveZombieBiteDamage(ZombieType zombieType, int32_t vanillaDamage)
{
	if (!gActiveConfig.enabled || vanillaDamage <= 0)
		return vanillaDamage;
	float mult = gActiveConfig.zombieDamageMult;
	int idx = static_cast<int>(zombieType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
	{
		if (gActiveConfig.zombies[idx].damageMult > 0.0f)
			mult = gActiveConfig.zombies[idx].damageMult;
	}
	int32_t scaled = static_cast<int32_t>(std::lround(vanillaDamage * mult));
	return std::max(1, scaled);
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
