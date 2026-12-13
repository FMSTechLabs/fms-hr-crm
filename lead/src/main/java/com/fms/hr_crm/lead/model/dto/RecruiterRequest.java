package com.fms.hr_crm.lead.model.dto;

/**
 * Payload for creating or updating a recruiter.
 * {@code loginPassword} is a mandatory one-time password for the recruiter's calling-service login.
 * It is NOT stored by the lead module — it is forwarded to the (not yet built) calling service only.
 */
public record RecruiterRequest(String name, String email, String phone, String loginPassword) {}