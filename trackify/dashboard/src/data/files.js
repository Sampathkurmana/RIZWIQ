import { minutesAgo, hoursAgo, daysAgo } from './seed'

// File kinds map to icons + tints in the UI.
const f = (name, kind, size, modified) => ({ name, type: 'file', kind, size, modified })

export const documents = [
  f('chemistry_lab_report.pdf', 'doc', 1_240_000, hoursAgo(3)),
  f('history_essay_final.docx', 'doc', 540_000, daysAgo(1)),
  f('group_project.pptx', 'doc', 4_820_000, daysAgo(2)),
  f('reading_list.txt', 'doc', 12_400, daysAgo(4)),
  f('permission_slip.pdf', 'doc', 320_000, daysAgo(6)),
]

export const images = [
  f('IMG_20260603_sunset.jpg', 'image', 3_540_000, hoursAgo(2)),
  f('IMG_20260602_team.jpg', 'image', 4_120_000, hoursAgo(20)),
  f('screenshot_chem.png', 'image', 880_000, daysAgo(1)),
  f('golden_gate.jpg', 'image', 5_010_000, daysAgo(1)),
  f('birthday_cake.jpg', 'image', 2_980_000, daysAgo(2)),
  f('whiteboard.jpg', 'image', 1_900_000, daysAgo(5)),
]

export const videos = [
  f('soccer_drills.mp4', 'video', 48_300_000, hoursAgo(8)),
  f('clutch_play.mp4', 'video', 11_200_000, daysAgo(1)),
  f('birthday_clip.mov', 'video', 64_800_000, daysAgo(2)),
  f('screen_rec_001.mp4', 'video', 20_100_000, daysAgo(3)),
]

export const downloadsFolder = [
  f('study_playlist.zip', 'archive', 22_100_000, daysAgo(1)),
  f('wallpaper_pack.zip', 'archive', 15_700_000, daysAgo(2)),
  f('free_robux_generator.apk', 'apk', 8_400_000, daysAgo(2)),
  f('lecture_audio.mp3', 'audio', 9_300_000, daysAgo(3)),
  f('ebook_chemistry.pdf', 'doc', 6_700_000, daysAgo(5)),
]

// Hierarchical tree for the File Explorer folder pane.
export const fileTree = {
  name: 'Internal Storage',
  type: 'folder',
  path: '/storage/emulated/0',
  meta: '96.4 GB used of 256 GB',
  children: [
    {
      name: 'DCIM',
      type: 'folder',
      path: '/DCIM',
      children: [{ name: 'Camera', type: 'folder', path: '/DCIM/Camera', children: images }],
    },
    { name: 'Download', type: 'folder', path: '/Download', children: downloadsFolder },
    { name: 'Documents', type: 'folder', path: '/Documents', children: documents },
    { name: 'Movies', type: 'folder', path: '/Movies', children: videos },
    {
      name: 'Music',
      type: 'folder',
      path: '/Music',
      children: [f('lecture_audio.mp3', 'audio', 9_300_000, daysAgo(3)), f('lofi_beats.mp3', 'audio', 7_100_000, daysAgo(7))],
    },
    {
      name: 'WhatsApp',
      type: 'folder',
      path: '/WhatsApp',
      children: [{ name: 'Media', type: 'folder', path: '/WhatsApp/Media', children: [f('VID-rcvd.mp4', 'video', 5_400_000, daysAgo(1))] }],
    },
    { name: 'Android', type: 'folder', path: '/Android', children: [{ name: 'data', type: 'folder', path: '/Android/data', children: [] }] },
  ],
}

export const storageBreakdown = [
  { label: 'Photos & Video', value: 42.1, color: '#6366f1' },
  { label: 'Apps', value: 28.4, color: '#0ea5e9' },
  { label: 'Audio', value: 9.7, color: '#22c55e' },
  { label: 'Documents', value: 6.2, color: '#f59e0b' },
  { label: 'System', value: 10.0, color: '#64748b' },
]

export default { fileTree, documents, images, videos, downloadsFolder, storageBreakdown }
