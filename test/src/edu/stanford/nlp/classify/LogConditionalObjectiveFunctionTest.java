package edu.stanford.nlp.classify;

import org.junit.Assert;
import org.junit.Test;

public class LogConditionalObjectiveFunctionTest {

  @Test
  public void testDomainDimensionOverflowThrowsClearException() {
    // 100,000 features times 30,000 classes overflows a 32-bit int.
    LogConditionalObjectiveFunction<String, String> func =
        new LogConditionalObjectiveFunction<>(100000, 30000, new int[0][], new int[0]);

    IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, func::domainDimension);
    Assert.assertTrue(e.getMessage().contains("3000000000"));
  }
}
