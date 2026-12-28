package edu.stanford.nlp.semgraph;

import edu.stanford.nlp.ling.CoreAnnotation;

import java.util.Arrays;
import java.util.Locale;

/** This class collects CoreAnnotations that are used in working with a
 *  SemanticGraph.  (These were originally separated out at a time when
 *  a SemanticGraph was backed by the JGraphT library so as not to
 *  introduce a library dependency for some tools. This is no longer
 *  the case, but they remain gathered here.)
 *
 *  @author Christopher Manning
 */
public class SemanticGraphCoreAnnotations {

  /** Creates a SemanticGraphCoreAnnotations.  All members are static, so this is not normally needed. */
  public SemanticGraphCoreAnnotations() { }

  /**
   * The CoreMap key for getting the syntactic dependencies of a sentence.
   * These are collapsed dependencies!
   *
   * This key is typically set on sentence annotations.
   *
   * @deprecated In the future, we will only provide basic, enhanced, and
   * enhanced++ dependencies.
   */
  @Deprecated
  public static class CollapsedDependenciesAnnotation implements CoreAnnotation<SemanticGraph> {
    /** Creates the annotation key. */
    public CollapsedDependenciesAnnotation() { }

    @Override
    public Class<SemanticGraph> getType() {
      return SemanticGraph.class;
    }
  }


  /**
   * The CoreMap key for getting the syntactic dependencies of a sentence.
   * These are basic dependencies without any post-processing!
   *
   * This key is typically set on sentence annotations.
   *
   */
  public static class BasicDependenciesAnnotation implements CoreAnnotation<SemanticGraph> {
    /** Creates the annotation key. */
    public BasicDependenciesAnnotation() { }

    @Override
    public Class<SemanticGraph> getType() {
      return SemanticGraph.class;
    }
  }


  /**
   * The CoreMap key for getting the syntactic dependencies of a sentence.
   * These are dependencies that are both collapsed and have CC processing!
   *
   * This key is typically set on sentence annotations.
   *
   * @deprecated In the future, we will only provide basic, enhanced, and
   * enhanced++ dependencies.
   */
  @Deprecated
  public static class CollapsedCCProcessedDependenciesAnnotation implements CoreAnnotation<SemanticGraph> {
    /** Creates the annotation key. */
    public CollapsedCCProcessedDependenciesAnnotation() { }

    @Override
    public Class<SemanticGraph> getType() {
      return SemanticGraph.class;
    }
  }

  /**
   * The CoreMap key for getting the syntactic dependencies of a sentence.
   * These are the enhanced dependencies.
   *
   * This key is typically set on sentence annotations.
   */
  public static class EnhancedDependenciesAnnotation implements CoreAnnotation<SemanticGraph> {
    /** Creates the annotation key. */
    public EnhancedDependenciesAnnotation() { }

    @Override
    public Class<SemanticGraph> getType() {
      return SemanticGraph.class;
    }
  }

  /**
   * The CoreMap key for getting the syntactic dependencies of a sentence.
   * These are the enhanced++ dependencies.
   *
   * This key is typically set on sentence annotations.
   */
  public static class EnhancedPlusPlusDependenciesAnnotation implements CoreAnnotation<SemanticGraph> {
    /** Creates the annotation key. */
    public EnhancedPlusPlusDependenciesAnnotation() { }

    @Override
    public Class<SemanticGraph> getType() {
      return SemanticGraph.class;
    }
  }

  /**
   * The CoreMap key for storing a semantic graph that was converted using a non-default converter.
   * Currently only used by the DeterministicCorefAnnotator to store the original Stanford dependencies.
   *
   * This key is typically set on sentence annotations.
   */
  public static class AlternativeDependenciesAnnotation implements CoreAnnotation<SemanticGraph> {
    /** Creates the annotation key. */
    public AlternativeDependenciesAnnotation() { }

    @Override
    public Class<SemanticGraph> getType() {
      return SemanticGraph.class;
    }
  }

  /**
   * An enum to represent the types of dependencies which can be attached to a sentence.
   * <br>
   * The basic, enhanced, and enhanced++ dependencies are generally supported.
   * The collapsed and CC processed dependencies are mostly useful
   * when using the original Stanford Dependencies.
   */
  public enum DependenciesType {
    /** Basic dependencies, stored under {@link BasicDependenciesAnnotation} */
    BASIC            (BasicDependenciesAnnotation.class),
    /** Enhanced dependencies, stored under {@link EnhancedDependenciesAnnotation} */
    ENHANCED         (EnhancedDependenciesAnnotation.class),
    /** Enhanced++ dependencies, stored under {@link EnhancedPlusPlusDependenciesAnnotation} */
    ENHANCEDPLUSPLUS (EnhancedPlusPlusDependenciesAnnotation.class),
    /** Collapsed dependencies, stored under {@link CollapsedDependenciesAnnotation} */
    COLLAPSED        (CollapsedDependenciesAnnotation.class),
    /** Collapsed dependencies with CC processing, stored under {@link CollapsedCCProcessedDependenciesAnnotation} */
    CCPROCESSED      (CollapsedCCProcessedDependenciesAnnotation.class);

    private final Class<? extends CoreAnnotation<SemanticGraph>> annotation;

    DependenciesType(Class<? extends CoreAnnotation<SemanticGraph>> annotation) {
      this.annotation = annotation;
    }

    /**
     * Returns the annotation key under which this type of graph is stored.
     *
     * @return the CoreAnnotation class for this dependencies type
     */
    public Class<? extends CoreAnnotation<SemanticGraph>> annotation() {
      return this.annotation;
    }

    /**
     * Finds the type with the given name, ignoring case and underscores.
     * For example, {@code enhancedPlusPlus} and {@code enhanced_plus_plus} are the same type.
     *
     * @param name the name of a type of dependencies
     * @return the type with that name
     * @throws IllegalArgumentException if there is no such type
     */
    public static DependenciesType fromString(String name) {
      String normalized = name.trim().replace("_", "").toUpperCase(Locale.ROOT);
      for (DependenciesType type : values()) {
        if (type.name().equals(normalized)) {
          return type;
        }
      }
      throw new IllegalArgumentException("Unknown dependencies type " + name + ", expected one of " +
                                         Arrays.toString(values()).toLowerCase(Locale.ROOT));
    }
  }
}
