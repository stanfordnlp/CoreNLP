package edu.stanford.nlp.ie.crf;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.util.ReflectionLoading;

/**
 * Tests of loading text format CRF models which do not need a real model.
 */
public class CRFClassifierTextModelTest {

  /** The smallest text model header which gets as far as the featureFactory line */
  private static String textModel(String featureFactory) {
    return "labelIndices.length=\t0\n" +
           "classIndex.size()=\t0\n" +
           "featureIndex.size()=\t0\n" +
           "<flags>\n" +
           "</flags>\n" +
           "<featureFactory> " + featureFactory + " </featureFactory>\n";
  }

  /**
   * The featureFactory class name comes from the model file, so a class which is
   * not a FeatureFactory must be refused before any constructor runs.
   */
  @Test
  public void testRejectsNonFeatureFactory() {
    CRFClassifier<CoreLabel> crf = new CRFClassifier<>(new Properties());
    BufferedReader br = new BufferedReader(new StringReader(textModel("java.util.ArrayList")));
    ReflectionLoading.ReflectionLoadingException e =
      assertThrows(ReflectionLoading.ReflectionLoadingException.class, () -> crf.loadTextClassifier(br));
    assertTrue(e.getMessage().contains("not a subtype"), e.getMessage());
  }

  @Test
  public void testRejectsMissingClass() {
    CRFClassifier<CoreLabel> crf = new CRFClassifier<>(new Properties());
    BufferedReader br = new BufferedReader(new StringReader(textModel("edu.stanford.nlp.ie.NoSuchFeatureFactory")));
    assertThrows(ReflectionLoading.ReflectionLoadingException.class, () -> crf.loadTextClassifier(br));
  }
}
