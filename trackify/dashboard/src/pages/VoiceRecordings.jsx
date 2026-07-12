import { useMemo, useState } from 'react'
import { HOSTINGER_BASE_URL } from '../config/firebase'
import { FiMic, FiDownload, FiSearch, FiPlay, FiSmartphone, FiClock, FiHardDrive } from 'react-icons/fi'
import { PageHeader, Card, StatCard, Badge, Button } from '../components'
import { useApp } from '../contexts/AppContext'

function relativeTime(ts) {
  const diff = Date.now() - ts
  if (diff < 60000) return 'Just now'
  if (diff < 3600000) return `${Math.floor(diff / 60000)}m ago`
  if (diff < 86400000) return `${Math.floor(diff / 3600000)}h ago`
  return new Date(ts).toLocaleDateString()
}

function formatBytes(bytes) {
  if (!bytes || bytes === 0) return 'Unknown size'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1048576) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1048576).toFixed(1)} MB`
}

function formatDuration(seconds) {
  if (!seconds || seconds === 0) return '—'
  const m = Math.floor(seconds / 60)
  const s = seconds % 60
  return `${m}:${String(s).padStart(2, '0')}`
}

export function VoiceRecordings() {
  const { voiceRecordings, hostingerToken, addToast } = useApp()
  const [search, setSearch] = useState('')

  const filtered = useMemo(() => {
    if (!search.trim()) return voiceRecordings
    const q = search.toLowerCase()
    return voiceRecordings.filter(f =>
      (f.name || '').toLowerCase().includes(q)
    )
  }, [voiceRecordings, search])

  const totalSize = useMemo(() => voiceRecordings.reduce((s, f) => s + (f.size || 0), 0), [voiceRecordings])
  const lastRecording = useMemo(() => voiceRecordings.length ? Math.max(...voiceRecordings.map(f => f.date || 0)) : null, [voiceRecordings])

  const getDownloadUrl = (fileId) => {
    if (!fileId || !hostingerToken) return null
    return `${HOSTINGER_BASE_URL}/download.php?file_id=${fileId}&version=original&token=${hostingerToken}`
  }

  const handleDownload = (f) => {
    const url = getDownloadUrl(f.hostingerFileId)
    if (!url) {
      addToast({ type: 'rose', title: 'Cannot download', message: 'No Hostinger token available. Try refreshing the page.' })
      return
    }
    const a = document.createElement('a')
    a.href = url
    a.download = f.name || 'recording.m4a'
    a.click()
  }

  return (
    <>
      <PageHeader
        title="Voice Recordings"
        description="Audio recordings captured by clicking 'Record Audio' in the Remote Commands panel"
        icon={FiMic}
      />

      <div className="mb-6 grid grid-cols-2 gap-3 lg:grid-cols-3">
        <StatCard label="Recordings" value={voiceRecordings.length.toLocaleString()} icon={FiMic} tone="brand" />
        <StatCard label="Total size" value={formatBytes(totalSize)} icon={FiHardDrive} tone="violet" />
        <StatCard
          label="Last recorded"
          value={lastRecording ? relativeTime(lastRecording) : 'Never'}
          icon={FiClock}
          tone="amber"
        />
      </div>

      {/* Info note */}
      <div className="mb-4 rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 dark:border-blue-500/20 dark:bg-blue-500/10">
        <p className="text-sm text-blue-800 dark:text-blue-300">
          <strong>Note:</strong> This section shows audio files recorded via the <em>Remote Commands → Record Audio</em> button on the dashboard.
          Audio files that are already present on the device (e.g. voice memos, downloaded audio) appear in the <strong>File Explorer</strong> section instead.
        </p>
      </div>

      {/* Search */}
      <div className="mb-4 relative max-w-sm">
        <FiSearch className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
        <input
          id="voice-search"
          type="text"
          placeholder="Search recordings…"
          value={search}
          onChange={e => setSearch(e.target.value)}
          className="w-full rounded-lg border border-slate-200 bg-white py-2 pl-9 pr-3 text-sm text-slate-800 placeholder-slate-400 outline-none focus:border-brand-500 focus:ring-2 focus:ring-brand-200 dark:border-ink-700 dark:bg-ink-900 dark:text-slate-100 dark:placeholder-slate-500 dark:focus:border-brand-400"
        />
      </div>

      <Card>
        {filtered.length === 0 ? (
          <div className="flex flex-col items-center gap-3 py-16 text-center">
            <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-slate-100 dark:bg-ink-800">
              <FiSmartphone className="h-7 w-7 text-slate-400" />
            </span>
            <p className="text-sm font-medium text-slate-600 dark:text-slate-300">
              {voiceRecordings.length === 0 ? 'No voice recordings yet' : `No results for "${search}"`}
            </p>
            <p className="max-w-xs text-xs text-slate-400">
              {voiceRecordings.length === 0
                ? 'Use Remote Monitoring → Remote Commands → Record Audio to capture audio from the device microphone.'
                : 'Try a different search term.'}
            </p>
          </div>
        ) : (
          <div className="divide-y divide-slate-50 dark:divide-ink-800">
            {filtered.map(f => (
              <div key={f.id} className="flex items-center gap-4 py-3 px-1 hover:bg-slate-50 dark:hover:bg-ink-800/40 rounded-lg transition-colors">
                <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-gradient-to-br from-brand-500 to-violet-600 text-white">
                  <FiMic className="h-5 w-5" />
                </span>
                <div className="flex-1 min-w-0">
                  <p className="truncate text-sm font-medium text-slate-800 dark:text-slate-100">{f.name || 'recording.m4a'}</p>
                  <p className="text-xs text-slate-400">{formatBytes(f.size)} · {relativeTime(f.date || Date.now())}</p>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  <Badge tone="violet">{f.ext?.toUpperCase() || 'M4A'}</Badge>
                  {f.hostingerFileId && hostingerToken && (
                    <Button
                      size="sm"
                      variant="secondary"
                      icon={FiDownload}
                      onClick={() => handleDownload(f)}
                    >
                      Download
                    </Button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </Card>
    </>
  )
}
