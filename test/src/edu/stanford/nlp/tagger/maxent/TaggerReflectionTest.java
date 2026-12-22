package edu.stanford.nlp.tagger.maxent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import edu.stanford.nlp.ling.HasWord;
import edu.stanford.nlp.process.TokenizerFactory;
import edu.stanford.nlp.util.ReflectionLoading;

/**
 * The tagger creates some classes by name, from its arch string or its configuration,
 * which can come from a model file.  Each checks the class's type before running any of
 * its code.  The classes here record whether their code ran, in fields of the test class,
 * so that checking those fields does not itself initialize them.
 */
public class TaggerReflectionTest {

  static volatile boolean notAnExtractorConstructed = false;
  static volatile boolean notAFunctionConstructed = false;
  static volatile boolean notATokenizerFactoryInitialized = false;

  public static class NotAnExtractor {
    public NotAnExtractor() {
      notAnExtractorConstructed = true;
    }
  }

  public static class NotAFunction {
    public NotAFunction() {
      notAFunctionConstructed = true;
    }
  }

  public static class NotATokenizerFactory {
    static {
      notATokenizerFactoryInitialized = true;
    }

    public static Object newTokenizerFactory() {
      return null;
    }
  }

  /** The cause of a wrapped exception should be the type check's refusal */
  private static void assertRefusedByTypeCheck(Throwable e) {
    while (e != null && !(e instanceof ReflectionLoading.ReflectionLoadingException)) {
      e = e.getCause();
    }
    assertNotNull(e, "expected a ReflectionLoadingException");
    assertTrue(e.getMessage().contains("not a subtype"), e.getMessage());
  }

  @Test
  public void testExtractorFrames() {
    RuntimeException e = assertThrows(RuntimeException.class,
      () -> ExtractorFrames.getExtractorFrames("words(-1,1),extractor(" + NotAnExtractor.class.getName() + ")"));
    assertRefusedByTypeCheck(e);
    assertFalse(notAnExtractorConstructed);

    Extractor[] extractors = ExtractorFrames.getExtractorFrames("extractor(edu.stanford.nlp.tagger.maxent.ExtractorNumeric)");
    assertEquals(1, extractors.length);
    assertTrue(extractors[0] instanceof ExtractorNumeric);
  }

  @Test
  public void testExtractorFramesRare() {
    RuntimeException e = assertThrows(RuntimeException.class,
      () -> ExtractorFramesRare.getExtractorFramesRare("rareExtractor(" + NotAnExtractor.class.getName() + ")", new TTags()));
    assertRefusedByTypeCheck(e);
    assertFalse(notAnExtractorConstructed);

    Extractor[] extractors = ExtractorFramesRare.getExtractorFramesRare("rareExtractor(edu.stanford.nlp.tagger.maxent.ExtractorNumeric)", new TTags());
    assertEquals(1, extractors.length);
    assertTrue(extractors[0] instanceof ExtractorNumeric);
  }

  @Test
  public void testWordFunction() {
    ReflectionLoading.ReflectionLoadingException e = assertThrows(ReflectionLoading.ReflectionLoadingException.class,
      () -> MaxentTagger.loadWordFunction(NotAFunction.class.getName()));
    assertRefusedByTypeCheck(e);
    assertFalse(notAFunctionConstructed);

    Function<String, String> function = MaxentTagger.loadWordFunction("edu.stanford.nlp.process.LowercaseFunction");
    assertEquals("dog", function.apply("DOG"));
  }

  @Test
  public void testTokenizerFactory() {
    RuntimeException e = assertThrows(RuntimeException.class,
      () -> MaxentTagger.chooseTokenizerFactory(true, NotATokenizerFactory.class.getName(), "", false));
    assertRefusedByTypeCheck(e);
    assertFalse(notATokenizerFactoryInitialized);

    TokenizerFactory<? extends HasWord> factory =
      MaxentTagger.chooseTokenizerFactory(true, "edu.stanford.nlp.process.WhitespaceTokenizer$WhitespaceTokenizerFactory", "", false);
    assertNotNull(factory);
  }

  private static List<String> tokenize(TokenizerFactory<? extends HasWord> factory, String text) {
    return factory.getTokenizer(new StringReader(text)).tokenize().stream().map(HasWord::word).collect(Collectors.toList());
  }

  /**
   * tokenizerOptions are passed to a tokenizerFactory loaded by name.
   * WhitespaceTokenizer only returns newlines as tokens when tokenizeNLs is set.
   */
  @Test
  public void testTokenizerFactoryOptions() {
    String factoryName = "edu.stanford.nlp.process.WhitespaceTokenizer$WhitespaceTokenizerFactory";
    String text = "a b\nc";

    TokenizerFactory<? extends HasWord> factory = MaxentTagger.chooseTokenizerFactory(true, factoryName, "", false);
    assertEquals(List.of("a", "b", "c"), tokenize(factory, text));

    factory = MaxentTagger.chooseTokenizerFactory(true, factoryName, "tokenizeNLs=true", false);
    List<String> words = tokenize(factory, text);
    assertEquals(4, words.size(), "Expected a newline token in " + words);
  }
}
