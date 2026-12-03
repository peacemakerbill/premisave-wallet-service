package com.premisave.wallet.gateway;

import com.premisave.wallet.entity.Deposit;
import com.premisave.wallet.entity.Disbursement;
import com.premisave.wallet.entity.Wallet;
import com.premisave.wallet.service.EmailService;
import com.premisave.wallet.util.EmailLayout;
import com.premisave.wallet.util.EmailLayout.Tone;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Works out who to email when a gateway is switched off or on, builds the notices and hands them to the mail sender. A
 * notice never blocks the switch: sending runs in the background and a failure is only logged.
 */
@Component
public class GatewayNotifier {

    private static final Logger log = LoggerFactory.getLogger(GatewayNotifier.class);
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm 'UTC'", Locale.ENGLISH).withZone(ZoneOffset.UTC);

    private final MongoTemplate mongo;
    private final EmailService email;

    /** How far back "people who used the gateway lately" looks. */
    @Value("${gateway.notice.recent-days:90}")
    private int recentDays;

    /** Staff addresses that are always told about a switch, separated by commas. */
    @Value("${gateway.staff-emails:}")
    private String staffEmails;

    public GatewayNotifier(MongoTemplate mongo, EmailService email) {
        this.mongo = mongo;
        this.email = email;
    }

    public int recentDays() {
        return recentDays;
    }

    public boolean staffAddressesConfigured() {
        return !configuredStaff().isEmpty();
    }

    /** The addresses a notice would go to. For RECENT these are the people who deposited or withdrew through the gateway lately. */
    public List<String> audience(Gateway gateway, String scope) {
        if (scope == null || GatewayState.NOTICE_NONE.equals(scope)) {
            return List.of();
        }
        Set<String> found = new TreeSet<>();
        try {
            if (GatewayState.NOTICE_ALL.equals(scope)) {
                collect(found, mongo.findDistinct(new Query(), "accountNumber", Wallet.class, String.class));
            } else {
                LocalDateTime since = LocalDateTime.now().minusDays(Math.max(1, recentDays));
                Set<String> userIds = new HashSet<>();
                for (Class<?> type : List.of(Deposit.class, Disbursement.class)) {
                    Query q = new Query(Criteria.where("provider").in(gateway.providerNames()).and("createdAt").gte(since));
                    userIds.addAll(mongo.findDistinct(q, "userId", type, String.class));
                }
                if (!userIds.isEmpty()) {
                    collect(found, mongo.findDistinct(new Query(Criteria.where("userId").in(userIds)), "accountNumber", Wallet.class, String.class));
                }
            }
        } catch (RuntimeException e) {
            log.warn("The people to tell about {} could not be listed: {}", gateway, e.getMessage());
        }
        return new ArrayList<>(found);
    }

    private static void collect(Set<String> into, List<String> addresses) {
        for (String a : addresses) {
            if (a != null && a.contains("@") && !a.isBlank()) {
                into.add(a.trim().toLowerCase(Locale.ROOT));
            }
        }
    }

    /** Emails customers that the gateway is off. Returns how many were sent to. */
    public int customersClosed(Gateway gateway, GatewayState state, List<String> alternatives) {
        List<String> to = audience(gateway, state.getNotifyCustomers());
        if (to.isEmpty()) {
            return 0;
        }
        List<String> lines = new ArrayList<>();
        lines.add("Nothing in your wallet has changed, and your balance is safe.");
        lines.add("Payments that are already on their way are still credited as normal.");
        if (!alternatives.isEmpty()) {
            lines.add("In the meantime you can use " + String.join(", ", alternatives) + ".");
        }
        String body = EmailLayout.pill(Tone.WARNING, "Unavailable")
                + EmailLayout.heading(gateway.label() + " is unavailable right now")
                + EmailLayout.paragraph(customerText(gateway, state))
                + EmailLayout.details(
                        "Affected", affected(state),
                        "Reason", reasonLabel(state.getReasonKind()),
                        "Expected back", state.getReopenAt() == null ? null : WHEN.format(state.getReopenAt()))
                + EmailLayout.note(Tone.INFO, "What this means for you", lines)
                + EmailLayout.small("We will do our best to bring it back quickly. You can see the current state of every payment method in the Wallet section of the app.");
        email.sendNotice(to, gateway.label() + " is unavailable right now", customerText(gateway, state), body);
        return to.size();
    }

