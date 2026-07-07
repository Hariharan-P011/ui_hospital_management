-- ============================================
-- Hospital Management System - Database Schema
-- ============================================

CREATE DATABASE IF NOT EXISTS hospital_db;
USE hospital_db;

-- Doctors and staff login accounts
CREATE TABLE IF NOT EXISTS users (
    id INT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) UNIQUE NOT NULL,
    password VARCHAR(100) NOT NULL,     -- plain text for project simplicity, see README for a note on hashing
    name VARCHAR(100) NOT NULL,
    role ENUM('DOCTOR','STAFF') NOT NULL
);

-- Patients table. status + severity are what feed the in-memory
-- Queue / PriorityQueue on the Java side every time the server starts,
-- and every time a patient is added or processed.
CREATE TABLE IF NOT EXISTS patients (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    dob VARCHAR(20),
    age INT,
    severity INT DEFAULT 3,             -- 1 = critical, 2 = serious, 3 = stable
    status ENUM('WAITING','EMERGENCY','PROCESSED') DEFAULT 'WAITING',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Prescriptions written by doctors for a patient
CREATE TABLE IF NOT EXISTS prescriptions (
    id INT AUTO_INCREMENT PRIMARY KEY,
    patient_id INT NOT NULL,
    doctor_id INT NOT NULL,
    medicine TEXT,
    notes TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (patient_id) REFERENCES patients(id),
    FOREIGN KEY (doctor_id) REFERENCES users(id)
);

-- Sample login accounts so you can log in immediately.
-- username: doctor1 / password: doc123   -> role DOCTOR
-- username: staff1  / password: staff123 -> role STAFF
INSERT INTO users (username, password, name, role) VALUES
('doctor1', 'doc123', 'Dr. Arjun Mehta', 'DOCTOR'),
('staff1', 'staff123', 'Priya (Staff)', 'STAFF');

-- A few sample patients so the queue isn't empty on first run
INSERT INTO patients (name, phone, dob, age, severity, status) VALUES
('Ravi Kumar', '9876543210', '1990-05-11', 34, 3, 'WAITING'),
('Meena Iyer', '9876500000', '1985-01-20', 39, 1, 'EMERGENCY'),
('Suresh Babu', '9123456789', '2000-09-09', 24, 2, 'EMERGENCY');
