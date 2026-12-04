package com.example.teamcity.precheckoutunlocker;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EnabledParameterTest {
  @Test
  void unsetIsOff() {
    assertFalse(EnabledParameter.isEnabled(null));
  }

  @Test
  void trueInAnyCaseIsOn() {
    assertTrue(EnabledParameter.isEnabled("true"));
    assertTrue(EnabledParameter.isEnabled("TRUE"));
    assertTrue(EnabledParameter.isEnabled(" True "));
  }

  @Test
  void otherValuesAreOff() {
    assertFalse(EnabledParameter.isEnabled(""));
    assertFalse(EnabledParameter.isEnabled("false"));
    assertFalse(EnabledParameter.isEnabled("yes"));
    assertFalse(EnabledParameter.isEnabled("1"));
  }
}
