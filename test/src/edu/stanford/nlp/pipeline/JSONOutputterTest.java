package edu.stanford.nlp.pipeline;

import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.neural.rnn.RNNCoreAnnotations;
import edu.stanford.nlp.sentiment.SentimentCoreAnnotations;
import edu.stanford.nlp.trees.LabeledScoredTreeReaderFactory;
import edu.stanford.nlp.trees.Tree;
import edu.stanford.nlp.util.CoreMap;
import edu.stanford.nlp.util.PropertiesUtils;
import edu.stanford.nlp.util.StringUtils;

import org.ejml.simple.SimpleMatrix;
import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * A test for {@link edu.stanford.nlp.pipeline.JSONOutputter}.
 *
 * @author Gabor Angeli
 */
public class JSONOutputterTest {


  // -----
  // BEGIN TESTS FOR JSON WRITING
  // -----

  private static String indent(String in) { return in.replace("\t", JSONOutputter.INDENT_CHAR); }

  private static void testEscape(String input, String expected) {
    Assert.assertEquals(1, input.length());  // make sure I'm escaping right
    Assert.assertEquals(2, expected.length());  // make sure I'm escaping right
    Assert.assertEquals(expected, StringUtils.escapeJsonString(input));
  }

  private static void testNoEscape(String input, String expected) {
    Assert.assertEquals(1, input.length());  // make sure I'm escaping right
    Assert.assertEquals(1, expected.length());  // make sure I'm escaping right
    Assert.assertEquals(expected, StringUtils.escapeJsonString(input));
  }

  @Test
  public void testSanitizeJSONString() {
    testEscape("\b", "\\b");
    testEscape("\f", "\\f");
    testEscape("\n", "\\n");
    testEscape("\r", "\\r");
    testEscape("\t", "\\t");
    testNoEscape("'", "'");
    testNoEscape("/", "/");
    testNoEscape("-", "-");
    testEscape("\"", "\\\"");
    testEscape("\\", "\\\\");
    Assert.assertEquals("\\\\b", StringUtils.escapeJsonString("\\b"));
  }

  @Test
  public void testSimpleJSON() {
    Assert.assertEquals(indent("{\n\t\"foo\": \"bar\"\n}"),
            JSONOutputter.JSONWriter.objectToJSON((JSONOutputter.Writer writer) -> writer.set("foo", "bar")));
    Assert.assertEquals(indent("{\n\t\"foo\": \"bar\",\n\t\"baz\": \"hazzah\"\n}"),
            JSONOutputter.JSONWriter.objectToJSON((JSONOutputter.Writer writer) -> {
              writer.set("foo", "bar");
              writer.set("baz", "hazzah");
            }));
  }

  @Test
  public void testCollectionJSON() {
    Assert.assertEquals(indent("{\n\t\"foo\": [\n\t\t\"bar\",\n\t\t\"baz\"\n\t]\n}"),
            JSONOutputter.JSONWriter.objectToJSON((JSONOutputter.Writer writer) -> writer.set("foo", Arrays.asList("bar", "baz"))));

  }

  /** Json numbers always look like 1234.5, regardless of how the user's language writes them */
  @Test
  public void testNumbers() {
    Locale original = Locale.getDefault();
    try {
      // German uses a decimal comma, and Egyptian Arabic also has different digits
      for (String locale : new String[] { "en-US", "de-DE", "ar-EG" }) {
        Locale.setDefault(Locale.forLanguageTag(locale));
        Assert.assertEquals(locale, indent("{\n\t\"double\": 0.90661984850769,\n\t\"float\": -0.25,\n\t\"large\": 1234567.5,\n\t\"int\": 12345\n}"),
                JSONOutputter.JSONWriter.objectToJSON((JSONOutputter.Writer writer) -> {
                  writer.set("double", 0.90661984850769);
                  writer.set("float", -0.25f);
                  writer.set("large", 1234567.5);
                  writer.set("int", 12345);
                }));
      }
    } finally {
      Locale.setDefault(original);
    }
  }

