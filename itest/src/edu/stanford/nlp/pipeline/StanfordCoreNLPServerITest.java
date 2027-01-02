package edu.stanford.nlp.pipeline;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import org.junit.Assert;
import org.junit.Assume;

import edu.stanford.nlp.io.IOUtils;
import edu.stanford.nlp.io.RuntimeIOException;
import edu.stanford.nlp.ling.CoreAnnotation;
import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.trees.Tree;
import edu.stanford.nlp.util.CoreMap;
import edu.stanford.nlp.util.Pair;
import edu.stanford.nlp.util.PropertiesUtils;
import edu.stanford.nlp.util.RuntimeInterruptedException;
import edu.stanford.nlp.util.StringUtils;

/**
 * Test launching a server and running a few random commands
 */
public class StanfordCoreNLPServerITest {

  static StanfordCoreNLPServer server;
  static int port;

  @Rule
  public TemporaryFolder tempFolder = new TemporaryFolder();

  @BeforeClass
  public static void launchServer() throws IOException {
    String[] args = { "-port", "0", "-preload", "tokenize,ssplit,pos,parse" };

    server = StanfordCoreNLPServer.launchServer(args);
    port = server.getServer().get().getAddress().getPort();
    System.out.println("Server running on port " + port);
  }

  @Test
  public void testLive() {
    String result = IOUtils.slurpURLNoExceptions("http://localhost:" + port + "/live");
    Assert.assertNotNull(result);
    Assert.assertEquals("live", result.trim());
  }

  @Test
  public void testReady() {
    String result = IOUtils.slurpURLNoExceptions("http://localhost:" + port + "/ready");
    Assert.assertNotNull(result);
    Assert.assertEquals("ready", result.trim());
  }

  private static final String DEMO_DIR = "edu/stanford/nlp/pipeline/demo/";

  /** Files the server offers under a different name from the one in the demo directory */
  private static final Map<String, String> RENAMED_WEB_FILES =
    Map.of("Liberation_Sans-Regular.ttf", "LiberationSans-Regular.ttf",
           "PT_Sans-Caption-Web-Regular.ttf", "PTSansCaption-Regular.ttf");

  /** How each type of web file refers to other files */
  private static final Map<String, Pattern> WEB_REFERENCES =
    Map.of("html", Pattern.compile("<(?:script|img)\\b[^>]*?\\bsrc=[\"']([^\"']+)|<link\\b[^>]*?\\bhref=[\"']([^\"']+)"),
           "js", Pattern.compile("[\"']((?:\\./|static/)[\\w./@-]+\\.(?:js|css|ttf|png|gif))[\"']"),
           "css", Pattern.compile("url\\([\"']?([^\"')]+)"));

  /** The start of the expected Content-type for each type of web file.  Fonts work with any type */
  private static final Map<String, String> WEB_CONTENT_TYPES =
    Map.of("html", "text/html",
           "js", "application/javascript",
           "css", "text/css",
           "png", "image/png",
           "gif", "image/gif",
           "ico", "image/x-icon");

  /** The files used by one web file.  Images which are inside the file itself, as data URLs, are left out */
  private static Set<URI> webReferences(String extension, byte[] contents, URI base) {
    Set<URI> references = new LinkedHashSet<>();
    Pattern pattern = WEB_REFERENCES.get(extension);
    if (pattern == null) {
      return references;
    }
    Matcher matcher = pattern.matcher(new String(contents, StandardCharsets.UTF_8));
    while (matcher.find()) {
      String reference = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
      if ( ! reference.startsWith("data:")) {
        references.add(base.resolve(reference));
      }
    }
    return references;
  }

  /**
   * The contents of a web file, without the versions at the end of the addresses of other files,
   * such as "corenlp-brat.css?v=0123456789abcdef".  The server fills those in
   */
  private static byte[] withoutVersions(String extension, byte[] contents) {
    if ( ! extension.equals("html") && ! extension.equals("js")) {
      return contents;
    }
    String text = new String(contents, StandardCharsets.UTF_8);
    return text.replaceAll("\\?v[\\w.=]+(?=[\"'])", "").getBytes(StandardCharsets.UTF_8);
  }

  /**
   * The server should have each file used by its web page, with the same contents as the original
   * other than the versions in the addresses of other files.
   *<br>
   * The page should not load anything from other servers, so that it works without an internet connection.
   *<br>
   * The files are found by following the references from the page itself, so a new file used by
   * the page is tested without changing this test.
   */
  @Test
  public void testWebFiles() throws IOException, InterruptedException {
    checkWebFiles(URI.create("http://localhost:" + port + "/"));
  }

