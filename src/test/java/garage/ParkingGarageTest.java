package garage;

import member1.GarageSummary;
import member1.ParkingGarage;
import member1.ParkingSlot;
import member1.SlotType;
import member1.Ticket;
import member1.Vehicle;
import member1.VehicleType;
import member3.DuplicateVehicleException;
import member3.GarageFullException;
import member3.VehicleNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MEMBER 1 (Backbone) - ParkingGarage Tests:
 
 * 1. Gaadi park karna (slot update, active ticket, count badhna)
 * 2. Duplicate plate par DuplicateVehicleException lana
 * 3. Plate se gaadi dhoondhna
 * 4. Missing gaadi par VehicleNotFoundException aana
 * 5. Exit par slot khaali hona, ticket close hona, revenue update hona
 * 6. Total revenue ka sahi hisaab jodna
 */
class ParkingGarageTest {

    private ParkingGarage garage;
    private LocalDateTime baseTime;

    @BeforeEach
    void setUp() {
        garage = new ParkingGarage(3, 10);
        baseTime = LocalDateTime.of(2026, 11, 17, 10, 0, 0);
    }

    @Test
    @DisplayName("1. Parking a vehicle should occupy the slot and create an active ticket")
    void testParkVehicleSuccess() throws Exception {
        Vehicle car = new Vehicle("MH12AB1234", VehicleType.CAR);
        Ticket ticket = garage.parkVehicle(car, baseTime);

        assertNotNull(ticket);
        assertEquals("MH12AB1234", ticket.getVehicle().getLicensePlate());
        assertTrue(ticket.isActive());
        assertTrue(ticket.getSlot().isOccupied());
        assertEquals(car, ticket.getSlot().getCurrentVehicle());
        assertEquals(1, garage.getActiveVehicleCount());
    }

    @Test
    @DisplayName("2. Parking a duplicate license plate should throw DuplicateVehicleException")
    void testDuplicateVehicleException() throws Exception {
        Vehicle car1 = new Vehicle("MH12AB1234", VehicleType.CAR);
        garage.parkVehicle(car1, baseTime);

        Vehicle car2 = new Vehicle("MH12AB1234", VehicleType.CAR);
        assertThrows(DuplicateVehicleException.class, () -> garage.parkVehicle(car2, baseTime));
    }

    @Test
    @DisplayName("3. Should find vehicle at the expected slot by license plate")
    void testFindVehicleSuccess() throws Exception {
        Vehicle suv = new Vehicle("KA05MB9999", VehicleType.SUV);
        Ticket ticket = garage.parkVehicle(suv, baseTime);

        ParkingSlot foundSlot = garage.findVehicle("KA05MB9999");
        assertEquals(ticket.getSlot(), foundSlot);
        assertEquals(0, foundSlot.getFloor());
        assertEquals(7, foundSlot.getSlotNumber());
    }

    @Test
    @DisplayName("4. Finding a missing vehicle should throw VehicleNotFoundException")
    void testFindVehicleNotFound() {
        assertThrows(VehicleNotFoundException.class, () -> garage.findVehicle("DL01XX9999"));
    }

    @Test
    @DisplayName("5. Exiting a vehicle should vacate the slot and generate a bill")
    void testExitVehicleSuccess() throws Exception {
        Vehicle car = new Vehicle("DL01A5678", VehicleType.CAR);
        garage.parkVehicle(car, baseTime);

        ParkingSlot slotBefore = garage.findVehicle("DL01A5678");
        assertTrue(slotBefore.isOccupied());

        // 2 ghante baad checkout
        LocalDateTime exitTime = baseTime.plusHours(2);
        Ticket completedTicket = garage.exitVehicle("DL01A5678", exitTime);

        // Ticket verify karo
        assertFalse(completedTicket.isActive());
        assertEquals(exitTime, completedTicket.getExitTime());
        assertEquals(60.0, completedTicket.getTotalFee(), "2-hour charge should be 2 * Rs. 30 = Rs. 60");

        // Slot khaali ho jana chahiye
        assertFalse(slotBefore.isOccupied());
        assertNull(slotBefore.getCurrentVehicle());

        // History aur revenue verify karo
        assertEquals(0, garage.getActiveVehicleCount());
        assertEquals(1, garage.getHistory().size());
        assertEquals(60.0, garage.getTotalRevenue());
    }

    @Test
    @DisplayName("6. Exiting a missing vehicle should throw VehicleNotFoundException")
    void testExitVehicleNotFound() {
        assertThrows(VehicleNotFoundException.class, () -> garage.exitVehicle("DL01XX9999"));
    }

