/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.patches.music.misc.alarm

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterWithin
import app.morphe.patcher.methodCall

/**
 * The media session's framework callback, which passes the commands of other apps, such as Android Auto,
 * to YTM's media session callback. It is the only framework callback of YTM that plays a media ID.
 */
internal object MediaSessionPlayFromMediaIdFingerprint : Fingerprint(
    superclass = $$"Landroid/media/session/MediaSession$Callback;",
    name = "onPlayFromMediaId",
    returnType = "V",
    parameters = listOf("Ljava/lang/String;", "Landroid/os/Bundle;"),
)

internal object MediaSessionPauseFingerprint : Fingerprint(
    classFingerprint = MediaSessionPlayFromMediaIdFingerprint,
    name = "onPause",
    returnType = "V",
    parameters = listOf(),
)

internal object MediaSessionStopFingerprint : Fingerprint(
    classFingerprint = MediaSessionPlayFromMediaIdFingerprint,
    name = "onStop",
    returnType = "V",
    parameters = listOf(),
)

/** Creates the AudioTrack of the ExoPlayer audio sink. */
internal object AudioTrackBuilderFingerprint : Fingerprint(
    filters = listOf(
        methodCall(
            definingClass = $$"Landroid/media/AudioTrack$Builder;",
            name = "setAudioAttributes",
            parameters = listOf("Landroid/media/AudioAttributes;"),
            returnType = $$"Landroid/media/AudioTrack$Builder;",
        ),
        methodCall(
            definingClass = $$"Landroid/media/AudioTrack$Builder;",
            name = "setAudioFormat",
            location = MatchAfterWithin(5),
        ),
    )
)