    /** Emails customers that the gateway works again. [before] is how it was switched off. */
    public int customersReopened(Gateway gateway, GatewayState before) {
        List<String> to = audience(gateway, before.getNotifyCustomers());
        if (to.isEmpty()) {
            return 0;
        }
        String text = gateway.label() + " is working again. You can use it for " + affected(before) + " as before.";
        String body = EmailLayout.pill(Tone.SUCCESS, "Available")
                + EmailLayout.heading(gateway.label() + " is back")
                + EmailLayout.paragraph(text)
                + EmailLayout.small("Thank you for your patience.");
        email.sendNotice(to, gateway.label() + " is back", text, body);
        return to.size();
    }

    /** Emails staff about a switch: the configured addresses and the person who made it. */
    public int staff(Gateway gateway, GatewayState state, boolean switchedOff, String actor, int customersNotified) {
        Set<String> to = new TreeSet<>(configuredStaff());
        if (actor != null && actor.contains("@")) {
            to.add(actor.trim().toLowerCase(Locale.ROOT));
        }
        if (to.isEmpty()) {
            return 0;
        }
        String title = gateway.label() + (switchedOff ? " was switched off" : " was switched on");
        String body = EmailLayout.pill(switchedOff ? Tone.WARNING : Tone.SUCCESS, switchedOff ? "Off" : "On")
                + EmailLayout.heading(title)
                + EmailLayout.details(
                        "Gateway", gateway.label(),
                        "Affected", switchedOff ? affected(state) : null,
                        "Switched by", actor == null || actor.isBlank() ? "system" : actor,
                        "Reason", switchedOff ? reasonLabel(state.getReasonKind()) : null,
                        "Customer message", switchedOff ? state.getMessage() : null,
                        "Reopens", switchedOff && state.getReopenAt() != null ? WHEN.format(state.getReopenAt()) : null,
                        "Customers emailed", String.valueOf(customersNotified))
                + EmailLayout.small("Staff can change this in the Premisave app under Finance, Payment methods.");
        email.sendNotice(new ArrayList<>(to), "Staff notice: " + title, title, body);
        return to.size();
    }

    private List<String> configuredStaff() {
        List<String> out = new ArrayList<>();
        if (staffEmails != null) {
            for (String part : staffEmails.split(",")) {
                String t = part.trim();
                if (t.contains("@")) {
                    out.add(t.toLowerCase(Locale.ROOT));
                }
            }
        }
        return out;
    }

    private static String customerText(Gateway gateway, GatewayState state) {
        String m = state.getMessage();
        if (m != null && !m.isBlank()) {
            return m.trim();
        }
        return "We are not taking " + affected(state) + " through " + gateway.label() + " for the moment.";
    }

    /** "deposits and withdrawals", "deposits" or "withdrawals", for whatever is switched off in [state]. */
    static String affected(GatewayState state) {
        if (!state.isDepositsOpen() && !state.isWithdrawalsOpen()) {
            return "deposits and withdrawals";
        }
        return state.isDepositsOpen() ? "withdrawals" : "deposits";
    }

    static String reasonLabel(String kind) {
        if (kind == null) {
            return "Temporarily unavailable";
        }
        return switch (kind) {
            case "OUTAGE" -> "Provider outage";
            case "MAINTENANCE" -> "Scheduled maintenance";
            case "SLOW" -> "Delays at the provider";
            case "SECURITY" -> "Security check";
            default -> "Temporarily unavailable";
        };
    }
}
