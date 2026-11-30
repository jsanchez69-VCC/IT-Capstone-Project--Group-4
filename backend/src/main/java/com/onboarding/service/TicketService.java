package com.onboarding.service;

import com.onboarding.dto.CreateTicketRequest;
import com.onboarding.dto.UpdateTicketRequest;
import com.onboarding.model.*;
import com.onboarding.repository.EmployeeRepository;
import com.onboarding.repository.TicketRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class TicketService {

    private final TicketRepository ticketRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeService employeeService;
    private final ActivityLogService activityLog;
    private final NotificationService notifications;

    public TicketService(TicketRepository ticketRepository,
                         EmployeeRepository employeeRepository,
                         EmployeeService employeeService,
                         ActivityLogService activityLog,
                         NotificationService notifications) {
        this.ticketRepository = ticketRepository;
        this.employeeRepository = employeeRepository;
        this.employeeService = employeeService;
        this.activityLog = activityLog;
        this.notifications = notifications;
    }

    // username is the logged-in user (null when the rules are switched off for testing).
    // The ticket goes to the IT queue, and "createdBy" is filled in from employeeId if it is sent,
    // otherwise from the employee record linked to the logged-in account.
    // employeeId is only honoured for staff; employees always submit as themselves
    public Ticket createTicket(CreateTicketRequest request, String username, Role role) {
        Ticket ticket = new Ticket();
        ticket.setTitle(request.getTitle());
        ticket.setDescription(request.getDescription());
        ticket.setCategory(request.getCategory());
        ticket.setSubmittedBy(username);
        ticket.setQueue("IT");
        if (request.getPriority() != null) {
            ticket.setPriority(request.getPriority());
        }
        if (request.getEmployeeId() != null && role != Role.EMPLOYEE) {
            Employee employee = employeeRepository.findById(request.getEmployeeId())
                    .orElseThrow(() -> new IllegalArgumentException("Employee not found: " + request.getEmployeeId()));
            ticket.setCreatedBy(employee);
        } else {
            Optional<Employee> linked = employeeService.findForUsername(username);
            linked.ifPresent(ticket::setCreatedBy);
        }
        Ticket saved = ticketRepository.save(ticket);
        activityLog.log("Submitted ticket \"" + saved.getTitle() + "\"", "TICKET", saved.getId());
        notifications.notifyRole(Role.IT, "New ticket (" + saved.getPriority() + "): " + saved.getTitle(),
                "TICKET", saved.getId());
        return saved;
    }

    // Optional filters: status, and search text matched against title, description and category
    public List<Ticket> getTickets(TicketStatus status, String search) {
        String text = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<Ticket> tickets = status == null ? ticketRepository.findAll() : ticketRepository.findByStatus(status);
        if (text.isEmpty()) {
            return tickets;
        }
        return tickets.stream()
                .filter(t -> contains(t.getTitle(), text) || contains(t.getDescription(), text) || contains(t.getCategory(), text))
                .toList();
    }

    private static boolean contains(String value, String lowerCaseText) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerCaseText);
    }

    public Ticket getTicketById(Long id) {
        return ticketRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Ticket not found: " + id));
    }

    public List<Ticket> getTicketsForEmployee(Long employeeId) {
        return ticketRepository.findByCreatedById(employeeId);
    }

    // The tickets a logged-in user submitted (by username, plus those linked to their employee record)
    public List<Ticket> getTicketsForUser(String username) {
        Map<Long, Ticket> found = new LinkedHashMap<>();
        for (Ticket t : ticketRepository.findBySubmittedBy(username)) {
            found.put(t.getId(), t);
        }
        employeeService.findForUsername(username).ifPresent(employee -> {
            for (Ticket t : ticketRepository.findByCreatedById(employee.getId())) {
                found.putIfAbsent(t.getId(), t);
            }
        });
        return List.copyOf(found.values());
    }

    public Ticket updateTicket(Long id, UpdateTicketRequest request) {
        Ticket ticket = getTicketById(id);

        if (request.getPriority() != null) {
            ticket.setPriority(request.getPriority());
        }
        if (request.getAssignedTo() != null) {
            ticket.setAssignedTo(request.getAssignedTo());
        }
        if (request.getQueue() != null && !request.getQueue().isBlank()) {
            ticket.setQueue(request.getQueue().trim());
        }
        if (request.getStatus() != null) {
            ticket.setStatus(request.getStatus());
            boolean finished = request.getStatus() == TicketStatus.RESOLVED
                    || request.getStatus() == TicketStatus.CLOSED;
            if (finished && ticket.getResolvedDate() == null) {
                ticket.setResolvedDate(LocalDateTime.now());
            } else if (!finished) {
                ticket.setResolvedDate(null); // reopened
            }
        }
        Ticket saved = ticketRepository.save(ticket);
        activityLog.log("Updated ticket #" + saved.getId() + " (status " + saved.getStatus() + ", queue " + saved.getQueue() + ")",
                "TICKET", saved.getId());
        return saved;
    }
}