  @Test
  public void testNestedJSON() {
    Assert.assertEquals(indent("{\n\t\"foo\": {\n\t\t\"bar\": \"baz\"\n\t}\n}"),
            JSONOutputter.JSONWriter.objectToJSON((JSONOutputter.Writer writer) -> writer.set("foo", (Consumer<JSONOutputter.Writer>) writer1 -> writer1.set("bar", "baz"))));
  }

  @Test
  public void testComplexJSON() {
    Assert.assertEquals(indent("{\n\t\"1.1\": {\n\t\t\"2.1\": [\n\t\t\t\"a\",\n\t\t\t\"b\",\n\t\t\t{\n\t\t\t\t\"3.1\": \"v3.1\"\n\t\t\t}\n\t\t],\n\t\t\"2.2\": \"v2.2\"\n\t}\n}"),
            JSONOutputter.JSONWriter.objectToJSON((JSONOutputter.Writer l1) -> l1.set("1.1", (Consumer<JSONOutputter.Writer>) l2 -> {
              l2.set("2.1", Arrays.asList(
                      "a",
                      "b",
                      (Consumer<JSONOutputter.Writer>) l3 -> l3.set("3.1", "v3.1")
              ));
              l2.set("2.2", "v2.2");
            })));
  }

  // -----
  // BEGIN TESTS FOR ANNOTATION WRITING
  // -----


  @Test
  public void testSimpleDocument() throws IOException {
    Annotation ann = new Annotation("JSON is neat. Better than XML.");
    StanfordCoreNLP pipeline = new StanfordCoreNLP(PropertiesUtils.asProperties("annotators", "tokenize, ssplit"));
    pipeline.annotate(ann);
    String actual = new JSONOutputter().print(ann);
    String expected = indent(
        "{\n" +
        "\t\"sentences\": [\n" +
        "\t\t{\n" +
        "\t\t\t\"index\": 0,\n" +
        "\t\t\t\"tokens\": [\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 1,\n" +
        "\t\t\t\t\t\"word\": \"JSON\",\n" +
        "\t\t\t\t\t\"originalText\": \"JSON\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 0,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 4,\n" +
        "\t\t\t\t\t\"before\": \"\",\n" +
        "\t\t\t\t\t\"after\": \" \"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 2,\n" +
        "\t\t\t\t\t\"word\": \"is\",\n" +
        "\t\t\t\t\t\"originalText\": \"is\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 5,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 7,\n" +
        "\t\t\t\t\t\"before\": \" \",\n" +
        "\t\t\t\t\t\"after\": \" \"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 3,\n" +
        "\t\t\t\t\t\"word\": \"neat\",\n" +
        "\t\t\t\t\t\"originalText\": \"neat\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 8,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 12,\n" +
        "\t\t\t\t\t\"before\": \" \",\n" +
        "\t\t\t\t\t\"after\": \"\"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 4,\n" +
        "\t\t\t\t\t\"word\": \".\",\n" +
        "\t\t\t\t\t\"originalText\": \".\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 12,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 13,\n" +
        "\t\t\t\t\t\"before\": \"\",\n" +
        "\t\t\t\t\t\"after\": \" \"\n" +
        "\t\t\t\t}\n" +
        "\t\t\t]\n" +
        "\t\t},\n" +
        "\t\t{\n" +
        "\t\t\t\"index\": 1,\n" +
        "\t\t\t\"tokens\": [\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 1,\n" +
        "\t\t\t\t\t\"word\": \"Better\",\n" +
        "\t\t\t\t\t\"originalText\": \"Better\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 14,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 20,\n" +
        "\t\t\t\t\t\"before\": \" \",\n" +
        "\t\t\t\t\t\"after\": \" \"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 2,\n" +
        "\t\t\t\t\t\"word\": \"than\",\n" +
        "\t\t\t\t\t\"originalText\": \"than\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 21,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 25,\n" +
        "\t\t\t\t\t\"before\": \" \",\n" +
        "\t\t\t\t\t\"after\": \" \"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 3,\n" +
        "\t\t\t\t\t\"word\": \"XML\",\n" +
        "\t\t\t\t\t\"originalText\": \"XML\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 26,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 29,\n" +
        "\t\t\t\t\t\"before\": \" \",\n" +
        "\t\t\t\t\t\"after\": \"\"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 4,\n" +
        "\t\t\t\t\t\"word\": \".\",\n" +
        "\t\t\t\t\t\"originalText\": \".\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 29,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 30,\n" +
        "\t\t\t\t\t\"before\": \"\",\n" +
        "\t\t\t\t\t\"after\": \"\"\n" +
        "\t\t\t\t}\n" +
        "\t\t\t]\n" +
        "\t\t}\n" +
        "\t]\n" +
        "}\n");

    Assert.assertEquals(expected, actual);
  }

