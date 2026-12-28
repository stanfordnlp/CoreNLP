package edu.stanford.nlp.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

import edu.stanford.nlp.ling.CoreAnnotations;

/**
 * Tests that {@link StanfordCoreNLPClient} works with {@link StanfordCoreNLPServer}.
 *<br>
 * These only run the tokenizer, so that they do not need any models.
 */
public class StanfordCoreNLPClientTest {

  /** Long enough for a slow machine.  The client can otherwise wait forever if something goes wrong */
  private static final Duration TIMEOUT = Duration.ofSeconds(60);

  private static StanfordCoreNLPServer server;
  private static String host;
  private static int port;

  @BeforeAll
  public static void launchServer() throws IOException {
    server = StanfordCoreNLPServer.launchServer(new String[] { "-port", "0", "-server_id", "StanfordCoreNLPClientTest" });
    host = "http://localhost";
    port = server.getServer().get().getAddress().getPort();
  }

  @AfterAll
  public static void stopServer() {
    if (server != null) {
      server.getServer().ifPresent(httpServer -> httpServer.stop(0));
    }
  }

  private static Path writeText(Path path, String text) throws IOException {
    return Files.write(path, text.getBytes(StandardCharsets.UTF_8));
  }

  /** Returns the words in a file in conll format, which are in the second column, with a blank item after each sentence */
  private static List<String> readWords(Path path) throws IOException {
    return Files.readAllLines(path, StandardCharsets.UTF_8).stream()
      .map(line -> line.isEmpty() ? "" : line.split("\t")[1])
      .collect(Collectors.toList());
  }

  /** Runs the command line program, writing each document in conll format to outputDir */
  private static void runClient(Path outputDir, String... args) {
    String[] common = {
      "-backends", host + ":" + port,
      "-annotators", "tokenize",
      "-outputFormat", "conll",
      "-outputDirectory", outputDir.toString(),
    };
    String[] allArgs = Arrays.copyOf(common, common.length + args.length);
    System.arraycopy(args, 0, allArgs, common.length, args.length);
    assertTimeoutPreemptively(TIMEOUT, () -> StanfordCoreNLPClient.main(allArgs));
  }

  @Test
  public void testFile(@TempDir Path dir) throws IOException {
    Path input = writeText(dir.resolve("input.txt"), "The dog barks.  It is loud.");
    runClient(dir.resolve("out"), "-file", input.toString());
    assertEquals(Arrays.asList("The", "dog", "barks", ".", "", "It", "is", "loud", ".", ""),
                 readWords(dir.resolve("out").resolve("input.txt.conll")));
  }

  /**
   * All of the documents should be done by the time the program finishes.
   * Both spellings of the option should work, the same as in StanfordCoreNLP.
   */
  @Test
  public void testFileList(@TempDir Path dir) throws IOException {
    checkFileList(Files.createDirectory(dir.resolve("lower")), "-filelist");
    checkFileList(Files.createDirectory(dir.resolve("camel")), "-fileList");
  }

  private static void checkFileList(Path dir, String option) throws IOException {
    Path first = writeText(dir.resolve("first.txt"), "Hello there.");
    Path second = writeText(dir.resolve("second.txt"), "Goodbye.");
    Path list = writeText(dir.resolve("list.txt"), first + "\n" + second + "\n");
    runClient(dir.resolve("out"), option, list.toString());
    assertEquals(Arrays.asList("Hello", "there", ".", ""), readWords(dir.resolve("out").resolve("first.txt.conll")));
    assertEquals(Arrays.asList("Goodbye", ".", ""), readWords(dir.resolve("out").resolve("second.txt.conll")));
  }

  /** If there is a directory in the filelist, the files in that directory should be annotated */
  @Test
  public void testFileListWithDirectory(@TempDir Path dir) throws IOException {
    Path inputDir = Files.createDirectory(dir.resolve("in"));
    writeText(inputDir.resolve("inner.txt"), "Hello there.");
    writeText(inputDir.resolve("inner.dat"), "Not this one.");
    Path plain = writeText(dir.resolve("plain.txt"), "Goodbye.");
    Path list = writeText(dir.resolve("list.txt"), inputDir + "\n" + plain + "\n");
    runClient(dir.resolve("out"), "-filelist", list.toString(), "-extension", ".txt");
    assertEquals(Arrays.asList("Hello", "there", ".", ""), readWords(dir.resolve("out").resolve("inner.txt.conll")));
    assertEquals(Arrays.asList("Goodbye", ".", ""), readWords(dir.resolve("out").resolve("plain.txt.conll")));
    try (Stream<Path> files = Files.list(dir.resolve("out"))) {
      assertEquals(2, files.count());
    }
  }

  /** If there is an error, the program should finish, rather than waiting for a document which will never be ready */
  @Test
  public void testFinishesAfterError(@TempDir Path dir) throws IOException {
    Path input = writeText(dir.resolve("input.txt"), "Hello there.");
    // the server does not let clients choose files on the server
    runClient(dir.resolve("out"), "-file", input.toString(), "-pos.model", dir.resolve("pos.tagger").toString());
    assertFalse(Files.exists(dir.resolve("out").resolve("input.txt.conll")));
  }

