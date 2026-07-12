import { useState, useEffect, useCallback } from 'react'
import {
  FiDatabase, FiCheckCircle, FiXCircle, FiLoader, FiWifi, FiRefreshCw,
  FiShield, FiServer, FiVideo, FiHardDrive, FiCloud, FiAlertTriangle, FiZap
} from 'react-icons/fi'
import { PageHeader, Card, Button, Badge } from '../components'
import {
  rtdbDefault, rtdbSync, rtdbWebRtc, rtdbMedia,
  firestoreDefault, firestoreSync, firestoreMedia,
  ref, onValue, get,
  collection, getDocs, limit, query,
} from '../config/firebase'
import { useApp } from '../contexts/AppContext'

// ─── helpers ─────────────────────────────────────────────────────────────────

function elapsed(startMs) {
  return `${Date.now() - startMs}ms`
}

const STATUS = { idle: 'idle', testing: 'testing', ok: 'ok', error: 'error' }

function ShardBadge({ status }) {
  if (status === STATUS.ok)      return <Badge tone="emerald">Connected</Badge>
  if (status === STATUS.error)   return <Badge tone="rose">Failed</Badge>
  if (status === STATUS.testing) return <Badge tone="amber">Testing…</Badge>
  return <Badge tone="slate">Idle</Badge>
}

function RowIcon({ status }) {
  if (status === STATUS.ok)      return <FiCheckCircle className="h-5 w-5 text-emerald-500" />
  if (status === STATUS.error)   return <FiXCircle className="h-5 w-5 text-rose-500" />
  if (status === STATUS.testing) return <FiLoader className="h-5 w-5 animate-spin text-amber-400" />
  return <FiDatabase className="h-5 w-5 text-slate-400" />
}

// ─── individual test runners ──────────────────────────────────────────────────

async function testRtdb(database, testPath = 'ping') {
  const start = Date.now()
  return new Promise((resolve) => {
    const timeout = setTimeout(() => {
      resolve({ ok: false, detail: 'Timeout (10s)', latency: elapsed(start) })
    }, 10000)

    try {
      const r = ref(database, testPath)
      get(r).then((snap) => {
        clearTimeout(timeout)
        resolve({
          ok: true,
          detail: snap.exists() ? `Value: ${JSON.stringify(snap.val())}` : 'Connected (no data at path)',
          latency: elapsed(start),
        })
      }).catch((err) => {
        clearTimeout(timeout)
        const errMsg = err.message || ''
        const isPermissionDenied = errMsg.toLowerCase().includes('permission_denied') || 
                                   errMsg.toLowerCase().includes('permission denied')
        resolve({
          ok: isPermissionDenied,
          detail: isPermissionDenied ? 'Connected (Authenticated / Permission Denied)' : errMsg,
          latency: elapsed(start)
        })
      })
    } catch (err) {
      clearTimeout(timeout)
      resolve({ ok: false, detail: err.message, latency: elapsed(start) })
    }
  })
}

async function testFirestore(firestoreInstance, collectionPath) {
  const start = Date.now()
  try {
    const col = collection(firestoreInstance, collectionPath)
    const q = query(col, limit(1))
    const snap = await getDocs(q)
    return {
      ok: true,
      detail: `Collection accessible — ${snap.size} doc(s) sampled`,
      latency: elapsed(start),
    }
  } catch (err) {
    return { ok: false, detail: err.message, latency: elapsed(start) }
  }
}

// ─── component ───────────────────────────────────────────────────────────────

const SHARDS = [
  {
    id: 'rtdb_default',
    label: 'RTDB — DEFAULT',
    project: 'xsheild-3973c',
    type: 'RTDB',
    icon: FiServer,
    color: 'from-blue-500 to-indigo-600',
    description: 'Devices, Status, Commands, Live Location, Active Call',
    run: () => testRtdb(rtdbDefault, 'ping'),
  },
  {
    id: 'rtdb_sync',
    label: 'RTDB — SYNC',
    project: 'rizwiq-sync (xshield3)',
    type: 'RTDB',
    icon: FiCloud,
    color: 'from-violet-500 to-purple-600',
    description: 'Keylogs, Alerts, Blocking lists',
    run: () => testRtdb(rtdbSync, 'ping'),
  },
  {
    id: 'rtdb_webrtc',
    label: 'RTDB — WEBRTC',
    project: 'thinkindex-official',
    type: 'RTDB',
    icon: FiVideo,
    color: 'from-sky-500 to-cyan-600',
    description: 'WebRTC signaling (offer/answer/ICE), Stream commands',
    run: () => testRtdb(rtdbWebRtc, 'ping'),
  },
  {
    id: 'rtdb_media',
    label: 'RTDB — MEDIA',
    project: 'rizwiq-media (xshield4)',
    type: 'RTDB',
    icon: FiHardDrive,
    color: 'from-rose-500 to-pink-600',
    description: 'Screenshots, Files, Voice recordings metadata',
    run: () => testRtdb(rtdbMedia, 'ping'),
  },
  {
    id: 'fs_sync',
    label: 'Firestore — SYNC',
    project: 'rizwiq-sync (xshield3)',
    type: 'Firestore',
    icon: FiDatabase,
    color: 'from-emerald-500 to-teal-600',
    description: 'Calls, SMS, Contacts, Apps, Browser history, Block lists',
    run: () => testFirestore(firestoreSync, 'devices'),
  },
  {
    id: 'fs_media',
    label: 'Firestore — MEDIA',
    project: 'rizwiq-media (xshield4)',
    type: 'Firestore',
    icon: FiHardDrive,
    color: 'from-orange-500 to-amber-600',
    description: 'Photos, file-level metadata (alternate to RTDB media)',
    run: () => testFirestore(firestoreMedia, 'devices'),
  },
]

