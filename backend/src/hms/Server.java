package hms;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * Plain-JDK HTTP server (no framework needed) exposing a small JSON REST API
 * that the React frontend calls. Runs on http://localhost:8080
 */
public class Server {

    static HospitalService service = new HospitalService();
    static Map<String, User> sessions = new ConcurrentHashMap<>(); // token -> logged in user

    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);

        server.createContext("/api/login", Server::handleLogin);
        server.createContext("/api/patients/add", Server::handleAddPatient);
        server.createContext("/api/patients/process", Server::handleProcessNext);
        server.createContext("/api/patients/all", Server::handleAllPatients);
        server.createContext("/api/patients/queue", Server::handleQueues);
        server.createContext("/api/prescriptions/add", Server::handleAddPrescription);
        server.createContext("/api/prescriptions", Server::handleGetPrescriptions);

        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
        System.out.println("Hospital Management server running on http://localhost:8080");
    }

    // ---------------- helpers ----------------

    static String readBody(HttpExchange ex) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int n;
        while ((n = ex.getRequestBody().read(buf)) != -1) out.write(buf, 0, n);
        return out.toString(StandardCharsets.UTF_8.name());
    }

    static void sendJson(HttpExchange ex, int code, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type, Authorization");
        ex.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    static boolean handledPreflight(HttpExchange ex) throws IOException {
        if (ex.getRequestMethod().equalsIgnoreCase("OPTIONS")) {
            sendJson(ex, 204, "");
            return true;
        }
        return false;
    }

    static User authenticate(HttpExchange ex) {
        String token = ex.getRequestHeaders().getFirst("Authorization");
        if (token == null) return null;
        return sessions.get(token);
    }

    static String patientJson(Patient p) {
        return JsonUtil.obj(
                JsonUtil.num("id", p.id), JsonUtil.str("name", p.name), JsonUtil.str("phone", p.phone),
                JsonUtil.str("dob", p.dob), JsonUtil.num("age", p.age), JsonUtil.num("severity", p.severity),
                JsonUtil.str("status", p.status)
        );
    }

    // ---------------- handlers ----------------

    static void handleLogin(HttpExchange ex) throws IOException {
        if (handledPreflight(ex)) return;
        Map<String, String> body = JsonUtil.parseFlatObject(readBody(ex));
        User u = service.login(body.get("username"), body.get("password"));
        if (u == null) {
            sendJson(ex, 401, JsonUtil.obj(JsonUtil.str("error", "Invalid credentials")));
            return;
        }
        String token = UUID.randomUUID().toString();
        sessions.put(token, u);
        sendJson(ex, 200, JsonUtil.obj(
                JsonUtil.str("token", token),
                JsonUtil.str("role", u.role),
                JsonUtil.str("name", u.name),
                JsonUtil.num("id", u.id)
        ));
    }

    static void handleAddPatient(HttpExchange ex) throws IOException {
        if (handledPreflight(ex)) return;
        User u = authenticate(ex);
        if (u == null || !u.role.equals("STAFF")) {
            sendJson(ex, 403, JsonUtil.obj(JsonUtil.str("error", "Staff only")));
            return;
        }
        Map<String, String> body = JsonUtil.parseFlatObject(readBody(ex));
        Patient p = service.addPatient(
                body.get("name"), body.get("phone"), body.get("dob"),
                Integer.parseInt(body.getOrDefault("age", "0")),
                Integer.parseInt(body.getOrDefault("severity", "3"))
        );
        if (p == null) {
            sendJson(ex, 500, JsonUtil.obj(JsonUtil.str("error", "Could not add patient")));
            return;
        }
        sendJson(ex, 200, patientJson(p));
    }

    static void handleProcessNext(HttpExchange ex) throws IOException {
        if (handledPreflight(ex)) return;
        User u = authenticate(ex);
        if (u == null || !u.role.equals("STAFF")) {
            sendJson(ex, 403, JsonUtil.obj(JsonUtil.str("error", "Staff only")));
            return;
        }
        Patient p = service.processNextPatient();
        if (p == null) {
            sendJson(ex, 200, JsonUtil.obj(JsonUtil.str("message", "Queue empty")));
            return;
        }
        sendJson(ex, 200, patientJson(p));
    }

    static void handleAllPatients(HttpExchange ex) throws IOException {
        if (handledPreflight(ex)) return;
        if (authenticate(ex) == null) {
            sendJson(ex, 401, "{}");
            return;
        }
        List<Patient> list = service.getAllPatients();
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            sb.append(patientJson(list.get(i)));
            if (i < list.size() - 1) sb.append(",");
        }
        sb.append("]");
        sendJson(ex, 200, sb.toString());
    }

    static void handleQueues(HttpExchange ex) throws IOException {
        if (handledPreflight(ex)) return;
        if (authenticate(ex) == null) {
            sendJson(ex, 401, "{}");
            return;
        }
        List<Patient> out = service.viewOutpatientQueue();
        List<Patient> emg = service.viewEmergencyQueue();
        StringBuilder sb = new StringBuilder("{\"outpatient\":[");
        for (int i = 0; i < out.size(); i++) {
            sb.append(patientJson(out.get(i)));
            if (i < out.size() - 1) sb.append(",");
        }
        sb.append("],\"emergency\":[");
        for (int i = 0; i < emg.size(); i++) {
            sb.append(patientJson(emg.get(i)));
            if (i < emg.size() - 1) sb.append(",");
        }
        sb.append("]}");
        sendJson(ex, 200, sb.toString());
    }

    static void handleAddPrescription(HttpExchange ex) throws IOException {
        if (handledPreflight(ex)) return;
        User u = authenticate(ex);
        if (u == null || !u.role.equals("DOCTOR")) {
            sendJson(ex, 403, JsonUtil.obj(JsonUtil.str("error", "Doctor only")));
            return;
        }
        Map<String, String> body = JsonUtil.parseFlatObject(readBody(ex));
        boolean ok = service.addPrescription(
                Integer.parseInt(body.get("patientId")), u.id,
                body.get("medicine"), body.get("notes"));
        sendJson(ex, ok ? 200 : 500, JsonUtil.obj(JsonUtil.str("status", ok ? "ok" : "failed")));
    }

    static void handleGetPrescriptions(HttpExchange ex) throws IOException {
        if (handledPreflight(ex)) return;
        if (authenticate(ex) == null) {
            sendJson(ex, 401, "{}");
            return;
        }
        String query = ex.getRequestURI().getQuery(); // e.g. patientId=5
        int patientId = 0;
        if (query != null && query.startsWith("patientId=")) {
            patientId = Integer.parseInt(query.substring("patientId=".length()));
        }
        List<Prescription> list = service.getPrescriptionsForPatient(patientId);
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            Prescription p = list.get(i);
            sb.append(JsonUtil.obj(
                    JsonUtil.num("id", p.id), JsonUtil.num("patientId", p.patientId),
                    JsonUtil.str("doctorName", p.doctorName), JsonUtil.str("medicine", p.medicine),
                    JsonUtil.str("notes", p.notes), JsonUtil.str("createdAt", p.createdAt)
            ));
            if (i < list.size() - 1) sb.append(",");
        }
        sb.append("]");
        sendJson(ex, 200, sb.toString());
    }
}
