package com.fms.hr_crm.tenant.voice.provider.model;

/** How a provider connects to the phone network. */
public enum TelephonyMode {
    /** Numbers bought or rented from the AI provider itself. */
    NATIVE,
    /** Bring-your-own SIP trunk (e.g. an Indian SIP trunk). */
    SIP_TRUNK,
    /** A telephony provider account (Exotel, Vobiz, Plivo, ...) connected through a documented integration. */
    EXTERNAL_PROVIDER
}
