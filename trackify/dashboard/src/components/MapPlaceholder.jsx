import { useEffect, useRef, useState } from 'react'
import { FiMap, FiGlobe, FiMoon } from 'react-icons/fi'
import { cn } from '../utils/cn'

const MAP_STYLES = `
  .leaflet-container {
    background: #0f172a !important;
    font-family: inherit;
  }
  .custom-leaflet-popup .leaflet-popup-content-wrapper {
    background: #0f172a !important;
    color: #f8fafc !important;
    border: 1px solid #334155 !important;
    border-radius: 0.75rem !important;
    box-shadow: 0 10px 15px -3px rgba(0, 0, 0, 0.3) !important;
    padding: 2px !important;
  }
  .custom-leaflet-popup .leaflet-popup-tip {
    background: #0f172a !important;
    border: 1px solid #334155 !important;
  }
  .custom-leaflet-popup .leaflet-popup-close-button {
    color: #94a3b8 !important;
    padding: 8px 8px 0 0 !important;
  }
  .custom-leaflet-popup .leaflet-popup-close-button:hover {
    color: #f8fafc !important;
  }
  .leaflet-control-attribution {
    background: rgba(15, 23, 42, 0.7) !important;
    color: #94a3b8 !important;
    font-size: 9px !important;
    border-radius: 4px !important;
  }
  .leaflet-control-attribution a {
    color: #38bdf8 !important;
  }
  .leaflet-bar {
    border: 1px solid #334155 !important;
    box-shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.1) !important;
  }
  .leaflet-bar a {
    background-color: #1e293b !important;
    color: #f8fafc !important;
    border-bottom: 1px solid #334155 !important;
  }
  .leaflet-bar a:hover {
    background-color: #334155 !important;
    color: #ffffff !important;
  }
  .leaflet-bar a.leaflet-disabled {
    background-color: #0f172a !important;
    color: #64748b !important;
  }
`

