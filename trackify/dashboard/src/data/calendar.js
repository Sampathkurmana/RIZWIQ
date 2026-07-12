import { daysFromNow, daysAgo, hoursFromNow } from './seed'

export const events = [
  { id: 'ev-01', title: 'Chemistry Exam', date: hoursFromNow(18), time: '9:00 AM', location: 'Room 204, Lincoln High', type: 'school', attendees: 1 },
  { id: 'ev-02', title: 'Soccer Practice', date: hoursFromNow(26), time: '4:00 PM', location: 'East Field', type: 'sports', attendees: 14 },
  { id: 'ev-03', title: 'Dentist Appointment', date: daysFromNow(2), time: '11:30 AM', location: 'Bay Clinic', type: 'health', attendees: 1 },
  { id: 'ev-04', title: "Emma's Birthday 🎉", date: daysFromNow(3), time: 'All day', location: 'The Patio', type: 'personal', attendees: 8 },
  { id: 'ev-05', title: 'Study Group', date: daysFromNow(4), time: '6:00 PM', location: 'Public Library', type: 'school', attendees: 4 },
  { id: 'ev-06', title: 'Family Dinner', date: daysFromNow(5), time: '7:00 PM', location: 'Home', type: 'personal', attendees: 5 },
  { id: 'ev-07', title: 'Championship Game', date: daysFromNow(7), time: '2:00 PM', location: 'City Stadium', type: 'sports', attendees: 20 },
]

export const reminders = [
  { id: 'rm-01', title: 'Submit history essay', date: hoursFromNow(5), repeat: 'None', done: false, priority: 'high' },
  { id: 'rm-02', title: 'Charge tablet for class', date: hoursFromNow(12), repeat: 'Daily', done: false, priority: 'low' },
  { id: 'rm-03', title: 'Call Grandma Rose', date: daysFromNow(1), repeat: 'Weekly', done: false, priority: 'medium' },
  { id: 'rm-04', title: 'Renew bus pass', date: daysFromNow(2), repeat: 'Monthly', done: false, priority: 'medium' },
  { id: 'rm-05', title: 'Water the plants', date: daysAgo(1), repeat: 'Every 3 days', done: true, priority: 'low' },
]

export const tasks = [
  { id: 'tk-01', title: 'Finish chemistry lab report', due: hoursFromNow(20), priority: 'high', done: false, list: 'School' },
  { id: 'tk-02', title: 'Buy birthday gift for Emma', due: daysFromNow(2), priority: 'high', done: false, list: 'Personal' },
  { id: 'tk-03', title: 'Clean up phone storage', due: daysFromNow(1), priority: 'medium', done: false, list: 'Device' },
  { id: 'tk-04', title: 'Return library books', due: daysFromNow(3), priority: 'medium', done: false, list: 'Personal' },
  { id: 'tk-05', title: 'Practice free kicks', due: daysFromNow(1), priority: 'low', done: false, list: 'Sports' },
  { id: 'tk-06', title: 'Update group project slides', due: daysAgo(1), priority: 'high', done: true, list: 'School' },
  { id: 'tk-07', title: 'Back up photos', due: daysAgo(2), priority: 'low', done: true, list: 'Device' },
]

export default { events, reminders, tasks }
