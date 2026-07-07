package hms;

/**
 * Patient model. Mirrors one row of the `patients` table.
 * severity: 1 = critical, 2 = serious, 3 = stable
 * status:   WAITING, EMERGENCY, PROCESSED
 */
public class Patient {
    public int id;
    public String name;
    public String phone;
    public String dob;
    public int age;
    public int severity;
    public String status;
    public long createdAt; // epoch millis - used for FIFO / tie-break ordering

    public Patient(int id, String name, String phone, String dob, int age,
                   int severity, String status, long createdAt) {
        this.id = id;
        this.name = name;
        this.phone = phone;
        this.dob = dob;
        this.age = age;
        this.severity = severity;
        this.status = status;
        this.createdAt = createdAt;
    }
}
