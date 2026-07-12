import { minutesAgo, hoursAgo, daysAgo } from './seed'

// SMS — type is the direction (received / sent).
export const sms = [
  { id: 'sms-01', type: 'received', name: 'Mom', number: '+1 (415) 555-0101', message: 'Are you coming home for dinner tonight? Made your favorite 🍝', date: minutesAgo(18), address: 'San Francisco, CA', unread: true },
  { id: 'sms-02', type: 'sent', name: 'Mom', number: '+1 (415) 555-0101', message: 'Yes! Be there by 7. Save me a plate ❤️', date: minutesAgo(14), address: 'San Francisco, CA', unread: false },
  { id: 'sms-03', type: 'received', name: 'Alex Carter', number: '+1 (628) 555-0148', message: 'Did you finish the chemistry assignment? Need to compare answers', date: hoursAgo(1), address: 'San Francisco, CA', unread: true },
  { id: 'sms-04', type: 'received', name: 'Chase Bank', number: '24273', message: 'Chase: A $42.18 purchase at WHOLE FOODS was made on your card ending 4471.', date: hoursAgo(3), address: '—', unread: false },
  { id: 'sms-05', type: 'sent', name: 'Priya Nair', number: '+1 (408) 555-0173', message: 'Sending the study notes now, check your email 📚', date: hoursAgo(5), address: 'San Francisco, CA', unread: false },
  { id: 'sms-06', type: 'received', name: 'DoorDash', number: '+1 (855) 555-0431', message: 'Your order from Sweetgreen is on the way! Arriving ~6:40 PM.', date: hoursAgo(7), address: '—', unread: false },
  { id: 'sms-07', type: 'received', name: 'Coach Dan', number: '+1 (415) 555-0166', message: 'Practice moved to 4pm tomorrow. Bring both jerseys.', date: hoursAgo(11), address: 'San Francisco, CA', unread: false },
  { id: 'sms-08', type: 'sent', name: 'Jordan Lee', number: '+1 (510) 555-0192', message: 'On my way, traffic on the bridge 🚗', date: daysAgo(1), address: 'Bay Bridge, CA', unread: false },
  { id: 'sms-09', type: 'received', name: 'Emma Brooks', number: '+1 (415) 555-0188', message: 'movie night friday?? 🎬', date: daysAgo(1), address: 'San Francisco, CA', unread: false },
  { id: 'sms-10', type: 'received', name: 'Unknown', number: '+1 (315) 555-7741', message: 'Your package could not be delivered. Confirm address: bit.ly/track-7741', date: daysAgo(2), address: '—', unread: false, flagged: true },
  { id: 'sms-11', type: 'sent', name: 'Dad', number: '+1 (415) 555-0102', message: 'Can you pick up Liam from practice? 🙏', date: daysAgo(2), address: 'San Francisco, CA', unread: false },
  { id: 'sms-12', type: 'received', name: 'Noah Kim', number: '+1 (669) 555-0134', message: 'gg on the win earlier 🎮', date: daysAgo(3), address: 'San Francisco, CA', unread: false },
]

// MMS — multimedia messages.
export const mms = [
  { id: 'mms-01', type: 'received', contents: 'image', name: 'Emma Brooks', message: 'Look at the sunset from the pier! 🌅', number: '+1 (415) 555-0188', subject: 'Pier sunset', date: hoursAgo(2), address: 'San Francisco, CA' },
  { id: 'mms-02', type: 'sent', contents: 'image', name: 'Mom', message: 'Here is the receipt you asked for', number: '+1 (415) 555-0101', subject: 'Receipt', date: hoursAgo(6), address: 'San Francisco, CA' },
  { id: 'mms-03', type: 'received', contents: 'video', name: 'Noah Kim', message: 'clutch play 🔥', number: '+1 (669) 555-0134', subject: '—', date: daysAgo(1), address: 'San Francisco, CA' },
  { id: 'mms-04', type: 'received', contents: 'image', name: 'Coach Dan', message: 'Updated practice schedule attached', number: '+1 (415) 555-0166', subject: 'Schedule', date: daysAgo(2), address: 'San Francisco, CA' },
  { id: 'mms-05', type: 'sent', contents: 'audio', name: 'Priya Nair', message: 'Voice note about the project', number: '+1 (408) 555-0173', subject: '—', date: daysAgo(3), address: 'San Francisco, CA' },
]

export const drafts = [
  { id: 'drf-01', type: 'draft', name: 'Sofia Garcia', number: '+1 (650) 555-0120', message: "Hey! Are we still on for the study group this weeke", date: hoursAgo(4), address: '—' },
  { id: 'drf-02', type: 'draft', name: 'Dad', number: '+1 (415) 555-0102', message: 'Don’t forget the dentist appointment is at', date: daysAgo(1), address: '—' },
  { id: 'drf-03', type: 'draft', name: 'Alex Carter', number: '+1 (628) 555-0148', message: 'About tomorrow, I think we should', date: daysAgo(2), address: '—' },
]

export const deleted = [
  { id: 'del-01', type: 'received', name: 'Unknown', number: '+1 (888) 555-2231', message: 'You have won a $1,000 gift card! Claim here: spam-link.co/win', date: daysAgo(1), address: '—', flagged: true },
  { id: 'del-02', type: 'sent', name: 'Jordan Lee', number: '+1 (510) 555-0192', message: 'nvm figured it out 👍', date: daysAgo(2), address: 'San Francisco, CA' },
  { id: 'del-03', type: 'received', name: 'Lyft', number: '+1 (855) 555-0199', message: 'Your ride with Marcus is arriving now.', date: daysAgo(4), address: '—' },
]

export default { sms, mms, drafts, deleted }
