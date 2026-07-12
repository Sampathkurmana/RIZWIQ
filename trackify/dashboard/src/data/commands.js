import { minutesAgo, hoursAgo, daysAgo } from './seed'

// Remote commands that can be sent to a device (visual only).
export const availableCommands = [
  { id: 'cmd-loc', name: 'Locate device', code: '#LOCATE#', description: 'Request the current GPS location', icon: 'map', danger: false },
  { id: 'cmd-ring', name: 'Ring device', code: '#RING#', description: 'Play a loud sound for 30 seconds', icon: 'bell', danger: false },
  { id: 'cmd-lock', name: 'Lock device', code: '#LOCK#', description: 'Remotely lock the screen', icon: 'lock', danger: false },
  { id: 'cmd-photo', name: 'Capture photo', code: '#PHOTO#', description: 'Take a photo with the front camera', icon: 'camera', danger: false },
  { id: 'cmd-rec', name: 'Record audio', code: '#REC:30#', description: 'Record 30 seconds of ambient audio', icon: 'mic', danger: false },
  { id: 'cmd-sim', name: 'Get SIM info', code: '#SIM#', description: 'Return current SIM and carrier details', icon: 'cpu', danger: false },
  { id: 'cmd-wipe', name: 'Wipe device', code: '#WIPE#', description: 'Erase all data — irreversible', icon: 'trash', danger: true },
]

export const commandHistory = [
  { id: 'ch-01', command: 'Locate device', code: '#LOCATE#', status: 'delivered', sentAt: minutesAgo(5), response: 'Location returned: 450 Mission St' },
  { id: 'ch-02', command: 'Capture photo', code: '#PHOTO#', status: 'delivered', sentAt: hoursAgo(2), response: 'Photo uploaded (front camera)' },
  { id: 'ch-03', command: 'Ring device', code: '#RING#', status: 'delivered', sentAt: hoursAgo(5), response: 'Device rang for 30s' },
  { id: 'ch-04', command: 'Get SIM info', code: '#SIM#', status: 'pending', sentAt: minutesAgo(2), response: 'Awaiting device response…' },
  { id: 'ch-05', command: 'Lock device', code: '#LOCK#', status: 'failed', sentAt: hoursAgo(9), response: 'Device offline — not delivered' },
  { id: 'ch-06', command: 'Record audio', code: '#REC:30#', status: 'delivered', sentAt: daysAgo(1), response: 'Audio clip uploaded (30s)' },
  { id: 'ch-07', command: 'Locate device', code: '#LOCATE#', status: 'delivered', sentAt: daysAgo(2), response: 'Location returned: Lincoln High School' },
]

export const commandStatusMeta = {
  delivered: { label: 'Delivered', tone: 'emerald' },
  pending: { label: 'Pending', tone: 'amber' },
  failed: { label: 'Failed', tone: 'rose' },
}

export default { availableCommands, commandHistory }
