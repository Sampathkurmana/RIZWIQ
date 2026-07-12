import { useState, useMemo, useEffect } from 'react'
import {
  FiFolder, FiFile, FiFileText, FiImage, FiVideo, FiMusic, FiArchive, FiPackage,
  FiChevronRight, FiHardDrive, FiUpload, FiDownload, FiChevronDown, FiAlertTriangle,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, Card, Badge, Button, StatCard, Modal, EmptyState } from '../components'
import { useApp } from '../contexts/AppContext'
import { HOSTINGER_BASE_URL } from '../config/firebase'
import { fileTree as mockFileTree, documents as mockDocuments, images as mockImages, videos as mockVideos, downloadsFolder as mockDownloadsFolder, storageBreakdown as mockStorageBreakdown } from '../data/files'
import { formatBytes, relativeTime } from '../utils/format'
import { cn } from '../utils/cn'
import { toneOf } from '../utils/tones'

const kindMeta = {
  image: { icon: FiImage, tone: 'fuchsia' },
  doc: { icon: FiFileText, tone: 'sky' },
  video: { icon: FiVideo, tone: 'violet' },
  audio: { icon: FiMusic, tone: 'emerald' },
  archive: { icon: FiArchive, tone: 'amber' },
  apk: { icon: FiPackage, tone: 'rose' },
}

function FileTile({ item, onClick }) {
  const meta = kindMeta[item.kind] || { icon: FiFile, tone: 'slate' }
  const Icon = meta.icon
  return (
    <button onClick={onClick} className="surface flex items-center gap-3 p-3 text-left transition-all hover:shadow-soft">
      <span className={cn('flex h-10 w-10 shrink-0 items-center justify-center rounded-lg', toneOf(meta.tone).soft)}><Icon className="h-5 w-5" /></span>
      <span className="min-w-0 flex-1">
        <span className="flex items-center gap-1.5 truncate text-sm font-medium text-slate-800 dark:text-slate-100">
          {item.kind === 'apk' && <FiAlertTriangle className="h-3.5 w-3.5 shrink-0 text-rose-500" />}{item.name}
        </span>
        <span className="block text-xs text-slate-400">{formatBytes(item.size)} · {relativeTime(item.modified)}</span>
      </span>
    </button>
  )
}

function FileGrid({ files, onOpen }) {
  if (!files.length) return <EmptyState icon={FiFolder} title="Empty folder" message="No files here." />
  return (
    <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
      {files.map((f, i) => <FileTile key={f.name + i} item={f} onClick={() => onOpen(f)} />)}
    </div>
  )
}

