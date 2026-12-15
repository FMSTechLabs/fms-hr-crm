package com.fms.hr_crm.auth.dto;

/** Where a login came from, stored on the session so users can recognise their devices. Both may be null. */
public record ClientInfo(String ipAddress, String userAgent) {

    public static final ClientInfo UNKNOWN = new ClientInfo(null, null);

    private static final int MAX_USER_AGENT = 255;

    public ClientInfo {
        if (userAgent != null && userAgent.length() > MAX_USER_AGENT) {
            userAgent = userAgent.substring(0, MAX_USER_AGENT);
        }
    }
}
