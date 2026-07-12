import {
  FiHome,
  FiMessageSquare,
  FiPhone,
  FiMapPin,
  FiImage,
  FiGrid,
  FiCalendar,
  FiUsers,
  FiGlobe,
  FiMonitor,
  FiVideo,
  FiFolder,
  FiLock,
  FiTerminal,
  FiBell,
  FiPieChart,
  FiSettings,
  FiEdit2,
  FiMic,
} from 'react-icons/fi'

// Central navigation tree.
// Drives the sidebar, the generated route table, and the command palette,
// so every menu item maps to a real, navigable page (no dead links).
export const navigation = [
  {
    id: 'dashboard',
    label: 'Dashboard',
    icon: FiHome,
    children: [
      { label: 'Overview', to: '/dashboard' },
      { label: 'Device Summary', to: '/dashboard/device-summary' },
      { label: 'Activity Feed', to: '/dashboard/activity' },
    ],
  },
  {
    id: 'messages',
    label: 'Messages',
    icon: FiMessageSquare,
    children: [
      { label: 'SMS', to: '/messages/sms' },
      { label: 'Instant Messages', to: '/messages/instant' },
      { label: 'MMS', to: '/messages/mms' },
      { label: 'Draft Messages', to: '/messages/drafts' },
      { label: 'Deleted Messages', to: '/messages/deleted' },
    ],
  },
  {
    id: 'calls',
    label: 'Calls',
    icon: FiPhone,
    children: [
      { label: 'Incoming Calls', to: '/calls/incoming' },
      { label: 'Outgoing Calls', to: '/calls/outgoing' },
      { label: 'Missed Calls', to: '/calls/missed' },
      { label: 'Call Statistics', to: '/calls/statistics' },
    ],
  },
  {
    id: 'locations',
    label: 'Locations',
    icon: FiMapPin,
    children: [
      { label: 'Live Location', to: '/locations/live' },
      { label: 'Location History', to: '/locations/history' },
      { label: 'Geofencing', to: '/locations/geofencing' },
      { label: 'Route Tracking', to: '/locations/routes' },
    ],
  },
  {
    id: 'pictures',
    label: 'Pictures',
    icon: FiImage,
    children: [
      { label: 'Gallery', to: '/pictures/gallery' },
      { label: 'Screenshots', to: '/pictures/screenshots' },
      { label: 'Camera Uploads', to: '/pictures/camera' },
    ],
  },
  {
    id: 'apps',
    label: 'Apps',
    icon: FiGrid,
    children: [
      { label: 'Installed Apps', to: '/apps/installed' },
      { label: 'App Usage', to: '/apps/usage' },
      { label: 'App Permissions', to: '/apps/permissions' },
    ],
  },
  {
    id: 'calendar',
    label: 'Calendar',
    icon: FiCalendar,
    children: [
      { label: 'Events', to: '/calendar/events' },
      { label: 'Reminders', to: '/calendar/reminders' },
      { label: 'Tasks', to: '/calendar/tasks' },
    ],
  },
  {
    id: 'contacts',
    label: 'Contacts',
    icon: FiUsers,
    children: [
      { label: 'Contact List', to: '/contacts/list' },
      { label: 'Favorites', to: '/contacts/favorites' },
      { label: 'Blocked Contacts', to: '/contacts/blocked' },
    ],
  },
  {
    id: 'browser',
    label: 'Browser Activity',
    icon: FiGlobe,
    children: [
      { label: 'Browsing History', to: '/browser/history' },
      { label: 'Bookmarks', to: '/browser/bookmarks' },
      { label: 'Downloads', to: '/browser/downloads' },
    ],
  },
  {
    id: 'screenshots',
    label: 'Screenshots',
    icon: FiMonitor,
    children: [
      { label: 'Device Screenshots', to: '/screenshots/device' },
      { label: 'Screen Recording', to: '/screenshots/recording' },
    ],
  },
  {
    id: 'remote',
    label: 'Remote Monitoring',
    icon: FiVideo,
    children: [
      { label: 'Live View', to: '/remote/live-view' },
      { label: 'Remote Camera', to: '/remote/camera' },
      { label: 'Remote Control', to: '/remote/control' },
      { label: 'Remote Commands', to: '/remote/commands' },
    ],
  },
  {
    id: 'files',
    label: 'File Explorer',
    icon: FiFolder,
    children: [
      { label: 'Internal Storage', to: '/files/internal' },
      { label: 'Downloads', to: '/files/downloads' },
      { label: 'Documents', to: '/files/documents' },
      { label: 'Images', to: '/files/images' },
      { label: 'Videos', to: '/files/videos' },
    ],
  },
  {
    id: 'restrictions',
    label: 'Restrictions',
    icon: FiLock,
    children: [
      { label: 'App Restrictions', to: '/restrictions/apps' },
      { label: 'Website Restrictions', to: '/restrictions/websites' },
      { label: 'Schedule Restrictions', to: '/restrictions/schedule' },
      { label: 'Screen Time', to: '/restrictions/screen-time' },
    ],
  },
  {
    id: 'commands',
    label: 'SMS Commands',
    icon: FiTerminal,
    children: [
      { label: 'Send Command', to: '/commands/send' },
      { label: 'Command History', to: '/commands/history' },
    ],
  },
  {
    id: 'alerts',
    label: 'Alerts',
    icon: FiBell,
    children: [
      { label: 'SMS Alerts', to: '/alerts/sms' },
      { label: 'Battery Alerts', to: '/alerts/battery' },
      { label: 'Device Offline Alerts', to: '/alerts/offline' },
    ],
  },
  {
    id: 'statistics',
    label: 'Statistics',
    icon: FiPieChart,
    children: [
      { label: 'Usage Analytics', to: '/statistics/usage' },
      { label: 'Device Analytics', to: '/statistics/device' },
      { label: 'Reports', to: '/statistics/reports' },
    ],
  },
  {
    id: 'account',
    label: 'Account',
    icon: FiSettings,
    children: [
      { label: 'Profile', to: '/account/profile' },
      { label: 'Settings', to: '/account/settings' },
      { label: 'Firebase Diagnostics', to: '/account/diagnostics' },
    ],
  },
  {
    id: 'keylogger',
    label: 'Keylogger',
    icon: FiEdit2,
    children: [
      { label: 'Keystroke Logs', to: '/keylogger/logs' },
    ],
  },
  {
    id: 'voice',
    label: 'Voice Recordings',
    icon: FiMic,
    children: [
      { label: 'Dashboard Recordings', to: '/voice/recordings' },
    ],
  },
]

// Flat list of every leaf route — used by the command palette and search.
export const flatNav = navigation.flatMap((section) =>
  section.children.map((child) => ({
    section: section.label,
    sectionId: section.id,
    icon: section.icon,
    label: child.label,
    to: child.to,
  })),
)

// The landing path for a section (its first child).
export function sectionIndexPath(section) {
  return section.children[0]?.to ?? '/dashboard'
}

export default navigation
