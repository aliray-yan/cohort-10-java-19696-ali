package com.contactmanager.dto;

/** Regular expressions shared by the request DTOs. */
public final class ValidationPatterns {

    /** Optional phone number used at registration (blank allowed). */
    public static final String OPTIONAL_PHONE = "^(\\s*|\\+?[0-9\\s\\-()]{7,25})$";

    /** Mandatory phone number stored on a contact. */
    public static final String CONTACT_PHONE = "^\\+?[0-9\\s\\-()]{7,25}$";

    /** At least one letter and one digit. */
    public static final String PASSWORD = "^(?=.*[A-Za-z])(?=.*\\d).*$";

    private ValidationPatterns() {
    }
}