export default function MapPlaceholder({ points = [], route = false, height = 320, className, label }) {
  const containerRef = useRef(null)
  const mapRef = useRef(null)
  const markersRef = useRef([])
  const polylineRef = useRef(null)
  const tileLayersRef = useRef({})
  
  // Use pre-loaded window.L from index.html head
  const [loaded, setLoaded] = useState(() => !!window.L)

  // Safe fallback interval check if window.L loads a millisecond after component mounts
  useEffect(() => {
    if (!loaded) {
      const interval = setInterval(() => {
        if (window.L) {
          setLoaded(true)
          clearInterval(interval)
        }
      }, 50)
      return () => clearInterval(interval)
    }
  }, [loaded])

  const [activeLayer, setActiveLayer] = useState('google') // Locked to satellite (HD)

  // Initialize Map (Runs only once when Leaflet is loaded)
  useEffect(() => {
    if (!loaded || !containerRef.current || mapRef.current) return
    const L = window.L

    // Define Tile Layers
    const streetsLayer = L.tileLayer('https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{y}/{x}{r}.png', {
      maxZoom: 20,
      attribution: '&copy; OpenStreetMap &copy; CARTO'
    })

    const darkLayer = L.tileLayer('https://{s}.basemaps.cartocdn.com/dark_all/{z}/{y}/{x}{r}.png', {
      maxZoom: 20,
      attribution: '&copy; OpenStreetMap &copy; CARTO'
    })

    const satelliteEsriImage = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', {
      maxZoom: 19,
      attribution: 'Tiles &copy; Esri'
    })

    const satelliteEsriLabels = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}', {
      maxZoom: 19
    })

    const satelliteEsriLayer = L.layerGroup([satelliteEsriImage, satelliteEsriLabels])

    // High resolution Satellite Hybrid with labels via Google Maps servers
    const satelliteGoogleLayer = L.tileLayer('https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}', {
      maxZoom: 22,
      attribution: '&copy; Google Maps'
    })

    tileLayersRef.current = {
      streets: streetsLayer,
      dark: darkLayer,
      satellite: satelliteEsriLayer,
      google: satelliteGoogleLayer
    }

    // Determine initial center and zoom from points
    let defaultCenter = [12.9716, 77.5946]
    let defaultZoom = 12

    const validPoints = points
      .map(p => {
        const lat = parseFloat(p.lat ?? p.latitude)
        const lng = parseFloat(p.lng ?? p.longitude)
        if (!isNaN(lat) && !isNaN(lng)) {
          return [lat, lng]
        }
        return null
      })
      .filter(Boolean)

    if (validPoints.length > 0) {
      defaultCenter = validPoints[0]
      defaultZoom = validPoints.length === 1 ? 17 : 12
    }

    // Create Map Instance
    const map = L.map(containerRef.current, {
      center: defaultCenter,
      zoom: defaultZoom,
      zoomControl: false,
      layers: [satelliteGoogleLayer] // Default to satellite HD mode
    })

    L.control.zoom({ position: 'topright' }).addTo(map)
    mapRef.current = map

    // Run invalidateSize shortly after initialization to resolve hidden container dimensions
    setTimeout(() => {
      if (mapRef.current) {
        mapRef.current.invalidateSize()
      }
    }, 200)

    return () => {
      if (mapRef.current) {
        mapRef.current.remove()
        mapRef.current = null
      }
    }
  }, [loaded])

  // Toggle Tile Layers
  useEffect(() => {
    if (!loaded || !mapRef.current || !window.L) return
    const map = mapRef.current

    // Remove existing layers
    Object.values(tileLayersRef.current).forEach(layer => {
      if (map.hasLayer(layer)) {
        map.removeLayer(layer)
      }
    })

    // Add selected layer
    const targetLayer = tileLayersRef.current[activeLayer]
    if (targetLayer) {
      targetLayer.addTo(map)
    }
  }, [activeLayer, loaded])

  // Sync Markers and Path Route (Triggered on points changes without recreating the map instance)
  useEffect(() => {
    if (!loaded || !mapRef.current || !window.L) return
    const L = window.L
    const map = mapRef.current

    // Clear old markers
    markersRef.current.forEach(m => map.removeLayer(m))
    markersRef.current = []

    // Clear old route
    if (polylineRef.current) {
      map.removeLayer(polylineRef.current)
      polylineRef.current = null
    }

    // Extract valid lat/lng array
    const latLngs = []
    const validPoints = points
      .map(p => {
        const lat = parseFloat(p.lat ?? p.latitude)
        const lng = parseFloat(p.lng ?? p.longitude)
        if (!isNaN(lat) && !isNaN(lng)) {
          return { ...p, lat, lng }
        }
        return null
      })
      .filter(Boolean)

    if (validPoints.length === 0) return

    validPoints.forEach(p => {
      latLngs.push([p.lat, p.lng])

      // Determine marker colors
      let colorClass = 'bg-brand-500'
      const isPulse = p.type === 'current' || (!p.type && points.length === 1)

      if (p.type === 'home' || p.type === 'safe') colorClass = 'bg-emerald-500'
      else if (p.type === 'stop') colorClass = 'bg-sky-500'
      else if (p.type === 'restricted') colorClass = 'bg-rose-500'

      let htmlContent = ''
      if (isPulse) {
        htmlContent = `
          <div class="relative flex h-6 w-6 items-center justify-center -translate-x-1/2 -translate-y-1/2">
            <span class="absolute inline-flex h-full w-full animate-ping rounded-full bg-brand-400 opacity-60"></span>
            <span class="relative inline-flex h-3.5 w-3.5 rounded-full border-2 border-white bg-indigo-600 shadow dark:border-ink-900"></span>
          </div>
        `
      } else {
        htmlContent = `
          <div class="flex h-5 w-5 items-center justify-center -translate-x-1/2 -translate-y-1/2">
            <span class="h-3 w-3 rounded-full border-2 border-white shadow dark:border-ink-900 ${colorClass}"></span>
          </div>
        `
      }

      const customIcon = L.divIcon({
        className: 'custom-map-marker',
        html: htmlContent,
        iconSize: [24, 24],
        iconAnchor: [0, 0]
      })

      const marker = L.marker([p.lat, p.lng], { icon: customIcon })

      const popupContent = `
        <div class="p-2 text-slate-100 font-sans">
          <h4 class="font-bold text-sm mb-1">${p.label || p.type || 'Location Point'}</h4>
          ${p.address ? `<p class="text-xs text-slate-300 mb-1">${p.address}</p>` : ''}
          ${p.date ? `<p class="text-[10px] text-slate-400">${new Date(p.date).toLocaleString()}</p>` : ''}
          <div class="mt-1 text-[10px] text-slate-500 font-mono">Coords: ${p.lat.toFixed(6)}, ${p.lng.toFixed(6)}</div>
        </div>
      `

      marker.bindPopup(popupContent, {
        className: 'custom-leaflet-popup',
        closeButton: true
      })

      marker.addTo(map)
      markersRef.current.push(marker)
    })

    // Add polyline path
    if (route && latLngs.length > 1) {
      const polyline = L.polyline(latLngs, {
        color: '#6366f1',
        weight: 3.5,
        dashArray: '6, 8',
        opacity: 0.85
      }).addTo(map)
      polylineRef.current = polyline
    }

    // Auto fit view
    if (latLngs.length === 1) {
      map.setView(latLngs[0], 17)
    } else if (latLngs.length > 1) {
      const bounds = L.latLngBounds(latLngs)
      map.fitBounds(bounds, { padding: [40, 40] })
    }
  }, [points, route, loaded])

  return (
    <div className={cn('relative overflow-hidden rounded-xl border border-slate-200 dark:border-ink-800 bg-slate-900', className)} style={{ height }}>
      <style dangerouslySetInnerHTML={{ __html: MAP_STYLES }} />

      {!loaded ? (
        <div className="flex h-full w-full flex-col items-center justify-center gap-3 text-slate-400 bg-slate-900">
          <div className="h-8 w-8 animate-spin rounded-full border-4 border-brand-500 border-t-transparent" />
          <span className="text-sm font-medium">Loading interactive maps...</span>
        </div>
      ) : (
        <>
          {/* Map Target - Positioned relative so Leaflet styles bind correctly */}
          <div ref={containerRef} className="h-full w-full relative z-0" />

          {/* Label Badge */}
          {label && (
            <div className="absolute bottom-3 left-3 z-[1000] rounded-lg bg-slate-900/80 px-3 py-1.5 text-xs font-medium text-slate-300 shadow border border-slate-800/60 backdrop-blur">
              <span className="mr-1.5 inline-block h-2 w-2 rounded-full bg-emerald-500 animate-pulse" />
              {label}
            </div>
          )}
        </>
      )}
    </div>
  )
}
