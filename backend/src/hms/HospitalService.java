package hms;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.PriorityQueue;

/**
 * This class is the heart of the DS assignment.
 *
 *  - outpatientQueue : a plain Queue (FIFO) for regular patients. First come, first served.
 *  - emergencyQueue   : a PriorityQueue (min-heap) ordered by severity, so the most
 *                       critical patient always comes out first, regardless of when
 *                       they arrived. Arrival time is only used to break ties between
 *                       patients of the same severity.
 *
 * MySQL is the source of truth (patients survive a server restart); the two
 * in-memory structures are rebuilt from the DB on startup and kept in sync with
 * every insert / process operation, so "process next patient" stays an O(log n)
 * heap operation instead of a full table scan.
 */
public class HospitalService {

    private final Queue<Patient> outpatientQueue = new LinkedList<>();
    private final PriorityQueue<Patient> emergencyQueue = new PriorityQueue<>(
            Comparator.comparingInt((Patient p) -> p.severity).thenComparingLong(p -> p.createdAt)
    );

    public HospitalService() {
        loadQueuesFromDB();
    }

    private synchronized void loadQueuesFromDB() {
        outpatientQueue.clear();
        emergencyQueue.clear();
        String sql = "SELECT * FROM patients WHERE status IN ('WAITING','EMERGENCY') ORDER BY created_at ASC";
        try (Connection con = DBHelper.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Patient p = mapRow(rs);
                if ("EMERGENCY".equals(p.status)) emergencyQueue.offer(p);
                else outpatientQueue.offer(p);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private Patient mapRow(ResultSet rs) throws SQLException {
        return new Patient(
                rs.getInt("id"), rs.getString("name"), rs.getString("phone"),
                rs.getString("dob"), rs.getInt("age"), rs.getInt("severity"),
                rs.getString("status"), rs.getTimestamp("created_at").getTime()
        );
    }

    // ---------------- Auth ----------------

    public User login(String username, String password) {
        String sql = "SELECT * FROM users WHERE username=? AND password=?";
        try (Connection con = DBHelper.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, password);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new User(rs.getInt("id"), rs.getString("username"),
                            rs.getString("name"), rs.getString("role"));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    // ---------------- Patients ----------------

    /** severity 1 or 2 goes straight into the emergency heap; 3 goes into the normal FIFO queue. */
    public synchronized Patient addPatient(String name, String phone, String dob, int age, int severity) {
        String status = severity <= 2 ? "EMERGENCY" : "WAITING";
        String sql = "INSERT INTO patients (name, phone, dob, age, severity, status, created_at) VALUES (?,?,?,?,?,?,NOW())";
        try (Connection con = DBHelper.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, phone);
            ps.setString(3, dob);
            ps.setInt(4, age);
            ps.setInt(5, severity);
            ps.setString(6, status);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    int id = keys.getInt(1);
                    Patient p = new Patient(id, name, phone, dob, age, severity, status, System.currentTimeMillis());
                    if (status.equals("EMERGENCY")) emergencyQueue.offer(p);
                    else outpatientQueue.offer(p);
                    return p;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    /** Emergency heap is always drained before the normal FIFO queue - this is the actual triage rule. */
    public synchronized Patient processNextPatient() {
        Patient next = emergencyQueue.poll();
        if (next == null) next = outpatientQueue.poll();
        if (next != null) updateStatus(next.id, "PROCESSED");
        return next;
    }

    private void updateStatus(int id, String status) {
        String sql = "UPDATE patients SET status=? WHERE id=?";
        try (Connection con = DBHelper.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setInt(2, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public List<Patient> getAllPatients() {
        List<Patient> list = new ArrayList<>();
        String sql = "SELECT * FROM patients ORDER BY created_at DESC";
        try (Connection con = DBHelper.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapRow(rs));
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public synchronized List<Patient> viewOutpatientQueue() {
        return new ArrayList<>(outpatientQueue);
    }

    public synchronized List<Patient> viewEmergencyQueue() {
        List<Patient> copy = new ArrayList<>(emergencyQueue);
        copy.sort(Comparator.comparingInt((Patient p) -> p.severity).thenComparingLong(p -> p.createdAt));
        return copy;
    }

    // ---------------- Prescriptions ----------------

    public boolean addPrescription(int patientId, int doctorId, String medicine, String notes) {
        String sql = "INSERT INTO prescriptions (patient_id, doctor_id, medicine, notes, created_at) VALUES (?,?,?,?,NOW())";
        try (Connection con = DBHelper.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, patientId);
            ps.setInt(2, doctorId);
            ps.setString(3, medicine);
            ps.setString(4, notes);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public List<Prescription> getPrescriptionsForPatient(int patientId) {
        List<Prescription> list = new ArrayList<>();
        String sql = "SELECT p.*, u.name AS doctor_name FROM prescriptions p " +
                     "JOIN users u ON p.doctor_id = u.id WHERE p.patient_id=? ORDER BY p.created_at DESC";
        try (Connection con = DBHelper.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, patientId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Prescription(
                            rs.getInt("id"), rs.getInt("patient_id"), rs.getInt("doctor_id"),
                            rs.getString("doctor_name"), rs.getString("medicine"), rs.getString("notes"),
                            rs.getTimestamp("created_at").toString()
                    ));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }
}
