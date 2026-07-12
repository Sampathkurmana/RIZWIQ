import { minutesAgo, hoursAgo, daysAgo } from './seed'

// Thumbnails are rendered as gradients (no external images) — `colors` is a [from, to] pair.
const palettes = [
  ['#60a5fa', '#6366f1'],
  ['#f472b6', '#a855f7'],
  ['#34d399', '#0ea5e9'],
  ['#fbbf24', '#f97316'],
  ['#f87171', '#ec4899'],
  ['#22d3ee', '#3b82f6'],
  ['#a3e635', '#22c55e'],
  ['#c084fc', '#6366f1'],
]
const pal = (i) => palettes[i % palettes.length]

export const gallery = [
  { id: 'img-01', title: 'Sunset at the pier', album: 'Camera', date: hoursAgo(2), size: 3_540_000, type: 'photo', colors: pal(0) },
  { id: 'img-02', title: 'Team photo', album: 'Camera', date: hoursAgo(20), size: 4_120_000, type: 'photo', colors: pal(1) },
  { id: 'img-03', title: 'Chemistry notes', album: 'Screenshots', date: daysAgo(1), size: 880_000, type: 'photo', colors: pal(2) },
  { id: 'img-04', title: 'Golden Gate', album: 'Camera', date: daysAgo(1), size: 5_010_000, type: 'photo', colors: pal(3) },
  { id: 'img-05', title: 'Birthday cake 🎂', album: 'Camera', date: daysAgo(2), size: 2_980_000, type: 'photo', colors: pal(4) },
  { id: 'img-06', title: 'Concert lights', album: 'Camera', date: daysAgo(2), size: 3_330_000, type: 'photo', colors: pal(5) },
  { id: 'img-07', title: 'Math homework', album: 'Screenshots', date: daysAgo(3), size: 720_000, type: 'photo', colors: pal(6) },
  { id: 'img-08', title: 'Dog at the park 🐕', album: 'Camera', date: daysAgo(3), size: 4_460_000, type: 'photo', colors: pal(7) },
  { id: 'img-09', title: 'Receipt', album: 'Downloads', date: daysAgo(4), size: 540_000, type: 'photo', colors: pal(2) },
  { id: 'img-10', title: 'Beach trip', album: 'Camera', date: daysAgo(4), size: 6_220_000, type: 'photo', colors: pal(5) },
  { id: 'img-11', title: 'Whiteboard plan', album: 'Camera', date: daysAgo(5), size: 1_900_000, type: 'photo', colors: pal(0) },
  { id: 'img-12', title: 'New shoes 👟', album: 'Camera', date: daysAgo(6), size: 2_410_000, type: 'photo', colors: pal(3) },
]

export const screenshots = [
  { id: 'ss-01', app: 'Instagram', date: hoursAgo(1), size: 1_240_000, colors: pal(1) },
  { id: 'ss-02', app: 'WhatsApp', date: hoursAgo(4), size: 980_000, colors: pal(6) },
  { id: 'ss-03', app: 'Chrome', date: hoursAgo(8), size: 1_510_000, colors: pal(0) },
  { id: 'ss-04', app: 'YouTube', date: daysAgo(1), size: 2_020_000, colors: pal(4) },
  { id: 'ss-05', app: 'Maps', date: daysAgo(1), size: 1_330_000, colors: pal(2) },
  { id: 'ss-06', app: 'Snapchat', date: daysAgo(2), size: 890_000, colors: pal(5) },
  { id: 'ss-07', app: 'Settings', date: daysAgo(3), size: 640_000, colors: pal(7) },
  { id: 'ss-08', app: 'TikTok', date: daysAgo(3), size: 1_120_000, colors: pal(3) },
]

export const cameraUploads = [
  { id: 'cam-01', source: 'Rear camera', date: minutesAgo(50), size: 4_900_000, colors: pal(3) },
  { id: 'cam-02', source: 'Front camera', date: hoursAgo(3), size: 2_700_000, colors: pal(1) },
  { id: 'cam-03', source: 'Rear camera', date: hoursAgo(12), size: 5_400_000, colors: pal(0) },
  { id: 'cam-04', source: 'Front camera', date: daysAgo(1), size: 2_300_000, colors: pal(5) },
  { id: 'cam-05', source: 'Rear camera', date: daysAgo(2), size: 6_100_000, colors: pal(2) },
  { id: 'cam-06', source: 'Rear camera', date: daysAgo(4), size: 3_800_000, colors: pal(4) },
]

export const screenRecordings = [
  { id: 'rec-01', app: 'YouTube', duration: 184, date: hoursAgo(5), size: 38_400_000, colors: pal(4) },
  { id: 'rec-02', app: 'TikTok', duration: 47, date: daysAgo(1), size: 11_200_000, colors: pal(3) },
  { id: 'rec-03', app: 'Game — Clash', duration: 312, date: daysAgo(2), size: 64_800_000, colors: pal(7) },
  { id: 'rec-04', app: 'Screen', duration: 95, date: daysAgo(3), size: 20_100_000, colors: pal(0) },
]

export default { gallery, screenshots, cameraUploads, screenRecordings }
