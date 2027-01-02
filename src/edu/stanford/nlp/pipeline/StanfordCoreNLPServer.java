package edu.stanford.nlp.pipeline;

import com.sun.net.httpserver.*;

import edu.stanford.nlp.io.IOUtils;
import edu.stanford.nlp.io.RuntimeIOException;
import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.ling.IndexedWord;
import edu.stanford.nlp.ling.Label;
import edu.stanford.nlp.ling.tokensregex.SequenceMatchResult;
import edu.stanford.nlp.ling.tokensregex.TokenSequenceMatcher;
import edu.stanford.nlp.ling.tokensregex.TokenSequencePattern;
import edu.stanford.nlp.scenegraph.RuleBasedParser;
import edu.stanford.nlp.scenegraph.SceneGraph;
import edu.stanford.nlp.semgraph.SemanticGraph;
import edu.stanford.nlp.semgraph.SemanticGraphCoreAnnotations;
import edu.stanford.nlp.semgraph.semgrex.ProcessSemgrexRequest;
import edu.stanford.nlp.semgraph.semgrex.SemgrexMatcher;
import edu.stanford.nlp.semgraph.semgrex.SemgrexPattern;
import edu.stanford.nlp.trees.Tree;
import edu.stanford.nlp.trees.TreeCoreAnnotations;
import edu.stanford.nlp.trees.tregex.TregexPattern;
import edu.stanford.nlp.trees.tregex.TregexMatcher;
import edu.stanford.nlp.util.*;
import edu.stanford.nlp.util.logging.Redwood;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.lang.ref.SoftReference;
import java.math.BigInteger;
import java.net.*;
import javax.net.ssl.*;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.*;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static edu.stanford.nlp.pipeline.StanfordCoreNLP.CUSTOM_ANNOTATOR_PREFIX;
import static edu.stanford.nlp.util.logging.Redwood.Util.*;

import static java.net.HttpURLConnection.*;


/**
 * This class creates a server that runs a new Java annotator in each thread.
 *<br>
 * Requests may set most pipeline properties, such as {@code annotators}, {@code outputFormat},
 * or tokenizer options.  Some settings are reserved for whoever runs the server, since a client
 * choosing them could read files, run programs, or construct classes on the server.  A request
 * may not set:
 * <ul>
 *   <li>URLs, such as {@code pos.model=http://...}</li>
 *   <li>class names, such as {@code customAnnotatorClass.*} or {@code outputSerializer}</li>
 *   <li>the Charniak parser settings, which run a program</li>
 *   <li>paths to files on the server, in the properties which name models, dictionaries, rules,
 *       and other files, such as {@code pos.model} or {@code regexner.mapping}</li>
 * </ul>
 * A value identical to the server's own setting is always accepted.
 *<br>
 * To offer clients a choice of custom local models or other resources, package them in a jar
 * and add it to the server's classpath, for example {@code jar cf mymodels.jar models/}.
 * Clients can then name them as {@code models/...}, just like the models in the CoreNLP models
 * jars.  To make a local file the default for every request, set it in the server's own
 * properties, such as with {@code -serverProperties}.
 *
 * @author Gabor Angeli
 * @author Arun Chaganty
 */
public class StanfordCoreNLPServer implements Runnable {

  protected HttpServer server;
  /** Serves the status endpoints if they are on a different port from the server.  Otherwise, null */
  private HttpServer statusServer; // = null;
  @SuppressWarnings("unused")
  @ArgumentParser.Option(name="server_id", gloss="a name for this server")
  protected String serverID; // = null; // currently not used
  @ArgumentParser.Option(name="port", gloss="The port to run the server on")
  protected int serverPort = 9000;
  @ArgumentParser.Option(name="status_port", gloss="The port to serve the status check endpoints on. If different from the server port, this will run in a separate thread.")
  protected int statusPort = serverPort;
  @ArgumentParser.Option(name="uriContext", gloss="The path which the URLs of the server start with. For example, with /nlp the web page is at http://localhost:9000/nlp/")
  protected String uriContext = "";
  @ArgumentParser.Option(name="timeout", gloss="The default timeout, in milliseconds")
  protected int timeoutMilliseconds = 15000;
  @ArgumentParser.Option(name="strict", gloss="If true, obey strict HTTP standards (e.g., with encoding)")
  protected boolean strict = false;
  @ArgumentParser.Option(name="quiet", gloss="If true, don't print to stdout and don't log every API POST")
  protected boolean quiet = false;
  @ArgumentParser.Option(name="ssl", gloss="If true, start the server with an [insecure!] SSL connection")
  protected boolean ssl = false;
  /** A self-signed key for trying out -ssl.  Anyone can get its private key from the jar or from github */
  static final String DEFAULT_KEY = "edu/stanford/nlp/pipeline/corenlp.jks";
  static final String DEFAULT_KEY_PASSWORD = "corenlp";
  /** An environment variable with the keystore password.  Unlike -keyPassword, other users cannot see it with ps */
  static final String KEY_PASSWORD_VARIABLE = "CORENLP_KEY_PASSWORD";
  @ArgumentParser.Option(name="key", gloss="The JKS or PKCS12 keystore to load, if -ssl is enabled. It must have a private key along with its certificate. By default, it'll load the dummy key from the jar (but this is, of course, insecure!)")
  protected static String key = DEFAULT_KEY;
  @ArgumentParser.Option(name="keyPassword", gloss="The password of the keystore given with -key, which must also be the password of the private key in it. If not set, uses the environment variable CORENLP_KEY_PASSWORD, or asks for the password if there is a terminal")
  protected static String keyPassword = null;
  @ArgumentParser.Option(name="username", gloss="The username component of a username/password basic auth credential")
  protected String username = null;
  @ArgumentParser.Option(name="password", gloss="The password component of a username/password basic auth credential")
  protected String password = null;
  @ArgumentParser.Option(name="preload", gloss="Cache all default annotators (if no list provided), or optionally " +
      "provide comma separated list of annotators to preload (e.g. tokenize,ssplit,pos)")
  protected static String preloadedAnnotators = null;
  @ArgumentParser.Option(name="serverProperties", gloss="Default properties file for server's StanfordCoreNLP instance.  Unlike request properties, these may name local model and resource files")
  protected static String serverPropertiesPath = null;
  @ArgumentParser.Option(name="corsOrigins", gloss="Comma separated web origins, such as https://myapp.example, whose pages may read this server's responses from a browser.  * allows any origin.  By default no other origin may")
  protected static String corsOrigins = null;
  @ArgumentParser.Option(name="maxCharLength", gloss="Max length string that will be processed (non-positive means no limit)")
  protected static int maxCharLength = 100000;
  @ArgumentParser.Option(name="blockList", gloss="A file containing subnets that should be forbidden from accessing the server. Each line is a subnet. They are specified as an IPv4 address followed by a slash followed by how many leading bits to maintain as the subnet mask. E.g., '54.240.225.0/24'.  Blank lines and lines starting with # are ignored.")
  protected static String blockList = null;
  @ArgumentParser.Option(name="stanford", gloss="If true, do special options (domain blockList, timeout modifications) for public Stanford server")
  protected boolean stanford = false;
  @ArgumentParser.Option(name="srparser", gloss="If true, use the srparser by default if possible.  Should save speed & memory on large queries")
  protected boolean srparser = false;

  /** List of server specific properties **/
  private static final List<String> serverSpecificProperties = ArgumentParser.listOptions(StanfordCoreNLPServer.class);

  private final String shutdownKey;
  /** The key is written here, in {@code java.io.tmpdir}, once the server has its port */
  private final String shutdownKeyFileName;

  private final Properties serverIOProps;

  private final Properties defaultProps;

  /**
   * The thread pool for the HTTP server.
   */
  private final ExecutorService serverExecutor;

  /**
   * To prevent grossly wasteful over-creation of pipeline objects, cache the last
   *  one we created.
   */
  private SoftReference<Pair<String, StanfordCoreNLP>> lastPipeline = new SoftReference<>(null);

  private RuleBasedParser sceneParser = null;

  /**
   * An executor to time out CoreNLP execution with.
   */
  private final ThreadPoolExecutor corenlpExecutor;

  /** What each thread of {@link #corenlpExecutor} is working on.  Threads which are not in use are not here */
  private final Map<Thread, RunningRequest> runningRequests = new ConcurrentHashMap<>();


  /**
   * A list of blocked subnets -- these cannot call the server.
   */
  private final List<Pair<Inet4Address, Integer>> blockListSubnets;


  /**
   * Create a new Stanford CoreNLP Server.
   *
   * @param props A list of properties for the server (server_id, ...)
   * @param port The port to host the server from.
   * @param timeout The timeout (in milliseconds) for each command.
   * @param strict If true, conform more strictly to the HTTP spec (e.g., for character encoding).
   * @throws IOException Thrown from the underlying socket implementation.
   */
  public StanfordCoreNLPServer(Properties props, int port, int timeout, boolean strict) throws IOException {
    this(props);
    this.serverPort = port;
    if (props != null && !props.containsKey("status_port")) {
      this.statusPort = port;
    }
    this.timeoutMilliseconds = timeout;
    this.strict = strict;
  }

  /**
   * Create a new Stanford CoreNLP Server.
   *
   * @param port The port to host the server from.
   * @param timeout The timeout (in milliseconds) for each command.
   * @param strict If true, conform more strictly to the HTTP spec (e.g., for character encoding).
   * @throws IOException Thrown from the underlying socket implementation.
   */
  public StanfordCoreNLPServer(int port, int timeout, boolean strict) throws IOException {
    this(null, port, timeout, strict);
  }

  /**
   * Create a new Stanford CoreNLP Server, with the default parameters.
   *
   * @throws IOException Thrown if we could not write the shutdown key to a file.
   */
  public StanfordCoreNLPServer() throws IOException {
    this(null);
  }

  /**
   * Create a new Stanford CoreNLP Server with the default parameters and
   * pass in properties (server_id, ...).
   *
   * @throws IOException Thrown if we could not write the shutdown key to a file.
   */
  public StanfordCoreNLPServer(Properties props) throws IOException {
    // set up default IO properties
    this.serverIOProps = new Properties();
    this.serverIOProps.setProperty("inputFormat", "text");
    this.serverIOProps.setProperty("outputFormat", "json");
    this.serverIOProps.setProperty("prettyPrint", "false");

    // set up default properties
    this.defaultProps = new Properties();
    this.defaultProps.putAll(this.serverIOProps);

    // overwrite with any properties provided by a props file
    if (serverPropertiesPath != null) {
      this.defaultProps.putAll(StringUtils.argsToProperties("-props", serverPropertiesPath));
    }

    // extract pipeline specific properties from command line and overwrite server and file provided properties
    Properties pipelinePropsFromCL = new Properties();
    if (props != null) {
      for (String key : props.stringPropertyNames()) {
        if (!serverSpecificProperties.contains(key)) {
          pipelinePropsFromCL.setProperty(key, props.getProperty(key));
        }
      }
    }
    PropertiesUtils.overWriteProperties(this.defaultProps, pipelinePropsFromCL);

    // log server's default properties
    TreeSet<String> defaultPropertyKeys = new TreeSet<>(this.defaultProps.stringPropertyNames());
    log("Server default properties:\n\t\t\t(Note: unspecified annotator properties are English defaults)\n" +
            defaultPropertyKeys.stream().map(
                k -> String.format("\t\t\t%s = %s", k, this.defaultProps.get(k))).collect(Collectors.joining("\n")));

    this.serverExecutor = Executors.newFixedThreadPool(ArgumentParser.threads);
    this.corenlpExecutor = (ThreadPoolExecutor) Executors.newFixedThreadPool(ArgumentParser.threads);

    // Generate a shutdown key, get optional server_id from passed in properties
    // this way if multiple servers running can shut them all down with different ids
    if (props != null && props.getProperty("server_id") != null) {
      shutdownKeyFileName = SHUTDOWN_KEY_FILE + "." + props.getProperty("server_id");
    } else {
      shutdownKeyFileName = SHUTDOWN_KEY_FILE;
    }
    this.shutdownKey = new BigInteger(130, new SecureRandom()).toString(32);
    // set status port
    if (props != null && props.containsKey("status_port")) {
      this.statusPort = Integer.parseInt(props.getProperty("status_port"));
    } else if (props != null && props.containsKey("port")) {
      this.statusPort = Integer.parseInt(props.getProperty("port"));
    }
    // parse blockList
    if (blockList == null) {
      this.blockListSubnets = Collections.emptyList();
    } else {
      this.blockListSubnets = parseBlockList(IOUtils.readLines(blockList));
    }
  }

  /**
   * The name of the shutdown key file in {@code java.io.tmpdir}.
   * With {@code -server_id NAME}, the server uses this name followed by {@code .NAME} instead.
   */
  static final String SHUTDOWN_KEY_FILE = "corenlp.shutdown";

