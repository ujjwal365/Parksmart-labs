# Member 3 (Face, Validation & Integration) — Quick Code & Viva Reference

This guide summarizes all **8 files** in `src/main/java/member3/` covering input validation, console UI, custom exceptions, REST API server, and end-to-end verification.

---

## 1. File Map

| File | What It Represents | Key Methods / Purpose |
|---|---|---|
| `InputValidator.java` | Console & API input validation | `validateAndNormalizePlate()`, `validateSlotId()`, `parseMenuChoice()`, `parseVehicleType()`, `parsePaymentMethod()` |
| `GaragePrinter.java` | Console UI & receipt renderer | `printGarage()`, `printLegend()`, `printReceipt()`, `printRevenueAndHistory()` (uses `GarageSummary` & `Map<VehicleType, Double>`) |
| `WebServer.java` | Embedded Java `HttpServer` REST API | Serves `index.html` and `/api/garage`, `/api/park`, `/api/exit`, `/api/wrong-slot`, `/api/find`, `/api/demo`, `/api/reset`, `/api/history` |
| `SystemVerifier.java` | Automated integration verifier | Runs 9 live HTTP checks (`--verify`) covering frontend, park/find/exit, wrong-slot fine, demo, and reset |
| `DuplicateVehicleException.java` | Custom checked exception | Thrown when an already-parked license plate tries to enter |
| `GarageFullException.java` | Custom checked exception | Thrown when no compatible slot is available |
| `InvalidInputException.java` | Custom checked exception | Thrown on invalid plate format, slot ID, vehicle type, or menu input |
| `VehicleNotFoundException.java` | Custom checked exception | Thrown when finding or exiting a plate/ticket not in the garage |

---

## 2. Java Concepts & Design Highlights

- **Custom Exception Handling**: Domain-specific checked exceptions separate validation errors (`InvalidInputException`) from business-rule failures (`DuplicateVehicleException`, `GarageFullException`, `VehicleNotFoundException`).
- **Built-in HTTP Server (`com.sun.net.httpserver.HttpServer`)**: Multi-threaded REST endpoints (`Executors.newCachedThreadPool()`) backed by the thread-safe `ParkingGarage` core.
- **No Duplicated Analytics**: `WebServer` and `GaragePrinter` read `GarageSummary`, `getRevenueByVehicleType()`, `getActiveVehicleCountByType()`, and `getTotalFinesCollected()` directly from `ParkingGarage`.

---

## 3. Current Status, Setup & Milestone Evidence

- **Run Web Dashboard Only**: `.\mvn.cmd compile exec:java "-Dexec.args=--web"`
- **Run Automated Verification**: `.\mvn.cmd -q exec:java "-Dexec.args=--verify"` (9 checks)
- **Run Unit Tests**: `.\mvn.cmd test`
- **Status**: Updated to support optional owner metadata, slot maintenance/reservation visibility, wrong-slot fines (`₹850.00`), payment status on receipts/history, and unified validation.
- **Pending / Future Scope**: Add UI controls in `index.html` for slot maintenance and reservation toggles (backend state already exposes `maintenance` and `reserved` flags).