    @Test
    @DisplayName("7. Cumulative revenue across multiple checkouts should sum accurately")
    void testCumulativeRevenue() throws Exception {
        Vehicle bike = new Vehicle("MH12BK1111", VehicleType.BIKE);
        Vehicle car = new Vehicle("DL01CR2222", VehicleType.CAR);

        garage.parkVehicle(bike, baseTime);
        garage.parkVehicle(car, baseTime);

        // Bike 1 ghante baad gayi: 1 * ₹10 = ₹10
        garage.exitVehicle("MH12BK1111", baseTime.plusHours(1));
        assertEquals(10.0, garage.getTotalRevenue());

        // Car 3 ghante baad gayi: 3 * ₹30 = ₹90
        garage.exitVehicle("DL01CR2222", baseTime.plusHours(3));
        assertEquals(100.0, garage.getTotalRevenue(), "Total revenue should be Rs. 10 + Rs. 90 = Rs. 100");
    }

    @Test
    @DisplayName("8. Collections, Analytics, Maintenance, Ticket ID lookup, and GarageSummary should work correctly")
    void testAnalyticsAndSummary() throws Exception {
        garage.getGrid()[0][2].setUnderMaintenance(true);
        assertTrue(garage.getMaintenanceSlotIds().contains("F0-S02"));
        assertEquals(29, garage.getAvailableSlotsCount());

        Vehicle car1 = new Vehicle("MH12AB1234", VehicleType.CAR);
        Ticket t1 = garage.parkVehicle(car1, baseTime);

        assertEquals("F0-S03", t1.getSlot().getId());
        assertTrue(garage.findTicketById(t1.getTicketId()).isPresent());
        assertEquals(1, garage.getActiveVehicleCountByType().get(VehicleType.CAR));
        assertTrue(garage.getActiveLicensePlates().contains("MH12AB1234"));

        // Same car exits and enters again -> 1 unique visitor, 1 completed history
        garage.exitVehicle("MH12AB1234", baseTime.plusHours(1));
        garage.parkVehicle(new Vehicle("MH12AB1234", VehicleType.CAR), baseTime.plusHours(2));

        GarageSummary summary = garage.getSummarySnapshot();
        assertEquals(30, summary.totalCapacity());
        assertEquals(1, summary.activeVehicles());
        assertEquals(1, garage.getUniqueVisitorCount());
        assertEquals(1, summary.totalCompletedSessions());
        assertEquals(1, summary.peakOccupancy());
        assertEquals(30.0, summary.totalRevenue());
    }

    @Test
    @DisplayName("9. Parking in wrong slot should apply wrong-slot fine (Rs. 850) and update actual slot")
    void testWrongSlotFine() throws Exception {
        Vehicle car = new Vehicle("MH12AB1234", VehicleType.CAR);
        Ticket ticket = garage.parkVehicle(car, baseTime);
        assertEquals("F0-S02", ticket.getAssignedSlot().getId());

        // Driver ne assigned F0-S02 ke bajay SUV slot F0-S07 me park kar diya
        Ticket updated = garage.reportWrongSlot("MH12AB1234", "F0-S07");
        assertEquals("F0-S02", updated.getAssignedSlot().getId());
        assertEquals("F0-S07", updated.getSlot().getId());
        assertFalse(garage.getGrid()[0][2].isOccupied(), "Previously assigned slot F0-S02 should be vacated");
        assertTrue(garage.getGrid()[0][7].isOccupied(), "Actual slot F0-S07 should be occupied");
        assertTrue(updated.hasWrongSlotFine());
        assertEquals(ParkingGarage.WRONG_SLOT_FINE, updated.getWrongSlotFine());

        // 2 ghante baad exit: Car fee (₹60) + Fine (₹850) = ₹910
        Ticket closed = garage.exitVehicle("MH12AB1234", baseTime.plusHours(2));
        assertEquals(910.0, closed.getTotalFee());
        assertEquals(910.0, garage.getTotalRevenue());
        assertFalse(garage.getGrid()[0][7].isOccupied(), "Actual slot F0-S07 should be vacated on exit");
    }

    @Test
    @DisplayName("10. VehicleType.fromString and optional Vehicle owner metadata should work safely")
    void testVehicleTypeParserAndMetadata() {
        assertEquals(VehicleType.CAR, VehicleType.fromString("  car "));
        assertEquals(VehicleType.EV, VehicleType.fromString("Ev"));
        assertThrows(IllegalArgumentException.class, () -> VehicleType.fromString("TRUCK"));
        assertThrows(IllegalArgumentException.class, () -> VehicleType.fromString("  "));

        Vehicle v = new Vehicle("mh12 xy 9090", VehicleType.CAR, "Ujjwal", "9876543210");
        assertEquals("MH12XY9090", v.getLicensePlate());
        assertEquals("Ujjwal", v.getOwnerName());
        assertEquals("9876543210", v.getContactNumber());
    }