  /** Check the web page at a URL, which should end with a slash */
  private static void checkWebFiles(URI base) throws IOException, InterruptedException {
    HttpClient client = HttpClient.newHttpClient();
    Set<String> seen = new LinkedHashSet<>();
    Deque<String> todo = new ArrayDeque<>();
    seen.add(base.getPath());
    todo.add(base.getPath());
    List<String> errors = new ArrayList<>();
    while ( ! todo.isEmpty()) {
      String path = todo.remove();
      String name = path.equals(base.getPath()) ? "corenlp-brat.html" : path.substring(path.lastIndexOf('/') + 1);
      name = RENAMED_WEB_FILES.getOrDefault(name, name);
      String extension = name.substring(name.lastIndexOf('.') + 1);

      byte[] expected;
      try (InputStream is = StanfordCoreNLPServer.class.getClassLoader().getResourceAsStream(DEMO_DIR + name)) {
        if (is == null) {
          errors.add(path + " is used by the web page, but there is no " + DEMO_DIR + name);
          continue;
        }
        expected = is.readAllBytes();
      }

      HttpResponse<byte[]> response = client.send(HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(30)).build(),
                                                  HttpResponse.BodyHandlers.ofByteArray());
      if (response.statusCode() != HttpURLConnection.HTTP_OK) {
        errors.add(path + " returned status " + response.statusCode());
      } else {
        if ( ! Arrays.equals(withoutVersions(extension, expected), withoutVersions(extension, response.body()))) {
          errors.add(path + " does not have the contents of " + name);
        }
        String contentType = response.headers().firstValue("Content-type").orElse("");
        if ( ! contentType.startsWith(WEB_CONTENT_TYPES.getOrDefault(extension, ""))) {
          errors.add(path + " has the content type \"" + contentType + "\"");
        }
      }

      for (URI reference : webReferences(extension, expected, base)) {
        if ( ! base.getAuthority().equals(reference.getAuthority())) {
          errors.add(path + " uses a file from another server: " + reference);
        } else if (seen.add(reference.getPath())) {
          todo.add(reference.getPath());
        }
      }
    }
    Assert.assertTrue(String.join("\n", errors), errors.isEmpty());
    // make sure the references were found, including those in the javascript
    Assert.assertTrue(seen.toString(), seen.contains(base.getPath() + "corenlp-brat.js"));
    Assert.assertTrue(seen.toString(), seen.contains(base.getPath() + "visualizer.js"));
  }

  /**
   * If the port is already in use, the server should say so and exit with an error,
   * even if the status port is free.  It should leave the shutdown key alone, as that
   * belongs to the server which is using the port.
   */
  @Test
  public void testPortInUse() throws IOException, InterruptedException {
    int statusPort;
    try (ServerSocket unused = new ServerSocket(0)) {
      statusPort = unused.getLocalPort();
    }
    File tmpdir = tempFolder.newFolder();
    Path keyFile = tmpdir.toPath().resolve(StanfordCoreNLPServer.SHUTDOWN_KEY_FILE);
    Files.write(keyFile, "otherkey".getBytes(StandardCharsets.UTF_8));
    File log = tempFolder.newFile("server.log");
    // the exit status is only visible from a separate process
    Process process = new ProcessBuilder(new File(System.getProperty("java.home"), "bin/java").getPath(),
                                         "-cp", System.getProperty("java.class.path"),
                                         "-Djava.io.tmpdir=" + tmpdir.getPath(),
                                         StanfordCoreNLPServer.class.getName(),
                                         "-port", Integer.toString(port), "-status_port", Integer.toString(statusPort))
      .redirectErrorStream(true).redirectOutput(log).start();
    try {
      Assert.assertTrue("The server did not exit", process.waitFor(60, TimeUnit.SECONDS));
    } finally {
      process.destroyForcibly();
    }
    String output = IOUtils.slurpFile(log);
    Assert.assertEquals(output, 1, process.exitValue());
    Assert.assertTrue(output, output.contains("Could not listen on port " + port));
    Assert.assertTrue("The shutdown key was removed", Files.exists(keyFile));
    Assert.assertEquals("otherkey", IOUtils.slurpFile(keyFile.toFile()).trim());
  }

  /** If something throws an Error, such as when out of memory, the client should get a response */
  @Test
  public void testUnexpectedError() throws IOException {
    StanfordCoreNLPServer brokenServer = new StanfordCoreNLPServer(PropertiesUtils.asProperties("server_id", "broken"));
    brokenServer.serverPort = 0;
    brokenServer.statusPort = 0;
    try {
      brokenServer.run(Optional.empty(), props -> { throw new OutOfMemoryError("pretend"); }, res -> {},
                       new StanfordCoreNLPServer.FileHandler("edu/stanford/nlp/pipeline/demo/corenlp-brat.html"),
                       false, new AtomicBoolean(false));
      int brokenPort = brokenServer.getServer().get().getAddress().getPort();
      for (String path : new String[] { "/", "/tokensregex", "/semgrex", "/tregex", "/scenegraph" }) {
        URL url = new URL("http", "localhost", brokenPort, path + "?pattern=x&" + propsQuery("annotators", "tokenize"));
        Pair<Integer, String> result = postForStatus(url, "The dog ate a fish".getBytes("utf-8"));
        Assert.assertEquals(path, Integer.valueOf(HttpURLConnection.HTTP_INTERNAL_ERROR), result.first());
        Assert.assertEquals(path, "java.lang.OutOfMemoryError: pretend", result.second());
      }
    } finally {
      brokenServer.getServer().ifPresent(s -> s.stop(0));
    }
  }

  /** An annotator which takes too long if the text is "slow", and otherwise runs out of memory */
  public static class BrokenAnnotator implements Annotator {
    public BrokenAnnotator(String name, Properties props) { }

    @Override
    public void annotate(Annotation annotation) {
      if (annotation.get(CoreAnnotations.TextAnnotation.class).equals("slow")) {
        try {
          Thread.sleep(2000);
        } catch (InterruptedException e) {
          throw new RuntimeInterruptedException(e);
        }
      } else {
        throw new OutOfMemoryError("pretend");
      }
    }

    @Override
    public Set<Class<? extends CoreAnnotation>> requirementsSatisfied() {
      return Collections.emptySet();
    }

    @Override
    public Set<Class<? extends CoreAnnotation>> requires() {
      return Collections.emptySet();
    }
  }

  /** The pattern endpoints should only say there was a timeout if there was one */
  @Test
  public void testErrorIsNotTimeout() throws IOException {
    File propsFile = tempFolder.newFile("broken.props");
    Files.write(propsFile.toPath(),
                ("customAnnotatorClass.broken = " + BrokenAnnotator.class.getName() + "\n").getBytes(StandardCharsets.UTF_8));

    // launchServer fills these static options, so put them back afterwards for the shared server
    String oldPropertiesPath = StanfordCoreNLPServer.serverPropertiesPath;
    String oldPreload = StanfordCoreNLPServer.preloadedAnnotators;
    StanfordCoreNLPServer brokenServer = null;
    try {
      String[] args = { "-port", "0", "-preload", "tokenize", "-serverProperties", propsFile.getAbsolutePath() };
      brokenServer = StanfordCoreNLPServer.launchServer(args);
      int brokenPort = brokenServer.getServer().get().getAddress().getPort();
      String[] queries = { "/tokensregex?pattern=dog&", "/semgrex?pattern=" + URLEncoder.encode("{}", "utf-8") + "&", "/tregex?pattern=NP&" };
      for (String query : queries) {
        URL url = new URL("http", "localhost", brokenPort, query + propsQuery("annotators", "tokenize,broken"));
        Pair<Integer, String> result = postForStatus(url, "dog".getBytes("utf-8"));
        Assert.assertEquals(query, Integer.valueOf(HttpURLConnection.HTTP_INTERNAL_ERROR), result.first());
        Assert.assertEquals(query, "java.lang.OutOfMemoryError: pretend", result.second());

        url = new URL("http", "localhost", brokenPort, query + propsQuery("annotators", "tokenize,broken", "timeout", "100"));
        result = postForStatus(url, "slow".getBytes("utf-8"));
        Assert.assertEquals(query, Integer.valueOf(HttpURLConnection.HTTP_INTERNAL_ERROR), result.first());
        Assert.assertTrue(query + " -> " + result.second(), result.second().startsWith("Timeout "));
      }
    } finally {
      if (brokenServer != null) {
        brokenServer.getServer().ifPresent(s -> s.stop(0));
      }
      StanfordCoreNLPServer.serverPropertiesPath = oldPropertiesPath;
      StanfordCoreNLPServer.preloadedAnnotators = oldPreload;
    }
  }

  /**
   * Start a server as a separate process, as its log file can only be chosen when Java starts.
   */
  private Process startLoggedServer(File log, String... args) throws IOException {
    List<String> command = new ArrayList<>(Arrays.asList(
      new File(System.getProperty("java.home"), "bin/java").getPath(),
      "-cp", System.getProperty("java.class.path"),
      "-Djava.io.tmpdir=" + tempFolder.newFolder().getPath(),
      "-Dorg.slf4j.simpleLogger.logFile=" + log.getPath(),
      StanfordCoreNLPServer.class.getName(), "-port", "0"));
    command.addAll(Arrays.asList(args));
    return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(tempFolder.newFile("console.log")).start();
  }

  /** Wait for a server from startLoggedServer to be ready, and return its port */
  private static int waitForPort(Process process, File log) throws InterruptedException {
    Pattern listening = Pattern.compile("listening at .*:([0-9]+)");
    for (int i = 0; i < 300 && process.isAlive(); ++i) {
      Matcher matcher = listening.matcher(IOUtils.slurpFileNoExceptions(log));
      if (matcher.find()) {
        return Integer.parseInt(matcher.group(1));
      }
      Thread.sleep(100);
    }
    throw new AssertionError("The server did not start: " + IOUtils.slurpFileNoExceptions(log));
  }

  /** Unexpected errors should go to the slf4j log, rather than only to stderr */
  @Test
  public void testLogsUnexpectedError() throws IOException, InterruptedException {
    File log = tempFolder.newFile("slf4j.log");
    Process process = startLoggedServer(log);
    try {
      // the properties are missing the closing bracket
      URL url = new URL("http", "localhost", waitForPort(process, log), "/tregex?pattern=NP&properties=%7Bbad");
      Pair<Integer, String> result = postForStatus(url, "The dog ate a fish".getBytes("utf-8"));
      Assert.assertEquals(result.second(), Integer.valueOf(HttpURLConnection.HTTP_INTERNAL_ERROR), result.first());
      // the server logs the error before responding
      Assert.assertTrue(IOUtils.slurpFile(log).contains(result.second()));
    } finally {
      process.destroyForcibly();
    }
  }

  /** The log should explain which request is using up the threads, and why the server exited */
  @Test
  public void testLogsTimeoutAndShutdown() throws IOException, InterruptedException {
    File propsFile = tempFolder.newFile("broken.props");
    Files.write(propsFile.toPath(),
                ("customAnnotatorClass.broken = " + BrokenAnnotator.class.getName() + "\n").getBytes(StandardCharsets.UTF_8));
    File log = tempFolder.newFile("slf4j.log");
    Process process = startLoggedServer(log, "-threads", "1", "-serverProperties", propsFile.getPath());
    try {
      int loggedPort = waitForPort(process, log);
      String query = "/tokensregex?pattern=" + URLEncoder.encode("dog\ncat", "utf-8") + "&" +
        propsQuery("annotators", "tokenize,broken", "timeout", "100");
      URL url = new URL("http", "localhost", loggedPort, query);
      // the first request has extra time to load the pipeline, so do not use it to test the timeout
      postForStatus(url, "dog".getBytes("utf-8"));
      Pair<Integer, String> result = postForStatus(url, "slow".getBytes("utf-8"));
      Assert.assertTrue(result.second(), result.second().startsWith("Timeout "));

      String logged = IOUtils.slurpFile(log);
      Assert.assertTrue(logged, logged.contains("/tokensregex call w/annotators tokenize,broken and pattern dog cat"));
      Assert.assertTrue(logged, logged.contains("1 of 1 threads are in use"));
      Assert.assertTrue(logged, Pattern.compile("0 seconds on \\[.*\\] /tokensregex, now in .*BrokenAnnotator").matcher(logged).find());

      Assume.assumeTrue("needs POSIX signals", new File("/bin/sh").canExecute());
      process.destroy();
      Assert.assertTrue("The server did not exit", process.waitFor(60, TimeUnit.SECONDS));
      logged = IOUtils.slurpFile(log);
      Assert.assertTrue(logged, logged.contains("Received SIGTERM"));
    } finally {
      process.destroyForcibly();
    }
  }

  private static boolean initialized = false;

  /** Notices if a request runs any code from a class which it should not be able to use */
  public static class NotForClients {
    static {
      initialized = true;
    }
  }

  /** A client should not be able to run Java code by using an expression in a TokensRegex pattern */
  @Test
  public void testTokensRegexExpressions() throws IOException {
    byte[] message = "The dog ate a fish".getBytes("utf-8");
    String[] refused = {
      "[ {{ word.getClass() }} ]",
      "[ {{ ENV.getVariables() }} ]",
      "[ {{ word == { type:\"CLASS\", value:\"" + NotForClients.class.getName() + "\" } }} ]",
    };
    for (String pattern : refused) {
      String encoded = URLEncoder.encode(pattern, "utf-8");
      URL url = new URL("http", "localhost", port, "/tokensregex?pattern=" + encoded + "&" + propsQuery("annotators", "tokenize"));
      Pair<Integer, String> result = postForStatus(url, message);
      Assert.assertEquals(pattern + " -> " + result.second(), Integer.valueOf(HttpURLConnection.HTTP_BAD_REQUEST), result.first());
      Assert.assertTrue(result.second(), result.second().contains("TokensRegex expressions are not allowed to use"));

      // this property is also compiled as a TokensRegex pattern
      url = new URL("http", "localhost", port, "/?annotators=tokenize&ssplit.boundaryMultiTokenRegex=" + encoded);
      result = postForStatus(url, message);
      Assert.assertEquals(pattern + " -> " + result.second(), Integer.valueOf(HttpURLConnection.HTTP_INTERNAL_ERROR), result.first());
      Assert.assertTrue(result.second(), result.second().contains("TokensRegex expressions are not allowed to use"));
    }
    Assert.assertFalse(initialized);

    String allowed = URLEncoder.encode("[ {{ word.toUpperCase() == \"DOG\" }} ]", "utf-8");
    URL url = new URL("http", "localhost", port, "/tokensregex?pattern=" + allowed + "&" + propsQuery("annotators", "tokenize"));
    Pair<Integer, String> result = postForStatus(url, message);
    Assert.assertEquals(result.second(), Integer.valueOf(HttpURLConnection.HTTP_OK), result.first());
    Assert.assertTrue(result.second(), result.second().contains("\"dog\""));
  }

  /** A request to the wrong path should explain which path to use, and how to change it */
  @Test
  public void testUnknownPath() throws IOException {
    URL url = new URL("http", "localhost", port, "/corenlp?" + propsQuery("annotators", "tokenize"));
    Pair<Integer, String> result = postForStatus(url, "The dog ate a fish".getBytes("utf-8"));
    Assert.assertEquals(result.second(), Integer.valueOf(HttpURLConnection.HTTP_NOT_FOUND), result.first());
    Assert.assertTrue(result.second(), result.second().contains("requests sent to / "));
    Assert.assertTrue(result.second(), result.second().contains("-uriContext"));
  }

  /** The offsets should match the text exactly as it was sent, including any whitespace at the start */
  @Test
  public void testLeadingWhitespace() throws IOException {
    String text = " \n Samsung\nis a company.\n";
    URL url = new URL("http", "localhost", port, "/?" + propsQuery("annotators", "tokenize", "outputFormat", "json"));
    Pair<Integer, String> result = postForStatus(url, text.getBytes("utf-8"));
    Assert.assertEquals(result.second(), Integer.valueOf(HttpURLConnection.HTTP_OK), result.first());

    Matcher matcher = Pattern.compile("\"originalText\": \"([^\"]*)\",\\s*\"characterOffsetBegin\": ([0-9]+),\\s*\"characterOffsetEnd\": ([0-9]+)").matcher(result.second());
    List<String> words = new ArrayList<>();
    while (matcher.find()) {
      words.add(matcher.group(1));
      Assert.assertEquals(matcher.group(1), text.substring(Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3))));
    }
    Assert.assertEquals(Arrays.asList("Samsung", "is", "a", "company", "."), words);
  }

  /** With -uriContext, the web page and the requests should all work under that path */
  @Test
  public void testUriContext() throws IOException, InterruptedException {
    String oldPreload = StanfordCoreNLPServer.preloadedAnnotators;
    StanfordCoreNLPServer contextServer = null;
    try {
      String[] args = { "-port", "0", "-preload", "tokenize,ssplit", "-uriContext", "/nlp" };
      contextServer = StanfordCoreNLPServer.launchServer(args);
      int contextPort = contextServer.getServer().get().getAddress().getPort();
      URI base = URI.create("http://localhost:" + contextPort + "/nlp/");
      checkWebFiles(base);

      // without the slash, a browser would look for the files of the page in the wrong place
      HttpClient client = HttpClient.newHttpClient();
      HttpResponse<String> response = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + contextPort + "/nlp?a=b")).timeout(Duration.ofSeconds(30)).build(),
                                                  HttpResponse.BodyHandlers.ofString());
      Assert.assertEquals(HttpURLConnection.HTTP_MOVED_TEMP, response.statusCode());
      Assert.assertEquals(base.resolve("?a=b"), response.uri().resolve(response.headers().firstValue("Location").get()));

      // crawlers only look for this at the root
      response = client.send(HttpRequest.newBuilder(base.resolve("/robots.txt")).timeout(Duration.ofSeconds(30)).build(),
                             HttpResponse.BodyHandlers.ofString());
      Assert.assertEquals(HttpURLConnection.HTTP_OK, response.statusCode());
      Assert.assertTrue(response.body(), response.body().contains("Disallow: /nlp/tregex\n"));

      byte[] message = "The dog ate a fish".getBytes("utf-8");
      String properties = propsQuery("annotators", "tokenize,ssplit", "outputFormat", "json");
      // annotation requests do not need the slash
      for (String path : new String[] { "/nlp?", "/nlp/?", "/nlp/tokensregex?pattern=dog&" }) {
        Pair<Integer, String> result = postForStatus(new URL("http", "localhost", contextPort, path + properties), message);
        Assert.assertEquals(path + " -> " + result.second(), Integer.valueOf(HttpURLConnection.HTTP_OK), result.first());
        Assert.assertTrue(path + " -> " + result.second(), result.second().contains("\"dog\""));
      }
      for (String path : new String[] { "/?", "/nlp2?", "/nlp/other?" }) {
        Pair<Integer, String> result = postForStatus(new URL("http", "localhost", contextPort, path + properties), message);
        Assert.assertEquals(path + " -> " + result.second(), Integer.valueOf(HttpURLConnection.HTTP_NOT_FOUND), result.first());
      }
    } finally {
      if (contextServer != null) {
        contextServer.getServer().ifPresent(s -> s.stop(0));
      }
      // launchServer fills this static option, so put it back afterwards for the shared server
      StanfordCoreNLPServer.preloadedAnnotators = oldPreload;
    }
  }


  @Test
  public void testClient() {
    String query = "The dog ate a fish";
    Properties props = new Properties();
    props.setProperty("annotators", "tokenize,ssplit,pos,parse");
    StanfordCoreNLPClient client = new StanfordCoreNLPClient(props, "http://localhost", port);
    // if something goes wrong, we don't want the unittest waiting forever for a response
    client.setTimeoutMilliseconds(30 * 1000);
    Annotation annotation = client.process(query);
    Throwable t = annotation.get(CoreAnnotations.ExceptionAnnotation.class);
    Assert.assertNull(t);

    List<CoreMap> sentences = annotation.get(CoreAnnotations.SentencesAnnotation.class);
    Assert.assertEquals(1, sentences.size());
  }

  @Test
  public void testClientFailure() {
    String query = "The dog ate a fish";
    Properties props = new Properties();
    props.setProperty("annotators", "tokenize,ssplit,pos,parse");
    //StanfordCoreNLPClient client = new StanfordCoreNLPClient(props, "http://localhost", port);
    StanfordCoreNLPClient client = new StanfordCoreNLPClient(props, "localhost", port);
    client.setTimeoutMilliseconds(1000);
    Annotation annotation = client.process(query);
    Throwable t = annotation.get(CoreAnnotations.ExceptionAnnotation.class);
    Assert.assertNotNull(t);
  }

  public InputStream postURL(URL serverURL, byte[] message) throws IOException {
    URLConnection connection = serverURL.openConnection();
    connection.setDoOutput(true);
    connection.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
    connection.setRequestProperty("Accept-Charset", "utf-8");
    connection.setRequestProperty("User-Agent", StanfordCoreNLPServerITest.class.getName());
    connection.setConnectTimeout(30 * 1000);
    connection.setReadTimeout(30 * 1000);
    ((HttpURLConnection) connection).setRequestMethod("POST");

    connection.connect();
    connection.getOutputStream().write(message);
    connection.getOutputStream().flush();
    return connection.getInputStream();
  }

  public String slurpURL(URL serverURL, byte[] message) throws IOException {
    InputStream in = postURL(serverURL, message);
    String response = IOUtils.slurpInputStream(in, "utf-8");
    return response;
  }

  /**
   * POST to the server and return the HTTP status code along with the response body,
   * reading the error stream for non-2xx responses.
   */
  public Pair<Integer, String> postForStatus(URL serverURL, byte[] message) throws IOException {
    HttpURLConnection connection = (HttpURLConnection) serverURL.openConnection();
    connection.setDoOutput(true);
    connection.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
    connection.setConnectTimeout(30 * 1000);
    connection.setReadTimeout(30 * 1000);
    connection.setRequestMethod("POST");
    connection.getOutputStream().write(message);
    connection.getOutputStream().flush();
    int status = connection.getResponseCode();
    InputStream in = (status >= 400) ? connection.getErrorStream() : connection.getInputStream();
    String body = (in == null) ? "" : IOUtils.slurpInputStream(in, "utf-8");
    return Pair.makePair(status, body);
  }

  /**
   * Model paths given by the client go to loaders which download URLs and deserialize them,
   * so the server must refuse URLs and network paths in request properties on every endpoint.
   * The URLs here point at a closed port so nothing is fetched even if the check fails.
   */
  @Test
  public void testRejectsRemoteModelPaths() throws IOException {
    byte[] message = "The dog ate a fish".getBytes("utf-8");

    Properties props = new Properties();
    props.setProperty("annotators", "tokenize,ssplit,pos");
    props.setProperty("pos.model", "http://localhost:1/evil.ser.gz");
    String encodedProps = URLEncoder.encode(PropertiesUtils.propsAsJsonString(props), "utf-8");

    List<String> paths = new ArrayList<>(Arrays.asList(
      "/?properties=" + encodedProps,
      "/?annotators=tokenize,ssplit,pos&pos.model=" + URLEncoder.encode("jar:http://localhost:1/evil.jar!/x", "utf-8"),
      "/tregex?pattern=NN&properties=" + encodedProps,
      "/semgrex?pattern=" + URLEncoder.encode("{}", "utf-8") + "&properties=" + encodedProps));
    if (File.separatorChar == '\\') {
      // UNC paths only reach the network on Windows
      paths.add("/?annotators=tokenize,ssplit,pos&pos.model=" + URLEncoder.encode("\\\\host\\share\\evil.ser.gz", "utf-8"));
    }
    for (String path : paths) {
      Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, path), message);
      Assert.assertEquals(path, Integer.valueOf(HttpURLConnection.HTTP_BAD_REQUEST), result.first());
      Assert.assertTrue(path + " -> " + result.second(), result.second().contains("does not accept URLs"));
    }

    // a tokensregex pattern is free text and may legitimately mention a URL
    Properties plainProps = new Properties();
    plainProps.setProperty("annotators", "tokenize,ssplit");
    String path = "/tokensregex?pattern=" + URLEncoder.encode("/http:\\/\\/.*/", "utf-8") +
                  "&properties=" + URLEncoder.encode(PropertiesUtils.propsAsJsonString(plainProps), "utf-8");
    Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, path),
                                                 "see http://x.org now".getBytes("utf-8"));
    Assert.assertEquals(Integer.valueOf(HttpURLConnection.HTTP_OK), result.first());
    Assert.assertTrue(result.second(), result.second().contains("http://x.org"));
  }

  /** Build a properties= query string from alternating keys and values */
  private static String propsQuery(String ... keysAndValues) throws IOException {
    Properties props = new Properties();
    for (int i = 0; i < keysAndValues.length; i += 2) {
      props.setProperty(keysAndValues[i], keysAndValues[i + 1]);
    }
    return "properties=" + URLEncoder.encode(PropertiesUtils.propsAsJsonString(props), "utf-8");
  }

  /**
   * Properties such as customAnnotatorClass.*, outputSerializer, and customOutputter name classes
   * which get constructed by reflection, so the server must refuse class names from clients.
   * Without that, customAnnotatorClass.PATH=java.io.FileOutputStream truncates PATH.
   */
  @Test
  public void testRejectsClientClassNames() throws IOException {
    File victim = tempFolder.newFile("victim.txt");
    Files.write(victim.toPath(), "important data".getBytes(StandardCharsets.UTF_8));
    String victimPath = victim.getAbsolutePath();
    byte[] message = "The dog ate a fish".getBytes("utf-8");

    String[] queries = {
      propsQuery("annotators", "tokenize,ssplit," + victimPath,
                 "customAnnotatorClass." + victimPath, "java.io.FileOutputStream"),
      // nested class given with a dot instead of a $
      propsQuery("annotators", "tokenize,ssplit,x", "customAnnotatorClass.x", "java.util.AbstractMap.SimpleEntry"),
      // a real Annotator, but not one the server was configured with
      propsQuery("annotators", "tokenize,ssplit,x", "customAnnotatorClass.x", "edu.stanford.nlp.pipeline.CleanXmlAnnotator"),
      propsQuery("annotators", "tokenize,ssplit", "outputFormat", "custom", "customOutputter", "java.lang.Thread"),
      propsQuery("annotators", "tokenize,ssplit", "outputFormat", "serialized", "outputSerializer", "java.util.ArrayList"),
    };
    for (String query : queries) {
      Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, "/?" + query), message);
      Assert.assertEquals(query, Integer.valueOf(HttpURLConnection.HTTP_BAD_REQUEST), result.first());
      Assert.assertTrue(query + " -> " + result.second(), result.second().contains("does not accept class names"));
    }
    Assert.assertEquals("important data", new String(Files.readAllBytes(victim.toPath()), StandardCharsets.UTF_8));

    // Stanza and other clients ask for the protobuf serializer by name
    String query = propsQuery("annotators", "tokenize,ssplit", "outputFormat", "serialized",
                              "serializer", "edu.stanford.nlp.pipeline.ProtobufAnnotationSerializer");
    Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, "/?" + query), message);
    Assert.assertEquals(Integer.valueOf(HttpURLConnection.HTTP_OK), result.first());
  }

  /**
   * Values which merely start with a backslash, such as a regex, are not network paths.
   * {@link StringUtils#decodeMap} keeps the backslash escapes of JSON strings, so a client
   * sending the regex {@code \.|[!?]} has it arrive as {@code \\.|[!?]}.
   */
  @Test
  public void testAcceptsBackslashRegex() throws IOException {
    String query = propsQuery("annotators", "tokenize,ssplit", "outputFormat", "conll",
                              "ssplit.boundaryTokenRegex", "\\.|[!?]");
    Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, "/?" + query),
                                                 "One. Two! Three".getBytes("utf-8"));
    Assert.assertEquals(result.second(), Integer.valueOf(HttpURLConnection.HTTP_OK), result.first());
  }

  /**
   * With parse.type=charniak, the parser runs parse.model as a program in parse.executable,
   * so a client which could set those could run /bin/sh with a command in the request text.
   */
  @Test
  public void testRejectsCharniakSettings() throws IOException {
    File marker = new File(tempFolder.getRoot(), "charniak-marker");
    byte[] message = ("x ; touch " + marker.getAbsolutePath() + " ; #").getBytes("utf-8");
    String dir = tempFolder.getRoot().getAbsolutePath();

    String[] queries = {
      propsQuery("annotators", "tokenize,ssplit,parse", "parse.type", "charniak",
                 "parse.model", "/bin/sh", "parse.executable", dir),
      propsQuery("annotators", "tokenize,ssplit", "parse.type", "charniak"),
      propsQuery("annotators", "tokenize,ssplit", "parse.executable", dir),
    };
    for (String query : queries) {
      Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, "/?" + query), message);
      Assert.assertEquals(query, Integer.valueOf(HttpURLConnection.HTTP_BAD_REQUEST), result.first());
      Assert.assertTrue(query + " -> " + result.second(), result.second().contains("does not accept Charniak parser settings"));
    }
    Assert.assertFalse(marker.exists());

    // the default parser can always be named
    String query = propsQuery("annotators", "tokenize,ssplit", "parse.type", "stanford");
    Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, "/?" + query), message);
    Assert.assertEquals(result.second(), Integer.valueOf(HttpURLConnection.HTTP_OK), result.first());
  }

  /**
   * A server configured to use Charniak still runs it, and clients may switch a request to the
   * Stanford parser, but may not change parse.model for a request which runs Charniak.
   * The "parser" here is a script which only creates a marker file, so the parse itself fails.
   */
  @Test
  public void testServerConfiguredCharniak() throws IOException {
    Assume.assumeTrue("needs a POSIX shell", new File("/bin/sh").canExecute());
    File marker = new File(tempFolder.getRoot(), "configured-marker");
    File script = tempFolder.newFile("fake-charniak.sh");
    Files.write(script.toPath(), ("#!/bin/sh\ntouch " + marker.getAbsolutePath() + "\n").getBytes(StandardCharsets.UTF_8));
    Assert.assertTrue(script.setExecutable(true));
    File propsFile = tempFolder.newFile("charniak.props");
    Files.write(propsFile.toPath(),
                ("parse.type = charniak\n" +
                 "parse.model = " + script.getAbsolutePath() + "\n" +
                 "parse.executable = " + tempFolder.getRoot().getAbsolutePath() + "\n").getBytes(StandardCharsets.UTF_8));

    // launchServer fills these static options, so put them back afterwards for the shared server
    String oldPropertiesPath = StanfordCoreNLPServer.serverPropertiesPath;
    String oldPreload = StanfordCoreNLPServer.preloadedAnnotators;
    StanfordCoreNLPServer customServer = null;
    try {
      String[] args = { "-port", "0", "-preload", "tokenize,ssplit", "-serverProperties", propsFile.getAbsolutePath() };
      customServer = StanfordCoreNLPServer.launchServer(args);
      int customPort = customServer.getServer().get().getAddress().getPort();
      byte[] message = "The dog ate a fish".getBytes("utf-8");

      String[] refused = {
        propsQuery("annotators", "tokenize,ssplit,parse", "parse.model", "/bin/sh"),
        propsQuery("annotators", "tokenize,ssplit,parse", "parse.type", "charniak", "parse.model", "/bin/sh"),
      };
      for (String query : refused) {
        Pair<Integer, String> result = postForStatus(new URL("http", "localhost", customPort, "/?" + query), message);
        Assert.assertEquals(query + " -> " + result.second(), Integer.valueOf(HttpURLConnection.HTTP_BAD_REQUEST), result.first());
        Assert.assertTrue(result.second(), result.second().contains("does not accept Charniak parser settings"));
      }
      Assert.assertFalse(marker.exists());

      // a request may switch to the Stanford parser with a model of its choosing
      String stanfordModel = "edu/stanford/nlp/models/lexparser/englishPCFG.ser.gz";
      String[] stanford = {
        propsQuery("annotators", "tokenize,ssplit,parse", "parse.type", "stanford", "parse.model", stanfordModel),
        "parse.type=stanford&" + propsQuery("annotators", "tokenize,ssplit,parse", "parse.model", stanfordModel),
        "resetDefault=true&" + propsQuery("annotators", "tokenize,ssplit,parse", "parse.model", stanfordModel),
      };
      for (String query : stanford) {
        Pair<Integer, String> result = postForStatus(new URL("http", "localhost", customPort, "/?" + query), message);
        Assert.assertNotEquals(query + " -> " + result.second(), Integer.valueOf(HttpURLConnection.HTTP_BAD_REQUEST), result.first());
        Assert.assertFalse(query + " -> " + result.second(), result.second().contains("does not accept"));
      }
      Assert.assertFalse("switching to the Stanford parser should not run Charniak", marker.exists());

      String query = propsQuery("annotators", "tokenize,ssplit,parse");
      Pair<Integer, String> result = postForStatus(new URL("http", "localhost", customPort, "/?" + query), message);
      Assert.assertNotEquals(result.second(), Integer.valueOf(HttpURLConnection.HTTP_BAD_REQUEST), result.first());
      Assert.assertTrue("the configured program should have run", marker.exists());
    } finally {
      if (customServer != null) {
        customServer.getServer().ifPresent(s -> s.stop(0));
      }
      StanfordCoreNLPServer.serverPropertiesPath = oldPropertiesPath;
      StanfordCoreNLPServer.preloadedAnnotators = oldPreload;
    }
  }

  /** POST as a browser page on {@code origin} would, and return the response's Access-Control-Allow-Origin header */
  private static String corsHeaderFor(int serverPort, String origin) throws IOException, InterruptedException {
    URI uri = URI.create("http://localhost:" + serverPort + "/?" + propsQuery("annotators", "tokenize,ssplit"));
    HttpRequest request = HttpRequest.newBuilder(uri)
      .header("Content-Type", "text/plain; charset=utf-8")
      .header("Origin", origin)
      .POST(HttpRequest.BodyPublishers.ofString("The dog ate a fish"))
      .build();
    HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    Assert.assertEquals(HttpURLConnection.HTTP_OK, response.statusCode());
    return response.headers().firstValue("Access-Control-Allow-Origin").orElse(null);
  }

  /**
   * By default, no web page from another origin may read the server's responses.
   * With -corsOrigins, only the listed origins may.
   */
  @Test
  public void testCorsOrigins() throws IOException, InterruptedException {
    String oldCorsOrigins = StanfordCoreNLPServer.corsOrigins;
    String oldPreload = StanfordCoreNLPServer.preloadedAnnotators;
    StanfordCoreNLPServer corsServer = null;
    try {
      Assert.assertNull(corsHeaderFor(port, "https://evil.example"));

      String[] args = { "-port", "0", "-preload", "tokenize,ssplit", "-corsOrigins", "https://myapp.example" };
      corsServer = StanfordCoreNLPServer.launchServer(args);
      int corsPort = corsServer.getServer().get().getAddress().getPort();
      Assert.assertEquals("https://myapp.example", corsHeaderFor(corsPort, "https://myapp.example"));
      Assert.assertNull(corsHeaderFor(corsPort, "https://evil.example"));
    } finally {
      if (corsServer != null) {
        corsServer.getServer().ifPresent(s -> s.stop(0));
      }
      // launchServer fills these static options, so put them back afterwards for the shared server
      StanfordCoreNLPServer.corsOrigins = oldCorsOrigins;
      StanfordCoreNLPServer.preloadedAnnotators = oldPreload;
    }
  }

  /**
   * Model and dictionary loaders read local files, so the server must refuse file system paths
   * in the properties which name such files.  Otherwise a client could read the first line of
   * any file through the regexner error message, exhaust memory with /dev/zero, or deserialize
   * a local file.  Resources packaged in jars on the classpath, such as the default models, are
   * still allowed, and properties which do not name files are not checked at all.
   */
  @Test
  public void testRejectsServerFilePaths() throws IOException {
    File secret = tempFolder.newFile("secret.txt");
    Files.write(secret.toPath(), "SECRET-LINE-without-tabs\n".getBytes(StandardCharsets.UTF_8));
    byte[] message = "The dog ate a fish".getBytes("utf-8");

    List<String> mappings = new ArrayList<>(Arrays.asList(
      secret.getAbsolutePath(),
      // absolute paths are refused whether or not they exist, so the response does not say which files exist
      new File(tempFolder.getRoot(), "does-not-exist.txt").getAbsolutePath(),
      "edu/stanford/../../" + secret.getName(),
      // a UNC path on Windows, an absolute path elsewhere
      "//host/share/mapping.txt",
      "ignorecase=true," + secret.getAbsolutePath()));
    if (new File("/dev/zero").exists()) {
      mappings.add("/dev/zero");
    }
    for (String mapping : mappings) {
      String query = propsQuery("annotators", "tokenize,ssplit,regexner", "regexner.mapping", mapping);
      Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, "/?" + query), message);
      Assert.assertEquals(mapping, Integer.valueOf(HttpURLConnection.HTTP_BAD_REQUEST), result.first());
      Assert.assertTrue(mapping + " -> " + result.second(), result.second().contains("does not accept"));
      Assert.assertFalse(result.second(), result.second().contains("SECRET-LINE"));
    }

    String query = propsQuery("annotators", "tokenize,ssplit,pos", "pos.model", secret.getAbsolutePath());
    Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, "/?" + query), message);
    Assert.assertEquals(Integer.valueOf(HttpURLConnection.HTTP_BAD_REQUEST), result.first());
    Assert.assertTrue(result.second(), result.second().contains("does not accept file system paths"));

    // a model packaged in a jar on the classpath is not a file system path
    query = propsQuery("annotators", "tokenize,ssplit,pos",
                       "pos.model", "edu/stanford/nlp/models/pos-tagger/english-left3words-distsim.tagger");
    result = postForStatus(new URL("http", "localhost", port, "/?" + query), message);
    Assert.assertFalse(result.second(), result.second().contains("does not accept"));

    // properties which do not name files are not checked, even if the value exists as a directory
    query = propsQuery("annotators", "tokenize,ssplit", "ssplit.boundaryTokenRegex", ".");
    result = postForStatus(new URL("http", "localhost", port, "/?" + query), message);
    Assert.assertEquals(result.second(), Integer.valueOf(HttpURLConnection.HTTP_OK), result.first());
  }

  /**
   * A custom annotator registered in the server's own properties can be used by name,
   * and a client which resends the same customAnnotatorClass setting is also accepted.
   */
  @Test
  public void testServerConfiguredCustomAnnotator() throws IOException {
    File propsFile = tempFolder.newFile("server.props");
    Files.write(propsFile.toPath(),
                "customAnnotatorClass.myclean = edu.stanford.nlp.pipeline.CleanXmlAnnotator\n".getBytes(StandardCharsets.UTF_8));

    // launchServer fills these static options, so put them back afterwards for the shared server
    String oldPropertiesPath = StanfordCoreNLPServer.serverPropertiesPath;
    String oldPreload = StanfordCoreNLPServer.preloadedAnnotators;
    StanfordCoreNLPServer customServer = null;
    try {
      String[] args = { "-port", "0", "-preload", "tokenize,ssplit", "-serverProperties", propsFile.getAbsolutePath() };
      customServer = StanfordCoreNLPServer.launchServer(args);
      int customPort = customServer.getServer().get().getAddress().getPort();
      byte[] message = "<p>The dog ate a fish</p>".getBytes("utf-8");

      String[] queries = {
        propsQuery("annotators", "tokenize,myclean,ssplit", "outputFormat", "conll"),
        propsQuery("annotators", "tokenize,myclean,ssplit", "outputFormat", "conll",
                   "customAnnotatorClass.myclean", "edu.stanford.nlp.pipeline.CleanXmlAnnotator"),
      };
      for (String query : queries) {
        Pair<Integer, String> result = postForStatus(new URL("http", "localhost", customPort, "/?" + query), message);
        Assert.assertEquals(query + " -> " + result.second(), Integer.valueOf(HttpURLConnection.HTTP_OK), result.first());
        Assert.assertTrue(result.second(), result.second().contains("fish"));
      }
    } finally {
      if (customServer != null) {
        customServer.getServer().ifPresent(s -> s.stop(0));
      }
      StanfordCoreNLPServer.serverPropertiesPath = oldPropertiesPath;
      StanfordCoreNLPServer.preloadedAnnotators = oldPreload;
    }
  }

  /** A pattern which cannot be compiled is a mistake in the request, not an error in the server */
  @Test
  public void testRejectsBadPatterns() throws IOException {
    String[][] badPatterns = {
      { "/tokensregex", "[{word:/a/" },
      // a bad regex inside the pattern
      { "/tokensregex", "[{word:/[/}]" },
      { "/semgrex", "{pos:NN" },
      { "/semgrex", "{word:/[/}" },
      { "/tregex", "NP <<<< brown" },
      { "/tregex", "/[/" },
    };
    String properties = propsQuery("annotators", "tokenize,ssplit");
    for (String[] test : badPatterns) {
      String query = test[0] + "?pattern=" + URLEncoder.encode(test[1], "utf-8") + "&" + properties;
      Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, query),
                                                   "The dog ate a fish".getBytes("utf-8"));
      Assert.assertEquals(query + " -> " + result.second(), Integer.valueOf(HttpURLConnection.HTTP_BAD_REQUEST), result.first());
      Assert.assertTrue(query + " -> " + result.second(), result.second().contains("Exception: "));
    }
  }

  /** The server should read the text of a request using the charset in its Content-type */
  @Test
  public void testRequestCharset() throws IOException, InterruptedException {
    String text = "Un caf\u00e9 noir";
    HttpClient client = HttpClient.newHttpClient();
    URI uri = URI.create("http://localhost:" + port + "/?" + propsQuery("annotators", "tokenize,ssplit", "outputFormat", "json"));
    for (String charset : new String[] { "utf-8", "iso-8859-1", "utf-16" }) {
      HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30))
        .header("Content-Type", "text/plain; charset=" + charset)
        .POST(HttpRequest.BodyPublishers.ofByteArray(text.getBytes(charset))).build();
      HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      Assert.assertEquals(charset, HttpURLConnection.HTTP_OK, response.statusCode());
      Assert.assertTrue(charset + " -> " + response.body(), response.body().contains("\"caf\u00e9\""));
    }
  }

  /** Errors which quote text in other languages should arrive in one piece */
  @Test
  public void testErrorEncoding() throws IOException {
    // fox in Chinese, and an emoji
    String pattern = "\u72d0\u72f8 \uD83E\uDD8A (";
    String query = "/tregex?pattern=" + URLEncoder.encode(pattern, "utf-8") + "&" + propsQuery("annotators", "tokenize,ssplit");
    Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, query),
                                                 "The dog ate a fish".getBytes("utf-8"));
    Assert.assertEquals(result.second(), Integer.valueOf(HttpURLConnection.HTTP_BAD_REQUEST), result.first());
    Assert.assertTrue(result.second(), result.second().endsWith(pattern));
  }

  @Test
  public void testTregexJson() throws IOException {

    String expected="{\"sentences\":[{\"0\":{\"sentIndex\":0,\"characterOffsetBegin\":4,\"characterOffsetEnd\":7,\"match\":\"(NNdog)\\n\",\"spanString\":\"dog\",\"namedNodes\":[]},\"1\":{\"sentIndex\":0,\"characterOffsetBegin\":14,\"characterOffsetEnd\":18,\"match\":\"(NNfish)\\n\",\"spanString\":\"fish\",\"namedNodes\":[]}}]}".replaceAll(" ", "");

    String query = "The dog ate a fish";
    byte[] message = query.getBytes("utf-8");
    Properties props = new Properties();
    props.setProperty("annotators", "tokenize,ssplit,pos,parse");
    String queryParams = String.format("pattern=NN&properties=%s",
                                       URLEncoder.encode(PropertiesUtils.propsAsJsonString(props), "utf-8"));
    URL serverURL = new URL("http", "localhost", port, "/tregex?" + queryParams);
    String response = slurpURL(serverURL, message);

    Assert.assertEquals(expected, response.replaceAll(" ", "").replaceAll("\n", ""));
  }

  /**
   * A client can send trees it already has, in which case the server does not parse anything.
   * This is how Stanza's client sends trees.
   */
  @Test
  public void testTregexSerializedTrees() throws IOException {
    CoreNLPProtos.Document.Builder doc = CoreNLPProtos.Document.newBuilder().setText("The dog ate a fish");
    CoreNLPProtos.Sentence.Builder sentence = doc.addSentenceBuilder()
      .setSentenceIndex(0).setTokenOffsetBegin(0).setTokenOffsetEnd(5);
    for (String word : doc.getText().split(" ")) {
      sentence.addTokenBuilder().setWord(word).setValue(word).setAfter(" ");
    }
    // an unusual label shows that this tree was used, rather than parsing the text
    Tree tree = Tree.valueOf("(ROOT (S (ANIMAL (DT The) (NN dog)) (VP (VBD ate) (NP (DT a) (NN fish)))))");
    sentence.setParseTree(ProtobufAnnotationSerializer.toProto(tree));
    ByteArrayOutputStream message = new ByteArrayOutputStream();
    doc.build().writeDelimitedTo(message);

    String query = "/tregex?pattern=" + URLEncoder.encode("ANIMAL < NN=noun", "utf-8") +
      "&" + propsQuery("annotators", "tokenize,ssplit,pos,parse", "inputFormat", "serialized");
    Pair<Integer, String> result = postForStatus(new URL("http", "localhost", port, query), message.toByteArray());
    Assert.assertEquals(result.second(), Integer.valueOf(HttpURLConnection.HTTP_OK), result.first());

    String expected = "{\"sentences\":[{\"0\":{\"sentIndex\":0,\"match\":\"(ANIMAL(DTThe)(NNdog))\\n\",\"spanString\":\"Thedog\"," +
      "\"namedNodes\":[{\"noun\":{\"match\":\"(NNdog)\\n\",\"spanString\":\"dog\"}}]}}]}";
    Assert.assertEquals(expected, result.second().replaceAll("[ \n]", ""));
  }

  @Test
  public void testSemgrexJson() throws IOException {
    String expected="{ \"sentences\": [ { \"0\": { \"text\": \"ate\", \"begin\": 2, \"end\": 3, \"$verb\": { \"text\": \"ate\", \"begin\": 2, \"end\": 3 }, \"$obj\": { \"text\": \"fish\", \"begin\": 4, \"end\": 5 } }, \"length\": 1 }  ]}".replaceAll(" ", "");

    String query = "The dog ate a fish";
    byte[] message = query.getBytes("utf-8");
    Properties props = new Properties();
    props.setProperty("annotators", "tokenize,ssplit,pos,parse");
    String queryParams = String.format("pattern=%s&properties=%s",
                                       URLEncoder.encode("{}=verb >obj {}=obj", "utf-8"),
                                       URLEncoder.encode(PropertiesUtils.propsAsJsonString(props), "utf-8"));
    URL serverURL = new URL("http", "localhost", port, "/semgrex?" + queryParams);
    String response = slurpURL(serverURL, message);

    Assert.assertEquals(expected, response.replaceAll(" ", "").replaceAll("\n", ""));
  }


  @Test
  public void testSemgrexAnnotation() throws IOException {
    String expected = "sentence { pattern { match { matchIndex: 3 node { name: \"verb\" matchIndex: 3 } node { name: \"obj\" matchIndex: 5 } sentenceIndex: 0 semgrexIndex: 0 } semgrexIndex: 0 } sentenceIndex: 0 }".replaceAll(" ", "");
    String query = "The dog ate a fish";
    byte[] message = query.getBytes("utf-8");
    Properties props = new Properties();
    props.setProperty("annotators", "tokenize,ssplit,pos,parse");
    String queryParams = String.format("pattern=%s&properties=%s&outputFormat=serialized",
                                       URLEncoder.encode("{}=verb >obj {}=obj", "utf-8"),
                                       URLEncoder.encode(PropertiesUtils.propsAsJsonString(props), "utf-8"));
    URL serverURL = new URL("http", "localhost", port, "/semgrex?" + queryParams);
    InputStream is = postURL(serverURL, message);
    CoreNLPProtos.SemgrexResponse response = CoreNLPProtos.SemgrexResponse.parseFrom(is);

    Assert.assertEquals(expected, response.toString().replaceAll(" ", "").replaceAll("\n", ""));
  }


  /**
   * The first sentence should match this query, but the second one should not.
   */
  @Test
  public void testSemgrexFilter() throws IOException {
    String expected="{ \"sentences\": [ true, false ]}".replaceAll(" ", "");

    String query = "The dog ate a fish.  He went home.";
    byte[] message = query.getBytes("utf-8");
    Properties props = new Properties();
    props.setProperty("annotators", "tokenize,ssplit,pos,parse");
    String queryParams = String.format("pattern=%s&properties=%s&filter=true",
                                       URLEncoder.encode("{}=verb >obj {}=obj", "utf-8"),
                                       URLEncoder.encode(PropertiesUtils.propsAsJsonString(props), "utf-8"));
    URL serverURL = new URL("http", "localhost", port, "/semgrex?" + queryParams);
    String response = slurpURL(serverURL, message);

    Assert.assertEquals(expected, response.replaceAll(" ", "").replaceAll("\n", ""));
  }
}
