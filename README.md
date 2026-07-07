# Hospital Management System

Java (Queue + PriorityQueue) + MySQL + a simple React (no-build) UI in the browser.
Two logins: **STAFF** (add/process patients) and **DOCTOR** (view patients, add/view prescriptions).

```
hospital-management/
  sql/schema.sql            <- run this in MySQL first
  backend/src/hms/*.java    <- the Java server (no external framework)
  frontend/index.html       <- open this in your browser
```

---

## 1. How the data structures map to the project

| Concept              | Where it lives                          | Why |
|----------------------|------------------------------------------|-----|
| Outpatient queue      | `Queue<Patient>` (LinkedList) in `HospitalService` | Plain FIFO — first come, first served. |
| Emergency queue       | `PriorityQueue<Patient>` (min-heap) in `HospitalService` | Ordered by `severity` (1=critical first), then arrival time as tie-break. This is the actual triage logic — the most urgent patient always comes out first, no matter when they arrived. |
| Persistence           | MySQL (`patients`, `users`, `prescriptions` tables) | Data survives restarts. Every insert/update in the queues is also written to MySQL. |
| Startup sync          | `HospitalService` constructor → `loadQueuesFromDB()` | Rebuilds both the Queue and PriorityQueue from whatever's in the DB with status `WAITING`/`EMERGENCY`, so a server restart doesn't lose the queue state. |

So: **MySQL is the source of truth, the Queue/PriorityQueue are an in-memory "working copy"** that makes "who's next" an O(log n) heap operation instead of scanning the whole table every time. That's the core DS idea to be ready to explain.

---

## 2. Set up MySQL

1. Install MySQL if you haven't (MySQL Community Server + MySQL Workbench, or just the CLI).
2. Run the schema file. From a terminal:
   ```bash
   mysql -u root -p < sql/schema.sql
   ```
   Or open `sql/schema.sql` in MySQL Workbench and execute it.

   This creates:
   - `hospital_db` database
   - `users` table with **2 sample logins**:
     - `doctor1` / `doc123` → role `DOCTOR`
     - `staff1` / `staff123` → role `STAFF`
   - `patients` table with 3 sample patients (so the queues aren't empty on first run)
   - `prescriptions` table, linked to `patients` and `users` by foreign key

3. Open `backend/src/hms/DBHelper.java` and update these three lines with **your** MySQL details:
   ```java
   private static final String URL = "jdbc:mysql://localhost:3306/hospital_db?useSSL=false&serverTimezone=UTC";
   private static final String USER = "root";
   private static final String PASSWORD = "yourpassword";
   ```

That's the entire "binding to SQL" step — the rest of the Java code (`HospitalService.java`) uses standard JDBC (`Connection`, `PreparedStatement`, `ResultSet`) to talk to those tables. E.g. adding a patient literally runs:
```java
INSERT INTO patients (name, phone, dob, age, severity, status, created_at) VALUES (?,?,?,?,?,?,NOW())
```
and processing a patient runs:
```java
UPDATE patients SET status=? WHERE id=?
```
No ORM, no magic — plain SQL you can read line by line, which is usually what evaluators want to see in a DS/DB project.

---

## 3. Get the MySQL JDBC driver

The Java code needs the MySQL Connector/J jar to actually connect. Download it once:

- Go to https://dev.mysql.com/downloads/connector/j/ and download the **Platform Independent** ZIP/TAR, or
- If you have Maven/Gradle set up, just use the dependency `mysql:mysql-connector-j:8.x`.

Either way, place the `mysql-connector-j-8.x.x.jar` file somewhere handy, e.g. inside `backend/lib/`.

---

## 4. Compile and run the backend

From the `backend/` folder:

```bash
# compile (Linux/Mac - use ; instead of : on Windows)
javac -d out src/hms/*.java

# run (include the JDBC driver jar on the classpath)
java -cp "out:lib/mysql-connector-j-8.x.x.jar" hms.Server
```

On Windows:
```powershell
javac -d out src\hms\*.java
java -cp "out;lib\mysql-connector-j-8.x.x.jar" hms.Server
```

You should see:
```
Hospital Management server running on http://localhost:8080
```

Leave this running — it's your backend API.

---

## 5. Open the UI

Just open `frontend/index.html` directly in your browser (double-click it, or drag it into a browser tab). No `npm install`, no build step — React and Babel are loaded from a CDN and JSX is compiled in the browser. This is intentional so the DS logic stays the focus, not frontend tooling.

Log in with:
- `staff1` / `staff123` → can add patients, see live queues, process next patient
- `doctor1` / `doc123` → can see all patients, add prescriptions, view a patient's prescriptions

If your backend runs somewhere other than `http://localhost:8080`, change the `API_BASE` constant near the top of the `<script>` in `index.html`.

---

## 6. What each login can do (as you asked)

- **Staff**: Add Patient form (name, phone, dob, age, severity) → severity 1/2 auto-routes to the Emergency PriorityQueue, severity 3 goes to the normal FIFO Queue. Staff also sees the live queues and has a "Process Next Patient" button (always drains Emergency first).
- **Doctor**: Sees the full patient list, can select any patient, write a prescription (saved to `prescriptions` table with their doctor ID attached automatically), and view that patient's prescription history.

Every action immediately hits the database — there's no local-only state that could get lost.

---

## 7. Deploying it so others can access it

Two separate pieces to deploy:

**Backend (Java + MySQL):**
- Any VM/server that can run Java 11+ and has network access to a MySQL instance works (a small cloud VM, Render, Railway, a college server, etc.).
- Managed MySQL options: PlanetScale, Railway MySQL, AWS RDS, or just MySQL installed on the same VM.
- Update `DBHelper.java`'s URL/USER/PASSWORD to point at that MySQL instance, recompile, run `java -cp ... hms.Server` on the VM (consider running it with `nohup` or as a systemd service so it stays up).
- Open port 8080 (or whatever port you choose) in the VM's firewall/security group.

**Frontend (index.html):**
- It's a single static file — you can deploy it as-is to GitHub Pages, Netlify, or Vercel (drag-and-drop the `frontend` folder).
- Just make sure `API_BASE` in `index.html` points to your deployed backend's public URL, e.g. `https://your-backend-host.com/api`, not `localhost`.

---

## 8. Known simplifications (worth mentioning if asked in a viva)

- Passwords are stored in plain text in `users` for simplicity. In a real system you'd hash them (e.g. bcrypt) before storing and comparing.
- Sessions are an in-memory `Map<token, User>` on the server — fine for a single-instance student project, but wouldn't survive a server restart or scale across multiple servers.
- JSON parsing is a small hand-written helper (`JsonUtil.java`) instead of a library like Gson/Jackson, so the project has zero external dependencies besides the MySQL driver.