function FilePreview({ item, onClose, token }) {
  const {
    requestFileDownload,
    isDownloadingFile,
    fileDownloadUrl,
    fileDownloadError,
    setFileDownloadUrl,
    setFileDownloadError,
    addToast
  } = useApp()

  const [activeRequestPath, setActiveRequestPath] = useState(null)

  useEffect(() => {
    if (fileDownloadUrl && activeRequestPath === item?.path) {
      window.open(fileDownloadUrl, '_blank')
      addToast({ type: 'success', title: 'Download Started', message: 'The file download has been initiated.' })
      setFileDownloadUrl(null)
      setActiveRequestPath(null)
      onClose()
    }
  }, [fileDownloadUrl, activeRequestPath, item, onClose, addToast, setFileDownloadUrl])

  useEffect(() => {
    if (fileDownloadError && activeRequestPath === item?.path) {
      addToast({ type: 'rose', title: 'Download Failed', message: fileDownloadError })
      setFileDownloadError(null)
      setActiveRequestPath(null)
    }
  }, [fileDownloadError, activeRequestPath, item, addToast, setFileDownloadError])

  // Clear request path on item change or close
  useEffect(() => {
    setActiveRequestPath(null)
  }, [item])

  if (!item) return null
  const meta = kindMeta[item.kind] || { icon: FiFile, tone: 'slate' }
  const Icon = meta.icon

  const isCurrentDownloading = isDownloadingFile && activeRequestPath === item.path

  const hasCache = !!item.hostingerFileId
  const previewUrl = hasCache && token
    ? `${HOSTINGER_BASE_URL}/download.php?file_id=${item.hostingerFileId}&version=preview&token=${token}`
    : null
  const originalUrl = hasCache && token
    ? `${HOSTINGER_BASE_URL}/download.php?file_id=${item.hostingerFileId}&version=original&token=${token}`
    : null

  const handleDownload = () => {
    if (hasCache) {
      window.open(originalUrl, '_blank')
      onClose()
    } else {
      setActiveRequestPath(item.path)
      requestFileDownload(item.path)
      addToast({ type: 'info', title: 'Request Sent', message: 'Requested child device to upload file.' })
    }
  }

  return (
    <Modal
      open={!!item}
      onClose={onClose}
      title={item.name}
      description={`${formatBytes(item.size)} · modified ${relativeTime(item.modified)}`}
      icon={meta.icon}
      size="md"
      footer={
        <div className="flex w-full items-center justify-between gap-3">
          <Button variant="ghost" onClick={onClose}>Close</Button>
          {!hasCache ? (
            <Button
              icon={FiDownload}
              onClick={handleDownload}
              loading={isCurrentDownloading}
              disabled={isCurrentDownloading}
            >
              {isCurrentDownloading ? 'Uploading from device...' : 'Request Upload & Download'}
            </Button>
          ) : (
            <Button icon={FiDownload} onClick={handleDownload}>
              Download Original
            </Button>
          )}
        </div>
      }
    >
      <div className="flex flex-col items-center gap-4">
        {hasCache ? (
          <div className="w-full flex justify-center bg-slate-950/5 dark:bg-slate-950/20 rounded-xl overflow-hidden p-4 border border-slate-100 dark:border-ink-800 animate-fade-in">
            {item.kind === 'image' ? (
              <img
                src={originalUrl}
                alt={item.name}
                className="max-h-[300px] object-contain rounded-lg shadow-sm transition-all hover:scale-[1.01]"
                onError={(e) => {
                  e.target.onerror = null;
                  e.target.src = previewUrl; // fallback to low-res preview if high-res fails
                }}
              />
            ) : item.kind === 'video' ? (
              <video
                src={originalUrl}
                controls
                className="max-h-[300px] w-full rounded-lg bg-black shadow-sm"
                poster={previewUrl}
              />
            ) : item.kind === 'audio' ? (
              <div className="w-full py-6 px-4 flex flex-col items-center gap-3">
                <div className="flex h-14 w-14 items-center justify-center rounded-full bg-emerald-50 text-emerald-500 dark:bg-emerald-500/10">
                  <FiMusic className="h-7 w-7 animate-pulse" />
                </div>
                <audio src={originalUrl} controls className="w-full" />
                <span className="text-xs text-slate-400">Streamed directly from Hostinger cloud storage</span>
              </div>
            ) : (
              <div className={cn('flex aspect-video w-full flex-col items-center justify-center rounded-xl gap-3', toneOf(meta.tone).soft)}>
                <meta.icon className="h-16 w-16 opacity-70" />
                <span className="text-sm font-semibold text-slate-600 dark:text-slate-300">{item.name}</span>
                <span className="text-xs text-slate-400">Preview not available for this file type</span>
              </div>
            )}
          </div>
        ) : (
          <div className="w-full flex flex-col items-center justify-center border border-dashed border-slate-200 dark:border-ink-700 rounded-xl p-8 text-center bg-slate-50/50 dark:bg-ink-950/20">
            {isCurrentDownloading ? (
              <div className="flex flex-col items-center gap-3">
                <div className="h-10 w-10 animate-spin rounded-full border-4 border-brand-500 border-t-transparent" />
                <p className="text-sm font-semibold text-slate-700 dark:text-slate-200">Uploading from Child Device</p>
                <p className="text-xs text-slate-400 max-w-[280px]">The child app is currently streaming and uploading the file. Once complete, it will download automatically.</p>
              </div>
            ) : (
              <div className="flex flex-col items-center gap-3">
                <div className={cn('flex h-12 w-12 items-center justify-center rounded-xl', toneOf(meta.tone).soft)}>
                  <Icon className="h-6 w-6" />
                </div>
                <p className="text-sm font-semibold text-slate-700 dark:text-slate-200">File is Offline</p>
                <p className="text-xs text-slate-400 max-w-[280px]">This file is not cached in the cloud database. Click below to request the child device to upload it on-demand.</p>
              </div>
            )}
          </div>
        )}
      </div>
    </Modal>
  )
}

// ---- Internal storage explorer ----
function TreeNode({ node, onSelect, activePathStr, depth = 0 }) {
  const [open, setOpen] = useState(depth < 1)
  const folders = (node.children || []).filter((c) => c.type === 'folder')
  const isCurrent = activePathStr === node.path

  return (
    <div>
      <button
        onClick={() => { onSelect(node.path); if (folders.length) setOpen((o) => !o) }}
        className={cn('flex w-full items-center gap-1.5 rounded-lg px-2 py-1.5 text-sm transition-colors', isCurrent ? 'bg-brand-50 font-medium text-brand-700 dark:bg-brand-500/15 dark:text-brand-300' : 'text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-ink-800')}
        style={{ paddingLeft: `${depth * 12 + 8}px` }}
      >
        {folders.length ? (open ? <FiChevronDown className="h-3.5 w-3.5 shrink-0 text-slate-400" /> : <FiChevronRight className="h-3.5 w-3.5 shrink-0 text-slate-400" />) : <span className="w-3.5" />}
        <FiFolder className="h-4 w-4 shrink-0 text-amber-500" />
        <span className="truncate">{node.name}</span>
      </button>
      {open && folders.map((child) => (
        <TreeNode key={child.path} node={child} onSelect={onSelect} activePathStr={activePathStr} depth={depth + 1} />
      ))}
    </div>
  )
}

