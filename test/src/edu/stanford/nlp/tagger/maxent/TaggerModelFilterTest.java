package edu.stanford.nlp.tagger.maxent;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputFilter;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import edu.stanford.nlp.io.RuntimeIOException;
import edu.stanford.nlp.maxent.iis.LambdaSolve;

/**
 * Tests of the object input filters on POS tagger models.
 */
public class TaggerModelFilterTest {

  /** The classes SerializationAudit finds in the released tagger models */
  private static final String[] RELEASED_MODEL_CLASSES = {
    "edu.stanford.nlp.tagger.maxent.CaselessCompanyNameDetector",
    "edu.stanford.nlp.tagger.maxent.CompanyNameDetector",
    "edu.stanford.nlp.tagger.maxent.Distsim",
    "edu.stanford.nlp.tagger.maxent.Extractor",
    "edu.stanford.nlp.tagger.maxent.ExtractorAllCap",
    "edu.stanford.nlp.tagger.maxent.ExtractorAllCapitalized",
    "edu.stanford.nlp.tagger.maxent.ExtractorCNumber",
    "edu.stanford.nlp.tagger.maxent.ExtractorDash",
    "edu.stanford.nlp.tagger.maxent.ExtractorDistsim",
    "edu.stanford.nlp.tagger.maxent.ExtractorDistsimConjunction",
    "edu.stanford.nlp.tagger.maxent.ExtractorFrames$ExtractorContinuousTagConjunction",
    "edu.stanford.nlp.tagger.maxent.ExtractorFrames$ExtractorTwoTags",
    "edu.stanford.nlp.tagger.maxent.ExtractorFrames$ExtractorTwoWords",
    "edu.stanford.nlp.tagger.maxent.ExtractorFrames$ExtractorWordTag",
    "edu.stanford.nlp.tagger.maxent.ExtractorLetterDigitDash",
    "edu.stanford.nlp.tagger.maxent.ExtractorMidSentenceCap",
    "edu.stanford.nlp.tagger.maxent.ExtractorMidSentenceCapC",
    "edu.stanford.nlp.tagger.maxent.ExtractorNonAlphanumeric",
    "edu.stanford.nlp.tagger.maxent.ExtractorStartSentenceCap",
    "edu.stanford.nlp.tagger.maxent.ExtractorUCase",
    "edu.stanford.nlp.tagger.maxent.ExtractorUpperDigitDash",
    "edu.stanford.nlp.tagger.maxent.ExtractorWordPref",
    "edu.stanford.nlp.tagger.maxent.ExtractorWordShapeClassifier",
    "edu.stanford.nlp.tagger.maxent.ExtractorWordShapeConjunction",
    "edu.stanford.nlp.tagger.maxent.ExtractorWordSuff",
    "edu.stanford.nlp.tagger.maxent.Extractors",
    "edu.stanford.nlp.tagger.maxent.RareExtractor",
    "edu.stanford.nlp.tagger.maxent.TaggerConfig",
    "java.util.HashMap",
    "java.util.HashSet",
    "java.util.Hashtable",
    "java.util.Map$Entry",
    "java.util.Properties",
  };

  /** A FilterInfo for a check of one class, as the filter sees it during deserialization */
  private static ObjectInputFilter.FilterInfo infoFor(Class<?> clazz) {
    return new ObjectInputFilter.FilterInfo() {
      @Override public Class<?> serialClass() { return clazz; }
      @Override public long arrayLength() { return clazz != null && clazz.isArray() ? 10 : -1; }
      @Override public long depth() { return 1; }
      @Override public long references() { return 1; }
      @Override public long streamBytes() { return 100; }
    };
  }

  private static ObjectInputFilter.Status check(Class<?> clazz) {
    return TaggerModelFilter.INSTANCE.checkInput(infoFor(clazz));
  }

