package com.premisave.wallet.settings;

import java.util.List;

/**
 * One setting an administrator can see and change: what it is called, how it is edited, which .env variable it
 * normally comes from, and whether a change applies at once or after the service restarts.
 *
 * The key is the Spring property name, for example mpesa.daraja.callback-url, so a saved value replaces the one from
 * .env everywhere that property is read. A feature switch has a key that starts with feature. and is on unless it is
 * set to false. Passwords, secrets and API keys are not settings: they stay in .env.
 */
public record SettingDef(String key, String label, String group, Kind kind, String description, String envName,
                         boolean restart, List<String> choices) {

    public enum Kind { TEXT, URL, NUMBER, SWITCH, CHOICE }

    /** [live] true when the running service picks the new value up at once, false when it needs a restart. */
    static SettingDef url(String key, String label, String group, String description, String envName, boolean live) {
        return new SettingDef(key, label, group, Kind.URL, description, envName, !live, List.of());
    }

    static SettingDef text(String key, String label, String group, String description, String envName, boolean live) {
        return new SettingDef(key, label, group, Kind.TEXT, description, envName, !live, List.of());
    }

    static SettingDef number(String key, String label, String group, String description, String envName, boolean live) {
        return new SettingDef(key, label, group, Kind.NUMBER, description, envName, !live, List.of());
    }

    static SettingDef flag(String key, String label, String group, String description, String envName, boolean live) {
        return new SettingDef(key, label, group, Kind.SWITCH, description, envName, !live, List.of());
    }

    static SettingDef choice(String key, String label, String group, String description, String envName, boolean live,
                             List<String> choices) {
        return new SettingDef(key, label, group, Kind.CHOICE, description, envName, !live, choices);
    }

    /** A feature switch. It applies at once: the request filter reads it on every request. */
    static SettingDef feature(String key, String label, String description) {
        return new SettingDef(key, label, "Features", Kind.SWITCH, description, null, false, List.of());
    }
}
