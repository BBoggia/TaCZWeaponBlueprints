package com.gamergaming.taczweaponblueprints.settings;

import java.util.*;

/** An authoritative read, bound to an edit session and its config/catalog revision. */
public record SettingsSnapshot(UUID session, String revision, boolean editable, Map<String, String> values,
                               SettingsPresentation.Profile profile, Optional<SettingsProfiles> profiles) {
    public SettingsSnapshot(UUID session, String revision, boolean editable, Map<String, String> values,
                            SettingsPresentation.Profile profile) {
        this(session, revision, editable, values, profile, Optional.empty());
    }

    public SettingsSnapshot withProfiles(SettingsProfiles choices) {
        return new SettingsSnapshot(session, revision, editable, values, profile, Optional.of(choices));
    }

    public SettingsSnapshot {
        Objects.requireNonNull(session); Objects.requireNonNull(revision); Objects.requireNonNull(profile);
        Objects.requireNonNull(profiles);
        if (!editable && profiles.isPresent()) throw new IllegalArgumentException("Read-only profile list");
        values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
        if (!values.keySet().equals(SettingsCatalog.entries().keySet())) throw new IllegalArgumentException("Incomplete settings snapshot");
    }
}