export function InternalStorage() {
  const { files: liveFiles, hostingerToken, addToast } = useApp()
  const [currentPathStr, setCurrentPathStr] = useState('/')
  const [preview, setPreview] = useState(null)

  // Dynamically parse flat files list into folder/file tree
  const fileTree = useMemo(() => {
    const root = { name: 'Internal Storage', path: '/', type: 'folder', children: [] }
    
    // Filter out files that were recorded from commands (kept in Voice Recordings)
    const filteredFiles = liveFiles.filter(f => !f.fromCommand)
    
    filteredFiles.forEach(f => {
      const cleanPath = f.path.startsWith('/') ? f.path : '/' + f.path
      const parts = cleanPath.split('/').filter(Boolean)
      let current = root
      
      parts.forEach((part, idx) => {
        const isLast = idx === parts.length - 1
        let child = current.children.find(c => c.name === part)
        
        if (!child) {
          if (isLast && f.type === 'File') {
            child = {
              name: part,
              path: cleanPath,
              type: 'file',
              size: f.size,
              modified: f.date,
              kind: f.ext ? f.ext.replace('.', '') : 'doc',
              hostingerFileId: f.hostingerFileId
            }
          } else {
            child = {
              name: part,
              path: '/' + parts.slice(0, idx + 1).join('/'),
              type: 'folder',
              children: []
            }
          }
          current.children.push(child)
        }
        current = child
      })
    })
    
    return root
  }, [liveFiles])

  // Resolve current folder children and path trail
  const { currentFolder, pathNodeList } = useMemo(() => {
    let current = fileTree
    const pathNodeList = [current]
    
    const parts = currentPathStr.split('/').filter(Boolean)
    for (const part of parts) {
      const found = current.children?.find(c => c.type === 'folder' && c.name === part)
      if (found) {
        current = found
        pathNodeList.push(current)
      } else {
        break
      }
    }
    
    return {
      currentFolder: current,
      pathNodeList
    }
  }, [fileTree, currentPathStr])

  const subfolders = (currentFolder.children || []).filter((c) => c.type === 'folder')
  const files = (currentFolder.children || []).filter((c) => c.type === 'file')

  const totalSize = liveFiles.reduce((s, f) => s + f.size, 0)
  const formattedStorageBreakdown = useMemo(() => {
    return [
      { label: 'System & Apps', value: Math.round(totalSize * 0.4 / (1024 * 1024 * 1024) * 10) / 10 || 1.2, color: '#6366f1' },
      { label: 'Files explorer', value: Math.round(totalSize / (1024 * 1024 * 1024) * 10) / 10 || 0.5, color: '#f59e0b' },
    ]
  }, [totalSize])

  return (
    <>
      <PageHeader title="Internal Storage" description="Browse the device file system" icon={FiHardDrive} />
      <SectionTabs sectionId="files" />

      <Card className="mb-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-3">
            <span className="flex h-11 w-11 items-center justify-center rounded-xl bg-brand-50 text-brand-600 dark:bg-brand-500/15 dark:text-brand-300"><FiHardDrive className="h-5 w-5" /></span>
            <div><p className="font-semibold text-slate-800 dark:text-slate-100">Live explorer</p><p className="text-xs text-slate-400">{liveFiles.length} files detected on cloud</p></div>
          </div>
          <div className="flex flex-1 flex-wrap gap-3 sm:max-w-xl sm:justify-end">
            {formattedStorageBreakdown.map((s) => <span key={s.label} className="flex items-center gap-1.5 text-xs text-slate-500 dark:text-slate-400"><span className="h-2.5 w-2.5 rounded-full" style={{ backgroundColor: s.color }} />{s.label} {s.value} GB</span>)}
          </div>
        </div>
        <div className="mt-3 flex h-2.5 overflow-hidden rounded-full bg-slate-100 dark:bg-ink-800">
          {formattedStorageBreakdown.map((s) => <div key={s.label} style={{ width: '50%', backgroundColor: s.color }} />)}
        </div>
      </Card>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-4">
        <Card title="Folders" icon={FiFolder} className="lg:col-span-1" bodyClassName="p-2">
          <TreeNode node={fileTree} onSelect={setCurrentPathStr} activePathStr={currentPathStr} />
        </Card>
        <div className="lg:col-span-3">
          <Card noPadding>
            <div className="flex items-center gap-1.5 border-b border-slate-100 p-4 text-sm dark:border-ink-800">
              {pathNodeList.map((node, i) => (
                <span key={node.path || i} className="flex items-center gap-1.5">
                  <button onClick={() => setCurrentPathStr(node.path)} className={cn('rounded px-1.5 py-0.5 hover:bg-slate-100 dark:hover:bg-ink-800', i === pathNodeList.length - 1 ? 'font-semibold text-slate-800 dark:text-slate-100' : 'text-slate-500')}>{node.name}</button>
                  {i < pathNodeList.length - 1 && <FiChevronRight className="h-3.5 w-3.5 text-slate-300" />}
                </span>
              ))}
            </div>
            <div className="space-y-3 p-4">
              {subfolders.length > 0 && (
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
                  {subfolders.map((f) => (
                    <button key={f.path} onClick={() => setCurrentPathStr(f.path)} className="surface flex items-center gap-3 p-3 text-left transition-all hover:shadow-soft">
                      <span className="flex h-10 w-10 items-center justify-center rounded-lg bg-amber-50 text-amber-500 dark:bg-amber-500/15"><FiFolder className="h-5 w-5" /></span>
                      <span className="min-w-0"><span className="block truncate text-sm font-medium text-slate-800 dark:text-slate-100">{f.name}</span><span className="block text-xs text-slate-400">{(f.children || []).length} items</span></span>
                    </button>
                  ))}
                </div>
              )}
              {files.length > 0 ? <FileGrid files={files} onOpen={setPreview} /> : subfolders.length === 0 && <EmptyState icon={FiFolder} title="Empty folder" message="This folder has no files." />}
            </div>
          </Card>
        </div>
      </div>
      <FilePreview item={preview} onClose={() => setPreview(null)} token={hostingerToken} />
    </>
  )
}