    @Test
    @DisplayName("11. Maintenance toggle and slot reservations should block walk-in parking properly")
    void testMaintenanceAndReservations() throws Exception {
        garage.setSlotMaintenance("F0-S02", true);
        assertTrue(garage.getMaintenanceSlotIds().contains("F0-S02"));
        assertEquals(29, garage.getAvailableSlotsCount());

        garage.reserveSlot("F0-S03");
        assertTrue(garage.getReservedSlotIds().contains("F0-S03"));
        assertEquals("[R]", garage.findSlotById("F0-S03").orElseThrow().getDisplaySymbol());
        assertEquals(28, garage.getAvailableSlotsCount());

        // Walk-in car skips maintenance F0-S02 and reserved F0-S03 -> gets F0-S04
        Ticket t = garage.parkVehicle(new Vehicle("DL01AA1111", VehicleType.CAR), baseTime);
        assertEquals("F0-S04", t.getSlot().getId());

        // Cannot reserve or put occupied slot under maintenance
        assertThrows(IllegalStateException.class, () -> garage.reserveSlot("F0-S04"));
        assertThrows(IllegalStateException.class, () -> garage.setSlotMaintenance("F0-S04", true));

        garage.cancelReservation("F0-S03");
        assertFalse(garage.getReservedSlotIds().contains("F0-S03"));

        // Reserve F0-S05 (REGULAR) and park directly via parkInReservedSlot
        garage.reserveSlot("F0-S05");
        assertThrows(IllegalArgumentException.class,
                () -> garage.parkInReservedSlot(new Vehicle("KA01SUV111", VehicleType.SUV), "F0-S05", baseTime));
        Ticket reservedTicket = garage.parkInReservedSlot(
                new Vehicle("MH12RES123", VehicleType.CAR), "F0-S05", baseTime);
        assertEquals("F0-S05", reservedTicket.getSlot().getId());
        assertFalse(garage.findSlotById("F0-S05").orElseThrow().isReserved());
        assertThrows(IllegalStateException.class,
                () -> garage.parkInReservedSlot(new Vehicle("MH12RES999", VehicleType.CAR), "F0-S06", baseTime));

        // Direct ParkingSlot invariant & null-safe VehicleType.isFallback
        assertThrows(IllegalStateException.class,
                () -> garage.findSlotById("F0-S05").orElseThrow().setUnderMaintenance(true));
        assertFalse(VehicleType.CAR.isFallback(null));
    }

    @Test
    @DisplayName("12. VIP plates, floor/type counts, payment tracking, and stream revenue analytics")
    void testVipAnalyticsAndPayment() throws Exception {
        garage.addVipPlate("mh 12 vip 1");
        assertTrue(garage.isVip("MH12VIP1"));
        assertEquals(1, garage.getVipPlates().size());

        assertEquals(10, garage.getAvailableCountByFloor(0));
        assertEquals(6, garage.getAvailableCountByType(SlotType.EV_CHARGING));

        Ticket active = garage.parkVehicle(new Vehicle("MH12VIP1", VehicleType.CAR), baseTime);
        assertEquals(90, active.getDurationUntil(baseTime.plusMinutes(90)).toMinutes());
        assertEquals(9, garage.getAvailableCountByFloor(0));

        garage.reportWrongSlot("MH12VIP1", "F0-S07");
        assertEquals(ParkingGarage.WRONG_SLOT_FINE, garage.getTotalFinesCollected());

        Ticket closed = garage.exitVehicle("MH12VIP1", baseTime.plusHours(1));
        closed.markPaid("upi");
        assertTrue(closed.isPaid());
        assertEquals("UPI", closed.getPaymentMethod());

        Map<VehicleType, Double> revenueByType = garage.getRevenueByVehicleType();
        assertEquals(880.0, revenueByType.get(VehicleType.CAR));
        assertEquals(0.0, revenueByType.get(VehicleType.BIKE));

        assertTrue(garage.removeVipPlate("MH12VIP1"));
        assertFalse(garage.isVip("MH12VIP1"));
    }

    @Test
    @DisplayName("13. File persistence should save and reload completed ticket history across restarts")
    void testHistoryFilePersistence(@TempDir Path tempDir) throws Exception {
        Vehicle ownerCar = new Vehicle("KA01AB4321", VehicleType.CAR, "Aarav", "9988776655");
        garage.parkVehicle(ownerCar, baseTime);
        garage.reportWrongSlot("KA01AB4321", "F0-S07");
        Ticket closed = garage.exitVehicle("KA01AB4321", baseTime.plusHours(2));
        closed.markPaid("CARD");

        Path historyFile = tempDir.resolve("garage_history.csv");
        int savedCount = garage.saveHistory(historyFile);
        assertEquals(1, savedCount);
        assertTrue(Files.exists(historyFile));

        // Fresh garage instance loads history from disk
        ParkingGarage restoredGarage = new ParkingGarage(3, 10);
        int loadedCount = restoredGarage.loadHistory(historyFile);

        assertEquals(1, loadedCount);
        assertEquals(1, restoredGarage.getHistory().size());
        assertEquals(910.0, restoredGarage.getTotalRevenue());
        assertEquals(850.0, restoredGarage.getTotalFinesCollected());
        assertEquals(1, restoredGarage.getUniqueVisitorCount());

        Ticket restoredTicket = restoredGarage.getHistory().get(0);
        assertEquals("KA01AB4321", restoredTicket.getVehicle().getLicensePlate());
        assertEquals("Aarav", restoredTicket.getVehicle().getOwnerName());
        assertEquals("CARD", restoredTicket.getPaymentMethod());
        assertTrue(restoredTicket.isPaid());
    }
}
