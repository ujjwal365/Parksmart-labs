package member1;

import java.util.Objects;
public class Vehicle {

    private final String licensePlate;
    private final VehicleType type;
    private final String ownerName;
    private final String contactNumber;

    //Gaadi enter hote waqt plate aur type validate karke clean format me store karne ke liye.
    public Vehicle(String licensePlate, VehicleType type) {
        this(licensePlate, type, null, null);
    }

    // Optional owner name aur contact number ke saath gaadi register karne ke liye (receipts ya alerts ke kaam aata hai).
    public Vehicle(String licensePlate, VehicleType type, String ownerName, String contactNumber) {
        if (type == null) {
            throw new IllegalArgumentException("Vehicle type cannot be null!");
        }
        this.licensePlate = normalizePlate(licensePlate);
        this.type = type;
        this.ownerName = (ownerName == null || ownerName.isBlank()) ? null : ownerName.trim();
        this.contactNumber = (contactNumber == null || contactNumber.isBlank()) ? null : contactNumber.trim();
    }

    // Shared plate normalization helper taaki Vehicle aur ParkingGarage me ek hi rule rahe (spaces hatake UPPERCASE).
    public static String normalizePlate(String licensePlate) {
        if (licensePlate == null || licensePlate.trim().isEmpty()) {
            throw new IllegalArgumentException("License plate cannot be empty!");
        }
        return licensePlate.replaceAll("\\s+", "").toUpperCase();
    }
    public String getLicensePlate() {
        return licensePlate;
    }
    public VehicleType getType() {
        return type;
    }
    // Optional owner ka naam deta hai (agar entry ke time diya gaya ho, warna null).
    public String getOwnerName() {
        return ownerName;
    }
    // Optional contact number deta hai (agar entry ke time diya gaya ho, warna null).
    public String getContactNumber() {
        return contactNumber;
    }
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Vehicle other = (Vehicle) o;
        return Objects.equals(licensePlate, other.licensePlate);
    }

    // WHY OVERRIDE hashCode(): Jab bhi equals() override karte hain, hashCode() bhi zaroori hota hai!
    // HashMap aur HashSet object ko sahi bucket me rakhne ke liye hashCode() use karte hain.
    @Override
    public int hashCode() {
        return Objects.hash(licensePlate);
    }

    //Console logs, errors aur tickets me gaadi ko readable format me print karne ke liye.
    @Override
    public String toString() {
        return licensePlate + " [" + type.name() + "]";
    }
}
