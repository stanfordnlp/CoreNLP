package edu.stanford.nlp.pipeline;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLEncoder;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

import org.junit.BeforeClass;
import org.junit.Test;

import org.junit.Assert;

import edu.stanford.nlp.io.IOUtils;
import edu.stanford.nlp.io.RuntimeIOException;
import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.util.CoreMap;
import edu.stanford.nlp.util.Pair;
import edu.stanford.nlp.util.PropertiesUtils;
import edu.stanford.nlp.util.StringUtils;

/**
 * Test launching a server and running a few random commands
 */
public class StanfordCoreNLPServerITest {

  static StanfordCoreNLPServer server;
  static int port;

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

    String[] paths = { "/?properties=" + encodedProps,
                       "/?annotators=tokenize,ssplit,pos&pos.model=" + URLEncoder.encode("jar:http://localhost:1/evil.jar!/x", "utf-8"),
                       "/?annotators=tokenize,ssplit,pos&pos.model=" + URLEncoder.encode("\\\\host\\share\\evil.ser.gz", "utf-8"),
                       "/tregex?pattern=NN&properties=" + encodedProps,
                       "/semgrex?pattern=" + URLEncoder.encode("{}", "utf-8") + "&properties=" + encodedProps };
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
