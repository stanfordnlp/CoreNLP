package edu.stanford.nlp.util;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.OptionalDataException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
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

  /**
   * Reads every serialized object in {@code path}, recording the classes in {@code audit}.
   * <br>
   * {@code path} may be a file, a classpath resource, or a URL, and may be gzipped, as
   * for {@link IOUtils#getInputStreamFromURLOrClasspathOrFileSystem}.  Reading stops at
   * the end of the stream, or at data which is not a serialized object, such as the
   * primitive values which the POS tagger writes after its configuration.  In that case
   * the classes of the rest of the file are not seen, and this logs a warning.
   *
   * @return the number of objects read
   */
  static int auditFile(String path, SerializationAudit audit) throws IOException, ClassNotFoundException {
    int objects = 0;
    try (InputStream is = IOUtils.getInputStreamFromURLOrClasspathOrFileSystem(path);
         ObjectInputStream ois = new ObjectInputStream(is)) {
      ois.setObjectInputFilter(audit);
      while (true) {
        try {
          ois.readObject();
          ++objects;
        } catch (EOFException e) {
          break;
        } catch (OptionalDataException e) {
          if (!e.eof) {
            log.warn(path + ": found data which is not a serialized object after " + objects +
                     (objects == 1 ? " object" : " objects") +
                     ", so the rest of the file was not read.  Use -run with the program" +
                     " which loads this model to see every class it deserializes.");
          }
          break;
        }
      }
    }
    return objects;
  }

  /**
   * Installs a new audit as the JVM-wide serialization filter, calls {@code className.main(args)},
   * and prints the classes the audit saw when the JVM exits.
   * <br>
   * The JVM-wide filter applies to every {@link ObjectInputStream} which does not set a
   * filter of its own, so this records the classes a program deserializes through any of
   * its loaders.  The list is printed from a shutdown hook, since the program may call
   * {@link System#exit}.
   */
  static void runWithAudit(String className, String[] args) throws Exception {
    SerializationAudit audit = new SerializationAudit();
    try {
      ObjectInputFilter.Config.setSerialFilter(audit);
    } catch (IllegalStateException e) {
      throw new IllegalStateException("A JVM-wide serialization filter is already set, perhaps with -Djdk.serialFilter, so the audit cannot be installed", e);
    }
    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
      System.out.println("# Classes deserialized by " + className);
      audit.printSeenClasses();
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
    System.err.println("    or a URL, and prints the classes they contain.  With -each, prints them for each FILE");
    System.err.println("    separately rather than together.");
    System.err.println("  java edu.stanford.nlp.util.SerializationAudit -run CLASS [ARGS ...]");
    System.err.println("    Runs CLASS.main(ARGS) and prints every class it deserializes, through any loader.");
    System.err.println("    Use this for models which mix serialized objects with other data, such as the POS tagger.");
    System.err.println("Both deserialize the files they read, so only audit models from sources you trust.");
  }

  /**
   * Prints the classes deserialized from model files, or by a whole program.
   * <br>
   * {@code java edu.stanford.nlp.util.SerializationAudit [-each] FILE ...} reads each file,
   * classpath resource, or URL as a sequence of serialized objects, as {@link #auditFile} does,
   * and prints the classes they contain: all together, or for each file with {@code -each}.
   * For example,
   * {@code SerializationAudit edu/stanford/nlp/models/ner/english.all.3class.distsim.crf.ser.gz}.
   * <br>
   * {@code java edu.stanford.nlp.util.SerializationAudit -run CLASS [ARGS ...]} runs another
   * program with the audit as the JVM-wide filter, as {@link #runWithAudit} does.  Use this
   * for models which mix serialized objects with other data, such as the POS tagger, or to
   * audit everything a pipeline loads, for example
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
        int objects = auditFile(path, audit);
        if (each) {
          System.out.println("# " + path + " (" + objects + (objects == 1 ? " object)" : " objects)"));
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
