import { useState } from 'react'
import { HOSTINGER_BASE_URL } from '../config/firebase'
import { FiMonitor, FiVideo, FiPlay, FiDownload, FiTrash2, FiClock, FiCamera, FiZap } from 'react-icons/fi'
import { PageHeader, SectionTabs, Card, Button, StatCard, Modal } from '../components'
import { useApp } from '../contexts/AppContext'
import { relativeTime, formatBytes, formatDuration } from '../utils/format'

function Tile({ item, label, sub, recording, onClick, token }) {
  const imageUrl = item?.hostingerFileId && token
    ? `${HOSTINGER_BASE_URL}/download.php?file_id=${item.hostingerFileId}&version=preview&token=${token}`
    : (item?.data && typeof item.data === 'string' ? (item.data.startsWith('data:') ? item.data : `data:image/jpeg;base64,${item.data}`) : null)

  return (
    <button onClick={onClick} className="group surface relative aspect-video overflow-hidden p-0 text-left w-full">
      {imageUrl ? (
        <img src={imageUrl} alt={label} className="absolute inset-0 h-full w-full object-cover transition-transform duration-300 group-hover:scale-110" />
      ) : (
        <div className="absolute inset-0 bg-gradient-to-br from-slate-200 to-slate-300 dark:from-ink-800 dark:to-ink-700 flex items-center justify-center">
          {recording ? <FiVideo className="h-8 w-8 text-slate-400" /> : <FiMonitor className="h-8 w-8 text-slate-400" />}
        </div>
      )}
      {recording && (
        <span className="absolute left-1/2 top-1/2 flex h-11 w-11 -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-full bg-white/30 backdrop-blur transition-transform group-hover:scale-110">
          <FiPlay className="h-5 w-5 translate-x-0.5 text-white" />
        </span>
      )}
      <div className="absolute inset-x-0 bottom-0 flex items-end justify-between bg-gradient-to-t from-black/70 to-transparent p-2.5 pt-6 z-10">
        <div className="min-w-0">
          <p className="truncate text-xs font-semibold text-white">{label}</p>
          <p className="truncate text-[10px] text-white/70">{sub}</p>
        </div>
        {recording && item.duration && <span className="rounded bg-black/40 px-1.5 py-0.5 text-[10px] font-medium text-white">{formatDuration(item.duration)}</span>}
      </div>
    </button>
  )
}

function PreviewModal({ item, onClose, label, recording, token }) {
  const imageUrl = item?.hostingerFileId && token
    ? `${HOSTINGER_BASE_URL}/download.php?file_id=${item.hostingerFileId}&version=original&token=${token}`
    : (item?.data && typeof item.data === 'string' ? (item.data.startsWith('data:') ? item.data : `data:image/jpeg;base64,${item.data}`) : null)

  return (
    <Modal open={!!item} onClose={onClose} title={label} description={item ? `Screenshot · ${relativeTime(item.capturedAt || item.date)}` : ''} icon={recording ? FiVideo : FiMonitor} size="lg"
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>Close</Button>
          {imageUrl && (
            <Button icon={FiDownload} onClick={() => window.open(imageUrl, '_blank')}>Download</Button>
          )}
        </>
      }>
      {item && (
        <div className="flex justify-center bg-black/5 dark:bg-black/25 rounded-xl p-2 max-h-[60vh] overflow-auto">
          {imageUrl ? (
            <div className="relative aspect-video w-full overflow-hidden rounded-xl">
              <img src={imageUrl} alt={label} className="w-full h-full object-contain rounded-lg" />
              {recording && <span className="absolute left-1/2 top-1/2 flex h-14 w-14 -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-full bg-white/30 backdrop-blur"><FiPlay className="h-6 w-6 translate-x-0.5 text-white" /></span>}
            </div>
          ) : (
            <div className="aspect-video w-full rounded-xl bg-gradient-to-br from-slate-200 to-slate-300 dark:from-ink-800 dark:to-ink-700 flex items-center justify-center">
              {recording ? <FiVideo className="h-12 w-12 text-slate-400" /> : <FiMonitor className="h-12 w-12 text-slate-400" />}
            </div>
          )}
        </div>
      )}
    </Modal>
  )
}

