package member1;
import member2.FeeBreakdown;
import member2.FeeCalculator;
import member2.SlotAllocator;
import member3.DuplicateVehicleException;
import member3.GarageFullException;
import member3.VehicleNotFoundException;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
 
public class ParkingGarage {

    public static final int DEFAULT_FLOORS = 3;
    public static final int DEFAULT_SLOTS_PER_FLOOR = 10;
    public static final double WRONG_SLOT_FINE = 850.0;

    // 1. 2D Array -> Garage ka physical layout (Floor x Slot)
    private final ParkingSlot[][] grid;

    // 2. HashMap -> Abhi andar khadi gaadiyon ka instant record (Plate -> Ticket)
    private final HashMap<String, Ticket> activeTickets;

    // 3. ArrayList -> Checkout ho chuki gaadiyon ka ordered audit history
    private final ArrayList<Ticket> ticketHistory;

    // 4. Set (HashSet) -> Ab tak visit karne wali unique number plates (no duplicates!)
    private final Set<String> uniqueVisitors;

    // 5. Set (HashSet) -> VIP / Monthly Pass gaadiyon ki normalized number plates
    private final Set<String> vipPlates;

    // Member 2 helpers (Slot allocation algorithm aur Fee billing rules)
    private final SlotAllocator slotAllocator;
    private final FeeCalculator feeCalculator;

    // Simple counters
    private int ticketCounter = 1000;
    private double totalRevenue = 0.0;
    private int peakOccupancy = 0;

    // ==================== 1. CONSTRUCTORS & GRID SETUP ====================

    // WHY DEFAULT CONSTRUCTOR: Bina size bataye standard 3 floors x 10 slots = 30 bays ka garage banane ke liye.
    public ParkingGarage() {
        this(DEFAULT_FLOORS, DEFAULT_SLOTS_PER_FLOOR);
    }

    // WHY PARAMETERIZED CONSTRUCTOR: Testing ya custom size (e.g. 5 floors x 20 slots) ke garage banane ke liye.
    public ParkingGarage(int totalFloors, int slotsPerFloor) {
        if (totalFloors <= 0 || slotsPerFloor <= 0) {
            throw new IllegalArgumentException("Floors and slots must be positive numbers.");
        }
        this.grid = new ParkingSlot[totalFloors][slotsPerFloor];
        this.activeTickets = new HashMap<>();
        this.ticketHistory = new ArrayList<>();
        this.uniqueVisitors = new HashSet<>();
        this.vipPlates = new HashSet<>();
        this.slotAllocator = new SlotAllocator();
        this.feeCalculator = new FeeCalculator();

        buildGrid(totalFloors, slotsPerFloor);
    }
    private void buildGrid(int floors, int slotsPerFloor) {
        for (int f = 0; f < floors; f++) {
            for (int s = 0; s < slotsPerFloor; s++) {
                SlotType type = determineSlotType(s);
                grid[f][s] = new ParkingSlot(f, s, type);
            }
        }
    }
    public static SlotType determineSlotType(int slotIndex) {
        if (slotIndex == 0 || slotIndex == 1) {
            return SlotType.SMALL;
        } else if (slotIndex >= 2 && slotIndex <= 6) {
            return SlotType.REGULAR;
        } else if (slotIndex == 7) {
            return SlotType.LARGE;
        } else {
            return SlotType.EV_CHARGING;
        }
    }
    // ==================== 2. INTERNAL HELPERS (NO DUPLICATE CODE) ====================

    // Shared plate normalization helper (Vehicle.normalizePlate reuse karta hai taaki duplicate code na rahe).
    private String normalizePlate(String licensePlate) {
        return Vehicle.normalizePlate(licensePlate);
    }

    // Saare grid slots ko 1D Stream me flatten karne ka helper (bar-bar Arrays.stream repeat hone se bachata hai).
    private Stream<ParkingSlot> slotStream() {
        return Arrays.stream(grid).flatMap(Arrays::stream);
    }

    // Slot ID se slot nikalta hai ya clear IllegalArgumentException deta hai.
    private ParkingSlot requireSlot(String slotId) {
        return findSlotById(slotId)
                .orElseThrow(() -> new IllegalArgumentException("Slot not found: " + slotId));
    }

