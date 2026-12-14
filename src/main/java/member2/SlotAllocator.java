package member2;

import member1.ParkingSlot;
import member1.SlotType;
import member1.Vehicle;
import member1.VehicleType;
import member3.GarageFullException;

import java.util.List;

/**
 * ============================================================================
 * MEMBER 2 (Brain) - SlotAllocator Class
 * ============================================================================
 * Responsible for selecting the nearest available compatible parking bay.
 *
 * DESIGN PRINCIPLES:
 * 1. PURE ALLOCATION: Inspects the 2D grid without modifying any slot state.
 * 2. NEAREST-SLOT FORMULA:
 *    Distance = (floor * FLOOR_PENALTY) + slotIndex, where exit is at (0, 0).
 * 3. OOP PRIORITY & FALLBACK:
 *    Delegates compatibility rules to VehicleType:
 *    - Checks preferred slot type first (e.g. EV -> EV_CHARGING, BIKE -> SMALL).
 *    - Falls back to allowed secondary slot types when preferred bays are full.
 * ============================================================================
 */
public class SlotAllocator {

    public static final int FLOOR_PENALTY = 20;

    public ParkingSlot allocateSlot(ParkingSlot[][] grid, Vehicle vehicle) throws GarageFullException {
        if (grid == null || vehicle == null) {
            throw new IllegalArgumentException("Grid and Vehicle cannot be null.");
        }

        VehicleType vType = vehicle.getType();

        // 1. Prefer the vehicle's primary slot type across the garage
        ParkingSlot preferredSlot = findBestFreeSlotOfTypes(grid, List.of(vType.getPreferredSlotType()));
        if (preferredSlot != null) {
            return preferredSlot;
        }

        // 2. Otherwise fall back to secondary compatible slot types defined in VehicleType
        List<SlotType> fallbackTypes = vType.getCompatibleSlots().stream()
                .filter(vType::isFallback)
                .toList();

        if (!fallbackTypes.isEmpty()) {
            ParkingSlot fallbackSlot = findBestFreeSlotOfTypes(grid, fallbackTypes);
            if (fallbackSlot != null) {
                if (vType == VehicleType.EV) {
                    System.out.println("[NOTICE] No EV slot free, assigned regular slot (no charging).");
                }
                return fallbackSlot;
            }
        }

        throw new GarageFullException("Garage Full! No compatible slot available for "
                + vType.name() + " (" + vehicle.getLicensePlate() + ").");
    }

    private ParkingSlot findBestFreeSlotOfTypes(ParkingSlot[][] grid, List<SlotType> allowedTypes) {
        ParkingSlot bestSlot = null;
        int minDistance = Integer.MAX_VALUE;

        for (int f = 0; f < grid.length; f++) {
            for (int s = 0; s < grid[f].length; s++) {
                ParkingSlot slot = grid[f][s];
                if (slot.isAvailable() && allowedTypes.contains(slot.getSlotType())) {
                    int dist = computeDistance(slot.getFloor(), slot.getSlotNumber());
                    if (dist < minDistance) {
                        minDistance = dist;
                        bestSlot = slot;
                    }
                }
            }
        }

        return bestSlot;
    }

    public static int computeDistance(int floor, int slotIndex) {
        return (floor * FLOOR_PENALTY) + slotIndex;
    }
}

