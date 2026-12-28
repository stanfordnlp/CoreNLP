package edu.stanford.nlp.pipeline;

import edu.stanford.nlp.ling.AnnotationLookup;
import edu.stanford.nlp.ling.CoreAnnotation;
import edu.stanford.nlp.semgraph.SemanticGraph;
import edu.stanford.nlp.semgraph.SemanticGraphCoreAnnotations;
import edu.stanford.nlp.trees.TreePrint;
import edu.stanford.nlp.util.PropertiesUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * An interface for outputting CoreNLP Annotations to different output
 * formats.
 * These are intended to be for more or less for human consumption (or for transferring
 * to other applications) -- that is, their output is not intended to be read back into
 * CoreNLP losslessly.
 *
 * For lossless (or near lossless) serialization,
 * see {@link edu.stanford.nlp.pipeline.AnnotationSerializer}; e.g.,
 * {@link edu.stanford.nlp.pipeline.ProtobufAnnotationSerializer}.
 *
 * @see edu.stanford.nlp.pipeline.XMLOutputter
 * @see edu.stanford.nlp.pipeline.JSONOutputter
 *
 * @author Gabor Angeli
 */
public abstract class AnnotationOutputter {

  private static final Options DEFAULT_OPTIONS = new Options();

  public static class Options {

    // These belong in Options, not AnnotationOutputter.  Java initializes them all before
    // AnnotationOutputter can create an Options, regardless of the order they are in
    // If they go in the outer class instead, initialization order may cause new Options()
    // to produce an object with null values for its defaults
    static final TreePrint DEFAULT_CONSTITUENCY_TREE_PRINTER = new TreePrint("penn");

    private static final String DEFAULT_KEYS = "idx,word,lemma,pos,ner,headidx,deprel";

    /** Should the document text be included as part of the XML output */
    public final boolean includeText;
    /** The output encoding to use */
    public final String encoding;
    /** If false, try to compress whitespace as much as possible to minimize the size of the output. This is
     *  particularly useful for sending over the wire. If true, the outputters should pretty-print the output.
     */
    public final boolean pretty;
    /** How to print a constituency tree for display. */
    public final TreePrint constituencyTreePrinter;
    /** How to print the dependencies for display. */
    public final SemanticGraph.OutputFormat dependencyTreeFormat;
    /** How many tokens of context to provide on each side of a coreference mention.  0 for no context */
    public final int coreferenceContextSize;
    /** If false, will print only non-singleton entities */
    public final boolean printSingletons;
    /** Provides a beam score cutoff on whether relations are printed
     *  (in XMLOutputter and TextOutputter from edu.stanford.nlp.ie.machinereading.structure.RelationMention).
     */
    public final double relationsBeam;
    /** Columns to print in CoNLL output. */
    public final List<Class<? extends CoreAnnotation<?>>> keysToPrint;
    /** Print some fake dependency info in the CoNLL output.
        Useful for the original conll eval script, for example */
    public final boolean printFakeDeps;
    /**
     * Which type of dependencies to output, or null if none was requested.
     * If null, each outputter uses its own default.
     */
    public final SemanticGraphCoreAnnotations.DependenciesType dependenciesType;

    public Options() {
      // this creates the default options object
      this(true);
    }

    public Options(boolean pretty) {
      includeText = false;
      encoding = "UTF-8";
      this.pretty = pretty;
      constituencyTreePrinter = DEFAULT_CONSTITUENCY_TREE_PRINTER;
      dependencyTreeFormat = SemanticGraph.OutputFormat.LIST;
      coreferenceContextSize = 0;
      printSingletons = false;
      relationsBeam = 0.0;
      keysToPrint = getKeysToPrint(DEFAULT_KEYS);
      printFakeDeps = false;
      dependenciesType = null;
    }

