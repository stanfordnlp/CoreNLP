package edu.stanford.nlp.pipeline;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;

import edu.stanford.nlp.util.PropertiesUtils;

/**
 * Tests {@link InlineXMLOutputter}.  None of the annotators used here need models.
 *
 * @author John Bauer
 */
public class InlineXMLOutputterTest {

  private static final String TEXT = "Julia Gillard was born in Wales. She moved to Adelaide.";

  @Rule
  public TemporaryFolder tempFolder = new TemporaryFolder();

  /** Without entity mentions, the output should be just the tokens, with one sentence per line */
  @Test
  public void testNoEntityMentions() throws IOException {
    StanfordCoreNLP pipeline = new StanfordCoreNLP(PropertiesUtils.asProperties("annotators", "tokenize"));
    Annotation annotation = pipeline.process(TEXT);
    assertEquals("Julia Gillard was born in Wales .\nShe moved to Adelaide .\n",
                 new InlineXMLOutputter().print(annotation, pipeline));
  }

  /** Entity mentions of one or more tokens should be surrounded by tags */
  @Test
  public void testEntityMentions() throws IOException {
    File rules = tempFolder.newFile("rules.txt");
    Files.write(rules.toPath(),
                "Julia Gillard\tPERSON\nWales\tLOCATION\nAdelaide\tCITY\n".getBytes(StandardCharsets.UTF_8));
    StanfordCoreNLP pipeline = new StanfordCoreNLP(PropertiesUtils.asProperties(
        "annotators", "tokenize,regexner,entitymentions",
        "regexner.mapping", rules.getPath()));
    Annotation annotation = pipeline.process(TEXT);
    assertEquals("<PERSON>Julia Gillard</PERSON> was born in <LOCATION>Wales</LOCATION> .\n" +
                 "She moved to <CITY>Adelaide</CITY> .\n",
                 new InlineXMLOutputter().print(annotation, pipeline));
  }
}
