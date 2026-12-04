package com.example.teamcity.precheckoutunlocker;

import org.jetbrains.annotations.Nullable;

/** Reads the opt-in parameter. The unlocker runs only when the value is {@code true}. */
final class EnabledParameter {
  private EnabledParameter() {
  }

  /** {@code true} only for the value {@code true}, case-insensitive, surrounding spaces ignored. */
  static boolean isEnabled(@Nullable String value) {
    return value != null && "true".equalsIgnoreCase(value.trim());
  }
}
