package edu.stanford.nlp.parser.lexparser;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.Charset;
import java.nio.file.Path;

import edu.stanford.nlp.io.IOUtils;

/** Test that the parser does obey character encodings.
 *
 *  @author Christopher Manning
 */
public class LexicalizedParserCharacterEncodingITest {

  private static final String input = "café";

  /** The parser's input and output for each test, which JUnit deletes after the test */
  @TempDir
  Path tempDir;

  private static final String expectedText = ("(ROOT" + System.lineSeparator() +
                                              "  (NP (NNP café)))" + System.lineSeparator());

  private static final byte[] utf8Bytes = expectedText.getBytes(Charset.forName("UTF-8"));
  private static final byte[] iso8859Bytes = expectedText.getBytes(Charset.forName("iso-8859-1"));
  private static final byte[] gb18030Bytes = expectedText.getBytes(Charset.forName("gb18030"));

  @Test
  public void testCharEncodingUtf8() throws IOException {
    tryCharEncoding("utf-8", utf8Bytes, tempDir);
  }

  @Test
  public void testCharEncodingIso8859() throws IOException {
    tryCharEncoding("iso-8859-1", iso8859Bytes, tempDir);
  }

  @Test
  public void testCharEncodingGB18030() throws IOException {
    tryCharEncoding("gb18030", gb18030Bytes, tempDir);
  }

  private static void tryCharEncoding(String encoding, byte[] expected, Path tempDir) throws IOException {
    byte[] contents = new byte[128]; // Make big enough for something reasonable!
    File tmpInput = tempDir.resolve("input.txt").toFile();
    PrintWriter pw = IOUtils.getPrintWriter(tmpInput, encoding);
    pw.println(input);
    pw.close();

    File tmpFile = tempDir.resolve("output.txt").toFile();
    System.err.println("Sending output for encoding " + encoding + " to " + tmpFile.getCanonicalPath());

    PrintStream originalOut = System.out;
    PrintStream ps = new PrintStream(tmpFile);
    System.setOut(ps);
    try {
      // todo: need to specify encoding on command-line to give it a chance!
      LexicalizedParser.main(new String[]{"-encoding", encoding, "edu/stanford/nlp/models/lexparser/englishPCFG.ser.gz", tmpInput.getCanonicalPath()});
    } finally {
      System.setOut(originalOut);
      ps.close();
    }

    InputStream is = new FileInputStream(tmpFile);
    int offset = 0;
    int numRead;
    do {
      int length = contents.length - offset;
      numRead = is.read(contents, offset, length);
      offset += numRead;
    } while (numRead > 0);
    is.close();
    for (int i = 0; i < Math.min(expected.length, offset); i++) {
      assertEquals(expected[i], contents[i], "Byte " + i + " should be " + expected[i] + " but was " + contents[i] + ".");
    }
    if (expected.length > offset) System.err.println("First non-received byte was " + expected[offset]);
    if (expected.length < offset) System.err.println("First wrongly received byte was " + contents[expected.length]);
    assertEquals(expected.length, offset, "Was expecting " + expected.length + " bytes but got " + offset + " bytes.");
  }

}