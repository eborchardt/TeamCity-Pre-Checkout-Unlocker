package com.example.teamcity.precheckoutunlocker;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Runs a command through {@link ProcessBuilder}, with stderr merged into stdout. */
public final class ProcessCommandRunner implements CommandRunner {

  @Override
  public Result run(List<String> command, long timeoutSeconds) throws IOException {
    Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
    process.getOutputStream().close();

    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    Thread reader = new Thread(() -> copy(process.getInputStream(), buffer), "pre-checkout-unlocker-output");
    reader.setDaemon(true);
    reader.start();

    boolean finished;
    try {
      finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
      if (!finished) {
        process.destroyForcibly();
        process.waitFor(5, TimeUnit.SECONDS);
      }
      reader.join(TimeUnit.SECONDS.toMillis(5));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      process.destroyForcibly();
      throw new IOException("Interrupted while running " + command.get(0), e);
    }

    String output;
    synchronized (buffer) {
      output = new String(buffer.toByteArray(), Charset.defaultCharset());
    }
    return new Result(finished ? process.exitValue() : -1, output, !finished);
  }

  private static void copy(InputStream in, ByteArrayOutputStream out) {
    byte[] chunk = new byte[8192];
    try (InputStream input = in) {
      int read;
      while ((read = input.read(chunk)) != -1) {
        synchronized (out) {
          out.write(chunk, 0, read);
        }
      }
    } catch (IOException ignored) {
      // The process ended or was destroyed; keep what was read.
    }
  }
}
