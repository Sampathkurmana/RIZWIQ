import { useState } from 'react'
import {
  FiMapPin, FiNavigation, FiClock, FiCrosshair, FiZap, FiShield, FiAlertOctagon,
  FiRefreshCw, FiPlus, FiHome, FiMap, FiTrendingUp, FiBattery,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, DataTable, Card, Badge, Button, StatCard, Toggle, MapPlaceholder } from '../components'
import { useApp } from '../contexts/AppContext'
import { currentLocation as mockCurrentLocation, locationHistory as mockLocationHistory, geofences as seedGeofences, routes } from '../data/locations'
import { relativeTime, formatDate, formatTime } from '../utils/format'
import { cn } from '../utils/cn'

export function LiveLocation() {
  const { liveLocation, deviceStatus, forceSync, addToast } = useApp()

  const curLocation = {
    lat: liveLocation?.latitude ?? 12.9716,
    lng: liveLocation?.longitude ?? 77.5946,
    accuracy: liveLocation?.accuracy ?? 10,
    speed: liveLocation?.speed ?? 0,
    battery: deviceStatus?.batteryLevel ?? 100,
    address: `Coords: ${liveLocation?.latitude.toFixed(6)}, ${liveLocation?.longitude.toFixed(6)}`,
    updatedAt: liveLocation?.timestamp || Date.now()
  }

  const locationHistoryPoints = [
    {
      lat: curLocation.lat,
      lng: curLocation.lng,
      label: 'Current Live GPS Fix'
    }
  ]

  const handleRefresh = async () => {
    try {
      await forceSync()
      addToast({ type: 'success', title: 'Location Sync Requested', message: 'Sent force sync command to target device.' })
    } catch (err) {
      addToast({ type: 'rose', title: 'Error', message: 'Failed to request update.' })
    }
  }

  return (
    <>
      <PageHeader title="Live Location" description="Real-time position of the device" icon={FiMapPin}
        actions={<Button icon={FiRefreshCw} onClick={handleRefresh}>Refresh</Button>} />
      <SectionTabs sectionId="locations" />

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <div className="lg:col-span-2">
          <MapPlaceholder points={locationHistoryPoints} route height={440} label={`Live · updated ${relativeTime(curLocation.updatedAt)}`} />
        </div>
        <Card title="Current location" icon={FiCrosshair}>
          <div className="space-y-4">
            <div>
              <p className="text-xs font-medium text-slate-400">Address</p>
              <p className="mt-0.5 text-sm font-semibold text-slate-800 dark:text-slate-100">{curLocation.address}</p>
            </div>
            <div className="grid grid-cols-2 gap-3">
              {[
                { label: 'Latitude', value: curLocation.lat.toFixed(6) },
                { label: 'Longitude', value: curLocation.lng.toFixed(6) },
                { label: 'Accuracy', value: `±${curLocation.accuracy} m` },
                { label: 'Speed', value: `${curLocation.speed} km/h` },
              ].map((d) => (
                <div key={d.label} className="rounded-lg bg-slate-50 p-3 dark:bg-ink-800">
                  <p className="text-xs text-slate-400">{d.label}</p>
                  <p className="mt-0.5 text-sm font-semibold text-slate-800 dark:text-slate-100">{d.value}</p>
                </div>
              ))}
            </div>
            <div className="flex items-center justify-between rounded-lg border border-slate-100 p-3 dark:border-ink-800">
              <span className="flex items-center gap-2 text-sm text-slate-600 dark:text-slate-300"><FiBattery className="h-4 w-4 text-emerald-500" /> Battery</span>
              <Badge tone="emerald">{curLocation.battery}%</Badge>
            </div>
            <Button variant="soft" className="w-full" icon={FiNavigation} onClick={() => window.open(`https://maps.google.com/?q=${curLocation.lat},${curLocation.lng}`, '_blank')}>Get directions</Button>
          </div>
        </Card>
      </div>

      <div className="mt-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Accuracy" value={`±${curLocation.accuracy} m`} icon={FiCrosshair} tone="violet" />
        <StatCard label="Current speed" value={`${curLocation.speed} km/h`} icon={FiZap} tone="amber" />
        <StatCard label="Places today" value={1} icon={FiMapPin} tone="sky" />
        <StatCard label="Last update" value={relativeTime(curLocation.updatedAt)} icon={FiClock} tone="emerald" />
      </div>
    </>
  )
}

