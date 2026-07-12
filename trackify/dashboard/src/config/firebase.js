import { initializeApp } from 'firebase/app'
import { getDatabase } from 'firebase/database'
import { getFirestore } from 'firebase/firestore'
import { getAuth } from 'firebase/auth'

// Shard 1: DEFAULT
const defaultApp = initializeApp({
  apiKey: "AIzaSyAPtwowoo8WM5NIyunyXAqhEh2kWgZh3ko",
  authDomain: "xsheild-3973c.firebaseapp.com",
  databaseURL: "https://xsheild-3973c-default-rtdb.firebaseio.com",
  projectId: "xsheild-3973c",
  storageBucket: "xsheild-3973c.firebasestorage.app",
}, "defaultApp")

// Shard 2: WEBRTC
const webrtcApp = initializeApp({
  apiKey: "AIzaSyDE8OE0mednOz0LtMKm8V5gQ_rjXXSPfQw",
  authDomain: "thinkindex-official.firebaseapp.com",
  databaseURL: "https://thinkindex-official-default-rtdb.firebaseio.com",
  projectId: "thinkindex-official",
  storageBucket: "thinkindex-official.firebasestorage.app",
}, "webrtcApp")

// Shard 3: SYNC
const syncApp = initializeApp({
  apiKey: "AIzaSyCPletFKDThE0NV4AVLlJRxi_3PUMnDb9g",
  authDomain: "xshield3.firebaseapp.com",
  databaseURL: "https://xshield3-default-rtdb.firebaseio.com",
  projectId: "xshield3",
  storageBucket: "xshield3.firebasestorage.app",
}, "syncApp")

// Shard 4: MEDIA
const mediaApp = initializeApp({
  apiKey: "AIzaSyDiyUd7m1QGLS-c8cos7Cm6R2IXo8IbZN4",
  authDomain: "xshield4-a6b04.firebaseapp.com",
  databaseURL: "https://xshield4-a6b04-default-rtdb.firebaseio.com",
  projectId: "xshield4-a6b04",
  storageBucket: "xshield4-a6b04.firebasestorage.app",
}, "mediaApp")

// Export databases and firestore instances
export const auth = getAuth(defaultApp)
export const authWebRtc = getAuth(webrtcApp)
export const authSync = getAuth(syncApp)
export const authMedia = getAuth(mediaApp)

export const rtdbDefault = getDatabase(defaultApp)
export const firestoreDefault = getFirestore(defaultApp)

export const rtdbWebRtc = getDatabase(webrtcApp)
export const firestoreWebRtc = getFirestore(webrtcApp)

export const rtdbSync = getDatabase(syncApp)
export const firestoreSync = getFirestore(syncApp)

export const rtdbMedia = getDatabase(mediaApp)
export const firestoreMedia = getFirestore(mediaApp)

// Re-export firebase utility functions so pages never need bare 'firebase/*' imports
export { ref, onValue, get, set, child, push, query as rtdbQuery, orderByChild, endAt } from 'firebase/database'
export { collection, query, orderBy, limit, onSnapshot, setDoc, deleteDoc, doc, getDocs, getCountFromServer, where, writeBatch } from 'firebase/firestore'
export { signInAnonymously } from 'firebase/auth'

export const HOSTINGER_BASE_URL = window.location.hostname === 'localhost' || window.location.hostname === '127.0.0.1'
  ? 'http://localhost:8000'
  : 'https://skillsupriselab.com/kss';

