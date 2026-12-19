package com.fms.hr_crm.tenant.documents.storage;

/** The storage provider failed; the message is safe to log but is not shown to users. */
public class StorageException extends RuntimeException {

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }

    public StorageException(String message) {
        super(message);
    }
}
