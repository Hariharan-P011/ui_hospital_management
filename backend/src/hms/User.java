package hms;

/** Logged-in user. role is either "DOCTOR" or "STAFF" and controls what the UI/API allows. */
public class User {
    public int id;
    public String username;
    public String name;
    public String role;

    public User(int id, String username, String name, String role) {
        this.id = id;
        this.username = username;
        this.name = name;
        this.role = role;
    }
}
