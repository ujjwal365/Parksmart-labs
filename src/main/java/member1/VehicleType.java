package member1;

import java.util.List;
import java.util.Set;

/**
 * VehicleType — Gaadi ke 4 types aur har gaadi kis slot me fit hogi uske rules.
 *
 * COLLECTIONS USED HERE & WHY:
 *   1. List (compatibleSlots):
 *      - Order matter karta hai! Jaise BIKE pehle SMALL check karegi, phir REGULAR, phir LARGE.
 *      - List.copyOf() immutable list deta hai jisme priority order safe rehta hai.
 *   2. Set (compatibleSlotSet):
 *      - Set kabhi duplicates allow nahi karta aur O(1) instant speed se check karta hai
 *        ki koi slot type compatible hai ya nahi (isCompatibleWith function me).
 *
 * COMPATIBILITY RULES:
 *   BIKE -> Preferred: SMALL       | Allowed: SMALL, REGULAR, LARGE
 *   CAR  -> Preferred: REGULAR     | Allowed: REGULAR, LARGE
 *   SUV  -> Preferred: LARGE       | Allowed: LARGE (badi gaadi sirf large me hi jayegi)
 *   EV   -> Preferred: EV_CHARGING | Allowed: EV_CHARGING, REGULAR, LARGE (charging full ho toh fallback)
 */
public enum VehicleType {

    BIKE("Motorcycle / Bike",
         SlotType.SMALL,
         List.of(SlotType.SMALL, SlotType.REGULAR, SlotType.LARGE)),

    CAR("Sedan / Hatchback Car",
        SlotType.REGULAR,
        List.of(SlotType.REGULAR, SlotType.LARGE)),

    SUV("SUV / Large Vehicle",
        SlotType.LARGE,
        List.of(SlotType.LARGE)),

    EV("Electric Vehicle (EV)",
       SlotType.EV_CHARGING,
       List.of(SlotType.EV_CHARGING, SlotType.REGULAR, SlotType.LARGE));

    private final String description;
    private final SlotType preferredSlotType;

    // List: Priority order preserve karta hai (preferred slot pehle, fallback baad me)
    private final List<SlotType> compatibleSlots;

    // Set: Unique allowed slot types ka fast O(1) lookup karne ke liye
    private final Set<SlotType> compatibleSlotSet;

    // Har vehicle type ke saath uske rules (naam, best slot, allowed list + set) bind karne ke liye.
    VehicleType(String description, SlotType preferredSlotType, List<SlotType> allowedSlots) {
        this.description = description;
        this.preferredSlotType = preferredSlotType;
        this.compatibleSlots = List.copyOf(allowedSlots);
        this.compatibleSlotSet = Set.copyOf(allowedSlots);
    }

    public String getDescription() {
        return description;
    }

    public SlotType getPreferredSlotType() {
        return preferredSlotType;
    }

    // SlotAllocator ko priority order me immutable allowed slots list deta hai.
    public List<SlotType> getCompatibleSlots() {
        return compatibleSlots;
    }

    // Fast O(1) check karne ke liye ki yeh gaadi diye gaye slotType me park ho sakti hai ya nahi.
    public boolean isCompatibleWith(SlotType slotType) {
        return slotType != null && compatibleSlotSet.contains(slotType);
    }

    // Check karne ke liye ki gaadi apni pasand ke slot me hai ya fallback slot me (null par false).
    public boolean isFallback(SlotType slotType) {
        return slotType != null && slotType != preferredSlotType;
    }

    // Case-insensitive string (jaise "car", "Car", "EV") ko safely VehicleType enum me badalne ke liye.
    public static VehicleType fromString(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("Vehicle type cannot be empty.");
        }
        try {
            return VehicleType.valueOf(input.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown vehicle type: " + input + ". Allowed: BIKE, CAR, SUV, EV.");
        }
    }
}
