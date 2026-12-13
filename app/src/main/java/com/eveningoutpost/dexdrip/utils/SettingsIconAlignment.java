package com.eveningoutpost.dexdrip.utils;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceScreen;

import java.util.ArrayList;
import java.util.List;

/**
 * Fork: rows that open another settings screen have icons, plain settings mostly don't. In any
 * screen where some rows have an icon, reserve the icon's space on the others so every title
 * starts at the same place. Screens with no icons keep their rows full width.
 */
public final class SettingsIconAlignment {

    private SettingsIconAlignment() {
    }

    /** Applies to this screen and every screen inside it. */
    public static void apply(final PreferenceGroup screen) {
        if (screen == null) return;
        final List<Preference> rows = new ArrayList<>();
        collectRows(screen, rows);
        boolean anyIcon = false;
        for (final Preference row : rows) {
            if (row.getIcon() != null) {
                anyIcon = true;
                break;
            }
        }
        for (final Preference row : rows) {
            if (anyIcon && row.getIcon() == null) row.setIconSpaceReserved(true);
            if (row instanceof PreferenceScreen) apply((PreferenceScreen) row);
        }
    }

    /** The rows shown on a screen: its own, and those of its sections (sections share the screen). */
    private static void collectRows(final PreferenceGroup group, final List<Preference> out) {
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            final Preference p = group.getPreference(i);
            if (p instanceof PreferenceCategory) {
                collectRows((PreferenceCategory) p, out);
            } else {
                out.add(p);
            }
        }
    }
}
