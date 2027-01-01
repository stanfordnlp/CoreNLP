package edu.stanford.nlp.semgraph.semgrex.ssurgeon;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.Test;

import edu.stanford.nlp.international.Language;
import edu.stanford.nlp.io.IOUtils;
import edu.stanford.nlp.ling.AnnotationLookup;
import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.ling.IndexedWord;
import edu.stanford.nlp.semgraph.SemanticGraph;
import edu.stanford.nlp.semgraph.SemanticGraphEdge;
import edu.stanford.nlp.semgraph.semgrex.SemgrexGraphName;
import edu.stanford.nlp.semgraph.semgrex.SemgrexGraphs;
import edu.stanford.nlp.semgraph.semgrex.SemgrexMatch;
import edu.stanford.nlp.semgraph.semgrex.SemgrexMatcher;
import edu.stanford.nlp.semgraph.semgrex.SemgrexPattern;
import edu.stanford.nlp.trees.EnglishGrammaticalRelations;
import edu.stanford.nlp.trees.GrammaticalRelation;
import edu.stanford.nlp.trees.ud.CoNLLUFeatures;
import edu.stanford.nlp.util.Pair;
import edu.stanford.nlp.util.XMLUtils;

public class SsurgeonTest {

  /**
   * Read a pattern list, checking that every edit in it prints back to
   * something Ssurgeon can read.
   *<br>
   * Tests should use this rather than Ssurgeon.inst().readFromString, so
   * that every edit written anywhere in this file exercises the round trip
   * without anyone having to maintain a separate list of edits to check.
   *<br>
   * SsurgeonEdit.toEditString is documented as "a parseable String
   * representing the edit" and Ssurgeon writes patterns back out with it,
   * but nothing checked the claim.  Three edits were printing something
   * Ssurgeon could not read back: addDep and editNode wrote a closing quote
   * around an attribute value with no opening one, editNode dropped its
   * -remove list entirely, and combineMWT dropped the -node and -word flags.
   */
  public static List<SsurgeonPattern> readFromString(String doc) {
    List<SsurgeonPattern> patterns = Ssurgeon.inst().readFromString(doc);
    for (SsurgeonPattern pattern : patterns) {
      checkEditStringRoundTrip(pattern);
    }
    return patterns;
  }

  /**
   * Every edit of a pattern prints to something which reads back and prints the same again
   */
  public static void checkEditStringRoundTrip(SsurgeonPattern pattern) {
    // Start from the edge names the semgrex pattern knows and let the edits
    // add to it as we go, which is what Ssurgeon does when it reads a
    // pattern: an addEdge earlier in the list introduces a name that a
    // reattachNamedEdge later in the list is allowed to use.
    Set<String> knownEdges = new HashSet<>(pattern.getSemgrexPattern().getKnownEdges());
    // a remap names its table, which has to be given back to it
    Map<String, SsurgeonTable> tables = Ssurgeon.tablesUsed(Collections.singletonList(pattern));
    for (SsurgeonEdit edit : pattern.getEditScript()) {
      String printed = edit.toEditString();
      SsurgeonEdit reparsed;
      try {
        reparsed = Ssurgeon.parseEditLine(printed, new HashMap<>(), pattern.getLanguage(), knownEdges, tables);
      } catch (SsurgeonParseException e) {
        throw new AssertionError("Could not reparse the printed form of an edit: '" + printed + "'", e);
      }
      assertEquals("Printed form of an edit was not stable", printed, reparsed.toEditString());
    }
  }

