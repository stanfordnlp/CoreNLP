package edu.stanford.nlp.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests of the request property checks in {@link StanfordCoreNLPServer}
 * which do not need a running server.
 */
public class StanfordCoreNLPServerTest {

  /** UNC paths as they arrive at the server, from plain URL parameters or JSON properties */
  private static final String[] UNC_PATHS = {
    "\\\\host\\share\\evil.ser.gz",
    // JSON escapes are kept by decodeMap, so the separators arrive doubled
    "\\\\\\\\host\\\\share\\\\evil.ser.gz",
    "//host/share/evil.ser.gz",
    "a.ser.gz,\\\\host\\share\\evil.ser.gz",
    "\\\\?\\UNC\\host\\share\\evil.ser.gz",
  };

  /** Regexes as they arrive at the server after JSON escaping */
  private static final String[] REGEXES = {
    "\\\\.|[!?]",
    "\\\\d+\\\\.\\\\d+",
    "\\\\.|[!?]+|\\\\.\\\\.\\\\.",
    ".",
  };

  @Test
  public void testURLs() {
    for (boolean checkUncPaths : new boolean[] { true, false }) {
      assertTrue(StanfordCoreNLPServer.namesRemoteResource("http://example.com/evil.ser.gz", checkUncPaths));
      assertTrue(StanfordCoreNLPServer.namesRemoteResource("jar:http://example.com/evil.jar!/x", checkUncPaths));
      assertTrue(StanfordCoreNLPServer.namesRemoteResource("a.ser.gz,https://example.com/evil.ser.gz", checkUncPaths));
    }
  }

  @Test
  public void testUncPaths() {
    for (String path : UNC_PATHS) {
      assertTrue(StanfordCoreNLPServer.namesRemoteResource(path, true), path);
      // off Windows, these are local file names rather than network paths
      assertFalse(StanfordCoreNLPServer.namesRemoteResource(path, false), path);
    }
  }

  @Test
  public void testRegexesAreNotRemote() {
    for (String regex : REGEXES) {
      assertFalse(StanfordCoreNLPServer.namesRemoteResource(regex, true), regex);
      assertFalse(StanfordCoreNLPServer.namesRemoteResource(regex, false), regex);
    }
    assertFalse(StanfordCoreNLPServer.namesRemoteResource("edu/stanford/nlp/models/pos-tagger/english-left3words-distsim.tagger", true));
  }

  @Test
  public void testNoCorsOriginsByDefault() {
    assertNull(StanfordCoreNLPServer.allowedCorsOrigin("https://evil.example", null));
    assertNull(StanfordCoreNLPServer.allowedCorsOrigin(null, null));
    assertNull(StanfordCoreNLPServer.allowedCorsOrigin("https://evil.example", ""));
  }

  @Test
  public void testListedCorsOrigins() {
    String allowed = "https://myapp.example, http://localhost:3000/";
    assertEquals("https://myapp.example", StanfordCoreNLPServer.allowedCorsOrigin("https://myapp.example", allowed));
    assertEquals("http://localhost:3000", StanfordCoreNLPServer.allowedCorsOrigin("http://localhost:3000", allowed));
    assertNull(StanfordCoreNLPServer.allowedCorsOrigin("https://evil.example", allowed));
    assertNull(StanfordCoreNLPServer.allowedCorsOrigin("https://myapp.example.evil.example", allowed));
    assertNull(StanfordCoreNLPServer.allowedCorsOrigin(null, allowed));
  }

  @Test
  public void testAnyCorsOrigin() {
    assertEquals("*", StanfordCoreNLPServer.allowedCorsOrigin("https://evil.example", "*"));
    assertEquals("*", StanfordCoreNLPServer.allowedCorsOrigin(null, "https://myapp.example,*"));
  }
}
