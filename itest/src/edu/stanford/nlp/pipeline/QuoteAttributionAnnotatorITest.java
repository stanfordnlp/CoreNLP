package edu.stanford.nlp.pipeline;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Properties;
import junit.framework.TestCase;

import edu.stanford.nlp.io.RuntimeIOException;

public class QuoteAttributionAnnotatorITest extends TestCase {

  public String COREF_EXAMPLE = "Joe Smith decided to get lunch.  He said, \"I am going to order a pizza.\"";
  public String COREF_EXAMPLE_TWO =
      "Chris Anderson went to the store.  Chris said, \"I'd like to order that item.\"";
  public StanfordCoreNLP pipeline;


  @Override
  public void setUp() {
  }

  public void testCorefExample() {
    // set up pipeline
    Properties props = new Properties();
    props.setProperty("annotators", "tokenize,ssplit,pos,lemma,ner,depparse,coref,quote");
    pipeline = new StanfordCoreNLP(props);
    // set up annotations
    CoreDocument corefDocOne = new CoreDocument(COREF_EXAMPLE);
    CoreDocument corefDocTwo = new CoreDocument(COREF_EXAMPLE_TWO);
    // annotate
    pipeline.annotate(corefDocOne);
    pipeline.annotate(corefDocTwo);
    // check quote
    CoreQuote quoteOne = corefDocOne.quotes().get(0);
    CoreQuote quoteTwo = corefDocTwo.quotes().get(0);
    // quote one
    assertEquals("\"I am going to order a pizza.\"", quoteOne.text());
    assertEquals("Joe Smith", quoteOne.speaker().get());
    assertEquals("Joe Smith", quoteOne.canonicalSpeaker().get());
    assertEquals(1,corefDocOne.quotes().size());
    // quote two
    assertEquals("\"I'd like to order that item.\"", quoteTwo.text());
    assertEquals("Chris", quoteTwo.speaker().get());
    assertEquals("Chris Anderson", quoteTwo.canonicalSpeaker().get());
    assertEquals(1,corefDocTwo.quotes().size());
  }

  /** The speakers should use the names in the characters file, if there is one */
  public void testCharactersFile() throws IOException {
    File characters = File.createTempFile("characters", ".txt");
    try {
      Files.write(characters.toPath(),
                  "Joseph Smith;M;Joe Smith;Joe\nChristopher Anderson;M;Chris Anderson;Chris\n".getBytes(StandardCharsets.UTF_8));
      Properties props = new Properties();
      props.setProperty("annotators", "tokenize,ssplit,pos,lemma,ner,depparse,coref,quote");
      props.setProperty("quote.attribution.charactersPath", characters.getPath());
      pipeline = new StanfordCoreNLP(props);
      CoreDocument corefDocOne = new CoreDocument(COREF_EXAMPLE);
      CoreDocument corefDocTwo = new CoreDocument(COREF_EXAMPLE_TWO);
      pipeline.annotate(corefDocOne);
      pipeline.annotate(corefDocTwo);
      assertEquals("Joseph Smith", corefDocOne.quotes().get(0).speaker().get());
      assertEquals("Christopher Anderson", corefDocTwo.quotes().get(0).speaker().get());
    } finally {
      characters.delete();
    }
  }

  /** It should be an error if the characters file does not exist, not something to ignore */
  public void testMissingCharactersFile() {
    Properties props = new Properties();
    props.setProperty("charactersPath", "this/file/does/not/exist.txt");
    try {
      new QuoteAttributionAnnotator(props);
    } catch (RuntimeIOException e) {
      return;
    }
    fail("Expected a RuntimeIOException");
  }

}
