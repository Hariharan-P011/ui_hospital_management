package hms;

/** Prescription model. Mirrors one row of the `prescriptions` table (joined with doctor name). */
public class Prescription {
    public int id;
    public int patientId;
    public int doctorId;
    public String doctorName;
    public String medicine;
    public String notes;
    public String createdAt;

    public Prescription(int id, int patientId, int doctorId, String doctorName,
                         String medicine, String notes, String createdAt) {
        this.id = id;
        this.patientId = patientId;
        this.doctorId = doctorId;
        this.doctorName = doctorName;
        this.medicine = medicine;
        this.notes = notes;
        this.createdAt = createdAt;
    }
}
