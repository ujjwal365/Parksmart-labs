package member3;

import member1.GarageSummary;
import member1.ParkingGarage;
import member1.ParkingSlot;
import member1.Ticket;
import member1.VehicleType;
import member2.FeeBreakdown;

import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * ============================================================================
 * MEMBER 3 (Face) - GaragePrinter UI Visualizer
 * ============================================================================
 * Renders formatted console views for the Smart Parking Garage:
 * 1. Multi-storey 2D floor grid with ANSI colors.
 * 2. Detailed checkout receipt (base fee, EV charging, wrong-slot fine, payment).
 * 3. Summary metrics, per-vehicle-type revenue breakdown, and ticket history.
 * ============================================================================
 */
public class GaragePrinter {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm:ss");

    private static final String RESET  = "\u001B[0m";
    private static final String BOLD   = "\u001B[1m";
    private static final String GREEN  = "\u001B[32m";
    private static final String YELLOW = "\u001B[33m";
    private static final String BLUE   = "\u001B[34m";
    private static final String CYAN   = "\u001B[36m";
    private static final String RED    = "\u001B[31m";
    private static final String MAGENTA= "\u001B[35m";

    private static boolean useAnsiColors = true;

    public static void setUseAnsiColors(boolean enabled) {
        useAnsiColors = enabled;
    }

    public static void printGarage(ParkingGarage garage) {
        if (garage == null) return;

        ParkingSlot[][] grid = garage.getGrid();
        int floors = grid.length;
        int slotsPerFloor = grid[0].length;

        System.out.println();
        printHeader("SMART PARKING GARAGE - LIVE 2D FLOOR MAP");
        System.out.printf("  Floors: %d | Capacity: %d | Active: %d | Free: %d | Occupancy: %.1f%% | Reserved: %d | Maint: %d%n",
                floors, garage.getTotalCapacity(), garage.getActiveVehicleCount(),
                garage.getAvailableSlotsCount(), garage.getOccupancyRate(),
                garage.getReservedSlotIds().size(), garage.getMaintenanceSlotIds().size());
        System.out.println("  Exit Location: [Floor 0, Slot 0] (Ground Level Ramp)");
        System.out.println("=".repeat(75));

        for (int f = floors - 1; f >= 0; f--) {
            int floorOccupied = 0;
            StringBuilder slotNumbers = new StringBuilder();
            StringBuilder slotBoxes   = new StringBuilder();

            slotNumbers.append(String.format("  Floor %d   | Slot: ", f));
            slotBoxes.append(String.format("  [Level %d] | Bay:  ", f));

            for (int s = 0; s < slotsPerFloor; s++) {
                ParkingSlot slot = grid[f][s];
                if (slot.isOccupied()) {
                    floorOccupied++;
                }

                slotNumbers.append(String.format("[%02d] ", s));

                String rawSymbol = slot.getDisplaySymbol();
                String coloredSymbol = colorizeSlotSymbol(slot, rawSymbol);
                slotBoxes.append(coloredSymbol).append("  ");
            }

            double occupancyRate = ((double) floorOccupied / slotsPerFloor) * 100.0;
            System.out.println(slotNumbers);
            System.out.println(slotBoxes);
            System.out.printf("           └─> Floor %d Summary: %d/%d occupied (%.1f%% full)%n",
                    f, floorOccupied, slotsPerFloor, occupancyRate);
            System.out.println("-".repeat(75));
        }

        printLegend();
    }

    public static void printLegend() {
        System.out.println(color(BOLD, "  LEGEND:"));
        System.out.println("  FREE SLOTS:   [s] Small (Bike)   [ ] Regular (Car)   [L] Large (SUV)   [Ev] EV Charging");
        System.out.println("  PARKED:       [B] Bike (₹10/h)   [C] Car (₹30/h)     [S] SUV (₹50/h)   [E] Electric (₹40/h)");
        System.out.println("  SPECIAL:      [R] Reserved       [X] Maintenance");
        System.out.println("  EXIT POINT:   Floor 0, Slot 0 (Distance penalty = floor * 20 + slotIndex)");
        System.out.println("=".repeat(75));
    }

