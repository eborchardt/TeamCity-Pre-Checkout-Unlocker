package com.example.teamcity.precheckoutunlocker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class HandleOutputParserTest {

  @Test
  void parsesProcessesAndDeduplicatesByPid() {
    String output = "\r\nNthandle v5.0 - Handle viewer\r\nCopyright (C) 1997-2022 Mark Russinovich\r\n"
                    + "Sysinternals - www.sysinternals.com\r\n\r\n"
                    + "devenv.exe         pid: 4120   type: File           1A4: C:\\BuildAgent\\work\\abc\\a.sln\r\n"
                    + "devenv.exe         pid: 4120   type: File           1B0: C:\\BuildAgent\\work\\abc\\b.cs\r\n"
                    + "MSBuild.exe        pid: 77     type: File            48: C:\\BuildAgent\\work\\abc\r\n";

    List<LockingProcess> processes = HandleOutputParser.parse(output);

    assertEquals(Arrays.asList(new LockingProcess("devenv.exe", 4120), new LockingProcess("MSBuild.exe", 77)),
                 processes);
  }

  @Test
  void keepsProcessNamesWithSpaces() {
    String output = "My Tool.exe        pid: 12   type: File   10: C:\\work\\x\n";

    assertEquals(Arrays.asList(new LockingProcess("My Tool.exe", 12)), HandleOutputParser.parse(output));
  }

  @Test
  void noMatchesAndEmptyOutputGiveNoProcesses() {
    assertTrue(HandleOutputParser.parse("Nthandle v5.0\r\n\r\nNo matching handles found.\r\n").isEmpty());
    assertTrue(HandleOutputParser.parse("").isEmpty());
    assertTrue(HandleOutputParser.parse(null).isEmpty());
    assertTrue(HandleOutputParser.reportsNoMatches("No matching handles found."));
  }

  @Test
  void skipsMalformedPidLines() {
    String output = "pid: 5 type: File\n"           // no process name
                    + "a.exe pid: abc type: File\n"  // no number
                    + "b.exe pid: 9 type: File  4: C:\\x\n";

    assertEquals(Arrays.asList(new LockingProcess("b.exe", 9)), HandleOutputParser.parse(output));
  }

  @Test
  void detectsMissingAdministratorRights() {
    assertTrue(HandleOutputParser.requiresAdministrator(
      "Initialization error:\nMake sure that you are an administrator.\n"));
    assertFalse(HandleOutputParser.requiresAdministrator("No matching handles found."));
  }
}
