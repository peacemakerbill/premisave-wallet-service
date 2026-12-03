package com.premisave.wallet.gateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Holds the on and off state of every payment gateway and decides whether a deposit or withdrawal may use one. A gateway
 * nobody touched is open. Customers see the state through {@link #publicView()}; administrators and finance change it
 * through {@link #update}, which also sends the notices they asked for and keeps a history.
 *
 * Only new deposits and withdrawals are stopped. A deposit that was paid at the provider and is being confirmed, and every
 * provider callback, still go through, so nobody's money is left unrecorded.
 */
@Service
public class GatewayService {

    private static final Logger log = LoggerFactory.getLogger(GatewayService.class);

    public static final int MAX_MESSAGE = 300;
    private static final Set<String> REASONS = Set.of("OUTAGE", "MAINTENANCE", "SLOW", "SECURITY", "OTHER");
    private static final Set<String> SCOPES = Set.of(GatewayState.NOTICE_NONE, GatewayState.NOTICE_RECENT, GatewayState.NOTICE_ALL);
    private static final String SYSTEM = "system";

    /** What a staff member sends. Null leaves a field as it is. */
    public record Change(Boolean depositsOpen, Boolean withdrawalsOpen, String reasonKind, String message, Instant reopenAt,
                         String notifyCustomers, Boolean notifyOnReopen, Boolean alertStaff, Boolean sendNotice) { }

    private final GatewayStateRepository states;
    private final GatewayEventRepository events;
    private final GatewayNotifier notifier;

    public GatewayService(GatewayStateRepository states, GatewayEventRepository events, GatewayNotifier notifier) {
        this.states = states;
        this.events = events;
        this.notifier = notifier;
    }

    // ------------------------------------------------------------------------------------------------- checking

    /** Throws {@link GatewayUnavailableException} when the provider's gateway is off for this direction. Does nothing for an unknown provider. */
    public void requireOpen(String provider, GatewayDirection direction) {
        Optional<Gateway> found = Gateway.forProvider(provider);
        if (found.isEmpty()) {
            return;
        }
        Gateway gateway = found.get();
        GatewayState state;
        try {
            state = states.findById(gateway.name()).orElse(null);
        } catch (RuntimeException e) {
            // The wallet cannot do anything without its database, so a failed read is not a reason to refuse here.
            log.warn("The state of {} could not be read, treating it as open: {}", gateway, e.getMessage());
            return;
        }
        if (state == null || state.open(direction)) {
            return;
        }
        String base = gateway.label() + " " + direction.label().toLowerCase() + " are unavailable right now.";
        String extra = state.getMessage() == null || state.getMessage().isBlank() ? "" : " " + state.getMessage().trim();
        throw new GatewayUnavailableException(gateway, direction, base + extra, state.getReasonKind(), state.getReopenAt(),
                alternatives(direction, gateway));
    }

    /** The other gateways that still take this direction. */
    public List<Gateway> alternatives(GatewayDirection direction, Gateway except) {
        List<Gateway> open = new ArrayList<>();
        for (Gateway g : Gateway.values()) {
            if (g == except) {
                continue;
            }
            GatewayState s = states.findById(g.name()).orElse(null);
            if (s == null || s.open(direction)) {
                open.add(g);
            }
        }
        return open;
    }

    // ------------------------------------------------------------------------------------------------- views

    /** What customers need: is it available, why not, when is it back, what else works. Nothing about who switched it. */
    public List<Map<String, Object>> publicView() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Gateway g : Gateway.values()) {
            GatewayState s = states.findById(g.name()).orElse(null);
            boolean deposits = s == null || s.isDepositsOpen();
            boolean withdrawals = s == null || s.isWithdrawalsOpen();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", g.name());
            m.put("label", g.label());
            m.put("depositsOpen", deposits);
            m.put("withdrawalsOpen", withdrawals);
            m.put("available", deposits && withdrawals);
            if (s != null && (!deposits || !withdrawals)) {
                m.put("reasonKind", s.getReasonKind());
                m.put("reasonLabel", GatewayNotifier.reasonLabel(s.getReasonKind()));
                m.put("message", s.getMessage());
                m.put("reopenAt", s.getReopenAt() == null ? null : s.getReopenAt().toString());
                m.put("since", s.getClosedAt() == null ? null : s.getClosedAt().toString());
                m.put("depositAlternatives", codes(alternatives(GatewayDirection.DEPOSIT, g)));
                m.put("withdrawalAlternatives", codes(alternatives(GatewayDirection.WITHDRAWAL, g)));
            }
            out.add(m);
        }
        return out;
    }

    /** Everything staff see, one entry per gateway. */
    public List<Map<String, Object>> adminView() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Gateway g : Gateway.values()) {
            out.add(describe(g, states.findById(g.name()).orElse(null)));
        }
        return out;
    }

    private Map<String, Object> describe(Gateway g, GatewayState s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", g.name());
        m.put("label", g.label());
        m.put("depositsOpen", s == null || s.isDepositsOpen());
        m.put("withdrawalsOpen", s == null || s.isWithdrawalsOpen());
        m.put("reasonKind", s == null ? null : s.getReasonKind());
        m.put("message", s == null ? null : s.getMessage());
        m.put("reopenAt", s == null || s.getReopenAt() == null ? null : s.getReopenAt().toString());
        m.put("notifyCustomers", s == null ? GatewayState.NOTICE_NONE : s.getNotifyCustomers());
        m.put("notifyOnReopen", s != null && s.isNotifyOnReopen());
        m.put("alertStaff", s == null || s.isAlertStaff());
        m.put("closedAt", s == null || s.getClosedAt() == null ? null : s.getClosedAt().toString());
        m.put("closedBy", s == null ? null : s.getClosedBy());
        m.put("updatedAt", s == null || s.getUpdatedAt() == null ? null : s.getUpdatedAt().toString());
        m.put("updatedBy", s == null ? null : s.getUpdatedBy());
        m.put("lastNoticeAt", s == null || s.getLastNoticeAt() == null ? null : s.getLastNoticeAt().toString());
        m.put("lastNoticeCount", s == null ? 0 : s.getLastNoticeCount());
        return m;
    }

    public List<Map<String, Object>> history(String gatewayCode, int limit) {
        int size = Math.max(1, Math.min(limit, 200));
        List<GatewayEvent> found = Gateway.forCode(gatewayCode).isPresent()
                ? events.findByGatewayOrderByAtDesc(Gateway.forCode(gatewayCode).get().name(), PageRequest.of(0, size))
                : events.findAllByOrderByAtDesc(PageRequest.of(0, size));
        List<Map<String, Object>> out = new ArrayList<>();
        for (GatewayEvent e : found) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.getId());
            m.put("gateway", e.getGateway());
            m.put("action", e.getAction());
            m.put("depositsOpen", e.isDepositsOpen());
            m.put("withdrawalsOpen", e.isWithdrawalsOpen());
            m.put("reasonKind", e.getReasonKind());
            m.put("message", e.getMessage());
            m.put("reopenAt", e.getReopenAt() == null ? null : e.getReopenAt().toString());
            m.put("actor", e.getActor());
            m.put("at", e.getAt() == null ? null : e.getAt().toString());
            m.put("notified", e.getNotified());
            m.put("noticeKind", e.getNoticeKind());
            out.add(m);
        }
        return out;
    }

    /** How many people a notice to this audience would reach right now, so staff can see it before they choose. */
    public int audienceSize(Gateway gateway, String scope) {
        return notifier.audience(gateway, scope).size();
    }

    public int recentDays() {
        return notifier.recentDays();
    }

    public boolean staffAddressesConfigured() {
        return notifier.staffAddressesConfigured();
    }

    // ------------------------------------------------------------------------------------------------- changing

    /**
     * Saves what staff chose for a gateway, then sends the notices that were asked for. A customer notice about a switch off
     * goes out only when {@code sendNotice} is true, so changing the wording of a message later does not email people again.
     * The notice about the gateway being back goes to the same people when {@code notifyOnReopen} was on.
     */
    public Map<String, Object> update(Gateway gateway, Change c, String actor) {
        if (c.depositsOpen() == null || c.withdrawalsOpen() == null) {
            throw new IllegalArgumentException("Say whether deposits and withdrawals are on.");
        }
        String message = c.message() == null ? null : c.message().trim();
        if (message != null && message.length() > MAX_MESSAGE) {
            throw new IllegalArgumentException("The message for customers can be at most " + MAX_MESSAGE + " characters.");
        }
        String reason = c.reasonKind() == null || c.reasonKind().isBlank() ? null : c.reasonKind().trim().toUpperCase();
        if (reason != null && !REASONS.contains(reason)) {
            throw new IllegalArgumentException("The reason must be one of " + String.join(", ", REASONS) + ".");
        }
        String scope = c.notifyCustomers() == null || c.notifyCustomers().isBlank() ? GatewayState.NOTICE_NONE : c.notifyCustomers().trim().toUpperCase();
        if (!SCOPES.contains(scope)) {
            throw new IllegalArgumentException("Choose who to email: none, recent users or everyone.");
        }
        boolean closing = !c.depositsOpen() || !c.withdrawalsOpen();
        Instant reopenAt = closing ? c.reopenAt() : null;
        Instant now = Instant.now();
        if (reopenAt != null && !reopenAt.isAfter(now) && !SYSTEM.equals(actor)) {
            throw new IllegalArgumentException("The time to switch it back on must be in the future.");
        }

        GatewayState before = states.findById(gateway.name()).orElseGet(() -> fresh(gateway));
        boolean wasClosed = before.closed();
        boolean grewClosed = (before.isDepositsOpen() && !c.depositsOpen()) || (before.isWithdrawalsOpen() && !c.withdrawalsOpen());
        GatewayState snapshot = copy(before);

        GatewayState s = before;
        s.setId(gateway.name());
        s.setDepositsOpen(c.depositsOpen());
        s.setWithdrawalsOpen(c.withdrawalsOpen());
        s.setUpdatedAt(now);
        s.setUpdatedBy(actor);
        s.setAlertStaff(c.alertStaff() == null ? s.isAlertStaff() : c.alertStaff());
        if (closing) {
            s.setReasonKind(reason == null ? "OTHER" : reason);
            s.setMessage(message == null || message.isBlank() ? null : message);
            s.setReopenAt(reopenAt);
            s.setNotifyCustomers(scope);
            s.setNotifyOnReopen(c.notifyOnReopen() != null && c.notifyOnReopen());
            if (!wasClosed) {
                s.setClosedAt(now);
                s.setClosedBy(actor);
            }
        } else {
            s.setReasonKind(null);
            s.setMessage(null);
            s.setReopenAt(null);
            s.setNotifyCustomers(GatewayState.NOTICE_NONE);
            s.setNotifyOnReopen(false);
            s.setClosedAt(null);
            s.setClosedBy(null);
        }

        int customers = 0;
        String noticeKind = null;
        if (closing && grewClosed && Boolean.TRUE.equals(c.sendNotice()) && !GatewayState.NOTICE_NONE.equals(scope)) {
            customers = notifier.customersClosed(gateway, s, labels(alternatives(firstClosed(s), gateway)));
            noticeKind = "CLOSED";
        } else if (!closing && wasClosed && snapshot.isNotifyOnReopen() && !GatewayState.NOTICE_NONE.equals(snapshot.getNotifyCustomers())) {
            customers = notifier.customersReopened(gateway, snapshot);
            noticeKind = "REOPENED";
        }
        if (noticeKind != null) {
            s.setLastNoticeAt(now);
            s.setLastNoticeCount(customers);
        }
        states.save(s);

        boolean staffTold = false;
        if (s.isAlertStaff() && ((closing && grewClosed) || (!closing && wasClosed))) {
            staffTold = notifier.staff(gateway, closing ? s : snapshot, closing, actor, customers) > 0;
        }

        String action;
        if (!wasClosed && closing) {
            action = "SWITCHED_OFF";
        } else if (wasClosed && !closing) {
            action = SYSTEM.equals(actor) ? "AUTO_SWITCHED_ON" : "SWITCHED_ON";
        } else {
            action = "CHANGED";
        }
        if (wasClosed || closing) {
            record(gateway, action, s, actor, now, customers, noticeKind);
        }
        log.info("Gateway {} {} by {}: deposits={}, withdrawals={}, customersEmailed={}, staffEmailed={}", gateway, action, actor,
                s.isDepositsOpen(), s.isWithdrawalsOpen(), customers, staffTold);
        return describe(gateway, s);
    }

    /** Sends the customer notice again for a gateway that is still off, to the audience chosen when it was switched off. */
    public Map<String, Object> resendNotice(Gateway gateway, String actor) {
        GatewayState s = states.findById(gateway.name()).orElse(null);
        if (s == null || !s.closed()) {
            throw new IllegalArgumentException(gateway.label() + " is on, so there is nothing to tell people.");
        }
        if (GatewayState.NOTICE_NONE.equals(s.getNotifyCustomers())) {
            throw new IllegalArgumentException("Choose who to email first, then save.");
        }
        int sent = notifier.customersClosed(gateway, s, labels(alternatives(firstClosed(s), gateway)));
        Instant now = Instant.now();
        s.setLastNoticeAt(now);
        s.setLastNoticeCount(sent);
        states.save(s);
        record(gateway, "NOTICE_SENT", s, actor, now, sent, "CLOSED");
        return describe(gateway, s);
    }

    /** Switches gateways back on when the time staff set has passed. */
    @Scheduled(fixedDelayString = "${gateway.auto-reopen-check-ms:60000}", initialDelayString = "${gateway.auto-reopen-check-ms:60000}")
    void reopenDueGateways() {
        try {
            for (GatewayState s : states.findByReopenAtBefore(Instant.now())) {
                Optional<Gateway> gateway = Gateway.forCode(s.getId());
                if (gateway.isEmpty() || !s.closed()) {
                    continue;
                }
                update(gateway.get(), new Change(true, true, null, null, null, GatewayState.NOTICE_NONE, false, null, false), SYSTEM);
            }
        } catch (RuntimeException e) {
            log.warn("Gateways due to reopen could not be switched on: {}", e.getMessage());
        }
    }

    // ------------------------------------------------------------------------------------------------- helpers

    private void record(Gateway gateway, String action, GatewayState s, String actor, Instant at, int notified, String noticeKind) {
        GatewayEvent e = new GatewayEvent();
        e.setGateway(gateway.name());
        e.setAction(action);
        e.setDepositsOpen(s.isDepositsOpen());
        e.setWithdrawalsOpen(s.isWithdrawalsOpen());
        e.setReasonKind(s.getReasonKind());
        e.setMessage(s.getMessage());
        e.setReopenAt(s.getReopenAt());
        e.setActor(actor);
        e.setAt(at);
        e.setNotified(notified);
        e.setNoticeKind(noticeKind);
        events.save(e);
    }

    private static GatewayState fresh(Gateway gateway) {
        GatewayState s = new GatewayState();
        s.setId(gateway.name());
        return s;
    }

    private static GatewayState copy(GatewayState s) {
        GatewayState c = new GatewayState();
        c.setId(s.getId());
        c.setDepositsOpen(s.isDepositsOpen());
        c.setWithdrawalsOpen(s.isWithdrawalsOpen());
        c.setReasonKind(s.getReasonKind());
        c.setMessage(s.getMessage());
        c.setReopenAt(s.getReopenAt());
        c.setNotifyCustomers(s.getNotifyCustomers());
        c.setNotifyOnReopen(s.isNotifyOnReopen());
        c.setAlertStaff(s.isAlertStaff());
        return c;
    }

    /** The direction to suggest other gateways for: deposits when they are off, otherwise withdrawals. */
    private static GatewayDirection firstClosed(GatewayState s) {
        return s.isDepositsOpen() ? GatewayDirection.WITHDRAWAL : GatewayDirection.DEPOSIT;
    }

    private static List<String> codes(List<Gateway> list) {
        List<String> out = new ArrayList<>();
        for (Gateway g : list) {
            out.add(g.name());
        }
        return out;
    }

    private static List<String> labels(List<Gateway> list) {
        List<String> out = new ArrayList<>();
        for (Gateway g : list) {
            out.add(g.label());
        }
        return out;
    }
}
