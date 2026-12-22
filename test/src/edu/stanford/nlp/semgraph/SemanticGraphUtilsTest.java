package edu.stanford.nlp.semgraph;

import org.junit.Test;
import static org.junit.Assert.*;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Arrays;
import java.util.function.Function;

import edu.stanford.nlp.international.Language;
import edu.stanford.nlp.ling.IndexedWord;
import edu.stanford.nlp.semgraph.semgrex.SemgrexMatcher;
import edu.stanford.nlp.semgraph.semgrex.SemgrexPattern;
import edu.stanford.nlp.trees.EnglishGrammaticalRelations;
import edu.stanford.nlp.trees.LabeledScoredTreeFactory;
import edu.stanford.nlp.trees.PennTreeReader;
import edu.stanford.nlp.trees.Tree;
import edu.stanford.nlp.util.Generics;

/**
 *
 * @author Sonal Gupta
 */
public class SemanticGraphUtilsTest {

  @Test
  public void testCreateSemgrexPattern(){
    SemanticGraph graph = SemanticGraph.valueOf("[ate subj>Bill]");

    Function<IndexedWord, String> transformNode = o ->{
      return "{word: " + o.word().toLowerCase() + "; tag: " + o.tag() +"; ner: " + o.ner() + "}";
    };

    String pat = SemanticGraphUtils.semgrexFromGraphOrderedNodes(graph, null, null, transformNode);
    assertEquals("{word: ate; tag: null; ner: null}=ate  >subj=E1 {word: bill; tag: null; ner: null}=Bill", pat.trim());
  }

