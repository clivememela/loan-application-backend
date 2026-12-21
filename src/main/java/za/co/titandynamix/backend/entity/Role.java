package za.co.titandynamix.backend.entity;

public enum Role {
    CUSTOMER,
    BANKER;

    public String getAuthority() {
        return "ROLE_" + this.name();
    }
}