export function LocationHistory() {
  const { liveLocation } = useApp()
  
  const curLocation = {
    lat: liveLocation?.latitude ?? 12.9716,
    lng: liveLocation?.longitude ?? 77.5946,
    accuracy: liveLocation?.accuracy ?? 10,
    speed: liveLocation?.speed ?? 0,
    address: `Coords: ${liveLocation?.latitude.toFixed(6)}, ${liveLocation?.longitude.toFixed(6)}`,
    updatedAt: liveLocation?.timestamp || Date.now()
  }

  const historyPoints = [
    {
      lat: curLocation.lat,
      lng: curLocation.lng,
      label: 'Live GPS Location Point'
    }
  ]

  const historyData = [
    {
      id: 'live-1',
      address: `Live GPS Fix: ${curLocation.lat.toFixed(5)}, ${curLocation.lng.toFixed(5)} (Speed: ${curLocation.speed} km/h)`,
      type: 'current',
      duration: 'Active',
      date: new Date(curLocation.updatedAt).toISOString()
    }
  ]

  const columns = [
    { key: 'address', header: 'Location', sortable: true, render: (r) => (
      <div className="flex items-center gap-2.5">
        <span className={cn('flex h-9 w-9 items-center justify-center rounded-lg bg-brand-50 text-brand-600 dark:bg-brand-500/15 dark:text-brand-300')}>
          <FiMapPin className="h-4 w-4" />
        </span>
        <span className="font-medium text-slate-800 dark:text-slate-100">{r.address}</span>
      </div>
    ) },
    { key: 'duration', header: 'Duration', render: (r) => <Badge tone="slate">{r.duration}</Badge> },
    { key: 'date', header: 'Date', sortable: true, sortValue: (r) => new Date(r.date).getTime(), render: (r) => <span className="text-slate-500 dark:text-slate-400">{formatDate(r.date)}</span> },
    { key: 'time', header: 'Time', align: 'right', render: (r) => <span className="whitespace-nowrap text-slate-500 dark:text-slate-400">{formatTime(r.date)}</span> },
  ]
  return (
    <>
      <PageHeader title="Location History" description="Where the device has been" icon={FiClock} />
      <SectionTabs sectionId="locations" />
      <div className="mb-4 grid grid-cols-1 gap-4 lg:grid-cols-3">
        <div className="lg:col-span-2"><MapPlaceholder points={historyPoints} route height={300} label="Route over last 24h" /></div>
        <div className="grid grid-cols-2 gap-3">
          <StatCard label="Places visited" value={1} icon={FiMapPin} tone="sky" />
          <StatCard label="Tracked today" value="100%" icon={FiClock} tone="violet" />
          <StatCard label="Distance" value="Live tracking" icon={FiNavigation} tone="emerald" />
          <StatCard label="Top place" value="Active Coordinates" icon={FiHome} tone="amber" />
        </div>
      </div>
      <DataTable columns={columns} data={historyData} title="Visited places" searchPlaceholder="Search places…" emptyIcon={FiMapPin} pageSize={10} />
    </>
  )
}

