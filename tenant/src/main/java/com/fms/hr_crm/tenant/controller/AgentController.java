package com.fms.hr_crm.tenant.controller;

import com.fms.hr_crm.tenant.model.dto.request.*;
import com.fms.hr_crm.tenant.model.dto.response.*;
import com.fms.hr_crm.tenant.model.enums.AppointmentStatus;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.service.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Agent-scoped endpoints. Agents only see and manage data assigned to them.
 */
@RestController
@RequestMapping("/api/tenant/agent")
@RequiredArgsConstructor
public class AgentController {

    private final LeadService leadService;
    private final com.fms.hr_crm.tenant.timeline.RecordVisibility visibility;
    private final ClientService clientService;
    private final PropertyService propertyService;
    private final AppointmentService appointmentService;
    private final NoteService noteService;
    private final TaskService taskService;
    private final DealService dealService;

    // ── Leads ──────────────────────────────────────────────────────────────────

    @GetMapping("/leads")
    public List<LeadResponse> listLeads(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return leadService.listVisibleLeads(currentTenantUser);
    }

    @GetMapping("/leads/{leadId}")
    public LeadResponse getLead(@AuthenticationPrincipal TenantUser currentTenantUser,
                                @PathVariable UUID leadId) {
        return leadService.getVisibleLead(currentTenantUser, leadId);
    }

    @PostMapping("/leads")
    public ResponseEntity<LeadResponse> createLead(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                   @Valid @RequestBody CreateLeadRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(leadService.createLead(currentTenantUser.getTenantId(), currentTenantUser.getUserId(), request));
    }

    @PutMapping("/leads/{leadId}")
    public LeadResponse updateLead(@AuthenticationPrincipal TenantUser currentTenantUser,
                                   @PathVariable UUID leadId,
                                   @RequestBody UpdateLeadRequest request) {
        return leadService.updateVisibleLead(currentTenantUser, leadId, request);
    }

    // ── Clients ────────────────────────────────────────────────────────────────

    @GetMapping("/clients")
    public List<ClientResponse> listClients(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return clientService.listMyClients(currentTenantUser.getTenantId(), currentTenantUser.getUserId());
    }

    @GetMapping("/clients/{clientId}")
    public ClientResponse getClient(@AuthenticationPrincipal TenantUser currentTenantUser,
                                    @PathVariable UUID clientId) {
        visibility.require(currentTenantUser, com.fms.hr_crm.tenant.timeline.RecordType.CLIENT, clientId);
        return clientService.getClient(currentTenantUser.getTenantId(), clientId);
    }

    @PostMapping("/clients")
    public ResponseEntity<ClientResponse> createClient(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                       @Valid @RequestBody CreateClientRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(clientService.createClient(currentTenantUser.getTenantId(), currentTenantUser.getUserId(), request));
    }

    // ── Properties ─────────────────────────────────────────────────────────────

    @GetMapping("/properties")
    public List<PropertyResponse> listProperties(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return propertyService.listMyProperties(currentTenantUser.getTenantId(), currentTenantUser.getUserId());
    }

    @GetMapping("/properties/{propertyId}")
    public PropertyResponse getProperty(@AuthenticationPrincipal TenantUser currentTenantUser,
                                        @PathVariable UUID propertyId) {
        visibility.require(currentTenantUser, com.fms.hr_crm.tenant.timeline.RecordType.PROPERTY, propertyId);
        return propertyService.getProperty(currentTenantUser.getTenantId(), propertyId);
    }

    @PostMapping("/properties")
    public ResponseEntity<PropertyResponse> createProperty(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                           @Valid @RequestBody CreatePropertyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(propertyService.createProperty(currentTenantUser.getTenantId(), currentTenantUser.getUserId(), request));
    }

    @PutMapping("/properties/{propertyId}")
    public PropertyResponse updateProperty(@AuthenticationPrincipal TenantUser currentTenantUser,
                                           @PathVariable UUID propertyId,
                                           @RequestBody UpdatePropertyRequest request) {
        return propertyService.updateProperty(currentTenantUser.getTenantId(), propertyId, request);
    }