  /** Test with codepoints - could refactor, but meh */
  @Test
  public void testCodepointDocument() throws IOException {
    Annotation ann = new Annotation("JSON is neat. Better than 😺.");
    StanfordCoreNLP pipeline = new StanfordCoreNLP(PropertiesUtils.asProperties("annotators", "tokenize", "tokenize.codepoint", "true"));
    pipeline.annotate(ann);
    String actual = new JSONOutputter().print(ann);
    String expected = indent(
        "{\n" +
        "\t\"sentences\": [\n" +
        "\t\t{\n" +
        "\t\t\t\"index\": 0,\n" +
        "\t\t\t\"tokens\": [\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 1,\n" +
        "\t\t\t\t\t\"word\": \"JSON\",\n" +
        "\t\t\t\t\t\"originalText\": \"JSON\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 0,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 4,\n" +
        "\t\t\t\t\t\"codepointOffsetBegin\": 0,\n" +
        "\t\t\t\t\t\"codepointOffsetEnd\": 4,\n" +
        "\t\t\t\t\t\"before\": \"\",\n" +
        "\t\t\t\t\t\"after\": \" \"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 2,\n" +
        "\t\t\t\t\t\"word\": \"is\",\n" +
        "\t\t\t\t\t\"originalText\": \"is\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 5,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 7,\n" +
        "\t\t\t\t\t\"codepointOffsetBegin\": 5,\n" +
        "\t\t\t\t\t\"codepointOffsetEnd\": 7,\n" +
        "\t\t\t\t\t\"before\": \" \",\n" +
        "\t\t\t\t\t\"after\": \" \"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 3,\n" +
        "\t\t\t\t\t\"word\": \"neat\",\n" +
        "\t\t\t\t\t\"originalText\": \"neat\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 8,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 12,\n" +
        "\t\t\t\t\t\"codepointOffsetBegin\": 8,\n" +
        "\t\t\t\t\t\"codepointOffsetEnd\": 12,\n" +
        "\t\t\t\t\t\"before\": \" \",\n" +
        "\t\t\t\t\t\"after\": \"\"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 4,\n" +
        "\t\t\t\t\t\"word\": \".\",\n" +
        "\t\t\t\t\t\"originalText\": \".\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 12,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 13,\n" +
        "\t\t\t\t\t\"codepointOffsetBegin\": 12,\n" +
        "\t\t\t\t\t\"codepointOffsetEnd\": 13,\n" +
        "\t\t\t\t\t\"before\": \"\",\n" +
        "\t\t\t\t\t\"after\": \" \"\n" +
        "\t\t\t\t}\n" +
        "\t\t\t]\n" +
        "\t\t},\n" +
        "\t\t{\n" +
        "\t\t\t\"index\": 1,\n" +
        "\t\t\t\"tokens\": [\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 1,\n" +
        "\t\t\t\t\t\"word\": \"Better\",\n" +
        "\t\t\t\t\t\"originalText\": \"Better\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 14,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 20,\n" +
        "\t\t\t\t\t\"codepointOffsetBegin\": 14,\n" +
        "\t\t\t\t\t\"codepointOffsetEnd\": 20,\n" +
        "\t\t\t\t\t\"before\": \" \",\n" +
        "\t\t\t\t\t\"after\": \" \"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 2,\n" +
        "\t\t\t\t\t\"word\": \"than\",\n" +
        "\t\t\t\t\t\"originalText\": \"than\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 21,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 25,\n" +
        "\t\t\t\t\t\"codepointOffsetBegin\": 21,\n" +
        "\t\t\t\t\t\"codepointOffsetEnd\": 25,\n" +
        "\t\t\t\t\t\"before\": \" \",\n" +
        "\t\t\t\t\t\"after\": \" \"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 3,\n" +
        "\t\t\t\t\t\"word\": \"😺\",\n" +
        "\t\t\t\t\t\"originalText\": \"😺\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 26,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 28,\n" +
        "\t\t\t\t\t\"codepointOffsetBegin\": 26,\n" +
        "\t\t\t\t\t\"codepointOffsetEnd\": 27,\n" +
        "\t\t\t\t\t\"before\": \" \",\n" +
        "\t\t\t\t\t\"after\": \"\"\n" +
        "\t\t\t\t},\n" +
        "\t\t\t\t{\n" +
        "\t\t\t\t\t\"index\": 4,\n" +
        "\t\t\t\t\t\"word\": \".\",\n" +
        "\t\t\t\t\t\"originalText\": \".\",\n" +
        "\t\t\t\t\t\"characterOffsetBegin\": 28,\n" +
        "\t\t\t\t\t\"characterOffsetEnd\": 29,\n" +
        "\t\t\t\t\t\"codepointOffsetBegin\": 27,\n" +
        "\t\t\t\t\t\"codepointOffsetEnd\": 28,\n" +
        "\t\t\t\t\t\"before\": \"\",\n" +
        "\t\t\t\t\t\"after\": \"\"\n" +
        "\t\t\t\t}\n" +
        "\t\t\t]\n" +
        "\t\t}\n" +
        "\t]\n" +
        "}\n");

    Assert.assertEquals(expected, actual);
  }