  /**
   * Writes the shutdown key to a new file {@code fileName} in {@code dir}, and returns the file's path.
   *<br>
   * The file is readable only by the user running the server, where the file system supports
   * POSIX permissions.  It is created and opened in one step, and never through an existing
   * file or symlink, so that another user sharing {@code dir} cannot redirect the write to a
   * file of their choosing.  A file already at {@code fileName} is removed first.
   *<br>
   * If that is not possible, for example because another user created it in a shared
   * {@code /tmp}, this throws rather than writing the key anywhere else, so the key is always
   * where the documentation says it is.  The message suggests {@code -server_id}, which gives
   * the server a different file name.
   *
   * @param dir The directory for the key file, normally {@code java.io.tmpdir}
   * @param fileName The name to use, such as {@code corenlp.shutdown}
   * @param key The shutdown key
   * @return The path of the file holding the key, which is always {@code dir/fileName}
   * @throws IOException if the key file could not be created
   */
  static Path writeShutdownKey(Path dir, String fileName, String key) throws IOException {
    FileAttribute<?>[] ownerOnly;
    if (Files.getFileStore(dir).supportsFileAttributeView("posix")) {
      ownerOnly = new FileAttribute<?>[] { PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")) };
    } else {
      ownerOnly = new FileAttribute<?>[0];
    }
    byte[] contents = key.getBytes(StandardCharsets.UTF_8);

    Path path = dir.resolve(fileName);
    try {
      // removes a symlink itself rather than its target
      Files.deleteIfExists(path);
      try (SeekableByteChannel channel = Files.newByteChannel(path, EnumSet.of(StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE), ownerOnly)) {
        channel.write(ByteBuffer.wrap(contents));
      }
      return path;
    } catch (IOException e) {
      String owner = "";
      try {
        owner = " (owned by " + Files.getOwner(path, LinkOption.NOFOLLOW_LINKS).getName() + ")";
      } catch (IOException | UnsupportedOperationException ownerException) {
        // the owner is only a hint, so leave it out if it is not available
      }
      throw new IOException("Could not create the shutdown key file " + path + owner + ": " + e +
                            "  Remove it, or start the server with a different -server_id NAME to use " +
                            dir.resolve(SHUTDOWN_KEY_FILE + ".NAME") + " instead", e);
    }
  }

  /**
   * Check if a previous server left its shutdown key behind, which it deletes when it exits normally.
   *<br>
   * This is the only sign in the log of a server which was killed or crashed, as it had
   * no chance to log anything at the time.
   *
   * @param keyFile Where this server is about to write its own key
   * @return a message for the log, or null if there is no such file
   */
  static String describeUncleanExit(Path keyFile) {
    try {
      return "Found the shutdown key of a server which started at " +
        Files.getLastModifiedTime(keyFile, LinkOption.NOFOLLOW_LINKS).toInstant().atZone(ZoneId.systemDefault()).truncatedTo(ChronoUnit.SECONDS) +
        ": " + keyFile + "\n" +
        "Unless it is still running on a different port, it was killed or crashed.  Places to look for the reason:\n" +
        "  The system log, if the machine was out of memory.  On Linux, try: journalctl -k | grep -i 'killed process'\n" +
        "  A file named hs_err_pid*.log in the directory where the server was started, if Java crashed";
    } catch (IOException e) {
      // normally because there is no such file
      return null;
    }
  }

  /**
   * Parse the URL parameters into a map of (key, value) pairs. <br>
   * https://codereview.stackexchange.com/questions/175332/splitting-url-query-string-to-key-value-pairs
   *
   * @param uri The URL that was requested.
   *
   * @return A map of (key, value) pairs corresponding to the request parameters.
   *
   * @throws IllegalStateException Thrown if we could not decode the URL with utf8.
   */
  private static Map<String, String> getURLParams(URI uri) {
    String query = uri.getRawQuery();
    if (query != null) {
      try {
        Map<String, String> params = new HashMap<>();
        for (String param : query.split("&")) {
          String[] keyValue = param.split("=", 2);
          String key = URLDecoder.decode(keyValue[0], "UTF-8");
          String value = keyValue.length > 1 ? URLDecoder.decode(keyValue[1], "UTF-8") : "";
          if (!key.isEmpty()) {
            params.put(key, value);
          }
        }
        return params;
      } catch (UnsupportedEncodingException e) {
        throw new IllegalStateException(e); // Cannot happen with UTF-8 encoding.
      }
    } else {
      return Collections.emptyMap();
    }
  }

  // TODO(AngledLuffa): this must be a constant somewhere, but I couldn't find it
  static final String URL_ENCODED = "application/x-www-form-urlencoded";

  /**
   * Reads the POST contents of the request and parses it into an Annotation object, ready to be annotated.
   * This method can also read a serialized document, if the input format is set to be serialized.
   *
   * The POST contents will be treated as UTF-8 unless the strict property is set to true, in which case they will
   * be treated as ISO-8859-1. They should be application/x-www-form-urlencoded, and decoding will be done via the
   * java.net.URLDecoder.decode(String, String) function.  It is also allowed to send in text/plain requests,
   * which will not be decoded.  In fact, nothing other than x-www-form-urlencoded will be decoded.
   *
   * @param props The properties we are annotating with. This is where the input format is retrieved from.
   * @param httpExchange The exchange we are reading POST data from.
   *
   * @return An Annotation representing the read document.
   *
   * @throws IOException Thrown if we cannot read the POST data.
   * @throws ClassNotFoundException Thrown if we cannot load the serializer.
   */
  private Annotation getDocument(Properties props, HttpExchange httpExchange) throws IOException, ClassNotFoundException {
    final String inputFormat = props.getProperty("inputFormat", "text");
    String date = props.getProperty("date");
    switch (inputFormat) {
      case "text":
        Headers headers = httpExchange.getRequestHeaders();
        // the original default behavior of the server was to
        // unescape, so let's assume by default that the input text is
        // escaped.  if the Content-type is set to text we will know
        // we shouldn't unescape after all
        final String contentType = getContentType(headers);
        // Get the encoding
        final String encoding = getEncoding(headers);

        String text = IOUtils.slurpReader(IOUtils.encodedInputStreamReader(httpExchange.getRequestBody(), encoding));
        if (contentType.equals(URL_ENCODED)) {
          try {
            text = URLDecoder.decode(text, encoding);
          } catch (IllegalArgumentException e) {
            // ignore decoding errors so that libraries which don't specify a content type might not fail
          }
        }
        // We use to trim. But now we don't. It seems like doing that is illegitimate. text = text.trim();

        // Read the annotation
        Annotation annotation = new Annotation(text);
        // Set the date (if provided)
        if (date != null) {
          annotation.set(CoreAnnotations.DocDateAnnotation.class, date);
        }
        return annotation;
      case "serialized":
        String inputSerializerName = props.getProperty("inputSerializer", ProtobufAnnotationSerializer.class.getName());
        if (!inputSerializerName.equals(ProtobufAnnotationSerializer.class.getName())) {
          throw new IOException("Specifying an inputSerializer other than ProtobufAnnotationSerializer is now deprecated for security reasons.  See https://github.com/stanfordnlp/CoreNLP/security/advisories/GHSA-wv35-hv9v-526p  If you have need for a different class, please post about your use case on the CoreNLP github.");
        }
        AnnotationSerializer serializer = new ProtobufAnnotationSerializer();
        Pair<Annotation, InputStream> pair = serializer.read(httpExchange.getRequestBody());
        return pair.first;
      default:
        throw new IOException("Could not parse input format: " + inputFormat);
    }
  }

  private String getContentType(Headers headers) {
    String contentType = URL_ENCODED;
    if (headers.containsKey("Content-type")) {
      contentType = headers.getFirst("Content-type").split(";")[0].trim();
    }
    return contentType;
  }

  private String getEncoding(Headers headers) {
    // The default encoding by the HTTP standard is ISO-8859-1, but most
    // real users of CoreNLP would likely assume UTF-8 by default.
    String defaultEncoding = this.strict ? "ISO-8859-1" : "UTF-8";
    return getCharset(headers.getFirst("Content-type"), defaultEncoding);
  }

  /** The charset parameter of a Content-type header, such as {@code text/plain; charset="utf-8"} */
  private static final Pattern CHARSET_PARAMETER = Pattern.compile(";\\s*charset\\s*=\\s*\"?([^\\s\";]+)", Pattern.CASE_INSENSITIVE);

  /**
   * Get the charset from a Content-type header.
   *
   * @param contentType The header, or null if there was none
   * @param defaultCharset What to use if the header does not have a charset, or has one which Java does not know
   */
  static String getCharset(String contentType, String defaultCharset) {
    if (contentType == null) {
      return defaultCharset;
    }
    Matcher matcher = CHARSET_PARAMETER.matcher(contentType);
    if ( ! matcher.find()) {
      return defaultCharset;
    }
    try {
      return Charset.forName(matcher.group(1)).name();
    } catch (IllegalArgumentException e) {
      // either an illegal name or an unsupported charset
      warn("Unknown charset in the Content-type '" + contentType + "', so using " + defaultCharset);
      return defaultCharset;
    }
  }

  /**
   * Get a SceneGraph request from the query, either from a query parameter (q)
   * or from the body of the request
   * <br>
   * TODO: don't actually know if the scenegraph parser is threadsafe.
   *
   * @return query
   */
  private String getSceneGraphRequest(Properties props, HttpExchange httpExchange) throws IOException, ClassNotFoundException {
    final String inputFormat = props.getProperty("inputFormat", "text");
    if (!inputFormat.equals("text")) {
      throw new IOException("Unhandled input format for scenegraph: " + inputFormat);
    }
    String query = props.getProperty("q", null);
    if (query != null) {
      return query;
    }

    Headers headers = httpExchange.getRequestHeaders();
    // the original default behavior of the server was to
    // unescape, so let's assume by default that the input text is
    // escaped.  if the Content-type is set to text we will know
    // we shouldn't unescape after all
    final String contentType = getContentType(headers);
    // Get the encoding
    final String encoding = getEncoding(headers);

    String text = IOUtils.slurpReader(IOUtils.encodedInputStreamReader(httpExchange.getRequestBody(), encoding));
    if (contentType.equals(URL_ENCODED)) {
      try {
        text = URLDecoder.decode(text, encoding);
      } catch (IllegalArgumentException e) {
        // ignore decoding errors so that libraries which don't specify a content type might not fail
      }
    }

    return text;
  }

  /**
   * Create (or retrieve) a StanfordCoreNLP object corresponding to these properties.
   *
   * @param props The properties to create the object with.
   * @return A pipeline parameterized by these properties.
   */
  private StanfordCoreNLP mkStanfordCoreNLP(Properties props) {
    StanfordCoreNLP impl;

    StringBuilder sb = new StringBuilder();
    props.stringPropertyNames().stream().filter(key -> !key.equalsIgnoreCase("date")).forEach(key -> {
      String pvalue = props.getProperty(key);
      sb.append(key).append(':').append(pvalue).append(';');
    });
    String cacheKey = sb.toString();

    synchronized (this) {
      Pair<String, StanfordCoreNLP> lastPipeline = this.lastPipeline.get();
      if (lastPipeline != null && Objects.equals(lastPipeline.first, cacheKey)) {
        return lastPipeline.second;
      } else {
        // Do some housekeeping on the global cache
        for (Iterator<Map.Entry<StanfordCoreNLP.AnnotatorSignature, Lazy<Annotator>>> iter = StanfordCoreNLP.GLOBAL_ANNOTATOR_CACHE.entrySet().iterator();
             iter.hasNext(); ) {
          Map.Entry<StanfordCoreNLP.AnnotatorSignature, Lazy<Annotator>> entry = iter.next();
          if ( ! entry.getValue().isCache()) {
            error("Entry in global cache is not garbage collectable!");
            iter.remove();
          } else if (entry.getValue().isGarbageCollected()) {
            iter.remove();
          }
        }
        // Create a CoreNLP
        impl = new StanfordCoreNLP(props);
        this.lastPipeline = new SoftReference<>(Pair.makePair(cacheKey, impl));
      }
    }

    return impl;
  }

  /**
   * This server has at most one SceneGraph parser, and it is not created at startup time
   * as most applications will not use it.
   * <br>
   * This function call creates it in a synchronized manner, so at most one is ever created.
   * <br>
   * @return RuleBasedParser
   */
  private RuleBasedParser mkSceneGraphParser() {
    if (sceneParser != null) {
      return sceneParser;
    }
    synchronized (this) {
      // in case it got created in another thread
      if (sceneParser != null) {
        return sceneParser;
      }
      RuleBasedParser parser = new RuleBasedParser();
      sceneParser = parser;
      return parser;
    }
  }

  /** Matches values with a URL scheme separator, such as {@code http://} or {@code jar:http://} */
  private static final Pattern URL_RESOURCE = Pattern.compile("://");

  /**
   * Matches a UNC network path such as {@code \\host\share} or {@code //host/share},
   * possibly as one entry of a comma separated list.
   *<br>
   * The host has to look like a host name followed by a separator and a share, so that
   * regexes such as {@code \.|[!?]} or {@code \d+\.\d+} are not mistaken for UNC paths.
   * Those matter because {@link StringUtils#decodeMap} keeps the backslash escapes of JSON
   * strings, so a client sending {@code \.|[!?]} has it arrive as {@code \\.|[!?]}.
   * Repeated separators are allowed since Windows collapses them.
   */
  private static final Pattern UNC_PATH = Pattern.compile("(^|[\\s,;])[\\\\/]{2,}[A-Za-z0-9._?-]+[\\\\/]+[^\\\\/\\s,;]");

  /**
   * Returns true if {@code value} names a remote resource: a URL, or, if {@code checkUncPaths}
   * is set, a UNC network path.
   *<br>
   * UNC paths only reach the network on Windows.  Elsewhere, {@code \\host\share} is an
   * ordinary relative file name and {@code //host/share} is a local path.
   *
   * @param value A property value sent by a client
   * @param checkUncPaths Whether to treat UNC paths as remote, which the server does on Windows
   * @return true if the value should be refused as a remote resource
   */
  static boolean namesRemoteResource(String value, boolean checkUncPaths) {
    return URL_RESOURCE.matcher(value).find() || (checkUncPaths && UNC_PATH.matcher(value).find());
  }

  /** Whether UNC paths are checked by {@link #namesRemoteResource} on this platform */
  private static final boolean CHECK_UNC_PATHS = File.separatorChar == '\\';

  // Properties which name files.
  //
  // Annotators read models, dictionaries, rules, and other resources from paths in their
  // properties, and the loaders accept any path on the server's file system as well as
  // resources on the classpath.  If a client could choose those paths, it could have the
  // server deserialize a local file it managed to put there, read /dev/zero until the server
  // runs out of memory, or read the first line of any file the server can read, since some
  // loaders quote a line they cannot parse in an error message which goes back to the client.
  //
  // So for the properties which name files, checkClientProperties refuses values naming a
  // file on the server (see namesServerFile), while still accepting the resources packaged in
  // jars on the classpath, such as the CoreNLP models.  Other properties are not checked, so a
  // value such as "ner" or "." is not refused just because a file or directory of that name
  // exists where the server runs.
  //
  // There is no central list of which properties name files, so this recognizes them by name.
  // A new annotator property which names a file is covered if its name ends in one of the
  // FILE_PROPERTY_SUFFIX forms, such as .model, .rules, or ...File.  Otherwise, add it to
  // FILE_PROPERTIES.
  //
  // That makes the names the weak point: a new property which names a file but does not fit
  // the pattern, and is not added to FILE_PROPERTIES, would quietly bring the problems above
  // back.  A sturdier design, not implemented yet, would check the files themselves rather
  // than the property names:
  //
  //  - While the server builds annotators from a request's properties, it sets a thread-local
  //    flag, and clears it afterwards, including when construction fails.  Annotators are
  //    built on the request thread, so a thread-local reaches the loaders.
  //  - The IOUtils open helpers (getInputStreamFromURLOrClasspathOrFileSystem,
  //    readerFromString, the readObject helpers, and so on) check that flag, and while it is
  //    set they only open jar resources and paths from the server's own properties.
  //  - Loaders which open files themselves (new FileInputStream, new FileReader,
  //    Files.readAllLines, and so on) would bypass that check, so those in the packages the
  //    server can reach move to IOUtils, and a test fails on any new direct file access there.
  //
  // A cautious first step is a mode in which IOUtils only logs the filesystem paths it opens
  // while the flag is set, to compare this name-based check against real use before refusing
  // anything.  The name-based check can stay alongside it as a second layer.

  /**
   * Matches the last part of a property name whose value is a file or directory, such as
   * {@code pos.model}, {@code regexner.mapping}, {@code tokensregex.rules},
   * {@code openie.affinity_models}, {@code segment.serDictionary},
   * {@code quote.attribution.familyWordsFile}, or {@code sutime.binder.1.xml}.  Only the last
   * part is matched, so this also covers annotators with names of their own.
   */
  private static final Pattern FILE_PROPERTY_SUFFIX = Pattern.compile(
    "(?:[a-z0-9]+_)*(?:model|models|file|files|mapping|rules|dict|dictionary|lexicon|dir|directory|path|executable|xml|" +
    "loadClassifier[0-9]*|loadAuxClassifier|loadJarClassifier|mixedcasefile|wikidict|filelist|singletonPredictor)" +
    "|[a-z][A-Za-z0-9]*(?:Model|Models|File|Files|Path|Mapping|Rules|Dict|Dictionary|Lexicon|Dir|Directory)");

  /** Names of dictionaries which dcoref and coref read from files, under {@code dcoref.} and {@code coref.} */
  private static final List<String> COREF_DICTIONARIES = Arrays.asList(
    "states", "demonym", "animate", "inanimate", "male", "neutral", "female", "plural", "singular",
    "big.gender.number", "countries", "states.provinces", "dictlist", "dictpmi", "signatures");

  /**
   * Properties whose values are files or directories but whose names do not follow
   * {@link #FILE_PROPERTY_SUFFIX}.
   */
  private static final Set<String> FILE_PROPERTIES = new HashSet<>(Arrays.asList(
    "kbp.semgrex", "kbp.tokensregex",
    "dcoref.mentionFinder.props", "dcoref.singleton.predictor", "dcoref.conll.output", "dcoref.score.output", "dcoref.dist.cmd",
    "dcoref.conll.scorer", "dcoref.dist.workdir", "dcoref.ace2004", "dcoref.ace2005", "dcoref.conll2011",
    "coref.data", "coref.trainData", "coref.devData", "coref.testData", "coref.scorer",
    "coref.path.serialized", "coref.path.word2vec", "coref.path.word2vecSerialized", "coref.statistical.wordCounts"));
  static {
    for (String dictionary : COREF_DICTIONARIES) {
      FILE_PROPERTIES.add("dcoref." + dictionary);
      FILE_PROPERTIES.add("coref." + dictionary);
    }
  }

  /**
   * Returns true if the value of property {@code key} names a file or directory which an
   * annotator will read, such as a model, a dictionary, or a rules file.
   */
  static boolean isFileProperty(String key) {
    if (FILE_PROPERTIES.contains(key)) {
      return true;
    }
    return FILE_PROPERTY_SUFFIX.matcher(key.substring(key.lastIndexOf('.') + 1)).matches();
  }

  /** Matches a {@code ..} path segment */
  private static final Pattern PARENT_SEGMENT = Pattern.compile("(^|[/\\\\])\\.\\.([/\\\\]|$)");

  /**
   * Returns true if {@code name} is a resource packaged in a jar on the server's classpath.
   * Names are tried the same ways {@link IOUtils} tries them: as given, with backslashes
   * turned into slashes, and with repeated slashes collapsed.
   */
  private static boolean isJarResource(String name) {
    String slashes = name.replace('\\', '/');
    String[] candidates = { name, slashes, slashes.replaceAll("/+", "/") };
    ClassLoader[] loaders = { Thread.currentThread().getContextClassLoader(), IOUtils.class.getClassLoader() };
    for (ClassLoader loader : loaders) {
      if (loader == null) {
        continue;
      }
      for (String candidate : candidates) {
        URL url = loader.getResource(candidate);
        if (url != null) {
          return "jar".equals(url.getProtocol());
        }
      }
    }
    return false;
  }

  /**
   * Returns true if a loader given {@code name} would read from the server's file system,
   * or if {@code name} is shaped like a path out of the jars on the classpath.
   *<br>
   * Absolute paths and paths with a {@code ..} segment count whether or not they exist,
   * so that the answer does not tell a client which files exist on the server.
   * Relative names count if they exist.  Classpath resources which come from a directory
   * rather than a jar also count, since a directory such as {@code .} on the classpath
   * would otherwise expose the files under it.
   */
  static boolean namesServerFile(String name) {
    if (name.isEmpty()) {
      return false;
    }
    if (PARENT_SEGMENT.matcher(name).find()) {
      return true;
    }
    if (isJarResource(name)) {
      return false;
    }
    File file = new File(name);
    return file.isAbsolute() || file.exists();
  }

  /**
   * URL parameters which are free text rather than paths, and therefore exempt from
   * {@link #checkClientProperties}.  For example, a tokensregex pattern may legitimately
   * describe a URL.
   */
  private static final Set<String> FREE_TEXT_PARAMS = Collections.singleton("pattern");

  /**
   * Thrown by {@link #checkClientProperties} so the handlers can report the problem to the
   * client as bad input.
   */
  private static class RejectedPropertyException extends IOException {
    private static final long serialVersionUID = 1L;

    RejectedPropertyException(String message) {
      super(message);
    }
  }

  /**
   * Matches a fully qualified Java class name such as {@code java.io.FileOutputStream}
   * or {@code edu.stanford.nlp.ling.CoreAnnotations$TextAnnotation}.
   */
  private static final Pattern CLASS_NAME = Pattern.compile("[A-Za-z_$][\\w$]*(\\.[A-Za-z_$][\\w$]*)+");

  /** Separators used in properties which hold lists of values */
  private static final Pattern LIST_SEPARATOR = Pattern.compile("[,;\\s]+");

  /**
   * Properties which may name {@link ProtobufAnnotationSerializer} in a request.
   * The server only exchanges protobuf with clients, and clients such as Stanza send it explicitly.
   */
  private static final Set<String> SERIALIZER_PROPS = new HashSet<>(Arrays.asList("serializer", "inputSerializer", "outputSerializer"));

  /**
   * Returns true if {@code name} is a class on the server's classpath.
   * The class is looked up without being initialized.
   * Nested classes are also tried in dotted form, eg {@code a.b.Outer.Inner} for {@code a.b.Outer$Inner},
   * since some loaders accept either.
   */
  private static boolean isLoadableClass(String name) {
    ClassLoader loader = StanfordCoreNLPServer.class.getClassLoader();
    String candidate = name;
    while (true) {
      try {
        Class.forName(candidate, false, loader);
        return true;
      } catch (ClassNotFoundException | LinkageError e) {
        int lastDot = candidate.lastIndexOf('.');
        if (lastDot < 0) {
          return false;
        }
        candidate = candidate.substring(0, lastDot) + '$' + candidate.substring(lastDot + 1);
      }
    }
  }

  /**
   * Returns true if a client may not set {@code key} to {@code value} because it
   * configures the Charniak parser.
   *<br>
   * With {@code parse.type=charniak}, the parse annotator runs {@code parse.model} as a program,
   * with {@code parse.executable} as its working directory, and gives it a file of the request
   * text.  A client which could choose those settings could run any program on the server,
   * such as {@code /bin/sh} with a command in the text.  So only the server may configure
   * Charniak: a client may not select it with {@code parse.type}, may not set
   * {@code parse.executable}, and may not change {@code parse.model} for a request which runs Charniak.
   *<br>
   * {@code parse.type=stanford} is always accepted.  On a server configured for Charniak,
   * a client can send it, along with a {@code parse.model} of its choosing, to use the
   * Stanford parser for that request instead.
   *
   * @param key A property name sent by the client
   * @param value Its value
   * @param requestUsesCharniak Whether this request runs the Charniak parser; see {@link #requestUsesCharniak}
   */
  private static boolean isServerOnlyParserSetting(String key, String value, boolean requestUsesCharniak) {
    switch (key) {
      case "parse.type":
        return !value.trim().equalsIgnoreCase("stanford");
      case "parse.executable":
        return true;
      case "parse.model":
        return requestUsesCharniak;
      default:
        return false;
    }
  }

  /**
   * Returns true if this request will run the Charniak parser: the request asks for
   * {@code parse.type=charniak}, or it does not set {@code parse.type} and the server is
   * configured for Charniak.  With {@code resetDefault=true} the server's own settings are
   * dropped, so only the request counts.  As when the properties are merged,
   * {@code properties=} takes precedence over plain URL parameters.
   */
  private boolean requestUsesCharniak(Map<String, String> urlParams, Map<String, String> urlProperties) {
    boolean resetDefault = urlParams.getOrDefault("resetDefault", "false").equalsIgnoreCase("true");
    String parseType = urlProperties.get("parse.type");
    if (parseType == null) {
      parseType = urlParams.get("parse.type");
    }
    if (parseType == null && !resetDefault) {
      parseType = defaultProps.getProperty("parse.type");
    }
    return parseType != null && parseType.trim().equalsIgnoreCase("charniak");
  }

  /**
   * Rejects client-supplied properties which point at a remote resource or name a Java class.
   *<br>
   * Many annotators take a model or dictionary path from their properties, and the loaders
   * for those will download URLs and Java-deserialize whatever comes back.  If a client
   * could set {@code pos.model=http://...}, it could make the server deserialize an
   * arbitrary object graph.  Paths on the server's own file system and classpath are
   * still accepted.
   *<br>
   * Other properties, such as {@code customAnnotatorClass.*}, {@code outputSerializer}, and
   * {@code customOutputter}, name classes which are constructed by reflection, so a client
   * could otherwise construct arbitrary classes on the server.  Custom annotators and other
   * classes are configured by whoever runs the server, for example with {@code -serverProperties}.
   * Clients can then use a custom annotator by listing its name in {@code annotators}.
   *<br>
   * The Charniak parser settings run a program on the server, so they are also left to whoever
   * runs the server.  See {@link #isServerOnlyParserSetting}.
   *<br>
   * The properties which name models, dictionaries, rules, and other files, as recognized by
   * {@link #isFileProperty}, may not name files on the server's file system.  Otherwise a client
   * could have the server deserialize a local file, read {@code /dev/zero} until it runs out of
   * memory, or quote a line of any file back in an error message.  Clients may still choose among
   * the models and other resources packaged in jars on the server's classpath, such as
   * {@code edu/stanford/nlp/models/...}.  See {@link #namesServerFile}.
   *<br>
   * A value identical to the one the server was started with is always accepted,
   * so clients which resend the server's own settings still work.
   *
   * @param clientProps Properties as sent by the client, before they are merged with the server defaults
   * @param requestUsesCharniak Whether this request runs the Charniak parser
   * @throws RejectedPropertyException if any value names a remote resource, a class, or a file on the server, or configures the Charniak parser
   */
  private void checkClientProperties(Map<String, String> clientProps, boolean requestUsesCharniak) throws RejectedPropertyException {
    for (Map.Entry<String, String> entry : clientProps.entrySet()) {
      String key = entry.getKey();
      String value = entry.getValue();
      if (value == null || FREE_TEXT_PARAMS.contains(key) || value.equals(defaultProps.getProperty(key))) {
        continue;
      }
      if (isServerOnlyParserSetting(key, value, requestUsesCharniak)) {
        throw new RejectedPropertyException("The server does not accept Charniak parser settings in request properties: " +
                                            key + "=" + value +
                                            "  The Charniak parser runs a program, so it must be configured in the server's own properties, such as with -serverProperties");
      }
      if (namesRemoteResource(value, CHECK_UNC_PATHS)) {
        throw new RejectedPropertyException("The server does not accept URLs or network paths in request properties: " +
                                            key + "=" + value);
      }
      if (SERIALIZER_PROPS.contains(key) && value.trim().equals(ProtobufAnnotationSerializer.class.getName())) {
        continue;
      }
      for (String piece : LIST_SEPARATOR.split(value.trim())) {
        if (CLASS_NAME.matcher(piece).matches() && isLoadableClass(piece)) {
          throw new RejectedPropertyException("The server does not accept class names in request properties: " +
                                              key + "=" + value +
                                              "  Custom annotators and other classes must be set in the server's own properties, such as with -serverProperties");
        }
      }
      if (isFileProperty(key)) {
        // check the whole value as well as its pieces, since a path may contain spaces or commas
        List<String> paths = new ArrayList<>(Arrays.asList(LIST_SEPARATOR.split(value.trim())));
        paths.add(value.trim());
        for (String path : paths) {
          if (namesServerFile(path)) {
            throw new RejectedPropertyException("The server does not accept file system paths in request properties: " +
                                                key + "=" + value +
                                                "  Models and other files must be packaged in a jar on the server's classpath or set in the server's own properties, such as with -serverProperties");
          }
        }
      }
    }
  }

  /**
   * Parse the parameters of a connection into a CoreNLP properties file that can be passed into
   * {@link StanfordCoreNLP}, and used in the I/O stages.
   *
   * @param httpExchange The http exchange; effectively, the request information.
   * @return A {@link Properties} object corresponding to a combination of default and passed properties.
   *
   * @throws UnsupportedEncodingException Thrown if we could not decode the key/value pairs with UTF-8.
   * @throws RejectedPropertyException Thrown if a property value names a URL, network path, class, or file on the server, or configures the Charniak parser
   */
  private Properties getProperties(HttpExchange httpExchange) throws IOException {
    Map<String, String> urlParams = getURLParams(httpExchange.getRequestURI());

    // Load the default properties if resetDefault is false
    // If resetDefault is true, ignore server properties this server was started with,
    // except the keys in serverIOProperties (i.e., don't reset IO properties)
    Properties props = new Properties();
    if ( ! urlParams.getOrDefault("resetDefault", "false").equalsIgnoreCase("true"))
      defaultProps.forEach((key1, value) -> props.setProperty(key1.toString(), value.toString()));
    else {
      // if resetDefault is called, still maintain the serverIO properties (e.g. inputFormat, outputFormat, prettyPrint)
      for (String ioKey : serverIOProps.stringPropertyNames())
        props.setProperty(ioKey, defaultProps.getProperty(ioKey));
    }

    // Add GET parameters as properties
    urlParams.entrySet().stream()
        .filter(entry ->
                !"properties".equalsIgnoreCase(entry.getKey()) &&
                !"props".equalsIgnoreCase(entry.getKey()))
        .forEach(entry -> props.setProperty(entry.getKey(), entry.getValue()));

    // Try to get more properties from query string.
    // (get the properties from the URL params)
    Map<String, String> urlProperties = new HashMap<>();
    if (urlParams.containsKey("properties")) {
      urlProperties = StringUtils.decodeMap(URLDecoder.decode(urlParams.get("properties"), "UTF-8"));
    } else if (urlParams.containsKey("props")) {
      urlProperties = StringUtils.decodeMap(URLDecoder.decode(urlParams.get("props"), "UTF-8"));
    }

    // both plain URL parameters and the properties= map become pipeline properties
    boolean usesCharniak = requestUsesCharniak(urlParams, urlProperties);
    checkClientProperties(urlProperties, usesCharniak);
    checkClientProperties(urlParams, usesCharniak);

    // check to see if a specific language was set, use language specific properties
    String language = urlParams.getOrDefault("pipelineLanguage", urlProperties.getOrDefault("pipelineLanguage", "default"));
    if (language != null && !"default".equals(language)) {
      String languagePropertiesFile = LanguageInfo.getLanguagePropertiesFile(language);
      if (languagePropertiesFile != null) {
        try (BufferedReader is = IOUtils.readerFromString(languagePropertiesFile)){
          Properties languageSpecificProperties = new Properties();
          languageSpecificProperties.load(is);
          PropertiesUtils.overWriteProperties(props,languageSpecificProperties);
          // don't enforce requirements for non-English
          if ( ! LanguageInfo.HumanLanguage.ENGLISH.equals(LanguageInfo.getLanguageFromString(language))) {
            props.setProperty("enforceRequirements", "false");
          }
          // check if the server is set to use the srparser, and if so,
          // set the parse.model to be srparser.model
          // also, check properties for the srparser.model prop
          // perhaps some languages don't have a default set for that
          if (srparser && languageSpecificProperties.containsKey("srparser.model")) {
            props.setProperty("parse.model", languageSpecificProperties.getProperty("srparser.model"));
          }
        } catch (IOException e) {
          err("Failure to load language specific properties: " + languagePropertiesFile + " for " + language);
        }
      } else {
        try {
          respondError("Invalid language: '" + language + '\'', httpExchange);
        } catch (IOException e) { warn(e); }
        return new Properties();
      }
    }

    // (tweak the default properties a bit)
    if (!props.containsKey("mention.type")) {
      // Set coref head to use dependencies
      props.setProperty("mention.type", "dep");
      if (urlProperties.containsKey("annotators") && urlProperties.get("annotators") != null &&
          ArrayUtils.contains(urlProperties.get("annotators").split(","), "parse")) {
        // (case: the properties have a parse annotator --
        //        we don't have to use the dependency mention finder)
        props.remove("mention.type");
      }
    }
    // (add new properties on top of the default properties)
    urlProperties.forEach(props::setProperty);

    // Get the annotators
    StanfordCoreNLP.normalizeAnnotators(props);
    String annotators = props.getProperty("annotators");
    // If the properties contains a custom annotator, then do not enforceRequirements.
    if (annotators != null && !PropertiesUtils.hasPropertyPrefix(props, CUSTOM_ANNOTATOR_PREFIX) && PropertiesUtils.getBool(props, "enforceRequirements", true)) {
      annotators = StanfordCoreNLP.ensurePrerequisiteAnnotators(props.getProperty("annotators").split("[, \t]+"), props);
    }

    // Make sure the properties compile
    if (annotators != null)
      props.setProperty("annotators", annotators);

    return props;
  }


  /**
   * The contents of robots.txt.  Search engines are welcome to the web page, but should not run queries.
   *<br>
   * Crawlers can ignore this if they want, so it does not protect anything.
   */
  static String robotsText(String uriContext) {
    StringBuilder text = new StringBuilder("User-agent: *\n");
    for (String path : new String[] { "tokensregex", "semgrex", "tregex", "scenegraph", "shutdown" }) {
      text.append("Disallow: ").append(uriContext).append("/").append(path).append("\n");
    }
    return text.toString();
  }

  /** Respond to a request with a status and some plain text, encoded as UTF-8 */
  private static void respondText(int status, String response, HttpExchange httpExchange) throws IOException {
    byte[] content = response.getBytes(StandardCharsets.UTF_8);
    httpExchange.getResponseHeaders().add("Content-type", "text/plain; charset=utf-8");
    // the length is in bytes, not characters
    httpExchange.sendResponseHeaders(status, content.length);
    httpExchange.getResponseBody().write(content);
    httpExchange.close();
  }

  /**
   * A helper function to respond to a request with an error.
   *
   * @param response The description of the error to send to the user.
   * @param httpExchange The exchange to send the error over.
   *
   * @throws IOException Thrown if the HttpExchange cannot communicate the error.
   */
  private static void respondError(String response, HttpExchange httpExchange) throws IOException {
    respondText(HTTP_INTERNAL_ERROR, response, httpExchange);
  }

  /** The header in which Cloudflare sends the address of the original visitor */
  private static final String VISITOR_ADDRESS_HEADER = "CF-Connecting-IP";

  /** The characters of an IPv4 or IPv6 address.  Anything else in the header does not belong in the log */
  private static final Pattern VISITOR_ADDRESS = Pattern.compile("[0-9A-Fa-f.:]{2,45}");

  /** Describe who sent a request, for the log. */
  private static String describeClient(HttpExchange httpExchange) {
    return describeClient(httpExchange.getRemoteAddress(), httpExchange.getRequestHeaders().getFirst(VISITOR_ADDRESS_HEADER));
  }

  /**
   * Describe who sent a request, for the log.
   *<br>
   * If the server is behind Cloudflare, every connection comes from Cloudflare itself, so the
   * address of the visitor is added, such as {@code /162.158.0.1:4321 for 203.0.113.9}.
   * Anyone who connects directly can put whatever address they like in the header,
   * which is why this always includes the address of the connection as well.
   *
   * @param connection The address which connected to the server
   * @param visitor The address from the header, or null if there was no header
   */
  static String describeClient(InetSocketAddress connection, String visitor) {
    if (visitor == null || ! VISITOR_ADDRESS.matcher(visitor).matches()) {
      return String.valueOf(connection);
    }
    return connection + " for " + visitor;
  }

  /** A request which is being processed */
  private static class RunningRequest {
    final String description;
    final long startTime = System.nanoTime();

    RunningRequest(String description) {
      this.description = description;
    }
  }

  /**
   * Process a request on one of the threads of {@link #corenlpExecutor}, keeping track of it in the meantime.
   */
  private <T> Future<T> submitRequest(HttpExchange httpExchange, Callable<T> work) {
    String description = "[" + describeClient(httpExchange) + "] " + httpExchange.getRequestURI().getRawPath();
    return corenlpExecutor.submit(() -> {
      runningRequests.put(Thread.currentThread(), new RunningRequest(description));
      try {
        return work.call();
      } finally {
        runningRequests.remove(Thread.currentThread());
      }
    });
  }

  /**
   * Log what the server is working on, in order to explain a timeout.
   *<br>
   * The client gets its timeout, but Java has no way to stop a thread which does not cooperate.
   * If enough requests never finish, such as from a pattern with a slow regex, there are no
   * threads left, and every request after that has a timeout even though the server looks fine.
   */
  private void logRunningRequests() {
    StringBuilder message = new StringBuilder();
    // take a snapshot, as requests may finish while we do this
    Map<Thread, RunningRequest> running = new HashMap<>(runningRequests);
    int threads = corenlpExecutor.getMaximumPoolSize();
    message.append(running.size()).append(" of ").append(threads).append(" threads are in use, with ")
      .append(corenlpExecutor.getQueue().size()).append(" more requests waiting");
    running.forEach((thread, request) -> {
      message.append(String.format("\n  %s: %d seconds on %s", thread.getName(), (System.nanoTime() - request.startTime) / 1000000000, request.description));
      // the first of our own methods is more useful than something inside of java.util
      Arrays.stream(thread.getStackTrace()).filter(frame -> frame.getClassName().startsWith("edu.stanford.nlp.")).findFirst()
        .ifPresent(frame -> message.append(", now in ").append(frame));
    });
    if (running.size() >= threads) {
      message.append("\nOther requests cannot start until one of these finishes.  If they never do, the server needs to be restarted");
      err(message);
    } else {
      warn(message);
    }
  }

  /**
   * Log a request, along with its pattern if it has one.
   *<br>
   * If the server dies, the last of these is a clue as to what it was doing.
   */
  private void logRequest(HttpExchange httpExchange, Properties props, String pattern) {
    if (quiet) {
      return;
    }
    String message = "[" + describeClient(httpExchange) + "] " + httpExchange.getRequestURI().getRawPath() + " call w/annotators " +
      props.getProperty("annotators", "<unknown>") + (pattern == null ? "" : " and pattern " + pattern);
    // line breaks would let a client write its own lines in the log
    log(message.replaceAll("\\p{Cntrl}", " "));
  }

  /**
   * Log why a pattern or scenegraph query did not finish, and tell the client.
   *
   * @param name The type of query, such as Tregex
   * @param e What happened when waiting for the result.  An ExecutionException means the query failed
   * @param httpExchange The exchange to send the error over.
   *
   * @throws IOException Thrown if the HttpExchange cannot communicate the error.
   */
  private void respondQueryFailed(String name, Exception e, HttpExchange httpExchange) throws IOException {
    warn(e);
    if (e instanceof ExecutionException) {
      Throwable cause = e.getCause();
      respondError(cause.getClass().getName() + ": " + cause.getMessage(), httpExchange);
    } else {
      logRunningRequests();
      // Stanza's client recognizes a timeout by the first word
      respondError("Timeout when executing " + name + " query", httpExchange);
    }
  }

  /**
   * A helper function to respond to a request with an error specifically indicating
   * bad input from the user.
   *
   * @param response The description of the error to send to the user.
   * @param httpExchange The exchange to send the error over.
   *
   * @throws IOException Thrown if the HttpExchange cannot communicate the error.
   */
  private static void respondBadInput(String response, HttpExchange httpExchange) throws IOException {
    respondText(HTTP_BAD_REQUEST, response, httpExchange);
  }


  /**
   * Redirect to the same URL with a slash at the end of its path.
   * The location is relative, so this also works behind a proxy which uses a different path.
   */
  private static void redirectToSlash(HttpExchange httpExchange) throws IOException {
    String path = httpExchange.getRequestURI().getRawPath();
    String query = httpExchange.getRequestURI().getRawQuery();
    String location = path.substring(path.lastIndexOf('/') + 1) + "/" + (query == null ? "" : "?" + query);
    httpExchange.getResponseHeaders().add("Location", location);
    httpExchange.sendResponseHeaders(HTTP_MOVED_TEMP, -1);
    httpExchange.close();
  }

  /** Make the -uriContext option start with a slash and not end with one.  The empty string means no context */
  static String normalizeUriContext(String uriContext) {
    String path = uriContext.trim().replaceAll("^/+|/+$", "");
    return path.isEmpty() ? "" : "/" + path;
  }

  /** A pattern in a request could not be compiled */
  private static class BadPatternException extends Exception {
    private static final long serialVersionUID = 1L;

    BadPatternException(RuntimeException cause) {
      super(cause.getClass().getName() + ": " + cause.getMessage(), cause);
    }
  }

  /**
   * Compile a TokensRegex, Semgrex, or Tregex pattern from a request.
   *<br>
   * They throw different exceptions for a bad pattern, some of which are not specific to patterns.
   * This turns each of them into a BadPatternException, so that they can be reported as bad input.
   */
  private static <T> T compilePattern(String pattern, Function<String, T> compiler) throws BadPatternException {
    try {
      return compiler.apply(pattern);
    } catch (RuntimeException e) {
      throw new BadPatternException(e);
    }
  }

  /**
   * A helper function to respond to a request with an error stating that the user is not authorized
   * to make this request.
   *
   * @param httpExchange The exchange to send the error over.
   *
   * @throws IOException Thrown if the HttpExchange cannot communicate the error.
   */
  private static void respondUnauthorized(HttpExchange httpExchange) throws IOException {
    log("Responding unauthorized to " + describeClient(httpExchange));
    httpExchange.getResponseHeaders().add("Content-type", "application/javascript");
    byte[] content = "{\"message\": \"Unauthorized API request\"}".getBytes(StandardCharsets.UTF_8);
    httpExchange.sendResponseHeaders(HTTP_UNAUTHORIZED, content.length);
    httpExchange.getResponseBody().write(content);
    httpExchange.close();
  }

  /**
   * Returns the value for the {@code Access-Control-Allow-Origin} header of a response to a
   * request from {@code origin}, or null if that origin may not read the response.
   *
   * @param origin The request's {@code Origin} header, or null if it had none
   * @param allowedOrigins The {@code -corsOrigins} setting: comma separated origins, where {@code *} means any origin
   * @return {@code *} if any origin is allowed, {@code origin} if it is listed, and null otherwise
   */
  static String allowedCorsOrigin(String origin, String allowedOrigins) {
    if (allowedOrigins == null) {
      return null;
    }
    for (String allowed : allowedOrigins.split("[,\\s]+")) {
      // origins never end in a slash, but a URL copied from a browser might
      while (allowed.endsWith("/")) {
        allowed = allowed.substring(0, allowed.length() - 1);
      }
      if (allowed.equals("*")) {
        return "*";
      }
      if (origin != null && !allowed.isEmpty() && allowed.equalsIgnoreCase(origin)) {
        return origin;
      }
    }
    return null;
  }

  /**
   * Adds CORS headers to the response if the request's origin is allowed by {@code -corsOrigins}.
   *<br>
   * A browser only lets a web page read a response from a server on another origin if these
   * headers allow it.  By default no other origin is allowed, so that an arbitrary web page
   * cannot read the responses of a server it reaches through a visitor's browser, such as a
   * server on the visitor's own machine.  Clients which are not browsers, such as Stanza,
   * {@code curl}, or the Java client, do not look at these headers at all.
   */
  private static void setHttpExchangeResponseHeaders(HttpExchange httpExchange) {
    String allowed = allowedCorsOrigin(httpExchange.getRequestHeaders().getFirst("Origin"), corsOrigins);
    if (allowed == null) {
      return;
    }
    Headers headers = httpExchange.getResponseHeaders();
    headers.add("Access-Control-Allow-Origin", allowed);
    if (!allowed.equals("*")) {
      // the header depends on the request's origin, so caches must not share it between origins
      headers.add("Vary", "Origin");
    }
    headers.add("Access-Control-Allow-Methods", "GET,POST,PUT,DELETE,OPTIONS");
    headers.add("Access-Control-Allow-Headers", "*");
  }


  /**
   * Parse the lines of a {@code -blockList} file, ignoring blank lines and comments, which start with #.
   * Any other line which is not a subnet is logged and skipped.
   */
  static List<Pair<Inet4Address, Integer>> parseBlockList(Iterable<String> lines) {
    List<Pair<Inet4Address, Integer>> subnets = new ArrayList<>();
    for (String line : lines) {
      String subnet = line.trim();
      // InetAddress treats an empty name as localhost, so a blank line cannot go to parseSubnet
      if (subnet.isEmpty() || subnet.startsWith("#")) {
        continue;
      }
      try {
        subnets.add(parseSubnet(subnet));
      } catch (IllegalArgumentException e) {
        warn("Could not parse subnet: " + subnet + " (" + e.getMessage() + ")");
      }
    }
    return subnets;
  }

  /**
   * Adapted from: https://stackoverflow.com/questions/4209760/validate-an-ip-address-with-mask
   */
  private static Pair<Inet4Address, Integer> parseSubnet(String subnet) {
    String[] parts = subnet.split("/");
    String ip = parts[0];
    int prefix;

    if (parts.length < 2) {
      prefix = 0;
    } else {
      prefix = Integer.parseInt(parts[1]);
    }
    try {
      InetAddress address = InetAddress.getByName(ip);
      if ( ! (address instanceof Inet4Address)) {
        throw new IllegalArgumentException("only IPv4 is supported");
      }
      return Pair.makePair((Inet4Address) address, prefix);
    } catch (UnknownHostException e) {
      throw new IllegalArgumentException("invalid address");
    }
  }


  /**
   * Adapted from: https://stackoverflow.com/questions/4209760/validate-an-ip-address-with-mask
   */
  @SuppressWarnings("PointlessBitwiseExpression")
  private static boolean netMatch(Pair<Inet4Address, Integer> subnet, Inet4Address addr ){
    byte[] b = subnet.first.getAddress();
    int ipInt = ((b[0] & 0xFF) << 24) |
        ((b[1] & 0xFF) << 16) |
        ((b[2] & 0xFF) << 8)  |
        ((b[3] & 0xFF) << 0);
    byte[] b1 = addr.getAddress();
    int ipInt1 = ((b1[0] & 0xFF) << 24) |
        ((b1[1] & 0xFF) << 16) |
        ((b1[2] & 0xFF) << 8)  |
        ((b1[3] & 0xFF) << 0);
    int mask = ~((1 << (32 - subnet.second)) - 1);
    return (ipInt & mask) == (ipInt1 & mask);
  }

  /**
   * Check that the given address is not in the subnet
   *
   * @param addr The address to check.
   *
   * @return True if the address is <b>not</b> in any forbidden subnet. That is, we can accept connections from it.
   */
  private boolean onBlockList(Inet4Address addr) {
    for (Pair<Inet4Address, Integer> subnet : blockListSubnets) {
      if (netMatch(subnet, addr)) {
        return true;
      }
    }
    return false;
  }

  /** @see #onBlockList(Inet4Address) */
  private boolean onBlockList(HttpExchange exchange) {
    if ( ! stanford) {
      return false;
    }
    InetAddress addr = exchange.getRemoteAddress().getAddress();
    if (addr instanceof Inet4Address) {
      return onBlockList((Inet4Address) addr);
    } else {
      log("Not checking IPv6 address against blockList: " + addr);
      return false;  // TODO(gabor) we should eventually check ipv6 addresses too
    }
  }


  /**
   * A callback object that lets us hook into the result of an annotation request.
   */
  public static class FinishedRequest {
    public final Properties props;
    public final Annotation document;
    @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
    public final Optional<String> tokensregex;
    @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
    public final Optional<String> semgrex;

    public FinishedRequest(Properties props, Annotation document) {
      this.props = props;
      this.document = document;
      this.tokensregex = Optional.empty();
      this.semgrex = Optional.empty();
    }

    public FinishedRequest(Properties props, Annotation document, String tokensregex, String semgrex) {
      this.props = props;
      this.document = document;
      this.tokensregex = Optional.ofNullable(tokensregex);
      this.semgrex = Optional.ofNullable(semgrex);
    }
  }


  /**
   * A simple ping test. Responds with pong.
   */
  protected static class PingHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange httpExchange) throws IOException {
      // Return a simple text message that says pong.
      httpExchange.getResponseHeaders().set("Content-type", "text/plain");
      String response = "pong\n";
      httpExchange.sendResponseHeaders(HTTP_OK, response.getBytes().length);
      httpExchange.getResponseBody().write(response.getBytes());
      httpExchange.close();
    }
  }


  /**
   * A handler to let the caller know if the server is alive AND ready to respond to requests.
   * The canonical use-case for this is for Kubernetes readiness checks.
   */
  protected static class ReadyHandler implements HttpHandler {
    /** If true, the server is running and ready for requests. */
    public final AtomicBoolean serverReady;
    /** The creation time of this handler. This is used to tell the caller how long we've been waiting for. */
    public final long startTime;

    /** The trivial constructor. */
    public ReadyHandler(AtomicBoolean serverReady) {
      this.serverReady = serverReady;
      this.startTime = System.currentTimeMillis();
    }

    /** {@inheritDoc} */
    @Override
    public void handle(HttpExchange httpExchange) throws IOException {
      // Return a simple text message that says pong.
      httpExchange.getResponseHeaders().set("Content-type", "text/plain");
      String response;
      int status;
      if (this.serverReady.get()) {
        response = "ready\n";
        status = HTTP_OK;
      } else {
        response = "server is not ready yet. uptime=" + Redwood.formatTimeDifference(System.currentTimeMillis() - this.startTime) + '\n';
        status = HTTP_UNAVAILABLE;
      }
      httpExchange.sendResponseHeaders(status, response.getBytes().length);
      httpExchange.getResponseBody().write(response.getBytes());
      httpExchange.close();
    }
  } // end static class ReadyHandler


  /**
   * A handler to let the caller know if the server is alive,
   * but not necessarily ready to respond to requests.
   * The canonical use-case for this is for Kubernetes liveness checks.
   */
  protected static class LiveHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange httpExchange) throws IOException {
      // Return a simple text message that says pong.
      httpExchange.getResponseHeaders().set("Content-type", "text/plain");
      String response = "live\n";
      httpExchange.sendResponseHeaders(HTTP_OK, response.getBytes().length);
      httpExchange.getResponseBody().write(response.getBytes());
      httpExchange.close();
    }
  } // end static class LiveHandler


  /**
   * Sending the appropriate shutdown key will gracefully shut down the server.
   * This key is, by default, saved into the local file corenlp.shutdown in
   * {@code java.io.tmpdir}, such as /tmp/corenlp.shutdown, on the machine the server was run
   * from.  The file is readable only by the user running the server.
   * See {@link #writeShutdownKey}.
   */
  protected class ShutdownHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange httpExchange) throws IOException {
      Map<String, String> urlParams = getURLParams(httpExchange.getRequestURI());
      httpExchange.getResponseHeaders().set("Content-type", "text/plain");
      boolean doExit = false;
      String response = "Invalid shutdown key\n";
      // compare in constant time, so response times do not reveal how much of a guess was right
      if (urlParams.containsKey("key") &&
          MessageDigest.isEqual(urlParams.get("key").getBytes(StandardCharsets.UTF_8), shutdownKey.getBytes(StandardCharsets.UTF_8))) {
        response = "Shutdown successful!\n";
        doExit = true;
        shutdownReason = "/shutdown was called by " + describeClient(httpExchange);
      } else {
        warn("Ignoring a call to /shutdown with the wrong key from " + describeClient(httpExchange));
      }
      httpExchange.sendResponseHeaders(HTTP_OK, response.getBytes().length);
      httpExchange.getResponseBody().write(response.getBytes());
      httpExchange.close();
      if (doExit) {
        System.exit(0);
      }
    }
  } // end static class ShutdownHandler

  /** Where the web page and the files it uses are on the classpath */
  private static final String DEMO_PATH = "edu/stanford/nlp/pipeline/demo/";

  /** The files which have the addresses of other files of the web page */
  private static final List<String> FILES_WITH_ADDRESSES = Arrays.asList("corenlp-brat.html", "corenlp-brat.js");

  /**
   * The address of a file in quotes, such as "img/loading.gif" or './util.js?v1'.
   * Group 1 is the address without the part after the ?, and group 2 is the name of the file.
   */
  private static final Pattern FILE_ADDRESS =
    Pattern.compile("(?<=[\"'])((?:\\./)?(?:img/)?([\\w.-]+\\.(?:css|gif|ico|js|png)))(?:\\?[^\"']*)?(?=[\"'])");

  /**
   * Read one of the files of the web page.
   *<br>
   * Browsers, and proxies such as Cloudflare, can keep a file for hours without checking for a new one.
   * To make sure they get the new version of a file, the addresses in the web page include a fingerprint
   * of the file, as in {@code corenlp-brat.css?v=0123456789abcdef}, and change whenever the file does.
   *
   * @param name the name of the file, without the directory
   */
  static byte[] readDemoFile(String name) throws IOException {
    byte[] content = readFile(DEMO_PATH + name);
    if ( ! FILES_WITH_ADDRESSES.contains(name)) {
      return content;
    }
    Matcher matcher = FILE_ADDRESS.matcher(new String(content, StandardCharsets.UTF_8));
    StringBuffer page = new StringBuffer();
    while (matcher.find()) {
      String address = matcher.group(1) + "?v=" + fingerprint(readDemoFile(matcher.group(2)));
      matcher.appendReplacement(page, Matcher.quoteReplacement(address));
    }
    matcher.appendTail(page);
    return page.toString().getBytes(StandardCharsets.UTF_8);
  }

  /** Read a file from the filesystem or classpath */
  private static byte[] readFile(String fileOrClasspath) throws IOException {
    try (InputStream is = IOUtils.getInputStreamFromURLOrClasspathOrFileSystem(fileOrClasspath)) {
      return is.readAllBytes();
    }
  }

  /** A short description of the contents of a file, which is different if the contents are different */
  static String fingerprint(byte[] content) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(content);
      return String.format("%016x", ByteBuffer.wrap(digest).getLong());
    } catch (NoSuchAlgorithmException e) {
      // every version of Java has SHA-256
      throw new IllegalStateException(e);
    }
  }

  /**
   * Serve a file from the filesystem or classpath.
   *<br>
   * The ETag header has the fingerprint of the file.  Browsers send it back when they check for
   * a new version, and if they already have this one, the reply does not include the file.
   */
  public static class FileHandler implements HttpHandler {
    private final byte[] content;
    private final String contentType;
    private final String etag;
    public FileHandler(String fileOrClasspath) throws IOException {
      this(fileOrClasspath, "text/html");
    }
    public FileHandler(String fileOrClasspath, String contentType) throws IOException {
      this(readFile(fileOrClasspath), contentType);
    }
    /** @param content the contents of the file.  Text should be in utf-8 */
    FileHandler(byte[] content, String contentType) {
      this.content = content;
      this.contentType = contentType + "; charset=utf-8";
      this.etag = '"' + fingerprint(content) + '"';
    }
    @Override
    public void handle(HttpExchange httpExchange) throws IOException {
      httpExchange.getResponseHeaders().set("Content-type", this.contentType);
      httpExchange.getResponseHeaders().set("ETag", this.etag);
      // can be a list, and a proxy which compresses the file changes "x" to W/"x"
      String known = httpExchange.getRequestHeaders().getFirst("If-None-Match");
      if (known != null && known.contains(this.etag)) {
        httpExchange.sendResponseHeaders(HTTP_NOT_MODIFIED, -1);
      } else {
        httpExchange.sendResponseHeaders(HTTP_OK, content.length);
        httpExchange.getResponseBody().write(content);
      }
      httpExchange.close();
    }
  } // end static class FileHandler

  /**
   * Serve a content file (image, font, etc) from the filesystem or classpath
   */
  public static class BytesFileHandler extends FileHandler {
    public BytesFileHandler(String fileOrClasspath, String contentType) throws IOException {
      super(fileOrClasspath, contentType);
    }
  } // end static class BytesFileHandler

  private int maybeAlterStanfordTimeout(HttpExchange httpExchange, int timeoutMilliseconds) {
    if ( ! stanford) {
      return timeoutMilliseconds;
    }
    try {
      // Check for too long a timeout from an unauthorized source
      if (timeoutMilliseconds > 15000) {
        // If two conditions:
        //   (1) The server is running on corenlp.run (i.e., corenlp.stanford.edu)
        //   (2) The request is not coming from a *.stanford.edu" email address
        // Then force the timeout to be 15 seconds
        if ("corenlp.stanford.edu".equals(InetAddress.getLocalHost().getHostName()) &&
            ! httpExchange.getRemoteAddress().getHostName().toLowerCase().endsWith("stanford.edu")) {
          timeoutMilliseconds = 15000;
        }
      }
      return timeoutMilliseconds;
    } catch (UnknownHostException uhe) {
      return timeoutMilliseconds;
    }
  }

  protected int getTimeout(Properties props, HttpExchange httpExchange) {
    int timeoutMilliseconds;
    try {
      timeoutMilliseconds = Integer.parseInt(props.getProperty("timeout",
                                                               Integer.toString(StanfordCoreNLPServer.this.timeoutMilliseconds)));
      timeoutMilliseconds = maybeAlterStanfordTimeout(httpExchange, timeoutMilliseconds);
      
    } catch (NumberFormatException e) {
      timeoutMilliseconds = StanfordCoreNLPServer.this.timeoutMilliseconds;
    }
    return timeoutMilliseconds;
  }

  
  /**
   * The main handler for taking an annotation request, and annotating it.
   */
  protected class CoreNLPHandler implements HttpHandler {
    /**
     * The default properties to use in the absence of anything sent by the client.
     */
    public final Properties defaultProps;

    /**
     * An authenticator to determine if we can perform this API request.
     */
    private final Predicate<Properties> authenticator;

    /**
     * A callback to call when an annotation job has finished.
     */
    private final Consumer<FinishedRequest> callback;


    private final FileHandler homepage;

    /** The path of the web page, which ends with a slash.  Annotation requests can leave out the slash */
    private final String contextRoot;

    /**
     * Create a handler for accepting annotation requests.
     * @param props The properties file to use as the default if none were sent by the client.
     */
    public CoreNLPHandler(Properties props, Predicate<Properties> authenticator,
                          Consumer<FinishedRequest> callback,
                          FileHandler homepage,
                          String contextRoot) {
      this.defaultProps = props;
      this.callback = callback;
      this.authenticator = authenticator;
      this.homepage = homepage;
      this.contextRoot = contextRoot;
    }

    /**
     * Get the response data type to send to the client, based off of the output format requested from
     * CoreNLP.
     *
     * @param props The properties being used by CoreNLP.
     * @param of The output format being output by CoreNLP.
     *
     * @return An identifier for the type of the HTTP response (e.g., 'text/json').
     */
    public String getContentType(Properties props, StanfordCoreNLP.OutputFormat of) {
      switch(of) {
        case JSON:
          return "application/json";
        case TEXT:
        case CONLL:
          return "text/plain";
        case XML:
          return "text/xml";
        case SERIALIZED:
          String outputSerializerName = props.getProperty("outputSerializer");
          if (outputSerializerName != null &&
              outputSerializerName.equals(ProtobufAnnotationSerializer.class.getName())) {
            return "application/x-protobuf";
          }
          //noinspection fallthrough
        default:
          return "application/octet-stream";
      }
    }

    @Override
    public void handle(HttpExchange httpExchange) throws IOException {
      if (onBlockList(httpExchange)) {
        respondUnauthorized(httpExchange);
        return;
      }
      setHttpExchangeResponseHeaders(httpExchange);

      final String path = httpExchange.getRequestURI().getRawPath();
      final boolean missingSlash = this.contextRoot.equals(path + "/");
      if ( ! this.contextRoot.equals(path) && ! missingSlash) {
        log("[" + describeClient(httpExchange) + "] Can't find " + path + "  This server annotates requests sent to " + contextRoot);
        String response = "URI " + path + " not handled.  This server annotates requests sent to " + contextRoot +
          "  To use a different path, start the server with -uriContext";
        respondText(HTTP_NOT_FOUND, response, httpExchange);
        return;
      }
      // Get sentence.
      Properties props;
      Annotation ann;
      StanfordCoreNLP.OutputFormat of;
      try {
        props = getProperties(httpExchange);

        if ("GET".equalsIgnoreCase(httpExchange.getRequestMethod())) {
          // Handle direct browser connections (i.e., not a POST request).
          if (missingSlash) {
            // The links in the page are relative, so its URL needs to end with a slash
            redirectToSlash(httpExchange);
          } else {
            homepage.handle(httpExchange);
          }
          return;
        } else if (httpExchange.getRequestMethod().equals("HEAD")) {
          // attempt to handle issue #368; see http://bugs.java.com/bugdatabase/view_bug.do?bug_id=6886723
          httpExchange.getRequestBody().close();
          httpExchange.getResponseHeaders().add("Transfer-encoding", "chunked");
          httpExchange.sendResponseHeaders(200, -1);
          httpExchange.close();
          return;
        } else {
          // Handle API request
          if (authenticator != null && !authenticator.test(props)) {
            respondUnauthorized(httpExchange);
            return;
          }
          if ( ! quiet) {
            log("[" + describeClient(httpExchange) + "] API call w/annotators " + props.getProperty("annotators", "<unknown>"));
          }
          ann = getDocument(props, httpExchange);
          of = StanfordCoreNLP.OutputFormat.valueOf(props.getProperty("outputFormat", "json").toUpperCase(Locale.ROOT));
          String text = ann.get(CoreAnnotations.TextAnnotation.class).replace('\n', ' ');
          if ( ! quiet) {
            System.out.println(text);
          }
          if (maxCharLength > 0 && text.length() > maxCharLength) {
            respondBadInput("Request is too long to be handled by server: " + text.length() + " characters. Max length is " + maxCharLength + " characters.", httpExchange);
            return;
          }
        }
      } catch (RejectedPropertyException e) {
        warn(e.getMessage());
        respondBadInput(e.getMessage(), httpExchange);
        return;
      } catch (Exception e) {
        warn(e);
        respondError("Could not handle incoming annotation", httpExchange);
        return;
      }

      Future<Annotation> completedAnnotationFuture = null;
      try {
        // Annotate
        StanfordCoreNLP pipeline = mkStanfordCoreNLP(props);
        completedAnnotationFuture = submitRequest(httpExchange, () -> {
          pipeline.annotate(ann);
          return ann;
        });
        Annotation completedAnnotation;
        int timeoutMilliseconds = getTimeout(props, httpExchange);
        completedAnnotation = completedAnnotationFuture.get(timeoutMilliseconds, TimeUnit.MILLISECONDS);
        completedAnnotationFuture = null;  // No longer any need for the future

        // Get output
        ByteArrayOutputStream os = new ByteArrayOutputStream();
        AnnotationOutputter.Options options = AnnotationOutputter.getOptions(pipeline.getProperties());
        StanfordCoreNLP.createOutputter(props, options).accept(completedAnnotation, os);
        os.close();
        byte[] response = os.toByteArray();

        String contentType = getContentType(props, of);
        if (contentType.equals("application/json") || contentType.startsWith("text/")) {
          contentType += ";charset=" + options.encoding;
        }
        httpExchange.getResponseHeaders().add("Content-type", contentType);
        httpExchange.getResponseHeaders().add("Content-length", Integer.toString(response.length));
        httpExchange.sendResponseHeaders(HTTP_OK, response.length);
        httpExchange.getResponseBody().write(response);
        httpExchange.close();
        if (completedAnnotation != null && ! StringUtils.isNullOrEmpty(props.getProperty("annotators"))) {
          callback.accept(new FinishedRequest(props, completedAnnotation));
        }
      } catch (TimeoutException e) {
        // Print the stack trace for debugging
        warn(e);
        logRunningRequests();
        // Return error message.
        respondError("CoreNLP request timed out. Your document may be too long.", httpExchange);
        // Cancel the future if it's alive
        //noinspection ConstantConditions
        if (completedAnnotationFuture != null) {
          completedAnnotationFuture.cancel(true);
        }
      } catch (Exception e) {
        // Print the stack trace for debugging
        warn(e);
        // Return error message.
        respondError(e.getClass().getName() + ": " + e.getMessage(), httpExchange);
        // Cancel the future if it's alive
        if (completedAnnotationFuture != null) {  // just in case...
          completedAnnotationFuture.cancel(true);
        }
      }
    }

  } // end class CoreNLPHandler



  /**
   * A handler for matching TokensRegex patterns against text.
   */
  protected class TokensRegexHandler implements HttpHandler {

    /**
     * A callback to call when an annotation job has finished.
     */
    private final Consumer<FinishedRequest> callback;

    /**
     * An authenticator to determine if we can perform this API request.
     */
    private final Predicate<Properties> authenticator;

    /**
     * Create a new TokensRegex Handler.
     * @param callback The callback to call when annotation has finished.
     */
    public TokensRegexHandler(Predicate<Properties> authenticator, Consumer<FinishedRequest> callback) {
      this.callback = callback;
      this.authenticator = authenticator;
    }

    @Override
    public void handle(HttpExchange httpExchange) throws IOException {
      if (onBlockList(httpExchange)) {
        respondUnauthorized(httpExchange);
        return;
      }
      setHttpExchangeResponseHeaders(httpExchange);

      Properties props;
      try {
        props = getProperties(httpExchange);
      } catch (RejectedPropertyException e) {
        warn(e.getMessage());
        respondBadInput(e.getMessage(), httpExchange);
        return;
      }

      if (authenticator != null && !authenticator.test(props)) {
        respondUnauthorized(httpExchange);
        return;
      }
      Map<String, String> params = getURLParams(httpExchange.getRequestURI());
      logRequest(httpExchange, props, params.get("pattern"));

      Future<Pair<String, Annotation>> future = submitRequest(httpExchange, () -> {
        try {
          // Get the document
          Annotation doc = getDocument(props, httpExchange);
          if (!doc.containsKey(CoreAnnotations.SentencesAnnotation.class)) {
            StanfordCoreNLP pipeline = mkStanfordCoreNLP(props);
            pipeline.annotate(doc);
          }

          // Construct the matcher
          // (get the pattern)
          if (!params.containsKey("pattern")) {
            respondBadInput("Missing required parameter 'pattern'", httpExchange);
            return new Pair<>("", null);
          }
          String pattern = params.get("pattern");
          // (get whether to filter / find)
          String filterStr = params.getOrDefault("filter", "false");
          final boolean filter = filterStr.trim().isEmpty() || "true".equalsIgnoreCase(filterStr);
          // (create the matcher)
          final TokenSequencePattern regex = compilePattern(pattern, TokenSequencePattern::compile);

          // Run TokensRegex
          return new Pair<>(JSONOutputter.JSONWriter.objectToJSON((docWriter) -> {
            if (filter) {
              // Case: just filter sentences
              docWriter.set("sentences", doc.get(CoreAnnotations.SentencesAnnotation.class).stream().map(sentence ->
                      regex.matcher(sentence.get(CoreAnnotations.TokensAnnotation.class)).matches()
              ).collect(Collectors.toList()));
            } else {
              // Case: find matches
              docWriter.set("sentences", doc.get(CoreAnnotations.SentencesAnnotation.class).stream().map(sentence -> (Consumer<JSONOutputter.Writer>) (JSONOutputter.Writer sentWriter) -> {
                List<CoreLabel> tokens = sentence.get(CoreAnnotations.TokensAnnotation.class);
                TokenSequenceMatcher matcher = regex.matcher(tokens);
                int i = 0;
                while (matcher.find()) {
                  sentWriter.set(Integer.toString(i), (Consumer<JSONOutputter.Writer>) (JSONOutputter.Writer matchWriter) -> {
                    matchWriter.set("text", matcher.group());
                    matchWriter.set("begin", matcher.start());
                    matchWriter.set("end", matcher.end());
                    for (int groupI = 0; groupI < matcher.groupCount(); ++groupI) {
                      SequenceMatchResult.MatchedGroupInfo<CoreMap> info = matcher.groupInfo(groupI + 1);
                      matchWriter.set(info.varName == null ? Integer.toString(groupI + 1) : info.varName, (Consumer<JSONOutputter.Writer>) groupWriter -> {
                        groupWriter.set("text", info.text);
                        if ( ! info.nodes.isEmpty()) {
                          groupWriter.set("begin", info.nodes.get(0).get(CoreAnnotations.IndexAnnotation.class) - 1);
                          groupWriter.set("end", info.nodes.get(info.nodes.size() - 1).get(CoreAnnotations.IndexAnnotation.class));
                        }
                      });
                    }
                  });
                  i += 1;
                }
                sentWriter.set("length", i);
              }));
            }
          }), doc);
        } catch (BadPatternException | SecurityException e) {
          // SecurityException is for an expression in the pattern which uses something not in AllowedClasses.
          // That is not known until the pattern is used, as it depends on the values in the expression
          warn(e.getMessage());
          try {
            respondBadInput(e.getMessage(), httpExchange);
          } catch (IOException ignored) {
          }
        } catch (Exception e) {
          warn(e);
          try {
            respondError(e.getClass().getName() + ": " + e.getMessage(), httpExchange);
          } catch (IOException ignored) {
          }
        }
        return new Pair<>("", null);
      });

      // Send response
      try {
        int timeout = getTimeout(props, httpExchange);
        if (lastPipeline.get() == null) {
          timeout = timeout + 60000; // add 60 seconds for loading a pipeline if needed
        }
        Pair<String, Annotation> response = future.get(timeout, TimeUnit.MILLISECONDS);
        Annotation completedAnnotation = response.second;
        byte[] content = response.first.getBytes(StandardCharsets.UTF_8);
        sendAndGetResponse(httpExchange, content);
        if (completedAnnotation != null && ! StringUtils.isNullOrEmpty(props.getProperty("annotators"))) {
          callback.accept(new FinishedRequest(props, completedAnnotation, params.get("pattern"), null));
        }
      } catch (InterruptedException | ExecutionException | TimeoutException e) {
        respondQueryFailed("TokensRegex", e, httpExchange);
      }
    }
  }



  /**
   * A handler for matching semgrex patterns against dependency trees.
   */
  protected class SemgrexHandler implements HttpHandler {

    /**
     * A callback to call when an annotation job has finished.
     */
    private final Consumer<FinishedRequest> callback;

    /**
     * An authenticator to determine if we can perform this API request.
     */
    private final Predicate<Properties> authenticator;

    /**
     * Create a new Semgrex Handler.
     * @param callback The callback to call when annotation has finished.
     */
    public SemgrexHandler(Predicate<Properties> authenticator, Consumer<FinishedRequest> callback) {
      this.callback = callback;
      this.authenticator = authenticator;
    }

    @Override
    public void handle(HttpExchange httpExchange) throws IOException {
      if (onBlockList(httpExchange)) {
        respondUnauthorized(httpExchange);
        return;
      }
      setHttpExchangeResponseHeaders(httpExchange);

      Properties props;
      try {
        props = getProperties(httpExchange);
      } catch (RejectedPropertyException e) {
        warn(e.getMessage());
        respondBadInput(e.getMessage(), httpExchange);
        return;
      }

      if (authenticator != null && !authenticator.test(props)) {
        respondUnauthorized(httpExchange);
        return;
      }
      Map<String, String> params = getURLParams(httpExchange.getRequestURI());
      logRequest(httpExchange, props, params.get("pattern"));

      Future<Pair<byte[], Annotation>> response = submitRequest(httpExchange, () -> {
        try {
          // Get the document
          Annotation doc = getDocument(props, httpExchange);
          if (!doc.containsKey(CoreAnnotations.SentencesAnnotation.class)) {
            StanfordCoreNLP pipeline = mkStanfordCoreNLP(props);
            pipeline.annotate(doc);
          }

          // Construct the matcher
          // (get the pattern)
          if (!params.containsKey("pattern")) {
            respondBadInput("Missing required parameter 'pattern'", httpExchange);
            return Pair.makePair("".getBytes(), null);
          }
          String pattern = params.get("pattern");
          // (get whether to filter / find)
          String filterStr = params.getOrDefault("filter", "false");
          final boolean filter = filterStr.trim().isEmpty() || "true".equalsIgnoreCase(filterStr);
          // (in case of find, get whether to only keep unique matches)
          String uniqueStr = params.getOrDefault("unique", "false");
          final boolean unique = uniqueStr.trim().isEmpty() || "true".equalsIgnoreCase(uniqueStr);
          // (create the matcher)
          final SemgrexPattern regex = compilePattern(pattern, SemgrexPattern::compile);
          final SemanticGraphCoreAnnotations.DependenciesType dependenciesType =
            SemanticGraphCoreAnnotations.DependenciesType.valueOf(params.getOrDefault("dependenciesType", "enhancedPlusPlus").toUpperCase(Locale.ROOT));

          StanfordCoreNLP.OutputFormat of = StanfordCoreNLP.OutputFormat.valueOf(props.getProperty("outputFormat", "json").toUpperCase(Locale.ROOT));

          switch(of) {
          case JSON:
            // Run Semgrex
            String content = JSONOutputter.JSONWriter.objectToJSON((docWriter) -> {
            if (filter) {
              // Case: just filter sentences
              docWriter.set("sentences", doc.get(CoreAnnotations.SentencesAnnotation.class).stream().map(sentence ->
                      regex.matcher(sentence.get(dependenciesType.annotation())).matches()
              ).collect(Collectors.toList()));
            } else {
              // Case: find matches
              docWriter.set("sentences", doc.get(CoreAnnotations.SentencesAnnotation.class).stream().map(sentence -> (Consumer<JSONOutputter.Writer>) (JSONOutputter.Writer sentWriter) -> {
                SemgrexMatcher matcher = regex.matcher(sentence.get(dependenciesType.annotation()));
                int i = 0;
                // Case: find either next node or next unique node
                while (unique ? matcher.findNextMatchingNode() : matcher.find()) {
                  sentWriter.set(Integer.toString(i), (Consumer<JSONOutputter.Writer>) (JSONOutputter.Writer matchWriter) -> {
                    IndexedWord match = matcher.getMatch();
                    matchWriter.set("text", match.word());
                    matchWriter.set("begin", match.index() - 1);
                    matchWriter.set("end", match.index());
                    for (String capture : matcher.getNodeNames()) {
                      matchWriter.set("$" + capture, (Consumer<JSONOutputter.Writer>) groupWriter -> {
                        IndexedWord node = matcher.getNode(capture);
                        groupWriter.set("text", node.word());
                        groupWriter.set("begin", node.index() - 1);
                        groupWriter.set("end", node.index());
                      });
                    }
                  });
                  i += 1;
                }
                sentWriter.set("length", i);
              }));
            }
            });
            return Pair.makePair(content.getBytes(StandardCharsets.UTF_8), doc);
          case SERIALIZED:
            if (filter) {
              respondBadInput("Interface semgrex does not support 'filter' for output format " + of, httpExchange);
              return Pair.makePair("".getBytes(), null);
            }

            List<CoreMap> sentences = doc.get(CoreAnnotations.SentencesAnnotation.class);
            List<SemgrexPattern> patterns = Collections.singletonList(regex);
            CoreNLPProtos.SemgrexResponse semgrexResponse = ProcessSemgrexRequest.processRequest(sentences, patterns);

            ByteArrayOutputStream os = new ByteArrayOutputStream();
            semgrexResponse.writeTo(os);
            os.close();

            return Pair.makePair(os.toByteArray(), doc);
          default:
            respondBadInput("Interface semgrex does not handle output format " + of, httpExchange);
            return Pair.makePair("".getBytes(), null);
          }
        } catch (BadPatternException e) {
          warn(e.getMessage());
          try {
            respondBadInput(e.getMessage(), httpExchange);
          } catch (IOException ignored) {
          }
        } catch (Exception e) {
          warn(e);
          try {
            respondError(e.getClass().getName() + ": " + e.getMessage(), httpExchange);
          } catch (IOException ignored) {
          }
        }
        return Pair.makePair("".getBytes(), null);
      });

      // Send response
      try {
        int timeout = getTimeout(props, httpExchange);
        if (lastPipeline.get() == null) {
          timeout = timeout + 60000; // add 60 seconds for loading a pipeline if needed
        }
        Pair<byte[], Annotation> pair = response.get(timeout, TimeUnit.MILLISECONDS);
        Annotation completedAnnotation = pair.second;
        byte[] content = pair.first;
        sendAndGetResponse(httpExchange, content);
        if (completedAnnotation != null && ! StringUtils.isNullOrEmpty(props.getProperty("annotators"))) {
          callback.accept(new FinishedRequest(props, completedAnnotation, params.get("pattern"), null));
        }
      } catch (InterruptedException | ExecutionException | TimeoutException e) {
        respondQueryFailed("Semgrex", e, httpExchange);
      }
    }
  }

  /**
   * Add the character offsets of a tree, and its codepoint offsets if there are any.
   *<br>
   * They come from the tokens at the leaves.  Trees which were sent to the server without
   * offsets, such as those from Stanza's client, do not get any.
   */
  private static void setTregexOffsets(JSONOutputter.Writer writer, Tree match) {
    List<Tree> leaves = match.getLeaves();
    Label label = leaves.get(0).label();
    if (label instanceof CoreLabel) {
      CoreLabel core = (CoreLabel) label;
      writer.set("characterOffsetBegin", core.get(CoreAnnotations.CharacterOffsetBeginAnnotation.class));
      writer.set("codepointOffsetBegin", core.get(CoreAnnotations.CodepointOffsetBeginAnnotation.class));
    }
    label = leaves.get(leaves.size() - 1).label();
    if (label instanceof CoreLabel) {
      CoreLabel core = (CoreLabel) label;
      writer.set("characterOffsetEnd", core.get(CoreAnnotations.CharacterOffsetEndAnnotation.class));
      writer.set("codepointOffsetEnd", core.get(CoreAnnotations.CodepointOffsetEndAnnotation.class));
    }
  }

  /**
   * Describe one matched node: its offsets, tree, and text.
   */
  private static void setTregexNode(JSONOutputter.Writer writer, Tree node) {
    setTregexOffsets(writer, node);
    writer.set("match", node.pennString());
    writer.set("spanString", node.spanString());
  }

  /**
   * Search each constituency tree of a document, and format the matches as the JSON sent by /tregex.
   *<br>
   * Each sentence is an object with its matches numbered from 0, or an empty object if there
   * were none.  A named node which was not part of a match, such as an optional one, is left out
   * of the {@code namedNodes} of that match.
   *
   * @param doc The document, which may have been annotated here or sent by the client
   * @param pattern The pattern to search for
   *
   * @throws IllegalStateException if a sentence does not have a tree
   */
  static String tregexToJSON(Annotation doc, TregexPattern pattern) {
    List<CoreMap> sentences = doc.get(CoreAnnotations.SentencesAnnotation.class);
    return JSONOutputter.JSONWriter.objectToJSON((docWriter) ->
      docWriter.set("sentences", IntStream.range(0, sentences.size()).mapToObj(position -> (Consumer<JSONOutputter.Writer>) (JSONOutputter.Writer sentWriter) -> {
        CoreMap sentence = sentences.get(position);
        // the index is optional in sentences sent by a client
        Integer annotatedIndex = sentence.get(CoreAnnotations.SentenceIndexAnnotation.class);
        int sentIndex = annotatedIndex != null ? annotatedIndex : position;
        Tree tree = sentence.get(TreeCoreAnnotations.TreeAnnotation.class);
        if (tree == null) {
          throw new IllegalStateException("Error: cannot process tregex operations with no constituency tree annotations.  Perhaps need to reinitialize the server with the parse annotator");
        }
        TregexMatcher matcher = pattern.matcher(tree);

        int i = 0;
        while (matcher.find()) {
          sentWriter.set(Integer.toString(i++), (Consumer<JSONOutputter.Writer>) (JSONOutputter.Writer matchWriter) -> {
            matchWriter.set("sentIndex", sentIndex);
            setTregexNode(matchWriter, matcher.getMatch());
            matchWriter.set("namedNodes", matcher.getNodeNames().stream().map(nodeName -> (Consumer<JSONOutputter.Writer>) (JSONOutputter.Writer namedNodeWriter) ->
              namedNodeWriter.set(nodeName, (Consumer<JSONOutputter.Writer>) (JSONOutputter.Writer nodeWriter) ->
                setTregexNode(nodeWriter, matcher.getNode(nodeName)))
            ));
          });
        }
      })));
  }

  /**
   * A handler for matching tregex patterns against constituency trees.
   */
  protected class TregexHandler implements HttpHandler {

    /**
     * A callback to call when an annotation job has finished.
     */
    private final Consumer<FinishedRequest> callback;

    /**
     * An authenticator to determine if we can perform this API request.
     */
    private final Predicate<Properties> authenticator;

    /**
     * Create a new Tregex Handler.
     * @param callback The callback to call when annotation has finished.
     */
    public TregexHandler(Predicate<Properties> authenticator, Consumer<FinishedRequest> callback) {
      this.callback = callback;
      this.authenticator = authenticator;
    }

    @Override
    public void handle(HttpExchange httpExchange) throws IOException {
      if (onBlockList(httpExchange)) {
        respondUnauthorized(httpExchange);
        return;
      }
      setHttpExchangeResponseHeaders(httpExchange);

      Properties props;
      try {
        props = getProperties(httpExchange);
      } catch (RejectedPropertyException e) {
        warn(e.getMessage());
        respondBadInput(e.getMessage(), httpExchange);
        return;
      }

      if (authenticator != null && ! authenticator.test(props)) {
        respondUnauthorized(httpExchange);
        return;
      }
      Map<String, String> params = getURLParams(httpExchange.getRequestURI());
      logRequest(httpExchange, props, params.get("pattern"));

      Future<Pair<String, Annotation>> response = submitRequest(httpExchange, () -> {
        try {
          // Get the document
          Annotation doc = getDocument(props, httpExchange);
          if (!doc.containsKey(CoreAnnotations.SentencesAnnotation.class)) {
            StanfordCoreNLP pipeline = mkStanfordCoreNLP(props);
            pipeline.annotate(doc);
          }

          // Construct the matcher
          // (get the pattern)
          if ( ! params.containsKey("pattern")) {
            respondBadInput("Missing required parameter 'pattern'", httpExchange);
            return Pair.makePair("", null);
          }
          String rawPattern = params.get("pattern");

          // (create the matcher)
          TregexPattern pattern = compilePattern(rawPattern, TregexPattern::compile);

          // Run Tregex
          return Pair.makePair(tregexToJSON(doc, pattern), doc);
        } catch (BadPatternException e) {
          warn(e.getMessage());
          try {
            respondBadInput(e.getMessage(), httpExchange);
          } catch (IOException ignored) {
          }
        } catch (Exception e) {
          warn(e);
          try {
            respondError(e.getClass().getName() + ": " + e.getMessage(), httpExchange);
          } catch (IOException ignored) {
          }
        }
        return Pair.makePair("", null);
      });

      // Send response
      try {
        int timeout = getTimeout(props, httpExchange);
        if (lastPipeline.get() == null) {
          timeout = timeout + 60000; // add 60 seconds for loading a pipeline if needed
        }
        Pair<String, Annotation> pair = response.get(timeout, TimeUnit.MILLISECONDS);
        Annotation completedAnnotation = pair.second;
        byte[] content = pair.first.getBytes(StandardCharsets.UTF_8);
        sendAndGetResponse(httpExchange, content);
        if (completedAnnotation != null && ! StringUtils.isNullOrEmpty(props.getProperty("annotators"))) {
          callback.accept(new FinishedRequest(props, completedAnnotation, params.get("pattern"), null));
        }
      } catch (InterruptedException | ExecutionException | TimeoutException e) {
        respondQueryFailed("Tregex", e, httpExchange);
      }
    }
  }

  /**
   * A handler for executing scenegraph on text
   */
  protected class SceneGraphHandler implements HttpHandler {

    /**
     * An authenticator to determine if we can perform this API request.
     */
    private final Predicate<Properties> authenticator;

    /**
     * Create a new SceneGraphHandler.
     * <br>
     * It's not clear what a callback would do with this, since there's no Annotation at the end of a SceneGraph call,
     * so we just skip it.
     *
     * @param authenticator The callback to call when annotation has finished.
     */
    public SceneGraphHandler(Predicate<Properties> authenticator) {
      this.authenticator = authenticator;
    }

    @Override
    public void handle(HttpExchange httpExchange) throws IOException {
      if (onBlockList(httpExchange)) {
        respondUnauthorized(httpExchange);
        return;
      }
      setHttpExchangeResponseHeaders(httpExchange);

      Properties props;
      try {
        props = getProperties(httpExchange);
      } catch (RejectedPropertyException e) {
        warn(e.getMessage());
        respondBadInput(e.getMessage(), httpExchange);
        return;
      }

      if (authenticator != null && ! authenticator.test(props)) {
        respondUnauthorized(httpExchange);
        return;
      }
      Map<String, String> params = getURLParams(httpExchange.getRequestURI());
      logRequest(httpExchange, props, params.get("pattern"));

      Future<Pair<String, SceneGraph>> response = submitRequest(httpExchange, () -> {
          try {
            // Get the document
            String request = getSceneGraphRequest(props, httpExchange);
            if (request == null || request.equals("")) {
              respondBadInput("Blank input in scenegraph", httpExchange);
              return Pair.makePair("", null);
            }
            RuleBasedParser parser = mkSceneGraphParser();

            SceneGraph graph = parser.parse(request);
            if (graph == null) {
              respondError("Something weird happened and the text could not be parsed!", httpExchange);
            }
            return Pair.makePair(request, graph);
          } catch (RuntimeException e) {
            warn(e);
            try {
              respondError(e.getClass().getName() + ": " + e.getMessage(), httpExchange);
            } catch (IOException ignored) {
            }
          }
          return Pair.makePair("", null);
        });

      // Send response
      try {
        int timeout = getTimeout(props, httpExchange);
        if (sceneParser == null) {
          timeout = timeout + 60000; // add 60 seconds for loading a pipeline if needed
        }
        Pair<String, SceneGraph> pair = response.get(timeout, TimeUnit.MILLISECONDS);
        SceneGraph graph = pair.second;
        if (graph == null) {
          // already responded with an error
          return;
        }

        final StanfordCoreNLP.OutputFormat of;
        try {
          of = StanfordCoreNLP.OutputFormat.valueOf(props.getProperty("outputFormat", "json").toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
          String badFormat = props.getProperty("outputFormat");
          log("Received bad output format in scenegraph '" + badFormat + "'");
          respondBadInput("Interface scenegraph does not handle output format '" + badFormat + "'", httpExchange);
          return;
        }

        final String result;
        switch(of) {
        case JSON:
          int id = PropertiesUtils.getInt(props, "id", -1);
          String url = props.getProperty("url", "");
          String phrase = pair.first;
          result = graph.toJSON(id, url, phrase);
          break;
        case TEXT:
          result = graph.toReadableString();
          break;
        default:
          log("Received unhanded output format in scenegraph '" + of + "'");
          respondBadInput("Interface scenegraph does not handle output format " + of, httpExchange);
          return;
        }

        byte[] content = result.getBytes(StandardCharsets.UTF_8);
        sendAndGetResponse(httpExchange, content);
      } catch (InterruptedException | ExecutionException | TimeoutException e) {
        respondQueryFailed("scenegraph", e, httpExchange);
      }
    }
  }

  private static void sendAndGetResponse(HttpExchange httpExchange, byte[] response) throws IOException {
    if (response.length > 0) {
      httpExchange.getResponseHeaders().add("Content-type", "application/json");
      httpExchange.getResponseHeaders().add("Content-length", Integer.toString(response.length));
      httpExchange.sendResponseHeaders(HTTP_OK, response.length);
      httpExchange.getResponseBody().write(response);
      httpExchange.close();
    }
  }


  /** The context for -ssl, shared by the main server and the liveness server so that a password is only asked for once */
  private SSLContext sslContext = null;

  /** The password given for a keystore does not open it */
  private static class KeystorePasswordException extends IOException {
    private static final long serialVersionUID = 1L;

    KeystorePasswordException(String key, Throwable cause) {
      super("Wrong password for the SSL keystore " + key + ".  Use -keyPassword or the environment variable " +
            KEY_PASSWORD_VARIABLE + " to give its password", cause);
    }
  }

  private static KeyStore loadKeystore(String key, String password) throws IOException, GeneralSecurityException {
    // JKS keystores can be loaded as PKCS12, and vice versa, unless the JDK is configured otherwise
    KeyStore ks = KeyStore.getInstance("JKS");
    try (InputStream is = IOUtils.getInputStreamFromURLOrClasspathOrFileSystem(key)) {
      ks.load(is, password.toCharArray());
    } catch (IOException e) {
      if (e.getCause() instanceof UnrecoverableKeyException) {
        throw new KeystorePasswordException(key, e);
      }
      throw e;
    }
    return ks;
  }

  private static boolean opensKeystore(String key, String password) throws IOException, GeneralSecurityException {
    try {
      loadKeystore(key, password);
      return true;
    } catch (KeystorePasswordException e) {
      return false;
    }
  }

  /**
   * Find the password for a keystore.
   *<br>
   * In order, this uses the command line option, the environment variable, the default password
   * if that opens the keystore, and up to three attempts at asking the user.
   * The default keystore always uses the default password, unless the option is set.
   *
   * @param option The value of -keyPassword, or null if it was not set
   * @param variable The value of the environment variable, or null if it was not set
   * @param prompt Asks the user for the password.  Returns null if there is no way to ask
   */
  static String findKeyPassword(String key, String option, String variable, Supplier<char[]> prompt) throws IOException, GeneralSecurityException {
    if (option != null) {
      return option;
    }
    if (DEFAULT_KEY.equals(key)) {
      return DEFAULT_KEY_PASSWORD;
    }
    if (variable != null && ! variable.isEmpty()) {
      return variable;
    }
    if ( ! opensKeystore(key, DEFAULT_KEY_PASSWORD)) {
      for (int attempt = 0; attempt < 3; ++attempt) {
        char[] answer = prompt.get();
        if (answer == null) {
          break;
        }
        String password = new String(answer);
        if (opensKeystore(key, password)) {
          return password;
        }
        warn("Wrong password for the SSL keystore " + key);
      }
    }
    // if this is not the password, loading the keystore will report the error
    return DEFAULT_KEY_PASSWORD;
  }

  /** Ask for the password on the terminal, without showing what is typed.  Returns null if there is no terminal */
  private static char[] askKeyPassword(String key) {
    Console console = System.console();
    return console == null ? null : console.readPassword("Password for the SSL keystore %s: ", key);
  }

  /**
   * Make an SSLContext which identifies the server using the private key in a keystore.
   *
   * @param key The path of a JKS or PKCS12 keystore, on the classpath or the file system
   * @param password The password of both the keystore and the private key in it
   * @throws IOException if the keystore could not be read, such as if the password is wrong
   * @throws GeneralSecurityException if the keystore does not have a private key which can be used
   */
  static SSLContext loadSSLContext(String key, String password) throws IOException, GeneralSecurityException {
    KeyStore ks = loadKeystore(key, password);

    boolean hasPrivateKey = false;
    for (String alias : Collections.list(ks.aliases())) {
      hasPrivateKey = hasPrivateKey || ks.isKeyEntry(alias);
    }
    if ( ! hasPrivateKey) {
      // the server would start, but every connection to it would fail
      throw new KeyStoreException("The SSL keystore " + key + " does not have a private key.  " +
                                  "A keystore made by importing only a certificate cannot be used for a server");
    }

    KeyManagerFactory kmf = KeyManagerFactory.getInstance("SunX509");
    try {
      kmf.init(ks, password.toCharArray());
    } catch (UnrecoverableKeyException e) {
      throw new KeyStoreException("The private key in the SSL keystore " + key + " has a different password from the keystore.  " +
                                  "They need to be the same", e);
    }
    SSLContext sslContext = SSLContext.getInstance("TLS");
    sslContext.init(kmf.getKeyManagers(), null, null);
    return sslContext;
  }


  private HttpsServer addSSLContext(HttpsServer server) {
    log("Adding SSL context to server; key=" + StanfordCoreNLPServer.key);
    try {
      if (sslContext == null) {
        if (DEFAULT_KEY.equals(StanfordCoreNLPServer.key)) {
          warn("The default SSL key is public, so connections are not secure.  Use -key to provide a different one");
        }
        String password = findKeyPassword(StanfordCoreNLPServer.key, StanfordCoreNLPServer.keyPassword,
                                          System.getenv(KEY_PASSWORD_VARIABLE),
                                          () -> askKeyPassword(StanfordCoreNLPServer.key));
        sslContext = loadSSLContext(StanfordCoreNLPServer.key, password);
      }

      // Add SSL support to the server
      server.setHttpsConfigurator(new HttpsConfigurator(sslContext) {
        @Override
        public void configure(HttpsParameters params) {
          SSLContext context = getSSLContext();
          SSLEngine engine = context.createSSLEngine();
          params.setNeedClientAuth(false);
          params.setCipherSuites(engine.getEnabledCipherSuites());
          params.setProtocols(engine.getEnabledProtocols());
          params.setSSLParameters(context.getDefaultSSLParameters());
        }
      });

      // Return
      return server;
    } catch (IOException | GeneralSecurityException e) {
      throw new RuntimeException(e);
    }
  }


  /**
   * If we have a separate liveness port, start a server on a separate thread pool whose only
   * job is to watch for when the CoreNLP server becomes ready.
   * This will also immediately signal liveness.
   *
   * @param live The boolean to track when CoreNLP has initialized and the server is ready
   *             to serve requests.
   */
  private void livenessServer(AtomicBoolean live) {
    if (this.serverPort != this.statusPort) {
      try {
        // Create the server
        if (this.ssl) {
          statusServer = addSSLContext(HttpsServer.create(new InetSocketAddress(statusPort), 0)); // 0 is the default 'backlog'
        } else {
          statusServer = HttpServer.create(new InetSocketAddress(statusPort), 0); // 0 is the default 'backlog'
        }
        // Add the two status endpoints
        withAuth(statusServer.createContext("/live", new LiveHandler()), Optional.empty());
        withAuth(statusServer.createContext("/ready", new ReadyHandler(live)), Optional.empty());
        // Start the server
        statusServer.start();
        // Server started
        log("Liveness server started at " + statusServer.getAddress());
      } catch (IOException e) {
        err("Could not start liveness server. This will probably result in very bad things happening soon.", e);
      }
    }
  }


  /**
   * Returns the implementing Http server.
   */
  public Optional<HttpServer> getServer() {
    return Optional.ofNullable(server);
  }



  /** @see StanfordCoreNLPServer#run(Optional, Predicate, Consumer, StanfordCoreNLPServer.FileHandler, boolean, AtomicBoolean) */
  @Override
  public void run() {
    // Set the static page handler
    try {
      AtomicBoolean live = new AtomicBoolean(false);
      this.livenessServer(live);
      FileHandler homepage = new FileHandler(readDemoFile("corenlp-brat.html"), "text/html");
      run(Optional.empty(), req -> true, obj -> {}, homepage, false, live);
    } catch (IOException e) {
      throw new RuntimeIOException(e);
    }
  }


  /**
   * Log anything a handler throws which it did not expect, such as an OutOfMemoryError, and tell the client.
   *<br>
   * Otherwise, Java's HttpServer does not log exceptions, only prints errors to stderr, and leaves
   * the client waiting for a response in the case of an error.
   */
  private static class UnexpectedErrorFilter extends Filter {
    @Override
    public String description() {
      return "Logs unexpected errors";
    }

    @Override
    public void doFilter(HttpExchange httpExchange, Chain chain) throws IOException {
      try {
        chain.doFilter(httpExchange);
      } catch (RuntimeException | Error e) {
        err("Unexpected error when handling " + httpExchange.getRequestURI().getRawPath());
        err(e);
        try {
          respondError(e.getClass().getName() + ": " + e.getMessage(), httpExchange);
        } catch (IOException ignored) {
          // either the client is gone, or part of a response was already sent
        } finally {
          httpExchange.close();
        }
      }
    }
  }

  /**
   * Enable authentication for this endpoint, along with the logging of unexpected errors
   *
   * @param context The context to enable authentication for.
   * @param credentials The optional credentials to enforce. This is a (key,value) pair
   */
  @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
  private static void withAuth(HttpContext context, Optional<Pair<String,String>> credentials) {
    context.getFilters().add(new UnexpectedErrorFilter());
    credentials.ifPresent(c -> context.setAuthenticator(new BasicAuthenticator("corenlp") {
      @Override
      public boolean checkCredentials(String user, String pwd) {
        return user.equals(c.first) && pwd.equals(c.second);
      }
    }));
  }


  /**
   * Run the server.
   * This method registers the handlers, and initializes the HTTP server.
   *<br>
   * If the server cannot start, this logs the reason and returns.
   */
  @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
  public void run(Optional<Pair<String,String>> basicAuth,
                  Predicate<Properties> authenticator,
                  Consumer<FinishedRequest> callback,
                  FileHandler homepage,
                  boolean https,
                  AtomicBoolean live) {
    try {
      startServer(basicAuth, authenticator, callback, homepage, https, live);
    } catch (IOException e) {
      warn(e);
    }
  }

  /**
   * Does the work of {@link #run(Optional, Predicate, Consumer, FileHandler, boolean, AtomicBoolean)}.
   *
   * @throws IOException if the server could not start, such as when the port is already in use.
   *                     Nothing is left running in that case, including the status server.
   */
  @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
  private void startServer(Optional<Pair<String,String>> basicAuth,
                           Predicate<Properties> authenticator,
                           Consumer<FinishedRequest> callback,
                           FileHandler homepage,
                           boolean https,
                           AtomicBoolean live) throws IOException {
    try {
      try {
        if (https) {
          server = addSSLContext(HttpsServer.create(new InetSocketAddress(serverPort), 0)); // 0 is the default 'backlog'
        } else {
          server = HttpServer.create(new InetSocketAddress(serverPort), 0); // 0 is the default 'backlog'
        }
      } catch (SocketException e) {
        // the original message does not say which port
        throw new IOException("Could not listen on port " + serverPort + ": " + e.getMessage(), e);
      }
      uriContext = normalizeUriContext(uriContext);
      withAuth(server.createContext(uriContext.isEmpty() ? "/" : uriContext,
                                    new CoreNLPHandler(defaultProps, authenticator, callback, homepage, uriContext + "/")), basicAuth);
      withAuth(server.createContext(uriContext+"/tokensregex", new TokensRegexHandler(authenticator, callback)), basicAuth);
      withAuth(server.createContext(uriContext+"/semgrex", new SemgrexHandler(authenticator, callback)), basicAuth);
      withAuth(server.createContext(uriContext+"/tregex", new TregexHandler(authenticator, callback)), basicAuth);
      withAuth(server.createContext(uriContext+"/scenegraph", new SceneGraphHandler(authenticator)), basicAuth);

      withAuth(server.createContext(uriContext+"/corenlp-brat.js", new FileHandler(readDemoFile("corenlp-brat.js"), "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/corenlp-brat.cs", new FileHandler("edu/stanford/nlp/pipeline/demo/corenlp-brat.css", "text/css")), basicAuth);
      withAuth(server.createContext(uriContext+"/corenlp-parseviewer.js", new FileHandler("edu/stanford/nlp/pipeline/demo/corenlp-parseviewer.js", "application/javascript")), basicAuth);

      withAuth(server.createContext(uriContext+"/style-vis.css", new FileHandler("edu/stanford/nlp/pipeline/demo/style-vis.css", "text/css")), basicAuth);

      withAuth(server.createContext(uriContext+"/static/fonts/Astloch-Bold.ttf", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/Astloch-Bold.ttf", "font/ttfx")), basicAuth);
      withAuth(server.createContext(uriContext+"/static/fonts/Liberation_Sans-Regular.ttf", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/LiberationSans-Regular.ttf", "font/ttf")), basicAuth);
      withAuth(server.createContext(uriContext+"/static/fonts/PT_Sans-Caption-Web-Regular.ttf", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/PTSansCaption-Regular.ttf", "font/ttf")), basicAuth);

      withAuth(server.createContext(uriContext+"/favicon.ico", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/favicon.ico", "image/x-icon")), basicAuth);

      // libraries for the web page.  see web-library-licenses.txt
      withAuth(server.createContext(uriContext+"/jquery-3.8.0.min.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/jquery-3.8.0.min.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/bootstrap-5.3.9.min.css", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/bootstrap-5.3.9.min.css", "text/css")), basicAuth);
      withAuth(server.createContext(uriContext+"/bootstrap-5.3.9.min.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/bootstrap-5.3.9.min.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/chosen-1.8.7.min.css", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/chosen-1.8.7.min.css", "text/css")), basicAuth);
      withAuth(server.createContext(uriContext+"/chosen-1.8.7.jquery.min.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/chosen-1.8.7.jquery.min.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/chosen-sprite.png", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/chosen-sprite.png", "image/png")), basicAuth);
      withAuth(server.createContext(uriContext+"/chosen-sprite@2x.png", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/chosen-sprite@2x.png", "image/png")), basicAuth);

      withAuth(server.createContext(uriContext+"/annotation_log.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/annotation_log.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/configuration.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/configuration.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/dispatcher.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/dispatcher.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/head.load.min.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/head.load.min.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/jquery.svg.min.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/jquery.svg.min.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/jquery.svgdom.min.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/jquery.svgdom.min.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/url_monitor.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/url_monitor.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/util.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/util.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/visualizer.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/visualizer.js", "application/javascript")), basicAuth);
      withAuth(server.createContext(uriContext+"/webfont.js", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/webfont.js", "application/javascript")), basicAuth);

      withAuth(server.createContext(uriContext+"/img/corenlp-title.png", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/corenlp-title.png", "image/png")), basicAuth);
      withAuth(server.createContext(uriContext+"/img/loading.gif", new BytesFileHandler("edu/stanford/nlp/pipeline/demo/loading.gif", "image/gif")), basicAuth);

      // crawlers only look for this at the root, so it does not use uriContext
      String robots = robotsText(uriContext);
      withAuth(server.createContext("/robots.txt", exchange -> respondText(HTTP_OK, robots, exchange)), Optional.empty());
      withAuth(server.createContext(uriContext+"/ping", new PingHandler()), Optional.empty());
      withAuth(server.createContext(uriContext+"/shutdown", new ShutdownHandler()), basicAuth);
      if (this.serverPort == this.statusPort) {
        withAuth(server.createContext(uriContext+"/live", new LiveHandler()), Optional.empty());
        withAuth(server.createContext(uriContext+"/ready", new ReadyHandler(live)), Optional.empty());

      }
      server.setExecutor(serverExecutor);
      // wait until we have the port before writing the key.  if another server is using the port,
      // the file probably has the key for that server
      Path tmpdir = Paths.get(System.getProperty("java.io.tmpdir"));
      String uncleanExit = describeUncleanExit(tmpdir.resolve(shutdownKeyFileName));
      if (uncleanExit != null) {
        warn(uncleanExit);
      }
      Path keyFile = writeShutdownKey(tmpdir, shutdownKeyFileName, shutdownKey);
      keyFile.toFile().deleteOnExit();
      server.start();
      live.set(true);
      log("StanfordCoreNLPServer listening at " + server.getAddress());
    } finally {
      if (!live.get()) {
        if (server != null) {
          server.stop(0);
        }
        if (statusServer != null) {
          statusServer.stop(0);
        }
      }
    }
  }

  /** Why the server is about to exit, if it is on purpose.  Otherwise, null */
  private static volatile String shutdownReason; // = null;

  /**
   * Describe why Java is shutting down, along with how long it ran and how much memory it was using.
   * To be called from a shutdown hook.
   *<br>
   * The thread which started the shutdown is still waiting for the hooks, so its stack shows
   * what happened.  For a signal, Java uses a thread with a name such as "SIGTERM handler".
   * There are no hooks at all for SIGKILL or a crash of Java itself.
   */
  private static String describeShutdown() {
    Runtime runtime = Runtime.getRuntime();
    long minutes = ManagementFactory.getRuntimeMXBean().getUptime() / 60000;
    String status = String.format("Ran for %d days, %d hours, and %d minutes.  Using %d MB of memory, with a limit of %d MB",
                                  minutes / (24 * 60), minutes / 60 % 24, minutes % 60,
                                  (runtime.totalMemory() - runtime.freeMemory()) >> 20, runtime.maxMemory() >> 20);
    if (shutdownReason != null) {
      return shutdownReason + "\n" + status;
    }
    for (Map.Entry<Thread, StackTraceElement[]> entry : Thread.getAllStackTraces().entrySet()) {
      StackTraceElement[] stack = entry.getValue();
      if (Arrays.stream(stack).noneMatch(frame -> frame.getClassName().equals("java.lang.Shutdown"))) {
        continue;
      }
      String name = entry.getKey().getName();
      if (name.startsWith("SIG")) {
        return "Received " + name.split(" ")[0] + "\n" + status;
      }
      if (Arrays.stream(stack).anyMatch(frame -> frame.getMethodName().equals("exit"))) {
        return "System.exit was called by thread " + name + "\n" + status + "\n  " +
          Arrays.stream(stack).map(StackTraceElement::toString).collect(Collectors.joining("\n  "));
      }
    }
    return "The reason is unknown\n" + status;
  }

  /**
   * Read the command line arguments and run the server.
   *
   * @param args The command line arguments
   *
   * @throws IOException Thrown if we could not start / run the server.
   */
  public static StanfordCoreNLPServer launchServer(String[] args) throws IOException {
    // Add a bit of logging
    log("--- " + StanfordCoreNLPServer.class.getSimpleName() + "#main() called ---");
    String build = System.getenv("BUILD");
    if (build != null) {
      log("    Build: " + build);
    }
    Runtime.getRuntime().addShutdownHook(new Thread(() -> log("CoreNLP Server is shutting down.  " + describeShutdown())));

    // Fill arguments
    ArgumentParser.fillOptions(StanfordCoreNLPServer.class, args);
    // get server properties from command line
    Properties serverProperties = StringUtils.argsToProperties(args);
    StanfordCoreNLPServer server = new StanfordCoreNLPServer(serverProperties);  // must come after filling global options
    ArgumentParser.fillOptions(server, args);
    // align status port and server port in case status port hasn't been set and
    // server port is not the default 9000
    if ( ! serverProperties.containsKey("status_port") && serverProperties.containsKey("port")) {
      server.statusPort = Integer.parseInt(serverProperties.getProperty("port"));
    }
    log("Threads: " + ArgumentParser.threads);

    // Start the liveness server
    AtomicBoolean live = new AtomicBoolean(false);
    server.livenessServer(live);

    // Create the homepage
    FileHandler homepage;
    try {
      homepage = new FileHandler(readDemoFile("corenlp-brat.html"), "text/html");
    } catch (IOException e) {
      throw new RuntimeIOException(e);
    }

    // Pre-load the models
    if (StanfordCoreNLPServer.preloadedAnnotators != null) {
      Properties props = new Properties();
      server.defaultProps.forEach((key1, value) -> props.setProperty(key1.toString(), value.toString()));
      // -preload flag alone means to load all default annotators
      // -preload flag with a list of annotators means to preload just that list (e.g. tokenize,ssplit,pos)
      String annotatorsToLoad = (StanfordCoreNLPServer.preloadedAnnotators.trim().equals("true")) ?
          server.defaultProps.getProperty("annotators") : StanfordCoreNLPServer.preloadedAnnotators;
      if (annotatorsToLoad != null)
        props.setProperty("annotators", annotatorsToLoad);
      try {
        new StanfordCoreNLP(props);
      } catch (Throwable throwable) {
        err("Could not pre-load annotators in server; encountered exception:");
        err(throwable);
      }
    }

    // Credentials
    Optional<Pair<String, String>> credentials = Optional.empty();
    if (server.username != null && server.password != null) {
      credentials = Optional.of(Pair.makePair(server.username, server.password));
    }

    // Run the server
    log("Starting server...");
    server.startServer(credentials, req -> true, res -> {}, homepage, server.ssl, live);

    return server;
  } // end launchServer


  /**
   * The main method.  If the server cannot start, the exit status is 1, so that whatever
   * launched it, such as systemd or a script, can tell.
   */
  public static void main(String[] args) {
    // Java prints these to stderr by default, which might not be where the log is
    Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
      err("Uncaught exception in thread " + thread.getName());
      err(e);
    });
    try {
      launchServer(args);
    } catch (Throwable e) {
      err("Could not start the server:");
      err(e);
      shutdownReason = "It could not start";
      // exit explicitly, as threads which are still running would keep the program alive
      System.exit(1);
    }
  }
}
