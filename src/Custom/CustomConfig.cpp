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
std::atomic<bool> gPendingViewportRefresh{false};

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

void ClampConfig(CustomGameplayConfig& c)
{
	c.gameplayMode = std::clamp(c.gameplayMode, 0, 4);
	if (c.initialSun != -1)
		c.initialSun = std::clamp(c.initialSun, 0, 9990);
	c.gameSpeed = std::clamp(c.gameSpeed, 0.5f, 4.0f);
	c.cooldownMult = std::clamp(c.cooldownMult, 0.05f, 3.0f);
	c.sunDropIntervalMult = std::clamp(c.sunDropIntervalMult, 0.2f, 3.0f);
	c.sunValuePercent = std::clamp(c.sunValuePercent, 50, 400);
	if (c.seedSlotsOverride != 0)
		c.seedSlotsOverride = std::clamp(c.seedSlotsOverride, 6, 10);
	c.waveDensityMult = std::clamp(c.waveDensityMult, 0.3f, 4.0f);
	c.waveCountMult = std::clamp(c.waveCountMult, 0.5f, 2.0f);

	c.plantCostMult = std::clamp(c.plantCostMult, 0.0f, 3.0f);
	c.plantHpMult = std::clamp(c.plantHpMult, 0.2f, 10.0f);
	c.plantDamageMult = std::clamp(c.plantDamageMult, 0.2f, 10.0f);
	c.plantFireRateMult = std::clamp(c.plantFireRateMult, 0.2f, 5.0f);

	c.zombieHpMult = std::clamp(c.zombieHpMult, 0.2f, 10.0f);
	c.zombieSpeedMult = std::clamp(c.zombieSpeedMult, 0.2f, 4.0f);
	c.zombieDamageMult = std::clamp(c.zombieDamageMult, 0.2f, 10.0f);

	for (int i = 0; i < CustomGameplayConfig::MAX_PLANT_TYPES; ++i)
	{
		auto& p = c.plants[i];
		if (p.cost >= 0) p.cost = std::clamp(p.cost, 0, 5000);
		if (p.refreshTime >= 0) p.refreshTime = std::clamp(p.refreshTime, 0, 30000);
		if (p.maxHealth >= 0) p.maxHealth = std::clamp(p.maxHealth, 10, 50000);
		if (p.damageMult >= 0.0f) p.damageMult = std::clamp(p.damageMult, 0.1f, 10.0f);
		if (p.fireRateMult >= 0.0f) p.fireRateMult = std::clamp(p.fireRateMult, 0.2f, 5.0f);
	}
	for (int i = 0; i < CustomGameplayConfig::MAX_ZOMBIE_TYPES; ++i)
	{
		auto& z = c.zombies[i];
		if (z.bodyHealth >= 0) z.bodyHealth = std::clamp(z.bodyHealth, 10, 100000);
		if (z.hpMult >= 0.0f) z.hpMult = std::clamp(z.hpMult, 0.1f, 10.0f);
		if (z.speedMult >= 0.0f) z.speedMult = std::clamp(z.speedMult, 0.2f, 4.0f);
		if (z.damageMult >= 0.0f) z.damageMult = std::clamp(z.damageMult, 0.1f, 10.0f);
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
		if (k == "cost" && p.ParseNumber(num)) out.cost = static_cast<int32_t>(std::lround(num));
		else if (k == "refreshTime" && p.ParseNumber(num)) out.refreshTime = static_cast<int32_t>(std::lround(num));
		else if (k == "maxHealth" && p.ParseNumber(num)) out.maxHealth = static_cast<int32_t>(std::lround(num));
		else if (k == "damageMult" && p.ParseNumber(num)) out.damageMult = static_cast<float>(num);
		else if (k == "fireRateMult" && p.ParseNumber(num)) out.fireRateMult = static_cast<float>(num);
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
		else if (key == "gameSpeed" && p.ParseNumber(dVal)) parsed.gameSpeed = static_cast<float>(dVal);
		else if (key == "autoCollectSun" && p.ParseBool(bVal)) parsed.autoCollectSun = bVal;
		else if (key == "noCooldown" && p.ParseBool(bVal)) parsed.noCooldown = bVal;
		else if (key == "cooldownMult" && p.ParseNumber(dVal)) parsed.cooldownMult = static_cast<float>(dVal);
		else if (key == "sunDropIntervalMult" && p.ParseNumber(dVal)) parsed.sunDropIntervalMult = static_cast<float>(dVal);
		else if (key == "sunValuePercent" && p.ParseNumber(dVal)) parsed.sunValuePercent = static_cast<int32_t>(std::lround(dVal));
		else if (key == "seedSlotsOverride" && p.ParseNumber(dVal)) parsed.seedSlotsOverride = static_cast<int32_t>(std::lround(dVal));
		else if (key == "waveDensityMult" && p.ParseNumber(dVal)) parsed.waveDensityMult = static_cast<float>(dVal);
		else if (key == "waveCountMult" && p.ParseNumber(dVal)) parsed.waveCountMult = static_cast<float>(dVal);
		else if (key == "plantCostMult" && p.ParseNumber(dVal)) parsed.plantCostMult = static_cast<float>(dVal);
		else if (key == "plantHpMult" && p.ParseNumber(dVal)) parsed.plantHpMult = static_cast<float>(dVal);
		else if (key == "plantDamageMult" && p.ParseNumber(dVal)) parsed.plantDamageMult = static_cast<float>(dVal);
		else if (key == "plantFireRateMult" && p.ParseNumber(dVal)) parsed.plantFireRateMult = static_cast<float>(dVal);
		else if (key == "zombieHpMult" && p.ParseNumber(dVal)) parsed.zombieHpMult = static_cast<float>(dVal);
		else if (key == "zombieSpeedMult" && p.ParseNumber(dVal)) parsed.zombieSpeedMult = static_cast<float>(dVal);
		else if (key == "zombieDamageMult" && p.ParseNumber(dVal)) parsed.zombieDamageMult = static_cast<float>(dVal);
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

std::string SerializeConfigJson(const CustomGameplayConfig& c)
{
	std::ostringstream os;
	os << std::fixed << std::setprecision(2);
	os << "{\n";
	os << "  \"enabled\": " << (c.enabled ? "true" : "false") << ",\n";
	os << "  \"stretchFullscreen\": " << (c.stretchFullscreen ? "true" : "false") << ",\n";
	os << "  \"gameplayMode\": " << c.gameplayMode << ",\n";
	os << "  \"initialSun\": " << c.initialSun << ",\n";
	os << "  \"gameSpeed\": " << c.gameSpeed << ",\n";
	os << "  \"autoCollectSun\": " << (c.autoCollectSun ? "true" : "false") << ",\n";
	os << "  \"noCooldown\": " << (c.noCooldown ? "true" : "false") << ",\n";
	os << "  \"cooldownMult\": " << c.cooldownMult << ",\n";
	os << "  \"sunDropIntervalMult\": " << c.sunDropIntervalMult << ",\n";
	os << "  \"sunValuePercent\": " << c.sunValuePercent << ",\n";
	os << "  \"seedSlotsOverride\": " << c.seedSlotsOverride << ",\n";
	os << "  \"waveDensityMult\": " << c.waveDensityMult << ",\n";
	os << "  \"waveCountMult\": " << c.waveCountMult << ",\n";
	os << "  \"plantCostMult\": " << c.plantCostMult << ",\n";
	os << "  \"plantHpMult\": " << c.plantHpMult << ",\n";
	os << "  \"plantDamageMult\": " << c.plantDamageMult << ",\n";
	os << "  \"plantFireRateMult\": " << c.plantFireRateMult << ",\n";
	os << "  \"zombieHpMult\": " << c.zombieHpMult << ",\n";
	os << "  \"zombieSpeedMult\": " << c.zombieSpeedMult << ",\n";
	os << "  \"zombieDamageMult\": " << c.zombieDamageMult << ",\n";

	os << "  \"plants\": {";
	bool firstPlant = true;
	for (int i = 0; i < CustomGameplayConfig::MAX_PLANT_TYPES; ++i)
	{
		const auto& p = c.plants[i];
		if (p.cost == -1 && p.refreshTime == -1 && p.maxHealth == -1 && p.damageMult < 0.0f && p.fireRateMult < 0.0f)
			continue;
		if (!firstPlant) os << ",";
		firstPlant = false;
		os << "\n    \"" << i << "\": {"
		   << "\"cost\": " << p.cost
		   << ", \"refreshTime\": " << p.refreshTime
		   << ", \"maxHealth\": " << p.maxHealth
		   << ", \"damageMult\": " << p.damageMult
		   << ", \"fireRateMult\": " << p.fireRateMult
		   << "}";
	}
	os << (firstPlant ? "},\n" : "\n  },\n");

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

int32_t ConsumePendingAddSun()
{
	return gPendingAddSun.exchange(0, std::memory_order_acq_rel);
}

bool ConsumePendingRefreshCooldowns()
{
	return gPendingRefreshCooldowns.exchange(false, std::memory_order_acq_rel);
}

bool ConsumePendingViewportRefresh()
{
	return gPendingViewportRefresh.exchange(false, std::memory_order_acq_rel);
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
	return std::clamp(speed, 0.5f, 4.0f);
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

int32_t GetEffectiveInitialSun(int32_t vanillaSun)
{
	if (!gActiveConfig.enabled)
		return vanillaSun;
	if (gActiveConfig.initialSun >= 0)
		return std::clamp(gActiveConfig.initialSun, 0, 9990);
	if (GetEffectiveGameplayMode() == CustomGameplayMode::SANDBOX_FUN)
		return std::max(vanillaSun, 2000);
	if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
		return std::max(vanillaSun, 250);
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
	return std::max(60, result);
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

int32_t GetEffectivePlantCost(SeedType seedType, int32_t vanillaCost)
{
	if (!gActiveConfig.enabled)
		return vanillaCost;
	int idx = static_cast<int>(seedType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES)
	{
		if (gActiveConfig.plants[idx].cost >= 0)
			return gActiveConfig.plants[idx].cost;
	}
	if (std::abs(gActiveConfig.plantCostMult - 1.0f) < 0.001f)
		return vanillaCost;
	int32_t raw = static_cast<int32_t>(std::lround(vanillaCost * gActiveConfig.plantCostMult));
	// Round to nearest 5 for crisp PvZ sun values
	int32_t rounded = ((raw + 2) / 5) * 5;
	return std::clamp(rounded, 0, 5000);
}

int32_t GetEffectivePlantRefreshTime(SeedType seedType, int32_t vanillaRefresh)
{
	if (!gActiveConfig.enabled)
		return vanillaRefresh;
	if (IsNoCooldownEnabled())
		return 0;
	int idx = static_cast<int>(seedType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES)
	{
		if (gActiveConfig.plants[idx].refreshTime >= 0)
			return gActiveConfig.plants[idx].refreshTime;
	}
	float mult = gActiveConfig.cooldownMult;
	if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
		mult *= 0.65f;
	int32_t result = static_cast<int32_t>(std::lround(vanillaRefresh * mult));
	return std::max(0, result);
}

int32_t GetEffectivePlantMaxHealth(SeedType seedType, int32_t vanillaHp)
{
	if (!gActiveConfig.enabled || vanillaHp <= 0)
		return vanillaHp;
	int idx = static_cast<int>(seedType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES)
	{
		if (gActiveConfig.plants[idx].maxHealth > 0)
			return gActiveConfig.plants[idx].maxHealth;
	}
	int32_t scaled = static_cast<int32_t>(std::lround(vanillaHp * gActiveConfig.plantHpMult));
	return std::max(10, scaled);
}

int32_t GetEffectivePlantLaunchRate(SeedType seedType, int32_t vanillaRate)
{
	if (!gActiveConfig.enabled || vanillaRate <= 0)
		return vanillaRate;
	float rateMult = gActiveConfig.plantFireRateMult;
	int idx = static_cast<int>(seedType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES)
	{
		if (gActiveConfig.plants[idx].fireRateMult > 0.0f)
			rateMult = gActiveConfig.plants[idx].fireRateMult;
	}
	if (GetEffectiveGameplayMode() == CustomGameplayMode::TURBO_FRENZY)
		rateMult *= 1.25f;
	rateMult = std::clamp(rateMult, 0.2f, 8.0f);
	int32_t result = static_cast<int32_t>(std::lround(vanillaRate / rateMult));
	return std::max(12, result);
}

int32_t GetEffectivePlantDamage(SeedType sourceSeedType, int32_t vanillaDamage)
{
	if (!gActiveConfig.enabled || vanillaDamage <= 0)
		return vanillaDamage;
	float mult = gActiveConfig.plantDamageMult;
	int idx = static_cast<int>(sourceSeedType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_PLANT_TYPES)
	{
		if (gActiveConfig.plants[idx].damageMult > 0.0f)
			mult = gActiveConfig.plants[idx].damageMult;
	}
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
	return std::max(10, scaled);
}

float GetEffectiveZombieSpeed(ZombieType zombieType, float vanillaVelX)
{
	if (!gActiveConfig.enabled)
		return vanillaVelX;
	float mult = gActiveConfig.zombieSpeedMult;
	int idx = static_cast<int>(zombieType);
	if (idx >= 0 && idx < CustomGameplayConfig::MAX_ZOMBIE_TYPES)
	{
		if (gActiveConfig.zombies[idx].speedMult > 0.0f)
			mult = gActiveConfig.zombies[idx].speedMult;
	}
	if (GetEffectiveGameplayMode() == CustomGameplayMode::HARDCORE_HORDE)
		mult *= 1.15f;
	return vanillaVelX * std::clamp(mult, 0.2f, 5.0f);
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