export function DeviceScreenshots() {
  const { pictures, hostingerToken, addToast, sendInstantCommand } = useApp()
  const [preview, setPreview] = useState(null)

  // Filtering pictures that are screenshots
  const screenshotsList = pictures.filter(p => {
    const name = p?.name || ''
    return !name.toLowerCase().includes('.mp4') && !name.toLowerCase().includes('video')
  })

  return (
    <>
      <PageHeader title="Device Screenshots" description="Captures taken remotely or on the device" icon={FiMonitor}
        actions={
          <Button
            icon={FiCamera}
            onClick={() => {
              sendInstantCommand('screenshot', true)
              addToast({ type: 'success', title: 'Capture requested', message: 'A new screenshot request was sent to the device.' })
            }}
          >
            Capture now
          </Button>
        }
      />
      <SectionTabs sectionId="screenshots" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Screenshots" value={screenshotsList.length} icon={FiMonitor} tone="brand" />
        <StatCard label="Captured today" value={screenshotsList.filter((s) => (s.capturedAt || s.date) > Date.now() - 86400000).length} icon={FiZap} tone="amber" />
        <StatCard label="Total size" value="Hostinger Sync" icon={FiDownload} tone="violet" />
        <StatCard label="Latest" value={screenshotsList.length ? relativeTime(screenshotsList[0].capturedAt || screenshotsList[0].date) : 'N/A'} icon={FiClock} tone="emerald" />
      </div>
      <Card title="Recent screenshots" icon={FiMonitor}>
        {screenshotsList.length ? (
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
            {screenshotsList.map((s) => <Tile key={s.id} item={s} label={s.name || 'Screenshot'} sub={relativeTime(s.capturedAt || s.date)} onClick={() => setPreview(s)} token={hostingerToken} />)}
          </div>
        ) : (
          <div className="py-8 text-center text-slate-400 dark:text-slate-500">No screenshots captured yet.</div>
        )}
      </Card>
      <PreviewModal item={preview} onClose={() => setPreview(null)} label={preview?.name || 'Screenshot'} token={hostingerToken} />
    </>
  )
}

export function ScreenRecording() {
  const { pictures, hostingerToken, addToast } = useApp()
  const [preview, setPreview] = useState(null)

  // Filter video recordings
  const recordingsList = pictures.filter(p => {
    const name = p?.name || ''
    return name.toLowerCase().includes('.mp4') || name.toLowerCase().includes('video')
  })

  return (
    <>
      <PageHeader title="Screen Recording" description="Recorded device screen sessions" icon={FiVideo}
        actions={<Button icon={FiVideo} onClick={() => addToast({ type: 'success', title: 'Recording requested', message: 'A screen recording command was sent to the device.' })}>Record</Button>} />
      <SectionTabs sectionId="screenshots" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Recordings" value={recordingsList.length} icon={FiVideo} tone="brand" />
        <StatCard label="Total length" value="Hostinger Sync" icon={FiClock} tone="violet" />
        <StatCard label="Total size" value="Cloud Storage" icon={FiDownload} tone="sky" />
        <StatCard label="Latest" value={recordingsList.length ? relativeTime(recordingsList[0].capturedAt || recordingsList[0].date) : 'N/A'} icon={FiZap} tone="emerald" />
      </div>
      <Card title="Recorded sessions" icon={FiVideo}>
        {recordingsList.length ? (
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {recordingsList.map((r) => <Tile key={r.id} item={r} recording label={r.name || 'Recording'} sub={relativeTime(r.capturedAt || r.date)} onClick={() => setPreview(r)} token={hostingerToken} />)}
          </div>
        ) : (
          <div className="py-8 text-center text-slate-400 dark:text-slate-500">No screen recordings available.</div>
        )}
      </Card>
      <PreviewModal item={preview} onClose={() => setPreview(null)} label={preview?.name || 'Screen Recording'} recording token={hostingerToken} />
    </>
  )
}
