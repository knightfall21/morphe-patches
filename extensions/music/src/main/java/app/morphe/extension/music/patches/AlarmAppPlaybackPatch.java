/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.extension.music.patches;

import android.media.AudioAttributes;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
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
 * <p>
 * Alarm playback lasts until another app pauses or stops the session or plays something else,
 * as the alarm app does when the alarm is dismissed. An alarm app that sends a binder of its own
 * with the request ({@link #ALARM_TOKEN_EXTRA}) keeps alarm playback for as long as its process
 * lives, so an alarm can ring until it is answered. Without one, alarm playback also ends after
 * {@link #ALARM_PLAYBACK_MAX_MS}.
 * <p>
 * Only AudioTracks created during alarm playback play on the alarm stream. The alarm app should
 * stop the session just before its request: YTM keeps the AudioTrack of paused playback, and
 * would otherwise play the alarm through it, on the media stream.
 */
@SuppressWarnings("unused")
public final class AlarmAppPlaybackPatch {

    /** Media ID of an alarm request, followed by the ID of the playlist to play. */
    static final String ALARM_PLAYLIST_MEDIA_ID_PREFIX = "morphe:alarm:playlist:";

    /**
     * Extras key of an alarm request for a binder of the alarm app. Alarm playback then ends
     * when the alarm app's process dies, so normal playback never stays on the alarm stream
     * after the alarm app crashes or is force stopped.
     */
    static final String ALARM_TOKEN_EXTRA = "app.morphe.music.ALARM_TOKEN";

    /**
     * Without a binder of the alarm app, alarm playback ends after this long, so normal playback
     * never stays on the alarm stream if the alarm app does not stop it.
     */
    static final long ALARM_PLAYBACK_MAX_MS = 15 * 60 * 1000;

    /** The current alarm playback, or null. */
    @Nullable
    private static volatile AlarmPlayback alarmPlayback;

    private AlarmAppPlaybackPatch() {
    }

    /**
     * Injection point. Called first when another app asks the media session to play a media ID.
     *
     * @return The media ID for YTM to play.
     */
    @Nullable
    public static String onPlayFromMediaId(@Nullable String mediaId, @Nullable Bundle extras) {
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

            IBinder token = alarmToken(extras);
            if (startAlarmPlayback(token, SystemClock.elapsedRealtime())) {
                Logger.printDebug(() -> "Alarm playback of playlist: " + playlistId
                        + (token == null ? " (no binder of the alarm app, so for a limited time)" : ""));
            } else {
                Logger.printInfo(() -> "The alarm app is gone; playing playlist as media: " + playlistId);
            }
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

    /**
     * @return The binder the alarm app sent with its request, or null if it sent none.
     */
    @Nullable
    private static IBinder alarmToken(@Nullable Bundle extras) {
        if (extras == null) {
            return null;
        }
        try {
            return extras.getBinder(ALARM_TOKEN_EXTRA);
        } catch (Exception ex) {
            Logger.printException(() -> "Could not read the alarm app's binder", ex);
            return null;
        }
    }

    /**
     * Starts alarm playback, replacing any earlier one: until the alarm app's process dies if it
     * sent a binder ({@code token}), otherwise for at most {@link #ALARM_PLAYBACK_MAX_MS}.
     *
     * @return False if the alarm app's process is gone already, so there is no alarm playback.
     */
    static boolean startAlarmPlayback(@Nullable IBinder token, long nowMs) {
        AlarmPlayback playback = new AlarmPlayback(token, nowMs + ALARM_PLAYBACK_MAX_MS);
        if (token != null) {
            try {
                token.linkToDeath(playback, 0);
            } catch (RemoteException ex) {
                endAlarmPlayback();
                return false;
            }
        }
        replaceAlarmPlayback(playback);
        return true;
    }

    static void endAlarmPlayback() {
        replaceAlarmPlayback(null);
    }

    static boolean isAlarmPlayback(long nowMs) {
        AlarmPlayback playback = alarmPlayback;
        return playback != null && playback.isActive(nowMs);
    }

    private static void replaceAlarmPlayback(@Nullable AlarmPlayback next) {
        AlarmPlayback previous;
        synchronized (AlarmAppPlaybackPatch.class) {
            previous = alarmPlayback;
            alarmPlayback = next;
        }
        if (previous != null && previous != next) {
            previous.unlinkToDeath();
        }
    }

    /** Ends alarm playback if it is still {@code playback}, and not a later one. */
    private static void endAlarmPlayback(AlarmPlayback playback) {
        synchronized (AlarmAppPlaybackPatch.class) {
            if (alarmPlayback == playback) {
                alarmPlayback = null;
            }
        }
    }

    private static final class AlarmPlayback implements IBinder.DeathRecipient {
        /** The alarm app's binder, or null if it sent none. */
        @Nullable
        private final IBinder token;
        /** {@link SystemClock#elapsedRealtime()} when alarm playback ends without a binder. */
        private final long endsAt;

        AlarmPlayback(@Nullable IBinder token, long endsAt) {
            this.token = token;
            this.endsAt = endsAt;
        }

        boolean isActive(long nowMs) {
            return token != null ? token.isBinderAlive() : nowMs < endsAt;
        }

        void unlinkToDeath() {
            if (token == null) {
                return;
            }
            try {
                token.unlinkToDeath(this, 0);
            } catch (RuntimeException ex) {
                // Not linked anymore, as after the alarm app died.
            }
        }

        /** The alarm app's process died. Called on a binder thread. */
        @Override
        public void binderDied() {
            endAlarmPlayback(this);
        }
    }
}
