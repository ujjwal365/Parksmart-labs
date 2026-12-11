package member1;
import member2.FeeBreakdown;
import member2.FeeCalculator;
import member2.SlotAllocator;
import member3.DuplicateVehicleException;
import member3.GarageFullException;
import member3.VehicleNotFoundException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
 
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
    // taaki exitVehicle() aur findVehicle() me same code repeat na ho aur HashMap key hamesha match kare.
    private String normalizePlate(String licensePlate) {
        if (licensePlate == null) {
            throw new IllegalArgumentException("License plate cannot be null.");
        }
        return licensePlate.replaceAll("\\s+", "").toUpperCase();
    }
    //Real parking ke waqt automatic current time (LocalDateTime.now()) use karne ke liye.
    public Ticket parkVehicle(Vehicle vehicle) throws DuplicateVehicleException, GarageFullException {
        return parkVehicle(vehicle, LocalDateTime.now());
    }

    // Gaadi ko garage me park karne ka poora 4-step workflow chalata hai
    // `synchronized` isliye hai taaki do threads ek saath same slot allocate na kar dein.
    public synchronized Ticket parkVehicle(Vehicle vehicle, LocalDateTime entryTime)
            throws DuplicateVehicleException, GarageFullException {

        Objects.requireNonNull(vehicle, "Vehicle cannot be null.");
        Objects.requireNonNull(entryTime, "Entry time cannot be null.");
        String plate = vehicle.getLicensePlate();

        //HashMap se duplicate check
        if (activeTickets.containsKey(plate)) {
            Ticket existing = activeTickets.get(plate);
            throw new DuplicateVehicleException(
                    plate + " is already parked in slot " + existing.getSlot().getId() + "!");
        }

        //Member 2 ke SlotAllocator se exit gate ke sabse kareeb compatible free slot dhoondhna
        ParkingSlot bestSlot = slotAllocator.allocateSlot(grid, vehicle);

        //Us bay me gaadi park karke slot ko occupied mark karna
        bestSlot.park(vehicle);

        //Naya Ticket banana, HashMap me save karna, aur Set me unique visitor record karna
        ticketCounter++;
        String ticketId = "TKT-" + ticketCounter;
        Ticket ticket = new Ticket(ticketId, vehicle, bestSlot, entryTime);

        activeTickets.put(plate, ticket);   // HashMap:instant lookup ke liye
        uniqueVisitors.add(plate);          // HashSet:duplicate plates apne aap ignore ho jayengi

        if (activeTickets.size() > peakOccupancy) {
            peakOccupancy = activeTickets.size();
        }

        return ticket;
    }

    //Real exit ke waqt automatic current time use karne ke liye.
    public Ticket exitVehicle(String licensePlate) throws VehicleNotFoundException {
        return exitVehicle(licensePlate, LocalDateTime.now());
    }
    // HashMap se hatana aur ArrayList history me save karna.
    public synchronized Ticket exitVehicle(String licensePlate, LocalDateTime exitTime)
            throws VehicleNotFoundException {

        String plate = normalizePlate(licensePlate);

        // Step 1: HashMap se  speed me active ticket nikalna
        Ticket ticket = activeTickets.get(plate);
        if (ticket == null) {
            throw new VehicleNotFoundException("Vehicle '" + plate + "' not found in garage!");
        }

        // Step 2: Member 2 ke FeeCalculator se parking + EV charging bill nikalna
        FeeBreakdown fee = feeCalculator.calculateFee(ticket, exitTime);

        // Step 3: Physical slot ko khali karna taaki agli gaadi park ho sake
        ticket.getSlot().vacate();

        // Step 4: Ticket band karna, HashMap se hatana, ArrayList history me daalna, aur revenue (fee + fine) jodna
        ticket.completeTicket(exitTime, fee);
        activeTickets.remove(plate);
        ticketHistory.add(ticket);
        totalRevenue += ticket.getTotalFee();

        return ticket;
    }
    public synchronized Ticket reportWrongSlot(String licensePlate, String actualSlotId)
            throws VehicleNotFoundException {
        String plate = normalizePlate(licensePlate);
        Ticket ticket = activeTickets.get(plate);
        if (ticket == null) {
            throw new VehicleNotFoundException("Vehicle '" + plate + "' not found in garage!");
        }

        ParkingSlot actualSlot = findSlotById(actualSlotId)
                .orElseThrow(() -> new IllegalArgumentException("Slot '" + actualSlotId + "' not found!"));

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

    // Slot ID se 2D grid me exact ParkingSlot object dhoondhne ke liye.
    public Optional<ParkingSlot> findSlotById(String slotId) {
        if (slotId == null || slotId.isBlank()) {
            return Optional.empty();
        }
        String target = slotId.trim();
        for (int f = 0; f < grid.length; f++) {
            for (int s = 0; s < grid[f].length; s++) {
                if (grid[f][s].getId().equalsIgnoreCase(target)) {
                    return Optional.of(grid[f][s]);
                }
            }
        }
        return Optional.empty();
    }

    //Valet lookup — number plate dalkar turant batata hai gaadi kis slot par hai.
    public ParkingSlot findVehicle(String licensePlate) throws VehicleNotFoundException {
        String plate = normalizePlate(licensePlate);
        Ticket ticket = activeTickets.get(plate);
        if (ticket == null) {
            throw new VehicleNotFoundException("Vehicle '" + plate + "' is not in the garage!");
        }
        return ticket.getSlot();
    }
    public synchronized void reset() {
        activeTickets.clear();
        ticketHistory.clear();
        uniqueVisitors.clear();
        vipPlates.clear();
        totalRevenue = 0.0;
        peakOccupancy = 0;
        buildGrid(grid.length, grid[0].length);
    }

    public ParkingSlot[][] getGrid()         { return grid; }
    public int getTotalFloors()              { return grid.length; }
    public int getSlotsPerFloor()            { return grid[0].length; }
    public int getTotalCapacity()            { return grid.length * grid[0].length; }
    public int getActiveVehicleCount()       { return activeTickets.size(); }
    public int getAvailableSlotsCount()      { return getAvailableSlots().size(); }
    public boolean isFull()                  { return getAvailableSlots().isEmpty(); }
    public boolean isEmpty()                 { return activeTickets.isEmpty(); }
    public double getTotalRevenue()          { return totalRevenue; }
    public SlotAllocator getSlotAllocator()  { return slotAllocator; }
    public FeeCalculator getFeeCalculator()  { return feeCalculator; }
    public int getPeakOccupancy()            { return peakOccupancy; }

    public List<Ticket> getHistory()              { return Collections.unmodifiableList(ticketHistory); }
    public Map<String, Ticket> getActiveTickets() { return Collections.unmodifiableMap(activeTickets); }

    //   Saare available (khaali + maintenance-free) slots ki ordered list dene ke liye.
    //   ArrayList isliye use kiya kyunki khaali slots ki ginti fix nahi hoti, dynamically grow hoti hai!
    public ArrayList<ParkingSlot> getAvailableSlots() {
        ArrayList<ParkingSlot> freeSlots = new ArrayList<>();
        for (int f = 0; f < grid.length; f++) {
            for (int s = 0; s < grid[f].length; s++) {
                if (grid[f][s].isAvailable()) {
                    freeSlots.add(grid[f][s]);
                }
            }
        }
        return freeSlots;
    }
    //Abhi garage ke andar jitni gaadiyaan khadi hain unki unique license plates deta hai.
    //Set isliye use kiya kyunki har active gaadi ki plate unique hoti hai (no duplicates).
    public Set<String> getActiveLicensePlates() {
        return new HashSet<>(activeTickets.keySet());
    }

    //Ab tak garage me kitni alag-alag (unique) gaadiyaan park ho chuki hain unka set deta hai.
    public Set<String> getUniqueVisitors() {
        return Collections.unmodifiableSet(uniqueVisitors);
    }

    //Unique visitors ki total ginti batata hai (e.g. 1 car 2 baar aayi toh bhi count 1 hi rahega).
    public int getUniqueVisitorCount() {
        return uniqueVisitors.size();
    }

    //Jo slots abhi maintenance mode me band hain unke IDs (e.g. "F0-S03") ek Set me return karta hai.
    public Set<String> getMaintenanceSlotIds() {
        Set<String> maintenanceIds = new HashSet<>();
        for (int f = 0; f < grid.length; f++) {
            for (int s = 0; s < grid[f].length; s++) {
                if (grid[f][s].isUnderMaintenance()) {
                    maintenanceIds.add(grid[f][s].getId());
                }
            }
        }
        return maintenanceIds;
    }
    public HashMap<VehicleType, Integer> getActiveVehicleCountByType() {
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



    //Floor-wise check karne ke liye ki kisi ek floor par kitni gaadiyaan parked hain.
    public int getOccupiedCountByFloor(int floor) {
        if (floor < 0 || floor >= grid.length) {
            throw new IllegalArgumentException("Invalid floor: " + floor);
        }
        int count = 0;
        for (ParkingSlot slot : grid[floor]) {
            if (slot.isOccupied()) {
                count++;
            }
        }
        return count;
    }

    //Kisi ek vehicle type (e.g. sirf EV ya sirf BIKE) ki active count nikalne ke liye.
    public int getActiveCountByType(VehicleType type) {
        Objects.requireNonNull(type, "VehicleType cannot be null.");
        int count = 0;
        for (Ticket ticket : activeTickets.values()) {
            if (ticket.getVehicle().getType() == type) {
                count++;
            }
        }
        return count;
    }

    //Garage kitna % bhara hua hai yeh calculate karta hai (0.0% se 100.0%).
    public double getOccupancyRate() {
        int total = getTotalCapacity();
        if (total == 0) {
            return 0.0;
        }
        return (double) activeTickets.size() / total * 100.0;
    }

    //Agar user plate ke bajay Ticket ID (e.g. "TKT-1001") se search kare toh ticket dhoondh sake.
    public Optional<Ticket> findTicketById(String ticketId) {
        if (ticketId == null || ticketId.isBlank()) {
            return Optional.empty();
        }
        for (Ticket ticket : activeTickets.values()) {
            if (ticket.getTicketId().equals(ticketId)) {
                return Optional.of(ticket);
            }
        }
        return Optional.empty();
    }

    //Dashboard aur analytics ke liye saare key metrics ek hi GarageSummary record me dene ke liye.
    public GarageSummary getSummarySnapshot() {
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

    // Slot ID (e.g. "F0-S03") ke zariye kisi bay ko maintenance mode ON/OFF karne ke liye.
    public synchronized void setSlotMaintenance(String slotId, boolean underMaintenance) {
        ParkingSlot slot = findSlotById(slotId)
                .orElseThrow(() -> new IllegalArgumentException("Slot not found: " + slotId));
        if (underMaintenance && slot.isOccupied()) {
            throw new IllegalStateException("Cannot put occupied slot " + slot.getId() + " under maintenance.");
        }
        if (underMaintenance && slot.isReserved()) {
            slot.setReserved(false);
        }
        slot.setUnderMaintenance(underMaintenance);
    }

    // Kisi khaali slot ko incoming gaadi ke liye reserve karne ke liye (taaki walk-in gaadi waha park na ho).
    public synchronized void reserveSlot(String slotId) {
        ParkingSlot slot = findSlotById(slotId)
                .orElseThrow(() -> new IllegalArgumentException("Slot not found: " + slotId));
        slot.setReserved(true);
    }

    // Pehle se ki gayi slot reservation cancel karne ke liye.
    public synchronized void cancelReservation(String slotId) {
        ParkingSlot slot = findSlotById(slotId)
                .orElseThrow(() -> new IllegalArgumentException("Slot not found: " + slotId));
        slot.setReserved(false);
    }

    // Abhi jitne slots reserved hain unke IDs (e.g. "F0-S02") ek Set me return karta hai.
    public Set<String> getReservedSlotIds() {
        Set<String> reservedIds = new HashSet<>();
        for (int f = 0; f < grid.length; f++) {
            for (int s = 0; s < grid[f].length; s++) {
                if (grid[f][s].isReserved()) {
                    reservedIds.add(grid[f][s].getId());
                }
            }
        }
        return reservedIds;
    }

    // Floor-wise check karne ke liye ki kisi ek floor par kitne slots abhi khaali aur available hain.
    public int getAvailableCountByFloor(int floor) {
        if (floor < 0 || floor >= grid.length) {
            throw new IllegalArgumentException("Invalid floor: " + floor);
        }
        int count = 0;
        for (ParkingSlot slot : grid[floor]) {
            if (slot.isAvailable()) {
                count++;
            }
        }
        return count;
    }

    // SlotType-wise (e.g. kitne EV_CHARGING ya SMALL slots khaali hain) available count nikalne ke liye.
    public int getAvailableCountByType(SlotType type) {
        Objects.requireNonNull(type, "SlotType cannot be null.");
        int count = 0;
        for (int f = 0; f < grid.length; f++) {
            for (int s = 0; s < grid[f].length; s++) {
                if (grid[f][s].getSlotType() == type && grid[f][s].isAvailable()) {
                    count++;
                }
            }
        }
        return count;
    }

    // VIP / Monthly Pass list me nayi gaadi ki plate add karne ke liye.
    public synchronized void addVipPlate(String licensePlate) {
        String normalized = normalizePlate(licensePlate);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("License plate cannot be empty.");
        }
        vipPlates.add(normalized);
    }

    // VIP / Monthly Pass list se kisi gaadi ki plate hatane ke liye.
    public synchronized boolean removeVipPlate(String licensePlate) {
        return vipPlates.remove(normalizePlate(licensePlate));
    }

    // Instant O(1) check ki koi gaadi VIP / Monthly Pass holder hai ya nahi.
    public boolean isVip(String licensePlate) {
        return vipPlates.contains(normalizePlate(licensePlate));
    }

    // Saare registered VIP plates ka read-only Set deta hai.
    public Set<String> getVipPlates() {
        return Collections.unmodifiableSet(vipPlates);
    }

    // Ab tak wrong-slot parking se kul kitna fine collect hua hai (completed + active tickets) nikalne ke liye.
    public double getTotalFinesCollected() {
        double fines = 0.0;
        for (Ticket ticket : ticketHistory) {
            fines += ticket.getWrongSlotFine();
        }
        for (Ticket ticket : activeTickets.values()) {
            fines += ticket.getWrongSlotFine();
        }
        return fines;
    }
}
