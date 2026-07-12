package com.example.xshield.childagent

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Locks down the canonical routing table. This test MUST be identical to the one in the :app
 * module. If the two FirebaseRoutes.kt copies ever drift, one of these tests fails — which is
 * exactly the parent<->child misroute class we are preventing.
 *
 * shardFor() is a pure function (it never touches Firebase), so this is a fast JVM unit test.
 */
class RoutesParityTest {

    private val id = "device123"

    @Test fun status_is_default() = assertEquals(Shard.DEFAULT, Routes.shardFor("status/$id"))
    @Test fun status_fileExplorer_is_media() =
        assertEquals(Shard.MEDIA, Routes.shardFor("status/$id/fileExplorer/currentDir"))
    @Test fun devices_is_default() = assertEquals(Shard.DEFAULT, Routes.shardFor("devices/$id"))
    @Test fun live_locations_is_default() = assertEquals(Shard.DEFAULT, Routes.shardFor("live_locations/$id"))
    @Test fun pairing_is_default() = assertEquals(Shard.DEFAULT, Routes.shardFor("pairing/code"))

    @Test fun commands_instant_is_default() =
        assertEquals(Shard.DEFAULT, Routes.shardFor("commands/$id/instant/lock/active"))
    @Test fun commands_forceSync_is_default() =
        assertEquals(Shard.DEFAULT, Routes.shardFor("commands/$id/forceSyncRequestedAt"))
    @Test fun commands_stream_is_webrtc() =
        assertEquals(Shard.WEBRTC, Routes.shardFor("commands/$id/stream/active"))
    @Test fun commands_gestures_is_webrtc() =
        assertEquals(Shard.WEBRTC, Routes.shardFor("commands/$id/gestures"))
    @Test fun commands_fileExplorer_is_media() =
        assertEquals(Shard.MEDIA, Routes.shardFor("commands/$id/fileExplorer"))

    @Test fun blocking_is_sync() = assertEquals(Shard.SYNC, Routes.shardFor("blocking/$id/calls"))
    @Test fun live_sms_logs_is_sync() = assertEquals(Shard.SYNC, Routes.shardFor("live_sms_logs/$id/msg1"))
    @Test fun live_call_logs_is_sync() = assertEquals(Shard.SYNC, Routes.shardFor("live_call_logs/$id"))
    @Test fun alerts_is_sync() = assertEquals(Shard.SYNC, Routes.shardFor("alerts/$id/a1"))
    @Test fun keylogs_is_sync() = assertEquals(Shard.SYNC, Routes.shardFor("keylogs/$id/k1"))
    @Test fun fcm_tokens_is_default() = assertEquals(Shard.DEFAULT, Routes.shardFor("fcm_tokens/$id/parent"))

    @Test fun webrtc_signaling_is_webrtc() = assertEquals(Shard.WEBRTC, Routes.shardFor("webrtc_signaling/$id"))
    @Test fun live_stream_is_webrtc() = assertEquals(Shard.WEBRTC, Routes.shardFor("live_stream/$id"))

    @Test fun files_is_media() = assertEquals(Shard.MEDIA, Routes.shardFor("files/$id/items/x"))
    @Test fun screenshots_is_media() = assertEquals(Shard.MEDIA, Routes.shardFor("screenshots/$id/123"))
    @Test fun captured_photos_is_media() = assertEquals(Shard.MEDIA, Routes.shardFor("captured_photos/$id"))

    @Test fun info_paths_are_default() = assertEquals(Shard.DEFAULT, Routes.shardFor(".info/connected"))

    @Test fun browser_history_is_sync() = assertEquals(Shard.SYNC, Routes.shardFor("browser_history/$id"))

    @Test fun firestore_subcollections_match() {
        assertEquals(FsShard.SYNC, Routes.firestoreMap["sms"])
        assertEquals(FsShard.SYNC, Routes.firestoreMap["contacts"])
        assertEquals(FsShard.SYNC, Routes.firestoreMap["apps"])
        assertEquals(FsShard.SYNC, Routes.firestoreMap["blocking"])
        assertEquals(FsShard.MEDIA, Routes.firestoreMap["photos"])
        assertEquals(FsShard.DEFAULT, Routes.firestoreMap["location"])
    }
}
