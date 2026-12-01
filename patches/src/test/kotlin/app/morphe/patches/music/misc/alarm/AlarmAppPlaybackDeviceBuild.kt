/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

/**
 * APK validation entry point for the Gradle `:patches:validateAlarmAppPlayback` task.
 *
 * Set ANDROID_HOME (or ANDROID_SDK_ROOT) to an Android SDK with build tools, then run:
 * `./gradlew :patches:validateAlarmAppPlayback -PalarmAppPlaybackApk=/absolute/path/music.apk`
 *
 * The task applies Alarm app playback, including the Android Auto patches it depends on.
 * Patch failures and SDK DEX verification failures abort the build.
 *
 * Successful patching and verification do not establish device behavior.
 */
package app.morphe.patches.music.misc.alarm

import app.morphe.patcher.Patcher
import app.morphe.patcher.PatcherConfig
import app.morphe.patcher.dex.SdkDexVerifier
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files

fun main(arguments: Array<String>) {
    require(arguments.size == 1) { "Usage: AlarmAppPlaybackDeviceBuildKt <input-apk>" }

    val input = File(arguments[0]).canonicalFile
    require(input.isFile) { "Input APK does not exist: $input" }

    val sdk =
        System.getenv("ANDROID_HOME")
            ?: System.getenv("ANDROID_SDK_ROOT")
            ?: error("Validation requires ANDROID_HOME or ANDROID_SDK_ROOT for DEX verification")
    val workspace = Files.createTempDirectory("alarm-app-playback-validation")

    Patcher(PatcherConfig(input, workspace.toFile(), verifier = SdkDexVerifier(File(sdk)))).use { patcher ->
        patcher += setOf(alarmAppPlaybackPatch)
        runBlocking {
            patcher().collect { result ->
                result.exception?.let { throw it }
                println("Applied: ${result.patch.name}")
            }
        }

        patcher.get()
        println("Alarm app playback applied and DEX verified with Android SDK tools: $workspace")
    }
}
