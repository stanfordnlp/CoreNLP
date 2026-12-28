package edu.stanford.nlp.pipeline;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import org.junit.Before;
import org.junit.Test;

import edu.stanford.nlp.international.Language;
import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.ling.IndexedWord;
import edu.stanford.nlp.semgraph.SemanticGraph;
import edu.stanford.nlp.semgraph.SemanticGraphCoreAnnotations.DependenciesType;
import edu.stanford.nlp.trees.GrammaticalRelation;
import edu.stanford.nlp.util.CoreMap;
import edu.stanford.nlp.util.PropertiesUtils;

/**
 * Tests that the output.dependenciesType option chooses which
 * dependencies are printed in each of the output formats which use it,
 * and that output.dependencyTree chooses how the text output prints them.
 */
public class DependenciesTypeOutputTest {

  private Annotation annotation;

  /** The name of the only relation in the graph of the given type, so that we can tell which graphs were printed */
  private static String relation(DependenciesType type) {
    return "rel_" + type.ordinal();
  }

  /** Makes a document with one sentence and a different graph for each of the given types */
  private static Annotation buildAnnotation(Set<DependenciesType> types) {
    Annotation annotation = new Annotation("Unban opal");
    new StanfordCoreNLP(PropertiesUtils.asProperties("annotators", "tokenize")).annotate(annotation);
    CoreMap sentence = annotation.get(CoreAnnotations.SentencesAnnotation.class).get(0);
    List<CoreLabel> tokens = sentence.get(CoreAnnotations.TokensAnnotation.class);
    for (DependenciesType type : types) {
      IndexedWord root = new IndexedWord(tokens.get(0));
      IndexedWord child = new IndexedWord(tokens.get(1));
      SemanticGraph graph = new SemanticGraph();
      graph.addRoot(root);
      graph.addVertex(child);
      graph.addEdge(root, child, GrammaticalRelation.valueOf(Language.UniversalEnglish, relation(type)), 0.0, false);
      sentence.set(type.annotation(), graph);
    }
    return annotation;
  }

  @Before
  public void setUp() {
    annotation = buildAnnotation(EnumSet.allOf(DependenciesType.class));
  }

  private static AnnotationOutputter.Options options(String... properties) {
    return new AnnotationOutputter.Options(PropertiesUtils.asProperties(properties));
  }

  /** Checks that the output has the graphs of the expected types, and none of the others */
  private static void checkTypes(String output, Set<DependenciesType> expected) {
    for (DependenciesType type : DependenciesType.values()) {
      assertEquals("Should " + (expected.contains(type) ? "" : "not ") + "have " + type + " dependencies in\n" + output,
                   expected.contains(type), output.contains(relation(type)));
    }
  }

  @Test
  public void testFromString() {
    assertEquals(DependenciesType.BASIC, DependenciesType.fromString("basic"));
    assertEquals(DependenciesType.ENHANCED, DependenciesType.fromString("Enhanced"));
    assertEquals(DependenciesType.ENHANCEDPLUSPLUS, DependenciesType.fromString("enhancedPlusPlus"));
    assertEquals(DependenciesType.ENHANCEDPLUSPLUS, DependenciesType.fromString("enhanced_plus_plus"));
    assertEquals(DependenciesType.CCPROCESSED, DependenciesType.fromString("ccProcessed"));
    try {
      DependenciesType.fromString("foo");
      fail("Expected an IllegalArgumentException");
    } catch (IllegalArgumentException e) {
      assertTrue(e.getMessage(), e.getMessage().contains("foo"));
      assertTrue(e.getMessage(), e.getMessage().contains("enhancedplusplus"));
    }
  }

  /** output.dependencyType is an older name for the option */
  @Test
  public void testOptions() {
    assertNull(options().dependenciesType);
    assertEquals(DependenciesType.ENHANCED, options("output.dependenciesType", "enhanced").dependenciesType);
    assertEquals(DependenciesType.ENHANCED, options("output.dependencyType", "enhanced").dependenciesType);
    assertEquals(DependenciesType.ENHANCED,
                 options("output.dependenciesType", "enhanced", "output.dependencyType", "basic").dependenciesType);
  }

