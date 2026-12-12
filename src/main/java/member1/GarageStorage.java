package member1;

import member2.FeeBreakdown;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * ============================================================================
 * MEMBER 1 (Backbone) - GarageStorage (File Persistence)
 * ============================================================================
 * Completed parking tickets ko CSV file me save aur load karne ke liye.
 *
 * JAVA CONCEPTS USED:
 *   - java.nio.file.Files & Path (modern Java NIO file handling)
 *   - BufferedWriter / BufferedReader with try-with-resources (safe resource cleanup)
 *   - Java Streams (header skip aur non-empty lines filter karne ke liye)
 * ============================================================================
 */
public final class GarageStorage {

    private static final String CSV_HEADER =
            "ticketId,licensePlate,vehicleType,ownerName,contactNumber," +
            "assignedSlotId,actualSlotId,entryTime,exitTime," +
            "parkingFee,chargingFee,totalFee,totalMinutes,billableHours,chargingApplied," +
            "wrongSlotFine,paid,paymentMethod";

    private GarageStorage() {
        // Utility class: direct instantiation zaroori nahi
    }

    // Completed tickets ko CSV file me likhne ke liye (try-with-resources se writer apne aap close hota hai).
    public static int saveHistory(Path filePath, List<Ticket> history) throws IOException {
        Objects.requireNonNull(filePath, "File path cannot be null.");
        Objects.requireNonNull(history, "Ticket history cannot be null.");

        Path parent = filePath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        try (BufferedWriter writer = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8)) {
            writer.write(CSV_HEADER);
            writer.newLine();

            for (Ticket ticket : history) {
                writer.write(toCsvRow(ticket));
                writer.newLine();
            }
        }
        return history.size();
    }

    // CSV file se purane completed tickets wapas load karne ke liye.
    public static List<Ticket> loadHistory(Path filePath, ParkingGarage garage) throws IOException {
        Objects.requireNonNull(filePath, "File path cannot be null.");
        Objects.requireNonNull(garage, "ParkingGarage cannot be null.");

        if (!Files.exists(filePath)) {
            return new ArrayList<>();
        }

        List<Ticket> loadedTickets = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(filePath, StandardCharsets.UTF_8)) {
            List<String> dataLines = reader.lines()
                    .map(String::trim)
                    .filter(line -> !line.isEmpty() && !line.startsWith("ticketId,"))
                    .toList();

            for (String line : dataLines) {
                loadedTickets.add(fromCsvRow(line, garage));
            }
        }
        return loadedTickets;
    }

    private static String toCsvRow(Ticket ticket) {
        Vehicle v = ticket.getVehicle();
        FeeBreakdown fee = ticket.getFeeBreakdown();

        double parkingFee = (fee != null) ? fee.parkingFee() : 0.0;
        double chargingFee = (fee != null) ? fee.chargingFee() : 0.0;
        double totalFee = (fee != null) ? fee.totalFee() : 0.0;
        long totalMinutes = (fee != null) ? fee.totalMinutes() : 0L;
        long billableHours = (fee != null) ? fee.billableHours() : 0L;
        boolean chargingApplied = (fee != null) && fee.isChargingApplied();

        return String.join(",",
                sanitize(ticket.getTicketId()),
                sanitize(v.getLicensePlate()),
                v.getType().name(),
                sanitize(v.getOwnerName()),
                sanitize(v.getContactNumber()),
                sanitize(ticket.getAssignedSlot().getId()),
                sanitize(ticket.getSlot().getId()),
                ticket.getEntryTime().toString(),
                ticket.getExitTime() != null ? ticket.getExitTime().toString() : "",
                String.valueOf(parkingFee),
                String.valueOf(chargingFee),
                String.valueOf(totalFee),
                String.valueOf(totalMinutes),
                String.valueOf(billableHours),
                String.valueOf(chargingApplied),
                String.valueOf(ticket.getWrongSlotFine()),
                String.valueOf(ticket.isPaid()),
                sanitize(ticket.getPaymentMethod())
        );
    }

    private static Ticket fromCsvRow(String row, ParkingGarage garage) {
        // Trailing empty columns preserve karne ke liye limit -1 zaroori hai
        String[] cols = row.split(",", -1);
        if (cols.length < 18) {
            throw new IllegalArgumentException("Corrupted history CSV row: " + row);
        }

        String ticketId = cols[0];
        String plate = cols[1];
        VehicleType type = VehicleType.fromString(cols[2]);
        String ownerName = emptyToNull(cols[3]);
        String contact = emptyToNull(cols[4]);
        String assignedSlotId = cols[5];
        String actualSlotId = cols[6];
        LocalDateTime entryTime = LocalDateTime.parse(cols[7]);
        LocalDateTime exitTime = LocalDateTime.parse(cols[8]);

        double parkingFee = Double.parseDouble(cols[9]);
        double chargingFee = Double.parseDouble(cols[10]);
        double totalFee = Double.parseDouble(cols[11]);
        long totalMinutes = Long.parseLong(cols[12]);
        long billableHours = Long.parseLong(cols[13]);
        boolean chargingApplied = Boolean.parseBoolean(cols[14]);
        double wrongSlotFine = Double.parseDouble(cols[15]);
        boolean paid = Boolean.parseBoolean(cols[16]);
        String paymentMethod = emptyToNull(cols[17]);

        Vehicle vehicle = new Vehicle(plate, type, ownerName, contact);
        ParkingSlot assignedSlot = resolveSlot(garage, assignedSlotId);
        ParkingSlot actualSlot = resolveSlot(garage, actualSlotId);

        Ticket ticket = new Ticket(ticketId, vehicle, assignedSlot, entryTime);
        if (!actualSlot.getId().equalsIgnoreCase(assignedSlot.getId()) || wrongSlotFine > 0.0) {
            ticket.reassignToWrongSlot(actualSlot, wrongSlotFine, "Restored from saved history");
        }

        FeeBreakdown breakdown = new FeeBreakdown(
                parkingFee, chargingFee, totalFee, totalMinutes, billableHours, chargingApplied);
        ticket.completeTicket(exitTime, breakdown);

        if (paid && paymentMethod != null) {
            ticket.markPaid(paymentMethod);
        }
        return ticket;
    }

    private static ParkingSlot resolveSlot(ParkingGarage garage, String slotId) {
        return garage.findSlotById(slotId)
                .orElseGet(() -> parseFallbackSlot(slotId));
    }

    // Agar loaded history ka slot ID current grid size se bahar ho toh ID se floor/slot parse karne ke liye.
    private static ParkingSlot parseFallbackSlot(String slotId) {
        if (slotId != null && slotId.matches("F\\d+-S\\d+")) {
            String[] parts = slotId.substring(1).split("-S");
            int floor = Integer.parseInt(parts[0]);
            int slot = Integer.parseInt(parts[1]);
            return new ParkingSlot(floor, slot, ParkingGarage.determineSlotType(slot));
        }
        return new ParkingSlot(0, 0, SlotType.REGULAR);
    }

    private static String sanitize(String value) {
        if (value == null) {
            return "";
        }
        return value.replace(",", " ").replace("\r", "").replace("\n", "").trim();
    }

    private static String emptyToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
