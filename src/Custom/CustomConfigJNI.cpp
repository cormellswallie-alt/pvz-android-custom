/*
 * JNI bridge for live Android custom gameplay configuration.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

#ifdef __ANDROID__

#include <jni.h>
#include <string>
#include "CustomConfig.h"

#ifdef PVZP_VULKAN
#include "graphics/VkRenderer.h"
#endif
extern "C"
{

JNIEXPORT jboolean JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeUsingVulkan(JNIEnv*, jclass)
{
#ifdef PVZP_VULKAN
    return Sexy::Vulkan::active() ? JNI_TRUE : JNI_FALSE;
#else
    return JNI_FALSE;
#endif
}

JNIEXPORT jboolean JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeApplyConfigJson(
	JNIEnv* env, jclass /*clazz*/, jstring jsonStr)
{
	if (!jsonStr)
		return JNI_FALSE;
	const char* chars = env->GetStringUTFChars(jsonStr, nullptr);
	if (!chars)
		return JNI_FALSE;
	std::string str(chars);
	env->ReleaseStringUTFChars(jsonStr, chars);
	bool ok = PvzCustom::ApplyCustomConfigJson(str, true);
	return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeGetConfigJson(
	JNIEnv* env, jclass /*clazz*/)
{
	std::string json = PvzCustom::ExportCustomConfigJson();
	return env->NewStringUTF(json.c_str());
}

JNIEXPORT void JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeAddSun(
	JNIEnv* /*env*/, jclass /*clazz*/, jlong amount)
{
	PvzCustom::RequestAddSun(static_cast<int64_t>(amount));
}

JNIEXPORT void JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeRefreshCooldowns(
	JNIEnv* /*env*/, jclass /*clazz*/)
{
	PvzCustom::RequestRefreshCooldowns();
}

JNIEXPORT void JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeSkipToNextWave(
	JNIEnv* /*env*/, jclass /*clazz*/)
{
	PvzCustom::RequestSkipToNextWave();
}

JNIEXPORT void JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeKillAllZombies(
	JNIEnv* /*env*/, jclass /*clazz*/)
{
	PvzCustom::RequestKillAllZombies();
}

JNIEXPORT void JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeClearZombiesInRow(
	JNIEnv* /*env*/, jclass /*clazz*/, jint row)
{
	PvzCustom::RequestClearZombiesInRow(static_cast<int32_t>(row));
}

JNIEXPORT void JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeSpawnZombies(
	JNIEnv* /*env*/, jclass /*clazz*/, jint row, jint zombieType, jint count)
{
	PvzCustom::RequestSpawnZombies(static_cast<int32_t>(row), static_cast<int32_t>(zombieType), static_cast<int32_t>(count));
}

JNIEXPORT void JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeSetPauseZombieSpawning(
	JNIEnv* /*env*/, jclass /*clazz*/, jboolean paused)
{
	PvzCustom::RequestSetPauseZombieSpawning(paused != JNI_FALSE);
}

JNIEXPORT jboolean JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeIsPauseZombieSpawning(
	JNIEnv* /*env*/, jclass /*clazz*/)
{
	return PvzCustom::IsPauseZombieSpawningEnabled() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeHealAllPlants(
	JNIEnv* /*env*/, jclass /*clazz*/)
{
	PvzCustom::RequestHealAllPlants();
}

JNIEXPORT void JNICALL
Java_io_github_wszqkzqk_pvzportable_CustomConfigBridge_nativeRestartLevel(
	JNIEnv* /*env*/, jclass /*clazz*/)
{
	PvzCustom::RequestRestartLevel();
}

} // extern "C"

#endif