function CategoryPage({ title, description, icon, filterFn }) {
  const { files: liveFiles, hostingerToken } = useApp()
  const [preview, setPreview] = useState(null)
  
  const files = useMemo(() => {
    const list = liveFiles
      .filter(f => !f.fromCommand) // Filter out button recordings (kept in Voice Recordings)
      .filter(filterFn)
      .map(f => ({
        name: f.name,
        path: f.path,
        size: f.size,
        modified: f.date,
        kind: f.ext ? f.ext.replace('.', '') : 'doc',
        hostingerFileId: f.hostingerFileId
      }))
    return list
  }, [liveFiles, filterFn])

  const maxVal = files.length ? Math.max(...files.map((f) => f.size)) : 0

  return (
    <>
      <PageHeader title={title} description={description} icon={icon} />
      <SectionTabs sectionId="files" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Files" value={files.length} icon={icon} tone="brand" />
        <StatCard label="Total size" value={formatBytes(files.reduce((s, f) => s + f.size, 0))} icon={FiHardDrive} tone="violet" />
        <StatCard label="Largest" value={formatBytes(maxVal)} icon={FiFile} tone="sky" />
        <StatCard label="Latest Sync" value={files.length ? relativeTime([...files].sort((a, b) => b.modified - a.modified)[0].modified) : 'No items'} icon={FiDownload} tone="emerald" />
      </div>
      <Card title={title} subtitle={`${files.length} files`} icon={icon}>
        <FileGrid files={files} onOpen={setPreview} />
      </Card>
      <FilePreview item={preview} onClose={() => setPreview(null)} token={hostingerToken} />
    </>
  )
}

export const DownloadsFiles = () => (
  <CategoryPage
    title="Downloads"
    description="Files in the Download folder"
    icon={FiDownload}
    filterFn={(f) => f.path.toLowerCase().includes('/download/') || f.path.toLowerCase().includes('/downloads/')}
  />
)

export const Documents = () => (
  <CategoryPage
    title="Documents"
    description="Documents stored on the device"
    icon={FiFileText}
    filterFn={(f) => ['pdf', 'doc', 'docx', 'txt', 'xls', 'xlsx', 'ppt', 'pptx'].includes(f.ext?.replace('.', '').toLowerCase())}
  />
)

export const Images = () => (
  <CategoryPage
    title="Images"
    description="Image files on the device"
    icon={FiImage}
    filterFn={(f) => ['png', 'jpg', 'jpeg', 'gif', 'bmp', 'webp'].includes(f.ext?.replace('.', '').toLowerCase())}
  />
)

export const Videos = () => (
  <CategoryPage
    title="Videos"
    description="Video files on the device"
    icon={FiVideo}
    filterFn={(f) => ['mp4', 'mkv', 'avi', 'mov', '3gp'].includes(f.ext?.replace('.', '').toLowerCase())}
  />
)
