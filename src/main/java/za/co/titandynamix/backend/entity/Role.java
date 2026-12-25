package za.co.titandynamix.backend.entity;

public enum Role {
    CUSTOMER,
    BANKER,
    SUPER_USER;

    public String getAuthority() {
        return "ROLE_" + this.name();
    }
}