    public static void printReceipt(Ticket ticket) {
        if (ticket == null || ticket.getFeeBreakdown() == null) {
            System.out.println("[ERROR] Cannot print receipt: ticket is incomplete.");
            return;
        }

        FeeBreakdown fee = ticket.getFeeBreakdown();
        Duration duration = Duration.between(ticket.getEntryTime(), ticket.getExitTime());
        long hours = duration.toHours();
        long minutes = duration.toMinutesPart();

        System.out.println();
        System.out.println("╔═══════════════════════════════════════════════════════════════════════╗");
        System.out.println("║                    SMART PARKING GARAGE RECEIPT                       ║");
        System.out.println("║                         PARKING CHECKOUT                              ║");
        System.out.println("╠═══════════════════════════════════════════════════════════════════════╣");
        System.out.printf("║  Ticket Number   : %-48s ║%n", ticket.getTicketId());
        System.out.printf("║  License Plate   : %-48s ║%n", ticket.getVehicle().getLicensePlate());
        if (ticket.getVehicle().getOwnerName() != null) {
            System.out.printf("║  Owner           : %-48s ║%n", ticket.getVehicle().getOwnerName());
        }
        System.out.printf("║  Vehicle Type    : %-48s ║%n", ticket.getVehicle().getType().getDescription());
        System.out.printf("║  Allocated Slot  : %-48s ║%n",
                ticket.getSlot().getId() + " (" + ticket.getSlot().getSlotType().getDisplayName() + ")");
        System.out.println("╟───────────────────────────────────────────────────────────────────────╢");
        System.out.printf("║  Entry Timestamp : %-48s ║%n", ticket.getEntryTime().format(TIME_FMT));
        System.out.printf("║  Exit Timestamp  : %-48s ║%n", ticket.getExitTime().format(TIME_FMT));
        System.out.printf("║  Actual Stay     : %-48s ║%n", String.format("%d hours, %d minutes (%d total mins)",
                hours, minutes, fee.totalMinutes()));
        System.out.printf("║  Billable Hours  : %-48s ║%n", (fee.totalMinutes() <= 30) ? "0 hrs (Free 30m grace)" : fee.billableHours() + " hr(s) [rounded up]");
        System.out.println("╟───────────────────────────────────────────────────────────────────────╢");
        System.out.println("║                          FEE BREAKDOWN                                ║");
        System.out.printf("║  Base Parking Fee: ₹%-47.2f ║%n", fee.parkingFee());

        if (fee.isChargingApplied()) {
            System.out.printf("║  EV Charging Fee : ₹%-47.2f ║%n", fee.chargingFee());
            System.out.printf("║    (Connection: ₹60 flat + ₹15/hr * %d hrs)                            ║%n", fee.billableHours());
        } else if (ticket.getVehicle().getType() == VehicleType.EV) {
            System.out.println("║  EV Charging Fee : ₹0.00 (Parked in Regular/Large slot - no charging) ║");
        }

        if (ticket.hasWrongSlotFine()) {
            System.out.printf("║  Wrong-Slot Fine : ₹%-47.2f ║%n", ticket.getWrongSlotFine());
        }

        String paymentStatus = ticket.isPaid()
                ? "PAID (" + ticket.getPaymentMethod() + ")"
                : "COMPLETED";

        System.out.println("╟───────────────────────────────────────────────────────────────────────╢");
        System.out.printf("║  TOTAL AMOUNT PAID : %-47s ║%n", color(BOLD + GREEN, String.format("₹%.2f INR", ticket.getTotalFee())));
        System.out.printf("║  Status            : %-47s ║%n", paymentStatus);
        System.out.println("╚═══════════════════════════════════════════════════════════════════════╝");
        System.out.println();
    }