  @Test
  public void testReleasedModelClassesAllowed() throws ClassNotFoundException {
    for (String name : RELEASED_MODEL_CLASSES) {
      assertEquals(ObjectInputFilter.Status.ALLOWED, check(Class.forName(name)), name);
    }
    assertEquals(ObjectInputFilter.Status.ALLOWED, check(double[].class));
    assertEquals(ObjectInputFilter.Status.ALLOWED, check(Extractor[].class));
  }

  /** Extractors which no released model uses are allowed, so new models with them still load */
  @Test
  public void testUnusedExtractorsAllowed() {
    Class<?>[] unused = {
      ExtractorSpanishGender.class, ExtractorFrenchNounSuffix.class, CtbSufDetector.class,
      ExtractorsConjunction.class, ExtractorCapLCSeen.class, CWordBooleanExtractor.class,
      ExtractorFrames.ExtractorThreeTags.class, ExtractorVerbalVBNZero.class,
    };
    for (Class<?> clazz : unused) {
      assertEquals(ObjectInputFilter.Status.ALLOWED, check(clazz), clazz.getName());
    }
  }

  @Test
  public void testOtherClassesRejected() throws ClassNotFoundException {
    String[] others = {
      "java.util.ArrayList", "java.util.PriorityQueue", "java.io.File", "java.net.URL",
      "java.lang.Object", "javax.management.BadAttributeValueExpException",
      "edu.stanford.nlp.tagger.maxent.MaxentTagger",
    };
    for (String name : others) {
      assertEquals(ObjectInputFilter.Status.REJECTED, check(Class.forName(name)), name);
    }
    assertEquals(ObjectInputFilter.Status.REJECTED, check(Object[].class));
    // checks of the stream's size or depth have no class, and no limits are set
    assertEquals(ObjectInputFilter.Status.UNDECIDED, check(null));
  }

  @Test
  public void testConfigRoundTrip() throws IOException, ClassNotFoundException {
    // with trainFile set, TaggerConfig does not try to read an existing model
    Properties props = new Properties();
    props.setProperty("model", "not-read.tagger");
    props.setProperty("trainFile", "not-read.txt");
    props.setProperty("arch", "words(-1,1),order(1)");
    props.setProperty("lang", "english");
    TaggerConfig config = new TaggerConfig(props);

    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    config.saveConfig(bytes);
    TaggerConfig read = TaggerConfig.readConfig(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    assertEquals(config.getArch(), read.getArch());
    assertEquals(config.getLang(), read.getLang());
  }

  /** A model whose config stream holds some other class is refused before it is deserialized */
  @Test
  public void testConfigRejectsOtherClasses() throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ObjectOutputStream oos = new ObjectOutputStream(bytes)) {
      oos.writeObject(new ArrayList<>(Arrays.asList("a", "b")));
    }
    InvalidClassException e = assertThrows(InvalidClassException.class,
      () -> TaggerConfig.readConfig(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
    assertTrue(e.getMessage().contains("REJECTED"), e.getMessage());
  }

  private static byte[] serialize(Object object) throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ObjectOutputStream oos = new ObjectOutputStream(bytes)) {
      oos.writeObject(object);
    }
    return bytes.toByteArray();
  }

  @Test
  public void testLambdasFilter() throws IOException {
    double[] lambdas = { 0.5, -1.25, 3.0 };
    double[] read = LambdaSolve.read_lambdas(new DataInputStream(new ByteArrayInputStream(serialize(lambdas))));
    assertArrayEquals(lambdas, read);

    byte[] list = serialize(new ArrayList<>(Arrays.asList(1.0, 2.0)));
    RuntimeIOException e = assertThrows(RuntimeIOException.class,
      () -> LambdaSolve.read_lambdas(new DataInputStream(new ByteArrayInputStream(list))));
    assertTrue(e.getCause() instanceof InvalidClassException, String.valueOf(e.getCause()));

    byte[] boxed = serialize(new Double[] { 1.0, 2.0 });
    e = assertThrows(RuntimeIOException.class,
      () -> LambdaSolve.read_lambdas(new DataInputStream(new ByteArrayInputStream(boxed))));
    assertTrue(e.getCause() instanceof InvalidClassException, String.valueOf(e.getCause()));
  }
}
