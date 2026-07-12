# Trackify / RIZWIQ — Telemetry Control Hub Dashboard

A secure, modern device telemetry monitoring dashboard UI inspired by parental-control and mobile-device management (MDM) platforms. It connects to multiple Firebase shards to stream real-time device telemetry logs, and integrates with a PHP media storage backend for files and screenshots.

---

## 🔄 Working Flow / Architecture

The diagram below outlines the communication flow between the target device, the backend storage databases, and the Operator Dashboard:

```mermaid
graph TD
    subgraph Target Android Device
        A[Android Agent] -->|Captures Telemetry| B(Calls, SMS, Keylogs, GPS)
        A -->|Uploads Media / Record Files| C(Hostinger PHP Server)
    end

    subgraph Database Shards
        B -->|Syncs Logs Realtime| D[Firebase Databases 1-4]
        C -->|Returns File ID & Metadata| D
    end

    subgraph Operator Dashboard
        E[Trackify / RIZWIQ Dashboard] -->|Real-time Data Listeners| D
        E -->|Sends Remote Commands| D
        D -->|Listens for Command Triggers| A
        E -->|Downloads Screen Captures / Audio| C
    end

    style A fill:#1e293b,stroke:#00FF66,stroke-width:2px,color:#fff
    style D fill:#1e293b,stroke:#0284c7,stroke-width:2px,color:#fff
    style E fill:#111827,stroke:#00FF66,stroke-width:3px,color:#fff
    style C fill:#1e293b,stroke:#a855f7,stroke-width:2px,color:#fff
```

### Flow Step-by-Step
1. **Telemetry Capture**: The target Android Agent monitors events on the device (calls, SMS messages, keystrokes, location coordinates).
2. **Real-time Sync**: Standard logs are pushed immediately into the matching Firebase database shards (Default, Sync, WebRTC, Media).
3. **Media Uploads**: High-bandwidth files (screenshots, recordings, photos) are uploaded to the Hostinger PHP backend. The PHP server stores the file and returns a unique `hostingerFileId` which is saved to Firebase.
4. **Dashboard Fetching**: The **Trackify / RIZWIQ Dashboard** uses real-time listeners (`onValue` and `onSnapshot`) to fetch logs and media metadata from Firebase. Media files are downloaded directly from Hostinger using a signed `hostingerToken`.
5. **Command Dispatch**: When the operator clicks actions like "Capture Now", the dashboard writes a command trigger to Firebase RTDB. The Android Agent listens to this path, executes the screenshot/recording command, and uploads the results.

---

## 📷 Screen Previews

Here are some of the main screens from the Trackify / RIZWIQ Telemetry Control Hub:

### 1. Operator Dashboard Overview
![Operator Dashboard](trackify/dashboard/images/dashboard_page.png)

### 2. Device Screenshots Hub
![Device Screenshots Hub](trackify/dashboard/images/device_screenshots.png)

### 3. Remote Device Control Console
![Remote Device Control](trackify/dashboard/images/remote_control.png)

---

## 🔒 Security & Access Control

The dashboard implements a strict operator authentication gate to prevent unauthorized access:

- **Validation**: Submissions require both an Operator ID and an Access Token. Blank inputs are blocked.
- **Verification Limits**: If invalid credentials are provided, the remaining attempts count decrements.
- **Security Key Challenge**: After **3 failed attempts**, the system locks the standard login and demands a secure **Security Key** (configured as `"Jaihind"`). Passing the correct key resets failures and restores the login form.
- **Exit Lockout**: Clicking the **Back** option on the key challenge screen triggers an immediate **1-hour lockout period**. The authentication console is disabled, displaying a real-time countdown timer that persists across page refreshes.
- **Lockout Recovery**: Locked-out users can click `[!] Enter Security Key` to verify their identity and bypass the lockout screen with the correct key.

---

## 🚀 Key Features

- **Dashboard Overview** — Device info cards, battery, network types, and live presence indicator status tiles.
- **SMS & Calls** — Call logs (incoming, outgoing, missed), SMS threads, and interactive call statistics charts.
- **Live Location Tracking** — Live maps, history tracking, route plotting, and geofencing management.
- **Device Media** — Screenshots, screen recording sessions, gallery photos, and voice recording audio downloads.
- **App Control** — Live view of installed apps, app usage tracking, permission audits, and package blocking.
- **Remote Controls** — Live device streaming, remote camera captures, device lock controls, and custom shell commands.
- **Diagnostics Panel** — Interactive panel to check latency and connectivity of the 4 Firebase database shards.

---

## 🛠️ Tech Stack

- **Framework**: React 18 + Vite 5
- **Styling**: Tailwind CSS v3 (hacker-terminal CRT scanlines aesthetic)
- **Routing**: React Router v6
- **Realtime Database**: Firebase SDK v10 (Realtime Database & Firestore)
- **Icons**: React Icons (Feather Icons)

---

## 🚀 Getting Started

### 1. Installation
Clone the repository, navigate to the dashboard directory, and install dependencies:
```bash
cd trackify/dashboard
npm install
```

### 2. Running Locally
Start the development server:
```bash
npm run dev
```
The dashboard will open on `http://localhost:5173`.

### 3. Production Build
Generate optimized production bundles:
```bash
npm run build
npm run preview
```

---

## 📁 Project Structure

```
src/
├── components/     # Reusable UI components (StatCard, DataTable, Modal, etc.)
├── config/         # Firebase configuration and navigation route definitions
├── contexts/       # AppContext — state management, global toasts, and Auth handlers
├── data/           # Dummy mock datasets
├── layouts/        # App shells, sidebar navigation, and navbar headers
├── pages/          # Navigable views (Dashboard, Remote, Screenshots, Diagnostics, etc.)
└── App.jsx         # Navigation routing table
```

---

## ⚙️ Configuration & Credentials

### Firebase Configuration
Update your Firebase API credentials and database URLs in:
* `src/config/firebase.js`

### Credentials & Keys
For security compliance, the Operator ID, Access Token, and Security Key are kept secure. To configure or change access credentials:
* **Operator Credentials**: Set inside the `login` handler of `src/contexts/AppContext.jsx`.
* **Verification Key**: Set inside the `handleKeySubmit` handler of `src/pages/Login.jsx`.

### Hostinger Media Server
The media upload/download endpoint is managed by a PHP server.
- Set the base URL in `src/config/firebase.js` under `HOSTINGER_BASE_URL`.
- By default, it points to `http://localhost:8000` for local dev environments, and falls back to the production URL when deployed online.
