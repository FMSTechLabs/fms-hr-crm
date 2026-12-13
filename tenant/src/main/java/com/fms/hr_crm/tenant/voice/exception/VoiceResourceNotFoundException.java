package com.fms.hr_crm.tenant.voice.exception;

/** A voice resource does not exist for the caller's tenant (mapped to 404). */
public class VoiceResourceNotFoundException extends RuntimeException {

    public VoiceResourceNotFoundException(String resource, Object id) {
        super(resource + " not found: " + id);
    }
}
