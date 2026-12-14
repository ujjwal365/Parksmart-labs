# Member 2 (Brain & Entry Point) — Quick Code & Viva Reference

This guide summarizes all **4 files** in `src/main/java/member2/` so you can explain the algorithms, CLI flow, and Java concepts clearly.

---

## 1. File Map

| File | What It Represents | Key Methods / Purpose |
|---|---|---|
| `SlotAllocator.java` | Nearest-slot allocation algorithm | `allocateSlot()`, `findBestFreeSlotOfTypes()`, `computeDistance()` (`floor * 20 + slotIndex`) |
| `FeeCalculator.java` | Dynamic fee & EV billing engine | `calculateFee()`, `getHourlyRate()`, `getDailyCap()` (30-min grace, `Math.ceil`, 24h cap, EV charging) |
| `FeeBreakdown.java` | Java 17 `record` for itemized bill | `parkingFee`, `chargingFee`, `totalFee`, `totalMinutes`, `billableHours`, `isChargingApplied` |
| `Main.java` | Interactive CLI & launch modes | `main()` (`--demo`, `--web`, `--verify`, interactive menu 1–9), CSV history load/save |

---

## 2. How `SlotAllocator` & `FeeCalculator` Work

1. **OOP Compatibility Delegation (`SlotAllocator`)**:
   - Checks `vehicle.getType().getPreferredSlotType()` first across all floors (`SMALL` for Bike, `REGULAR` for Car, `LARGE` for SUV, `EV_CHARGING` for EV).
   - If preferred slots are full, filters `vehicle.getType().getCompatibleSlots()` with `isFallback(...)` using Java Streams and picks the nearest fallback slot.
   - Throws `GarageFullException` if no compatible slot is free.
2. **Fee Rules (`FeeCalculator`)**:
   - First `30` minutes free (`₹0.00`).
   - Rounds up partial hours using `Math.ceil(minutes / 60.0)`.
   - Applies 24-hour daily caps per vehicle type and EV charging (`₹60 + ₹15/hr`) only in `EV_CHARGING` bays.

---

## 3. CLI & Persistence Flow (`Main.java`)

- **Startup**: Starts the embedded `WebServer` and loads saved checkout history from `data/garage_history.csv` via `ParkingGarage.loadHistory(...)`.
- **Menu Options (1–9)**:
  1. Park Vehicle (validates plate, type, optional owner name, checks VIP status)
  2. Exit Vehicle & Generate Bill (records payment method `CASH`/`UPI`/`CARD`, persists CSV history, prints receipt)
  3. Find Vehicle (lookup by normalized license plate or `TKT-xxxx` ticket ID)
  4. Show Garage Map (2D floor grid)
  5. Show Revenue, Summary & History (`GarageSummary` + per-type revenue)
  6. Garage Operations (wrong-slot fine, slot maintenance, slot reservation, VIP plate registration)
  7. Run Scripted Demo (`--demo`)
  8. Open Web Dashboard
  9. Save & Quit Application

---

## 4. Current Status & Setup

- **Setup**: Compile and run with `.\mvn.cmd compile exec:java` (Java 17+).
- **Status**: Complete and aligned with `member1` (`GarageStorage`, `GarageSummary`, `Ticket`, `ParkingSlot`) and `member3` (`InputValidator`, `GaragePrinter`, `WebServer`).
- **Pending / Future Scope**: Optional priority-queue indexing in `SlotAllocator` for very large (`10,000+` slot) garages.