  /** The other outputters should also work without setting any options */
  @Test
  public void testDefaultOptions() throws IOException {
    Annotation document = new Annotation("JSON is neat.");
    new StanfordCoreNLP(PropertiesUtils.asProperties("annotators", "tokenize")).annotate(document);
    for (AnnotationOutputter outputter : new AnnotationOutputter[] { new TextOutputter(), new XMLOutputter(), new CoNLLOutputter() }) {
      String output = outputter.print(document);
      Assert.assertTrue(output, output.contains("neat"));
    }
  }

  /** Printing to a string should read the text with the same encoding which was used to write it */
  @Test
  public void testEncoding() throws IOException {
    String text = "caf\u00e9 \u72d0\u72f8";
    Annotation document = new Annotation(text);
    new StanfordCoreNLP(PropertiesUtils.asProperties("annotators", "tokenize")).annotate(document);
    for (String encoding : new String[] { "utf-8", "utf-16" }) {
      AnnotationOutputter.Options options = new AnnotationOutputter.Options(PropertiesUtils.asProperties("encoding", encoding));
      String output = new TextOutputter().print(document, options);
      Assert.assertTrue(encoding + ": " + output, output.contains(text));
    }
  }

  /** The probabilities in the sentiment tree should not depend on the user's locale, in either format */
  @Test
  public void testSentimentTreeLocale() throws IOException {
    Tree tree = Tree.valueOf("(ROOT good)", new LabeledScoredTreeReaderFactory(CoreLabel.factory()));
    CoreLabel label = (CoreLabel) tree.label();
    label.set(RNNCoreAnnotations.PredictedClass.class, 1);
    label.set(RNNCoreAnnotations.Predictions.class, new SimpleMatrix(new double[][] {{0.25}, {0.75}}));

    CoreMap sentence = new Annotation("good");
    sentence.set(CoreAnnotations.TokensAnnotation.class, Collections.singletonList(CoreLabel.wordFromString("good")));
    sentence.set(SentimentCoreAnnotations.SentimentAnnotatedTree.class, tree);
    sentence.set(SentimentCoreAnnotations.SentimentClass.class, "Positive");
    Annotation document = new Annotation("good");
    document.set(CoreAnnotations.SentencesAnnotation.class, Collections.singletonList(sentence));

    Locale original = Locale.getDefault();
    try {
      Locale.setDefault(Locale.GERMANY);
      for (AnnotationOutputter outputter : new AnnotationOutputter[] { new JSONOutputter(), new TextOutputter() }) {
        String output = outputter.print(document);
        Assert.assertTrue(output, output.contains("ROOT|sentiment=1|prob=0.750"));
      }
    } finally {
      Locale.setDefault(original);
    }
  }
}
