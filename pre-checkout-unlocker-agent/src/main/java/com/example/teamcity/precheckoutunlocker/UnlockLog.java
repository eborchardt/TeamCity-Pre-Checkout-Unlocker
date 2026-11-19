package com.example.teamcity.precheckoutunlocker;

/** Where the unlocker writes its progress. The agent adapts this to the build log. */
public interface UnlockLog {
  void message(String text);

  void warning(String text);
}
