import { hoursAgo, daysAgo } from './seed'

export const contacts = [
  { id: 'c-01', name: 'Mom', number: '+1 (415) 555-0101', email: 'mom@family.com', company: 'Family', favorite: true, blocked: false, lastContacted: hoursAgo(1), calls: 48, messages: 312 },
  { id: 'c-02', name: 'Dad', number: '+1 (415) 555-0102', email: 'dad@family.com', company: 'Family', favorite: true, blocked: false, lastContacted: hoursAgo(6), calls: 27, messages: 188 },
  { id: 'c-03', name: 'Alex Carter', number: '+1 (628) 555-0148', email: 'alex.c@school.edu', company: 'Lincoln High', favorite: true, blocked: false, lastContacted: hoursAgo(1), calls: 12, messages: 421 },
  { id: 'c-04', name: 'Priya Nair', number: '+1 (408) 555-0173', email: 'priya.n@school.edu', company: 'Lincoln High', favorite: true, blocked: false, lastContacted: hoursAgo(1), calls: 31, messages: 267 },
  { id: 'c-05', name: 'Jordan Lee', number: '+1 (510) 555-0192', email: 'jordan@gmail.com', company: 'Soccer Team', favorite: false, blocked: false, lastContacted: daysAgo(1), calls: 9, messages: 144 },
  { id: 'c-06', name: 'Sofia Garcia', number: '+1 (650) 555-0120', email: 'sofia.g@school.edu', company: 'Lincoln High', favorite: false, blocked: false, lastContacted: daysAgo(2), calls: 22, messages: 198 },
  { id: 'c-07', name: 'Coach Dan', number: '+1 (415) 555-0166', email: 'coach.dan@lhs.edu', company: 'Soccer Team', favorite: false, blocked: false, lastContacted: hoursAgo(11), calls: 18, messages: 54 },
  { id: 'c-08', name: 'Emma Brooks', number: '+1 (415) 555-0188', email: 'emma.b@gmail.com', company: 'Neighbor', favorite: true, blocked: false, lastContacted: daysAgo(1), calls: 14, messages: 389 },
  { id: 'c-09', name: 'Noah Kim', number: '+1 (669) 555-0134', email: 'noah.k@gmail.com', company: 'Gaming', favorite: false, blocked: false, lastContacted: daysAgo(3), calls: 7, messages: 233 },
  { id: 'c-10', name: 'Grandma Rose', number: '+1 (415) 555-0155', email: '', company: 'Family', favorite: true, blocked: false, lastContacted: daysAgo(4), calls: 11, messages: 42 },
  { id: 'c-11', name: 'Dr. Mehta', number: '+1 (415) 555-0210', email: 'reception@bayclinic.com', company: 'Bay Clinic', favorite: false, blocked: false, lastContacted: daysAgo(8), calls: 3, messages: 6 },
  { id: 'c-12', name: 'Liam Patel', number: '+1 (415) 555-0177', email: 'liam@family.com', company: 'Family', favorite: true, blocked: false, lastContacted: daysAgo(1), calls: 24, messages: 156 },
  { id: 'c-13', name: 'Spam Risk', number: '+1 (202) 555-0119', email: '', company: '', favorite: false, blocked: true, lastContacted: daysAgo(2), calls: 4, messages: 0 },
  { id: 'c-14', name: 'Unknown Caller', number: '+1 (315) 555-7741', email: '', company: '', favorite: false, blocked: true, lastContacted: daysAgo(2), calls: 2, messages: 3 },
  { id: 'c-15', name: 'Scam Lottery', number: '+1 (888) 555-2231', email: '', company: '', favorite: false, blocked: true, lastContacted: daysAgo(1), calls: 0, messages: 5 },
  { id: 'c-16', name: 'Tyler Brooks', number: '+1 (415) 555-0244', email: 'tyler@gmail.com', company: 'School', favorite: false, blocked: false, lastContacted: daysAgo(6), calls: 5, messages: 88 },
  { id: 'c-17', name: 'Mia Chen', number: '+1 (628) 555-0301', email: 'mia.c@school.edu', company: 'Lincoln High', favorite: false, blocked: false, lastContacted: daysAgo(5), calls: 6, messages: 121 },
  { id: 'c-18', name: 'Pizza Palace', number: '+1 (415) 555-0500', email: '', company: 'Restaurant', favorite: false, blocked: false, lastContacted: daysAgo(7), calls: 4, messages: 2 },
]

export default contacts
