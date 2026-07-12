import { useState, useMemo } from 'react'
import { HOSTINGER_BASE_URL } from '../config/firebase'
import { FiImage, FiCamera, FiMonitor, FiDownload, FiTrash2, FiSearch, FiVideo, FiClock, FiHardDrive } from 'react-icons/fi'
import { PageHeader, SectionTabs, Card, Badge, Button, StatCard, Modal, EmptyState, SearchBar } from '../components'
import { useApp } from '../contexts/AppContext'
import { gallery, screenshots, cameraUploads } from '../data/media'
import { relativeTime, formatBytes } from '../utils/format'
import { cn } from '../utils/cn'

function Thumb({ item, label, sub, icon: Icon = FiImage, onClick, token }) {
  const imageUrl = item.hostingerFileId && token
    ? `${HOSTINGER_BASE_URL}/download.php?file_id=${item.hostingerFileId}&version=preview&token=${token}`
    : (item.data && typeof item.data === 'string' ? (item.data.startsWith('data:') ? item.data : `data:image/jpeg;base64,${item.data}`) : null)

  return (
    <button onClick={onClick} className="group surface relative aspect-square overflow-hidden p-0 text-left">
      {imageUrl ? (
        <img src={imageUrl} alt={label} className="absolute inset-0 h-full w-full object-cover transition-transform duration-300 group-hover:scale-110" />
      ) : (
        <>
          <div className="absolute inset-0 transition-transform duration-300 group-hover:scale-110 bg-gradient-to-br from-slate-200 to-slate-300 dark:from-ink-800 dark:to-ink-700" />
          <Icon className="absolute left-1/2 top-1/2 h-8 w-8 -translate-x-1/2 -translate-y-1/2 text-slate-400" />
        </>
      )}
      <div className="absolute inset-x-0 bottom-0 bg-gradient-to-t from-black/70 to-transparent p-2.5 pt-6 z-10">
        <p className="truncate text-xs font-semibold text-white">{label}</p>
        <p className="truncate text-[10px] text-white/70">{sub}</p>
      </div>
    </button>
  )
}

function MediaPreview({ item, onClose, label, token }) {
  const { addToast } = useApp()
  const imageUrl = item?.hostingerFileId && token
    ? `${HOSTINGER_BASE_URL}/download.php?file_id=${item.hostingerFileId}&version=original&token=${token}`
    : (item?.data && typeof item.data === 'string' ? (item.data.startsWith('data:') ? item.data : `data:image/jpeg;base64,${item.data}`) : null)

  return (
    <Modal open={!!item} onClose={onClose} title={label} description={item ? `Telemetry Photo · ${relativeTime(item.capturedAt || item.date)}` : ''} icon={FiImage} size="lg"
      footer={
        <>
          <Button variant="secondary" icon={FiTrash2} onClick={() => { addToast({ type: 'info', title: 'Delete', message: 'File deletion must be triggered from the device settings.' }); onClose() }}>Close</Button>
          {imageUrl && (
            <Button icon={FiDownload} onClick={() => window.open(imageUrl, '_blank')}>Download</Button>
          )}
        </>
      }>
      {item && (
        <div className="flex justify-center bg-black/5 dark:bg-black/25 rounded-xl p-2 max-h-[60vh] overflow-auto">
          {imageUrl ? (
            <img src={imageUrl} alt={label} className="max-w-full max-h-[50vh] object-contain rounded-lg" />
          ) : (
            <div className="aspect-video w-full rounded-xl bg-gradient-to-br from-slate-200 to-slate-300 dark:from-ink-800 dark:to-ink-700 flex items-center justify-center">
              <FiImage className="h-12 w-12 text-slate-400" />
            </div>
          )}
        </div>
      )}
    </Modal>
  )
}

export function Gallery() {
  const { pictures, hostingerToken } = useApp()
  const [query, setQuery] = useState('')
  const [preview, setPreview] = useState(null)

  const items = useMemo(() => {
    return pictures.filter(p => (p.name || '').toLowerCase().includes(query.toLowerCase()))
  }, [pictures, query])

  return (
    <>
      <PageHeader title="Gallery" description="Photos captured and saved on the device" icon={FiImage} />
      <SectionTabs sectionId="pictures" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Photos" value={pictures.length} icon={FiImage} tone="fuchsia" />
        <StatCard label="Albums" value={pictures.length ? 1 : 0} icon={FiCamera} tone="violet" />
        <StatCard label="Active Feed" value="Hostinger Sync" icon={FiHardDrive} tone="sky" />
        <StatCard label="Latest Sync" value={pictures.length ? relativeTime(pictures[0].capturedAt) : 'No items'} icon={FiClock} tone="emerald" />
      </div>
      <Card noPadding>
        <div className="flex flex-col gap-3 border-b border-slate-100 p-4 dark:border-ink-800 sm:flex-row sm:items-center sm:justify-between">
          <p className="text-sm font-semibold text-slate-500">Live Device Photos</p>
          <SearchBar value={query} onChange={setQuery} placeholder="Search photos…" className="sm:w-56" />
        </div>
        <div className="p-4">
          {items.length ? (
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4 xl:grid-cols-5">
              {items.map((g) => <Thumb key={g.id} item={g} label={g.name} sub={relativeTime(g.capturedAt)} onClick={() => setPreview(g)} token={hostingerToken} />)}
            </div>
          ) : (
            <EmptyState icon={FiImage} title="No photos" message="No photos captured on this device yet." />
          )}
        </div>
      </Card>
      <MediaPreview item={preview} onClose={() => setPreview(null)} label={preview?.name} token={hostingerToken} />
    </>
  )
}

export function Screenshots() {
  const { pictures, hostingerToken } = useApp()
  const [preview, setPreview] = useState(null)

  return (
    <>
      <PageHeader title="Screenshots" description="Screen captures from the device" icon={FiMonitor} />
      <SectionTabs sectionId="pictures" />
      <Card title="Captured screenshots" subtitle={`${pictures.length} items`} icon={FiMonitor}>
        {pictures.length ? (
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4 xl:grid-cols-5">
            {pictures.map((s) => <Thumb key={s.id} item={s} icon={FiMonitor} label={s.name || 'Screenshot'} sub={relativeTime(s.capturedAt)} onClick={() => setPreview(s)} token={hostingerToken} />)}
          </div>
        ) : (
          <EmptyState icon={FiMonitor} title="No screenshots" message="No screenshots captured on this device yet." />
        )}
      </Card>
      <MediaPreview item={preview} onClose={() => setPreview(null)} label={preview?.name || 'Screenshot'} token={hostingerToken} />
    </>
  )
}

export function CameraUploads() {
  const { pictures, hostingerToken } = useApp()
  const [preview, setPreview] = useState(null)

  return (
    <>
      <PageHeader title="Camera Uploads" description="Photos taken with the device cameras" icon={FiCamera} />
      <SectionTabs sectionId="pictures" />
      <Card title="Camera photos" subtitle={`${pictures.length} items`} icon={FiCamera}>
        {pictures.length ? (
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4 xl:grid-cols-5">
            {pictures.map((c) => <Thumb key={c.id} item={c} icon={FiCamera} label={c.name || 'Camera Photo'} sub={relativeTime(c.capturedAt)} onClick={() => setPreview(c)} token={hostingerToken} />)}
          </div>
        ) : (
          <EmptyState icon={FiCamera} title="No camera photos" message="No camera photos captured on this device yet." />
        )}
      </Card>
      <MediaPreview item={preview} onClose={() => setPreview(null)} label={preview?.name || 'Camera Photo'} token={hostingerToken} />
    </>
  )
}
