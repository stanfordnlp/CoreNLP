package edu.stanford.nlp.semgraph.semgrex.ssurgeon.pred;

import static org.junit.Assert.*;

import org.junit.Test;

import edu.stanford.nlp.ling.IndexedWord;
import edu.stanford.nlp.semgraph.semgrex.ssurgeon.SsurgeonRuntimeException;

/** Tests of the Ssurgeon predicates */
public class SsurgPredTest {

  /** An and prints as ssurg-and, and an or as ssurg-or */
  @Test
  public void testToString() {
    SsurgAndPred and = new SsurgAndPred();
    SsurgOrPred or = new SsurgOrPred();
    or.add(new SsurgAndPred());
    or.add(new SsurgOrPred());
    and.add(or);
    assertEquals("(ssurg-and (ssurg-or (ssurg-and) (ssurg-or)))", and.toString());
  }

  /** A node test which is true of every node */
  public static class AnyNodeTest extends NodeTest {
    public AnyNodeTest(String matchName) { super(matchName); }
    @Override public String getID() { return "ssurgPredTestAny"; }
    @Override public String getDisplayName() { return "any node"; }
    @Override protected boolean evaluate(IndexedWord node) { return true; }
  }

  /** A registered test is made for its id, and an unregistered id is an error naming it */
  @Test
  public void testGetNodeTest() {
    SsurgTestManager.inst().registerNodeTest(new AnyNodeTest("x"));
    NodeTest test = SsurgTestManager.inst().getNodeTest("ssurgPredTestAny", "n");
    assertTrue(test instanceof AnyNodeTest);
    assertEquals("n", test.getMatchName());

    SsurgeonRuntimeException e = assertThrows(SsurgeonRuntimeException.class,
                                              () -> SsurgTestManager.inst().getNodeTest("ssurgPredTestNone", "n"));
    assertTrue(e.getMessage(), e.getMessage().contains("ssurgPredTestNone"));
  }
}
