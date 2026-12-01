/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.extension.music.patches;

import static app.morphe.extension.music.patches.AlarmAppPlaybackPatch.ALARM_PLAYBACK_MAX_MS;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

public class AlarmAppPlaybackPatchTest {

    private static final long START_MS = 1_000;

    @After
    public void endAlarmPlayback() {
        AlarmAppPlaybackPatch.endAlarmPlayback();
    }

    @Test
    public void alarmRequestCarriesThePlaylistId() {
        assertEquals("PLabc_123", AlarmAppPlaybackPatch.alarmPlaylistId("morphe:alarm:playlist:PLabc_123"));
        assertEquals("LM", AlarmAppPlaybackPatch.alarmPlaylistId("morphe:alarm:playlist:LM"));
    }

    @Test
    public void otherMediaIdsAreNotAlarmRequests() {
        assertNull(AlarmAppPlaybackPatch.alarmPlaylistId(null));
        assertNull(AlarmAppPlaybackPatch.alarmPlaylistId(""));
        assertNull(AlarmAppPlaybackPatch.alarmPlaylistId("morphe:aa:library"));
        assertNull(AlarmAppPlaybackPatch.alarmPlaylistId("morphe:alarm:playlist:"));
    }

    @Test
    public void alarmPlaybackLastsAtMostItsMaximumDuration() {
        AlarmAppPlaybackPatch.startAlarmPlayback(START_MS);

        assertTrue(AlarmAppPlaybackPatch.isAlarmPlayback(START_MS));
        assertTrue(AlarmAppPlaybackPatch.isAlarmPlayback(START_MS + ALARM_PLAYBACK_MAX_MS - 1));
        assertFalse(AlarmAppPlaybackPatch.isAlarmPlayback(START_MS + ALARM_PLAYBACK_MAX_MS));
    }

    @Test
    public void pausingOrStoppingEndsAlarmPlayback() {
        AlarmAppPlaybackPatch.startAlarmPlayback(START_MS);
        AlarmAppPlaybackPatch.onPlaybackStopped();

        assertFalse(AlarmAppPlaybackPatch.isAlarmPlayback(START_MS));
    }

    @Test
    public void playingAnotherMediaIdEndsAlarmPlayback() {
        AlarmAppPlaybackPatch.startAlarmPlayback(START_MS);

        assertEquals("other-media-id", AlarmAppPlaybackPatch.onPlayFromMediaId("other-media-id"));
        assertFalse(AlarmAppPlaybackPatch.isAlarmPlayback(START_MS));
    }
}
