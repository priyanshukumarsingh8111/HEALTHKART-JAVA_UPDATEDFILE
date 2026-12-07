<div align="center">

# 🏥 HealthKart

### Healthcare · Pharmacy · Video Teleconsultation — in one Java stack

[![Java](https://img.shields.io/badge/Java-17%2B-007396?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![SQLite](https://img.shields.io/badge/SQLite-JDBC-003B57?logo=sqlite&logoColor=white)](https://www.sqlite.org/)
[![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?logo=mysql&logoColor=white)](https://www.mysql.com/)
[![Socket.IO](https://img.shields.io/badge/Socket.IO-netty--socketio-010101?logo=socketdotio&logoColor=white)](https://github.com/mrniko/netty-socketio)
[![WebRTC](https://img.shields.io/badge/WebRTC-Video%20Calls-333333?logo=webrtc&logoColor=white)](https://webrtc.org/)
[![Docker](https://img.shields.io/badge/Docker-ready-2496ED?logo=docker&logoColor=white)](#-docker)
[![License](https://img.shields.io/badge/License-see%20LICENSE-lightgrey)](LICENSE)

**Book a doctor → join a live video consult → get a digital prescription → order medicines → never miss a dose.**

[🚀 Quick start](#-quick-start) · [🧭 Pick your path](#-pick-your-path) · [🏗️ Architecture](#️-architecture) · [🔌 API](#-api-explorer) · [🗄️ Database](#️-database) · [🧪 Tests](#-verification--tests)

</div>

---

## 📖 Table of contents

<details open>
<summary><b>Click to expand / collapse</b></summary>

1. [What is HealthKart?](#-what-is-healthkart)
2. [Pick your path](#-pick-your-path)
3. [Feature tour](#-feature-tour)
4. [Tech stack](#-tech-stack)
5. [Quick start](#-quick-start)
6. [Configuration](#️-configuration)
7. [Architecture](#️-architecture)
8. [Database](#️-database)
9. [API explorer](#-api-explorer)
10. [Real-time & video calls](#-real-time--video-calls)
11. [Security model](#-security-model)
12. [OOP concepts map](#-oop-concepts-map)
13. [Project structure](#-project-structure)
14. [Docker](#-docker)
15. [Verification & tests](#-verification--tests)
16. [Troubleshooting](#-troubleshooting)
17. [Roadmap](#-roadmap)

</details>

---

## 💡 What is HealthKart?

HealthKart is a full-stack healthcare platform written in **core Java + Spring Boot**, with **pure JDBC** (no ORM) for data access. It ships with **two front-ends** on the same backend:

| 🌐 Web app | 🖥️ Desktop app |
| :--- | :--- |
| HTML / CSS / JavaScript pages served by Spring Boot on port **3000** | Java Swing GUI with the modern **FlatLaf** look |
| Patients, doctors and admins, each with their own dashboard | Five tabs: booking, medicine store, triage queue, prescriptions, DB inspector |
| Live notifications + WebRTC video rooms over Socket.IO (port **9092**) | Talks to the same DAO / service layer |

---

## 🧭 Pick your path

> Not sure where to start? Choose the row that matches you.

| I want to… | Go to |
| :--- | :--- |
| ▶️ **Just run it** and click around | [Quick start](#-quick-start) → [Demo accounts](#-demo-accounts) |
| 🩺 **Try it as a doctor / patient / admin** | [Feature tour](#-feature-tour) |
| 🧱 **Understand how it is built** | [Architecture](#️-architecture) → [Database](#️-database) |
| 🔌 **Call the API** | [API explorer](#-api-explorer) |
| 📹 **See how video calls work** | [Real-time & video calls](#-real-time--video-calls) |
| 🎓 **Review the OOP / Java concepts used** | [OOP concepts map](#-oop-concepts-map) |
| 🐳 **Deploy with Docker** | [Docker](#-docker) |
| 🛠️ **Fix something that is not working** | [Troubleshooting](#-troubleshooting) |

---

## ✨ Feature tour

<details>
<summary><b>🧑‍⚕️ Patient</b> — book, consult, order, remember</summary>

- Browse doctors by specialization, fee, experience and rating
- See **live free slots** and book one; double-booking is prevented server-side
- Join a **video consultation** room when the appointment starts
- Receive **digital prescriptions** and **medicine reminders**
- Search the **pharmacy catalog**, compare generic alternatives, add to cart and check out
- "My Health" portal with appointments, prescriptions, reminders and notifications
- **AI health assistant**: chat for reminders and a symptom **triage** endpoint (rule-based, no external AI service)

</details>

<details>
<summary><b>👨‍⚕️ Doctor</b> — manage the day, issue prescriptions</summary>

- Doctor dashboard with the appointment queue
- Start a call, chat in-call and **send a prescription live during the call**
- Mark appointments as completed
- Issue prescriptions that automatically generate patient reminders and notifications

</details>

<details>
<summary><b>🛡️ Admin</b> — oversee the system</summary>

- List users and toggle account active / inactive
- Inspect the live JDBC status of the database
- Run a **multi-threaded concurrency test** that proves the booking lock works
- Control the one-time legacy-password migration mode

</details>

<details>
<summary><b>🖥️ Desktop GUI tabs</b></summary>

| Tab | Purpose |
| :--- | :--- |
| Doctor Booking | Pick a doctor, date and slot |
| Medicine Store | Catalog and checkout |
| Appointment Triage Queue | Chronological queue (`PriorityQueue<Appointment>`) |
| Prescriptions & Reminders | Digital prescriptions and alarms |
| Database Inspector | Browse live tables via JDBC |

</details>

---

## 🧰 Tech stack

| Layer | Technology |
| :--- | :--- |
| Language | Java 17+ (`pom.xml` targets 17; the Dockerfile runs on JRE 21) |
| Web framework | Spring Boot 3.3.5 (`spring-boot-starter-web`) + Jakarta Servlets & a Servlet Filter |
| Database | **SQLite** (zero-setup) or **MySQL 8**; H2 is on the classpath too. All through **pure JDBC** |
| Real-time | `netty-socketio` 2.0.11 (Socket.IO server on its own port) |
| Video | Browser **WebRTC**, signalled through Socket.IO |
| Desktop UI | Java Swing + FlatLaf 3.5.1 |
| Passwords | Argon2id / BCrypt (`spring-security-crypto` + BouncyCastle) with a controlled legacy-SHA-256 migration |
| Tokens | HMAC-SHA256 signed WebSocket tokens |
| Build | Maven (wrapper included: `mvnw`, `mvnw.cmd`) |
| Front-end | Plain HTML / CSS / JavaScript, no framework |

---

## 🚀 Quick start

### ✅ Prerequisites

- **JDK 17 or newer** (`java -version`)
- Git
- *(optional)* MySQL 8 if you do not want SQLite

### 1️⃣ Clone

```bash
git clone https://github.com/priyanshukumarsingh8111/HEALTHKART-JAVA_UPDATEDFILE.git
cd HEALTHKART-JAVA_UPDATEDFILE
```

### 2️⃣ Pick a database

<details open>
<summary><b>Option A — SQLite (recommended, zero setup)</b></summary>

The default engine in `application.properties` is **MySQL**, so tell the app to use SQLite instead:

```bash
# Linux / macOS
export HEALTHKART_DB_TYPE=sqlite
```

```powershell
# Windows PowerShell
$env:HEALTHKART_DB_TYPE = "sqlite"
```

The database file is created at `data/healthkart.db`.

</details>

<details>
<summary><b>Option B — MySQL 8</b></summary>

```bash
export HEALTHKART_DB_TYPE=mysql
export HEALTHKART_DB_USERNAME=healthkart_app
export HEALTHKART_DB_PASSWORD=choose-a-strong-password
# optional: override the full URL
# export HEALTHKART_DB_URL="jdbc:mysql://localhost:3306/healthkart_db?useSSL=false&serverTimezone=UTC"
```

The database `healthkart_db` is created automatically (`createDatabaseIfNotExist=true`).

</details>

### 3️⃣ Build

```bash
./mvnw clean package          # Linux / macOS
.\mvnw.cmd clean package      # Windows
```

### 4️⃣ Run

<details open>
<summary><b>🌐 Web app</b></summary>

```bash
java -jar target/healthkart-server-1.0.0.jar
```

On Windows you can double-click **`run-app.bat`** instead.

| What | URL |
| :--- | :--- |
| Home | http://localhost:3000 |
| Login / register | http://localhost:3000/pages/login.html |
| Doctors | http://localhost:3000/pages/doctors.html |
| Pharmacy search | http://localhost:3000/pages/search.html |
| Cart | http://localhost:3000/pages/cart.html |
| My Health | http://localhost:3000/pages/my-health.html |
| Doctor dashboard | http://localhost:3000/pages/doctor-dashboard.html |
| DB console (admin) | http://localhost:3000/pages/database.html |
| Health check | http://localhost:3000/servlets/health |

</details>

<details>
<summary><b>🖥️ Desktop GUI</b></summary>

```bash
java "-Dloader.main=com.healthkart.gui.HealthKartGUI" \
     -cp target/healthkart-server-1.0.0.jar \
     org.springframework.boot.loader.launch.PropertiesLauncher
```

Or double-click **`run-gui.bat`**. You can also start the web server and the GUI together by passing `--gui`:

```bash
java -jar target/healthkart-server-1.0.0.jar --gui
```

</details>

### 🔑 Demo accounts

<details>
<summary><b>Click to reveal the seeded logins</b> (for local demos only, never use these in production)</summary>

| Role | Name | Email | Password |
| :--- | :--- | :--- | :--- |
| 👨‍⚕️ Doctor | Dr. Rahul Sharma | `rahul@healthkart.com` | `doctor123` |
| 👩‍⚕️ Doctor | Dr. Ananya Gupta | `ananya@healthkart.com` | `doctor123` |
| 🧑 Patient | Priya Sharma | `priya@example.com` | `patient123` |
| 🧑 Patient | Amit Kumar | `amit@example.com` | `patient123` |
| 🛡️ Admin | System Admin | `admin@healthkart.com` | `admin123` |

You can also register a new patient from the **Create Account** tab. The login page additionally exposes one-click demo users via `GET /api/auth/demo-users`.

</details>

---

## ⚙️ Configuration

All settings live in `application.properties` and can be overridden with environment variables.

| Environment variable | Default | Purpose |
| :--- | :--- | :--- |
| `PORT` | `3000` | Web server port |
| `HEALTHKART_SOCKET_PORT` | `9092` | Socket.IO / WebRTC signalling port |
| `HEALTHKART_DB_TYPE` | `mysql` | `mysql` or `sqlite` |
| `HEALTHKART_DB_URL` | local MySQL URL | JDBC URL for MySQL |
| `HEALTHKART_DB_USERNAME` | *(empty)* | MySQL user |
| `HEALTHKART_DB_PASSWORD` | *(empty)* | MySQL password |
| `HEALTHKART_DB_SQLITE_URL` | `jdbc:sqlite:data/healthkart.db` | SQLite location |
| `HEALTHKART_ALLOWED_ORIGINS` | `localhost:3000`, `127.0.0.1:3000`, `:5500` | Trusted CORS and Socket.IO origins (never `*`) |
| `HEALTHKART_TOKEN_SECRET` | *(random per start)* | HMAC secret for WebSocket tokens. **Set this in production**, otherwise tokens stop working after every restart |
| `HEALTHKART_ALLOW_LEGACY_SHA256_MIGRATION` | `true` | Upgrade old SHA-256 hashes on a verified login |

> 🔒 Keep secrets in environment variables or an untracked `.env` file. Never commit them.

---

## 🏗️ Architecture

```mermaid
flowchart TB
    subgraph Clients
        W["🌐 Web UI<br/>HTML · CSS · JS"]
        D["🖥️ Swing GUI<br/>FlatLaf"]
    end

    subgraph Spring["Spring Boot · :3000"]
        F["SecurityAndLoggingFilter<br/>UTF-8 · no-cache · security headers"]
        R["REST controllers<br/>/api/*"]
        S["Jakarta servlets<br/>/servlets/*"]
        SV["Service layer<br/>Appointment · Doctor · Medicine"]
        BG["BackgroundReminderWorker"]
    end

    subgraph RT["Socket.IO · :9092"]
        SIG["SignalingService<br/>WebRTC signalling"]
        PUB["Realtime<br/>event publisher"]
    end

    subgraph Data["Data access"]
        DAO["DAO layer<br/>CrudDao&lt;T, ID&gt; + 8 impls"]
        CM["DatabaseConnectionManager<br/>schema + connections"]
        JS["JsonStore<br/>(db.json)"]
    end

    DB[("SQLite / MySQL")]

    W --> F --> R & S
    D --> SV
    R & S --> SV --> DAO --> CM --> DB
    R -. "reminders · AI chat" .-> JS
    R --> PUB
    W <-. "events + video signalling" .-> SIG
    PUB --> SIG
    BG --> DAO
```

**Layers at a glance**

| Layer | Package | Responsibility |
| :--- | :--- | :--- |
| Presentation | `gui`, static HTML/JS | Swing panels and web pages |
| Web | `*Controller`, `servlet` | REST + servlet endpoints, RBAC checks |
| Service | `service` | Booking rules, ranking, inventory, reminder worker |
| Data access | `model.dao`, `db` | Pure JDBC with `PreparedStatement` |
| Domain | `model` | Entities, inheritance hierarchy |
| Cross-cutting | `security`, `exception` | Hashing, tokens, auth context, custom exceptions |

### 📅 How a booking works

```mermaid
sequenceDiagram
    autonumber
    actor P as Patient
    participant API as AppointmentController
    participant DAO as AppointmentDaoImpl
    participant DB as Database
    participant RT as Realtime (Socket.IO)
    actor Doc as Doctor

    P->>API: GET /api/appointments/slots
    API-->>P: free slots
    P->>API: POST /api/appointments/book
    API->>DAO: bookAppointmentWithLock()
    Note over DAO: BOOKING_LOCK (ReentrantLock)<br/>one thread at a time
    DAO->>DB: check booked_slots, then insert<br/>appointment + slot (transaction)
    alt slot already taken
        DAO-->>API: SlotConflictException
        API-->>P: conflict, pick another slot
    else slot free
        DAO-->>API: Appointment
        API->>RT: emit realtime_notification
        RT-->>Doc: 🔔 new appointment
        API-->>P: confirmed + join URL
    end
```

---

## 🗄️ Database

The schema is created automatically on first start by `DatabaseConnectionManager` (separate DDL for SQLite and MySQL). There are **9 tables**.

```mermaid
erDiagram
    USERS ||--o{ APPOINTMENTS : "patient_email"
    DOCTORS ||--o{ APPOINTMENTS : "doctor_id"
    APPOINTMENTS ||--|| BOOKED_SLOTS : "appointment_id"
    APPOINTMENTS ||--o{ PRESCRIPTIONS : "appointment_id"
    USERS ||--o{ PRESCRIPTIONS : "patient_email"
    USERS ||--o{ REMINDERS : "patient_email"
    USERS ||--o{ NOTIFICATIONS : "patient_email"
    USERS ||--o{ ORDERS : "user_email"

    USERS {
        string id PK
        string email UK
        string role "PATIENT / DOCTOR / ADMIN"
        string password_hash
        string doctor_id
        int active
    }
    DOCTORS {
        string id PK
        string specialization
        double consultation_fee
        int experience
        double rating
        text available_time_slots
    }
    MEDICINES {
        string id PK
        string category
        double price
        int stock_quantity
        text providers_json
    }
    APPOINTMENTS {
        string appointment_id PK
        string doctor_id
        string patient_email
        string date
        string time
        string status "default CONFIRMED"
        string join_url
    }
    BOOKED_SLOTS {
        string slot_key PK "doctor + date + time"
        string appointment_id
        string status
    }
    PRESCRIPTIONS {
        string id PK
        string appointment_id
        text diagnosis
        text medicines_json
    }
    REMINDERS {
        string id PK
        string medicine
        string time
        int active
    }
    NOTIFICATIONS {
        string id PK
        string type
        int is_read
    }
    ORDERS {
        string order_id PK
        string user_email
        double total_amount
        string payment_status
        string order_status
        text items_json
    }
```

<details>
<summary><b>💡 Why <code>booked_slots</code> exists</b></summary>

`slot_key` is a **primary key** built from doctor, date and time. Even if two requests slip past the application lock (for example on two server instances), the database itself rejects the second insert. That gives you defence in depth: a Java lock for speed, a DB constraint for correctness.

</details>

<details>
<summary><b>📦 Seed data</b> (<code>db.json</code>)</summary>

6 doctors · 16 medicines · 13 appointments · 8 prescriptions · 28 reminders · 21 notifications. A bundled `healthkart.db` SQLite file is also included.

</details>

---

## 🔌 API explorer

Base URL: `http://localhost:3000`. Click a group to expand it.

<details>
<summary><b>🔐 Auth</b> — <code>/api/auth</code></summary>

| Method | Path | Description |
| :--- | :--- | :--- |
| `POST` | `/login` | Log in, returns a session/token |
| `POST` | `/register` | Create a patient account |
| `GET` | `/me` | Current user |
| `GET` | `/ws-token` | Signed token for the Socket.IO connection |
| `POST` | `/change-password` | Change password |
| `POST` | `/logout` | Log out |
| `GET` | `/demo-users` | One-click demo accounts for the login page |

<details>
<summary>Example</summary>

```bash
curl -X POST http://localhost:3000/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"priya@example.com","password":"patient123"}'
```

</details>

</details>

<details>
<summary><b>🩺 Doctors & medicines</b> — <code>/api</code></summary>

| Method | Path | Description |
| :--- | :--- | :--- |
| `GET` | `/doctors` | List doctors |
| `GET` | `/doctors/{id}` | One doctor |
| `GET` | `/medicines` | Pharmacy catalog |
| `GET` | `/medicines/{id}` | One medicine |

</details>

<details>
<summary><b>📅 Appointments & notifications</b> — <code>/api</code></summary>

| Method | Path | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/appointments/slots` | | Free slots for a doctor/date |
| `POST` | `/appointments/book` | | Book a slot (lock-protected) |
| `GET` | `/appointments/my` | | My appointments |
| `GET` | `/appointments/doctor/{doctorId}` | 👨‍⚕️ Doctor / 🛡️ Admin | A doctor's queue |
| `POST` | `/appointments/{id}/cancel` | | Cancel and free the slot |
| `POST` | `/appointments/{id}/complete` | 👨‍⚕️ Doctor / 🛡️ Admin | Mark completed |
| `POST` | `/webrtc/verify-access` | | Check you may join a call room |
| `GET` | `/notifications` | | My notifications |
| `POST` | `/notifications/mark-read` | | Mark as read |

</details>

<details>
<summary><b>💊 Prescriptions & reminders</b> — <code>/api</code></summary>

| Method | Path | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/prescriptions` | | List prescriptions |
| `GET` | `/prescriptions/{id}` | | One prescription |
| `POST` | `/prescriptions` | 👨‍⚕️ Doctor / 🛡️ Admin | Issue a prescription |
| `GET` | `/reminders` | | List reminders |
| `POST` | `/reminders` | | Create a reminder |
| `PUT` | `/reminders/{id}` | | Update a reminder |
| `DELETE` | `/reminders/{id}` | | Delete a reminder |

</details>

<details>
<summary><b>🛒 Orders</b> — <code>/api/orders</code></summary>

| Method | Path | Description |
| :--- | :--- | :--- |
| `POST` | `/` | Place an order |
| `GET` | `/` | Order history |
| `GET` | `/{id}` | One order |

</details>

<details>
<summary><b>🤖 AI assistant</b> — <code>/api/ai</code> (login required)</summary>

| Method | Path | Description |
| :--- | :--- | :--- |
| `POST` | `/chat` | Rule-based health assistant (can create reminders from plain text such as "take paracetamol at 8 pm") |
| `POST` | `/triage` | Symptom triage |

> This is **pattern-matching logic**, not a call to an external LLM.

</details>

<details>
<summary><b>🛡️ Admin & diagnostics</b> — 🛡️ Admin only</summary>

| Method | Path | Description |
| :--- | :--- | :--- |
| `GET` | `/api/admin/users` | List users |
| `POST` | `/api/admin/users/{id}/toggle-active` | Enable / disable a user |
| `GET` | `/api/admin/password-migration-status` | Legacy-hash migration status |
| `POST` | `/api/admin/password-migration/legacy-mode` | Toggle legacy migration |
| `GET` | `/api/jdbc/status` | Live JDBC / pool status |
| `POST` | `/api/jdbc/concurrency-test` | Run the multi-thread booking race test |

</details>

<details>
<summary><b>🧩 Jakarta servlets</b> — <code>/servlets</code></summary>

| Path | Servlet |
| :--- | :--- |
| `/servlets/auth` | `AuthServlet` |
| `/servlets/appointments` | `AppointmentServlet` |
| `/servlets/prescriptions` | `PrescriptionServlet` (doctor/admin only) |
| `/servlets/medicines`, `/servlets/catalog` | `MedicineCatalogServlet` |
| `/servlets/health` | `HealthCheckServlet` (also used by Docker health checks) |

</details>

---

## 📹 Real-time & video calls

Socket.IO runs on **port 9092** (a separate Netty server; it cannot share Spring's port). Each user joins a private room named `user_<email>` for targeted notifications.

```mermaid
sequenceDiagram
    autonumber
    actor Doc as Doctor
    participant S as SignalingService
    actor Pat as Patient

    Doc->>S: register_user, join_room
    Pat->>S: register_user, join_room
    Doc->>S: start_doctor_call
    S-->>Pat: incoming call
    Pat->>S: accept_doctor_call
    S-->>Doc: doctor_call_accepted
    S-->>Doc: room_ready
    S-->>Pat: room_ready
    Doc->>S: webrtc_offer
    S-->>Pat: webrtc_offer
    Pat->>S: webrtc_answer
    S-->>Doc: webrtc_answer
    Doc-->>Pat: ice_candidate (both ways)
    Note over Doc,Pat: Peer-to-peer media flows directly
    Doc->>S: in_call_prescription
    S-->>Pat: prescription appears live
    Doc->>S: end_call
    S-->>Pat: peer_left
```

<details>
<summary><b>📨 All Socket.IO events</b></summary>

**Client → server**

`register_user` · `join_room` · `start_doctor_call` · `accept_doctor_call` · `decline_doctor_call` · `webrtc_offer` · `webrtc_answer` · `ice_candidate` · `in_call_chat` · `in_call_prescription` · `screen_share_status` · `end_call`

**Server → client**

| Event | Sent when |
| :--- | :--- |
| `room_ready` | Both participants are in the room |
| `room_error` | Not authorised / invalid room / wrong role |
| `doctor_call_accepted` | Patient accepted the call |
| `peer_left` | The other side disconnected |
| `realtime_notification` | Appointment or prescription notification |
| `new_prescription` | A prescription was issued |
| `reminders_updated` | Reminders changed |
| `order_placed` | An order was placed |

Rules enforced server-side: **only doctors can start calls and broadcast prescriptions**, and only participants of the appointment can enter its room.

</details>

---

## 🔒 Security model

| Area | What is implemented |
| :--- | :--- |
| **Passwords** | Argon2id hashing; legacy SHA-256 hashes can be upgraded once on a verified login (can be switched off) |
| **RBAC** | Server-side `AuthContext.requireRole(...)` for `PATIENT`, `DOCTOR`, `ADMIN` |
| **SQL injection** | Parameterised `PreparedStatement` everywhere |
| **Race conditions** | `ReentrantLock` + DB primary key on `booked_slots` + transactions with rollback |
| **WebSockets** | HMAC-SHA256 signed tokens (`/api/auth/ws-token`), room membership checks, explicit origin allow-list |
| **HTTP hardening** | `SecurityAndLoggingFilter`: UTF-8, `no-cache` on API responses, security headers |
| **CORS** | Explicit origins only |
| **Secrets** | Read from environment variables, nothing hard-coded for DB credentials |

---

## 🎓 OOP concepts map

<details>
<summary><b>Click to see where each Java concept lives</b></summary>

| Concept | Where |
| :--- | :--- |
| **Inheritance (multi-level)** | `Doctor → Person → BaseEntity`, `User → Person → BaseEntity`, `Order → BaseEntity` |
| **Polymorphism** | Overridden `getRoleDescription()` / `getEntitySummary()` |
| **Interfaces & generics** | `CrudDao<T, ID>`, `DoctorDao`, `UserDao`, `MedicineDao`, `OrderDao`, `DataResult<T>` |
| **Custom exceptions** | `HealthKartException → SlotConflictException, ValidationException, DatabaseException` (+ `EntityNotFoundException`) |
| **Collections** | `List<Medicine>` with `Comparable`, `TreeSet<String>` for sorted categories, `PriorityQueue<Appointment>` for triage |
| **Multithreading** | `ReentrantLock BOOKING_LOCK` in `AppointmentDaoImpl.bookAppointmentWithLock`, `BackgroundReminderWorker` |
| **JDBC** | `AbstractJdbcDao` template, `DatabaseConnectionManager`, transactions and `ResultSet` mapping |
| **Streams / Lambdas / Optional** | Service and controller layers |
| **Servlets & Filters** | `servlet/*`, `SecurityAndLoggingFilter` |
| **GUI** | Swing + FlatLaf (`gui/*`) |

</details>

---

## 🗂️ Project structure

> The intended layout is the standard Maven one (`src/main/java`, `src/main/resources`, `public/`, `data/`). Use this tree when organising the repository.

```text
healthkart/
├── pom.xml                      # Maven build (Spring Boot 3.3.5)
├── mvnw / mvnw.cmd              # Maven wrapper
├── Dockerfile · docker-compose.yml
├── run-app.bat · run-gui.bat    # Windows launchers
├── data/
│   ├── healthkart.db            # SQLite database
│   └── db.json                  # Seed data / JSON store
├── public/                      # Static front-end
│   ├── index.html · style.css
│   ├── css/  js/                # common.js, nav-auth.js, main.js
│   ├── pages/                   # login, doctors, search, compare, cart,
│   │                            # my-health, doctor-dashboard, call, database
│   └── images/                  # doctors/, medicines/, hero/
└── src/main/
    ├── resources/application.properties
    └── java/com/healthkart/
        ├── HealthKartApplication.java      # entry point
        ├── WebConfig.java                  # routing, servlet registration
        ├── *Controller.java                # Auth, Appointment, Catalog, Order,
        │                                   # Prescription, Admin, Database, Ai
        ├── Realtime.java · SignalingService.java   # Socket.IO
        ├── JsonStore.java · Util.java · Api*.java
        ├── ArchitectureVerificationRunner.java
        ├── db/            DatabaseConnectionManager
        ├── model/         BaseEntity, Person, User, Doctor, Medicine,
        │   └── dao/       Appointment, Order, Prescription, Reminder, ...
        ├── service/       Appointment, Doctor, Medicine, BackgroundReminderWorker
        ├── servlet/       Auth, Appointment, Prescription, Catalog, Health, Filter
        ├── security/      PasswordHasher, AuthContext, WsTokenService
        ├── exception/     HealthKartException + 4 subclasses
        └── gui/           HealthKartGUI + 5 panels
```

---

## 🐳 Docker

```bash
# build the jar first, then:
docker compose up --build
```

| Port | Service |
| :--- | :--- |
| `3000` | Web app + REST API |
| `9092` | Socket.IO / WebRTC signalling |

- Data persists in the mounted `data/` volume.
- Timezone is `Asia/Kolkata`.
- The container health check calls `/servlets/health`.
- The compose file defaults to **SQLite**; a MySQL service is included, commented out.

> ⚠️ `docker-compose.yml` uses `context: ./healthkart-java` and the Dockerfile copies `data/` and `public/`. Make sure your folders match that layout (see [Project structure](#️-project-structure)).

---

## 🧪 Verification & tests

An in-repo runner exercises the architecture end to end, including a **5-thread double-booking race**: exactly one thread must succeed, and the other four must be rejected cleanly.

```bash
java "-Dloader.main=com.healthkart.ArchitectureVerificationRunner" \
     -cp target/healthkart-server-1.0.0.jar \
     org.springframework.boot.loader.launch.PropertiesLauncher
```

You can also trigger the same race from the browser as admin: **Database console → Concurrency test**, or `POST /api/jdbc/concurrency-test`.

```bash
./mvnw test        # Maven unit tests
```

---

## 🛠️ Troubleshooting

<details>
<summary><b>The app fails at startup with a MySQL / access-denied error</b></summary>

The default `HEALTHKART_DB_TYPE` is `mysql` and the username/password are empty. Either set the MySQL credentials or switch to SQLite: `export HEALTHKART_DB_TYPE=sqlite`.

</details>

<details>
<summary><b>The pages are blank / 404</b></summary>

Static files are served from `./public/` relative to where you start the app. Run the jar from the project root and make sure `public/` exists.

</details>

<details>
<summary><b>Video call or live notifications do not connect</b></summary>

1. Port **9092** must be reachable.
2. Your page's origin must be in `HEALTHKART_ALLOWED_ORIGINS`.
3. Set a fixed `HEALTHKART_TOKEN_SECRET`; a random one is generated on every restart and invalidates old tokens.
4. Camera and microphone need `localhost` or HTTPS.

</details>

<details>
<summary><b>Port 3000 is already in use</b></summary>

`PORT=8080 java -jar target/healthkart-server-1.0.0.jar` (and add the new origin to `HEALTHKART_ALLOWED_ORIGINS`).

</details>

<details>
<summary><b>Swing GUI does not open</b></summary>

The GUI needs a desktop session; it is skipped in headless environments (servers, containers).

</details>

---

## 🗺️ Roadmap

- [x] Doctor booking with race-condition-safe slots
- [x] WebRTC video consultation with in-call chat and prescriptions
- [x] Pharmacy catalog, cart and orders
- [x] Prescriptions, reminders and notifications
- [x] Role-based access, Argon2id hashing, signed WebSocket tokens
- [x] Swing desktop GUI
- [ ] Move reminders, prescriptions and AI chat fully onto JDBC (they still use the JSON store in places)
- [ ] Add `.env.example` and a one-command setup script
- [ ] Payment gateway integration (currently COD-style payment status)
- [ ] TURN server for video calls behind strict NATs
- [ ] CI pipeline (build + tests on every push)
- [ ] Proper unit and integration test suite under `src/test`

---

## 🤝 Contributing

1. Fork the repo and create a branch: `git checkout -b feature/my-change`
2. Commit your work and push the branch
3. Open a Pull Request describing what changed and why

## 📄 License

Released under the terms in [LICENSE](LICENSE).

<div align="center">

Built with ☕ Java by **[@priyanshukumarsingh8111](https://github.com/priyanshukumarsingh8111)**

⭐ If this project helped you, consider giving it a star.

</div>