    // Active gaadi ka ticket nikalta hai ya VehicleNotFoundException throw karta hai (exit/find/wrong-slot me reused).
    private Ticket requireActiveTicket(String licensePlate) throws VehicleNotFoundException {
        String plate = normalizePlate(licensePlate);
        Ticket ticket = activeTickets.get(plate);
        if (ticket == null) {
            throw new VehicleNotFoundException("Vehicle '" + plate + "' not found in garage!");
        }
        return ticket;
    }

    // Check karta hai ki gaadi pehle se andar toh nahi hai (duplicate entry rokne ke liye).
    private void ensureNotParked(String plate) throws DuplicateVehicleException {
        if (activeTickets.containsKey(plate)) {
            Ticket existing = activeTickets.get(plate);
            throw new DuplicateVehicleException(
                    plate + " is already parked in slot " + existing.getSlot().getId() + "!");
        }
    }

    // Floor index valid range [0, floors-1] me hai ya nahi check karne ka shared helper.
    private void validateFloor(int floor) {
        if (floor < 0 || floor >= grid.length) {
            throw new IllegalArgumentException("Invalid floor: " + floor);
        }
    }

    // Slot park + ticket issue + counters update karne ka shared helper (parkVehicle aur parkInReservedSlot ke liye).
    private Ticket issueTicketForSlot(Vehicle vehicle, ParkingSlot targetSlot, LocalDateTime entryTime)
            throws DuplicateVehicleException {
        String plate = vehicle.getLicensePlate();
        ensureNotParked(plate);

        targetSlot.park(vehicle);

        ticketCounter++;
        String ticketId = "TKT-" + ticketCounter;
        Ticket ticket = new Ticket(ticketId, vehicle, targetSlot, entryTime);

        activeTickets.put(plate, ticket);
        uniqueVisitors.add(plate);

        if (activeTickets.size() > peakOccupancy) {
            peakOccupancy = activeTickets.size();
        }
        return ticket;
    }

    // ==================== 3. CORE PARKING OPERATIONS ====================

    //Real parking ke waqt automatic current time (LocalDateTime.now()) use karne ke liye.
    public Ticket parkVehicle(Vehicle vehicle) throws DuplicateVehicleException, GarageFullException {
        return parkVehicle(vehicle, LocalDateTime.now());
    }

    // Gaadi ko garage me park karne ka poora workflow chalata hai
    // `synchronized` isliye hai taaki do threads ek saath same slot allocate na kar dein.
    public synchronized Ticket parkVehicle(Vehicle vehicle, LocalDateTime entryTime)
            throws DuplicateVehicleException, GarageFullException {

        Objects.requireNonNull(vehicle, "Vehicle cannot be null.");
        Objects.requireNonNull(entryTime, "Entry time cannot be null.");
        ensureNotParked(vehicle.getLicensePlate());

        // Member 2 ke SlotAllocator se exit gate ke sabse kareeb compatible free slot dhoondhna
        ParkingSlot bestSlot = slotAllocator.allocateSlot(grid, vehicle);
        return issueTicketForSlot(vehicle, bestSlot, entryTime);
    }

    // Pehle se reserved slot me aane wali gaadi ko safely unreserve karke park karne ke liye.
    public synchronized Ticket parkInReservedSlot(Vehicle vehicle, String slotId)
            throws DuplicateVehicleException {
        return parkInReservedSlot(vehicle, slotId, LocalDateTime.now());
    }

    public synchronized Ticket parkInReservedSlot(Vehicle vehicle, String slotId, LocalDateTime entryTime)
            throws DuplicateVehicleException {
        Objects.requireNonNull(vehicle, "Vehicle cannot be null.");
        Objects.requireNonNull(entryTime, "Entry time cannot be null.");
        ensureNotParked(vehicle.getLicensePlate());

        ParkingSlot slot = requireSlot(slotId);
        if (!slot.isReserved()) {
            throw new IllegalStateException("Slot " + slot.getId() + " is not reserved.");
        }
        if (!vehicle.getType().isCompatibleWith(slot.getSlotType())) {
            throw new IllegalArgumentException(
                    vehicle.getType().name() + " cannot park in reserved " + slot.getSlotType().name() + " slot " + slot.getId() + ".");
        }

        slot.setReserved(false);
        return issueTicketForSlot(vehicle, slot, entryTime);
    }

    //Real exit ke waqt automatic current time use karne ke liye.
    public Ticket exitVehicle(String licensePlate) throws VehicleNotFoundException {
        return exitVehicle(licensePlate, LocalDateTime.now());
    }

