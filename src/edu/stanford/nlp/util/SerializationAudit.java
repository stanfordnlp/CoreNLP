package edu.stanford.nlp.util;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectStreamConstants;
import java.io.OptionalDataException;
import java.io.PrintStream;
import java.io.StreamCorruptedException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListSet;

import edu.stanford.nlp.io.IOUtils;
import edu.stanford.nlp.util.logging.Redwood;

/**
 * An {@link ObjectInputFilter} that records the name of every class
 * (for arrays, the base component class) seen during deserialization,
 * without rejecting anything.
 * <p>
 * Usage:
 * <pre>{@code
 * SerializationAudit audit = new SerializationAudit();
 * ois.setObjectInputFilter(audit);
 * // after deserializing:
 * audit.printSeenClasses();
 * }</pre>
 * The audit may be installed as the JVM-wide filter, which can call it from several
 * threads at once, so it keeps the classes in a thread-safe set.
 * <p>
 * It can also be run from the command line; see {@link #main}.
 */
public final class SerializationAudit implements ObjectInputFilter {
  private static final Redwood.RedwoodChannels log = Redwood.channels(SerializationAudit.class);

  private final Set<String> seenClasses = new ConcurrentSkipListSet<>();

  /** Creates an audit that has not yet seen any classes. */
  public SerializationAudit() { }

  public ObjectInputFilter.Status checkInput(FilterInfo info) {
    Class<?> clazz = info.serialClass();

    if (clazz != null) {
      Class<?> base = clazz;
      while (base.isArray()) {
        base = base.getComponentType();
      }

      seenClasses.add(base.getName());
    }

    return ObjectInputFilter.Status.UNDECIDED;
  }

  /** Returns the names of the classes seen so far, in sorted order. */
  public Set<String> seenClasses() {
    return seenClasses;
  }

  /** Prints the names of the classes seen so far to stdout, one per line, in sorted order. */
  public void printSeenClasses() {
    seenClasses.forEach(System.out::println);
  }

  /** What {@link #auditFile} found in one file */
  static class FileContents {
    /** The class of each object in the file, in order */
    final List<String> objectClasses = new ArrayList<>();
    /** The number of separate object streams in the file */
    int streams = 0;
  }

  /** A ByteArrayInputStream which says how far it has been read */
  private static class PositionedInputStream extends ByteArrayInputStream {
    PositionedInputStream(byte[] data, int offset) {
      super(data, offset, data.length - offset);
    }

    int position() {
      return pos;
    }
  }

  /** The bytes at the start of every object stream: the magic number and version */
  private static final byte[] STREAM_HEADER = {
    (byte) (ObjectStreamConstants.STREAM_MAGIC >> 8), (byte) ObjectStreamConstants.STREAM_MAGIC,
    (byte) (ObjectStreamConstants.STREAM_VERSION >> 8), (byte) ObjectStreamConstants.STREAM_VERSION,
  };

  /** Returns the position of the next object stream header in {@code data} at or after {@code from}, or -1 */
  private static int nextStreamHeader(byte[] data, int from) {
    for (int i = Math.max(from, 0); i + STREAM_HEADER.length <= data.length; ++i) {
      if (data[i] == STREAM_HEADER[0] && data[i + 1] == STREAM_HEADER[1] &&
          data[i + 2] == STREAM_HEADER[2] && data[i + 3] == STREAM_HEADER[3]) {
        return i;
      }
    }
    return -1;
  }

  /**
   * How far before the point an object stream stopped to look for the next stream header.
   * An ObjectInputStream reads ahead of what it returns, by at most its block buffer.
   */
  private static final int READ_AHEAD = 1024;

  /**
   * Reads every serialized object in {@code path}, recording the classes in {@code audit},
   * and returns the class of each object read.
   * <br>
   * {@code path} may be a file, a classpath resource, or a URL, and may be gzipped, as
   * for {@link IOUtils#getInputStreamFromURLOrClasspathOrFileSystem}.  The whole file is
   * read into memory.
   * <br>
   * Some models mix serialized objects with other data, and this reads the objects anyway.
   * Primitive values written through the object stream itself are skipped.  Other data
   * ends that object stream, and reading continues at the next object stream in the file,
   * found by its header.  For example, a POS tagger model is an object stream holding its
   * {@code TaggerConfig}, then data written directly, then a second object stream holding
   * its {@code Extractors}.
   *
   * @throws StreamCorruptedException if the file does not start with an object stream
   */
  static FileContents auditFile(String path, SerializationAudit audit) throws IOException, ClassNotFoundException {
    byte[] data;
    try (InputStream is = IOUtils.getInputStreamFromURLOrClasspathOrFileSystem(path)) {
      data = is.readAllBytes();
    }
    if (nextStreamHeader(data, 0) != 0) {
      throw new StreamCorruptedException(path + " does not start with a serialized object stream");
    }

    FileContents contents = new FileContents();
    int start = 0;
    while (start >= 0) {
      PositionedInputStream in = new PositionedInputStream(data, start);
      int objectsBefore = contents.objectClasses.size();
      try (ObjectInputStream ois = new ObjectInputStream(in)) {
        ois.setObjectInputFilter(audit);
        while (true) {
          try {
            Object object = ois.readObject();
            contents.objectClasses.add(object == null ? "null" : object.getClass().getTypeName());
          } catch (OptionalDataException e) {
            if (e.eof || e.length == 0) {
              break;
            }
            // primitive values written through this object stream; skip them and keep going
            ois.skipBytes(e.length);
          } catch (EOFException | StreamCorruptedException e) {
            // the end of the file, or data which is not part of this object stream
            break;
          }
        }
      }
      // a "stream" with no objects was four bytes of other data which looked like a header
      if (contents.objectClasses.size() > objectsBefore) {
        ++contents.streams;
      }
      start = nextStreamHeader(data, Math.max(start + STREAM_HEADER.length, in.position() - READ_AHEAD));
    }
    return contents;
  }