  @Test
  public void testMaxIndex() {
    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(4, SemanticGraphUtils.maxIndex(sg));

    // with a weird index
    sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-5 dep> blue-3]]");
    assertEquals(5, SemanticGraphUtils.maxIndex(sg));

    sg = SemanticGraph.valueOf("[has-1 nsubj> Jennifer-0 obj> [antennae-3 dep> blue-2]]");
    assertEquals(3, SemanticGraphUtils.maxIndex(sg));

    sg = SemanticGraph.valueOf("[foo-1]");
    assertEquals(1, SemanticGraphUtils.maxIndex(sg));
  }

  @Test
  public void testMinIndex() {
    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(1, SemanticGraphUtils.minIndex(sg));

    sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-5 dep> blue-3]]");
    assertEquals(1, SemanticGraphUtils.minIndex(sg));

    sg = SemanticGraph.valueOf("[has-1 nsubj> Jennifer-0 obj> [antennae-3 dep> blue-2]]");
    assertEquals(0, SemanticGraphUtils.minIndex(sg));

    sg = SemanticGraph.valueOf("[foo-1]");
    assertEquals(1, SemanticGraphUtils.minIndex(sg));
  }

  /** Whether the pattern made from sg matches sg, at its root */
  private static boolean matchesItself(String pattern, SemanticGraph sg) {
    SemgrexMatcher matcher = SemgrexPattern.compile(pattern).matcher(sg);
    return matcher.find() && matcher.getMatch().equals(sg.getFirstRoot());
  }

  /**
   * semgrexFromGraph describes each node by its word, its tag, both, or
   * neither, and the pattern matches the graph it came from
   */
  @Test
  public void testSemgrexFromGraphUseTag() {
    SemanticGraph sg = SemanticGraph.valueOf("[ate/VBD-2 nsubj> Bill/NNP-1 obj> [cake/NN-4 det> his/PRP$-3]]");
    String both = SemanticGraphUtils.semgrexFromGraph(sg, true, true, null);
    assertTrue(both, both.startsWith("{word: /\\Qate\\E/; tag: /\\QVBD\\E/}=ate "));
    for (boolean useTag : new boolean[] {true, false}) {
      for (boolean useWord : new boolean[] {true, false}) {
        String pattern = SemanticGraphUtils.semgrexFromGraph(sg, useTag, useWord, null);
        assertTrue(pattern, matchesItself(pattern, sg));
      }
    }
    String tagOnly = SemanticGraphUtils.semgrexFromGraph(sg, true, false, null);
    assertTrue(tagOnly, tagOnly.startsWith("{tag: /\\QVBD\\E/}=ate "));
    String neither = SemanticGraphUtils.semgrexFromGraph(sg, false, false, null);
    assertTrue(neither, neither.startsWith("{}=ate "));

    // a word with no tag is described without one
    SemanticGraph untagged = SemanticGraph.valueOf("[ate-2 nsubj> Bill-1 obj> cake-3]");
    String pattern = SemanticGraphUtils.semgrexFromGraph(untagged, true, true, null);
    assertFalse(pattern, pattern.contains("tag"));
    assertTrue(pattern, matchesItself(pattern, untagged));
  }

  /**
   * A node reached a second time is referred back to by the name it was
   * given the first time, so the pattern still matches its own graph
   */
  @Test
  public void testSemgrexFromGraphRevisitedNode() {
    // c is reached from x directly, and again through b
    SemanticGraph sg = SemanticGraph.valueOf("[x-1 obj> c-3 obl> [b-2 dep> c-3]]");
    String pattern = SemanticGraphUtils.semgrexFromGraphOrderedNodes(sg, null, null, node -> "{word: " + node.word() + "}");
    assertEquals("{word: x}=x  >obj=E1 {word: c}=c  >obl=E2 ({word: b}=b  >dep=E3 {}=c )", pattern.trim());
    assertTrue(pattern, matchesItself(pattern, sg));

    Map<IndexedWord, String> names = Generics.newHashMap();
    for (IndexedWord word : sg.vertexSet()) {
      names.put(word, "n" + word.index());
    }
    pattern = SemanticGraphUtils.semgrexFromGraphOrderedNodes(sg, null, names, node -> "{word: " + node.word() + "}");
    assertEquals("{word: x}=n1  >obj=E1 {word: c}=n3  >obl=E2 ({word: b}=n2  >dep=E3 {}=n3 )", pattern.trim());
    assertTrue(pattern, matchesItself(pattern, sg));

    // the reference really is to the same node: c reached through b must be the obj
    SemanticGraph other = SemanticGraph.valueOf("[x-1 obj> c-3 obl> [b-2 dep> c-4]]");
    assertFalse(pattern, matchesItself(pattern, other));
  }

  /** A relation with a subtype is written as a regex, so the pattern parses */
  @Test
  public void testSemgrexFromGraphRelationSubtype() {
    SemanticGraph sg = SemanticGraph.valueOf("[ate-2 nsubj:pass> Bill-1 obj> [cake-4 nmod:poss> his-3]]");
    String pattern = SemanticGraphUtils.semgrexFromGraph(sg, false, true, null);
    assertTrue(pattern, pattern.contains(" >/nsubj:pass/=E"));
    assertTrue(pattern, pattern.contains(" >obj=E"));
    assertTrue(pattern, matchesItself(pattern, sg));
    // only that relation: a graph with nsubj in place of nsubj:pass does not match
    SemanticGraph active = SemanticGraph.valueOf("[ate-2 nsubj> Bill-1 obj> [cake-4 nmod:poss> his-3]]");
    assertFalse(pattern, matchesItself(pattern, active));

    assertEquals("obj", SemanticGraphUtils.semgrexRelation("obj"));
    assertEquals("/nmod:poss/", SemanticGraphUtils.semgrexRelation("nmod:poss"));
    assertEquals("/\\Qprep_out-of\\E/", SemanticGraphUtils.semgrexRelation("prep_out-of"));
  }

  /**
   * diffEdges matches edges one to one: with one obj in the first graph
   * and two in the second, one obj of the second is left over
   */
  @Test
  public void testDiffEdgesOneToOne() {
    SemanticGraph sg1 = SemanticGraph.valueOf("[ate-2 nsubj> Bill-1 obj> cake-3]");
    SemanticGraph sg2 = SemanticGraph.valueOf("[ate-2 nsubj> Ann-1 obj> cake-3 obj> pie-5]");
    // edges are the same when their relations are
    ISemanticGraphEdgeEql sameRelation = (edge1, edge2, g1, g2) -> edge1.getRelation().equals(edge2.getRelation());
    SemanticGraphUtils.EdgeDiffResult diff = SemanticGraphUtils.diffEdges(sg1.edgeListSorted(), sg2.edgeListSorted(), sg1, sg2, sameRelation);
    assertEquals(0, diff.getRemaining1().size());
    assertEquals(1, diff.getRemaining2().size());
    assertEquals("obj", diff.getRemaining2().iterator().next().getRelation().toString());

    // and the other way around
    diff = SemanticGraphUtils.diffEdges(sg2.edgeListSorted(), sg1.edgeListSorted(), sg2, sg1, sameRelation);
    assertEquals(1, diff.getRemaining1().size());
    assertEquals(0, diff.getRemaining2().size());
  }

  /** isTree is false for a node with two governors, wherever they are */
  @Test
  public void testIsTree() {
    assertTrue(SemanticGraphUtils.isTree(SemanticGraph.valueOf("[r-1 dep> [a-2 dep> c-4] dep> b-3]")));
    // c has two governors, a and b, at the same depth
    assertFalse(SemanticGraphUtils.isTree(SemanticGraph.valueOf("[r-1 dep> [a-2 dep> c-4] dep> [b-3 dep> c-4]]")));
    // c has two governors, r and a
    assertFalse(SemanticGraphUtils.isTree(SemanticGraph.valueOf("[r-1 dep> [a-2 dep> c-4] dep> c-4]")));
    // two edges from r to c
    assertFalse(SemanticGraphUtils.isTree(SemanticGraph.valueOf("[r-1 dep> c-4 obj> c-4]")));
  }

  /**
   * enRepairEdges replaces every edge whose relation was made from a
   * String and which EnglishGrammaticalRelations knows, not just the first,
   * and leaves the others
   */
  @Test
  public void testEnRepairEdges() {
    // with no language to look them up in, dobj, vmod, tmod, and partmod are
    // made from Strings, and EnglishGrammaticalRelations knows all but partmod
    SemanticGraph sg = SemanticGraph.valueOf("[ate-2 nsubj> Bill-1 dobj> [cake-4 vmod> [baked-5 partmod> fresh-7]] tmod> today-6]", Language.Unknown);
    int fromString = 0;
    for (SemanticGraphEdge edge : sg.edgeIterable()) {
      if (edge.getRelation().isFromString()) {
        ++fromString;
      }
    }
    assertEquals(4, fromString);
    SemanticGraphUtils.enRepairEdges(sg);
    assertEquals(5, sg.edgeCount());
    for (SemanticGraphEdge edge : sg.edgeIterable()) {
      assertEquals(edge.toString(), edge.getRelation().toString().equals("partmod"), edge.getRelation().isFromString());
    }
    assertEquals(EnglishGrammaticalRelations.DIRECT_OBJECT, sg.getEdge(sg.getNodeByIndex(2), sg.getNodeByIndex(4)).getRelation());
  }
}
