import { minutesAgo, hoursAgo, daysAgo } from './seed'

export const history = [
  { id: 'h-01', title: 'Khan Academy — Stoichiometry', url: 'khanacademy.org/science/chemistry', category: 'Education', visits: 6, date: minutesAgo(40), safe: true },
  { id: 'h-02', title: 'YouTube — Soccer skills tutorial', url: 'youtube.com/watch?v=skills', category: 'Entertainment', visits: 3, date: hoursAgo(2), safe: true },
  { id: 'h-03', title: 'Wikipedia — World War II', url: 'en.wikipedia.org/wiki/World_War_II', category: 'Education', visits: 2, date: hoursAgo(3), safe: true },
  { id: 'h-04', title: 'Instagram', url: 'instagram.com', category: 'Social', visits: 24, date: hoursAgo(4), safe: true },
  { id: 'h-05', title: 'Free movie streaming HD', url: 'free-stream-hd.ru/watch', category: 'Flagged', visits: 1, date: hoursAgo(7), safe: false },
  { id: 'h-06', title: 'Reddit — r/soccer', url: 'reddit.com/r/soccer', category: 'Social', visits: 9, date: hoursAgo(9), safe: true },
  { id: 'h-07', title: 'Quizlet — Chemistry flashcards', url: 'quizlet.com/chem-101', category: 'Education', visits: 5, date: daysAgo(1), safe: true },
  { id: 'h-08', title: 'Amazon — Soccer cleats', url: 'amazon.com/cleats', category: 'Shopping', visits: 4, date: daysAgo(1), safe: true },
  { id: 'h-09', title: 'Discord', url: 'discord.com/channels', category: 'Social', visits: 17, date: daysAgo(2), safe: true },
  { id: 'h-10', title: 'Win a free iPhone now!', url: 'prize-winner-2026.co', category: 'Flagged', visits: 1, date: daysAgo(2), safe: false },
  { id: 'h-11', title: 'Google Docs — Group Project', url: 'docs.google.com/document', category: 'Education', visits: 11, date: daysAgo(3), safe: true },
]

export const bookmarks = [
  { id: 'bm-01', title: 'Google Classroom', url: 'classroom.google.com', folder: 'School', date: daysAgo(120) },
  { id: 'bm-02', title: 'Khan Academy', url: 'khanacademy.org', folder: 'School', date: daysAgo(90) },
  { id: 'bm-03', title: 'ESPN — Soccer', url: 'espn.com/soccer', folder: 'Sports', date: daysAgo(60) },
  { id: 'bm-04', title: 'Spotify Web', url: 'open.spotify.com', folder: 'Music', date: daysAgo(45) },
  { id: 'bm-05', title: 'YouTube', url: 'youtube.com', folder: 'Entertainment', date: daysAgo(200) },
  { id: 'bm-06', title: 'Quizlet', url: 'quizlet.com', folder: 'School', date: daysAgo(30) },
]

export const downloads = [
  { id: 'dl-01', name: 'chemistry_lab_report.pdf', size: 1_240_000, kind: 'doc', url: 'docs.google.com', date: hoursAgo(3), status: 'complete' },
  { id: 'dl-02', name: 'soccer_drills.mp4', size: 48_300_000, kind: 'video', url: 'youtube.com', date: hoursAgo(8), status: 'complete' },
  { id: 'dl-03', name: 'study_playlist.zip', size: 22_100_000, kind: 'archive', url: 'drive.google.com', date: daysAgo(1), status: 'complete' },
  { id: 'dl-04', name: 'wallpaper_pack.zip', size: 15_700_000, kind: 'archive', url: 'wallpapers.io', date: daysAgo(2), status: 'complete' },
  { id: 'dl-05', name: 'free_robux_generator.apk', size: 8_400_000, kind: 'apk', url: 'free-stream-hd.ru', date: daysAgo(2), status: 'blocked' },
  { id: 'dl-06', name: 'history_notes.docx', size: 540_000, kind: 'doc', url: 'classroom.google.com', date: daysAgo(3), status: 'complete' },
]

export default { history, bookmarks, downloads }
