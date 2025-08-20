package com.maileroo;

import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

public record EmailAddress(String address, String displayName) {

    private static final Pattern EMAIL_RE = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    public EmailAddress {

        if (address == null || address.trim().isEmpty()) {
            throw new IllegalArgumentException("Email address must be a non-empty string.");
        }

        if (!EMAIL_RE.matcher(address).matches()) {
            throw new IllegalArgumentException("Invalid email address format: " + address);
        }

        if (displayName != null && displayName.trim().isEmpty()) {
            throw new IllegalArgumentException("Display name must be a non-empty string or null.");
        }

    }

    public EmailAddress(String address) {
        this(address, null);
    }

    public Map<String, Object> toMap() {
        return displayName == null ? Map.of("address", address) : Map.of("address", address, "display_name", displayName);
    }

    @Override
    public boolean equals(Object o) {

        if (this == o) return true;

        if (!(o instanceof EmailAddress that)) return false;

        return address.equals(that.address) && Objects.equals(displayName, that.displayName);

    }

}
