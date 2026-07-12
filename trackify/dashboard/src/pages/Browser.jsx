import {
  FiGlobe, FiBookmark, FiDownload, FiAlertTriangle, FiFileText,
  FiVideo, FiArchive, FiPackage, FiImage, FiShield, FiClock, FiFolder, FiMusic,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, DataTable, Card, Badge, Button, StatCard, EmptyState } from '../components'
import { useApp } from '../contexts/AppContext'
import { relativeTime } from '../utils/format'
import { cn } from '../utils/cn'

const catTone = { Education: 'emerald', Social: 'sky', Entertainment: 'violet', Shopping: 'amber', Flagged: 'rose', Search: 'cyan' }

export function BrowsingHistory() {
  const { browserHistory } = useApp()
  const flagged = browserHistory.filter((h) => h.safe === false).length
  const columns = [
    { key: 'title', header: 'Page', sortable: true, render: (h) => (
      <div className="flex items-center gap-2.5">
        <span className={cn('flex h-9 w-9 items-center justify-center rounded-lg', (h.safe ?? true) ? 'bg-slate-100 text-slate-500 dark:bg-ink-800 dark:text-slate-300' : 'bg-rose-50 text-rose-600 dark:bg-rose-500/15 dark:text-rose-400')}>
          {(h.safe ?? true) ? <FiGlobe className="h-4 w-4" /> : <FiAlertTriangle className="h-4 w-4" />}
        </span>
        <div className="min-w-0">
          <p className="truncate font-medium text-slate-800 dark:text-slate-100">{h.title || 'Untitled Page'}</p>
          <p className="truncate text-xs text-slate-400">{h.url}</p>
        </div>
      </div>
    ) },
    { key: 'category', header: 'Category', sortable: true, render: (h) => <Badge tone={catTone[h.category] || 'slate'}>{h.category || 'Web'}</Badge> },
    { key: 'date', header: 'Last visit', align: 'right', sortable: true, sortValue: (h) => h.timestamp, render: (h) => <span className="whitespace-nowrap text-slate-500 dark:text-slate-400">{relativeTime(h.timestamp)}</span> },
  ]
  return (
    <>
      <PageHeader title="Browsing History" description="Websites visited on the device" icon={FiGlobe} />
      <SectionTabs sectionId="browser" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Pages visited" value={browserHistory.length} icon={FiGlobe} tone="brand" />
        <StatCard label="Flagged sites" value={flagged} icon={FiAlertTriangle} tone="rose" />
        <StatCard label="Total visits" value={browserHistory.length} icon={FiClock} tone="violet" />
        <StatCard label="Safe browsing" value="On" icon={FiShield} tone="emerald" />
      </div>
      <DataTable columns={columns} data={browserHistory} title="History" searchPlaceholder="Search history…" emptyIcon={FiGlobe} selectable pageSize={10}
        getRowClassName={(h) => !h.safe && 'bg-rose-50/40 dark:bg-rose-500/5'} />
    </>
  )
}

export function Bookmarks() {
  return (
    <>
      <PageHeader title="Bookmarks" description="Saved pages grouped by folder" icon={FiBookmark} />
      <SectionTabs sectionId="browser" />
      <Card>
        <EmptyState icon={FiBookmark} title="No Bookmarks Captured" message="Browser bookmarks are not actively synced in this configuration. Use Browsing History to see visited URLs." />
      </Card>
    </>
  )
}

export function Downloads() {
  return (
    <>
      <PageHeader title="Downloads" description="Files downloaded through the browser" icon={FiDownload} />
      <SectionTabs sectionId="browser" />
      <Card>
        <EmptyState icon={FiDownload} title="No Downloads Tracked" message="Browser downloads are not tracked separately. You can view all downloaded files under the File Explorer Downloads section." />
      </Card>
    </>
  )
}
