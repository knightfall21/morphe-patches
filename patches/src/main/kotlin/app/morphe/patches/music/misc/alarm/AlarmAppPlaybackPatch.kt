/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.patches.music.misc.alarm

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.addInstructionsAtControlFlowLabel
import app.morphe.patcher.util.registersUsed
import app.morphe.patches.music.misc.androidauto.androidAutoThirdPartyAppsPatch
import app.morphe.patches.music.misc.extension.sharedExtensionPatch
import app.morphe.patches.music.shared.Constants.COMPATIBILITY_YOUTUBE_MUSIC

private const val EXTENSION_CLASS =
    "Lapp/morphe/extension/music/patches/AlarmAppPlaybackPatch;"

@Suppress("unused")
val alarmAppPlaybackPatch = patch(
    name = "Alarm app playback",
    description = "Lets an alarm app play a playlist as its alarm sound: in order, at alarm volume, and on the " +
            "speaker even when headphones are connected. The alarm app browses the Library like a third-party " +
            "Android Auto app.",
) {
    dependsOn(
        sharedExtensionPatch,
        androidAutoThirdPartyAppsPatch,
    )

    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    execute {
        // The alarm app plays "morphe:alarm:playlist:<playlist ID>", with a binder of its own in the
        // extras. The extension turns it into the media ID of that playlist and starts alarm playback,
        // which lasts while the alarm app lives. Any other media ID ends alarm playback.
        MediaSessionPlayFromMediaIdFingerprint.method.addInstructions(
            0,
            """
                invoke-static/range { p1 .. p2 }, $EXTENSION_CLASS->onPlayFromMediaId(Ljava/lang/String;Landroid/os/Bundle;)Ljava/lang/String;
                move-result-object p1
            """
        )

        // Pausing or stopping from another app, such as when the alarm is dismissed, ends alarm playback.
        arrayOf(MediaSessionPauseFingerprint, MediaSessionStopFingerprint).forEach { fingerprint ->
            fingerprint.method.addInstruction(0, "invoke-static { }, $EXTENSION_CLASS->onPlaybackStopped()V")
        }

        // During alarm playback, each new AudioTrack of the player is created on the alarm stream.
        AudioTrackBuilderFingerprint.let {
            val setAttributesCall = it.instructionMatches.first()
            val attributesRegister = setAttributesCall.instruction.registersUsed[1]

            it.method.addInstructionsAtControlFlowLabel(
                setAttributesCall.index,
                """
                    invoke-static/range { v$attributesRegister .. v$attributesRegister }, $EXTENSION_CLASS->audioAttributes(Landroid/media/AudioAttributes;)Landroid/media/AudioAttributes;
                    move-result-object v$attributesRegister
                """
            )
        }
    }
}