    // HashMap se hatana aur ArrayList history me save karna.
    public synchronized Ticket exitVehicle(String licensePlate, LocalDateTime exitTime)
            throws VehicleNotFoundException {

        // Step 1: HashMap se active ticket nikalna
        Ticket ticket = requireActiveTicket(licensePlate);

        // Step 2: Member 2 ke FeeCalculator se parking + EV charging bill nikalna
        FeeBreakdown fee = feeCalculator.calculateFee(ticket, exitTime);

        // Step 3: Physical slot ko khali karna taaki agli gaadi park ho sake
        ticket.getSlot().vacate();

        // Step 4: Ticket band karna, HashMap se hatana, ArrayList history me daalna, aur revenue (fee + fine) jodna
        ticket.completeTicket(exitTime, fee);
        activeTickets.remove(ticket.getVehicle().getLicensePlate());
        ticketHistory.add(ticket);
        totalRevenue += ticket.getTotalFee();

        return ticket;
    }

    public synchronized Ticket reportWrongSlot(String licensePlate, String actualSlotId)
            throws VehicleNotFoundException {
        Ticket ticket = requireActiveTicket(licensePlate);
        ParkingSlot actualSlot = requireSlot(actualSlotId);

        ParkingSlot currentSlot = ticket.getSlot();
        if (actualSlot.getId().equalsIgnoreCase(currentSlot.getId())) {
            throw new IllegalArgumentException("Vehicle is already parked in slot " + actualSlot.getId() + ".");
        }
        if (!actualSlot.isAvailable()) {
            throw new IllegalStateException("Slot " + actualSlot.getId() + " is not available (occupied or under maintenance).");
        }

        currentSlot.vacate();
        actualSlot.park(ticket.getVehicle());

        String reason = String.format("Parked in %s (%s) instead of assigned %s (%s)",
                actualSlot.getId(), actualSlot.getSlotType().getDisplayName(),
                ticket.getAssignedSlot().getId(), ticket.getAssignedSlot().getSlotType().getDisplayName());
        ticket.reassignToWrongSlot(actualSlot, WRONG_SLOT_FINE, reason);
        return ticket;
    }

    // ==================== 4. LOOKUPS, RESET & GETTERS ====================

    // Slot ID se 2D grid me exact ParkingSlot object dhoondhne ke liye (Java Stream use karke).
    public synchronized Optional<ParkingSlot> findSlotById(String slotId) {
        if (slotId == null || slotId.isBlank()) {
            return Optional.empty();
        }
        String target = slotId.trim();
        return slotStream()
                .filter(slot -> slot.getId().equalsIgnoreCase(target))
                .findFirst();
    }

    // Valet lookup — number plate dalkar turant batata hai gaadi kis slot par hai.
    public synchronized ParkingSlot findVehicle(String licensePlate) throws VehicleNotFoundException {
        return requireActiveTicket(licensePlate).getSlot();
    }

    public synchronized void reset() {
        activeTickets.clear();
        ticketHistory.clear();
        uniqueVisitors.clear();
        vipPlates.clear();
        ticketCounter = 1000;
        totalRevenue = 0.0;
        peakOccupancy = 0;
        buildGrid(grid.length, grid[0].length);
    }

    public ParkingSlot[][] getGrid()         { return grid; }
    public int getTotalFloors()              { return grid.length; }
    public int getSlotsPerFloor()            { return grid[0].length; }
    public int getTotalCapacity()            { return grid.length * grid[0].length; }
    public synchronized int getActiveVehicleCount()  { return activeTickets.size(); }
    public synchronized int getAvailableSlotsCount() { return (int) slotStream().filter(ParkingSlot::isAvailable).count(); }
    public synchronized boolean isFull()             { return slotStream().noneMatch(ParkingSlot::isAvailable); }
    public synchronized boolean isEmpty()            { return activeTickets.isEmpty(); }
    public synchronized double getTotalRevenue()     { return totalRevenue; }
    public SlotAllocator getSlotAllocator()  { return slotAllocator; }
    public FeeCalculator getFeeCalculator()  { return feeCalculator; }
    public synchronized int getPeakOccupancy()       { return peakOccupancy; }

    public synchronized List<Ticket> getHistory()              { return List.copyOf(ticketHistory); }
    public synchronized Map<String, Ticket> getActiveTickets() { return Map.copyOf(activeTickets); }

