package com.example.xshield.childagent

import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Single source of truth for which Firebase project (shard) owns which data path.
 *
 * The whole point: parent and child must NEVER disagree about where a channel lives.
 * Every cross-app read/write should resolve its database through [Routes.ref] (RTDB) or
 * [Routes.firestore] (Firestore) instead of calling getXxxDb()/getXxxFirestore() ad-hoc at
 * the call site. That makes a misroute (write to project A, read from project B) impossible.
 *
 * IMPORTANT: this file is intentionally kept IDENTICAL (apart from the package line) in both
 * the :app and :childagent modules. If you change one, change the other. The unit test
 * `RoutesParityTest` guards against drift.
 */

/** RTDB shards — one per Firebase project / realtime database. */
enum class Shard(val db: () -> FirebaseDatabase) {
    DEFAULT({ FirebaseConfigManager.getDefaultDb() }),
    SYNC   ({ FirebaseConfigManager.getSyncDb() }),
    WEBRTC ({ FirebaseConfigManager.getWebRtcDb() }),
    MEDIA  ({ FirebaseConfigManager.getMediaDb() }),
}

/** Firestore shards. */
enum class FsShard(val fs: () -> FirebaseFirestore) {
    DEFAULT({ FirebaseConfigManager.getDefaultFirestore() }),
    SYNC   ({ FirebaseConfigManager.getSyncFirestore() }),
    MEDIA  ({ FirebaseConfigManager.getMediaFirestore() }),
}

object Routes {

    /** Top-level RTDB node -> owning project. THE table. Keep it in sync on both apps. */
    val rtdbMap: Map<String, Shard> = mapOf(
        "status"           to Shard.DEFAULT,
        "devices"          to Shard.DEFAULT,
        "live_locations"   to Shard.DEFAULT,
        "pairing"          to Shard.DEFAULT,
        "blocking"         to Shard.SYNC,
        "live_sms_logs"    to Shard.SYNC,
        "live_call_logs"   to Shard.SYNC,
        "alerts"           to Shard.SYNC,
        "keylogs"          to Shard.SYNC,
        "fcm_tokens"       to Shard.DEFAULT,
        "webrtc_signaling" to Shard.WEBRTC,
        "live_stream"      to Shard.WEBRTC,
        "files"            to Shard.MEDIA,
        "screenshots"      to Shard.MEDIA,
        "captured_photos"  to Shard.MEDIA,
        "browser_history"  to Shard.SYNC,
    )

    /** Firestore subcollection (under devices/{id}) -> owning project. */
    val firestoreMap: Map<String, FsShard> = mapOf(
        "sms"             to FsShard.SYNC,
        "contacts"        to FsShard.SYNC,
        "apps"            to FsShard.SYNC,
        "blocking"        to FsShard.SYNC,
        "photos"          to FsShard.MEDIA,
        "location"        to FsShard.DEFAULT,
    )

    /** Resolve an RTDB reference for [path] through the shard table. */
    fun ref(path: String): DatabaseReference = shardFor(path).db().getReference(path)

    fun shardFor(path: String): Shard {
        val clean = path.trimStart('/')
        val seg = clean.split("/")
        return when (seg[0]) {
            // Internal RTDB meta-paths (.info/connected, .info/serverTimeOffset) live on default.
            ".info" -> Shard.DEFAULT
            // `commands` is split by subtype: commands/{deviceId}/{subtype}/...
            "commands" -> when (seg.getOrNull(2)) {
                "stream", "gestures" -> Shard.WEBRTC
                "fileExplorer"       -> Shard.MEDIA
                else                 -> Shard.DEFAULT   // instant, forceSyncRequestedAt, ...
            }
            // `status` is mostly DEFAULT, but the fileExplorer subtree lives on the MEDIA project.
            "status" -> if (seg.getOrNull(2) == "fileExplorer") Shard.MEDIA else Shard.DEFAULT
            else -> rtdbMap[seg[0]]
                ?: error("Unrouted RTDB node '${seg[0]}' for path '$path' — add it to Routes.rtdbMap")
        }
    }

    /** Resolve the Firestore instance that owns a given device subcollection. */
    fun firestore(subcollection: String): FirebaseFirestore =
        (firestoreMap[subcollection]
            ?: error("Unrouted Firestore subcollection '$subcollection' — add it to Routes.firestoreMap")).fs()
}
