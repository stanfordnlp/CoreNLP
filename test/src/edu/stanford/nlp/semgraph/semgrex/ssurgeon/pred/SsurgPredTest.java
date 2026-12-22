package edu.stanford.nlp.semgraph.semgrex.ssurgeon.pred;

import static org.junit.Assert.*;

import org.junit.Test;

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
}