export function Geofencing() {
  const { addToast } = useApp()
  const [zones, setZones] = useState(seedGeofences)
  const toggle = (id) => setZones((z) => z.map((g) => (g.id === id ? { ...g, enabled: !g.enabled } : g)))
  const stats = {
    total: zones.length,
    safe: zones.filter((z) => z.type === 'safe').length,
    restricted: zones.filter((z) => z.type === 'restricted').length,
    active: zones.filter((z) => z.enabled).length,
  }
  return (
    <>
      <PageHeader title="Geofencing" description="Get alerts when the device enters or leaves zones" icon={FiShield}
        actions={<Button icon={FiPlus} onClick={() => addToast({ type: 'info', title: 'Add geofence', message: 'Zone creation is disabled in this demo.' })}>Add zone</Button>} />
      <SectionTabs sectionId="locations" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Total zones" value={stats.total} icon={FiShield} tone="brand" />
        <StatCard label="Safe zones" value={stats.safe} icon={FiShield} tone="emerald" />
        <StatCard label="Restricted" value={stats.restricted} icon={FiAlertOctagon} tone="rose" />
        <StatCard label="Active" value={stats.active} icon={FiZap} tone="amber" />
      </div>
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <div><MapPlaceholder points={mockLocationHistory} height={340} label="Zone overview" /></div>
        <div className="space-y-3 lg:col-span-2">
          {zones.map((z) => {
            const safe = z.type === 'safe'
            return (
              <div key={z.id} className="surface flex items-center gap-4 p-4">
                <span className={cn('flex h-11 w-11 items-center justify-center rounded-xl', safe ? 'bg-emerald-50 text-emerald-600 dark:bg-emerald-500/15 dark:text-emerald-400' : 'bg-rose-50 text-rose-600 dark:bg-rose-500/15 dark:text-rose-400')}>
                  {safe ? <FiShield className="h-5 w-5" /> : <FiAlertOctagon className="h-5 w-5" />}
                </span>
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    <p className="truncate font-semibold text-slate-800 dark:text-slate-100">{z.name}</p>
                    <Badge tone={safe ? 'emerald' : 'rose'}>{safe ? 'Safe' : 'Restricted'}</Badge>
                    <Badge tone={z.status === 'inside' ? 'amber' : 'slate'} dot>{z.status === 'inside' ? 'Inside' : 'Outside'}</Badge>
                  </div>
                  <p className="truncate text-xs text-slate-500 dark:text-slate-400">{z.address} · {z.radius} m radius · {z.triggers} triggers</p>
                </div>
                <Toggle checked={z.enabled} onChange={() => { toggle(z.id); addToast({ type: 'success', title: z.enabled ? 'Zone disabled' : 'Zone enabled', message: z.name }) }} />
              </div>
            )
          })}
        </div>
      </div>
    </>
  )
}

export function RouteTracking() {
  const columns = [
    { key: 'label', header: 'Route', sortable: true, render: (r) => (
      <div className="flex items-center gap-2.5">
        <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-brand-50 text-brand-600 dark:bg-brand-500/15 dark:text-brand-300"><FiNavigation className="h-4 w-4" /></span>
        <span className="font-medium text-slate-800 dark:text-slate-100">{r.label}</span>
      </div>
    ) },
    { key: 'distance', header: 'Distance', sortable: true, render: (r) => <span className="text-slate-600 dark:text-slate-300">{r.distance} km</span> },
    { key: 'duration', header: 'Duration', sortable: true, render: (r) => <span className="text-slate-600 dark:text-slate-300">{r.duration} min</span> },
    { key: 'avgSpeed', header: 'Avg speed', render: (r) => <span className="text-slate-500 dark:text-slate-400">{r.avgSpeed} mph</span> },
    { key: 'maxSpeed', header: 'Max speed', render: (r) => <Badge tone={r.maxSpeed > 42 ? 'rose' : 'slate'}>{r.maxSpeed} mph</Badge> },
    { key: 'stops', header: 'Stops', align: 'center', render: (r) => <span className="text-slate-600 dark:text-slate-300">{r.stops}</span> },
    { key: 'date', header: 'When', align: 'right', sortable: true, sortValue: (r) => new Date(r.date).getTime(), render: (r) => <span className="whitespace-nowrap text-slate-500 dark:text-slate-400">{relativeTime(r.date)}</span> },
  ]
  return (
    <>
      <PageHeader title="Route Tracking" description="Trips and driving patterns" icon={FiNavigation} />
      <SectionTabs sectionId="locations" />
      <div className="mb-4 grid grid-cols-1 gap-4 lg:grid-cols-3">
        <div className="lg:col-span-2"><MapPlaceholder points={mockLocationHistory} route height={300} label="Most recent trip" /></div>
        <div className="grid grid-cols-2 gap-3">
          <StatCard label="Trips today" value={routes.length} icon={FiNavigation} tone="brand" />
          <StatCard label="Distance" value={`${routes.reduce((s, r) => s + r.distance, 0).toFixed(1)} km`} icon={FiTrendingUp} tone="emerald" />
          <StatCard label="Drive time" value={`${routes.reduce((s, r) => s + r.duration, 0)} min`} icon={FiClock} tone="violet" />
          <StatCard label="Max speed" value={`${Math.max(...routes.map((r) => r.maxSpeed))} mph`} icon={FiZap} tone="rose" />
        </div>
      </div>
      <DataTable columns={columns} data={routes} title="Trips" searchPlaceholder="Search routes…" emptyIcon={FiNavigation} />
    </>
  )
}