  /**
   * Installs a new audit as the JVM-wide serialization filter, calls {@code className.main(args)},
   * and prints the classes the audit saw when the JVM exits.
   * <br>
   * The JVM-wide filter applies to every {@link ObjectInputStream} which does not set a
   * filter of its own, so this records the classes a program deserializes through any of
   * its loaders.  The list is printed from a shutdown hook, since the program may call
   * {@link System#exit}.  The program gets a {@link System#out} whose {@code close()} only
   * flushes, since some programs close it when they finish, as {@code MaxentTagger} does,
   * which would otherwise close standard output before the list is printed.
   */
  static void runWithAudit(String className, String[] args) throws Exception {
    SerializationAudit audit = new SerializationAudit();
    try {
      ObjectInputFilter.Config.setSerialFilter(audit);
    } catch (IllegalStateException e) {
      throw new IllegalStateException("A JVM-wide serialization filter is already set, perhaps with -Djdk.serialFilter, so the audit cannot be installed", e);
    }
    // Give the program a System.out which it cannot close, since closing it would close
    // standard output itself, and the classes are printed there at exit.
    PrintStream stdout = System.out;
    System.setOut(new PrintStream(new FilterOutputStream(stdout) {
      @Override
      public void write(byte[] b, int off, int len) throws IOException {
        out.write(b, off, len);
      }

      @Override
      public void close() throws IOException {
        flush();
      }
    }, true));
    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
      stdout.println("# Classes deserialized by " + className);
      audit.seenClasses().forEach(stdout::println);
      stdout.flush();
    }));

    Method main = Class.forName(className).getMethod("main", String[].class);
    try {
      main.invoke(null, (Object) args);
    } catch (InvocationTargetException e) {
      Throwable cause = e.getCause();
      if (cause instanceof Exception) {
        throw (Exception) cause;
      }
      if (cause instanceof Error) {
        throw (Error) cause;
      }
      throw e;
    }
  }

  private static void usage() {
    System.err.println("Usage:");
    System.err.println("  java edu.stanford.nlp.util.SerializationAudit [-each] FILE ...");
    System.err.println("    Reads the serialized objects in each FILE, which may be a file, a classpath resource,");
    System.err.println("    or a URL, and prints the class of each object, then all the classes they contain.");
    System.err.println("    With -each, prints the contained classes for each FILE separately rather than together.");
    System.err.println("    Files which mix objects with other data, such as POS tagger models, are read too.");
    System.err.println("  java edu.stanford.nlp.util.SerializationAudit -run CLASS [ARGS ...]");
    System.err.println("    Runs CLASS.main(ARGS) and prints every class it deserializes, through any loader,");
    System.err.println("    such as everything a StanfordCoreNLP pipeline loads.");
    System.err.println("Both deserialize the files they read, so only audit models from sources you trust.");
  }

  /**
   * Prints the classes deserialized from model files, or by a whole program.
   * <br>
   * {@code java edu.stanford.nlp.util.SerializationAudit [-each] FILE ...} reads the serialized
   * objects in each file, classpath resource, or URL, as {@link #auditFile} does.  For each file it
   * prints a comment line with the class of each object, then the classes they contain: all together,
   * or for each file with {@code -each}.  For example,
   * {@code SerializationAudit edu/stanford/nlp/models/ner/english.all.3class.distsim.crf.ser.gz}.
   * <br>
   * {@code java edu.stanford.nlp.util.SerializationAudit -run CLASS [ARGS ...]} runs another
   * program with the audit as the JVM-wide filter, as {@link #runWithAudit} does, to audit
   * everything it deserializes through any loader.  It prints only the contained classes,
   * since a filter cannot reliably tell which objects were top-level ones.  For example
   * {@code -run edu.stanford.nlp.pipeline.StanfordCoreNLP -annotators tokenize,pos,ner,parse -file input.txt}.
   * <br>
   * Both modes deserialize what they read, and the audit records classes without blocking
   * any, so only audit models from sources you trust.
   */
  public static void main(String[] args) throws Exception {
    if (args.length == 0 || args[0].equals("-help") || args[0].equals("-h")) {
      usage();
      return;
    }

    if (args[0].equals("-run")) {
      if (args.length < 2) {
        usage();
        System.exit(1);
      }
      runWithAudit(args[1], Arrays.copyOfRange(args, 2, args.length));
      return;
    }

    boolean each = args[0].equals("-each");
    String[] paths = each ? Arrays.copyOfRange(args, 1, args.length) : args;
    if (paths.length == 0) {
      usage();
      System.exit(1);
    }

    SerializationAudit total = new SerializationAudit();
    boolean failed = false;
    for (String path : paths) {
      SerializationAudit audit = each ? new SerializationAudit() : total;
      try {
        FileContents contents = auditFile(path, audit);
        // the classes of the objects themselves, as comments, so the class lists stay easy to extract
        System.out.println("# " + path + ": " + String.join(", ", contents.objectClasses) +
                           (contents.streams > 1 ? " (in " + contents.streams + " object streams)" : ""));
        if (each) {
          audit.printSeenClasses();
        }
      } catch (IOException | ClassNotFoundException e) {
        log.error(path + ": could not read: " + e);
        failed = true;
      }
    }
    if (!each) {
      total.printSeenClasses();
    }
    if (failed) {
      System.exit(1);
    }
  }
}
