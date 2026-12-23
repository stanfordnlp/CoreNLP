package edu.stanford.nlp.classify;

import java.util.Arrays;

import org.junit.Assert;
import org.junit.Test;

import edu.stanford.nlp.ling.BasicDatum;
import edu.stanford.nlp.ling.Datum;
import edu.stanford.nlp.ling.RVFDatum;
import edu.stanford.nlp.stats.ClassicCounter;

public class ShiftParamsLogisticClassifierFactoryTest {

  private static final String[][] FEATURES = {
      {"red", "round"}, {"red", "small"}, {"yellow", "long"}, {"yellow", "curved", "long"}, {"green", "round"}, {"green", "small"},
  };
  private static final String[] LABELS = {"apple", "apple", "banana", "banana", "lime", "lime"};

  private static Dataset<String, String> buildDataset() {
    Dataset<String, String> dataset = new Dataset<>();
    for (int i = 0; i < LABELS.length; i++) {
      dataset.add(new BasicDatum<>(Arrays.asList(FEATURES[i]), LABELS[i]));
    }
    return dataset;
  }

  private static RVFDataset<String, String> buildRVFDataset() {
    RVFDataset<String, String> dataset = new RVFDataset<>();
    for (int i = 0; i < LABELS.length; i++) {
      ClassicCounter<String> features = new ClassicCounter<>();
      for (int j = 0; j < FEATURES[i].length; j++) {
        features.setCount(FEATURES[i][j], 1.0 + 0.5 * j);
      }
      dataset.add(new RVFDatum<>(features, LABELS[i]));
    }
    return dataset;
  }

  /** Training should leave the dataset as it was, so that the dataset can be used again. */
  private static void checkDatasetUnchanged(GeneralDataset<String, String> dataset, GeneralDataset<String, String> expected) {
    ShiftParamsLogisticClassifierFactory<String, String> factory = new ShiftParamsLogisticClassifierFactory<>();
    MultinomialLogisticClassifier<String, String> first = factory.trainClassifier(dataset);

    Assert.assertArrayEquals(expected.getDataArray(), dataset.getDataArray());
    Assert.assertArrayEquals(expected.getValuesArray(), dataset.getValuesArray());

    MultinomialLogisticClassifier<String, String> second = factory.trainClassifier(dataset);
    for (int i = 0; i < dataset.size(); i++) {
      Datum<String, String> datum = dataset.getDatum(i);
      Assert.assertEquals(first.scoresOf(datum), second.scoresOf(datum));
    }
  }

  @Test
  public void testDatasetUnchanged() {
    checkDatasetUnchanged(buildDataset(), buildDataset());
  }

  @Test
  public void testRVFDatasetUnchanged() {
    checkDatasetUnchanged(buildRVFDataset(), buildRVFDataset());
  }

  /** The features separate the three classes, so each training datum should get its own label back. */
  private static void checkTrainingLabels(GeneralDataset<String, String> dataset) {
    MultinomialLogisticClassifier<String, String> classifier =
        new ShiftParamsLogisticClassifierFactory<String, String>().trainClassifier(dataset);
    for (int i = 0; i < dataset.size(); i++) {
      Assert.assertEquals(LABELS[i], classifier.classOf(dataset.getDatum(i)));
    }
  }

  @Test
  public void testThreeClasses() {
    checkTrainingLabels(buildDataset());
  }

  @Test
  public void testThreeClassesRVF() {
    checkTrainingLabels(buildRVFDataset());
  }
}
