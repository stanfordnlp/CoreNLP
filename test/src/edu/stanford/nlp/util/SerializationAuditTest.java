package edu.stanford.nlp.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.io.StreamCorruptedException;
import java.nio.charset.StandardCharsets;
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
    SerializationAudit.FileContents contents = SerializationAudit.auditFile(file.toString(), audit);
    assertEquals(Arrays.asList("java.util.HashMap", "java.lang.Double[]"), contents.objectClasses);
    assertEquals(1, contents.streams);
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
    SerializationAudit.FileContents contents = SerializationAudit.auditFile(file.toString(), audit);
    assertEquals(Arrays.asList("java.util.HashMap"), contents.objectClasses);
    assertTrue(audit.seenClasses().contains("java.util.HashMap"), audit.seenClasses().toString());
  }

  /** Primitive values written through the object stream between objects are skipped */
  @Test
  public void testAuditSkipsPrimitiveData(@TempDir Path dir) throws IOException, ClassNotFoundException {
    Path file = dir.resolve("mixed.ser");
    try (ObjectOutputStream oos = new ObjectOutputStream(Files.newOutputStream(file))) {
      oos.writeObject(sampleMap());
      oos.writeInt(17);
      oos.writeUTF("some text");
      oos.writeObject(new Double[] { 1.0 });
    }

    SerializationAudit audit = new SerializationAudit();
    SerializationAudit.FileContents contents = SerializationAudit.auditFile(file.toString(), audit);
    assertEquals(Arrays.asList("java.util.HashMap", "java.lang.Double[]"), contents.objectClasses);
    assertTrue(audit.seenClasses().contains("java.lang.Double"), audit.seenClasses().toString());
  }

  /**
   * A POS tagger model is an object stream, then data written directly to the file, then a
   * second object stream.  Both object streams are read.
   */
  @Test
  public void testAuditTaggerLayout(@TempDir Path dir) throws IOException, ClassNotFoundException {
    Path file = dir.resolve("tagger.model");
    try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(file))) {
      ObjectOutputStream first = new ObjectOutputStream(out);
      first.writeObject(sampleMap());
      first.flush();
      out.writeInt(0);
      out.writeInt(3);
      out.writeUTF("raw data");
      out.write(new byte[100]);
      ObjectOutputStream second = new ObjectOutputStream(out);
      second.writeObject(new Double[] { 1.0 });
      second.writeObject(new ArrayList<>(Arrays.asList(1L, 2L)));
      second.flush();
      out.writeDouble(3.5);
    }

    SerializationAudit audit = new SerializationAudit();
    SerializationAudit.FileContents contents = SerializationAudit.auditFile(file.toString(), audit);
    assertEquals(Arrays.asList("java.util.HashMap", "java.lang.Double[]", "java.util.ArrayList"), contents.objectClasses);
    assertEquals(2, contents.streams);
    assertTrue(audit.seenClasses().contains("java.lang.Double"), audit.seenClasses().toString());
    assertTrue(audit.seenClasses().contains("java.lang.Long"), audit.seenClasses().toString());
  }

  @Test
  public void testAuditRejectsOtherFiles(@TempDir Path dir) throws IOException {
    Path file = dir.resolve("mapping.tab");
    Files.write(file, "Zorblax\tPLANET\n".getBytes(StandardCharsets.UTF_8));
    assertThrows(StreamCorruptedException.class,
                 () -> SerializationAudit.auditFile(file.toString(), new SerializationAudit()));
  }
}
