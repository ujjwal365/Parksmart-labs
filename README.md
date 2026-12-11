# Smart Parking Garage (`Parksmart-labs`)

A **Java 17** multi-storey automated car parking management system built with **Maven**, **JUnit 5**, an **interactive CLI**, an **embedded HTTP REST server + Web Dashboard**, and **CSV file persistence**.

---

## Table of Contents
1. [Key Features](#key-features)
2. [Architecture & Data Flow](#architecture--data-flow)
3. [Project Modules](#project-modules)
4. [Java Concepts Demonstrated](#java-concepts-demonstrated)
5. [Setup & Execution Guide](#setup--execution-guide)
6. [Testing & Verification Evidence](#testing--verification-evidence)
7. [Known Limitations & Future Scope](#known-limitations--future-scope)

---

## Key Features

- **Multi-Storey 2D Grid Layout** (`3 floors × 10 slots = 30 bays` by default):
  - Slots `0–1`: `SMALL` (Bikes)
  - Slots `2–6`: `REGULAR` (Cars)
  - Slot `7`: `LARGE` (SUVs)
  - Slots `8–9`: `EV_CHARGING` (Electric Vehicles)
- **Nearest-Slot Allocation with Smart Fallback (`SlotAllocator`)**:
  - Distance score: `(floor * 20) + slotIndex` from exit gate `(Floor 0, Slot 0)`.
  - Automatic fallback when preferred bays are full (e.g., `EV` falls back to `REGULAR`/`LARGE` without charging fee; `BIKE` falls back to `REGULAR`/`LARGE`; `CAR` falls back to `LARGE`).
- **Dynamic Fee Calculation (`FeeCalculator`)**:
  - **Grace Period:** First `30 minutes` free (`₹0.00`).
  - **Hourly Rounding:** Rounded up per started hour via `Math.ceil` after grace period.
  - **Rates & 24-Hour Daily Caps:**
    - `BIKE`: `₹10/hr` (Cap: `₹80/day`)
    - `CAR`: `₹30/hr` (Cap: `₹250/day`)
    - `SUV`: `₹50/hr` (Cap: `₹400/day`)
    - `EV`: `₹40/hr` (Cap: `₹350/day`) + EV charging (`₹60` flat + `₹15/hr` only when parked in an `EV_CHARGING` slot)
- **Wrong-Slot Fine Enforcement**:
  - Reassigns a vehicle caught in the wrong bay via `reportWrongSlot(...)`, frees the original bay, and adds a `₹850.00` fine (`WRONG_SLOT_FINE`).
- **Operations & Analytics**:
  - Slot maintenance toggle (`setSlotMaintenance`), slot reservations (`reserveSlot` / `cancelReservation`), VIP pass registry (`addVipPlate` / `isVip`), payment status tracking (`Ticket.markPaid`), live summary snapshot (`GarageSummary` record), and per-vehicle-type revenue analytics.
- **CSV File Persistence (`GarageStorage`)**:
  - Automatically saves completed ticket history to `data/garage_history.csv` on checkout/exit in interactive CLI mode and reloads previous sessions on startup.
- **Three Ways to Run**:
  - Interactive Console Menu + Live Web Dashboard (`http://localhost:8080`)
  - Web-Only Dashboard (`--web`)
  - 10-Vehicle Scripted Demo (`--demo`) & Automated End-to-End Verifier (`--verify`)

---

## Architecture & Data Flow

```text
  [Console CLI (Main)]   OR   [Web Browser (index.html)]
            │                              │
            ▼                              ▼
   InputValidator (member3)       WebServer (member3, HttpServer)
            │                              │
            └──────────────┬───────────────┘
                           ▼
               ParkingGarage (member1)  [synchronized core]
                 ├── 2D Grid: ParkingSlot[][]
                 ├── HashMap<String, Ticket> (O(1) active lookup)
                 ├── ArrayList<Ticket>       (ordered audit history)
                 ├── HashSet<String>         (uniqueVisitors, vipPlates)
                 ├── SlotAllocator (member2) (nearest compatible bay)
                 ├── FeeCalculator (member2) (grace, ceil, daily cap, EV)
                 └── GarageStorage (member1) (CSV persistence via NIO Files)
```

### End-to-End Lifecycle
1. **Entry (`parkVehicle`)**: Validates/normalizes plate (`MH12AB1234`), checks `activeTickets` (`HashMap`) for duplicates, finds the nearest available bay via `SlotAllocator`, marks the `ParkingSlot` occupied, creates a `Ticket`, and records the plate in `uniqueVisitors` (`HashSet`).
2. **Lookup / Operations**: `findVehicle(plate)` resolves the slot in `O(1)`; admins can toggle maintenance, reserve slots, register VIPs, or apply a wrong-slot fine.
3. **Checkout (`exitVehicle`)**: Computes `FeeBreakdown` via `FeeCalculator`, vacates the bay, closes the `Ticket`, appends it to `ticketHistory`, updates `totalRevenue`, and persists history to `data/garage_history.csv` (in CLI mode).

---

## Project Modules

| Package | Role | Key Classes |
|---|---|---|
| `member1` | **Backbone** (Data Model, Garage State, Persistence) | `ParkingGarage`, `ParkingSlot`, `Vehicle`, `VehicleType`, `SlotType`, `Ticket`, `GarageSummary`, `GarageStorage` |
| `member2` | **Brain & Entry Point** (Algorithms & CLI) | `Main`, `SlotAllocator`, `FeeCalculator`, `FeeBreakdown` |
| `member3` | **Face** (Web Server, Validation, Exceptions, Reporting) | `WebServer`, `GaragePrinter`, `InputValidator`, `SystemVerifier`, `DuplicateVehicleException`, `GarageFullException`, `VehicleNotFoundException`, `InvalidInputException` |
| `src/main/resources/web` | **Frontend UI** | `index.html` (Live 2D floor grid, park/exit/find controls, revenue stats) |
| `src/test/java/garage` | **JUnit 5 Test Suite** | `ParkingGarageTest`, `SlotAllocatorTest`, `FeeCalculatorTest` |

---

## Java Concepts Demonstrated

- **Object-Oriented Programming (OOP)**: Encapsulation across `ParkingGarage`, `ParkingSlot`, `Vehicle`, and `Ticket`; behavior-rich enums (`VehicleType`, `SlotType`); Java 17 `record`s (`GarageSummary`, `FeeBreakdown`).
- **Collections Framework**:
  - `ParkingSlot[][]` 2D array for fixed floor/bay coordinates
  - `HashMap<String, Ticket>` for `O(1)` active vehicle lookup & duplicate detection
  - `ArrayList<Ticket>` / `ArrayList<ParkingSlot>` for ordered history and dynamic slot lists
  - `HashSet<String>` / `Set<SlotType>` for deduplicated `uniqueVisitors`, `vipPlates`, and `compatibleSlotSet`
- **Streams & Lambdas**: Used in `ParkingGarage` and `GarageStorage` (`Arrays.stream(grid).flatMap(...)`, `.filter(...)`, `.map(...)`, `Collectors.groupingBy(...)`, `Collectors.summingDouble(...)`, `Stream.concat(...)`).
- **Concurrency & Thread Safety**: `synchronized` methods on `ParkingGarage` (`parkVehicle`, `exitVehicle`, `reportWrongSlot`, `setSlotMaintenance`, `reserveSlot`, `saveHistory`, `loadHistory`, `reset`) protect shared state under concurrent HTTP requests from `com.sun.net.httpserver.HttpServer`.
- **File Handling & Resource Management**: `GarageStorage` uses `java.nio.file.Files` (`BufferedWriter` / `BufferedReader`) with `try-with-resources` for safe CSV persistence.
- **Custom Exception Handling**: Checked and unchecked domain exceptions (`DuplicateVehicleException`, `GarageFullException`, `VehicleNotFoundException`, `InvalidInputException`) plus input validation (`InputValidator`, `Objects.requireNonNull`).

---

## Setup & Execution Guide

### Prerequisites
- **Java 17+** (`javac` / `java` on `PATH`)
- Included Maven Wrapper (`.\mvn.cmd` on Windows, `./mvn` on Linux/macOS) — no separate Maven installation required.

### Commands (PowerShell / Windows)

```powershell
# 1. Compile the project
.\mvn.cmd compile

# 2. Run all JUnit 5 unit tests
.\mvn.cmd test

# 3. Run full interactive CLI + Web Dashboard
.\mvn.cmd compile exec:java

# 4. Run Web Dashboard only (opens http://localhost:8080)
.\mvn.cmd compile exec:java "-Dexec.args=--web"

# 5. Run 10-vehicle automated console demo
.\mvn.cmd -q exec:java "-Dexec.args=--demo"

# 6. Run end-to-end Frontend + Backend integration verification
.\mvn.cmd -q exec:java "-Dexec.args=--verify"
```

---

## Testing & Verification Evidence

### 1. JUnit 5 Unit Tests (`.\mvn.cmd test`)
**Result:** **27 / 27 tests passing** (`0 Failures, 0 Errors, 0 Skipped`)
- `garage.FeeCalculatorTest` — **6 tests**: Grace period, hourly `Math.ceil` rounding, bike/car/SUV rates, 24-hour daily cap, EV charging vs EV fallback (`₹0` charging), invalid inputs.
- `garage.SlotAllocatorTest` — **8 tests**: Nearest-slot priority (`(floor * 20) + slot`), EV preferred vs regular fallback, bike/car/SUV compatibility, maintenance bay skipping, `GarageFullException`.
- `garage.ParkingGarageTest` — **13 tests**: Park/exit lifecycle, duplicate plate rejection, vehicle lookup, cumulative revenue, analytics & `GarageSummary`, wrong-slot `₹850` fine, `VehicleType.fromString` & owner metadata, maintenance toggle & reservations, VIP plates & stream analytics, and `@TempDir` CSV file persistence round-trip.

### 2. Integration Verification (`.\mvn.cmd -q exec:java "-Dexec.args=--verify"`)
**Result:** **8 / 8 checks passing**
1. `GET /` serves `index.html` with `200 OK`
2. `GET /api/garage` returns 2D layout and `totalCapacity: 30`
3. `POST /api/park` allocates nearest bay `F0-S02` for `CAR`
4. `GET /api/find` locates active vehicle at `F0-S02`
5. `POST /api/exit` computes checkout receipt and `FeeBreakdown`
6. `POST /api/demo` executes 10-vehicle simulation including EV fallback
7. Post-demo state verifies 9 active vehicles and per-type revenues
8. `POST /api/reset` resets garage to `0` active vehicles

---

## Known Limitations & Future Scope

- **CSV Persistence Scope**: `GarageStorage` persists completed checkout history (`ticketHistory`, revenue, unique visitors) across CLI restarts; currently parked active tickets and slot reservation flags are in-memory for the active session, and web-only mode (`--web`) starts fresh per run.
- **Database Migration**: Persistence currently uses local CSV files (`data/garage_history.csv`) rather than a relational database; swapping `GarageStorage` with a JDBC/SQLite repository is a clean drop-in upgrade.
- **Allocator Complexity**: `SlotAllocator` scans the 2D grid in `O(F × S)` time (at most 30 checks for `3 × 10`). For large garages (e.g., `10,000+` slots), maintaining per-type `PriorityQueue` min-heaps would improve allocation to `O(log N)`.