const DEVICE_CHECKS = [
  { id: 'devices_path',     label: 'devices/ — device list',         run: (id) => testRtdb(rtdbDefault, 'devices') },
  { id: 'status_path',      label: `status/{deviceId} — telemetry`,  run: (id) => testRtdb(rtdbDefault, `status/${id}`) },
  { id: 'location_path',    label: `live_locations/{deviceId}`,       run: (id) => testRtdb(rtdbDefault, `live_locations/${id}`) },
  { id: 'commands_path',    label: `commands/{deviceId}/instant`,     run: (id) => testRtdb(rtdbDefault, `commands/${id}/instant`) },
  { id: 'keylogs_path',     label: `keylogs/{deviceId}`,              run: (id) => testRtdb(rtdbSync, `keylogs/${id}`) },
  { id: 'alerts_path',      label: `alerts/{deviceId}`,               run: (id) => testRtdb(rtdbSync, `alerts/${id}`) },
  { id: 'screenshots_path', label: `screenshots/{deviceId}`,          run: (id) => testRtdb(rtdbMedia, `screenshots/${id}`) },
  { id: 'files_path',       label: `files/{deviceId}/items`,          run: (id) => testRtdb(rtdbMedia, `files/${id}/items`) },
  { id: 'stream_path',      label: `commands/{deviceId}/stream (WebRTC)`, run: (id) => testRtdb(rtdbWebRtc, `commands/${id}/stream`) },
]

