package edu.stanford.nlp.pipeline;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.util.PropertiesUtils;
import edu.stanford.nlp.util.ReflectionLoading;

/**
 * Test some of the utility functions in {@link StanfordCoreNLP}.
 *
 * @author Gabor Angeli
 */
public class StanfordCoreNLPTest {

  @Rule
  public TemporaryFolder tempFolder = new TemporaryFolder();

  @Test
  public void testPrereqAnnotatorsBasic() {
    assertEquals("tokenize,parse",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"parse"}, new Properties()));
    assertEquals("tokenize,pos,depparse",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"depparse"}, new Properties()));
    assertEquals("tokenize,pos,depparse",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"depparse", "tokenize"}, new Properties()));
    assertEquals("tokenize,pos,lemma,depparse,natlog",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"natlog", "tokenize"}, new Properties()));
  }

  @Test
  public void testPrereqAnnotatorsOrderPreserving() {
    assertEquals("tokenize,pos,lemma,depparse,natlog",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"lemma", "depparse", "natlog"}, new Properties()));
    assertEquals("tokenize,pos,depparse,lemma,natlog",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"depparse", "lemma", "natlog"}, new Properties()));
    assertEquals("tokenize,pos,lemma,ner,regexner",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"ner", "regexner"}, new Properties()));
    assertEquals("tokenize,pos,lemma,ner,depparse",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"ner", "depparse"}, new Properties()));
    assertEquals("tokenize,pos,lemma,depparse,ner",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"depparse", "ner"}, new Properties()));
  }


  @Test
  public void testPrereqAnnotatorsRegexNERAfterNER() {
    assertEquals("tokenize,pos,lemma,ner,regexner",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"regexner", "ner"}, new Properties()));
  }


  @Test
  public void testPrereqAnnotatorsCorefBeforeOpenIE() {
    assertEquals("tokenize,pos,lemma,depparse,natlog,ner,coref,openie",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"openie", "coref"}, new Properties()));
    assertEquals("tokenize,pos,lemma,ner,depparse,natlog,coref,openie",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"coref", "openie"}, new Properties()));
  }


  @Test
  public void testPrereqAnnotatorsCoref() {
    Properties props = new Properties();
    assertEquals("tokenize,pos,lemma,ner,depparse,coref",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"coref"}, props));
    assertEquals("dep", props.getProperty("coref.md.type", ""));
  }


  @Test
  public void testPrereqAnnotatorsCorefWithParse() {
    Properties props = new Properties();
    assertEquals("tokenize,parse,lemma,ner,coref",
        StanfordCoreNLP.ensurePrerequisiteAnnotators(new String[]{"parse","coref"}, props));
    assertEquals("__empty__", props.getProperty("coref.md.type", "__empty__"));
  }

  // Test a couple use cases of removing the cleanxml annotator from
  // requested annotator lists
  @Test
  public void testUnifyTokenizer() {
    String[] inputs =   {"tokenize,cleanxml",
                         "tokenize",
                         "tokenize,cleanxml,",
                         "tokenize,cleanxml,pos",
                         "tokenize,cleanxml  ,pos",
                         "tokenize,   cleanxml  ,pos",
                         "cleanxml,pos"};
    String[] expected = {"tokenize",
                         "tokenize",
                         "tokenize,",
                         "tokenize,pos",
                         "tokenize,pos",
                         "tokenize,   pos",
                         "cleanxml,pos"};
    boolean[] option =  {true,
                         false,
                         true,
                         true,
                         true,
                         true,
                         false};
    assertEquals(inputs.length, expected.length);
    assertEquals(inputs.length, option.length);
    for (int i = 0; i < inputs.length; ++i) {
      Properties props = new Properties();
      props.setProperty("annotators", inputs[i]);
      StanfordCoreNLP.unifyTokenizeProperty(props, "cleanxml", "tokenize.cleanxml");
      assertEquals(expected[i], props.getProperty("annotators"));
      assertEquals(option[i], PropertiesUtils.getBool(props, "tokenize.cleanxml", false));
    }
  }

  private static List<String> cleanXmlWords(String text, String... extraProperties) {
    Properties props = PropertiesUtils.asProperties(extraProperties);
    props.setProperty("annotators", "tokenize,cleanxml,ssplit");
    Annotation annotation = new Annotation(text);
    new StanfordCoreNLP(props).annotate(annotation);
    return annotation.get(CoreAnnotations.TokensAnnotation.class).stream()
      .map(CoreLabel::word).collect(Collectors.toList());
  }

  /**
   * Annotators are cached and reused between pipelines.  The clean properties are
   * used by the tokenize annotator, so pipelines where those properties
   * are different must not share a tokenize annotator.
   */
  @Test
  public void testCleanXmlPropertiesNotShared() {
    String text = "<p>keep this</p> <foo>and that</foo>";
    assertEquals(List.of("keep", "this", "and", "that"), cleanXmlWords(text));
    assertEquals(List.of("keep", "this"), cleanXmlWords(text, "clean.xmltags", "p"));
    assertEquals(List.of("and", "that"), cleanXmlWords(text, "clean.xmltags", "foo"));
    assertEquals(List.of("keep", "this", "and", "that"), cleanXmlWords(text));
  }

  /**
   * The cache signature of tokenize must reflect each family of properties it uses,
   * and must not change because of properties it does not use.
   */
  @Test
  public void testTokenizeSignature() {
    String[] used = { "tokenize.options", "ssplit.newlineIsSentenceBreak", "segment.model",
                      "clean.xmltags", "cdc_tokenize.model" };
    String signature = PropertiesUtils.getSignature("tokenize", new Properties());
    for (String property : used) {
      assertNotEquals(property + " should be part of the tokenize signature", signature,
                      PropertiesUtils.getSignature("tokenize", PropertiesUtils.asProperties(property, "foo")));
    }
    assertEquals(signature,
                 PropertiesUtils.getSignature("tokenize", PropertiesUtils.asProperties("pos.model", "foo")));
  }

  /**
   * customAnnotatorClass must name an Annotator.  Otherwise the class is refused before any
   * constructor runs: java.io.FileOutputStream would be called with the annotator name
   * and truncate that file.
   */
  @Test
  public void testCustomAnnotatorMustBeAnnotator() throws IOException {
    File victim = tempFolder.newFile("victim.txt");
    Files.write(victim.toPath(), "important data".getBytes(StandardCharsets.UTF_8));
    String victimPath = victim.getAbsolutePath();

    Properties props = new Properties();
    props.setProperty("annotators", "tokenize," + victimPath);
    props.setProperty("customAnnotatorClass." + victimPath, "java.io.FileOutputStream");
    try {
      new StanfordCoreNLP(props);
      fail("Expected a ReflectionLoadingException");
    } catch (ReflectionLoading.ReflectionLoadingException e) {
      assertTrue(e.getMessage(), e.getMessage().contains("not a subtype"));
    }
    assertEquals("important data", new String(Files.readAllBytes(victim.toPath()), StandardCharsets.UTF_8));
  }

  /** Runs a pipeline on one file, writing to the same directory, and returns the output file */
  private static File annotateFile(File input, String extension, String... args) throws IOException {
    Properties props = PropertiesUtils.asProperties(args);
    props.setProperty("outputDirectory", input.getParent());
    new StanfordCoreNLP(props).processFiles(Collections.singletonList(input), false, Optional.empty());
    return new File(input.getPath() + extension);
  }

  /** If there is a directory in the filelist, the files in that directory should be annotated */
  @Test
  public void testFileListWithDirectory() throws IOException {
    File inputDir = tempFolder.newFolder("in");
    Files.write(new File(inputDir, "inner.txt").toPath(), "Hello there.".getBytes(StandardCharsets.UTF_8));
    Files.write(new File(inputDir, "inner.dat").toPath(), "Not this one.".getBytes(StandardCharsets.UTF_8));
    File plain = tempFolder.newFile("plain.txt");
    Files.write(plain.toPath(), "Goodbye.".getBytes(StandardCharsets.UTF_8));
    File list = tempFolder.newFile("list.txt");
    Files.write(list.toPath(), Arrays.asList(inputDir.getPath(), plain.getPath()), StandardCharsets.UTF_8);

    File outputDir = tempFolder.newFolder("out");
    new StanfordCoreNLP(PropertiesUtils.asProperties("annotators", "tokenize", "outputFormat", "conll",
                                                     "filelist", list.getPath(), "extension", ".txt",
                                                     "outputDirectory", outputDir.getPath())).run();
    String[] outputs = outputDir.list();
    Arrays.sort(outputs);
    assertArrayEquals(new String[]{ "inner.txt.conll", "plain.txt.conll" }, outputs);
  }

  /**
   * Tokenizes a document, writes it in the serialized format using the output serializer, and reads it
   * back in using the input serializer.  A serializer of null means to use the default.
   * The pipeline which reads the file does not have a tokenizer, so the tokens have to come from the file.
   */
  private void checkSerializedFile(String outputSerializer, String inputSerializer) throws IOException {
    File input = tempFolder.newFile("input.txt");
    Files.write(input.toPath(), "Hello there.".getBytes(StandardCharsets.UTF_8));
    File serialized = outputSerializer == null ?
      annotateFile(input, ".ser.gz", "annotators", "tokenize", "outputFormat", "serialized") :
      annotateFile(input, ".ser.gz", "annotators", "tokenize", "outputFormat", "serialized", "outputSerializer", outputSerializer);
    File output = inputSerializer == null ?
      annotateFile(serialized, ".conll", "annotators", "docdate", "outputFormat", "conll") :
      annotateFile(serialized, ".conll", "annotators", "docdate", "outputFormat", "conll", "inputSerializer", inputSerializer);
    List<String> words = new ArrayList<>();
    for (String line : Files.readAllLines(output.toPath(), StandardCharsets.UTF_8)) {
      if (!line.isEmpty()) {
        words.add(line.split("\t")[1]);
      }
    }
    assertEquals(Arrays.asList("Hello", "there", "."), words);
  }

  /** With the default settings, a pipeline should be able to read the serialized files it writes */
  @Test
  public void testReadSerializedFile() throws IOException {
    checkSerializedFile(null, null);
  }

  @Test
  public void testReadGenericSerializedFile() throws IOException {
    checkSerializedFile(GenericAnnotationSerializer.class.getName(), GenericAnnotationSerializer.class.getName());
  }

}
