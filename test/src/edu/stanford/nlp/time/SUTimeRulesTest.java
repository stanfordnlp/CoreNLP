package edu.stanford.nlp.time;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

import org.junit.BeforeClass;
import org.junit.Test;

import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.pipeline.Annotation;
import edu.stanford.nlp.pipeline.AnnotationPipeline;
import edu.stanford.nlp.pipeline.StanfordCoreNLP;
import edu.stanford.nlp.util.CoreMap;
import edu.stanford.nlp.util.PropertiesUtils;

/**
 * Tests the English SUTime rules from text to TIMEX values.
 * <br>
 * The rules are read from the source tree, and there are no POS tags, so
 * this does not need any models.
 */
public class SUTimeRulesTest {

  private static final String RULES = "src/edu/stanford/nlp/time/rules/";

  private static AnnotationPipeline pipeline;

  @BeforeClass
  public static void setUp() {
    Properties props = PropertiesUtils.asProperties("sutime.rules", RULES + "defs.sutime.txt," + RULES + "english.sutime.txt",
                                                    "sutime.binders", "0");
    pipeline = new AnnotationPipeline();
    pipeline.addAnnotator(new StanfordCoreNLP(PropertiesUtils.asProperties("annotators", "tokenize")));
    pipeline.addAnnotator(new TimeAnnotator("sutime", props));
  }

  /** Checks the time expressions in the text, each written as {@code words=value} */
  private static void checkTimes(String text, String... expected) {
    Annotation annotation = new Annotation(text);
    annotation.set(CoreAnnotations.DocDateAnnotation.class, "2013-07-14");
    pipeline.annotate(annotation);
    List<String> times = new ArrayList<>();
    for (CoreMap time : annotation.get(TimeAnnotations.TimexAnnotations.class)) {
      times.add(time.get(CoreAnnotations.TextAnnotation.class) + "=" + time.get(TimeAnnotations.TimexAnnotation.class).value());
    }
    assertEquals(text, Arrays.asList(expected), times);
  }

  /** The rule for these words calls a method on a regex match, https://github.com/stanfordnlp/CoreNLP/issues/1137 */
  @Test
  public void testPeriodicSets() {
    checkTimes("The annual lean season is unusually long.", "annual=P1Y");
    checkTimes("There are monthly meetings and a biweekly call.", "monthly=P1M", "biweekly=P2W");
    checkTimes("The newspaper is published daily.", "daily=P1D");
  }

  /**
   * A future tense affects later sentences, but not other documents.
   * https://github.com/stanfordnlp/CoreNLP/issues/1061
   */
  @Test
  public void testDocumentsAreIndependent() {
    checkTimes("The office is closed Friday.", "Friday=2013-07-12");
    checkTimes("We will meet Friday. The office is closed Friday.", "Friday=2013-07-19", "Friday=2013-07-19");
    checkTimes("The office is closed Friday.", "Friday=2013-07-12");
    checkTimes("The office is closed Friday. We will meet Friday.", "Friday=2013-07-12", "Friday=2013-07-19");
    checkTimes("The office is closed Friday.", "Friday=2013-07-12");
  }

  /** Decades written as words should work with or without "the" */
  @Test
  public void testDecades() {
    checkTimes("Nineties music is back.", "Nineties=199X");
    checkTimes("She retired in the nineties.", "the nineties=199X");
    checkTimes("The Sixties were turbulent.", "The Sixties=196X");
    checkTimes("Nineteen nineties music is back.", "Nineteen nineties=199X");
    checkTimes("She retired in the nineteen nineties.", "the nineteen nineties=199X");
    checkTimes("The bridge was built in the eighteen sixties.", "the eighteen sixties=186X");
  }
}