  /**
   * splitWord -siblings attaches the new words to the governors of the split node
   *<br>
   * A Spanish contraction such as "yla" splits into "y" and "la", neither
   * of which heads the other: both belong under whatever the original word
   * hung from.  Here one -reln serves for every new piece, and the edge of
   * the second is named and relabelled afterwards.
   */
  @Test
  public void readXMLSplitWordSiblings() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Split a contraction into two words under the same governor</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:yla}=split") + "</semgrex>",
                             "    <edit-list>splitWord -node split -exact y -exact la -reln dep -headIndex 0 -siblings true -edge 1=second</edit-list>",
                             "    <edit-list>relabelNamedEdge -edge second -reln det</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-4 det> yla-3]]");
    SemanticGraph newSG = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-5 det> y-3 det> la-4]]");
    assertEquals(expected, newSG);
  }

  /**
   * With -siblings, the head piece's edge can be named as well, as it hangs
   * from the same governor as the new pieces, and a later edit can change it
   */
  @Test
  public void readXMLSplitWordSiblingsHeadEdge() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Split a contraction, then relabel the edges of both pieces</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:yla}=split") + "</semgrex>",
                             "    <edit-list>splitWord -node split -exact y -exact la -reln dep -headIndex 0 -siblings true -edge 0=first,1=second</edit-list>",
                             "    <edit-list>relabelNamedEdge -edge first -reln cc</edit-list>",
                             "    <edit-list>relabelNamedEdge -edge second -reln det</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-4 det> yla-3]]");
    SemanticGraph newSG = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-5 cc> y-3 det> la-4]]");
    assertEquals(expected, newSG);
  }

  /**
   * Without -siblings, the head piece's named edge is the one it kept
   * from the matched node, and the new piece hangs from the head piece
   */
  @Test
  public void readXMLSplitWordHeadEdge() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Split a word, then relabel the edge the head piece kept</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:yla}=split") + "</semgrex>",
                             "    <edit-list>splitWord -node split -exact y -exact la -reln dep -headIndex 0 -edge 0=first</edit-list>",
                             "    <edit-list>relabelNamedEdge -edge first -reln cc</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-4 det> yla-3]]");
    SemanticGraph newSG = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-5 cc> [y-3 dep> la-4]]]");
    assertEquals(expected, newSG);
  }

  /**
   * With a relation for each piece, "yla" splits into "y" and "la" with
   * their own relations, and no relabelling afterwards.  Pieces count from 0.
   */
  @Test
  public void readXMLSplitWordPieceRelations() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Split a contraction, giving each piece its relation</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:yla}=split") + "</semgrex>",
                             "    <edit-list>splitWord -node split -exact y -exact la -reln 1=det -headIndex 0 -siblings true</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    SsurgeonPattern pattern = readFromString(doc).get(0);
    assertTrue(pattern.getEditScript().get(0).toEditString().contains("-reln 1=det"));
    SemanticGraph sg = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-4 det> yla-3]]");
    // the head piece keeps the edge the word had
    assertEquals(SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-5 det> y-3 det> la-4]]"), pattern.iterate(sg).first);

    // a relation for the head piece replaces the relation of its edges
    doc = doc.replace("-reln 1=det", "-reln 0=cc,1=det");
    pattern = readFromString(doc).get(0);
    assertTrue(pattern.getEditScript().get(0).toEditString().contains("-reln 0=cc,1=det"));
    sg = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-4 det> yla-3]]");
    assertEquals(SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-5 cc> y-3 det> la-4]]"), pattern.iterate(sg).first);
  }

  /** A name the semgrex pattern gave an edge of the head piece follows it when its relation changes */
  @Test
  public void splitWordHeadRelationKeepsEdgeName() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{}=g >det=e {word:yla}=split\n" +
                                                        "splitWord -node split -exact y -exact la -reln 0=cc,1=det -headIndex 0 -siblings true\n" +
                                                        "relabelNamedEdge -edge e -reln mark", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-4 det> yla-3]]", Language.UniversalEnglish);
    SemanticGraph expected = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-5 mark> y-3 det> la-4]]", Language.UniversalEnglish);
    assertEquals(expected, pattern.iterate(sg).first);
  }

  /** Each new piece needs a relation, and each index has to be one of the pieces */
  @Test
  public void splitWordPieceRelationErrors() {
    Set<String> knownEdges = new HashSet<>();
    // no relation for la
    assertThrows(SsurgeonParseException.class, () ->
                 Ssurgeon.parseEditLine("splitWord -node a -exact y -exact la -reln 0=cc -headIndex 0", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    // there is no third piece
    assertThrows(SsurgeonParseException.class, () ->
                 Ssurgeon.parseEditLine("splitWord -node a -exact y -exact la -reln 1=det,2=obj -headIndex 0", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    // the head piece does not need one
    Ssurgeon.parseEditLine("splitWord -node a -exact y -exact la -reln 1=det -headIndex 0", new HashMap<>(), Language.UniversalEnglish, knownEdges);
  }

  /**
   * removeEdge with no -dep removes the governor's edges, and with no -gov
   * the dependent's, of the given relation or of any.  It needs one of them.
   */
  @Test
  public void removeEdgeLeavesOutNode() {
    SsurgeonPattern noDep = Ssurgeon.readFromEditText("{word:A}=a\nremoveEdge -gov a -reln obj", "UniversalEnglish").get(0);
    checkEditStringRoundTrip(noDep);
    assertEquals("removeEdge\t-reln obj\t-gov a", noDep.getEditScript().get(0).toEditString());
    SemanticGraph sg = SemanticGraph.valueOf("[A-1 nsubj> B-2 obj> C-3 obj> D-4]", Language.UniversalEnglish);
    SemanticGraph expected = SemanticGraph.valueOf("[A-1 nsubj> B-2]", Language.UniversalEnglish);
    SemanticGraph result = noDep.iterate(sg).first;
    assertEquals(expected.toCompactString(), result.toCompactString());
    assertEquals(4, result.size());

    SsurgeonPattern noGov = Ssurgeon.readFromEditText("{word:C}=c\nremoveEdge -dep c", "UniversalEnglish").get(0);
    checkEditStringRoundTrip(noGov);
    RemoveEdge edit = (RemoveEdge) noGov.getEditScript().get(0);
    assertEquals("removeEdge\t-dep c", edit.toEditString());
    assertNull(edit.getRelationName());
    assertEquals(RemoveEdge.WILDCARD_NODE, edit.getGovName());
    sg = SemanticGraph.valueOf("[A-1 nsubj> B-2 obj> C-3 obj> D-4]", Language.UniversalEnglish);
    result = noGov.iterate(sg).first;
    assertEquals(0, result.incomingEdgeList(result.getNodeByIndex(3)).size());
    assertEquals(1, result.incomingEdgeList(result.getNodeByIndex(4)).size());

    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.readFromEditText("{word:A}=a\nremoveEdge -reln obj", "UniversalEnglish"));
  }

  /**
   * -headIndex has to be one of the pieces.  It is checked when the edit
   * is read, rather than when the edit runs and has already renumbered
   * the words after the split
   */
  @Test
  public void splitWordHeadIndexRange() {
    Set<String> knownEdges = new HashSet<>();
    for (String headIndex : new String[] {"2", "-1"}) {
      SsurgeonParseException e = assertThrows(SsurgeonParseException.class, () ->
          Ssurgeon.parseEditLine("splitWord -node a -exact y -exact la -reln dep -headIndex " + headIndex, new HashMap<>(), Language.UniversalEnglish, knownEdges));
      String message = e.getCause().getMessage();
      assertTrue(message, message.contains("-headIndex which was not one of the split pieces, " + headIndex));
    }
    Ssurgeon.parseEditLine("splitWord -node a -exact y -exact la -reln dep -headIndex 1", new HashMap<>(), Language.UniversalEnglish, knownEdges);
  }

  /**
   * Without -siblings, the other pieces hang off the piece named by -headIndex
   */
  @Test
  public void readXMLSplitWordNotSiblings() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>39</uid>",
                             "    <notes>Split a word, keeping the pieces under the head piece</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:yla}=split") + "</semgrex>",
                             "    <edit-list>splitWord -node split -exact y -exact la -reln dep -headIndex 0</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    SsurgeonPattern pattern = readFromString(doc).get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-4 det> yla-3]]");
    SemanticGraph newSG = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[comieron-1 nsubj> Juan-2 obj> [manzana-5 det> [y-3 dep> la-4]]]");
    assertEquals(expected, newSG);
  }

  /**
   * A node with no governor has nothing to be a sibling under, so the split does nothing
   *<br>
   * The check happens before any of the editing, so the graph is left alone
   * rather than half split with the word already renamed.
   */
  @Test
  public void readXMLSplitWordSiblingsNoGovernor() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>40</uid>",
                             "    <notes>The root has no governor to hang the new words from</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:yla}=split") + "</semgrex>",
                             "    <edit-list>splitWord -node split -exact y -exact la -reln dep -headIndex 0 -siblings true</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    SsurgeonPattern pattern = readFromString(doc).get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[yla-1 nsubj> Juan-2]");
    SemanticGraph newSG = pattern.iterate(sg).first;
    assertEquals(SemanticGraph.valueOf("[yla-1 nsubj> Juan-2]"), newSG);
  }

  @Test
  public void readXMLEmptyPattern() {
    String newline = System.getProperty("line.separator");
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>37</uid>",
                             "    <notes>This is a simple test</notes>",
                             "    <semgrex>{}=a1 &gt;appos=e1 {}=a2 &lt;nsubj=e2 {}=a3</semgrex>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> pattern = readFromString(doc);
    assertEquals(pattern.size(), 1);
  }

  static final String newline = System.getProperty("line.separator");

  @Test
  public void readXMLAddEdgeExecute() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This is a simple test of addEdge</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 > {}=a2") + "</semgrex>",
                             "    <edit-list>addEdge -gov a1 -dep a2 -reln dep -weight 0.5</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[A obj> B obj> C]");
    Collection<SemanticGraph> newSgs = pattern.execute(sg);
    assertEquals(newSgs.size(), 2);
  }


  /** Every way of making an AddEdge in code keeps the weight it is given */
  @Test
  public void addEdgeKeepsWeight() {
    AddEdge fourArgs = new AddEdge("a1", "a2", EnglishGrammaticalRelations.NOMINAL_SUBJECT, 0.5);
    AddEdge english = AddEdge.createEngAddEdge("a1", "a2", "nsubj", 0.5);
    for (AddEdge edit : Arrays.asList(fourArgs, english)) {
      assertTrue(edit.toEditString(), edit.toEditString().contains("-weight 0.5"));
      SsurgeonPattern pattern = new SsurgeonPattern(SemgrexPattern.compile("{word:A}=a1 >obj {word:B}=a2"));
      pattern.addEdit(edit);
      SemanticGraph sg = SemanticGraph.valueOf("[A obj> B]");
      SemanticGraph newSg = pattern.iterate(sg).first;
      IndexedWord a = newSg.getNodeByWordPattern("A");
      IndexedWord b = newSg.getNodeByWordPattern("B");
      SemanticGraphEdge nsubj = newSg.getEdge(a, b, EnglishGrammaticalRelations.NOMINAL_SUBJECT);
      assertNotNull(nsubj);
      assertEquals(0.5, nsubj.getWeight(), 0.0);
    }
  }

  /**
   * Test that AddEdge, when iterated, adds exactly one more edge
   * between each parent/child pair if they matched the target relation
   */
  @Test
  public void readXMLAddEdgeIterate() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This is a simple test of addEdge</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 >obj {}=a2") + "</semgrex>",
                             "    <edit-list>addEdge -gov a1 -dep a2 -reln dep -weight 0.5</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[A obj> B obj> C nsubj> [D obj> E]]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[A-0 obj> B-1 dep> B-1 obj> C-2 dep> C-2 nsubj> [D-3 obj> E-4 dep> E-4]]");

    assertEquals(newSg, expected);
  }

  /**
   * Test that removing an edge given its endpoints and the dependency type will remove all matching edges
   */
  @Test
  public void readXMLRemoveEdgeIterate() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This is a simple test of removeEdge</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 > {}=a2") + "</semgrex>",
                             "    <edit-list>removeEdge -gov a1 -dep a2 -reln dep</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[A-0 obj> B-1 obj> C-2 nsubj> [D-3 obj> E-4]]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[A-0 obj> B-1 obj> C-2 nsubj> [D-3 obj> E-4]]");
    assertEquals(newSg, sg);

    sg = SemanticGraph.valueOf("[A-0 obj> B-1 dep> B-1 obj> C-2 nsubj> [D-3 obj> E-4]]");
    newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);

    sg = SemanticGraph.valueOf("[A-0 obj> B-1 dep> B-1 obj> C-2 dep> C-2 nsubj> [D-3 obj> E-4 dep> E-4]]");
    newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);
  }


  /**
   * Test that removing an edge given its endpoints and the dependency type will remove all matching edges
   */
  @Test
  public void readXMLRemoveEdgeNoRelationIterate() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Test removing an edge with no relation set</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:B}=a1 > {word:E}=a2") + "</semgrex>",
                             "    <edit-list>removeEdge -gov a1 -dep a2</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[A-0 obj> [B-1 nsubj> E-4] obj> C-2 nsubj> [D-3 obj> E-4]]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[A-0 obj> B-1 obj> C-2 nsubj> [D-3 obj> E-4]]");
    assertEquals(newSg, expected);
  }


  /**
   * Test that removing a named edge will remove all matching edges
   */
  @Test
  public void readXMLRemoveNamedEdgeIterate() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This is a simple test of RemoveNamedEdge</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 >dep=foo {}=a2") + "</semgrex>",
                             "    <edit-list>removeNamedEdge -edge foo</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[A-0 obj> B-1 obj> C-2 nsubj> [D-3 obj> E-4]]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[A-0 obj> B-1 obj> C-2 nsubj> [D-3 obj> E-4]]");
    assertEquals(newSg, sg);

    sg = SemanticGraph.valueOf("[A-0 obj> B-1 dep> B-1 obj> C-2 nsubj> [D-3 obj> E-4]]");
    newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);

    sg = SemanticGraph.valueOf("[A-0 obj> B-1 dep> B-1 obj> C-2 dep> C-2 nsubj> [D-3 obj> E-4 dep> E-4]]");
    newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);
  }

  /**
   * Test that trying to relabel an unknown edge throws an exception
   */
  @Test
  public void readXMLRelabelEdgeUnknown() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This is a simple test of RelabelNamedEdge</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 >obj=foo {}=a2") + "</semgrex>",
                             "    <edit-list>relabelNamedEdge -edge zzz -reln dep</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    try {
      List<SsurgeonPattern> patterns = readFromString(doc);
      throw new AssertionError("Expected a failure because of unknown edges");
    } catch (SsurgeonParseException e) {
      // yay
    }
  }

  /**
   * Test a few various relabel edge operations
   */
  @Test
  public void readXMLRelabelEdgeIterate() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This is a simple test of RelabelNamedEdge</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 >obj=foo {}=a2") + "</semgrex>",
                             "    <edit-list>relabelNamedEdge -edge foo -reln dep</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    // check a simple case of relabeling
    SemanticGraph sg = SemanticGraph.valueOf("[A-0 obj> B-1]");
    SemanticGraph expected = SemanticGraph.valueOf("[A-0 dep> B-1]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);

    // check iteration over multiple edges
    sg = SemanticGraph.valueOf("[A-0 obj> [B-1 obj> C-2]]");
    expected = SemanticGraph.valueOf("[A-0 dep> [B-1 dep> C-2]]");
    newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);

    // check that relabeling doesn't change a non-matching edge
    // (how would it?)
    sg = SemanticGraph.valueOf("[A-0 iobj> B-1]");
    expected = SemanticGraph.valueOf("[A-0 iobj> B-1]");
    newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);

    // check that you don't get double edges if an update
    // makes two edges into the same edge
    sg = SemanticGraph.valueOf("[A-0 obj> B-1 dep> B-1]");
    expected = SemanticGraph.valueOf("[A-0 dep> B-1]");
    newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);
  }

  /**
   * Test that the relabel named edge operation is bomb-proof.
   * The initial version would relabel an edge to the new edge name
   * even if the existing edge had the same name
   */
  @Test
  public void readXMLRelabelEdgeBombProof() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This is a simple test of RelabelNamedEdge</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 >=foo {}=a2") + "</semgrex>",
                             "    <edit-list>relabelNamedEdge -edge foo -reln dep</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    // check a simple case of relabeling
    SemanticGraph sg = SemanticGraph.valueOf("[A-0 obj> B-1]");
    SemanticGraph expected = SemanticGraph.valueOf("[A-0 dep> B-1]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);
  }

  /**
   * Test that the RelabelNamedEdge operation updates the name of the edge in the SemgrexMatcher
   */
  @Test
  public void readXMLRelabelEdgeUpdateNamedEdge() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This is a simple test of RelabelNamedEdge</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 >obj=foo {}=a2") + "</semgrex>",
                             "    <edit-list>relabelNamedEdge -edge foo -reln dep</edit-list>",
                             "    <edit-list>relabelNamedEdge -edge foo -reln gov</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    // check the result of a double relabel - should wind up as gov
    SemanticGraph sg = SemanticGraph.valueOf("[A-0 obj> B-1]");
    SemanticGraph expected = SemanticGraph.valueOf("[A-0 gov> B-1]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);

    // in this case, the dep should acquire the name of the obj
    // in the SemgrexMatcher.  the subsequent operation will pick up
    // that edge (with the original edge being deleted) and the
    // result will be one edge with the name "gov"
    // if the matcher did not update the named edge as expected,
    // the second operation would not fire
    sg = SemanticGraph.valueOf("[A-0 obj> B-1 dep> B-1]");
    expected = SemanticGraph.valueOf("[A-0 gov> B-1]");
    newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);
  }

  /**
   * Check that cutting a graph with two nodes into two pieces, then
   * pruning any disjoint pieces, results in a graph with just the root
   * when done as a single operation
   */
  @Test
  public void readXMLPruneNodesIterate() {
    String cut = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Remove dep edges</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 > {}=a2") + "</semgrex>",
                             "    <edit-list>removeEdge -gov a1 -dep a2 -reln dep</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(cut);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern ssurgeonCut = patterns.get(0);

    String prune = String.join(newline,
                               "<ssurgeon-pattern-list>",
                               "  <ssurgeon-pattern>",
                               "    <uid>38</uid>",
                               "    <notes>This semgrex detects disjoint nodes</notes>",
                               "    <semgrex>" + XMLUtils.escapeXML("{}=disjoint !== {$} !<< {$}") + "</semgrex>",
                               "    <edit-list>killNonRooted</edit-list>",
                               "  </ssurgeon-pattern>",
                               "</ssurgeon-pattern-list>");
    patterns = readFromString(prune);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern ssurgeonPrune = patterns.get(0);

    // Test a two node only version
    SemanticGraph sg = SemanticGraph.valueOf("[A dep> B]");
    SemanticGraph cutSG = ssurgeonCut.iterate(sg).first;
    assertEquals(cutSG.vertexSet().size(), 2);
    SemanticGraph pruneSG = ssurgeonPrune.iterate(cutSG).first;
    SemanticGraph expected = SemanticGraph.valueOf("[A]");
    assertEquals(pruneSG, expected);

    // Test a chain cut at the start
    sg = SemanticGraph.valueOf("[A dep> [B obj> C]]");
    cutSG = ssurgeonCut.iterate(sg).first;
    assertEquals(cutSG.vertexSet().size(), 3);
    pruneSG = ssurgeonPrune.iterate(cutSG).first;
    assertEquals(pruneSG, expected);

    // Test the chain cut at the bottom
    sg = SemanticGraph.valueOf("[A obj> [B dep> C]]");
    cutSG = ssurgeonCut.iterate(sg).first;
    assertEquals(cutSG.vertexSet().size(), 3);
    pruneSG = ssurgeonPrune.iterate(cutSG).first;
    assertEquals(pruneSG, SemanticGraph.valueOf("[A obj> B]"));

    // Test a chain cut at the start
    // Only the root will be left at the end
    sg = SemanticGraph.valueOf("[A dep> B dep> C]");
    cutSG = ssurgeonCut.iterate(sg).first;
    assertEquals(cutSG.vertexSet().size(), 3);
    pruneSG = ssurgeonPrune.iterate(cutSG).first;
    assertEquals(pruneSG, expected);
  }


  /**
   * Check that cutting a graph with two nodes into two pieces, then
   * pruning any disjoint pieces, results in a graph with just the root,
   * this time done as one combined operation
   */
  @Test
  public void readXMLTwoStepPruneIterate() {
    String xml = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Remove dep edges and prune</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 >dep {}=a2") + "</semgrex>",
                             "    <edit-list>removeEdge -gov a1 -dep a2 -reln dep</edit-list>",
                             "    <edit-list>killNonRooted</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(xml);
    assertEquals(1, patterns.size());
    SsurgeonPattern ssurgeon = patterns.get(0);
    assertEquals(2, ssurgeon.editScript.size());

    // Test a two node only version
    SemanticGraph sg = SemanticGraph.valueOf("[A dep> B]");
    SemanticGraph cutSG = ssurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[A]");
    assertEquals(1, cutSG.vertexSet().size());
    assertEquals(expected, cutSG);

    // Test a chain cut at the start
    sg = SemanticGraph.valueOf("[A dep> [B obj> C]]");
    cutSG = ssurgeon.iterate(sg).first;
    assertEquals(expected, cutSG);

    // Test the chain cut at the bottom
    sg = SemanticGraph.valueOf("[A obj> [B dep> C]]");
    cutSG = ssurgeon.iterate(sg).first;
    assertEquals(SemanticGraph.valueOf("[A obj> B]"), cutSG);

    // Test a chain cut at the start
    // Only the root will be left at the end
    sg = SemanticGraph.valueOf("[A dep> B dep> C]");
    cutSG = ssurgeon.iterate(sg).first;
    assertEquals(expected, cutSG);
  }

  /**
   * killNonRooted deletes every node with no path to a root, not just the
   * first one it finds, and is written back out as the command it was read from
   */
  @Test
  public void killNonRootedRemovesEveryNode() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{}=a1 >dep {}=a2\nremoveEdge -gov a1 -dep a2 -reln dep\nkillNonRooted", "UniversalEnglish").get(0);
    assertEquals("killNonRooted", pattern.getEditScript().get(1).toEditString());
    // cutting A from B leaves both B and C with no path to the root
    SemanticGraph sg = SemanticGraph.valueOf("[A dep> [B obj> C]]", Language.UniversalEnglish);
    SemanticGraph result = pattern.iterate(sg).first;
    assertEquals(1, result.size());
    assertEquals("A", result.getFirstRoot().word());
  }

  /**
   * After a cut, the piece without the root can be kept instead: give it
   * the root, then delete the nodes with no path to it
   */
  @Test
  public void readXMLPruneKeepsCutPiece() {
    String cut = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Remove any dep edges from the graph</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 > {}=a2") + "</semgrex>",
                             "    <edit-list>removeEdge -gov a1 -dep a2 -reln dep</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(cut);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern ssurgeonCut = patterns.get(0);

    String prune = String.join(newline,
                               "<ssurgeon-pattern-list>",
                               "  <ssurgeon-pattern>",
                               "    <uid>38</uid>",
                               "    <notes>This semgrex finds a piece cut off from the root</notes>",
                               "    <semgrex>" + XMLUtils.escapeXML("{$}=root : ({}=keep !== {}=root !<< {}=root !> {})") + "</semgrex>",
                               "    <edit-list>setRoots keep</edit-list>",
                               "    <edit-list>killNonRooted</edit-list>",
                               "  </ssurgeon-pattern>",
                               "</ssurgeon-pattern-list>");
    patterns = readFromString(prune);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern ssurgeonPrune = patterns.get(0);

    // Test a two node only version
    SemanticGraph sg = SemanticGraph.valueOf("[A dep> B]");
    SemanticGraph cutSG = ssurgeonCut.iterate(sg).first;
    assertEquals(2, cutSG.vertexSet().size());
    SemanticGraph pruneSG = ssurgeonPrune.iterate(cutSG).first;
    // note that killNonRooted doesn't renumber nodes in any way
    SemanticGraph expected = SemanticGraph.valueOf("[B-1]");
    assertEquals(expected, pruneSG);

    // Test the chain cut at the bottom
    sg = SemanticGraph.valueOf("[A obj> [B dep> C]]");
    cutSG = ssurgeonCut.iterate(sg).first;
    assertEquals(cutSG.vertexSet().size(), 3);
    pruneSG = ssurgeonPrune.iterate(cutSG).first;
    assertEquals(SemanticGraph.valueOf("[C-2]"), pruneSG);
  }

  /**
   * Check that cutting a graph with two nodes into two pieces, then
   * pruning any disjoint pieces, results in a graph with just the root
   */
  @Test
  public void readXMLKillNonRootedIterate() {
    String cut = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Remove dep edges</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 > {}=a2") + "</semgrex>",
                             "    <edit-list>removeEdge -gov a1 -dep a2 -reln dep</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(cut);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern ssurgeonCut = patterns.get(0);

    String prune = String.join(newline,
                               "<ssurgeon-pattern-list>",
                               "  <ssurgeon-pattern>",
                               "    <uid>38</uid>",
                               "    <notes>Match every graph, kill unrooted nodes</notes>",
                               "    <semgrex>" + XMLUtils.escapeXML("{$}") + "</semgrex>",
                               "    <edit-list>killNonRooted</edit-list>",
                               "  </ssurgeon-pattern>",
                               "</ssurgeon-pattern-list>");
    patterns = readFromString(prune);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern ssurgeonPrune = patterns.get(0);

    // Test a two node only version
    SemanticGraph sg = SemanticGraph.valueOf("[A dep> B]");
    SemanticGraph cutSG = ssurgeonCut.iterate(sg).first;
    assertEquals(cutSG.vertexSet().size(), 2);
    SemanticGraph pruneSG = ssurgeonPrune.iterate(cutSG).first;
    SemanticGraph expected = SemanticGraph.valueOf("[A]");
    assertEquals(pruneSG, expected);

    // Test a chain cut at the start
    sg = SemanticGraph.valueOf("[A dep> [B obj> C]]");
    cutSG = ssurgeonCut.iterate(sg).first;
    assertEquals(cutSG.vertexSet().size(), 3);
    pruneSG = ssurgeonPrune.iterate(cutSG).first;
    assertEquals(pruneSG, expected);

    // Test the chain cut at the bottom
    sg = SemanticGraph.valueOf("[A obj> [B dep> C]]");
    cutSG = ssurgeonCut.iterate(sg).first;
    assertEquals(cutSG.vertexSet().size(), 3);
    pruneSG = ssurgeonPrune.iterate(cutSG).first;
    assertEquals(pruneSG, SemanticGraph.valueOf("[A obj> B]"));

    // Test a chain cut at the start
    // Only the root will be left at the end
    sg = SemanticGraph.valueOf("[A dep> B dep> C]");
    cutSG = ssurgeonCut.iterate(sg).first;
    assertEquals(cutSG.vertexSet().size(), 3);
    pruneSG = ssurgeonPrune.iterate(cutSG).first;
    assertEquals(pruneSG, expected);
  }

  @Test
  public void readXMLKillIncomingEdges() {
    String cut = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Remove all incoming edges for a node</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 >dep {}=a2") + "</semgrex>",
                             "    <edit-list>killAllIncomingEdges -node a2</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(cut);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern ssurgeonCut = patterns.get(0);

    // Test a two node only version
    SemanticGraph sg = SemanticGraph.valueOf("[A dep> B]");
    SemanticGraph cutSG = ssurgeonCut.iterate(sg).first;
    assertEquals(2, cutSG.vertexSet().size());
    cutSG.resetRoots();
    assertEquals(2, cutSG.getRoots().size());
  }

  /**
   * Check the result of rearranging an edge and then setting the root to a new label
   */
  @Test
  public void readXMLSetRoots() {
    String cut = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Test the effects of setRoots on a simple change</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:A}=a >dep=dep {word:B}=b") + "</semgrex>",
                             "    <edit-list>removeNamedEdge -edge dep</edit-list>",
                             "    <edit-list>addEdge -gov b -dep a -reln dep</edit-list>",
                             "    <edit-list>setRoots b</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(cut);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern rearrange = patterns.get(0);

    // Test a two node only version
    SemanticGraph sg = SemanticGraph.valueOf("[A-1 dep> B-2]");
    SemanticGraph newSG = rearrange.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[B-2 dep> A-1]");
    assertEquals(expected, newSG);
  }


  /**
   * Check that a readable exception is thrown if the expected node doesn't exist for setRoots
   */
  @Test
  public void readXMLSetRootsException() {
    String cut = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Remove all incoming edges for a node</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:A}=a >dep~dep {word:B}=b") + "</semgrex>",
                             "    <edit-list>removeNamedEdge -edge dep</edit-list>",
                             "    <edit-list>addEdge -gov b -dep a -reln dep</edit-list>",
                             "    <edit-list>setRoots c</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(cut);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern rearrange = patterns.get(0);

    // Test a two node only version
    SemanticGraph sg = SemanticGraph.valueOf("[A-1 dep> B-2]");
    try {
      SemanticGraph newSG = rearrange.iterate(sg).first;
      throw new AssertionError("Expected a specific exception SsurgeonRuntimeException here");
    } catch (SsurgeonRuntimeException e) {
      // yay
    }
  }

  /**
   * Check some various ways of adding nodes work as expected
   */
  @Test
  public void readXMLAddDep() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Remove all incoming edges for a node</notes>",
                             // have to bomb-proof the pattern
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln dep -word blue</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern addSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    IndexedWord blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    SemanticGraph newSG = addSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-3 dep> blue-4]]");
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    blueVertex = newSG.getNodeByIndexSafe(4);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    // the 4th word should be "blue" if position was not set
    assertEquals("blue", blueVertex.value());

    // This time, we expect that there will be a tag
    add = String.join(newline,
                      "<ssurgeon-pattern-list>",
                      "  <ssurgeon-pattern>",
                      "    <uid>38</uid>",
                      "    <notes>Remove all incoming edges for a node</notes>",
                      // have to bomb-proof the pattern
                      "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                      "    <edit-list>addDep -gov antennae -reln dep -word blue -tag JJ</edit-list>",
                      "  </ssurgeon-pattern>",
                      "</ssurgeon-pattern-list>");
    patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    addSsurgeon = patterns.get(0);

    sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    newSG = addSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-3 dep> blue-4]]");
    assertEquals(expected, newSG);
    // this new Ssurgeon SHOULD put a tag on the word
    blueVertex = newSG.getNodeByIndexSafe(4);
    assertNotNull(blueVertex);
    assertEquals("JJ", blueVertex.tag());
    // the 4th word should be "blue" if position was not set
    assertEquals("blue", blueVertex.value());
  }

  /**
   * Check that adding a word to the start of a sentence works as expected
   */
  @Test
  public void readXMLAddDepStartPosition() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Remove all incoming edges for a node</notes>",
                             // have to bomb-proof the pattern
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln dep -word blue -position -</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern addSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    IndexedWord blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    SemanticGraph newSG = addSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[has-3 nsubj> Jennifer-2 obj> [antennae-4 dep> blue-1]]");
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    // but it SHOULD put blue at the start of the sentence
    blueVertex = newSG.getNodeByIndexSafe(1);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());
  }

  /**
   * Check that adding a word before or after a named node works as expected
   */
  @Test
  public void readXMLAddDepRelativePosition() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Add a word before antennae using the position</notes>",
                             // have to bomb-proof the pattern
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln dep -word blue -position -antennae</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern addSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    IndexedWord blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    SemanticGraph newSG = addSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    // but it SHOULD put blue immediately before antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());

    // use "dep" as the dependency so as to be language-agnostic in this test
    add = String.join(newline,
                      "<ssurgeon-pattern-list>",
                      "  <ssurgeon-pattern>",
                      "    <uid>38</uid>",
                      "    <notes>Add a word after the word before antennae (just to test the position)</notes>",
                      // have to bomb-proof the pattern
                      "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae - {}=prev !> {word:blue}") + "</semgrex>",
                      "    <edit-list>addDep -gov antennae -reln dep -word blue -position +prev</edit-list>",
                      "  </ssurgeon-pattern>",
                      "</ssurgeon-pattern-list>");
    patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    addSsurgeon = patterns.get(0);

    sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    newSG = addSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    // but it SHOULD put blue immediately before antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());
  }


  /**
   * Check that adding a word using the attributes of the edit-list works as expected
   */
  @Test
  public void readXMLAddDepNodeAttributes() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Add a word using the attributes of the edit-list node</notes>",
                             // have to bomb-proof the pattern
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                             "    <edit-list word=\"blue\" reln=\"dep\">addDep -gov antennae -position -antennae</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern addSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    IndexedWord blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    SemanticGraph newSG = addSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    // but it SHOULD put blue immediately before antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());


    // use "dep" as the dependency so as to be language-agnostic in this test
    // this time, be cheeky and use some whitespace in the word
    add = String.join(newline,
                      "<ssurgeon-pattern-list>",
                      "  <ssurgeon-pattern>",
                      "    <uid>38</uid>",
                      "    <notes>Add a word using the attributes of the edit-list node</notes>",
                      // have to bomb-proof the pattern
                      "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:/bl ue/}") + "</semgrex>",
                      "    <edit-list word=\"bl ue\" reln=\"dep\">addDep -gov antennae -position -antennae</edit-list>",
                      "  </ssurgeon-pattern>",
                      "</ssurgeon-pattern-list>");
    patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    addSsurgeon = patterns.get(0);

    sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    newSG = addSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    // but it SHOULD put blue immediately before antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("bl ue", blueVertex.value());
  }


  /**
   * Check that adding a word using quotes for the attributes
   */
  @Test
  public void readXMLAddDepQuotedAttributes() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Add a word using the attributes of the edit-list node</notes>",
                             // have to bomb-proof the pattern
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln \"dep\" -word \"blue\" -position -antennae</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern addSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    IndexedWord blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    SemanticGraph newSG = addSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    // but it SHOULD put blue immediately before antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());

    // use "dep" as the dependency so as to be language-agnostic in this test
    // this time, be cheeky and use some whitespace in the word
    add = String.join(newline,
                      "<ssurgeon-pattern-list>",
                      "  <ssurgeon-pattern>",
                      "    <uid>38</uid>",
                      "    <notes>Add a word using the attributes of the edit-list node</notes>",
                      // have to bomb-proof the pattern
                      "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:/bl ue/}") + "</semgrex>",
                      "    <edit-list>addDep -gov antennae -reln \"dep\" -word \"bl ue\" -position -antennae</edit-list>",
                      "  </ssurgeon-pattern>",
                      "</ssurgeon-pattern-list>");
    patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    addSsurgeon = patterns.get(0);

    sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    newSG = addSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    // but it SHOULD put blue immediately before antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("bl ue", blueVertex.value());
  }


  /**
   * Add a word, this time setting the morphological features as well
   */
  @Test
  public void readXMLAddDepMorphoFeatures() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Add a word before antennae using the position</notes>",
                             // have to bomb-proof the pattern
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln dep -word blue -position -antennae -morphofeatures a=b|c=d</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern addSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    IndexedWord blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    SemanticGraph newSG = addSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    // but it SHOULD put blue immediately before antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());

    Map<String, String> expectedFeatures = new HashMap<String, String>() {{
        put("a", "b");
        put("c", "d");
      }};
    assertEquals(expectedFeatures, blueVertex.get(CoreAnnotations.CoNLLUFeats.class));
  }

  /**
   * Set the language when adding a dep.  Should create a UniversalEnglish dependency
   */
  @Test
  public void readXMLAddUniversalDep() {
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Add a word before antennae using the position using a UniversalEnglish dependency</notes>",
                             "    <language>UniversalEnglish</language>",
                             // have to bomb-proof the pattern
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln amod -word blue -position -antennae</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern addSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]", Language.UniversalEnglish);
    IndexedWord blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    SemanticGraph newSG = addSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 amod> blue-3]]", Language.UniversalEnglish);
    for (SemanticGraphEdge edge : expected.edgeIterable()) {
      assertEquals(Language.UniversalEnglish, edge.getRelation().getLanguage());
    }
    for (SemanticGraphEdge edge : newSG.edgeIterable()) {
      assertEquals(Language.UniversalEnglish, edge.getRelation().getLanguage());
    }
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    // but it SHOULD put blue immediately before antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());


    // If we repeat the same test with English (SD, not UD) it should fail horribly
    // this is because SemanticGraph.valueOf will use UniversalEnglish dependencies by default
    add = String.join(newline,
                      "<ssurgeon-pattern-list>",
                      "  <ssurgeon-pattern>",
                      "    <uid>38</uid>",
                      "    <notes>Add a word before antennae using the position using an English dependency</notes>",
                      "    <language>English</language>",
                      // have to bomb-proof the pattern
                      "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                      "    <edit-list>addDep -gov antennae -reln amod -word blue -position -antennae</edit-list>",
                      "  </ssurgeon-pattern>",
                      "</ssurgeon-pattern-list>");
    patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    addSsurgeon = patterns.get(0);

    sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]", Language.UniversalEnglish);
    blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    newSG = addSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 amod> blue-3]]", Language.UniversalEnglish);
    for (SemanticGraphEdge edge : expected.edgeIterable()) {
      assertEquals(Language.UniversalEnglish, edge.getRelation().getLanguage());
    }
    // they look the same, but they're really not
    // the edge is of a different Relation formalism
    assertEquals(expected.toString(), newSG.toString());
    assertNotEquals(expected, newSG);

    // In this third version, now valueOf is creating an English graph,
    // not a UniversalEnglish graph, so it should work again
    sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]", Language.English);
    blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    newSG = addSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 amod> blue-3]]", Language.English);
    for (SemanticGraphEdge edge : expected.edgeIterable()) {
      assertEquals(Language.English, edge.getRelation().getLanguage());
    }
    assertEquals(expected, newSG);
  }

  /**
   * The weight of an addDep is read from its edit string and given to the new edge
   */
  @Test
  public void readXMLAddDepWeight() {
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Add a word with a weighted edge</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln dep -word blue -weight 0.5</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(1, patterns.size());
    SsurgeonPattern addSsurgeon = patterns.get(0);
    assertTrue(addSsurgeon.getEditScript().get(0).toEditString().contains("-weight 0.5"));

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    SemanticGraph newSG = addSsurgeon.iterate(sg).first;
    IndexedWord blue = newSG.getNodeByIndex(4);
    assertEquals("blue", blue.word());
    SemanticGraphEdge edge = newSG.getEdge(newSG.getParent(blue), blue);
    assertEquals(0.5, edge.getWeight(), 0.0);
  }

  /**
   * addDep -name puts the new word in the match, so a later edit can use it.
   * Each match adds its own word: "dog chased cat" gets two articles,
   * and the edit after the addDep edits the one its own match added.
   */
  @Test
  public void readXMLAddDepName() {
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Put an article in front of each noun which has none</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:/dog|cat/}=noun !> {word:the}") + "</semgrex>",
                             "    <edit-list>addDep -gov noun -reln det -position -noun -word the -name article</edit-list>",
                             "    <edit-list>editNode -node article -lemma the</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(1, patterns.size());
    SsurgeonPattern addSsurgeon = patterns.get(0);
    assertTrue(addSsurgeon.getEditScript().get(0).toEditString().contains("-name article"));

    SemanticGraph sg = SemanticGraph.valueOf("[chased-2 nsubj> dog-1 obj> cat-3]", Language.UniversalEnglish);
    SemanticGraph newSG = addSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[chased-3 nsubj> [dog-2 det> the-1] obj> [cat-5 det> the-4]]", Language.UniversalEnglish);
    assertEquals(expected, newSG);
    // addDep does not set the lemma, so the editNode found each new word by its name
    assertEquals("the", newSG.getNodeByIndex(1).lemma());
    assertEquals("the", newSG.getNodeByIndex(4).lemma());
    assertNull(newSG.getNodeByIndex(2).lemma());
  }

  /**
   * With an optional node of the same name in the pattern, addDep -name
   * fills in the word only where it is missing.  Where the pattern found
   * the word, nothing is added, and later edits use the word it found.
   */
  @Test
  public void readXMLAddDepFillsOptionalNode() {
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Make sure each antennae is blue</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae ?>dep {word:blue}=blue") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln dep -word blue -name blue</edit-list>",
                             "    <edit-list>editNode -node blue -lemma blue</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    SsurgeonPattern pattern = readFromString(add).get(0);

    // no blue, so one is added, and only one
    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]", Language.UniversalEnglish);
    Pair<SemanticGraph, Boolean> result = pattern.iterate(sg);
    assertTrue(result.second);
    SemanticGraph expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-3 dep> blue-4]]", Language.UniversalEnglish);
    assertEquals(expected, result.first);
    assertEquals("blue", result.first.getNodeByIndex(4).lemma());

    // blue is already there, so nothing is added, and the editNode edits the blue the pattern found
    sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]", Language.UniversalEnglish);
    result = pattern.iterate(sg);
    assertTrue(result.second);
    assertEquals(sg, result.first);
    assertEquals("blue", result.first.getNodeByIndex(3).lemma());
  }

  /** A second addDep with the same name finds the first one's word in the match, and adds nothing */
  @Test
  public void addDepNameAlreadyAdded() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:dog}=noun !> {}\naddDep -gov noun -reln det -word the -name a\naddDep -gov noun -reln det -word an -name a", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[chased-2 nsubj> dog-1]", Language.UniversalEnglish);
    SemanticGraph edited = pattern.iterate(sg).first;
    assertEquals(SemanticGraph.valueOf("[chased-2 nsubj> [dog-1 det> the-3]]", Language.UniversalEnglish), edited);
  }

  /**
   * Without -gov, addDep adds a word with no edges, which later edits
   * attach and make the root: "John bought car" becomes "John owns car"
   */
  @Test
  public void addDepWithoutGovernor() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText(String.join(newline,
                                                                    "{word:bought}=b >nsubj {}=s >obj {}=o",
                                                                    "addDep -position +b -word owns -name owns",
                                                                    "addEdge -gov owns -dep s -reln nsubj",
                                                                    "addEdge -gov owns -dep o -reln obj",
                                                                    "setRoots owns",
                                                                    "killNonRooted"), "UniversalEnglish").get(0);
    String addDep = pattern.getEditScript().get(0).toEditString();
    assertFalse(addDep.contains(Ssurgeon.GOV_NODENAME_ARG));
    assertFalse(addDep.contains(Ssurgeon.RELN_ARG));
    Set<String> knownEdges = new HashSet<>();
    assertEquals(addDep, Ssurgeon.parseEditLine(addDep, new HashMap<>(), Language.UniversalEnglish, knownEdges).toEditString());

    SemanticGraph sg = SemanticGraph.valueOf("[bought-2 nsubj> John-1 obj> car-3]", Language.UniversalEnglish);
    Pair<SemanticGraph, Boolean> result = pattern.iterate(sg);
    assertTrue(result.second);
    // owns goes after bought, and car moves up to make room
    SemanticGraph expected = SemanticGraph.valueOf("[owns-3 nsubj> John-1 obj> car-4]", Language.UniversalEnglish);
    assertEquals(expected, result.first);
    assertEquals(Collections.singleton(result.first.getNodeByIndex(3)), new HashSet<>(result.first.getRoots()));
    assertEquals(sg.getNodeByIndex(1).sentIndex(), result.first.getNodeByIndex(3).sentIndex());
  }

  /** An addDep without -gov needs a name, and takes no relation, weight or graph */
  @Test
  public void addDepWithoutGovernorArgs() {
    Set<String> knownEdges = new HashSet<>();
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("addDep -word owns", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("addDep -reln dep -word owns -name owns", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("addDep -weight 0.5 -word owns -name owns", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("addDep -graph enhanced -word owns -name owns", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("addDep -gov a -word owns -name owns", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    Ssurgeon.parseEditLine("addDep -word owns -name owns", new HashMap<>(), Language.UniversalEnglish, knownEdges);
  }

  /**
   * There should be an exception for an annotation key that does not exist
   */
  @Test
  public void readXMLAddDepBrokenAnnotation() {
    String missingKey = "zzzzzz";
    assertNull(AnnotationLookup.toCoreKey(missingKey));
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Remove all incoming edges for a node</notes>",
                             // have to bomb-proof the pattern
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln dep -" + missingKey + " blue</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    try {
      List<SsurgeonPattern> patterns = readFromString(add);
      throw new AssertionError("Expected a failure because of missingKey " + missingKey);
    } catch (SsurgeonParseException e) {
      // yay
    }
  }

  /**
   * Test a basic case of two nodes that should be merged
   *<br>
   * The indices should be changed as well
   */
  @Test
  public void readXMLMergeNodes() {
    // Test the head word being the first word
    String merge = String.join(newline,
                               "<ssurgeon-pattern-list>",
                               "  <ssurgeon-pattern>",
                               "    <uid>38</uid>",
                               "    <notes>Merge two nodes that should not have been split</notes>",
                               "    <semgrex>" + XMLUtils.escapeXML("{word:prof}=source >punct ({}=punct . {} !> {})") + "</semgrex>",
                               "    <edit-list>mergeNodes -node source -node punct</edit-list>",
                               "  </ssurgeon-pattern>",
                               "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(merge);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern mergeSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[fare-7 aux> potrebbe-6 nsubj> [prof-3 det> Il-2 punct> .-4 nmod> Fotticchia-5] obj> [gag-9 det> una-8] obl> [situazione-12 case> su-10 det> la-11]]", Language.UniversalEnglish);
    SemanticGraph newSG = mergeSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[fare-6 aux> potrebbe-5 nsubj> [prof.-3 det> Il-2 nmod> Fotticchia-4] obj> [gag-8 det> una-7] obl> [situazione-11 case> su-9 det> la-10]]", Language.UniversalEnglish);
    assertEquals(expected, newSG);
    IndexedWord prof = sg.getNodeByIndexSafe(3);
    assertNotNull(prof);
    assertEquals("prof.", prof.word());
    assertEquals("prof.", prof.value());
    assertNull(prof.lemma());

    // Same test, but this time test merging the lemmas
    sg = SemanticGraph.valueOf("[fare-7 aux> potrebbe-6 nsubj> [prof-3 det> Il-2 punct> .-4 nmod> Fotticchia-5] obj> [gag-9 det> una-8] obl> [situazione-12 case> su-10 det> la-11]]", Language.UniversalEnglish);
    sg.getNodeByIndexSafe(3).setLemma("prof");
    sg.getNodeByIndexSafe(4).setLemma(".");
    newSG = mergeSsurgeon.iterate(sg).first;
    assertEquals(expected, newSG);
    prof = sg.getNodeByIndexSafe(3);
    assertEquals("prof.", prof.lemma());

    // Test the head word being the second word
    merge = String.join(newline,
                        "<ssurgeon-pattern-list>",
                        "  <ssurgeon-pattern>",
                        "    <uid>38</uid>",
                        "    <notes>Merge two nodes that should not have been split</notes>",
                        "    <semgrex>" + XMLUtils.escapeXML("{word:prof}=source >punct ({}=punct . {} !> {})") + "</semgrex>",
                        "    <edit-list>mergeNodes -node source -node punct</edit-list>",
                        "  </ssurgeon-pattern>",
                        "</ssurgeon-pattern-list>");
    patterns = readFromString(merge);
    assertEquals(patterns.size(), 1);
    mergeSsurgeon = patterns.get(0);

    // Check what happens if the root of the phrase is on the right and the dep is on the left
    // The words & lemmas should still hopefully be merged in order
    sg = SemanticGraph.valueOf("[fare-7 aux> potrebbe-6 nsubj> [prof-4 det> Il-2 punct> .-3 nmod> Fotticchia-5] obj> [gag-9 det> una-8] obl> [situazione-12 case> su-10 det> la-11]]", Language.UniversalEnglish);
    sg.getNodeByIndexSafe(3).setLemma(".");
    assertEquals(".", sg.getNodeByIndexSafe(3).word());
    sg.getNodeByIndexSafe(4).setLemma("prof");
    newSG = mergeSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[fare-6 aux> potrebbe-5 nsubj> [.prof-3 det> Il-2 nmod> Fotticchia-4] obj> [gag-8 det> una-7] obl> [situazione-11 case> su-9 det> la-10]]", Language.UniversalEnglish);
    assertEquals(expected, newSG);
    prof = newSG.getNodeByIndexSafe(3);
    assertEquals(".prof", prof.word());
    assertEquals(".prof", prof.lemma());
  }

  /**
   * Test merging three nodes at once
   *<br>
   * The indices should be changed as well
   */
  @Test
  public void readXMLMergeNodesMultiple() {
    // Test the head word being the first word
    String merge = String.join(newline,
                               "<ssurgeon-pattern-list>",
                               "  <ssurgeon-pattern>",
                               "    <uid>38</uid>",
                               "    <notes>Merge three nodes that should not have been split</notes>",
                               "    <semgrex>" + XMLUtils.escapeXML("{word:prof}=source >punct ({}=punct . {} !> {}) >nmod ({}=nmod !> {})") + "</semgrex>",
                               "    <edit-list>mergeNodes -node source -node punct -node nmod</edit-list>",
                               "  </ssurgeon-pattern>",
                               "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(merge);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern mergeSsurgeon = patterns.get(0);

    // nodes 3, 4, 5 are in order in the same unit, so we should be able to merge them
    SemanticGraph sg = SemanticGraph.valueOf("[fare-7 aux> potrebbe-6 nsubj> [prof-3 det> Il-2 punct> .-4 nmod> Fotticchia-5] obj> [gag-9 det> una-8] obl> [situazione-12 case> su-10 det> la-11]]", Language.UniversalEnglish);
    SemanticGraph expected = SemanticGraph.valueOf("[fare-5 aux> potrebbe-4 nsubj> [prof.Fotticchia-3 det> Il-2] obj> [gag-7 det> una-6] obl> [situazione-10 case> su-8 det> la-9]]", Language.UniversalEnglish);
    sg.getNodeByIndexSafe(3).setLemma("prof");
    sg.getNodeByIndexSafe(4).setLemma(".");
    sg.getNodeByIndexSafe(5).setLemma("Fotticchia");
    SemanticGraph newSG = mergeSsurgeon.iterate(sg).first;
    assertEquals(expected, newSG);
    IndexedWord prof = sg.getNodeByIndexSafe(3);
    assertEquals("prof.Fotticchia", prof.lemma());
  }

  /**
   * A simple test sent to us from a user (unbelievably, ssurgeon apparently has users)
   */
  @Test
  public void readXMLMergeNodesIceCream() {
    // demostrate merging with the order ice, cream -> icecream
    String merge = String.join(newline,
                               "<ssurgeon-pattern-list>",
                               "  <ssurgeon-pattern>",
                               "    <uid>38</uid>",
                               "    <notes>Merge two nodes that should not have been split</notes>",
                               "    <semgrex>" + XMLUtils.escapeXML("{}=gov >obj ({word:cream}=node1 >compound {word:ice}=node2)") + "</semgrex>",
                               "    <edit-list>mergeNodes -node node2 -node node1</edit-list>",
                               "  </ssurgeon-pattern>",
                               "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(merge);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern mergeSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[likes-3 nsubj> [child-2 det> The-1] obj> [cream-5 compound> ice-4]", Language.UniversalEnglish);
    SemanticGraph newSG = mergeSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[likes-3 nsubj> [child-2 det> The-1] obj> icecream-4]", Language.UniversalEnglish);
    assertEquals(expected, newSG);

    merge = String.join(newline,
                        "<ssurgeon-pattern-list>",
                        "  <ssurgeon-pattern>",
                        "    <uid>38</uid>",
                        "    <notes>Merge two nodes that should not have been split</notes>",
                        "    <semgrex>" + XMLUtils.escapeXML("{}=gov >obj ({word:cream}=node1 >compound {word:ice}=node2)") + "</semgrex>",
                        "    <edit-list>mergeNodes -node node1 -node node2</edit-list>",
                        "  </ssurgeon-pattern>",
                        "</ssurgeon-pattern-list>");
    patterns = readFromString(merge);
    assertEquals(patterns.size(), 1);
    mergeSsurgeon = patterns.get(0);

    sg = SemanticGraph.valueOf("[likes-3 nsubj> [child-2 det> The-1] obj> [cream-5 compound> ice-4]", Language.UniversalEnglish);
    newSG = mergeSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[likes-3 nsubj> [child-2 det> The-1] obj> icecream-4]", Language.UniversalEnglish);
    assertEquals(expected, newSG);
  }

  /**
   * Test a basic case of two nodes that should be merged
   *<br>
   * The indices should be changed as well
   */
  @Test
  public void readXMLMergeNodesAttributes() {
    // Test the head word being the first word
    String merge = String.join(newline,
                               "<ssurgeon-pattern-list>",
                               "  <ssurgeon-pattern>",
                               "    <uid>38</uid>",
                               "    <notes>Merge two nodes that should not have been split</notes>",
                               "    <semgrex>" + XMLUtils.escapeXML("{word:prof}=source >punct ({}=punct . {} !> {})") + "</semgrex>",
                               "    <edit-list>mergeNodes -node source -node punct -word foo -lemma bar</edit-list>",
                               "  </ssurgeon-pattern>",
                               "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(merge);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern mergeSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[fare-7 aux> potrebbe-6 nsubj> [prof-3 det> Il-2 punct> .-4 nmod> Fotticchia-5] obj> [gag-9 det> una-8] obl> [situazione-12 case> su-10 det> la-11]]", Language.UniversalEnglish);
    SemanticGraph newSG = mergeSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[fare-6 aux> potrebbe-5 nsubj> [foo-3 det> Il-2 nmod> Fotticchia-4] obj> [gag-8 det> una-7] obl> [situazione-11 case> su-9 det> la-10]]", Language.UniversalEnglish);
    assertEquals(expected, newSG);
    IndexedWord prof = sg.getNodeByIndexSafe(3);
    assertNotNull(prof);
    assertEquals("foo", prof.word());
    assertEquals("foo", prof.value());
    assertEquals("bar", prof.lemma());

    // Test the head word being the first word
    merge = String.join(newline,
                        "<ssurgeon-pattern-list>",
                        "  <ssurgeon-pattern>",
                        "    <uid>38</uid>",
                        "    <notes>Merge two nodes that should not have been split</notes>",
                        "    <semgrex>" + XMLUtils.escapeXML("{word:prof}=source >punct ({}=punct . {} !> {})") + "</semgrex>",
                        "    <edit-list>mergeNodes -node source -node punct -lemma bar</edit-list>",
                        "  </ssurgeon-pattern>",
                        "</ssurgeon-pattern-list>");
    patterns = readFromString(merge);
    assertEquals(patterns.size(), 1);
    mergeSsurgeon = patterns.get(0);

    sg = SemanticGraph.valueOf("[fare-7 aux> potrebbe-6 nsubj> [prof-3 det> Il-2 punct> .-4 nmod> Fotticchia-5] obj> [gag-9 det> una-8] obl> [situazione-12 case> su-10 det> la-11]]", Language.UniversalEnglish);
    newSG = mergeSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[fare-6 aux> potrebbe-5 nsubj> [foo-3 det> Il-2 nmod> Fotticchia-4] obj> [gag-8 det> una-7] obl> [situazione-11 case> su-9 det> la-10]]", Language.UniversalEnglish);
    assertEquals(expected, newSG);
    prof = sg.getNodeByIndexSafe(3);
    assertNotNull(prof);
    assertEquals("prof.", prof.word());
    assertEquals("prof.", prof.value());
    assertEquals("bar", prof.lemma());
  }

  /**
   * This test checks some results when there are two candidate head nodes
   */
  @Test
  public void readXMLMergeNodesTwoHeads() {
    String merge = String.join(newline,
                               "<ssurgeon-pattern-list>",
                               "  <ssurgeon-pattern>",
                               "    <uid>38</uid>",
                               "    <notes>Merge two nodes that should not have been split</notes>",
                               "    <semgrex>" + XMLUtils.escapeXML("{word:foo}=first . {word:bar}=second") + "</semgrex>",
                               "    <edit-list>mergeNodes -node first -node second</edit-list>",
                               "  </ssurgeon-pattern>",
                               "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(merge);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern mergeSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[test-1 obj> foo-2 obj> bar-3]");
    SemanticGraph newSG = mergeSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[test-1 obj> foobar-2]");
    assertEquals(expected, newSG);

    // this one should not have been edited, since the relations are different
    sg = SemanticGraph.valueOf("[test-1 obj> foo-2 nsubj> bar-3]");
    newSG = mergeSsurgeon.iterate(sg).first;
    assertEquals(sg, newSG);

    // this one should not have been edited, since the heads are different
    sg = SemanticGraph.valueOf("[test-1 obj> [a-2 det> foo-4] nsubj> [b-3 det> bar-5]]");
    newSG = mergeSsurgeon.iterate(sg).first;
    assertEquals(sg, newSG);

    // various configurations of two nodes with the same head and different children
    // the children in these configurations should all be attached to the new merged node
    sg = SemanticGraph.valueOf("[test-1 obj> [foo-2 nsubj> baz-4] obj> bar-3]");
    newSG = mergeSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[test-1 obj> [foobar-2 nsubj> baz-3]]");
    assertEquals(expected, newSG);

    sg = SemanticGraph.valueOf("[test-1 obj> [foo-2 nsubj> baz-4] obj> [bar-3 det> the-5]]");
    newSG = mergeSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[test-1 obj> [foobar-2 nsubj> baz-3 det> the-4]]");
    assertEquals(expected, newSG);

    sg = SemanticGraph.valueOf("[test-1 obj> foo-2 obj> [bar-3 det> the-4]]");
    newSG = mergeSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[test-1 obj> [foobar-2 det> the-3]]");
    assertEquals(expected, newSG);
  }

  /**
   * Test a basic case of two nodes that should be merged
   *<br>
   * The indices should be changed as well
   */
  @Test
  public void readXMLMergeNodesFailCases() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String merge = String.join(newline,
                               "<ssurgeon-pattern-list>",
                               "  <ssurgeon-pattern>",
                               "    <uid>38</uid>",
                               "    <notes>Merge two nodes that should not have been split</notes>",
                               "    <semgrex>" + XMLUtils.escapeXML("{word:prof}=source >punct ({}=punct . {} !> {})") + "</semgrex>",
                               "    <edit-list>mergeNodes -node source -node punct</edit-list>",
                               "  </ssurgeon-pattern>",
                               "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(merge);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern mergeSsurgeon = patterns.get(0);

    // Add an extra edge from the punct we want to squash to somewhere else
    // The graph should not be changed
    SemanticGraph sg = SemanticGraph.valueOf("[fare-7 aux> potrebbe-6 nsubj> [prof-3 det> Il-2 nmod> Fotticchia-5 punct> [.-4 nmod> Fotticchia-5]] obj> [gag-9 det> una-8] obl> [situazione-12 case> su-10 det> la-11]]", Language.UniversalEnglish);
    SemanticGraph newSG = mergeSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[fare-7 aux> potrebbe-6 nsubj> [prof-3 det> Il-2 nmod> Fotticchia-5 punct> [.-4 nmod> Fotticchia-5]] obj> [gag-9 det> una-8] obl> [situazione-12 case> su-10 det> la-11]]", Language.UniversalEnglish);
    assertEquals(expected, newSG);

    sg = SemanticGraph.valueOf("[fare-7 aux> potrebbe-6 nsubj> [prof-3 det> Il-2 nmod> [Fotticchia-5 punct> .-4] punct> .-4] obj> [gag-9 det> una-8] obl> [situazione-12 case> su-10 det> la-11]]", Language.UniversalEnglish);
    newSG = mergeSsurgeon.iterate(sg).first;
    expected = SemanticGraph.valueOf("[fare-7 aux> potrebbe-6 nsubj> [prof-3 det> Il-2 nmod> [Fotticchia-5 punct> .-4] punct> .-4] obj> [gag-9 det> una-8] obl> [situazione-12 case> su-10 det> la-11]]", Language.UniversalEnglish);
    assertEquals(expected, newSG);
  }

  /**
   * The AddDep should update the matches in the SemgrexMatcher.
   * If that isn't done correctly, then moving the words first
   * and then trying to update the word that was moved
   * would not work
   */
  @Test
  public void readXMLCheckSMNodes() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Add a word before antennae using the position</notes>",
                             // have to bomb-proof the pattern
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antenna}=antennae !> {word:blue}") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln dep -word blue -position -antennae</edit-list>",
                             "    <edit-list>editNode -node antennae -word antennae</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern addSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antenna-3]");
    IndexedWord blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    SemanticGraph newSG = addSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    // but it SHOULD put blue immediately before antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());
  }


  /**
   * The AddDep should update the edge matches in the SemgrexMatcher.
   * If that isn't done correctly, then moving the words first
   * and then trying to update an edge that matched would not work
   */
  @Test
  public void readXMLCheckSMEdges() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Add a word before antennae using the position</notes>",
                             // have to bomb-proof the pattern
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae <obj=obj {} !> {word:blue}") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln dep -word blue -position -antennae</edit-list>",
                             "    <edit-list>relabelNamedEdge -edge obj -reln dep</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern addSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> antennae-3]");
    IndexedWord blueVertex = sg.getNodeByIndexSafe(4);
    assertNull(blueVertex);
    SemanticGraph newSG = addSsurgeon.iterate(sg).first;
    // the edge update to change the name of the edge to "dep" should fire
    SemanticGraph expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 dep> [antennae-4 dep> blue-3]]");
    assertEquals(expected, newSG);
    // the Ssurgeon we just created should not put a tag on the word
    // but it SHOULD put blue immediately before antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());
  }

  /**
   * Test that types which can't be converted from String
   * are detected when making an AddDep
   */
  @Test
  public void checkAnnotationConversionErrors() {
    // this should exist, but a string will not produce it
    assertNotNull(AnnotationLookup.toCoreKey("SPAN"));

    // This will fail because IntPair cannot be converted from a String
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Remove all incoming edges for a node</notes>",
                             // have to bomb-proof the pattern
                             "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                             "    <edit-list>addDep -gov antennae -reln dep -SPAN blue</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");

    try {
      List<SsurgeonPattern> patterns = readFromString(add);
      throw new AssertionError("Expected a failure because IntPair is not readable from a String in CoreLabel");
    } catch (SsurgeonParseException e) {
      // yay
    }
    
    assertNotNull(AnnotationLookup.toCoreKey("headidx"));
    // This will also fail, this time because the property set is an Integer and the value is not legal
    add = String.join(newline,
                      "<ssurgeon-pattern-list>",
                      "  <ssurgeon-pattern>",
                      "    <uid>38</uid>",
                      "    <notes>Remove all incoming edges for a node</notes>",
                      // have to bomb-proof the pattern
                      "    <semgrex>" + XMLUtils.escapeXML("{word:antennae}=antennae !> {word:blue}") + "</semgrex>",
                      "    <edit-list>addDep -gov antennae -reln dep -headidx blue</edit-list>",
                      "  </ssurgeon-pattern>",
                      "</ssurgeon-pattern-list>");

    try {
      List<SsurgeonPattern> patterns = readFromString(add);
      throw new AssertionError("Expected a failure in CoreLabel because the String given should not have been turned into an Integer");
    } catch (SsurgeonParseException e) {
      // yay
    }
  }


  /**
   * Check that the edit which puts a lemma on a node redoes the lemma on the nodes it targets
   */
  @Test
  public void readXMLLemmatize() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String lemma = String.join(newline,
                               "<ssurgeon-pattern-list>",
                               "  <ssurgeon-pattern>",
                               "    <uid>38</uid>",
                               "    <notes>Edit a node</notes>",
                               "    <semgrex>" + XMLUtils.escapeXML("!{lemma:/.+/}=nolemma") + "</semgrex>",
                               "    <edit-list>lemmatize -node nolemma</edit-list>",
                               "  </ssurgeon-pattern>",
                               "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(lemma);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern lemmatizeSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has/VBZ-2 nsubj> Jennifer/NNP-1 obj> [antennae/NNS-4 dep> green/JJ-3]]");
    for (IndexedWord word : sg.vertexSet()) {
      assertNull(word.lemma());
    }
    SemanticGraph newSG = lemmatizeSsurgeon.iterate(sg).first;
    String[] expectedLemmas = {"Jennifer", "have", "green", "antenna"};
    for (IndexedWord word : newSG.vertexSet()) {
      assertEquals(expectedLemmas[word.index() - 1], word.lemma());
    }

    // this version would bomb if lemmatize were not bomb-proof
    lemma = String.join(newline,
                        "<ssurgeon-pattern-list>",
                        "  <ssurgeon-pattern>",
                        "    <uid>38</uid>",
                        "    <notes>Edit a node</notes>",
                        "    <semgrex>" + XMLUtils.escapeXML("{}=nolemma") + "</semgrex>",
                        "    <edit-list>lemmatize -node nolemma</edit-list>",
                        "  </ssurgeon-pattern>",
                        "</ssurgeon-pattern-list>");
    patterns = readFromString(lemma);
    assertEquals(patterns.size(), 1);
    lemmatizeSsurgeon = patterns.get(0);

    sg = SemanticGraph.valueOf("[has/VBZ-2 nsubj> Jennifer/NNP-1 obj> [antennae/NNS-4 dep> green/JJ-3]]");
    for (IndexedWord word : sg.vertexSet()) {
      assertNull(word.lemma());
    }
    newSG = lemmatizeSsurgeon.iterate(sg).first;
    for (IndexedWord word : newSG.vertexSet()) {
      assertEquals(expectedLemmas[word.index() - 1], word.lemma());
    }
  }

  /*
   * Check that a basic edit script works as expected
   */
  @Test
  public void readXMLEditNode() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Edit a node</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:green}=blue") + "</semgrex>",
                             "    <edit-list>EditNode -node blue -word blue</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern editSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> green-3]]");
    IndexedWord blueVertex = sg.getNodeByIndexSafe(3);
    assertEquals("green", blueVertex.value());
    SemanticGraph newSG = editSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(expected, newSG);
    // this ssurgeon will fix the color of the antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());
  }

  /**
   * Test that trying to build an EditNode with an illegal removed attribute fails
   */
  @Test
  public void readXMLEditNodeIllegalRemove() {
    // sanity check that the key we will use does not actually mean anything
    String missingKey = "zzzzzz";
    assertNull(AnnotationLookup.toCoreKey(missingKey));

    try {
      String remove = String.join(newline,
                                  "<ssurgeon-pattern-list>",
                                  "  <ssurgeon-pattern>",
                                  "    <uid>38</uid>",
                                  "    <notes>Edit a node</notes>",
                                  "    <semgrex>" + XMLUtils.escapeXML("{word:blue}=blue") + "</semgrex>",
                                  "    <edit-list>EditNode -node blue -remove " + missingKey + "</edit-list>",
                                  "  </ssurgeon-pattern>",
                                  "</ssurgeon-pattern-list>");
      readFromString(remove);
      throw new AssertionError("Expected a parse exception!");
    } catch(SsurgeonParseException e) {
      // yay
    }
  }

  /**
   * Check that we can add and remove lemmas using EditNode
   *
   * Specially testing that the remove functionality works
   */
  @Test
  public void readXMLEditNodeRemove() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Edit a node</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:blue}=blue") + "</semgrex>",
                             "    <edit-list>EditNode -node blue -lemma blue</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern editSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    IndexedWord blueVertex = sg.getNodeByIndexSafe(3);
    assertEquals("blue", blueVertex.value());
    assertNull(blueVertex.lemma());

    SemanticGraph newSG = editSsurgeon.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> blue-3]]");
    assertEquals(expected, newSG);
    // this ssurgeon will fix the color of the antennae
    blueVertex = newSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());
    assertEquals("blue", blueVertex.lemma());

    String remove = String.join(newline,
                                "<ssurgeon-pattern-list>",
                                "  <ssurgeon-pattern>",
                                "    <uid>38</uid>",
                                "    <notes>Edit a node</notes>",
                                "    <semgrex>" + XMLUtils.escapeXML("{word:blue}=blue") + "</semgrex>",
                                "    <edit-list>EditNode -node blue -remove lemma</edit-list>",
                                "  </ssurgeon-pattern>",
                                "</ssurgeon-pattern-list>");
    patterns = readFromString(remove);
    assertEquals(patterns.size(), 1);
    editSsurgeon = patterns.get(0);

    SemanticGraph noLemmaSG = editSsurgeon.iterate(newSG).first;
    assertEquals(expected, noLemmaSG);
    blueVertex = noLemmaSG.getNodeByIndexSafe(3);
    assertNotNull(blueVertex);
    assertNull(blueVertex.tag());
    assertEquals("blue", blueVertex.value());
    assertNull(blueVertex.lemma());
  }

  /**
   * A couple tests of updating the morpho map on a word using EditNode
   * <br>
   * -updateMorphoFeatures should update w/o overwriting the whole map
   */
  @Test
  public void readXMLEditNodeUpdateMorpho() {
    // This should add two morpho features to the word
    // (and should not crash even though the word previously had no features)
    String editPattern = String.join(newline,
                                     "<ssurgeon-pattern-list>",
                                     "  <ssurgeon-pattern>",
                                     "    <uid>38</uid>",
                                     "    <notes>Edit a node's morpho</notes>",
                                     "    <semgrex>" + XMLUtils.escapeXML("{word:/antennae/}=word") + "</semgrex>",
                                     "    <edit-list>EditNode -node word -updateMorphoFeatures a=b|c=d</edit-list>",
                                     "  </ssurgeon-pattern>",
                                     "</ssurgeon-pattern-list>");

    List<SsurgeonPattern> patterns = readFromString(editPattern);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern editSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> green-3]]");
    SemanticGraph newSG = editSsurgeon.iterate(sg).first;
    IndexedWord vertex = sg.getNodeByIndexSafe(4);
    assertEquals("antennae", vertex.value());
    assertEquals(vertex.get(CoreAnnotations.CoNLLUFeats.class).toString(), "a=b|c=d");

    // This will add a third feature and update one of the existing features,
    // leaving the other feature unchanged
    editPattern = String.join(newline,
                              "<ssurgeon-pattern-list>",
                              "  <ssurgeon-pattern>",
                              "    <uid>38</uid>",
                              "    <notes>Edit a node's morpho</notes>",
                              "    <semgrex>" + XMLUtils.escapeXML("{word:/antennae/}=word") + "</semgrex>",
                              "    <edit-list>EditNode -node word -updateMorphoFeatures a=zzz|e=f</edit-list>",
                              "  </ssurgeon-pattern>",
                              "</ssurgeon-pattern-list>");

    patterns = readFromString(editPattern);
    assertEquals(patterns.size(), 1);
    editSsurgeon = patterns.get(0);

    newSG = editSsurgeon.iterate(sg).first;
    assertEquals(vertex.get(CoreAnnotations.CoNLLUFeats.class).toString(), "a=zzz|c=d|e=f");
  }

  /**
   * A couple tests of setting the morpho features on a word using EditNode
   */
  @Test
  public void readXMLEditNodeMorpho() {
    String editPattern = String.join(newline,
                                     "<ssurgeon-pattern-list>",
                                     "  <ssurgeon-pattern>",
                                     "    <uid>38</uid>",
                                     "    <notes>Edit a node's morpho</notes>",
                                     "    <semgrex>" + XMLUtils.escapeXML("{word:/antennae/}=word") + "</semgrex>",
                                     "    <edit-list>EditNode -node word -morphofeatures foo=asdf</edit-list>",
                                     "  </ssurgeon-pattern>",
                                     "</ssurgeon-pattern-list>");

    List<SsurgeonPattern> patterns = readFromString(editPattern);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern editSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[has-2 nsubj> Jennifer-1 obj> [antennae-4 dep> green-3]]");
    IndexedWord vertex = sg.getNodeByIndexSafe(4);
    assertEquals(vertex.get(CoreAnnotations.CoNLLUFeats.class), null);
    assertEquals("antennae", vertex.value());
    SemanticGraph newSG = editSsurgeon.iterate(sg).first;
    IndexedWord newVertex = newSG.getNodeByIndexSafe(4);
    assertSame(vertex, newVertex);
    assertEquals(vertex.get(CoreAnnotations.CoNLLUFeats.class).toString(), "foo=asdf");

    editPattern = String.join(newline,
                              "<ssurgeon-pattern-list>",
                              "  <ssurgeon-pattern>",
                              "    <uid>38</uid>",
                              "    <notes>Edit a node's morpho</notes>",
                              "    <semgrex>" + XMLUtils.escapeXML("{word:/antennae/}=word") + "</semgrex>",
                              "    <edit-list>EditNode -node word -morphofeatures bar=zzzz</edit-list>",
                              "  </ssurgeon-pattern>",
                              "</ssurgeon-pattern-list>");

    patterns = readFromString(editPattern);
    assertEquals(patterns.size(), 1);
    editSsurgeon = patterns.get(0);

    newSG = editSsurgeon.iterate(newSG).first;
    assertEquals(vertex.get(CoreAnnotations.CoNLLUFeats.class).toString(), "bar=zzzz");

    editPattern = String.join(newline,
                              "<ssurgeon-pattern-list>",
                              "  <ssurgeon-pattern>",
                              "    <uid>38</uid>",
                              "    <notes>Edit a node's morpho</notes>",
                              "    <semgrex>" + XMLUtils.escapeXML("{word:/antennae/}=word") + "</semgrex>",
                              "    <edit-list>EditNode -node word -morphofeatures foo=asdf|bar=zzzz</edit-list>",
                              "  </ssurgeon-pattern>",
                              "</ssurgeon-pattern-list>");

    patterns = readFromString(editPattern);
    assertEquals(patterns.size(), 1);
    editSsurgeon = patterns.get(0);

    newSG = editSsurgeon.iterate(newSG).first;
    // eager test!  checking that the features are sorted
    assertEquals(vertex.get(CoreAnnotations.CoNLLUFeats.class).toString(), "bar=zzzz|foo=asdf");
    assertEquals(vertex.get(CoreAnnotations.CoNLLUFeats.class).size(), 2);
  }

  /**
   * Put MWT annotations on a couple nodes using EditNode
   */
  @Test
  public void readXMLEditNodeMWT() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Edit a node's MWT</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:/[iI]t/}=it . {word:/'s/}=s") + "</semgrex>",
                             "    <edit-list>EditNode -node it -is_mwt true  -is_first_mwt true  -mwt_text it's</edit-list>",
                             "    <edit-list>EditNode -node s  -is_mwt true  -is_first_mwt false -mwt_text it's</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(add);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern editSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[yours-4 nsubj> it-1 cop> 's-2 advmod> yours-3 punct> !-5]");

    // check the original values
    IndexedWord itVertex = sg.getNodeByIndexSafe(1);
    assertEquals(null, itVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertEquals(null, itVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals(null, itVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    IndexedWord sVertex = sg.getNodeByIndexSafe(2);
    assertEquals(null, sVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertEquals(null, sVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals(null, sVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));

    SemanticGraph newSG = editSsurgeon.iterate(sg).first;
    // the high level graph structure won't change
    SemanticGraph expected = SemanticGraph.valueOf("[yours-4 nsubj> it-1 cop> 's-2 advmod> yours-3 punct> !-5]");
    assertEquals(expected, newSG);

    // check the updates
    itVertex = newSG.getNodeByIndexSafe(1);
    assertTrue(itVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertTrue(itVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals("it's", itVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    sVertex = newSG.getNodeByIndexSafe(2);
    assertTrue(sVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertFalse(sVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals("it's", sVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
  }


  /** -graph says which graph an edit works on, and is written back out by toEditString */
  @Test
  public void parseGraphArg() {
    Set<String> knownEdges = new HashSet<>();
    SsurgeonEdit edit = Ssurgeon.parseEditLine("addEdge -gov a -dep b -reln obj -graph enhanced", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.singleton(SemgrexGraphName.ENHANCED), edit.requiredGraphs());
    assertTrue(edit.toEditString(), edit.toEditString().contains("-graph enhanced"));
    SsurgeonEdit reparsed = Ssurgeon.parseEditLine(edit.toEditString(), new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(edit.toEditString(), reparsed.toEditString());

    // the default is the basic graph, which is not written out
    edit = Ssurgeon.parseEditLine("addEdge -gov a -dep b -reln obj", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.emptySet(), edit.requiredGraphs());
    assertFalse(edit.toEditString().contains("-graph"));
    edit = Ssurgeon.parseEditLine("addEdge -gov a -dep b -reln obj -graph BASIC", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.emptySet(), edit.requiredGraphs());

    edit = Ssurgeon.parseEditLine("removeEdge -gov a -dep b -graph enhanced", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.singleton(SemgrexGraphName.ENHANCED), edit.requiredGraphs());
    edit = Ssurgeon.parseEditLine("killAllIncomingEdges -node a -graph enhanced", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.singleton(SemgrexGraphName.ENHANCED), edit.requiredGraphs());
    edit = Ssurgeon.parseEditLine("setPhraseHead -node a -node b -headIndex 0 -reln flat -graph enhanced", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.singleton(SemgrexGraphName.ENHANCED), edit.requiredGraphs());
    assertEquals(edit.toEditString(), Ssurgeon.parseEditLine(edit.toEditString(), new HashMap<>(), Language.UniversalEnglish, knownEdges).toEditString());

    // addDep puts its edge in every graph with the governor unless told otherwise,
    // and an explicit basic graph is written out, as it differs from the default
    edit = Ssurgeon.parseEditLine("addDep -gov a -reln det -word the -graph enhanced", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.singleton(SemgrexGraphName.ENHANCED), edit.requiredGraphs());
    assertEquals(edit.toEditString(), Ssurgeon.parseEditLine(edit.toEditString(), new HashMap<>(), Language.UniversalEnglish, knownEdges).toEditString());
    edit = Ssurgeon.parseEditLine("addDep -gov a -reln det -word the -graph basic", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.emptySet(), edit.requiredGraphs());
    assertTrue(edit.toEditString(), edit.toEditString().contains("-graph basic"));
    edit = Ssurgeon.parseEditLine("addDep -gov a -reln det -word the", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.emptySet(), edit.requiredGraphs());
    assertFalse(edit.toEditString().contains("-graph"));
    edit = Ssurgeon.parseEditLine("deleteLeaf -node a -graph enhanced", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.singleton(SemgrexGraphName.ENHANCED), edit.requiredGraphs());
    assertEquals(edit.toEditString(), Ssurgeon.parseEditLine(edit.toEditString(), new HashMap<>(), Language.UniversalEnglish, knownEdges).toEditString());
    edit = Ssurgeon.parseEditLine("deleteLeaf -node a", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.emptySet(), edit.requiredGraphs());
    assertFalse(edit.toEditString().contains("-graph"));
    edit = Ssurgeon.parseEditLine("killNonRooted -graph enhanced", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.singleton(SemgrexGraphName.ENHANCED), edit.requiredGraphs());
    assertEquals(edit.toEditString(), Ssurgeon.parseEditLine(edit.toEditString(), new HashMap<>(), Language.UniversalEnglish, knownEdges).toEditString());
    edit = Ssurgeon.parseEditLine("killNonRooted", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals("killNonRooted", edit.toEditString());
    // the edit string older versions wrote still reads
    assertEquals("killNonRooted", Ssurgeon.parseEditLine("killNonRooted\tkillNonRooted", new HashMap<>(), Language.UniversalEnglish, knownEdges).toEditString());
    Map<String, String> graphAttribute = new HashMap<>();
    graphAttribute.put("graph", "enhanced");
    assertEquals(Collections.singleton(SemgrexGraphName.ENHANCED), Ssurgeon.parseEditLine("killNonRooted", graphAttribute, Language.UniversalEnglish, knownEdges).requiredGraphs());
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("killNonRooted -node a", new HashMap<>(), Language.UniversalEnglish, knownEdges));

    // an XML attribute is the same as the flag
    Map<String, String> attributes = new HashMap<>();
    attributes.put("graph", "enhanced");
    edit = Ssurgeon.parseEditLine("addEdge -gov a -dep b -reln obj", attributes, Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.singleton(SemgrexGraphName.ENHANCED), edit.requiredGraphs());
  }

  /** setRoots takes its node names without flags, but -graph can be among them */
  @Test
  public void parseSetRootsGraph() {
    Set<String> knownEdges = new HashSet<>();
    SsurgeonEdit edit = Ssurgeon.parseEditLine("setRoots a -graph enhanced b", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.singleton(SemgrexGraphName.ENHANCED), edit.requiredGraphs());
    assertEquals(Arrays.asList("a", "b"), ((SetRoots) edit).newRootNames);
    SsurgeonEdit reparsed = Ssurgeon.parseEditLine(edit.toEditString(), new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(edit.toEditString(), reparsed.toEditString());

    edit = Ssurgeon.parseEditLine("setRoots a b", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.emptySet(), edit.requiredGraphs());
    assertEquals(Arrays.asList("a", "b"), ((SetRoots) edit).newRootNames);

    Map<String, String> attributes = new HashMap<>();
    attributes.put("graph", "enhanced");
    edit = Ssurgeon.parseEditLine("setRoots a", attributes, Language.UniversalEnglish, knownEdges);
    assertEquals(Collections.singleton(SemgrexGraphName.ENHANCED), edit.requiredGraphs());

    assertThrows(SsurgeonParseException.class, () ->
                 Ssurgeon.parseEditLine("setRoots a -graph", new HashMap<>(), Language.UniversalEnglish, knownEdges));
  }

  @Test
  public void parseGraphArgErrors() {
    assertThrows(SsurgeonParseException.class, () ->
                 Ssurgeon.parseEditLine("addEdge -gov a -dep b -reln obj -graph nonsense", new HashMap<>(), Language.UniversalEnglish, new HashSet<>()));
    // an edit which does not choose its graph does not take -graph
    assertThrows(SsurgeonParseException.class, () ->
                 Ssurgeon.parseEditLine("editNode -node a -lemma foo -graph enhanced", new HashMap<>(), Language.UniversalEnglish, new HashSet<>()));
  }

  /**
   * Reattaching an edge onto an arc which already has an edge with the same
   * relation keeps that edge, rather than adding a second one
   */
  @Test
  public void reattachOntoExistingEdge() {
    SemanticGraph sg = SemanticGraph.valueOf("[a-1 obj> c-3 dep> b-2]");
    GrammaticalRelation obj = GrammaticalRelation.valueOf(Language.UniversalEnglish, "obj");
    IndexedWord b = sg.getNodeByIndex(2);
    IndexedWord c = sg.getNodeByIndex(3);
    sg.addEdge(b, c, obj, 1.0, false);

    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:a}=a >obj=e {word:c} >dep {word:b}=b\nReattachNamedEdge -edge e -gov b", "UniversalEnglish").get(0);
    Pair<SemanticGraph, Boolean> result = pattern.iterate(sg);
    assertTrue(result.second);
    SemanticGraph edited = result.first;
    assertEquals(0, edited.getAllEdges(edited.getNodeByIndex(1), edited.getNodeByIndex(3)).size());
    assertEquals(1, edited.getAllEdges(edited.getNodeByIndex(2), edited.getNodeByIndex(3)).size());
  }

  /** The edge a named-edge edit gives its name to is the one in the graph */
  private static void assertNamedEdgeInGraph(SemanticGraph sg, SemgrexMatch match, String name) {
    SemanticGraphEdge named = match.getEdge(name);
    boolean found = false;
    for (SemanticGraphEdge edge : sg.getAllEdges(named.getSource(), named.getTarget())) {
      found = found || edge == named;
    }
    assertTrue("The edge named " + name + " is not the edge in the graph", found);
  }

  @Test
  public void relabelNamesTheEdgeInTheGraph() {
    SemanticGraph sg = SemanticGraph.valueOf("[ate-1 nsubj> Bill-2 obj> cake-3]");
    SemgrexMatcher matcher = SemgrexPattern.compile("{}=a >obj=e {}").matcher(sg);
    assertTrue(matcher.find());
    SemgrexMatch match = new SemgrexMatch(matcher);
    RelabelNamedEdge edit = new RelabelNamedEdge("e", GrammaticalRelation.valueOf(Language.UniversalEnglish, "iobj"));
    assertTrue(edit.evaluate(new SemgrexGraphs(sg), match));
    assertEquals("iobj", match.getEdge("e").getRelation().toString());
    assertNamedEdgeInGraph(sg, match, "e");
  }

  @Test
  public void reattachNamesTheEdgeInTheGraph() {
    SemanticGraph sg = SemanticGraph.valueOf("[ate-1 nsubj> Bill-2 obj> cake-3]");
    SemgrexMatcher matcher = SemgrexPattern.compile("{}=a >obj=e {} >nsubj {}=s").matcher(sg);
    assertTrue(matcher.find());
    SemgrexMatch match = new SemgrexMatch(matcher);
    ReattachNamedEdge edit = new ReattachNamedEdge("e", "s", null);
    assertTrue(edit.evaluate(new SemgrexGraphs(sg), match));
    assertEquals(2, match.getEdge("e").getSource().index());
    assertNamedEdgeInGraph(sg, match, "e");
  }

  /** RemoveNamedEdge only reports a change when there was an edge to remove */
  @Test
  public void removeNamedEdgeReportsRemoval() {
    SemanticGraph sg = SemanticGraph.valueOf("[ate-1 nsubj> Bill-2 obj> cake-3]");
    SemgrexMatcher matcher = SemgrexPattern.compile("{}=a >obj=e {}").matcher(sg);
    assertTrue(matcher.find());
    SemgrexMatch match = new SemgrexMatch(matcher);
    RemoveNamedEdge edit = new RemoveNamedEdge("e");
    assertTrue(edit.evaluate(new SemgrexGraphs(sg), match));
    assertFalse(edit.evaluate(new SemgrexGraphs(sg), match));
  }

  /**
   * CombineMWT says when it changed something, so that a caller such as
   * the SsurgeonPattern command line knows the sentence was edited
   */
  @Test
  public void combineMWTReportsChange() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:/[iI]t/}=it . {word:/'s/}=s\nCombineMWT -node it -node s", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[yours-4 nsubj> it-1 cop> 's-2 advmod> yours-3 punct> !-5]");

    Pair<SemanticGraph, Boolean> result = pattern.iterate(sg);
    assertTrue(result.second);
    assertEquals("it's", result.first.getNodeByIndexSafe(1).get(CoreAnnotations.MWTTokenTextAnnotation.class));

    // the MWT is already there, so a second pass changes nothing
    result = pattern.iterate(result.first);
    assertFalse(result.second);
  }

  /**
   * Two clitics in a row make one MWT with the word before them.
   * Otherwise each CombineMWT takes the middle word over from the
   * other, and iterate never stops
   */
  @Test
  public void combineMWTOverlapping() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{}=first . {word:/n't|'ve/}=second\nCombineMWT -node first -node second", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[gone-5 nsubj> I-1 aux> could-2 advmod> n't-3 aux> 've-4]");

    Pair<SemanticGraph, Boolean> result = pattern.iterate(sg);
    assertTrue(result.second);
    for (int index = 2; index <= 4; ++index) {
      IndexedWord word = result.first.getNodeByIndexSafe(index);
      assertEquals("couldn't've", word.get(CoreAnnotations.MWTTokenTextAnnotation.class));
      assertTrue(word.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
      assertEquals(index == 2, word.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    }
    assertNull(result.first.getNodeByIndexSafe(1).get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertNull(result.first.getNodeByIndexSafe(5).get(CoreAnnotations.IsMultiWordTokenAnnotation.class));

    result = pattern.iterate(result.first);
    assertFalse(result.second);
  }

  /**
   * Put MWT annotations on a couple nodes using CombineMWT
   */
  @Test
  public void readXMLCombineMWT() {
    // combine using the CombineMWT operation, using the default concatenation for the MWT text
    String mwt = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Edit a node's MWT</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:/[iI]t/}=it . {word:/'s/}=s") + "</semgrex>",
                             "    <edit-list>CombineMWT -node it -node s</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(mwt);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern editSsurgeon = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[yours-4 nsubj> it-1 cop> 's-2 advmod> yours-3 punct> !-5]");

    // check the original values
    IndexedWord itVertex = sg.getNodeByIndexSafe(1);
    assertEquals(null, itVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertEquals(null, itVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals(null, itVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    IndexedWord sVertex = sg.getNodeByIndexSafe(2);
    assertEquals(null, sVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertEquals(null, sVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals(null, sVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));

    SemanticGraph newSG = editSsurgeon.iterate(sg).first;
    // the high level graph structure won't change
    SemanticGraph expected = SemanticGraph.valueOf("[yours-4 nsubj> it-1 cop> 's-2 advmod> yours-3 punct> !-5]");
    assertEquals(expected, newSG);

    // check the updates
    itVertex = newSG.getNodeByIndexSafe(1);
    assertTrue(itVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertTrue(itVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals("it's", itVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    sVertex = newSG.getNodeByIndexSafe(2);
    assertTrue(sVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertFalse(sVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals("it's", sVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    for (int i = 3; i <= 5; ++i) {
      IndexedWord vertex = newSG.getNodeByIndexSafe(i);
      assertNull(vertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
      assertNull(vertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
      assertNull(vertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    }


    // This time, we use a custom -word
    mwt = String.join(newline,
                      "<ssurgeon-pattern-list>",
                      "  <ssurgeon-pattern>",
                      "    <uid>38</uid>",
                      "    <notes>Edit a node's MWT</notes>",
                      "    <semgrex>" + XMLUtils.escapeXML("{word:/[iI]t/}=it . {word:/'s/}=s") + "</semgrex>",
                      "    <edit-list>CombineMWT -node it -node s -word foo</edit-list>",
                      "  </ssurgeon-pattern>",
                      "</ssurgeon-pattern-list>");
    patterns = readFromString(mwt);
    assertEquals(patterns.size(), 1);
    editSsurgeon = patterns.get(0);

    sg = SemanticGraph.valueOf("[yours-4 nsubj> it-1 cop> 's-2 advmod> yours-3 punct> !-5]");

    // check the original values
    itVertex = sg.getNodeByIndexSafe(1);
    assertEquals(null, itVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertEquals(null, itVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals(null, itVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    sVertex = sg.getNodeByIndexSafe(2);
    assertEquals(null, sVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertEquals(null, sVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals(null, sVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));

    newSG = editSsurgeon.iterate(sg).first;
    // the high level graph structure won't change
    expected = SemanticGraph.valueOf("[yours-4 nsubj> it-1 cop> 's-2 advmod> yours-3 punct> !-5]");
    assertEquals(expected, newSG);

    // check the updates
    itVertex = newSG.getNodeByIndexSafe(1);
    assertTrue(itVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertTrue(itVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals("foo", itVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    sVertex = newSG.getNodeByIndexSafe(2);
    assertTrue(sVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertFalse(sVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals("foo", sVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    for (int i = 3; i <= 5; ++i) {
      IndexedWord vertex = newSG.getNodeByIndexSafe(i);
      assertNull(vertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
      assertNull(vertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
      assertNull(vertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    }


    // This time, we put tags on the words... check that a bug in the
    // initial implementation is fixed
    mwt = String.join(newline,
                      "<ssurgeon-pattern-list>",
                      "  <ssurgeon-pattern>",
                      "    <uid>38</uid>",
                      "    <notes>Edit a node's MWT</notes>",
                      "    <semgrex>" + XMLUtils.escapeXML("{word:/[iI]t/}=it . {word:/'s/}=s") + "</semgrex>",
                      "    <edit-list>CombineMWT -node it -node s</edit-list>",
                      "  </ssurgeon-pattern>",
                      "</ssurgeon-pattern-list>");
    patterns = readFromString(mwt);
    assertEquals(patterns.size(), 1);
    editSsurgeon = patterns.get(0);

    sg = SemanticGraph.valueOf("[yours-4 nsubj> it/PRP-1 cop> 's/VBZ-2 advmod> yours-3 punct> !-5]");

    // check the original values
    itVertex = sg.getNodeByIndexSafe(1);
    assertEquals(null, itVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertEquals(null, itVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals(null, itVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    sVertex = sg.getNodeByIndexSafe(2);
    assertEquals(null, sVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertEquals(null, sVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals(null, sVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));

    newSG = editSsurgeon.iterate(sg).first;
    // the high level graph structure won't change
    expected = SemanticGraph.valueOf("[yours-4 nsubj> it-1 cop> 's-2 advmod> yours-3 punct> !-5]");
    assertEquals(expected, newSG);

    // check the updates
    itVertex = newSG.getNodeByIndexSafe(1);
    assertTrue(itVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertTrue(itVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals("it's", itVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    sVertex = newSG.getNodeByIndexSafe(2);
    assertTrue(sVertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
    assertFalse(sVertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
    assertEquals("it's", sVertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    for (int i = 3; i <= 5; ++i) {
      IndexedWord vertex = newSG.getNodeByIndexSafe(i);
      assertNull(vertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class));
      assertNull(vertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class));
      assertNull(vertex.get(CoreAnnotations.MWTTokenTextAnnotation.class));
    }
  }


  /**
   * Test that we don't allow changing a word index, for example, in EditNode or AddDep
   */
  @Test
  public void forbidIllegalAttributes() {
    // use "dep" as the dependency so as to be language-agnostic in this test
    String add = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Edit a node</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:green}=blue") + "</semgrex>",
                             "    <edit-list>EditNode -node blue -idx 5</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    try {
      List<SsurgeonPattern> patterns = readFromString(add);
      throw new AssertionError("Expected a parse exception!");
    } catch(SsurgeonParseException e) {
      // yay
    }
    add = String.join(newline,
                      "<ssurgeon-pattern-list>",
                      "  <ssurgeon-pattern>",
                      "    <uid>38</uid>",
                      "    <notes>Edit a node</notes>",
                      "    <semgrex>" + XMLUtils.escapeXML("{word:green}=blue") + "</semgrex>",
                      "    <edit-list>addDep -gov antennae -reln dep -headidx blue -idx 5</edit-list>",
                      "  </ssurgeon-pattern>",
                      "</ssurgeon-pattern-list>");
    try {
      List<SsurgeonPattern> patterns = readFromString(add);
      throw new AssertionError("Expected a parse exception!");
    } catch(SsurgeonParseException e) {
      // yay
    }
  }

  /**
   * Test that trying to reattach an unknown edge throws an exception
   */
  @Test
  public void readXMLRettachEdgeUnknown() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This is a simple test of RettachNamedEdge</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 >obj=foo {}=a2") + "</semgrex>",
                             "    <edit-list>reattachNamedEdge -edge zzz -gov a1</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    try {
      List<SsurgeonPattern> patterns = readFromString(doc);
      throw new AssertionError("Expected a failure because of unknown edges");
    } catch (SsurgeonParseException e) {
      // yay
    }
  }

  /**
   * Test that trying to reattach an unknown edge throws an exception
   */
  @Test
  public void readXMLRettachEdgeUnknownAdded() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This is a simple test of RettachNamedEdge</notes>",
                             // note the need for '!<det {}=a2' to avoid a bomb
                             "    <semgrex>" + XMLUtils.escapeXML("{}=a1 >obj=foo {}=a2 !<det {}=a2") + "</semgrex>",
                             "    <edit-list>addEdge -edge zzz -gov a1 -dep a2 -reln det</edit-list>",
                             "    <edit-list>reattachNamedEdge -edge zzz -dep a1 -gov a2</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    // The AddEdge edit should add zzz to the list of known edges
    // Therefore, the unknown edge error won't happen
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    // this operation will first add an edge, then flip the nodes it points to
    // we can test the result by checking the edges returned
    SemanticGraph sg = SemanticGraph.valueOf("[FOO-1 obj> BAR-2]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    IndexedWord FOO = newSg.getNodeByIndex(1);
    IndexedWord BAR = newSg.getNodeByIndex(2);
    assertEquals(newSg.outDegree(FOO), 1);
    assertEquals(newSg.outDegree(BAR), 1);
    assertEquals("obj", newSg.getAllEdges(FOO, BAR).get(0).getRelation().toString());
    assertEquals("det", newSg.getAllEdges(BAR, FOO).get(0).getRelation().toString());
  }

  /**
   * Test a two step process to reattach an edge elsewhere
   *<br>
   * Uses a real example from UD_English-Pronouns
   */
  @Test
  public void readXMLTwoStepReattach() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This tests the two step process of reattaching an edge</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:/[.]/}=punct <punct=bad {}=parent << {$}=root : {}=parent << {}=root") + "</semgrex>",
                             "    <edit-list>removeNamedEdge -edge bad</edit-list>",
                             "    <edit-list>addEdge -gov root -dep punct -reln punct</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    // check a simple case of relabeling
    SemanticGraph sg = SemanticGraph.valueOf("[easy-3 nsubj> Hers-1 cop> is-2 csubj> [clean-5 mark> to-4 punct> .-6]]");
    SemanticGraph expected = SemanticGraph.valueOf("[easy-3 nsubj> Hers-1 cop> is-2 punct> .-6 csubj> [clean-5 mark> to-4]]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);
  }

  /**
   * Test reattachNamedEdge, which is a one step version of reattaching where an edge goes
   *<br>
   * Uses a real example from UD_English-Pronouns
   */
  @Test
  public void readXMLOneStepReattach() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>This tests the two step process of reattaching an edge</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:/[.]/}=punct <punct=bad {}=parent << {$}=root : {}=parent << {}=root") + "</semgrex>",
                             "    <edit-list>reattachNamedEdge -edge bad -gov root</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    // check a simple case of relabeling
    SemanticGraph sg = SemanticGraph.valueOf("[easy-3 nsubj> Hers-1 cop> is-2 csubj> [clean-5 mark> to-4 punct> .-6]]");
    SemanticGraph expected = SemanticGraph.valueOf("[easy-3 nsubj> Hers-1 cop> is-2 punct> .-6 csubj> [clean-5 mark> to-4]]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);

    // this tests -gov and -dep both set
    doc = String.join(newline,
                      "<ssurgeon-pattern-list>",
                      "  <ssurgeon-pattern>",
                      "    <uid>38</uid>",
                      "    <notes>This tests the two step process of reattaching an edge</notes>",
                      "    <language>UniversalEnglish</language>",
                      "    <semgrex>" + XMLUtils.escapeXML("{word:/[.]/}=punct <punct=bad {}=parent << {$}=root : {}=parent << {}=root") + "</semgrex>",
                      "    <edit-list>reattachNamedEdge -edge bad -gov root -dep punct</edit-list>",
                      "  </ssurgeon-pattern>",
                      "</ssurgeon-pattern-list>");
    patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    pattern = patterns.get(0);

    // check a simple case of relabeling, this time with the (unnecessary) -dep specifier as well
    sg = SemanticGraph.valueOf("[easy-3 nsubj> Hers-1 cop> is-2 csubj> [clean-5 mark> to-4 punct> .-6]]");
    expected = SemanticGraph.valueOf("[easy-3 nsubj> Hers-1 cop> is-2 punct> .-6 csubj> [clean-5 mark> to-4]]");
    newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);

    // this tests -dep set by itself (although the operation itself is nonsense)
    doc = String.join(newline,
                      "<ssurgeon-pattern-list>",
                      "  <ssurgeon-pattern>",
                      "    <uid>38</uid>",
                      "    <notes>This tests the two step process of reattaching an edge</notes>",
                      "    <language>UniversalEnglish</language>",
                      "    <semgrex>" + XMLUtils.escapeXML("{$}=root >csubj=foo ({word:clean}=n1 >mark=bar {}=n2)") + "</semgrex>",
                      "    <edit-list>reattachNamedEdge -edge foo -dep n2</edit-list>",
                      "    <edit-list>reattachNamedEdge -edge bar -gov n2 -dep n1</edit-list>",
                      "  </ssurgeon-pattern>",
                      "</ssurgeon-pattern-list>");
    patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    pattern = patterns.get(0);

    // do some random rearranging to force a test of reattachNamedEdge with -dep set
    sg = SemanticGraph.valueOf("[easy-3 nsubj> Hers-1 cop> is-2 csubj> [clean-5 mark> to-4 punct> .-6]]");
    expected = SemanticGraph.valueOf("[easy-3 nsubj> Hers-1 cop> is-2 csubj> [to-4 mark> [clean-5 punct> .-6]]]");
    newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);
  }


  /**
   * Test deleteLeaf, which removes an unwanted leaf and its edges, then renumbers everything
   *<br>
   * Uses a real example from UD_Portuguese-GSD
   */
  @Test
  public void readXMLDeleteLeaf() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Test deleting a leaf (only if it's a leaf)</notes>",
                             "    <language>UniversalEnglish</language>",
                             // the real life example used POS tags to make sure "verb" and "clitic" are the right pieces
                             "    <semgrex>" + XMLUtils.escapeXML("{}=verb . ({word:/-/}=dash . {word:se}=clitic)") + "</semgrex>",
                             "    <edit-list>combineMWT -node verb -node dash -node clitic</edit-list>",
                             "    <edit-list>deleteLeaf -node dash</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    // the dash should be removed and all words with an index after the dash should have that index decremented
    SemanticGraph sg =       SemanticGraph.valueOf("[nobre-6 nmod> [decreto-9 case> com-7 det> o-8] cop> fez-3 punct> --4 expl:pv> [se-5 advmod> [Assim punct> ,-2]]]");
    SemanticGraph expected = SemanticGraph.valueOf("[nobre-5 nmod> [decreto-8 case> com-6 det> o-7] cop> fez-3 expl:pv> [se-4 advmod> [Assim punct> ,-2]]]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);

    // here, the dash isn't a leaf any more, so it shouldn't be deleted
    sg =       SemanticGraph.valueOf("[nobre-6 nmod> [decreto-9 case> com-7 det> o-8] cop> fez-3 punct> [--4 expl:pv> [se-5 advmod> [Assim punct> ,-2]]]]");
    expected = SemanticGraph.valueOf("[nobre-6 nmod> [decreto-9 case> com-7 det> o-8] cop> fez-3 punct> [--4 expl:pv> [se-5 advmod> [Assim punct> ,-2]]]]");
    newSg = pattern.iterate(sg).first;
    assertEquals(newSg, expected);
  }

  /** The last word of a sentence is its only root, so it is not deleted */
  @Test
  public void deleteLeafKeepsLastWord() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:ok}=o\ndeleteLeaf -node o", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[ok-1]");
    Pair<SemanticGraph, Boolean> result = pattern.iterate(sg);
    assertFalse(result.second);
    assertEquals(1, result.first.size());
  }

  /** A root which is not the only root can be deleted, and stops being a root */
  @Test
  public void deleteLeafRoot() {
    SemanticGraph sg = SemanticGraph.valueOf("[ok-1]");
    IndexedWord ok = sg.getNodeByIndex(1);
    IndexedWord yes = new IndexedWord(new CoreLabel(ok.backingLabel()));
    yes.setWord("yes");
    yes.setValue("yes");
    yes.setIndex(2);
    sg.addVertex(yes);
    Set<IndexedWord> roots = new HashSet<>(sg.getRoots());
    roots.add(yes);
    sg.setRoots(roots);

    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:ok}=o\ndeleteLeaf -node o", "UniversalEnglish").get(0);
    SemanticGraph edited = pattern.iterate(sg).first;
    assertEquals(1, edited.size());
    assertEquals(1, edited.getRoots().size());
    IndexedWord root = edited.getFirstRoot();
    assertEquals("yes", root.word());
    assertTrue(edited.containsVertex(root));
    assertEquals(1, root.index());
  }

  @Test
  public void readXMLSetPhraseHead() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Test resetting a phrase's internal and external links</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:John}=n1 . {word:Bauer}=n2") + "</semgrex>",
                             "    <edit-list>SetPhraseHead -node n1 -node n2 -headIndex 0 -reln flat</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    // test where the new phrase is not the root
    SemanticGraph sg = SemanticGraph.valueOf("[works-4 obl> [Stanford-6 case> at-5] nsubj> [Bauer-3 flat> John-2 nmod> Earl-1]]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[works-4 obl> [Stanford-6 case> at-5] nsubj> [John-2 flat> Bauer-3 nmod> Earl-1]]");
    assertEquals(newSg, expected);

    // test where the new phrase IS the root
    sg = SemanticGraph.valueOf("[Bauer-5 flat> John-4 cop> is-3 nsubj> [programmer-2 det> The-1]]");
    newSg = pattern.iterate(sg).first;
    expected = SemanticGraph.valueOf("[John-4 flat> Bauer-5 cop> is-3 nsubj> [programmer-2 det> The-1]]");
    assertEquals(newSg, expected);
  }

  /** The head of a phrase can be any of its words, not just the first */
  @Test
  public void setPhraseHeadSecondWord() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:John}=n1 . {word:Bauer}=n2\nsetPhraseHead -node n1 -node n2 -headIndex 1 -reln flat", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[works-4 obl> [Stanford-6 case> at-5] nsubj> [John-2 flat> Bauer-3 nmod> Earl-1]]");
    Pair<SemanticGraph, Boolean> result = pattern.iterate(sg);
    assertTrue(result.second);
    SemanticGraph expected = SemanticGraph.valueOf("[works-4 obl> [Stanford-6 case> at-5] nsubj> [Bauer-3 flat> John-2 nmod> Earl-1]]");
    assertEquals(expected, result.first);
  }

  /** Every other word of a longer phrase is attached to the new head */
  @Test
  public void setPhraseHeadThreeWords() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:John}=a . ({word:Q}=b . {word:Public}=c)\nsetPhraseHead -node a -node b -node c -headIndex 0 -reln flat", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[lives-4 nsubj> [Public-3 flat> John-1 flat> Q-2]]");
    Pair<SemanticGraph, Boolean> result = pattern.iterate(sg);
    assertTrue(result.second);
    SemanticGraph expected = SemanticGraph.valueOf("[lives-4 nsubj> [John-1 flat> Q-2 flat> Public-3]]");
    assertEquals(expected, result.first);
  }

  /** A phrase which already has the requested head is left alone, and reported as unchanged */
  @Test
  public void setPhraseHeadUnchanged() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:John}=n1 . {word:Bauer}=n2\nsetPhraseHead -node n1 -node n2 -headIndex 0 -reln flat", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[works-3 nsubj> [John-1 flat> Bauer-2]]");
    Pair<SemanticGraph, Boolean> result = pattern.iterate(sg);
    assertFalse(result.second);
    assertEquals(SemanticGraph.valueOf("[works-3 nsubj> [John-1 flat> Bauer-2]]"), result.first);
  }

  /** Words with separate heads outside of them are not a phrase, and are not rearranged */
  @Test
  public void setPhraseHeadNotAPhrase() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:John}=n1 . {word:Bauer}=n2\nsetPhraseHead -node n1 -node n2 -headIndex 0 -reln flat", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[met-3 nsubj> John-1 obj> Bauer-2]");
    Pair<SemanticGraph, Boolean> result = pattern.iterate(sg);
    assertFalse(result.second);
    assertEquals(SemanticGraph.valueOf("[met-3 nsubj> John-1 obj> Bauer-2]"), result.first);
  }

  @Test
  public void parseSetPhraseHead() {
    Set<String> knownEdges = new HashSet<>();
    SsurgeonEdit edit = Ssurgeon.parseEditLine("setPhraseHead -node a -node b -headIndex 1 -reln flat -weight 0.5", new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertTrue(edit.toEditString(), edit.toEditString().contains("-weight 0.5"));
    SsurgeonEdit reparsed = Ssurgeon.parseEditLine(edit.toEditString(), new HashMap<>(), Language.UniversalEnglish, knownEdges);
    assertEquals(edit.toEditString(), reparsed.toEditString());

    // no -headIndex, a -headIndex past the end of the phrase, and no -reln
    assertThrows(SsurgeonParseException.class, () ->
                 Ssurgeon.parseEditLine("setPhraseHead -node a -node b -reln flat", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    assertThrows(SsurgeonParseException.class, () ->
                 Ssurgeon.parseEditLine("setPhraseHead -node a -node b -headIndex 2 -reln flat", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    assertThrows(SsurgeonParseException.class, () ->
                 Ssurgeon.parseEditLine("setPhraseHead -node a -node b -headIndex 0", new HashMap<>(), Language.UniversalEnglish, knownEdges));
  }

  /**
   * addDep -name makes the word, with its index and its edge, and names it
   * for the edits after it.  An optional node of the same name stops it
   * once the word is there.
   */
  @Test
  public void addDepNameThenAddEdge() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:ate}=a >nsubj {}=s ?>advmod {word:fast}=new\naddDep -gov a -reln advmod -word fast -lemma fast -pos RB -name new\naddEdge -gov new -dep s -reln dep", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[ate-2 nsubj> Bill-1]");
    SemanticGraph result = pattern.iterate(sg).first;
    assertEquals(3, result.size());
    IndexedWord ate = result.getNodeByIndex(2);
    IndexedWord fast = result.getNodeByIndex(3);
    assertEquals("fast", fast.word());
    assertEquals("RB", fast.tag());
    assertEquals("advmod", result.getEdge(ate, fast).getRelation().toString());
    assertEquals("dep", result.getEdge(fast, result.getNodeByIndex(1)).getRelation().toString());
  }

  /**
   * Test splitWord, which should split a word into pieces based on regex matches, with the head at position 0
   */
  @Test
  public void readXMLSplitTwoWords() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Test splitting a word into two pieces with the head at the start</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:/foobar/}=split") + "</semgrex>",
                             "    <edit-list>splitWord -node split -regex ^(foo)bar$ -regex ^foo(bar)$ -reln dep -headIndex 0</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[example-3 det> the-1 amod> foobar-2]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[example-4 det> the-1 amod> [foo-2 dep> bar-3]]");
    assertEquals(newSg, expected);
  }

  /**
   * Test a splitWord which will split words based on exact pieces
   */
  @Test
  public void readXMLSplitTwoWordsExact() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Test splitting a word into two pieces with the head at the start</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:/foobar/}=split") + "</semgrex>",
                             "    <edit-list>splitWord -node split -exact foo -exact bar -reln dep -headIndex 0</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[example-3 det> the-1 amod> foobar-2]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[example-4 det> the-1 amod> [foo-2 dep> bar-3]]");
    assertEquals(newSg, expected);
  }

  /**
   * Test splitWord, which should split a word into pieces based on regex matches, with the head at position 1
   */
  @Test
  public void readXMLSplitTwoWordsAfter() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Test splitting a word into two pieces with the head at the start</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:/foobar/}=split") + "</semgrex>",
                             "    <edit-list>splitWord -node split -regex ^(foo)bar$ -regex ^foo(bar)$ -reln dep -headIndex 1</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[example-3 det> the-1 amod> foobar-2]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[example-4 det> the-1 amod> [bar-3 dep> foo-2]]");
    assertEquals(newSg, expected);
  }

  /**
   * Test splitWord, which should split a word into pieces based on regex matches, with the head at position 1
   */
  @Test
  public void readXMLSplitTwoWordsNamed() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Test splitting a word into two pieces with the head at the start</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:/foobar/}=split") + "</semgrex>",
                             "    <edit-list>splitWord -node split -regex ^(foo)bar$ -regex ^foo(bar)$ -reln dep -headIndex 1 -name 0=asdf</edit-list>",
                             "    <edit-list>editNode -node asdf -pos ADJ</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[example-3 det> the-1 amod> foobar-2]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[example-4 det> the-1 amod> [bar-3 dep> foo-2]]");
    assertEquals(newSg, expected);

    boolean found = false;
    for (IndexedWord word : newSg.vertexSet()) {
      if (word.index() == 2) {
        assertEquals("ADJ", word.get(CoreAnnotations.PartOfSpeechAnnotation.class));
        found = true;
      } else {
        assertEquals(null, word.get(CoreAnnotations.PartOfSpeechAnnotation.class));
      }
    }
    assertTrue(found);
  }

  /**
   * Test splitWord, which should split a word into pieces based on regex matches, with the head at position 1
   */
  @Test
  public void readXMLReindexGraph() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Reindex all nodes to have a base index of 1</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{$}") + "</semgrex>",
                             "    <edit-list>reindexGraph</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[example-5 det> the-2 amod> foobar-4]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[example-3 det> the-1 amod> foobar-2]");

    Map<String, Integer> expectedIndices = new HashMap<String, Integer>() {{
        put("example", 3);
        put("the", 1);
        put("foobar", 2);
      }};
    // iterate & assert the indices separately so that if something goes wrong,
    // it is clear what the error is
    // the indices are supposed to be remapped to be 1, 2, 3
    for (IndexedWord vertex : newSg.vertexSet()) {
      assertTrue(expectedIndices.containsKey(vertex.word()));
      int index = vertex.index();
      int expectedIndex = expectedIndices.get(vertex.word());
      assertEquals(index, expectedIndex);
    }

    assertEquals(newSg, expected);
  }

  /**
   * A copy of a word shares its index, and its label, with the word, so
   * the two are renumbered together, and the graph can still find both
   */
  @Test
  public void reindexGraphWithCopy() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{$}\nreindexGraph", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[example-5 det> the-2 amod> foobar-4]", Language.UniversalEnglish);
    IndexedWord foobar = sg.getNodeByIndex(4);
    IndexedWord copy = new IndexedWord(foobar.backingLabel());
    copy.setCopyCount(1);
    sg.addEdge(sg.getNodeByIndex(5), copy, GrammaticalRelation.valueOf(Language.UniversalEnglish, "dep"), 1.0, false);

    SemanticGraph newSg = pattern.iterate(sg).first;
    assertEquals(4, newSg.size());
    IndexedWord newFoobar = null;
    IndexedWord newCopy = null;
    for (IndexedWord vertex : newSg.vertexSet()) {
      // every node is where the graph's maps expect it
      assertTrue(newSg.containsVertex(vertex));
      if (vertex.word().equals("foobar")) {
        if (vertex.copyCount() == 0) {
          newFoobar = vertex;
        } else {
          newCopy = vertex;
        }
      }
    }
    assertEquals(2, newFoobar.index());
    assertEquals(2, newCopy.index());
    assertEquals(1, newCopy.copyCount());
    IndexedWord example = newSg.getFirstRoot();
    assertEquals(3, example.index());
    assertEquals("amod", newSg.getEdge(example, newFoobar).getRelation().toString());
    assertEquals("dep", newSg.getEdge(example, newCopy).getRelation().toString());
  }

  /**
   * Test splitWord, which should split a word into pieces based on regex matches, with three pieces
   */
  @Test
  public void readXMLSplitThreeWords() {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <ssurgeon-pattern>",
                             "    <uid>38</uid>",
                             "    <notes>Test splitting a word into two pieces with the head at the start</notes>",
                             "    <language>UniversalEnglish</language>",
                             "    <semgrex>" + XMLUtils.escapeXML("{word:/foobarbaz/}=split") + "</semgrex>",
                             "    <edit-list>splitWord -node split -regex ^(foo)barbaz$ -regex ^foo(bar)baz$ -regex ^foobar(baz)$ -reln dep -headIndex 1</edit-list>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    List<SsurgeonPattern> patterns = readFromString(doc);
    assertEquals(patterns.size(), 1);
    SsurgeonPattern pattern = patterns.get(0);

    SemanticGraph sg = SemanticGraph.valueOf("[example-3 det> the-1 amod> foobarbaz-2]");
    SemanticGraph newSg = pattern.iterate(sg).first;
    SemanticGraph expected = SemanticGraph.valueOf("[example-5 det> the-1 amod> [bar-3 dep> foo-2 dep>baz-4]]");
    assertEquals(newSg, expected);
  }

  /**
   * Simple test of an Ssurgeon edit script.  This instances a simple semantic graph,
   * a semgrex pattern, and then the resulting actions over the named nodes in the
   * semgrex match.
   */
  @Test
  public void simpleTest() {
    SemanticGraph sg = SemanticGraph.valueOf("[mixed/VBN nsubj>[Joe/NNP appos>[bartender/NN det>the/DT]]  obj>[drink/NN det>a/DT]]");
    SemgrexPattern semgrexPattern = SemgrexPattern.compile("{}=a1 >appos=e1 {}=a2 <nsubj=e2 {}=a3");
    SsurgeonPattern pattern = new SsurgeonPattern(semgrexPattern);

    System.out.println("Start = "+sg.toCompactString());

    // Find and snip the appos and root to nsubj links
    SsurgeonEdit apposSnip = new RemoveNamedEdge("e1");
    pattern.addEdit(apposSnip);

    SsurgeonEdit nsubjSnip = new RemoveNamedEdge("e2");
    pattern.addEdit(nsubjSnip);

    // Attach Joe to be the nsubj of bartender
    SsurgeonEdit reattachSubj = new AddEdge("a2", "a1", EnglishGrammaticalRelations.NOMINAL_SUBJECT);
    pattern.addEdit(reattachSubj);

    // Attach copula
    Map<String, String> attributes = new HashMap<>();
    attributes.put("word", "is");
    attributes.put("lemma", "is");
    attributes.put("current", "is");
    attributes.put("pos", "VBN");
    SsurgeonEdit addCopula = new AddDep("a2", EnglishGrammaticalRelations.COPULA, attributes, null, 0.0, null, null);
    pattern.addEdit(addCopula);

    // Keep only the piece with bartender, which is cut off from the old root
    pattern.addEdit(new SetRoots(Collections.singletonList("a2")));
    pattern.addEdit(new KillNonRootedNodes());

    // Process and output modified
    Collection<SemanticGraph> newSgs = pattern.execute(sg);
    for (SemanticGraph newSg : newSgs)
      System.out.println("Modified = "+newSg.toCompactString());
    String firstGraphString = newSgs.iterator().next().toCompactString().trim();
    assertEquals("[bartender nsubj>Joe det>the cop>is]", firstGraphString);
  }

  /** A pattern written out by writeToString reads back with the same edits and language */
  @Test
  public void writeAndReadPattern() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:dog}=noun !> {word:the}\naddDep -gov noun -reln det -word the -position -noun\neditNode -node noun -lemma dog", "UniversalEnglish").get(0);
    String xml = Ssurgeon.writeToString(pattern);
    List<SsurgeonPattern> read = Ssurgeon.inst().readFromString(xml);
    assertEquals(1, read.size());
    SsurgeonPattern copy = read.get(0);
    assertEquals(Language.UniversalEnglish, copy.getLanguage());
    assertEquals(pattern.getEditScript().size(), copy.getEditScript().size());
    for (int i = 0; i < pattern.getEditScript().size(); ++i) {
      assertEquals(pattern.getEditScript().get(i).toEditString(), copy.getEditScript().get(i).toEditString());
    }

    // the copy edits a graph just as the original does
    SemanticGraph expected = pattern.iterate(SemanticGraph.valueOf("[chased-2 nsubj> dog-1]", Language.UniversalEnglish)).first;
    SemanticGraph edited = copy.iterate(SemanticGraph.valueOf("[chased-2 nsubj> dog-1]", Language.UniversalEnglish)).first;
    assertEquals(expected, edited);
    assertEquals("dog", edited.getNodeByIndex(2).lemma());
    assertNull(copy.getSemgrexGraph());
  }

  /**
   * The graph a pattern was derived from is written out and read back, with
   * its tags, though its words are numbered afresh
   */
  @Test
  public void writeAndReadSemgrexGraph() {
    SemanticGraph source = SemanticGraph.valueOf("[chased/VBD-2 nsubj> dog/NN-1 obj> [cat/NN-4 det> the/DT-3]]", Language.UniversalEnglish);
    SsurgeonPattern pattern = new SsurgeonPattern("source", SemgrexPattern.compile("{word:dog}=noun"), source);
    String xml = Ssurgeon.writeToString(pattern);
    assertTrue(xml, xml.contains("<" + SsurgeonPattern.SEMGREX_GRAPH_ELEM_TAG + ">"));
    SsurgeonPattern copy = Ssurgeon.inst().readFromString(xml).get(0);
    assertNotNull(copy.getSemgrexGraph());
    assertEquals(source.toCompactString(true), copy.getSemgrexGraph().toCompactString(true));
    assertEquals("[chased/VBD nsubj>dog/NN obj>[cat/NN det>the/DT]]", copy.getSemgrexGraph().toCompactString(true));
  }

  /**
   * Test that a couple fields used in Ssurgeon don't conflict with annotation keys in AnnotationLookup
   */
  @Test
  public void annotationNamesTest() {
    assertNull(AnnotationLookup.toCoreKey(Ssurgeon.REMOVE));
    assertNull(AnnotationLookup.toCoreKey(Ssurgeon.UPDATE_MORPHO_FEATURES));
    assertNull(AnnotationLookup.toCoreKey(Ssurgeon.UPDATE_MORPHO_FEATURES_LOWER));
  }

  /** "Juan estudió", with the verb's lemma estudir, which should be estudiar */
  private static SemanticGraph estudirGraph() {
    SemanticGraph sg = SemanticGraph.valueOf("[estudió-2 nsubj> Juan-1]", Language.UniversalEnglish);
    sg.getNodeByIndex(2).setLemma("estudir");
    sg.getNodeByIndex(2).set(CoreAnnotations.CoarseTagAnnotation.class, "VERB");
    return sg;
  }

  /**
   * A value can use a regex group the pattern captured: estud from estudir,
   * which becomes estudiar.  Once the lemma is fixed, the pattern no
   * longer matches, so iterate stops
   */
  @Test
  public void editNodeVariable() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{cpos:VERB;lemma:/(.*)ir/#1%stem}=verb\neditNode -node verb -lemma ${stem}iar", "UniversalEnglish").get(0);
    Pair<SemanticGraph, Boolean> result = pattern.iterate(estudirGraph());
    assertTrue(result.second);
    assertEquals("estudiar", result.first.getNodeByIndex(2).lemma());

    String edit = pattern.getEditScript().get(0).toEditString();
    assertTrue(edit, edit.contains("${stem}iar"));
    assertEquals(edit, Ssurgeon.parseEditLine(edit, new HashMap<>(), Language.UniversalEnglish, new HashSet<>()).toEditString());
  }

  /** An edit which needs a variable the match has not got edits nothing, not even its other attributes */
  @Test
  public void editNodeUnsetVariable() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{cpos:VERB}=verb\neditNode -node verb -lemma ${stem}ar -cpos AUX", "UniversalEnglish").get(0);
    Pair<SemanticGraph, Boolean> result = pattern.iterate(estudirGraph());
    assertFalse(result.second);
    assertEquals("estudir", result.first.getNodeByIndex(2).lemma());
    assertEquals("VERB", result.first.getNodeByIndex(2).get(CoreAnnotations.CoarseTagAnnotation.class));
  }

  /** $$ is a literal $, so $${x} is the text ${x}, and any other $ is literal too */
  @Test
  public void editNodeDollar() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:Juan}=n\neditNode -node n -word US$$ -lemma $${x} -pos $", "UniversalEnglish").get(0);
    SemanticGraph edited = pattern.iterate(estudirGraph()).first;
    IndexedWord juan = edited.getNodeByIndex(1);
    assertEquals("US$", juan.word());
    assertEquals("${x}", juan.lemma());
    assertEquals("$", juan.tag());

    String edit = pattern.getEditScript().get(0).toEditString();
    assertEquals(edit, Ssurgeon.parseEditLine(edit, new HashMap<>(), Language.UniversalEnglish, new HashSet<>()).toEditString());
  }

  /** A malformed variable, or a variable for an attribute which cannot be set, is an error when the edit is read */
  @Test
  public void variableParseErrors() {
    Set<String> knownEdges = new HashSet<>();
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("editNode -node n -lemma ${stem", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("editNode -node n -lemma ${}", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("editNode -node n -zzzzzz ${stem}", new HashMap<>(), Language.UniversalEnglish, knownEdges));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("addDep -gov n -reln dep -word x -idx ${i}", new HashMap<>(), Language.UniversalEnglish, knownEdges));
  }

  /** addDep can build its new word from variables, and adds nothing if one is not set */
  @Test
  public void addDepVariable() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:/(.*)ó/#1%stem}=verb !> {word:/.*ar/}\naddDep -gov verb -reln dep -word ${stem}ar -lemma ${stem}ar -position +verb", "UniversalEnglish").get(0);
    SemanticGraph edited = pattern.iterate(estudirGraph()).first;
    assertEquals(3, edited.size());
    assertEquals("estudiar", edited.getNodeByIndex(3).word());
    assertEquals("estudiar", edited.getNodeByIndex(3).lemma());

    pattern = Ssurgeon.readFromEditText("{word:Juan}=n\naddDep -gov n -reln dep -word ${nothing}", "UniversalEnglish").get(0);
    Pair<SemanticGraph, Boolean> result = pattern.iterate(estudirGraph());
    assertFalse(result.second);
    assertEquals(2, result.first.size());
  }

  /** The features to update can refer to variables as well */
  @Test
  public void editNodeFeatureVariable() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:/estudi(.)/#1%ending}=verb\neditNode -node verb -updateMorphoFeatures Ending=${ending}", "UniversalEnglish").get(0);
    SemanticGraph edited = pattern.iterate(estudirGraph()).first;
    assertEquals("ó", edited.getNodeByIndex(2).get(CoreAnnotations.CoNLLUFeats.class).get("Ending"));
    String edit = pattern.getEditScript().get(0).toEditString();
    assertTrue(edit, edit.contains("Ending=${ending}"));
  }

  /**
   * Repeated -updateMorphoFeatures apply in order, so every feature is
   * updated and a later value for a feature wins, with or without variables
   */
  @Test
  public void editNodeRepeatedUpdateMorphoFeatures() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:/estudi(.)/#1%ending}=verb\neditNode -node verb -updateMorphoFeatures Number=Sing -updateMorphoFeatures Gender=Fem -updateMorphoFeatures Number=Plur", "UniversalEnglish").get(0);
    checkEditStringRoundTrip(pattern);
    String edit = pattern.getEditScript().get(0).toEditString();
    assertTrue(edit, edit.contains("-updateMorphoFeatures Gender=Fem|Number=Plur"));
    CoNLLUFeatures features = pattern.iterate(estudirGraph()).first.getNodeByIndex(2).get(CoreAnnotations.CoNLLUFeats.class);
    assertEquals("Fem", features.get("Gender"));
    assertEquals("Plur", features.get("Number"));

    pattern = Ssurgeon.readFromEditText("{word:/estudi(.)/#1%ending}=verb\neditNode -node verb -updateMorphoFeatures Ending=x|Number=Sing -updateMorphoFeatures Ending=${ending}", "UniversalEnglish").get(0);
    checkEditStringRoundTrip(pattern);
    edit = pattern.getEditScript().get(0).toEditString();
    assertTrue(edit, edit.contains("-updateMorphoFeatures Ending=x|Number=Sing|Ending=${ending}"));
    features = pattern.iterate(estudirGraph()).first.getNodeByIndex(2).get(CoreAnnotations.CoNLLUFeats.class);
    assertEquals("ó", features.get("Ending"));
    assertEquals("Sing", features.get("Number"));
  }

  /**
   * A variable set in a match takes the place of the one the pattern
   * captured, in that match alone: the matcher, and the next match made
   * from it, have what the pattern captured
   */
  @Test
  public void matchEditVariables() {
    SemgrexMatcher matcher = SemgrexPattern.compile("{word:/(.*)/#1%w}").matcher(SemanticGraph.valueOf("[A-1 dep> B-2]"));
    assertTrue(matcher.find());
    SemgrexMatch match = new SemgrexMatch(matcher);
    String first = match.getVariableString("w");
    assertNotNull(first);
    match.putVariableString("w", "changed");
    match.putVariableString("other", "x");
    assertEquals("changed", match.getVariableString("w"));
    assertEquals(Arrays.asList("other", "w"), new ArrayList<>(match.getVariableNames()));
    match.putVariableString("w", null);
    assertNull(match.getVariableString("w"));
    assertEquals(Arrays.asList("other"), new ArrayList<>(match.getVariableNames()));
    assertEquals(first, matcher.getVariableString("w"));
    assertNull(matcher.getVariableString("other"));

    assertTrue(matcher.find());
    SemgrexMatch second = new SemgrexMatch(matcher);
    assertNotNull(second.getVariableString("w"));
    assertNotEquals(first, second.getVariableString("w"));
    assertNull(second.getVariableString("other"));
    assertFalse(matcher.find());
  }

  /**
   * execute gives each match its own names: the article the first match
   * names does not stop the second match from adding its own
   */
  @Test
  public void executeNamesEachMatch() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:/dog|cat/}=noun !> {word:the}\naddDep -gov noun -reln det -word the -position -noun -name article", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[chased-2 nsubj> dog-1 obj> cat-3]", Language.UniversalEnglish);
    Collection<SemanticGraph> results = pattern.execute(sg);
    assertEquals(2, results.size());
    for (SemanticGraph result : results) {
      assertEquals(result.toCompactString(), 4, result.size());
    }
  }

  /**
   * execute skips a match which binds two names to the same node, and goes
   * on to the matches after it.  b and c can both be B, both be C, or one
   * of each, so two of the four matches are kept, whichever order they come in.
   */
  @Test
  public void executeSkipsMatchWithSharedNode() {
    SsurgeonPattern pattern = Ssurgeon.readFromEditText("{word:A}=a >dep {}=b >dep {}=c\neditNode -node b -lemma x", "UniversalEnglish").get(0);
    SemanticGraph sg = SemanticGraph.valueOf("[A dep> B dep> C]", Language.UniversalEnglish);
    SemgrexMatcher matcher = SemgrexPattern.compile("{word:A}=a >dep {}=b >dep {}=c").matcher(sg);
    int matches = 0;
    while (matcher.find()) {
      ++matches;
    }
    assertEquals(4, matches);
    assertEquals(2, pattern.execute(sg).size());
  }

  /**
   * expandFromPatterns leaves out a pattern's graphs which repeat another of
   * its graphs, or which are no different from the graph it started with
   */
  @Test
  public void expandFromPatternsRemovesDuplicates() throws Exception {
    SemanticGraph sg = SemanticGraph.valueOf("[A-1 dep> B-2 dep> C-3]", Language.UniversalEnglish);
    // each match for b adds the same new word to A, so both graphs are the same
    SsurgeonPattern addPunct = Ssurgeon.readFromEditText("{word:A}=a >dep {}=b\naddDep -gov a -reln punct -word !", "UniversalEnglish").get(0);
    // A is the root already, so this graph is the same as sg
    SsurgeonPattern setRoot = Ssurgeon.readFromEditText("{word:A}=a\nsetRoots a", "UniversalEnglish").get(0);
    assertEquals(2, addPunct.execute(sg).size());
    assertEquals(1, setRoot.execute(sg).size());

    List<SemanticGraph> expanded = Ssurgeon.inst().expandFromPatterns(Arrays.asList(addPunct, setRoot), sg);
    assertEquals(1, expanded.size());
    assertEquals(4, expanded.get(0).size());
    assertEquals(3, sg.size());
  }

  /** Records the nodes, edges, and variables of each match it sees, as the pattern bound them */
  private static class RecordMatch extends SsurgeonEdit {
    final List<String> seen = new ArrayList<>();

    @Override
    public boolean evaluate(SemgrexGraphs graphs, SemgrexMatch sm) {
      List<String> names = new ArrayList<>();
      for (String name : new TreeSet<>(sm.getNodeNames())) {
        names.add(name + "=" + sm.getNode(name).toCopyOrEmptyIndex());
      }
      for (String name : new TreeSet<>(sm.getEdgeNames())) {
        names.add(name + "=" + sm.getEdge(name));
      }
      for (String var : sm.getVariableNames()) {
        names.add(var + "=" + sm.getVariableString(var));
      }
      seen.add(String.join(" ", names));
      return false;
    }

    @Override
    public String toEditString() {
      return "recordMatch";
    }
  }

  /** Rebinds every name and variable of the match to something else, and changes nothing in the graph */
  private static class ScribbleMatch extends SsurgeonEdit {
    @Override
    public boolean evaluate(SemgrexGraphs graphs, SemgrexMatch sm) {
      IndexedWord other = graphs.getDefault().getFirstRoot();
      for (String name : new ArrayList<>(sm.getNodeNames())) {
        sm.putNode(name, other);
      }
      SemanticGraphEdge edge = graphs.getDefault().edgeListSorted().get(0);
      for (String name : new ArrayList<>(sm.getEdgeNames())) {
        sm.putNamedEdge(name, edge, SemgrexGraphName.BASIC);
      }
      for (String var : new ArrayList<>(sm.getVariableNames())) {
        sm.putVariableString(var, "scribbled");
      }
      sm.putNode("extra", other);
      sm.putVariableString("extra", "scribbled");
      return false;
    }

    @Override
    public String toEditString() {
      return "scribbleMatch";
    }
  }

  /**
   * Whatever the edits do to the names and variables of a match, the
   * search goes on as it would have.  The pattern backtracks over named
   * nodes, a named edge, a backreference, and a variable, and an edit
   * which rebinds all of them, and adds more, changes nothing about the
   * matches iterate goes on to find
   */
  @Test
  public void editsLeaveTheSearchAlone() {
    // d is a dep and b is not, so no two names bind the same node, which would stop execute
    String semgrex = "{}=a >/nsubj|obj/=e ({}=b >/.*/ {word:/(.).*/#1%first}=c) >dep {word:/(.).*/#1%first}=d";
    SemanticGraph sg = SemanticGraph.valueOf("[saw-2 nsubj> [cat-1 amod> calm-4 det> crazy-5] obj> [dog-3 amod> cute-6] dep> dull-7 dep> cold-8 dep> clean-9]", Language.UniversalEnglish);

    RecordMatch alone = new RecordMatch();
    SsurgeonPattern recordOnly = new SsurgeonPattern("record", SemgrexPattern.compile(semgrex));
    recordOnly.addEdit(alone);
    assertFalse(recordOnly.iterate(sg).second);
    assertTrue(alone.seen.toString(), alone.seen.size() > 1);

    RecordMatch scribbled = new RecordMatch();
    SsurgeonPattern withScribbles = new SsurgeonPattern("scribble", SemgrexPattern.compile(semgrex));
    withScribbles.addEdit(scribbled);
    withScribbles.addEdit(new ScribbleMatch());
    assertFalse(withScribbles.iterate(sg).second);
    assertEquals(alone.seen, scribbled.seen);

    // execute goes on with the same matcher after each match, too
    RecordMatch executedAlone = new RecordMatch();
    SsurgeonPattern executeOnly = new SsurgeonPattern("record", SemgrexPattern.compile(semgrex));
    executeOnly.addEdit(executedAlone);
    executeOnly.execute(sg);
    assertTrue(executedAlone.seen.toString(), executedAlone.seen.size() > 1);

    RecordMatch executedScribbled = new RecordMatch();
    SsurgeonPattern executeScribbles = new SsurgeonPattern("scribble", SemgrexPattern.compile(semgrex));
    executeScribbles.addEdit(executedScribbled);
    executeScribbles.addEdit(new ScribbleMatch());
    executeScribbles.execute(sg);
    assertEquals(executedAlone.seen, executedScribbled.seen);
  }

  /** A few of the invented verb lemmas of UD_Spanish-GSD, with the lemmas they should be */
  private static final String LEMMA_TABLE = String.join(newline,
                                                        "# from UD_Spanish-GSD issue 120",
                                                        "table lemma_mapping",
                                                        "estudir\testudiar",
                                                        "var\tvariar",
                                                        "estener\testar");

  /** "Juan estudió y comió", with estudir for the first verb's lemma */
  private static SemanticGraph spanishVerbs() {
    SemanticGraph sg = SemanticGraph.valueOf("[estudió-2 nsubj> Juan-1 conj> [comió-4 cc> y-3]]", Language.UniversalEnglish);
    sg.getNodeByIndex(2).setLemma("estudir");
    sg.getNodeByIndex(4).setLemma("comer");
    for (int i : new int[] {2, 4}) {
      sg.getNodeByIndex(i).set(CoreAnnotations.CoarseTagAnnotation.class, "VERB");
    }
    return sg;
  }

  /**
   * remap fixes the lemmas the table lists and leaves the others alone.
   * Once a lemma is fixed, the table has no entry for it, so iterate stops
   */
  @Test
  public void remapLemmas() {
    String text = String.join(newline,
                              "{cpos:VERB;lemma:__#0%lemma}=verb",
                              "remap -var lemma -table lemma_mapping",
                              "editNode -node verb -lemma ${lemma}",
                              "",
                              LEMMA_TABLE);
    List<SsurgeonPattern> patterns = Ssurgeon.readFromEditText(text, "UniversalEnglish");
    assertEquals(1, patterns.size());
    SsurgeonPattern pattern = patterns.get(0);

    Pair<SemanticGraph, Boolean> result = pattern.iterate(spanishVerbs());
    assertTrue(result.second);
    assertEquals("estudiar", result.first.getNodeByIndex(2).lemma());
    assertEquals("comer", result.first.getNodeByIndex(4).lemma());

    // nothing the table lists, so nothing changes
    result = pattern.iterate(result.first);
    assertFalse(result.second);

    String remap = pattern.getEditScript().get(0).toEditString();
    assertEquals("remap\t-var lemma\t-table lemma_mapping", remap);
    Map<String, SsurgeonTable> tables = Collections.singletonMap("lemma_mapping", ((Remap) pattern.getEditScript().get(0)).table);
    assertEquals(remap, Ssurgeon.parseEditLine(remap, new HashMap<>(), Language.UniversalEnglish, new HashSet<>(), tables).toEditString());
  }

  /** With -to, the variable looked up keeps its value */
  @Test
  public void remapTo() {
    String text = String.join(newline,
                              LEMMA_TABLE,
                              "",
                              "{cpos:VERB;lemma:__#0%lemma}=verb",
                              "remap -var lemma -table lemma_mapping -to fixed",
                              "editNode -node verb -lemma ${fixed} -updateMorphoFeatures Typo=${lemma}");
    SsurgeonPattern pattern = Ssurgeon.readFromEditText(text, "UniversalEnglish").get(0);
    SemanticGraph edited = pattern.iterate(spanishVerbs()).first;
    assertEquals("estudiar", edited.getNodeByIndex(2).lemma());
    assertEquals("estudir", edited.getNodeByIndex(2).get(CoreAnnotations.CoNLLUFeats.class).get("Typo"));
    assertNull(edited.getNodeByIndex(4).get(CoreAnnotations.CoNLLUFeats.class));
    assertEquals("remap\t-var lemma\t-table lemma_mapping\t-to fixed", pattern.getEditScript().get(0).toEditString());
  }

  /** A chain is followed to its end, one match at a time */
  @Test
  public void remapChain() {
    String text = String.join(newline,
                              "table chain",
                              "estudir\testudar",
                              "estudar\testudiar",
                              "",
                              "{lemma:__#0%lemma}=verb",
                              "remap -var lemma -table chain",
                              "editNode -node verb -lemma ${lemma}");
    SsurgeonPattern pattern = Ssurgeon.readFromEditText(text, "UniversalEnglish").get(0);
    assertEquals("estudiar", pattern.iterate(spanishVerbs()).first.getNodeByIndex(2).lemma());
  }

  /** Tables which are malformed, or would keep iterate going forever, are errors when they are read */
  @Test
  public void tableErrors() {
    String pattern = String.join(newline, "", "{lemma:__#0%lemma}=verb", "remap -var lemma -table t", "editNode -node verb -lemma ${lemma}");
    // a cycle, and a key which maps to itself
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.readFromEditText("table t\na\tb\nb\ta" + newline + pattern, "UniversalEnglish"));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.readFromEditText("table t\na\ta" + newline + pattern, "UniversalEnglish"));
    // no tab, a key with two values, no name, two tables of one name
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.readFromEditText("table t\na b" + newline + pattern, "UniversalEnglish"));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.readFromEditText("table t\na\tb\na\tc" + newline + pattern, "UniversalEnglish"));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.readFromEditText("table\na\tb" + newline + pattern, "UniversalEnglish"));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.readFromEditText("table t\na\tb\n\ntable t\nc\td" + newline + pattern, "UniversalEnglish"));
    // a table nobody defined, and remap without its arguments
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.readFromEditText("table u\na\tb" + newline + pattern, "UniversalEnglish"));
    Set<String> knownEdges = new HashSet<>();
    Map<String, SsurgeonTable> tables = Collections.singletonMap("t", new SsurgeonTable("t", Collections.singletonMap("a", "b")));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("remap -table t", new HashMap<>(), Language.UniversalEnglish, knownEdges, tables));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.parseEditLine("remap -var lemma", new HashMap<>(), Language.UniversalEnglish, knownEdges, tables));
    // a duplicate entry with the same value, and a chain, are fine
    Ssurgeon.readFromEditText("table t\na\tb\na\tb\nb\tc" + newline + pattern, "UniversalEnglish");
  }

  /** A key or value may contain spaces, as the tab separates them */
  @Test
  public void tableSpaces() {
    SsurgeonTable table = SsurgeonTable.fromLines("vi", Arrays.asList("xin chao\txin chào", "cam on\tcảm ơn"));
    assertEquals("xin chào", table.get("xin chao"));
    assertEquals("cảm ơn", table.get("cam on"));
    assertNull(table.get("xin"));
  }

  /** A pattern list whose patterns test the nodes against word lists, with the given predicate */
  private static SsurgeonPattern wordlistPattern(String predicate) {
    String doc = String.join(newline,
                             "<ssurgeon-pattern-list>",
                             "  <resource id=\"test_colors\"><word>red</word><word>blue</word></resource>",
                             "  <resource id=\"test_animals\"><word>dog</word></resource>",
                             "  <ssurgeon-pattern>",
                             "    <uid>0</uid>",
                             "    <notes>Mark nouns with an adjective, if the predicate passes</notes>",
                             "    <semgrex>" + XMLUtils.escapeXML("{}=noun >amod {}=adj") + "</semgrex>",
                             "    <edit-list>editNode -node noun -lemma marked</edit-list>",
                             "    <predicate>" + predicate + "</predicate>",
                             "  </ssurgeon-pattern>",
                             "</ssurgeon-pattern-list>");
    return readFromString(doc).get(0);
  }

  /** Whether the pattern marks the noun of an adjective and a noun */
  private static boolean marks(SsurgeonPattern pattern, String adj, String noun) {
    SemanticGraph sg = SemanticGraph.valueOf("[" + noun + "-2 amod> " + adj + "-1]");
    return "marked".equals(pattern.iterate(sg).first.getNodeByIndex(2).lemma());
  }

  /**
   * The word lists of an XML pattern list are read, and an and or an or
   * tests every predicate in it, not just the first
   */
  @Test
  public void readXMLPredicates() {
    SsurgeonPattern and = wordlistPattern("<and>" +
                                          "<wordlist-test id=\"1\" resourceID=\"test_colors\" type=\"word\">adj</wordlist-test>" +
                                          "<wordlist-test id=\"2\" resourceID=\"test_animals\" type=\"word\">noun</wordlist-test>" +
                                          "</and>");
    assertTrue(marks(and, "red", "dog"));
    assertFalse(marks(and, "red", "car"));
    assertFalse(marks(and, "big", "dog"));

    SsurgeonPattern or = wordlistPattern("<or>" +
                                         "<wordlist-test id=\"1\" resourceID=\"test_animals\" type=\"word\">noun</wordlist-test>" +
                                         "<wordlist-test id=\"2\" resourceID=\"test_colors\" type=\"word\">adj</wordlist-test>" +
                                         "</or>");
    assertTrue(marks(or, "big", "dog"));
    assertTrue(marks(or, "red", "car"));
    assertFalse(marks(or, "big", "car"));

    assertThrows(SsurgeonParseException.class, () -> wordlistPattern("<and></and>"));
  }

  /** An XML pattern list with a remap of the verb lemmas, and the given tables after it */
  private static String remapXML(String... tables) {
    List<String> lines = new ArrayList<>(Arrays.asList(
      "<ssurgeon-pattern-list>",
      "  <ssurgeon-pattern>",
      "    <uid>120</uid>",
      "    <notes>Fix the verb lemmas the table lists</notes>",
      "    <language>UniversalEnglish</language>",
      "    <semgrex>" + XMLUtils.escapeXML("{cpos:VERB;lemma:__#0%lemma}=verb") + "</semgrex>",
      "    <edit-list>remap -var lemma -table lemma_mapping</edit-list>",
      "    <edit-list>editNode -node verb -lemma ${lemma}</edit-list>",
      "  </ssurgeon-pattern>"));
    lines.addAll(Arrays.asList(tables));
    lines.add("</ssurgeon-pattern-list>");
    return String.join(newline, lines);
  }

  /** A table in an XML pattern list can be used by a pattern before it */
  @Test
  public void readXMLTable() {
    String doc = remapXML("  <table name=\"lemma_mapping\">",
                          "    <entry key=\"estudir\" value=\"estudiar\"/>",
                          "    <entry key=\"var\" value=\"variar\"/>",
                          "  </table>");
    SsurgeonPattern pattern = readFromString(doc).get(0);
    SsurgeonTable table = ((Remap) pattern.getEditScript().get(0)).table;
    assertEquals("lemma_mapping", table.getName());
    assertEquals("variar", table.get("var"));

    SemanticGraph edited = pattern.iterate(spanishVerbs()).first;
    assertEquals("estudiar", edited.getNodeByIndex(2).lemma());
    assertEquals("comer", edited.getNodeByIndex(4).lemma());
  }

  /** Tables in XML which are malformed, or would keep iterate going forever, are errors when they are read */
  @Test
  public void readXMLTableErrors() {
    String entry = "<entry key=\"a\" value=\"b\"/>";
    // no name, an entry with no key or no value, a key with two values, a cycle
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.inst().readFromString(remapXML("<table>" + entry + "</table>")));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.inst().readFromString(remapXML("<table name=\"lemma_mapping\"><entry value=\"b\"/></table>")));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.inst().readFromString(remapXML("<table name=\"lemma_mapping\"><entry key=\"\" value=\"b\"/></table>")));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.inst().readFromString(remapXML("<table name=\"lemma_mapping\"><entry key=\"a\"/></table>")));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.inst().readFromString(remapXML("<table name=\"lemma_mapping\">" + entry + "<entry key=\"a\" value=\"c\"/></table>")));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.inst().readFromString(remapXML("<table name=\"lemma_mapping\">" + entry + "<entry key=\"b\" value=\"a\"/></table>")));
    // two tables of one name, and no table of the name the remap uses
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.inst().readFromString(remapXML("<table name=\"lemma_mapping\">" + entry + "</table>",
                                                                                              "<table name=\"lemma_mapping\">" + entry + "</table>")));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.inst().readFromString(remapXML("<table name=\"other\">" + entry + "</table>")));
    // an entry given twice, and a value which is empty, are fine
    Ssurgeon.inst().readFromString(remapXML("<table name=\"lemma_mapping\">" + entry + entry + "<entry key=\"c\" value=\"\"/></table>"));
  }

  /**
   * The tables the patterns use are written along with them, once each,
   * and read back the same, whatever characters are in them
   */
  @Test
  public void writeAndReadTables() throws IOException {
    String text = String.join(newline,
                              "table odd",
                              "a \"b\" <c>\td & e",
                              "",
                              LEMMA_TABLE,
                              "",
                              "{cpos:VERB;lemma:__#0%lemma}=verb",
                              "remap -var lemma -table lemma_mapping",
                              "editNode -node verb -lemma ${lemma}",
                              "",
                              "{word:__#0%word}=node",
                              "remap -var word -table odd -to fixed",
                              "remap -var lemma -table lemma_mapping",
                              "",
                              "{word:dog}=dog",
                              "editNode -node dog -lemma dog");
    List<SsurgeonPattern> patterns = Ssurgeon.readFromEditText(text, "UniversalEnglish");
    assertEquals(3, patterns.size());

    File file = File.createTempFile("tables", ".xml");
    file.deleteOnExit();
    Ssurgeon.writeToFile(file, patterns);
    String xml = IOUtils.slurpFile(file.getPath(), "utf-8");
    // each table once, and nothing for a pattern with no remap
    assertEquals(2, xml.split("<" + SsurgeonPattern.TABLE_TAG + " ", -1).length - 1);
    assertFalse(Ssurgeon.writeToString(patterns.get(2)).contains("<" + SsurgeonPattern.TABLE_TAG));

    List<SsurgeonPattern> read = Ssurgeon.inst().readFromFile(file);
    assertEquals(3, read.size());
    for (SsurgeonPattern pattern : read) {
      checkEditStringRoundTrip(pattern);
    }
    assertEquals(Ssurgeon.tablesUsed(patterns), Ssurgeon.tablesUsed(read));
    assertEquals("d & e", ((Remap) read.get(1).getEditScript().get(0)).table.get("a \"b\" <c>"));
    // the two patterns which use lemma_mapping get the same one back
    assertSame(((Remap) read.get(0).getEditScript().get(0)).table, ((Remap) read.get(1).getEditScript().get(1)).table);
    assertEquals("estudiar", read.get(0).iterate(spanishVerbs()).first.getNodeByIndex(2).lemma());
  }

  /** One pattern list cannot hold two different tables of the same name, so it is not written */
  @Test
  public void writeConflictingTables() throws IOException {
    String pattern = String.join(newline, "", "{lemma:__#0%lemma}=verb", "remap -var lemma -table t", "editNode -node verb -lemma ${lemma}");
    List<SsurgeonPattern> patterns = new ArrayList<>();
    patterns.addAll(Ssurgeon.readFromEditText("table t\na\tb" + newline + pattern, "UniversalEnglish"));
    patterns.addAll(Ssurgeon.readFromEditText("table t\na\tc" + newline + pattern, "UniversalEnglish"));
    assertThrows(IllegalArgumentException.class, () -> Ssurgeon.tablesUsed(patterns));

    File file = File.createTempFile("conflict", ".xml");
    assertTrue(file.delete());
    Ssurgeon.writeToFile(file, patterns);
    assertFalse(file.exists());

    // the same table read twice is the same table, so that is fine
    patterns.set(1, Ssurgeon.readFromEditText("table t\na\tb" + newline + pattern, "UniversalEnglish").get(0));
    assertEquals(1, Ssurgeon.tablesUsed(patterns).size());
  }

  /**
   * Semgrex does not allow a node, a regex group, and an edge to share a
   * name, so neither does an Ssurgeon pattern
   */
  @Test
  public void sharedNames() {
    String text = String.join(newline,
                              "{cpos:VERB;lemma:/(.*)/#1%x}=verb >/[cn]subj/=x {}",
                              "relabelNamedEdge -edge x -reln dep");
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.readFromEditText(text, "UniversalEnglish"));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.readFromEditText(text.replace("#1%x", "").replace("=verb", "=x"), "UniversalEnglish"));
    assertThrows(SsurgeonParseException.class, () -> Ssurgeon.readFromEditText(text.replace("=x", "=e").replace("-edge x", "-edge e").replace("=verb", "=x"), "UniversalEnglish"));
    // with three names, all is well
    Ssurgeon.readFromEditText(text.replace("=x", "=e").replace("-edge x", "-edge e"), "UniversalEnglish");
  }

  /** A regex group of a relation sets a variable, as one of a node's attribute does */
  @Test
  public void relationGroupVariable() {
    String text = String.join(newline,
                              "{}=head >/([cn]subj)(:pass)?/#1%etype {}=subject",
                              "editNode -node subject -updateMorphoFeatures Subj=${etype}");
    SsurgeonPattern pattern = Ssurgeon.readFromEditText(text, "UniversalEnglish").get(0);
    // That he left was noticed
    SemanticGraph sg = SemanticGraph.valueOf("[noticed-5 csubj:pass> [left-3 mark> That-1 nsubj> he-2] aux:pass> was-4]", Language.UniversalEnglish);
    SemanticGraph edited = pattern.iterate(sg).first;
    assertEquals("csubj", edited.getNodeByIndex(3).get(CoreAnnotations.CoNLLUFeats.class).get("Subj"));
    assertEquals("nsubj", edited.getNodeByIndex(2).get(CoreAnnotations.CoNLLUFeats.class).get("Subj"));
    assertNull(edited.getNodeByIndex(1).get(CoreAnnotations.CoNLLUFeats.class));
  }

  /** The relations between the two words, in a graph */
  private static List<String> relationsBetween(SemanticGraph sg, int gov, int dep) {
    List<String> relations = new ArrayList<>();
    for (SemanticGraphEdge edge : sg.getAllEdges(sg.getNodeByIndex(gov), sg.getNodeByIndex(dep))) {
      relations.add(edge.getRelation().toString());
    }
    Collections.sort(relations);
    return relations;
  }

  /** -reln can refer to a variable, so one edit makes both kinds of subject passive */
  @Test
  public void relabelRelationVariable() {
    String text = String.join(newline,
                              "{}=head >/aux:pass/ {} >/([cn]subj)/#1%etype=edge {}=subject",
                              "RelabelNamedEdge -edge edge -reln ${etype}:pass");
    SsurgeonPattern pattern = Ssurgeon.readFromEditText(text, "UniversalEnglish").get(0);
    checkEditStringRoundTrip(pattern);
    assertEquals("relabelNamedEdge\t-edge edge\t-reln ${etype}:pass\t", pattern.getEditScript().get(0).toEditString());

    // The cake was eaten, That he left was noticed
    SemanticGraph nsubj = SemanticGraph.valueOf("[eaten-4 nsubj> [cake-2 det> The-1] aux:pass> was-3]", Language.UniversalEnglish);
    SemanticGraph csubj = SemanticGraph.valueOf("[noticed-5 csubj> [left-3 mark> That-1 nsubj> he-2] aux:pass> was-4]", Language.UniversalEnglish);
    Pair<SemanticGraph, Boolean> result = pattern.iterate(nsubj);
    assertTrue(result.second);
    assertEquals(Arrays.asList("nsubj:pass"), relationsBetween(result.first, 4, 2));
    // nsubj:pass is not a match for /([cn]subj)/, so that is the end of it
    assertFalse(pattern.iterate(result.first).second);
    SemanticGraph edited = pattern.iterate(csubj).first;
    assertEquals(Arrays.asList("csubj:pass"), relationsBetween(edited, 5, 3));
    // the nsubj of left has no aux:pass
    assertEquals(Arrays.asList("nsubj"), relationsBetween(edited, 3, 2));
  }

  /** The relations of addEdge and addDep can refer to variables too, and one which is not set adds nothing */
  @Test
  public void addRelationVariable() {
    String text = String.join(newline,
                              "{}=head >/([cn]subj)/#1%etype ({}=subject !<</.subj:xsubj/@enhanced {})",
                              "addEdge -gov head -dep subject -reln ${etype}:xsubj -graph enhanced",
                              "",
                              "{}=head >/([cn]subj)/#1%etype ({}=subject !> {word:indeed})",
                              "addDep -gov subject -reln ${etype}:dep -word indeed -position +subject",
                              "",
                              "{}=head >/([cn]subj)/#1%etype {}=subject",
                              "addEdge -gov head -dep subject -reln ${nothing}:xsubj");
    List<SsurgeonPattern> patterns = Ssurgeon.readFromEditText(text, "UniversalEnglish");
    for (SsurgeonPattern pattern : patterns) {
      checkEditStringRoundTrip(pattern);
    }

    SemanticGraph sg = SemanticGraph.valueOf("[ate-2 nsubj> I-1]", Language.UniversalEnglish);
    // the enhanced graph shares the words of the basic graph
    SemgrexGraphs graphs = SemgrexGraphs.of(sg, new SemanticGraph(sg));
    SemgrexGraphs edited = patterns.get(0).iterate(graphs).first;
    assertEquals(Arrays.asList("nsubj", "nsubj:xsubj"), relationsBetween(edited.get(SemgrexGraphName.ENHANCED), 2, 1));
    assertEquals(Arrays.asList("nsubj"), relationsBetween(edited.getDefault(), 2, 1));

    SemanticGraph added = patterns.get(1).iterate(sg).first;
    assertEquals("indeed", added.getNodeByIndex(2).word());
    assertEquals(Arrays.asList("nsubj:dep"), relationsBetween(added, 1, 2));

    assertFalse(patterns.get(2).iterate(sg).second);
  }
}