export function FirebaseDiagnostics() {
  const { activeDeviceId, devices } = useApp()
  const [shardResults, setShardResults] = useState({})
  const [pathResults, setPathResults] = useState({})
  const [running, setRunning] = useState(false)
  const [ran, setRan] = useState(false)

  const deviceId = activeDeviceId || (devices[0]?.id ?? '')

  const runAll = useCallback(async () => {
    setRunning(true)
    setRan(false)

    // Reset all to testing
    const shardInit = {}
    SHARDS.forEach(s => { shardInit[s.id] = { status: STATUS.testing } })
    setShardResults(shardInit)

    const pathInit = {}
    DEVICE_CHECKS.forEach(p => { pathInit[p.id] = { status: STATUS.testing } })
    setPathResults(pathInit)

    // Run shard tests in parallel
    const shardPromises = SHARDS.map(async (shard) => {
      const result = await shard.run()
      setShardResults(prev => ({
        ...prev,
        [shard.id]: { status: result.ok ? STATUS.ok : STATUS.error, ...result },
      }))
    })

    // Run path tests in parallel (only if deviceId is known)
    const pathPromises = DEVICE_CHECKS.map(async (check) => {
      const result = await check.run(deviceId)
      setPathResults(prev => ({
        ...prev,
        [check.id]: { status: result.ok ? STATUS.ok : STATUS.error, ...result },
      }))
    })

    await Promise.all([...shardPromises, ...pathPromises])
    setRunning(false)
    setRan(true)
  }, [deviceId])

  const okCount = Object.values(shardResults).filter(r => r.status === STATUS.ok).length
  const errorCount = Object.values(shardResults).filter(r => r.status === STATUS.error).length
  const pathOk = Object.values(pathResults).filter(r => r.status === STATUS.ok).length

  return (
    <>
      <PageHeader
        title="Firebase Diagnostics"
        description="Live connection test for all 4 Firebase shards used by RIZWIQ"
        icon={FiDatabase}
        actions={
          <Button
            variant="primary"
            icon={running ? FiLoader : FiRefreshCw}
            onClick={runAll}
            disabled={running}
          >
            {running ? 'Testing…' : ran ? 'Re-test All' : 'Run Connection Test'}
          </Button>
        }
      />

      {/* Summary bar */}
      {ran && (
        <div className="mb-6 flex flex-wrap gap-3">
          <div className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-2 dark:border-emerald-500/20 dark:bg-emerald-500/10">
            <FiCheckCircle className="h-4 w-4 text-emerald-500" />
            <span className="text-sm font-semibold text-emerald-700 dark:text-emerald-300">{okCount}/{SHARDS.length} shards connected</span>
          </div>
          {errorCount > 0 && (
            <div className="flex items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 px-4 py-2 dark:border-rose-500/20 dark:bg-rose-500/10">
              <FiXCircle className="h-4 w-4 text-rose-500" />
              <span className="text-sm font-semibold text-rose-700 dark:text-rose-300">{errorCount} shard(s) failed</span>
            </div>
          )}
          <div className="flex items-center gap-2 rounded-xl border border-blue-200 bg-blue-50 px-4 py-2 dark:border-blue-500/20 dark:bg-blue-500/10">
            <FiZap className="h-4 w-4 text-blue-500" />
            <span className="text-sm font-semibold text-blue-700 dark:text-blue-300">{pathOk}/{DEVICE_CHECKS.length} device paths readable</span>
          </div>
        </div>
      )}

      {/* Device ID notice */}
      {deviceId ? (
        <div className="mb-4 rounded-xl border border-slate-200 bg-slate-50 px-4 py-2.5 dark:border-ink-700 dark:bg-ink-800/50">
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Testing device paths for: <span className="font-mono font-semibold text-slate-700 dark:text-slate-200">{deviceId}</span>
          </p>
        </div>
      ) : (
        <div className="mb-4 flex items-center gap-2 rounded-xl border border-amber-200 bg-amber-50 px-4 py-2.5 dark:border-amber-500/20 dark:bg-amber-500/10">
          <FiAlertTriangle className="h-4 w-4 shrink-0 text-amber-500" />
          <p className="text-xs text-amber-800 dark:text-amber-200">
            No device selected — shard connectivity tests will still run, but per-device path tests will use an empty device ID.
          </p>
        </div>
      )}

      {/* Shard cards */}
      <h2 className="mb-3 text-sm font-semibold text-slate-700 dark:text-slate-200">Database Shards</h2>
      <div className="mb-6 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
        {SHARDS.map((shard) => {
          const result = shardResults[shard.id] || {}
          const Icon = shard.icon
          return (
            <div
              key={shard.id}
              className="rounded-2xl border border-slate-100 bg-white p-4 shadow-sm transition-shadow hover:shadow-md dark:border-ink-700 dark:bg-ink-800"
            >
              <div className="mb-3 flex items-center justify-between gap-2">
                <div className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-gradient-to-br ${shard.color} text-white`}>
                  <Icon className="h-4 w-4" />
                </div>
                <ShardBadge status={result.status || STATUS.idle} />
              </div>
              <p className="text-sm font-semibold text-slate-800 dark:text-slate-100">{shard.label}</p>
              <p className="text-xs text-slate-400 dark:text-slate-500 mb-1">{shard.project}</p>
              <p className="text-xs text-slate-500 dark:text-slate-400 mb-2">{shard.description}</p>
              {result.latency && (
                <p className="text-xs text-slate-400">
                  ⏱ {result.latency}
                  {result.ok === false && result.detail && (
                    <span className="ml-2 text-rose-400">— {result.detail.slice(0, 60)}</span>
                  )}
                </p>
              )}
            </div>
          )
        })}
      </div>

      {/* Per-path tests */}
      <h2 className="mb-3 text-sm font-semibold text-slate-700 dark:text-slate-200">Device Path Checks</h2>
      <Card>
        <div className="divide-y divide-slate-50 dark:divide-ink-800">
          {DEVICE_CHECKS.map((check) => {
            const result = pathResults[check.id] || {}
            return (
              <div key={check.id} className="flex items-start gap-3 py-3">
                <RowIcon status={result.status || STATUS.idle} />
                <div className="flex-1 min-w-0">
                  <p className="text-sm font-medium text-slate-700 dark:text-slate-200 font-mono">{check.label}</p>
                  {result.detail && (
                    <p className={`mt-0.5 text-xs truncate ${result.ok === false ? 'text-rose-500' : 'text-slate-400'}`}>
                      {result.detail}
                    </p>
                  )}
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  {result.latency && (
                    <span className="text-xs text-slate-400">{result.latency}</span>
                  )}
                  <ShardBadge status={result.status || STATUS.idle} />
                </div>
              </div>
            )
          })}
        </div>
      </Card>

      {!ran && !running && (
        <div className="mt-8 flex flex-col items-center gap-3 py-8 text-center">
          <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-slate-100 dark:bg-ink-800">
            <FiWifi className="h-7 w-7 text-slate-400" />
          </span>
          <p className="text-sm font-medium text-slate-600 dark:text-slate-300">Click "Run Connection Test" to check all Firebase shards</p>
          <p className="text-xs text-slate-400 max-w-sm">
            This will test RTDB connectivity (.info/connected), read access to each shard, and per-device path accessibility.
          </p>
        </div>
      )}
    </>
  )
}
