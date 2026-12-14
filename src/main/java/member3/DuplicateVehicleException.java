package member3;

/**
 * ============================================================================
 * MEMBER 3 (Face) - DuplicateVehicleException
 * ============================================================================
 * Thrown when attempting to park a vehicle whose normalized license plate
 * is already active inside the parking garage.
 * ============================================================================
 */
public class DuplicateVehicleException extends Exception {
    public DuplicateVehicleException(String message) {
        super(message);
    }
}