    // ── Appointments ───────────────────────────────────────────────────────────

    @GetMapping("/appointments")
    public List<AppointmentResponse> listAppointments(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return appointmentService.listMyAppointments(currentTenantUser.getTenantId(), currentTenantUser.getUserId());
    }

    @PostMapping("/appointments")
    public ResponseEntity<AppointmentResponse> createAppointment(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                                  @Valid @RequestBody CreateAppointmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(appointmentService.createAppointment(currentTenantUser.getTenantId(), currentTenantUser.getUserId(), request));
    }

    @PatchMapping("/appointments/{appointmentId}/status")
    public AppointmentResponse updateAppointmentStatus(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                       @PathVariable UUID appointmentId,
                                                       @RequestParam AppointmentStatus status) {
        return appointmentService.updateStatus(currentTenantUser.getTenantId(), appointmentId, status);
    }

    // ── Notes ──────────────────────────────────────────────────────────────────

    @GetMapping("/notes")
    public List<NoteResponse> listNotes(@AuthenticationPrincipal TenantUser currentTenantUser,
                                        @RequestParam String entityType,
                                        @RequestParam UUID entityId) {
        return noteService.listNotes(currentTenantUser, entityType, entityId);
    }

    @PostMapping("/notes")
    public ResponseEntity<NoteResponse> createNote(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                   @Valid @RequestBody CreateNoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(noteService.createNote(currentTenantUser, request));
    }

    @DeleteMapping("/notes/{noteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteNote(@AuthenticationPrincipal TenantUser currentTenantUser,
                           @PathVariable UUID noteId) {
        noteService.deleteNote(currentTenantUser, noteId);
    }

    // ── Tasks ──────────────────────────────────────────────────────────────────

    @GetMapping("/tasks")
    public List<TaskResponse> listTasks(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return taskService.listMyTasks(currentTenantUser.getTenantId(), currentTenantUser.getUserId());
    }

    @GetMapping("/tasks/{taskId}")
    public TaskResponse getTask(@AuthenticationPrincipal TenantUser currentTenantUser,
                                @PathVariable UUID taskId) {
        return taskService.getTask(currentTenantUser.getTenantId(), taskId);
    }

    @PostMapping("/tasks")
    public ResponseEntity<TaskResponse> createTask(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                   @Valid @RequestBody CreateTaskRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taskService.createTask(currentTenantUser.getTenantId(), currentTenantUser.getUserId(), request));
    }

    @PutMapping("/tasks/{taskId}")
    public TaskResponse updateTask(@AuthenticationPrincipal TenantUser currentTenantUser,
                                   @PathVariable UUID taskId,
                                   @RequestBody UpdateTaskRequest request) {
        return taskService.updateTask(currentTenantUser.getTenantId(), taskId, request);
    }

    // ── Deals ──────────────────────────────────────────────────────────────────

    @GetMapping("/deals")
    public List<DealResponse> listDeals(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return dealService.listMyDeals(currentTenantUser.getTenantId(), currentTenantUser.getUserId());
    }

    @GetMapping("/deals/{dealId}")
    public DealResponse getDeal(@AuthenticationPrincipal TenantUser currentTenantUser,
                                @PathVariable UUID dealId) {
        return dealService.getDeal(currentTenantUser.getTenantId(), dealId);
    }

    @PostMapping("/deals")
    public ResponseEntity<DealResponse> createDeal(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                   @Valid @RequestBody CreateDealRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(dealService.createDeal(currentTenantUser.getTenantId(), currentTenantUser.getUserId(), request));
    }

    @PutMapping("/deals/{dealId}")
    public DealResponse updateDeal(@AuthenticationPrincipal TenantUser currentTenantUser,
                                   @PathVariable UUID dealId,
                                   @RequestBody UpdateDealRequest request) {
        return dealService.updateDeal(currentTenantUser.getTenantId(), dealId, request);
    }
}
