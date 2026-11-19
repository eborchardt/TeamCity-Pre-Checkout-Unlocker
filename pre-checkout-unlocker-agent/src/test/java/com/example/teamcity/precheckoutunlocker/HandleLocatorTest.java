package com.example.teamcity.precheckoutunlocker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HandleLocatorTest {

  @TempDir
  Path temp;

  @Test
  void toolParameterWins() throws IOException {
    File fromParameter = createHandle(temp.resolve("param"));
    File toolsDir = temp.resolve("tools").toFile();
    createHandle(toolsDir.toPath().resolve(HandleLocator.TOOL_ID));

    assertEquals(fromParameter, HandleLocator.locate(fromParameter.getParent(), toolsDir));
  }

  @Test
  void fallsBackToToolsDirectory() throws IOException {
    File toolsDir = temp.resolve("tools").toFile();
    File handle = createHandle(toolsDir.toPath().resolve(HandleLocator.TOOL_ID));

    assertEquals(handle, HandleLocator.locate(temp.resolve("missing").toString(), toolsDir));
    assertEquals(handle, HandleLocator.locate(null, toolsDir));
    assertEquals(handle, HandleLocator.locate("  ", toolsDir));
  }

  @Test
  void returnsNullWhenNotInstalled() {
    assertNull(HandleLocator.locate(null, temp.toFile()));
    assertNull(HandleLocator.locate(null, null));
  }

  private static File createHandle(Path dir) throws IOException {
    Files.createDirectories(dir);
    return Files.createFile(dir.resolve(HandleLocator.HANDLE_EXE)).toFile();
  }
}
