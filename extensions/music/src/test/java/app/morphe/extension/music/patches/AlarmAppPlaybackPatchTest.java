/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.extension.music.patches;

import static app.morphe.extension.music.patches.AlarmAppPlaybackPatch.ALARM_PLAYBACK_MAX_MS;
import static app.morphe.extension.music.patches.AlarmAppPlaybackPatch.isAlarmPlayback;
import static app.morphe.extension.music.patches.AlarmAppPlaybackPatch.startAlarmPlayback;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.DeadObjectException;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

import org.junit.After;
import org.junit.Test;

import java.io.FileDescriptor;

public class AlarmAppPlaybackPatchTest {

    private static final long START_MS = 1_000;
    private static final long A_DAY_MS = 24 * 60 * 60 * 1000;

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
    public void withoutABinderAlarmPlaybackLastsAtMostItsMaximumDuration() {
        assertTrue(startAlarmPlayback(null, START_MS));

        assertTrue(isAlarmPlayback(START_MS));
        assertTrue(isAlarmPlayback(START_MS + ALARM_PLAYBACK_MAX_MS - 1));
        assertFalse(isAlarmPlayback(START_MS + ALARM_PLAYBACK_MAX_MS));
    }

    @Test
    public void withABinderAlarmPlaybackLastsUntilTheAlarmAppDies() {
        FakeAlarmApp alarmApp = new FakeAlarmApp();
        assertTrue(startAlarmPlayback(alarmApp, START_MS));

        assertTrue(isAlarmPlayback(START_MS + ALARM_PLAYBACK_MAX_MS));
        assertTrue(isAlarmPlayback(START_MS + A_DAY_MS));

        alarmApp.die();
        assertFalse(isAlarmPlayback(START_MS + A_DAY_MS));
    }

    @Test
    public void theDeathNoticeAloneEndsAlarmPlayback() {
        FakeAlarmApp alarmApp = new FakeAlarmApp();
        startAlarmPlayback(alarmApp, START_MS);

        alarmApp.deathRecipient.binderDied();

        assertFalse(isAlarmPlayback(START_MS));
    }

    @Test
    public void anAlarmAppThatIsGoneAlreadyGetsNoAlarmPlayback() {
        startAlarmPlayback(null, START_MS);
        FakeAlarmApp alarmApp = new FakeAlarmApp();
        alarmApp.die();

        assertFalse(startAlarmPlayback(alarmApp, START_MS));
        assertFalse(isAlarmPlayback(START_MS));
    }

    @Test
    public void pausingOrStoppingEndsAlarmPlayback() {
        startAlarmPlayback(null, START_MS);
        AlarmAppPlaybackPatch.onPlaybackStopped();
        assertFalse(isAlarmPlayback(START_MS));

        FakeAlarmApp alarmApp = new FakeAlarmApp();
        startAlarmPlayback(alarmApp, START_MS);
        AlarmAppPlaybackPatch.onPlaybackStopped();
        assertFalse(isAlarmPlayback(START_MS));
        assertNull("The death recipient is unlinked", alarmApp.deathRecipient);
    }

    @Test
    public void playingAnotherMediaIdEndsAlarmPlayback() {
        startAlarmPlayback(new FakeAlarmApp(), START_MS);

        assertEquals("other-media-id", AlarmAppPlaybackPatch.onPlayFromMediaId("other-media-id", null));
        assertFalse(isAlarmPlayback(START_MS));
    }

    @Test
    public void aNewAlarmRequestReplacesTheEarlierOne() {
        FakeAlarmApp first = new FakeAlarmApp();
        FakeAlarmApp second = new FakeAlarmApp();
        startAlarmPlayback(first, START_MS);
        startAlarmPlayback(second, START_MS);

        assertNull("The earlier death recipient is unlinked", first.deathRecipient);
        first.die();
        assertTrue(isAlarmPlayback(START_MS));
    }

    /** The binder an alarm app sends with its request, as YTM sees it. */
    private static final class FakeAlarmApp implements IBinder {
        private boolean alive = true;
        private DeathRecipient deathRecipient;

        void die() {
            alive = false;
            DeathRecipient recipient = deathRecipient;
            deathRecipient = null;
            if (recipient != null) {
                recipient.binderDied();
            }
        }

        @Override
        public void linkToDeath(DeathRecipient recipient, int flags) throws RemoteException {
            if (!alive) {
                throw new DeadObjectException();
            }
            deathRecipient = recipient;
        }

        @Override
        public boolean unlinkToDeath(DeathRecipient recipient, int flags) {
            if (deathRecipient != recipient) {
                throw new java.util.NoSuchElementException("Not linked");
            }
            deathRecipient = null;
            return true;
        }

        @Override
        public boolean isBinderAlive() {
            return alive;
        }

        @Override
        public boolean pingBinder() {
            return alive;
        }

        @Override
        public String getInterfaceDescriptor() {
            return null;
        }

        @Override
        public IInterface queryLocalInterface(String descriptor) {
            return null;
        }

        @Override
        public void dump(FileDescriptor fd, String[] args) {
        }

        @Override
        public void dumpAsync(FileDescriptor fd, String[] args) {
        }

        @Override
        public boolean transact(int code, Parcel data, Parcel reply, int flags) {
            return false;
        }
    }
}
