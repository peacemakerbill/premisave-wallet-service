package com.premisave.wallet.config;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Which deployment this is: development, sandbox, staging or production. It is read from premisave.environment
 * (the APP_ENV variable, or the setting an administrator saved), and read again on every call, so a change applies at once.
 *
 * Tools that only make sense for testing, such as the C2B payment simulator, are allowed in every environment except
 * production. When APP_ENV is not set, the M-Pesa environment decides: a sandbox Daraja means a test deployment, and
 * anything else is treated as production, so the safe answer is the default.
 */
@Component
public class PlatformEnvironment {

    private static final Set<String> TEST_ENVIRONMENTS =
            Set.of("development", "dev", "local", "test", "sandbox", "staging", "stage", "uat");

    private final Environment environment;
    private final MpesaConfig mpesa;

    public PlatformEnvironment(Environment environment, MpesaConfig mpesa) {
        this.environment = environment;
        this.mpesa = mpesa;
    }

    /** The lower case name of this deployment. */
    public String name() {
        String configured = environment.getProperty("premisave.environment");
        if (configured != null && !configured.isBlank()) {
            return configured.trim().toLowerCase(Locale.ROOT);
        }
        return "sandbox".equalsIgnoreCase(mpesa.getEnvironment()) ? "sandbox" : "production";
    }

    public boolean isProduction() {
        return !TEST_ENVIRONMENTS.contains(name());
    }

    /**
     * The C2B simulator needs both a test deployment and the Safaricom sandbox, because Safaricom only offers the
     * simulate call there. Production, or a production Daraja, switches it off.
     */
    public boolean c2bSimulatorAllowed() {
        return !isProduction() && "sandbox".equalsIgnoreCase(mpesa.getEnvironment());
    }

    /**
     * The local simulation runs this service's own C2B validation and confirmation on a made up payment and calls nobody, so
     * it needs only a deployment that is not production.
     */
    public boolean localSimulationAllowed() {
        return !isProduction();
    }

    public String localSimulationBlockedReason() {
        return localSimulationAllowed() ? ""
                : "Simulation is only available in development, sandbox and staging deployments. This is the " + name()
                + " deployment. Set APP_ENV to development to allow it on a test machine.";
    }

    /** Why the simulator is off, in words for the person who pressed the button. Empty while it is allowed. */
    public String c2bSimulatorBlockedReason() {
        if (c2bSimulatorAllowed()) {
            return "";
        }
        if (isProduction()) {
            return "The C2B simulator is only available in the sandbox and staging environments. "
                    + "This is the " + name() + " environment.";
        }
        return "The C2B simulator only works against the Safaricom sandbox, and M-Pesa is set to "
                + mpesa.getEnvironment() + ".";
    }

    public Map<String, Object> describe() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("environment", name());
        m.put("production", isProduction());
        m.put("mpesaEnvironment", mpesa.getEnvironment());
        m.put("c2bSimulatorAllowed", c2bSimulatorAllowed());
        m.put("c2bSimulatorBlockedReason", c2bSimulatorBlockedReason());
        m.put("localSimulationAllowed", localSimulationAllowed());
        m.put("localSimulationBlockedReason", localSimulationBlockedReason());
        return m;
    }
}