  @Test
  public void testText() throws IOException {
    checkTypes(new TextOutputter().print(annotation, options()), EnumSet.of(DependenciesType.ENHANCEDPLUSPLUS));
    for (DependenciesType type : DependenciesType.values()) {
      checkTypes(new TextOutputter().print(annotation, options("output.dependenciesType", type.name())), EnumSet.of(type));
    }
  }

  /** output.dependencyTree chooses how to print the dependencies in the text output */
  @Test
  public void testTextDependencyTree() throws IOException {
    String header = "Dependency Parse (basic dependencies):\n";
    String list = header + "root(ROOT-0, Unban-1)\nrel_0(Unban-1, opal-2)\n";
    String[][] tests = {
      { "list", list },
      { "typedDependencies", list },
      { "typedDependenciesCollapsed", list },
      { "oneline", header + "root(ROOT-0, Unban-1) rel_0(Unban-1, opal-2)\n" },
      { "recursive", header + "-> Unban (root)\n  -> opal (rel_0)\n" },
    };
    String output = new TextOutputter().print(annotation, options("output.dependenciesType", "basic"));
    assertTrue(output, output.contains(list));
    for (String[] test : tests) {
      output = new TextOutputter().print(annotation, options("output.dependenciesType", "basic", "output.dependencyTree", test[0]));
      assertTrue(test[0] + " in\n" + output, output.contains(test[1]));
      assertTrue(output, output.endsWith("\n"));
    }
    try {
      options("output.dependencyTree", "foo");
      fail("Expected an IllegalArgumentException");
    } catch (IllegalArgumentException e) {
      assertTrue(e.getMessage(), e.getMessage().contains("foo"));
      assertTrue(e.getMessage(), e.getMessage().contains("oneline"));
    }
  }

  /** JSON has the three standard types of dependencies unless a specific type is requested */
  @Test
  public void testJSON() throws IOException {
    checkTypes(new JSONOutputter().print(annotation, options()),
               EnumSet.of(DependenciesType.BASIC, DependenciesType.ENHANCED, DependenciesType.ENHANCEDPLUSPLUS));
    for (DependenciesType type : DependenciesType.values()) {
      checkTypes(new JSONOutputter().print(annotation, options("output.dependenciesType", type.name())), EnumSet.of(type));
    }

    String enhanced = new JSONOutputter().print(annotation, options("output.dependenciesType", "enhanced"));
    assertTrue(enhanced, enhanced.contains("\"enhancedDependencies\""));
    assertFalse(enhanced, enhanced.contains("\"basicDependencies\""));
    assertFalse(enhanced, enhanced.contains("\"enhancedPlusPlusDependencies\""));
  }

  /** XML has every type of dependencies in the annotation unless a specific type is requested */
  @Test
  public void testXML() throws IOException {
    checkTypes(new XMLOutputter().print(annotation, options()), EnumSet.allOf(DependenciesType.class));
    for (DependenciesType type : DependenciesType.values()) {
      checkTypes(new XMLOutputter().print(annotation, options("output.dependenciesType", type.name())), EnumSet.of(type));
    }
  }

  /** CoNLL-U always has the basic dependencies, and puts the type requested in the DEPS column */
  @Test
  public void testCoNLLU() throws IOException {
    checkTypes(new CoNLLUOutputter().print(annotation, options()), EnumSet.of(DependenciesType.BASIC));
    for (DependenciesType type : EnumSet.of(DependenciesType.BASIC, DependenciesType.ENHANCED, DependenciesType.ENHANCEDPLUSPLUS)) {
      Set<DependenciesType> expected = EnumSet.of(DependenciesType.BASIC, type);
      Properties props = PropertiesUtils.asProperties("output.dependenciesType", type.name());
      checkTypes(new CoNLLUOutputter(props).print(annotation), expected);
      checkTypes(new CoNLLUOutputter(type.name()).print(annotation), expected);
      checkTypes(new CoNLLUOutputter().print(annotation, new AnnotationOutputter.Options(props)), expected);
    }
    try {
      new CoNLLUOutputter("collapsed").print(annotation);
      fail("Expected an IllegalArgumentException");
    } catch (IllegalArgumentException e) {
      // CoNLL-U files do not have collapsed dependencies
    }
  }
}
