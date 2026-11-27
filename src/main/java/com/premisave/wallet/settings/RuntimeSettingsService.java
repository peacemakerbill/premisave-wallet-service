package com.premisave.wallet.settings;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Settings an administrator can change from the app. The value in the database wins, and Reset goes back to .env.
 *
 * Saved values sit first in the Environment, so every property read sees them. A configuration class bound with
 * @ConfigurationProperties picks a change up at once when Spring Cloud is on the classpath, and every other value
 * (@Value fields) after a restart. Feature switches are read on every request, so they apply at once.
 */
@Service
public class RuntimeSettingsService {

    private static final Logger log = LoggerFactory.getLogger(RuntimeSettingsService.class);

    private final RuntimeSettingRepository repository;
    private final SettingsCatalog catalog;
    private final ConfigurableEnvironment environment;
    private final ApplicationEventPublisher publisher;
    private final ApplicationContext context;

    /** The values first in the Environment. Shared with the boot listener, which filled it before the context started. */
    private final Map<String, Object> live;
    private final Map<String, RuntimeSetting> saved = new ConcurrentHashMap<>();
    private final Set<String> pendingRestart = ConcurrentHashMap.newKeySet();
    private volatile Instant startedAt = Instant.now();

    @SuppressWarnings("unchecked")
    public RuntimeSettingsService(RuntimeSettingRepository repository, SettingsCatalog catalog,
                                  ConfigurableEnvironment environment, ApplicationEventPublisher publisher,
                                  ApplicationContext context) {
        this.repository = repository;
        this.catalog = catalog;
        this.environment = environment;
        this.publisher = publisher;
        this.context = context;
        PropertySource<?> existing = environment.getPropertySources().get(RuntimeSettingsBootListener.SOURCE_NAME);
        if (existing != null && existing.getSource() instanceof Map<?, ?> map) {
            this.live = (Map<String, Object>) map;
        } else {
            this.live = new ConcurrentHashMap<>();
            environment.getPropertySources().addFirst(new MapPropertySource(RuntimeSettingsBootListener.SOURCE_NAME, live));
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    void onReady() {
        startedAt = Instant.now();
        try {
            for (RuntimeSetting s : repository.findAll()) {
                if (catalog.find(s.getKey()).isEmpty()) {
                    continue;
                }
                saved.put(s.getKey(), s);
                live.putIfAbsent(s.getKey(), s.getValue());
            }
        } catch (RuntimeException e) {
            log.warn("Saved settings could not be listed: {}", e.getClass().getSimpleName());
        }
    }

    // ------------------------------------------------------------------------------------------------- reading

    /** True unless the feature is switched off, so a feature nobody touched is on. */
    public boolean enabled(String feature) {
        String v = environment.getProperty(feature);
        if (v == null || v.isBlank()) {
            return true;
        }
        String t = v.trim().toLowerCase(Locale.ROOT);
        return !(t.equals("false") || t.equals("off") || t.equals("no") || t.equals("0"));
    }

    /** The value now in force: the saved one, otherwise .env, otherwise null. */
    public String get(String key) {
        return environment.getProperty(key);
    }

    /** The value .env gives, ignoring anything saved. */
    private String envValue(String key) {
        MutablePropertySources without = new MutablePropertySources();
        for (PropertySource<?> ps : environment.getPropertySources()) {
            if (!RuntimeSettingsBootListener.SOURCE_NAME.equals(ps.getName())) {
                without.addLast(ps);
            }
        }
        try {
            return new PropertySourcesPropertyResolver(without).getProperty(key);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public List<Map<String, Object>> view() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (SettingDef d : catalog.all()) {
            out.add(describe(d));
        }
        return out;
    }

    public Map<String, Object> viewOne(String key) {
        return describe(find(key));
    }

    private Map<String, Object> describe(SettingDef d) {
        RuntimeSetting s = saved.get(d.key());
        String env = envValue(d.key());
        boolean isFeature = d.key().startsWith("feature.");
        String effective = s != null ? s.getValue() : env;
        if (isFeature && (effective == null || effective.isBlank())) {
            effective = "true";
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", d.key());
        m.put("label", d.label());
        m.put("group", d.group());
        m.put("kind", d.kind().name().toLowerCase(Locale.ROOT));
        m.put("description", d.description());
        m.put("envName", d.envName());
        m.put("restart", d.restart());
        m.put("choices", d.choices());
        m.put("source", s != null ? "DATABASE" : "ENV");
        m.put("overridden", s != null);
        m.put("value", effective);
        m.put("envValue", isFeature && (env == null || env.isBlank()) ? "true" : env);
        m.put("pendingRestart", pendingRestart.contains(d.key()));
        m.put("updatedBy", s == null ? null : s.getUpdatedBy());
        m.put("updatedAt", s == null || s.getUpdatedAt() == null ? null : s.getUpdatedAt().toString());
        return m;
    }

    public Map<String, Object> info() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("service", environment.getProperty("spring.application.name", "service"));
        m.put("startedAt", startedAt.toString());
        m.put("uptimeSeconds", Duration.between(startedAt, Instant.now()).toSeconds());
        m.put("javaVersion", System.getProperty("java.version"));
        m.put("profiles", List.of(environment.getActiveProfiles()));
        m.put("savedCount", saved.size());
        m.put("pendingRestart", new ArrayList<>(pendingRestart));
        m.put("settingsCount", catalog.all().size());
        return m;
    }

    // ------------------------------------------------------------------------------------------------- changing

    public Map<String, Object> update(String key, String raw, String by) {
        SettingDef d = find(key);
        String value = validate(d, raw);
        RuntimeSetting s = new RuntimeSetting();
        s.setKey(key);
        s.setValue(value);
        s.setUpdatedBy(by);
        s.setUpdatedAt(Instant.now());
        repository.save(s);
        saved.put(key, s);
        live.put(key, value);
        afterChange(d);
        log.info("Setting {} was changed by {}", key, by);
        return describe(d);
    }

    public Map<String, Object> reset(String key, String by) {
        SettingDef d = find(key);
        repository.deleteById(key);
        saved.remove(key);
        live.remove(key);
        afterChange(d);
        log.info("Setting {} was reset to .env by {}", key, by);
        return describe(d);
    }

    private SettingDef find(String key) {
        return catalog.find(key).orElseThrow(() -> new IllegalArgumentException("There is no setting called " + key + "."));
    }

    private void afterChange(SettingDef d) {
        if (d.restart()) {
            pendingRestart.add(d.key());
        }
        announce(Set.of(d.key()));
    }

    /**
     * Tells Spring Cloud which properties changed so every @ConfigurationProperties bean binds again. Spring Cloud is
     * optional: without it the call is skipped and only the restart applies the change to bound classes.
     */
    private void announce(Set<String> keys) {
        try {
            Class<?> type = Class.forName("org.springframework.cloud.context.environment.EnvironmentChangeEvent");
            Object event = type.getConstructor(ApplicationContext.class, Set.class).newInstance(context, keys);
            publisher.publishEvent(event);
        } catch (ClassNotFoundException e) {
            // No Spring Cloud on the classpath.
        } catch (ReflectiveOperationException | RuntimeException e) {
            log.warn("The configuration was not rebound after a change: {}", e.getClass().getSimpleName());
        }
    }

    private static String validate(SettingDef d, String raw) {
        String v = raw == null ? "" : raw.trim();
        if (v.isEmpty()) {
            throw new IllegalArgumentException("Enter a value, or use Reset to go back to the .env value.");
        }
        if (v.length() > 2000) {
            throw new IllegalArgumentException("That value is too long.");
        }
        switch (d.kind()) {
            case SWITCH -> {
                String t = v.toLowerCase(Locale.ROOT);
                if (!t.equals("true") && !t.equals("false")) {
                    throw new IllegalArgumentException("Choose on or off.");
                }
                return t;
            }
            case NUMBER -> {
                try {
                    new BigDecimal(v);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Enter a number.");
                }
                return v;
            }
            case URL -> {
                try {
                    URI uri = new URI(v);
                    String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
                    boolean ok = scheme.equals("http") || scheme.equals("https") || scheme.equals("ws") || scheme.equals("wss");
                    if (!ok || uri.getHost() == null && uri.getAuthority() == null) {
                        throw new IllegalArgumentException("Enter a full address that starts with https:// or http://.");
                    }
                } catch (java.net.URISyntaxException e) {
                    throw new IllegalArgumentException("That is not a valid address.");
                }
                return v;
            }
            case CHOICE -> {
                for (String c : d.choices()) {
                    if (c.equalsIgnoreCase(v)) {
                        return c;
                    }
                }
                throw new IllegalArgumentException("Choose one of: " + String.join(", ", d.choices()) + ".");
            }
            default -> {
                return v;
            }
        }
    }
}