  /** All of the options for reading and writing files should work, even though the server would refuse many of them */
  @Test
  public void testFileOptions(@TempDir Path dir) throws IOException {
    Path inputDir = Files.createDirectory(dir.resolve("in"));
    writeText(inputDir.resolve("a.txt"), "Hello there.");
    writeText(inputDir.resolve("b.txt"), "Goodbye.");
    writeText(inputDir.resolve("c.dat"), "Not this one.");
    Path exclude = writeText(dir.resolve("exclude.txt"), "b.txt\n");
    runClient(dir.resolve("out"), "-file", inputDir.toString(), "-extension", ".txt",
              "-inputDirectory", inputDir.toString(), "-excludeFiles", exclude.toString(),
              "-outputExtension", ".words", "-replaceExtension", "true", "-noClobber", "true",
              "-serializer", GenericAnnotationSerializer.class.getName(),
              "-customOutputter", TextOutputter.class.getName());
    assertEquals(Arrays.asList("Hello", "there", ".", ""), readWords(dir.resolve("out").resolve("a.words")));
    try (Stream<Path> files = Files.list(dir.resolve("out"))) {
      assertEquals(1, files.count());
    }
  }

  /** The client should use the output options when writing files, the same as StanfordCoreNLP does */
  @Test
  public void testOutputOptions(@TempDir Path dir) throws IOException {
    String text = "Unban m\u00f6x \u00f6pal!";
    Path input = Files.write(dir.resolve("input.txt"), text.getBytes(StandardCharsets.ISO_8859_1));
    runClient(dir.resolve("out"), "-file", input.toString(), "-outputFormat", "json", "-encoding", "ISO-8859-1");
    Path outputFile = dir.resolve("out").resolve("input.txt.json");
    String output = new String(Files.readAllBytes(outputFile), StandardCharsets.ISO_8859_1);
    assertTrue(output.contains("\"m\u00f6x\""), output);
    assertFalse(output.contains("\"text\""), output);

    runClient(dir.resolve("out"), "-file", input.toString(), "-outputFormat", "json", "-encoding", "ISO-8859-1",
              "-output.includeText", "true", "-output.prettyPrint", "false");
    output = new String(Files.readAllBytes(outputFile), StandardCharsets.ISO_8859_1);
    assertTrue(output.contains("\"text\":\"" + text + "\""), output);
    assertFalse(output.trim().contains("\n"), output);
  }

  @Test
  public void testAnnotate(@TempDir Path dir) throws Exception {
    Properties props = new Properties();
    props.setProperty("annotators", "tokenize");
    props.setProperty("outputDirectory", dir.toString());
    StanfordCoreNLPClient client = new StanfordCoreNLPClient(props, host, port);
    Annotation annotation = assertTimeoutPreemptively(TIMEOUT, () -> client.process("The dog barks.  It is loud."));
    client.shutdown();
    assertNull(annotation.get(CoreAnnotations.ExceptionAnnotation.class));
    assertEquals(2, annotation.get(CoreAnnotations.SentencesAnnotation.class).size());
    assertEquals(8, annotation.get(CoreAnnotations.TokensAnnotation.class).size());
  }

  /** The user should get to see why the server refused a request */
  @Test
  public void testServerExplainsError(@TempDir Path dir) throws Exception {
    Properties props = new Properties();
    props.setProperty("annotators", "tokenize");
    props.setProperty("pos.model", dir.resolve("pos.tagger").toString());
    StanfordCoreNLPClient client = new StanfordCoreNLPClient(props, host, port);
    Annotation annotation = assertTimeoutPreemptively(TIMEOUT, () -> client.process("Hello there."));
    client.shutdown();
    Throwable error = annotation.get(CoreAnnotations.ExceptionAnnotation.class);
    assertNotNull(error);
    assertTrue(error.toString().contains("The server does not accept file system paths"), error.toString());
  }

  /** Counts the requests the client makes for one document if the response always has the given HTTP code */
  private static int countTries(int responseCode) throws Exception {
    AtomicInteger requests = new AtomicInteger();
    HttpServer failing = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    failing.createContext("/", exchange -> {
      requests.incrementAndGet();
      exchange.getRequestBody().readAllBytes();
      exchange.sendResponseHeaders(responseCode, -1);
      exchange.close();
    });
    failing.start();
    try {
      Properties props = new Properties();
      props.setProperty("annotators", "tokenize");
      StanfordCoreNLPClient client = new StanfordCoreNLPClient(props, host, failing.getAddress().getPort());
      Annotation annotation = assertTimeoutPreemptively(TIMEOUT, () -> client.process("Hello there."));
      client.shutdown();
      assertNotNull(annotation.get(CoreAnnotations.ExceptionAnnotation.class));
      return requests.get();
    } finally {
      failing.stop(0);
    }
  }

  /** Errors which might go away are worth another try, but a request the server refused is not */
  @Test
  public void testTries() throws Exception {
    assertEquals(StanfordCoreNLPClient.MAX_TRIES, countTries(500));
    assertEquals(1, countTries(400));
  }

  /** What the server gets should be how to annotate, but not what the client does with it */
  @Test
  public void testServerProperties() {
    Properties props = new Properties();
    props.setProperty("annotators", "tokenize,pos");
    props.setProperty("pos.model", "edu/stanford/nlp/models/pos-tagger/english-left3words-distsim.tagger");
    props.setProperty("ssplit.eolonly", "true");
    props.setProperty("file", "input.txt");
    props.setProperty("backends", "http://localhost:9000");
    props.setProperty("outputFormat", "json");

    Properties expected = new Properties();
    expected.setProperty("annotators", "tokenize,pos");
    expected.setProperty("pos.model", "edu/stanford/nlp/models/pos-tagger/english-left3words-distsim.tagger");
    expected.setProperty("ssplit.eolonly", "true");
    expected.setProperty("inputFormat", "serialized");
    expected.setProperty("outputFormat", "serialized");
    expected.setProperty("inputSerializer", ProtobufAnnotationSerializer.class.getName());
    expected.setProperty("outputSerializer", ProtobufAnnotationSerializer.class.getName());
    assertEquals(expected, StanfordCoreNLPClient.getServerProperties(props));

    // the client still needs its own
    assertEquals("input.txt", props.getProperty("file"));
    assertEquals("json", props.getProperty("outputFormat"));
  }

}
