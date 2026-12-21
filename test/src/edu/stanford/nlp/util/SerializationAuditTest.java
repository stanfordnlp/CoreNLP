package edu.stanford.nlp.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests of {@link SerializationAudit} reading model files.  The {@code -run} mode sets the
 * JVM-wide filter, which can only be set once per JVM, so it is not tested here.
 */
public class SerializationAuditTest {

  private static HashMap<String, ArrayList<Integer>> sampleMap() {
    HashMap<String, ArrayList<Integer>> map = new HashMap<>();
    map.put("a", new ArrayList<>(Arrays.asList(1, 2, 3)));
    return map;
  }

  @Test
  public void testAuditFile(@TempDir Path dir) throws IOException, ClassNotFoundException {
    Path file = dir.resolve("model.ser");
    try (ObjectOutputStream oos = new ObjectOutputStream(Files.newOutputStream(file))) {
      oos.writeObject(sampleMap());
      oos.writeObject(new Double[] { 1.0, 2.0 });
    }

    SerializationAudit audit = new SerializationAudit();
    assertEquals(2, SerializationAudit.auditFile(file.toString(), audit));
    assertTrue(audit.seenClasses().contains("java.util.HashMap"), audit.seenClasses().toString());
    assertTrue(audit.seenClasses().contains("java.util.ArrayList"), audit.seenClasses().toString());
    assertTrue(audit.seenClasses().contains("java.lang.Integer"), audit.seenClasses().toString());
    // arrays are recorded by their component class
    assertTrue(audit.seenClasses().contains("java.lang.Double"), audit.seenClasses().toString());
  }

  /** Files are read the same way models are, so gzipped files work too */
  @Test
  public void testAuditGzippedFile(@TempDir Path dir) throws IOException, ClassNotFoundException {
    Path file = dir.resolve("model.ser.gz");
    try (OutputStream os = new GZIPOutputStream(Files.newOutputStream(file));
         ObjectOutputStream oos = new ObjectOutputStream(os)) {
      oos.writeObject(sampleMap());
    }

    SerializationAudit audit = new SerializationAudit();
    assertEquals(1, SerializationAudit.auditFile(file.toString(), audit));
    assertTrue(audit.seenClasses().contains("java.util.HashMap"), audit.seenClasses().toString());
  }

  /**
   * Some models, such as the POS tagger, write primitive data between their objects.
   * Reading stops there, with the classes seen so far.
   */
  @Test
  public void testAuditStopsAtPrimitiveData(@TempDir Path dir) throws IOException, ClassNotFoundException {
    Path file = dir.resolve("mixed.ser");
    try (ObjectOutputStream oos = new ObjectOutputStream(Files.newOutputStream(file))) {
      oos.writeObject(sampleMap());
      oos.writeInt(17);
      oos.writeObject(new Double[] { 1.0 });
    }

    SerializationAudit audit = new SerializationAudit();
    assertEquals(1, SerializationAudit.auditFile(file.toString(), audit));
    assertTrue(audit.seenClasses().contains("java.util.HashMap"), audit.seenClasses().toString());
    assertFalse(audit.seenClasses().contains("java.lang.Double"), audit.seenClasses().toString());
  }
}
