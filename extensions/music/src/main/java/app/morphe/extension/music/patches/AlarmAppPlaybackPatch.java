/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.extension.music.patches;

import android.media.AudioAttributes;
import android.os.SystemClock;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;

/**
 * Lets an alarm app wake the user with a playlist.
 * <p>
 * The alarm app browses YTM like a third-party Android Auto app ({@link AndroidAutoThirdPartyAppsPatch}),
 * reads the playlist IDs of the Library playlists ({@link AndroidAutoPatch#PLAYLIST_ID_EXTRA}),
 * and at alarm time asks the media session to play {@code morphe:alarm:playlist:<playlist ID>}.
 * The playlist then plays in order on the alarm stream: at alarm volume, and on the speaker
 * even when headphones are connected.
 */
@SuppressWarnings("unused")
public final class AlarmAppPlaybackPatch {

    /** Media ID of an alarm request, followed by the ID of the playlist to play. */
    static final String ALARM_PLAYLIST_MEDIA_ID_PREFIX = "morphe:alarm:playlist:";

    /**
     * Alarm playback ends when another app pauses or stops the session, or after this long,
     * so normal playback never stays on the alarm stream if the alarm app does not stop it.
     */
    static final long ALARM_PLAYBACK_MAX_MS = 15 * 60 * 1000;

    /** {@link SystemClock#elapsedRealtime()} when alarm playback ends, or 0 without alarm playback. */
    private static volatile long alarmPlaybackEndsAt;

    private AlarmAppPlaybackPatch() {
    }

    /**
     * Injection point. Called first when another app asks the media session to play a media ID.
     *
     * @return The media ID for YTM to play.
     */
    @Nullable
    public static String onPlayFromMediaId(@Nullable String mediaId) {
        try {
            String playlistId = alarmPlaylistId(mediaId);
            if (playlistId == null) {
                endAlarmPlayback();
                return mediaId;
            }

            String playlistMediaId = AndroidAutoPatch.createPlaylistMediaId(playlistId);
            if (playlistMediaId == null) {
                Logger.printInfo(() -> "Could not create the media ID of playlist: " + playlistId);
                endAlarmPlayback();
                return mediaId;
            }

            startAlarmPlayback(SystemClock.elapsedRealtime());
            Logger.printDebug(() -> "Alarm playback of playlist: " + playlistId);
            return playlistMediaId;
        } catch (Exception ex) {
            Logger.printException(() -> "onPlayFromMediaId failure", ex);
            return mediaId;
        }
    }

    /**
     * Injection point. Called when another app pauses or stops the media session.
     */
    public static void onPlaybackStopped() {
        endAlarmPlayback();
    }

    /**
     * Injection point. Called with the audio attributes of each new AudioTrack of the player.
     *
     * @return The attributes to create the AudioTrack with: the alarm stream during alarm playback.
     */
    public static AudioAttributes audioAttributes(AudioAttributes attributes) {
        try {
            if (isAlarmPlayback(SystemClock.elapsedRealtime())) {
                Logger.printDebug(() -> "Playing on the alarm stream");
                return new AudioAttributes.Builder(attributes)
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .build();
            }
        } catch (Exception ex) {
            Logger.printException(() -> "audioAttributes failure", ex);
        }
        return attributes;
    }

    /**
     * @return The playlist ID of an alarm request, or null if the media ID is not one.
     */
    @Nullable
    static String alarmPlaylistId(@Nullable String mediaId) {
        if (mediaId == null || !mediaId.startsWith(ALARM_PLAYLIST_MEDIA_ID_PREFIX)) {
            return null;
        }
        String playlistId = mediaId.substring(ALARM_PLAYLIST_MEDIA_ID_PREFIX.length());
        return playlistId.isEmpty() ? null : playlistId;
    }

    static void startAlarmPlayback(long nowMs) {
        alarmPlaybackEndsAt = nowMs + ALARM_PLAYBACK_MAX_MS;
    }

    static void endAlarmPlayback() {
        alarmPlaybackEndsAt = 0;
    }

    static boolean isAlarmPlayback(long nowMs) {
        final long endsAt = alarmPlaybackEndsAt;
        return endsAt != 0 && nowMs < endsAt;
    }
}
