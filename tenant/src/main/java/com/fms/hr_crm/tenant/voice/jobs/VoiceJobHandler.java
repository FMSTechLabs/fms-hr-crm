package com.fms.hr_crm.tenant.voice.jobs;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceJob;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;

/**
 * Runs one type of background job. Handlers must be idempotent: a job can run again after a crash.
 * Throw a retryable {@link com.fms.hr_crm.tenant.voice.provider.ProviderException} to be retried with backoff;
 * any other exception moves the job to the dead-letter state after {@link #onGiveUp}.
 */
public interface VoiceJobHandler {

    VoiceJobType type();

    JobOutcome handle(VoiceJob job);

    /** Called once when the job will not be retried any more. */
    default void onGiveUp(VoiceJob job, Exception cause) {
    }
}
