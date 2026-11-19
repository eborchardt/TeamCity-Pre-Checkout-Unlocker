package com.example.teamcity.precheckoutunlocker;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HandleToolUsageProviderTest {

  @Test
  void recognizesWindowsAgents() {
    assertTrue(HandleToolUsageProvider.isWindows("Windows 11"));
    assertTrue(HandleToolUsageProvider.isWindows("Windows Server 2022"));
    assertTrue(HandleToolUsageProvider.isWindows("windows 10"));
  }

  @Test
  void ignoresOtherAgents() {
    assertFalse(HandleToolUsageProvider.isWindows("Linux"));
    assertFalse(HandleToolUsageProvider.isWindows("Mac OS X"));
    assertFalse(HandleToolUsageProvider.isWindows("<unknown>"));
    assertFalse(HandleToolUsageProvider.isWindows(""));
    assertFalse(HandleToolUsageProvider.isWindows(null));
  }
}
