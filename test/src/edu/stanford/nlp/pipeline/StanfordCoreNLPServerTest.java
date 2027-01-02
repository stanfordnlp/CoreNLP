package edu.stanford.nlp.pipeline;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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

  /** A key file which is still there means the last server did not exit normally */
  @Test
  public void testUncleanExit(@TempDir Path dir) throws IOException {
    assertNull(StanfordCoreNLPServer.describeUncleanExit(dir.resolve("corenlp.shutdown")));

    Path path = StanfordCoreNLPServer.writeShutdownKey(dir, "corenlp.shutdown", "secretkey");
    Files.setLastModifiedTime(path, FileTime.from(Instant.parse("2026-01-15T12:00:00Z")));
    String message = StanfordCoreNLPServer.describeUncleanExit(path);
    assertTrue(message.contains("2026-01-15T"), message);
    assertTrue(message.contains(path.toString()), message);
    // the key itself does not belong in the log
    assertFalse(message.contains("secretkey"), message);
  }

  /** The log should have the visitor from behind a proxy, but not whatever else is in the header */
  @Test
  public void testDescribeClient() {
    InetSocketAddress connection = new InetSocketAddress("162.158.0.1", 4321);
    assertEquals("/162.158.0.1:4321", StanfordCoreNLPServer.describeClient(connection, null));
    assertEquals("/162.158.0.1:4321 for 203.0.113.9", StanfordCoreNLPServer.describeClient(connection, "203.0.113.9"));
    assertEquals("/162.158.0.1:4321 for 2001:db8::1", StanfordCoreNLPServer.describeClient(connection, "2001:db8::1"));

    String[] invalid = { "", "unknown", "203.0.113.9] Can't find", "203.0.113.9\nfake line", "203.0.113.9\n" };
    for (String visitor : invalid) {
      assertEquals("/162.158.0.1:4321", StanfordCoreNLPServer.describeClient(connection, visitor), visitor);
    }
  }

  @Test
  public void testParseBlockList() {
    List<String> lines = Arrays.asList("# spammers", "192.0.2.0/24", "", "  ", " 203.0.113.9/32 ", "198.51.100.0/foo", "");
    assertEquals("[(/192.0.2.0,24), (/203.0.113.9,32)]", StanfordCoreNLPServer.parseBlockList(lines).toString());
  }

  /** Only IPv4 is supported, but an IPv6 subnet should not keep the server from starting */
  @Test
  public void testParseBlockListIPv6() {
    List<String> lines = Arrays.asList("2001:db8::/32", "192.0.2.0/24");
    assertEquals("[(/192.0.2.0,24)]", StanfordCoreNLPServer.parseBlockList(lines).toString());
  }

  @Test
  public void testRobotsText() {
    assertEquals("User-agent: *\nDisallow: /tokensregex\nDisallow: /semgrex\nDisallow: /tregex\nDisallow: /scenegraph\nDisallow: /shutdown\n",
                 StanfordCoreNLPServer.robotsText(""));
    assertTrue(StanfordCoreNLPServer.robotsText("/nlp").contains("Disallow: /nlp/tregex\n"));
  }

  /** Each file the web page uses should have a fingerprint in its address, which matches the file */
  @Test
  public void testDemoFingerprints() throws IOException {
    Pattern address = Pattern.compile("[\"'](?:\\./|img/)?([\\w.-]+\\.(?:css|gif|ico|js|png))(?:\\?v=([0-9a-f]{16}))?[\"']");
    List<String> names = new ArrayList<>();
    for (String page : new String[] { "corenlp-brat.html", "corenlp-brat.js" }) {
      Matcher matcher = address.matcher(new String(StanfordCoreNLPServer.readDemoFile(page), StandardCharsets.UTF_8));
      while (matcher.find()) {
        String name = matcher.group(1);
        names.add(name);
        assertEquals(StanfordCoreNLPServer.fingerprint(StanfordCoreNLPServer.readDemoFile(name)), matcher.group(2), name);
      }
    }
    for (String name : new String[] { "corenlp-brat.css", "corenlp-brat.js", "corenlp-title.png", "visualizer.js" }) {
      assertTrue(names.contains(name), name + " not in " + names);
    }
  }

  /** A browser which already has the current version of a file should not need to download it again */
  @Test
  public void testFileNotModified() throws IOException {
    byte[] content = "h1 { color: red; }".getBytes(StandardCharsets.UTF_8);
    HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/style.css", new StanfordCoreNLPServer.FileHandler(content, "text/css"));
    server.start();
    try {
      HttpURLConnection connection = requestStyle(server, null);
      assertEquals(200, connection.getResponseCode());
      assertEquals("text/css; charset=utf-8", connection.getContentType());
      assertArrayEquals(content, connection.getInputStream().readAllBytes());
      String etag = connection.getHeaderField("ETag");

      for (String known : new String[] { etag, "W/" + etag, "\"old\", " + etag }) {
        connection = requestStyle(server, known);
        assertEquals(304, connection.getResponseCode(), known);
        assertEquals(etag, connection.getHeaderField("ETag"));
      }

      connection = requestStyle(server, "\"old\"");
      assertEquals(200, connection.getResponseCode());
      assertArrayEquals(content, connection.getInputStream().readAllBytes());
    } finally {
      server.stop(0);
    }
  }

  private static HttpURLConnection requestStyle(HttpServer server, String known) throws IOException {
    URL url = new URL("http", server.getAddress().getHostString(), server.getAddress().getPort(), "/style.css");
    HttpURLConnection connection = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
    if (known != null) {
      connection.setRequestProperty("If-None-Match", known);
    }
    return connection;
  }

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

  /** Owner-only permissions are only checked where the file system has POSIX permissions */
  private static void assertOwnerOnly(Path path) throws IOException {
    if (Files.getFileStore(path).supportsFileAttributeView("posix")) {
      assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(path, LinkOption.NOFOLLOW_LINKS)));
    }
  }

  @Test
  public void testShutdownKeyFile(@TempDir Path dir) throws IOException {
    Path path = StanfordCoreNLPServer.writeShutdownKey(dir, "corenlp.shutdown", "secretkey");
    assertEquals(dir.resolve("corenlp.shutdown"), path);
    assertEquals("secretkey", new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
    assertOwnerOnly(path);
  }

  /** An old key file, perhaps readable by everyone, is replaced by an owner-only one */
  @Test
  public void testShutdownKeyReplacesOldFile(@TempDir Path dir) throws IOException {
    Path old = dir.resolve("corenlp.shutdown");
    Files.write(old, "oldkey".getBytes(StandardCharsets.UTF_8));
    if (Files.getFileStore(dir).supportsFileAttributeView("posix")) {
      Files.setPosixFilePermissions(old, PosixFilePermissions.fromString("rw-r--r--"));
    }
    Path path = StanfordCoreNLPServer.writeShutdownKey(dir, "corenlp.shutdown", "newkey");
    assertEquals(old, path);
    assertEquals("newkey", new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
    assertOwnerOnly(path);
  }

  /** A symlink at the key file's name must not redirect the write to its target */
  @Test
  public void testShutdownKeyIgnoresSymlink(@TempDir Path dir) throws IOException {
    Path victim = dir.resolve("victim.txt");
    Files.write(victim, "important data".getBytes(StandardCharsets.UTF_8));
    Path link = dir.resolve("corenlp.shutdown");
    try {
      Files.createSymbolicLink(link, victim);
    } catch (UnsupportedOperationException | IOException e) {
      Assumptions.abort("symlinks are not available here: " + e);
    }
    Path path = StanfordCoreNLPServer.writeShutdownKey(dir, "corenlp.shutdown", "secretkey");
    assertEquals("important data", new String(Files.readAllBytes(victim), StandardCharsets.UTF_8));
    assertFalse(Files.isSymbolicLink(path));
    assertEquals("secretkey", new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
  }

  /**
   * If the name cannot be freed, such as a file another user created in a shared /tmp,
   * the server refuses to start rather than putting the key somewhere unexpected.
   * A non-empty directory stands in for that here, since it cannot be deleted either.
   */
  @Test
  public void testShutdownKeyRefusesBlockedName(@TempDir Path dir) throws IOException {
    Path blocked = dir.resolve("corenlp.shutdown");
    Files.createDirectory(blocked);
    Files.write(blocked.resolve("something"), "x".getBytes(StandardCharsets.UTF_8));

    IOException e = assertThrows(IOException.class,
                                 () -> StanfordCoreNLPServer.writeShutdownKey(dir, "corenlp.shutdown", "secretkey"));
    assertTrue(e.getMessage().contains(blocked.toString()), e.getMessage());
    assertTrue(e.getMessage().contains("-server_id"), e.getMessage());
    assertTrue(Files.isDirectory(blocked));
    // the key was not written anywhere else
    try (Stream<Path> files = Files.list(dir)) {
      assertEquals(1, files.count());
    }
  }

  /** With -server_id already in use, the suggested name is still built from the base name */
  @Test
  public void testShutdownKeyErrorWithServerId(@TempDir Path dir) throws IOException {
    Path blocked = dir.resolve("corenlp.shutdown.foo");
    Files.createDirectory(blocked);
    Files.write(blocked.resolve("something"), "x".getBytes(StandardCharsets.UTF_8));

    IOException e = assertThrows(IOException.class,
                                 () -> StanfordCoreNLPServer.writeShutdownKey(dir, "corenlp.shutdown.foo", "secretkey"));
    assertTrue(e.getMessage().contains(dir.resolve("corenlp.shutdown.NAME").toString()), e.getMessage());
    assertFalse(e.getMessage().contains("corenlp.shutdown.foo.NAME"), e.getMessage());
  }

  @Test
  public void testFileProperties() {
    String[] fileKeys = {
      "pos.model", "ner.model", "parse.model", "depparse.model", "sentiment.model", "kbp.model",
      "regexner.mapping", "myregexner.mapping", "ner.fine.regexner.mapping", "tokensregex.rules", "sutime.rules",
      "openie.affinity_models", "segment.serDictionary", "segment.sighanCorporaDict", "depparse.embeddingFile",
      "quote.attribution.familyWordsFile", "quote.attribution.charactersPath", "mwt.mappingFile",
      "kbp.semgrex", "kbp.tokensregex", "dcoref.big.gender.number", "coref.states", "dcoref.signatures",
      "entitylink.wikidict", "truecase.mixedcasefile", "classify.loadClassifier", "sutime.binder.1.xml",
      "parse.executable", "coref.path.word2vec",
    };
    for (String key : fileKeys) {
      assertTrue(StanfordCoreNLPServer.isFileProperty(key), key);
    }
    String[] otherKeys = {
      "annotators", "outputFormat", "pipelineLanguage", "tokenize.language", "tokenize.options",
      "ssplit.boundaryTokenRegex", "ssplit.eolonly", "ner.applyFineGrained", "parse.maxlen", "parse.type",
      "coref.algorithm", "sutime.binders", "quote.attribution", "regexner.ignorecase", "kbp.language",
    };
    for (String key : otherKeys) {
      assertFalse(StanfordCoreNLPServer.isFileProperty(key), key);
    }
  }

  @Test
  public void testNamesServerFile(@TempDir Path dir) throws IOException {
    Path existing = dir.resolve("secret.txt");
    Files.write(existing, "secret".getBytes(StandardCharsets.UTF_8));
    assertTrue(StanfordCoreNLPServer.namesServerFile(existing.toString()));
    // absolute paths count even if they do not exist, so a client cannot probe for files
    assertTrue(StanfordCoreNLPServer.namesServerFile(dir.resolve("does-not-exist.txt").toString()));
    assertTrue(StanfordCoreNLPServer.namesServerFile("edu/stanford/../../secret.txt"));
    // the current directory exists
    assertTrue(StanfordCoreNLPServer.namesServerFile("."));

    // a resource packaged in a jar on the classpath
    assertFalse(StanfordCoreNLPServer.namesServerFile("org/junit/jupiter/api/Test.class"));
    // a relative name which does not exist cannot be read
    assertFalse(StanfordCoreNLPServer.namesServerFile("no-such-model-anywhere.ser.gz"));
    assertFalse(StanfordCoreNLPServer.namesServerFile(""));
  }

  /**
   * Write a keystore with the certificate from the server's default keystore.
   *
   * @param keyPassword If not null, include the private key with this password
   */
  private static String writeKeystore(Path path, String type, String password, String keyPassword) throws IOException, GeneralSecurityException {
    char[] defaultPassword = StanfordCoreNLPServer.DEFAULT_KEY_PASSWORD.toCharArray();
    KeyStore original = KeyStore.getInstance("JKS");
    try (InputStream is = StanfordCoreNLPServer.class.getClassLoader().getResourceAsStream(StanfordCoreNLPServer.DEFAULT_KEY)) {
      original.load(is, defaultPassword);
    }
    KeyStore ks = KeyStore.getInstance(type);
    ks.load(null, null);
    if (keyPassword == null) {
      ks.setCertificateEntry("mykey", original.getCertificate("corenlp"));
    } else {
      ks.setKeyEntry("mykey", original.getKey("corenlp", defaultPassword),
                     keyPassword.toCharArray(), original.getCertificateChain("corenlp"));
    }
    try (OutputStream os = Files.newOutputStream(path)) {
      ks.store(os, password.toCharArray());
    }
    return path.toString();
  }

  @Test
  public void testDefaultSSLKey() throws IOException, GeneralSecurityException {
    StanfordCoreNLPServer.loadSSLContext(StanfordCoreNLPServer.DEFAULT_KEY, StanfordCoreNLPServer.DEFAULT_KEY_PASSWORD);
  }

  /** Keystores with their own passwords should work, and a wrong password should mention the option to set it */
  @Test
  public void testSSLKeyPassword(@TempDir Path dir) throws IOException, GeneralSecurityException {
    for (String type : new String[] { "JKS", "PKCS12" }) {
      String key = writeKeystore(dir.resolve(type), type, "sesame", "sesame");
      StanfordCoreNLPServer.loadSSLContext(key, "sesame");

      IOException e = assertThrows(IOException.class,
                                   () -> StanfordCoreNLPServer.loadSSLContext(key, StanfordCoreNLPServer.DEFAULT_KEY_PASSWORD));
      assertTrue(e.getMessage().contains("-keyPassword"), e.getMessage());
      assertTrue(e.getMessage().contains(StanfordCoreNLPServer.KEY_PASSWORD_VARIABLE), e.getMessage());
      assertTrue(e.getMessage().contains(key), e.getMessage());
    }
  }

  /** The option comes first, then the environment variable, then the default password, and then asking the user */
  @Test
  public void testFindKeyPassword(@TempDir Path dir) throws IOException, GeneralSecurityException {
    String key = writeKeystore(dir.resolve("sesame.jks"), "JKS", "sesame", "sesame");
    Supplier<char[]> unexpected = () -> { throw new AssertionError("Should not ask for a password"); };
    assertEquals("option", StanfordCoreNLPServer.findKeyPassword(key, "option", "variable", unexpected));
    assertEquals("variable", StanfordCoreNLPServer.findKeyPassword(key, null, "variable", unexpected));
    // an empty variable is the same as not setting it
    assertEquals("sesame", StanfordCoreNLPServer.findKeyPassword(key, null, "", "sesame"::toCharArray));

    String defaultPassword = StanfordCoreNLPServer.DEFAULT_KEY_PASSWORD;
    String sameAsDefault = writeKeystore(dir.resolve("default.jks"), "JKS", defaultPassword, defaultPassword);
    assertEquals(defaultPassword, StanfordCoreNLPServer.findKeyPassword(sameAsDefault, null, null, unexpected));
    // the variable is for the user's own keystore
    assertEquals(defaultPassword,
                 StanfordCoreNLPServer.findKeyPassword(StanfordCoreNLPServer.DEFAULT_KEY, null, "variable", unexpected));
  }

  @Test
  public void testAskForKeyPassword(@TempDir Path dir) throws IOException, GeneralSecurityException {
    String key = writeKeystore(dir.resolve("sesame.jks"), "JKS", "sesame", "sesame");
    Iterator<String> answers = Arrays.asList("wrong", "", "sesame").iterator();
    assertEquals("sesame", StanfordCoreNLPServer.findKeyPassword(key, null, null, () -> answers.next().toCharArray()));

    // gives up after three wrong answers
    AtomicInteger asked = new AtomicInteger();
    StanfordCoreNLPServer.findKeyPassword(key, null, null, () -> {
        asked.incrementAndGet();
        return "wrong".toCharArray();
      });
    assertEquals(3, asked.get());

    // with no terminal, there is no password to use
    String password = StanfordCoreNLPServer.findKeyPassword(key, null, null, () -> null);
    assertThrows(IOException.class, () -> StanfordCoreNLPServer.loadSSLContext(key, password));
  }

  @Test
  public void testSSLKeyDifferentPasswords(@TempDir Path dir) throws IOException, GeneralSecurityException {
    String key = writeKeystore(dir.resolve("different.jks"), "JKS", "sesame", "something-else");
    KeyStoreException e = assertThrows(KeyStoreException.class, () -> StanfordCoreNLPServer.loadSSLContext(key, "sesame"));
    assertTrue(e.getMessage().contains("different password"), e.getMessage());
  }

  /** With only a certificate, the server could start but not accept any connections */
  @Test
  public void testSSLKeyWithoutPrivateKey(@TempDir Path dir) throws IOException, GeneralSecurityException {
    String key = writeKeystore(dir.resolve("certificate.jks"), "JKS", "sesame", null);
    KeyStoreException e = assertThrows(KeyStoreException.class, () -> StanfordCoreNLPServer.loadSSLContext(key, "sesame"));
    assertTrue(e.getMessage().contains("does not have a private key"), e.getMessage());
  }

  @Test
  public void testNormalizeUriContext() {
    assertEquals("", StanfordCoreNLPServer.normalizeUriContext(""));
    assertEquals("", StanfordCoreNLPServer.normalizeUriContext("/"));
    for (String context : new String[] { "/nlp", "/nlp/", "nlp", "nlp/" }) {
      assertEquals("/nlp", StanfordCoreNLPServer.normalizeUriContext(context));
    }
    assertEquals("/tools/nlp", StanfordCoreNLPServer.normalizeUriContext("/tools/nlp/"));
  }

  @Test
  public void testGetCharset() {
    String[] latin1 = {
      "text/plain;charset=iso-8859-1",
      "text/plain; charset=iso-8859-1",
      "text/plain; charset=ISO-8859-1; format=flowed",
      "text/plain; format=flowed; Charset=\"iso-8859-1\"",
      "text/plain ; charset = latin1",
    };
    for (String contentType : latin1) {
      assertEquals("ISO-8859-1", StanfordCoreNLPServer.getCharset(contentType, "UTF-8"), contentType);
    }
    assertEquals("UTF-8", StanfordCoreNLPServer.getCharset("text/plain; charset=utf-8", "ISO-8859-1"));

    String[] unspecified = { null, "", "text/plain", "text/plain; charset", "text/plain; charset=",
                             "text/plain; charset=foo", "text/plain; charset=???", "text/plain; notcharset=utf-8" };
    for (String contentType : unspecified) {
      assertEquals("ISO-8859-1", StanfordCoreNLPServer.getCharset(contentType, "ISO-8859-1"), contentType);
    }
  }
}