    // Saare available (khaali + maintenance-free + unreserved) slots ki ordered list dene ke liye.
    public synchronized ArrayList<ParkingSlot> getAvailableSlots() {
        return slotStream()
                .filter(ParkingSlot::isAvailable)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    // Abhi garage ke andar jitni gaadiyaan khadi hain unki unique license plates deta hai.
    public synchronized Set<String> getActiveLicensePlates() {
        return new HashSet<>(activeTickets.keySet());
    }

    // Ab tak garage me kitni alag-alag (unique) gaadiyaan park ho chuki hain unka set deta hai.
    public synchronized Set<String> getUniqueVisitors() {
        return Set.copyOf(uniqueVisitors);
    }

    // Unique visitors ki total ginti batata hai (e.g. 1 car 2 baar aayi toh bhi count 1 hi rahega).
    public synchronized int getUniqueVisitorCount() {
        return uniqueVisitors.size();
    }

    // Jo slots abhi maintenance mode me band hain unke IDs (e.g. "F0-S03") ek Set me return karta hai.
    public synchronized Set<String> getMaintenanceSlotIds() {
        return slotStream()
                .filter(ParkingSlot::isUnderMaintenance)
                .map(ParkingSlot::getId)
                .collect(Collectors.toSet());
    }

    // Har VehicleType ki abhi andar khadi gaadiyon ki count nikalne ke liye.
    public synchronized HashMap<VehicleType, Integer> getActiveVehicleCountByType() {
        HashMap<VehicleType, Integer> counts = new HashMap<>();
        for (VehicleType type : VehicleType.values()) {
            counts.put(type, 0);
        }
        for (Ticket ticket : activeTickets.values()) {
            VehicleType type = ticket.getVehicle().getType();
            counts.put(type, counts.get(type) + 1);
        }
        return counts;
    }

    // Floor-wise check karne ke liye ki kisi ek floor par kitni gaadiyaan parked hain.
    public synchronized int getOccupiedCountByFloor(int floor) {
        validateFloor(floor);
        return (int) Arrays.stream(grid[floor])
                .filter(ParkingSlot::isOccupied)
                .count();
    }

    // Kisi ek vehicle type (e.g. sirf EV ya sirf BIKE) ki active count nikalne ke liye.
    public synchronized int getActiveCountByType(VehicleType type) {
        Objects.requireNonNull(type, "VehicleType cannot be null.");
        return (int) activeTickets.values().stream()
                .filter(ticket -> ticket.getVehicle().getType() == type)
                .count();
    }

    // Garage kitna % bhara hua hai yeh calculate karta hai (0.0% se 100.0%).
    public synchronized double getOccupancyRate() {
        int total = getTotalCapacity();
        if (total == 0) {
            return 0.0;
        }
        return (double) activeTickets.size() / total * 100.0;
    }

    // Agar user plate ke bajay Ticket ID (e.g. "TKT-1001") se search kare toh ticket dhoondh sake.
    public synchronized Optional<Ticket> findTicketById(String ticketId) {
        if (ticketId == null || ticketId.isBlank()) {
            return Optional.empty();
        }
        return activeTickets.values().stream()
                .filter(ticket -> ticket.getTicketId().equals(ticketId))
                .findFirst();
    }

    // Dashboard aur analytics ke liye saare key metrics ek hi GarageSummary record me dene ke liye.
    public synchronized GarageSummary getSummarySnapshot() {
        return new GarageSummary(
                getTotalCapacity(),
                getActiveVehicleCount(),
                getAvailableSlotsCount(),
                getOccupancyRate(),
                totalRevenue,
                ticketHistory.size(),
                peakOccupancy
        );
    }

    // ==================== 5. MAINTENANCE, RESERVATIONS & VIP ====================

    // Slot ID (e.g. "F0-S03") ke zariye kisi bay ko maintenance mode ON/OFF karne ke liye.
    public synchronized void setSlotMaintenance(String slotId, boolean underMaintenance) {
        requireSlot(slotId).setUnderMaintenance(underMaintenance);
    }

    // Kisi khaali slot ko incoming gaadi ke liye reserve karne ke liye (taaki walk-in gaadi waha park na ho).
    public synchronized void reserveSlot(String slotId) {
        requireSlot(slotId).setReserved(true);
    }

    // Pehle se ki gayi slot reservation cancel karne ke liye.
    public synchronized void cancelReservation(String slotId) {
        requireSlot(slotId).setReserved(false);
    }

    // Abhi jitne slots reserved hain unke IDs (e.g. "F0-S02") ek Set me return karta hai.
    public synchronized Set<String> getReservedSlotIds() {
        return slotStream()
                .filter(ParkingSlot::isReserved)
                .map(ParkingSlot::getId)
                .collect(Collectors.toSet());
    }

    // Floor-wise check karne ke liye ki kisi ek floor par kitne slots abhi khaali aur available hain.
    public synchronized int getAvailableCountByFloor(int floor) {
        validateFloor(floor);
        return (int) Arrays.stream(grid[floor])
                .filter(ParkingSlot::isAvailable)
                .count();
    }

    // SlotType-wise (e.g. kitne EV_CHARGING ya SMALL slots khaali hain) available count nikalne ke liye.
    public synchronized int getAvailableCountByType(SlotType type) {
        Objects.requireNonNull(type, "SlotType cannot be null.");
        return (int) slotStream()
                .filter(slot -> slot.getSlotType() == type && slot.isAvailable())
                .count();
    }

    // VIP / Monthly Pass list me nayi gaadi ki plate add karne ke liye.
    public synchronized void addVipPlate(String licensePlate) {
        vipPlates.add(normalizePlate(licensePlate));
    }

    // VIP / Monthly Pass list se kisi gaadi ki plate hatane ke liye.
    public synchronized boolean removeVipPlate(String licensePlate) {
        return vipPlates.remove(normalizePlate(licensePlate));
    }

    // Instant O(1) check ki koi gaadi VIP / Monthly Pass holder hai ya nahi.
    public synchronized boolean isVip(String licensePlate) {
        return vipPlates.contains(normalizePlate(licensePlate));
    }

    // Saare registered VIP plates ka read-only Set deta hai.
    public synchronized Set<String> getVipPlates() {
        return Set.copyOf(vipPlates);
    }

    // ==================== 6. ANALYTICS & CSV FILE PERSISTENCE ====================

    // Ab tak wrong-slot parking se kul kitna fine collect hua hai (completed + active tickets) nikalne ke liye.
    public synchronized double getTotalFinesCollected() {
        return Stream.concat(ticketHistory.stream(), activeTickets.values().stream())
                .mapToDouble(Ticket::getWrongSlotFine)
                .sum();
    }

    // Completed sessions se har VehicleType ki kul kamai (Stream groupingBy) nikalne ke liye.
    public synchronized Map<VehicleType, Double> getRevenueByVehicleType() {
        Map<VehicleType, Double> byType = ticketHistory.stream()
                .collect(Collectors.groupingBy(
                        ticket -> ticket.getVehicle().getType(),
                        Collectors.summingDouble(Ticket::getTotalFee)
                ));
        for (VehicleType type : VehicleType.values()) {
            byType.putIfAbsent(type, 0.0);
        }
        return byType;
    }

    // Completed ticket history ko CSV file me save karne ke liye (persistence across restarts).
    public synchronized int saveHistory(Path filePath) throws IOException {
        return GarageStorage.saveHistory(filePath, ticketHistory);
    }

    // Saved CSV file se purane completed tickets, revenue aur unique visitors wapas load karne ke liye.
    public synchronized int loadHistory(Path filePath) throws IOException {
        List<Ticket> loaded = GarageStorage.loadHistory(filePath, this);
        Set<String> existingIds = ticketHistory.stream()
                .map(Ticket::getTicketId)
                .collect(Collectors.toSet());

        int added = 0;
        for (Ticket ticket : loaded) {
            if (!existingIds.contains(ticket.getTicketId())) {
                ticketHistory.add(ticket);
                existingIds.add(ticket.getTicketId());
                uniqueVisitors.add(ticket.getVehicle().getLicensePlate());
                totalRevenue += ticket.getTotalFee();
                updateTicketCounterFromId(ticket.getTicketId());
                added++;
            }
        }
        return added;
    }

    private void updateTicketCounterFromId(String ticketId) {
        if (ticketId != null && ticketId.startsWith("TKT-")) {
            try {
                int parsed = Integer.parseInt(ticketId.substring(4));
                if (parsed > ticketCounter) {
                    ticketCounter = parsed;
                }
            } catch (NumberFormatException ignored) {
                // Non-numeric custom ticket IDs safely ignore karein
            }
        }
    }
}
