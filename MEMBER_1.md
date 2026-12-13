# Member 1 (Backbone) — Quick Code & Viva Reference

This guide summarizes all **8 files** in `src/main/java/member1/` so you can navigate and explain your module clearly during the CE-4 viva.

---

## 1. File Map

| File | What It Represents | Key Methods / Purpose |
|---|---|---|
| `SlotType.java` | Enum of the 4 bay categories | `SMALL`, `REGULAR`, `LARGE`, `EV_CHARGING`, `isEVCharging()`, `getDisplaySymbol()` |
| `VehicleType.java` | Enum of vehicle rules & slot priority | `BIKE`, `CAR`, `SUV`, `EV`, `getCompatibleSlots()`, `isCompatibleWith()`, `isFallback()`, `fromString()` |
| `Vehicle.java` | Vehicle entity (identity = plate) | `normalizePlate()`, optional `ownerName`/`contactNumber`, `equals()` & `hashCode()` on plate |
| `ParkingSlot.java` | Single parking bay `(floor, slotNumber)` | `park()`, `vacate()`, `isAvailable()`, `setUnderMaintenance()`, `setReserved()`, `getId()` (`F0-S02`) |
| `Ticket.java` | Active & completed parking session | `completeTicket()`, `reassignToWrongSlot()`, `getDuration()`, `getDurationUntil()`, `markPaid()`, `getTotalFee()` |
| `GarageSummary.java` | Java 17 `record` for live stats | Read-only snapshot (`totalCapacity`, `activeVehicles`, `occupancyRate`, `totalRevenue`, `peakOccupancy`) |
| `GarageStorage.java` | CSV file persistence (`java.nio.file`) | `saveHistory()` & `loadHistory()` using `BufferedWriter`/`BufferedReader` + `try-with-resources` |
| `ParkingGarage.java` | Thread-safe central garage manager | Coordinates 2D grid, `HashMap`, `ArrayList`, `HashSet`, `SlotAllocator`, `FeeCalculator`, and `GarageStorage` |

---

## 2. How `ParkingGarage.java` Is Organized

1. **Constructors & Grid Setup** — builds `ParkingSlot[floors][slots]` (`3 × 10 = 30` bays by default).
2. **Internal Helpers** — `normalizePlate`, `slotStream`, `requireSlot`, `requireActiveTicket`, `ensureNotParked`, `validateFloor`, `issueTicketForSlot` (prevents repeated code).
3. **Core Parking Operations** — `parkVehicle`, `parkInReservedSlot`, `exitVehicle`, `reportWrongSlot`.
4. **Lookups, Reset & Getters** — `findSlotById`, `findVehicle`, `findTicketById`, `getAvailableSlots`, `reset`.
5. **Maintenance, Reservations & VIP** — `setSlotMaintenance`, `reserveSlot`, `cancelReservation`, `addVipPlate`, `isVip`.
6. **Analytics & CSV File Persistence** — `getTotalFinesCollected`, `getRevenueByVehicleType`, `getSummarySnapshot`, `saveHistory`, `loadHistory`.

---

## 3. Viva Cheat Sheet (Java Concepts Used in Member 1)

- **Why `HashMap<String, Ticket>` for `activeTickets`?**  
  Gives `O(1)` lookup by normalized license plate for `findVehicle`, `exitVehicle`, and duplicate checks.
- **Why `ArrayList<Ticket>` for `ticketHistory`?**  
  Keeps completed sessions in chronological checkout order and grows dynamically.
- **Why `HashSet<String>` for `uniqueVisitors` and `vipPlates`?**  
  Automatically avoids duplicates and supports `O(1)` `contains(...)` checks.
- **Why `synchronized` on `ParkingGarage` methods?**  
  `WebServer` handles concurrent HTTP requests; `synchronized` prevents race conditions (e.g., two cars claiming the same slot).
- **Where are Streams & Lambdas used?**  
  In `ParkingGarage` (`slotStream()` + `.filter()` + `.map()` + `.count()` + `Collectors.groupingBy(...)`) and `GarageStorage` (`reader.lines().map(...).filter(...)`).
- **How does File Persistence work?**  
  `GarageStorage` uses `java.nio.file.Files` with `BufferedWriter`/`BufferedReader` inside `try-with-resources` to write and reload `data/garage_history.csv`.
