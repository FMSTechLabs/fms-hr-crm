package com.fms.hr_crm.tenant.timeline;

import com.fms.hr_crm.common.security.Permission;

import java.util.Locale;

/** The records that carry notes and an activity timeline, and the permissions needed to see and to annotate each. */
public enum RecordType {
    LEAD(Permission.LEADS_VIEW, Permission.LEADS_UPDATE),
    CLIENT(Permission.CLIENTS_VIEW, Permission.CLIENTS_MANAGE),
    PROPERTY(Permission.PROPERTIES_VIEW, Permission.PROPERTIES_MANAGE);

    private final Permission view;
    private final Permission change;

    RecordType(Permission view, Permission change) {
        this.view = view;
        this.change = change;
    }

    /** Needed to add or remove notes. */
    public Permission change() {
        return change;
    }

    public Permission view() {
        return view;
    }

    public static RecordType parse(String value) {
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Notes and activity are kept for leads, clients and properties only");
        }
    }
}
