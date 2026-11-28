# 🎬 VibeStream

**A Scalable Microservices-Based Adaptive Video Streaming and Social Watch Party Platform**

B.Tech Capstone Project — Dept. of Computer Science & Engineering, NIET Greater Noida

<!-- ![Status](https://img.shields.io/badge/status-in%20development-orange)
![Frontend](https://img.shields.io/badge/frontend-React-61DAFB)
![Backend](https://img.shields.io/badge/backend-Spring%20Boot-6DB33F)
![Storage](https://img.shields.io/badge/storage-AWS%20S3-FF9900) -->

---

## 📖 Overview

VibeStream is a video streaming platform built on a microservices architecture. It supports adaptive-bitrate streaming using HLS and is being extended with a **Social Watch Party** feature, where friends can watch a video together in a synchronized room with chat and reactions, a "cinema hall" experience in the browser.

---

## ✨ Features

### ✅ Implemented

| Service | Responsibility |
|---|---|
| **Content Service** | Manages content/catalog metadata |
| **Video Service** | Handles video upload and management |
| **Encoding Service** | Transcodes videos to HLS at **360p, 480p, 720p and 1080p** |
| **Streaming Service** | Serves adaptive HLS streams to the client |

### 🚧 In Progress

| Component | Status |
|---|---|
| **Watch Party Service** (`watch-party-service`, port `8085`) | REST APIs running locally and tested via Postman. WebSocket features (playback sync, chat, reactions) are **not yet tested**. |

**Watch Party design decisions**
- Only the **host** controls playback (play / pause / seek)
- If the host leaves, another member is promoted to host
- Room capacity is **5 members** (may change later)
- First release supports **text chat and emoji only** (no voice notes)
- Backend is built first; frontend integration follows

### 🗺️ Planned (Next Phase)

- Redis and WebSocket-based synchronized playback
- Real-time chat, reactions and voice messages
- Kafka-based event processing
- Analytics, Recommendation and Notification services
- WebRTC live voice
- API Gateway

> These planned items are **not implemented yet**.

---

## 🏗️ Architecture

```
                  ┌────────────────────┐
                  │   React Frontend   │
                  └─────────┬──────────┘
                            │
     ┌──────────┬───────────┼────────────┬────────────────┐
     ▼          ▼           ▼            ▼                ▼
 Content     Video      Encoding     Streaming       Watch Party
 Service     Service    Service      Service         Service (WIP)
                            │            │
                            └─────┬──────┘
                                  ▼
                              AWS S3
                        (video & HLS storage)
```

---

## 🛠️ Tech Stack

| Layer | Technology |
|---|---|
| Frontend | React |
| Backend | Spring Boot (Java) |
| Architecture | Microservices |
| Cloud Storage | AWS S3 |
| Streaming | HLS (adaptive bitrate) |
| API Testing | Postman |

**Planned:** Redis, WebSocket, Kafka, WebRTC

---

## 📁 Project Structure

```
vibestream/
├── backend/
│   ├── content-service/
│   ├── video-service/
│   ├── encoding-service/
│   ├── streaming-service/
│   └── watch-party-service/      # port 8085
└── frontend/
```

*(Adjust folder names to match your repository.)*

---

## 🚀 Getting Started

### Prerequisites

- Java (JDK) and Maven/Gradle
- Node.js and npm
- An AWS account with an S3 bucket and credentials
- FFmpeg, if your Encoding Service uses it locally for HLS transcoding

### Backend

```bash
cd backend/<service-name>
./mvnw spring-boot:run
```

Run each microservice separately. The Watch Party Service runs on port `8085`.

### Frontend

```bash
cd frontend
npm install
npm start
```

### Configuration

Set your AWS S3 bucket name, region and credentials in each service's configuration (e.g. `application.properties`). **Never commit credentials to the repository.**

---

## 🧪 Testing

- Watch Party Service REST APIs have been tested manually in Postman.
- WebSocket flows (sync, chat, reactions) are pending.

---

## 🌐 Live Demo

Not deployed yet. *(Add the URL here once deployed.)*

---

## 👥 Team

| Name | Role |
|---|---|
| **Suraj Prajapati** | Author / Developer |
| **Kajal Kumari** | Author, Front End and AWS S3 management |

**Supervisor:** Ms. Sana Anjum, Assistant Professor, Noida Institute of Engineering and Technology

---

## 📄 Publications

A research paper on VibeStream is currently in preparation and has not been published.

---

## 📜 License

Add your license here (e.g. MIT), or state that this is an academic project.