    public static void printRevenueAndHistory(ParkingGarage garage) {
        if (garage == null) return;

        List<Ticket> history = garage.getHistory();
        GarageSummary summary = garage.getSummarySnapshot();
        Map<VehicleType, Double> revByType = garage.getRevenueByVehicleType();

        System.out.println();
        printHeader("FINANCIAL SUMMARY & TICKET HISTORY");
        System.out.printf("  Cumulative Revenue Collected : ₹%.2f INR (Fines: ₹%.2f)%n",
                summary.totalRevenue(), garage.getTotalFinesCollected());
        System.out.printf("  Completed Sessions / Active  : %d completed | %d active (Peak: %d, Unique Plates: %d)%n",
                summary.totalCompletedSessions(), summary.activeVehicles(),
                summary.peakOccupancy(), garage.getUniqueVisitorCount());
        System.out.printf("  Revenue by Type              : BIKE ₹%.2f | CAR ₹%.2f | SUV ₹%.2f | EV ₹%.2f%n",
                revByType.getOrDefault(VehicleType.BIKE, 0.0),
                revByType.getOrDefault(VehicleType.CAR, 0.0),
                revByType.getOrDefault(VehicleType.SUV, 0.0),
                revByType.getOrDefault(VehicleType.EV, 0.0));
        System.out.println("=".repeat(75));

        if (history.isEmpty()) {
            System.out.println("  No checkout sessions have been completed yet.");
        } else {
            System.out.printf("  %-10s | %-11s | %-5s | %-7s | %-7s | %-8s | %-9s | %-6s%n",
                    "Ticket ID", "Plate", "Type", "Slot", "Stay", "Fine", "Total", "Pay");
            System.out.println("  " + "-".repeat(73));
            for (Ticket t : history) {
                Duration d = Duration.between(t.getEntryTime(), t.getExitTime());
                String durStr = String.format("%dh %02dm", d.toHours(), d.toMinutesPart());
                String payStr = t.isPaid() ? t.getPaymentMethod() : "-";
                System.out.printf("  %-10s | %-11s | %-5s | %-7s | %-7s | ₹%-7.2f | ₹%-8.2f | %-6s%n",
                        t.getTicketId(),
                        t.getVehicle().getLicensePlate(),
                        t.getVehicle().getType().name(),
                        t.getSlot().getId(),
                        durStr,
                        t.getWrongSlotFine(),
                        t.getTotalFee(),
                        payStr);
            }
        }
        System.out.println("=".repeat(75));
    }

    private static String colorizeSlotSymbol(ParkingSlot slot, String raw) {
        if (!useAnsiColors) return raw;

        if (slot.isUnderMaintenance()) {
            return color(RED, raw);
        }
        if (slot.isReserved()) {
            return color(YELLOW, raw);
        }
        if (slot.isOccupied()) {
            return switch (slot.getCurrentVehicle().getType()) {
                case BIKE -> color(CYAN, raw);
                case CAR  -> color(YELLOW, raw);
                case SUV  -> color(MAGENTA, raw);
                case EV   -> color(GREEN, raw);
            };
        } else {
            return switch (slot.getSlotType()) {
                case EV_CHARGING -> color(GREEN, raw);
                case SMALL       -> color(BLUE, raw);
                case LARGE       -> color(MAGENTA, raw);
                case REGULAR     -> raw;
            };
        }
    }

    private static String color(String ansiCode, String text) {
        if (!useAnsiColors) return text;
        return ansiCode + text + RESET;
    }

    private static void printHeader(String title) {
        System.out.println("╔" + "═".repeat(73) + "╗");
        int padding = (73 - title.length()) / 2;
        String line = " ".repeat(padding) + title + " ".repeat(73 - padding - title.length());
        System.out.println("║" + line + "║");
        System.out.println("╚" + "═".repeat(73) + "╝");
    }
}

