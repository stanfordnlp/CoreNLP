package edu.stanford.nlp.classify;

import java.util.Collections;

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

  @Test
  public void testDomainDimensionOverflowToPositive() {
    // 5,000,000,000 truncated to 32 bits is 705,032,704, which looks like a valid size.
    LogConditionalObjectiveFunction<String, String> func =
        new LogConditionalObjectiveFunction<>(100000, 50000, new int[0][], new int[0]);

    IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, func::domainDimension);
    Assert.assertTrue(e.getMessage().contains("5000000000"));
  }

  @Test
  public void testDomainDimensionLimit() {
    LogConditionalObjectiveFunction<String, String> func =
        new LogConditionalObjectiveFunction<>(Integer.MAX_VALUE, 1, new int[0][], new int[0]);
    Assert.assertEquals(Integer.MAX_VALUE, func.domainDimension());

    // 2^30 * 2 = 2^31, one more than the limit
    LogConditionalObjectiveFunction<String, String> tooLarge =
        new LogConditionalObjectiveFunction<>(1 << 30, 2, new int[0][], new int[0]);
    Assert.assertThrows(IllegalArgumentException.class, tooLarge::domainDimension);
  }

  @Test
  public void testShiftParamsDomainDimension() {
    LogPrior prior = new LogPrior(LogPrior.LogPriorType.NULL);
    ShiftParamsLogisticObjectiveFunction func =
        new ShiftParamsLogisticObjectiveFunction(new int[0][], new double[0][], new int[0][], 3, 5, 5, prior);
    Assert.assertEquals(10, func.domainDimension());

    ShiftParamsLogisticObjectiveFunction tooLarge =
        new ShiftParamsLogisticObjectiveFunction(new int[0][], new double[0][], new int[0][], 30001, 100000, 100000, prior);
    Assert.assertThrows(IllegalArgumentException.class, tooLarge::domainDimension);
  }

  @Test
  public void testAdaptedGaussianPriorOverflow() {
    // The constructor flattens the prior weights, so the size is checked at construction.
    Dataset<Integer, Integer> dataset = new Dataset<>();
    for (int i = 0; i < 50000; i++) {
      dataset.add(Collections.singletonList(i), i);
    }
    LogPrior prior = new LogPrior(LogPrior.LogPriorType.QUADRATIC);
    Assert.assertThrows(IllegalArgumentException.class,
        () -> new AdaptedGaussianPriorObjectiveFunction<>(dataset, prior, new double[0][]));
  }
}