    public Options(Properties properties) {
      includeText = PropertiesUtils.getBool(properties, "output.includeText", false);
      encoding = properties.getProperty("encoding", "UTF-8");
      pretty = PropertiesUtils.getBool(properties, "output.prettyPrint", true);
      String constituencyTreeStyle = properties.getProperty("output.constituencyTree", "penn");
      constituencyTreePrinter = new TreePrint(constituencyTreeStyle);
      dependencyTreeFormat = getDependencyTreeFormat(properties.getProperty("output.dependencyTree", "list"));
      coreferenceContextSize = PropertiesUtils.getInt(properties,"output.coreferenceContextSize", 0);
      printSingletons = PropertiesUtils.getBool(properties, "output.printSingletonEntities", false);
      relationsBeam = PropertiesUtils.getDouble(properties, "output.relation.beam", 0.0);
      keysToPrint = getKeysToPrint(properties.getProperty("output.columns", DEFAULT_KEYS));
      printFakeDeps = PropertiesUtils.getBool(properties, "output.printFakeDeps", false);
      dependenciesType = getDependenciesType(properties);
    }

    /**
     * Returns the format with the given name, ignoring case.
     * The names TreePrint uses for a list of dependencies are also allowed.
     *
     * @throws IllegalArgumentException if there is no such format
     */
    private static SemanticGraph.OutputFormat getDependencyTreeFormat(String name) {
      if (name.equalsIgnoreCase("typedDependencies") || name.equalsIgnoreCase("typedDependenciesCollapsed")) {
        return SemanticGraph.OutputFormat.LIST;
      }
      for (SemanticGraph.OutputFormat format : SemanticGraph.OutputFormat.values()) {
        if (format.name().equalsIgnoreCase(name)) {
          return format;
        }
      }
      throw new IllegalArgumentException("Unknown output.dependencyTree " + name + ", expected one of " +
                                         Arrays.toString(SemanticGraph.OutputFormat.values()).toLowerCase(Locale.ROOT));
    }

    /**
     * Returns the type of dependencies requested with {@code output.dependenciesType}.
     * {@code output.dependencyType} is an older name for the same option.
     *
     * @param properties the properties to read from
     * @return the type requested, or null if there was no request
     * @throws IllegalArgumentException if the type requested does not exist
     */
    static SemanticGraphCoreAnnotations.DependenciesType getDependenciesType(Properties properties) {
      String type = properties.getProperty("output.dependenciesType", properties.getProperty("output.dependencyType"));
      return type == null ? null : SemanticGraphCoreAnnotations.DependenciesType.fromString(type);
    }

    private static List<Class<? extends CoreAnnotation<?>>> getKeysToPrint(String columns) {
      if (columns == null) {
        columns = DEFAULT_KEYS;
      }
      String[] keyArray = columns.split(" *, *");
      List<Class<? extends CoreAnnotation<?>>> keyList = new ArrayList<>();
      for (String key : keyArray) {
        keyList.add(AnnotationLookup.toCoreKey(key));
      }
      return keyList;
    }

  } // end static class Options


  public abstract void print(Annotation doc, OutputStream target, Options options) throws IOException;

  public void print(Annotation annotation, OutputStream os) throws IOException {
    print(annotation, os, DEFAULT_OPTIONS);
  }

  public void print(Annotation annotation, OutputStream os, StanfordCoreNLP pipeline) throws IOException {
    print(annotation, os, getOptions(pipeline.getProperties()));
  }

  public String print(Annotation ann, Options options) throws IOException {
    ByteArrayOutputStream os = new ByteArrayOutputStream();
    print(ann, os, options);
    os.close();
    return os.toString(options.encoding);
  }

  public String print(Annotation ann) throws IOException {
    return print(ann, DEFAULT_OPTIONS);
  }

  public String print(Annotation ann, StanfordCoreNLP pipeline) throws IOException {
    return print(ann, getOptions(pipeline.getProperties()));
  }


  /**
   * Populates options from StanfordCoreNLP pipeline.
   */
  public static Options getOptions(Properties properties) {
    return new Options(properties);
  }

}
