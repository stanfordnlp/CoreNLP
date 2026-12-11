package edu.stanford.nlp.coref;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.text.DecimalFormat;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import edu.stanford.nlp.util.StringUtils;
import edu.stanford.nlp.util.logging.Redwood;

/**
 * Runs a coref system on CoNLL data and checks that its final CoNLL
 * score is at least the expected score.  Each subclass benchmarks one
 * coref properties file.
 */
public abstract class CorefBenchmark {

  private final Redwood.RedwoodChannels logger = Redwood.channels(getClass());

  /** Name of the benchmark, for the log */
  private final String testName;
  /** Properties file for the coref system */
  private final String propertiesPath;
  /** The test fails if the final CoNLL score is lower than this */
  private final double expectedF1Score;

  /** The coref system's CoNLL output, which JUnit deletes after the test */
  @TempDir
  Path workDir;

  private Properties props;
  private CorefSystem corefSystem;

  protected CorefBenchmark(String testName, String propertiesPath, double expectedF1Score) {
    this.testName = testName;
    this.propertiesPath = propertiesPath;
    this.expectedF1Score = expectedF1Score;
  }

  @BeforeEach
  public void setUp() throws Exception {
    String[] corefArgs = { "-props", propertiesPath };
    props = StringUtils.argsToProperties(corefArgs);
    props.setProperty("coref.conllOutputPath", conllOutputPath());

    corefSystem = new CorefSystem(props);
  }

  /** The CoNLL output path given to the coref system and the scorer: workDir, with a trailing slash */
  private String conllOutputPath() {
    return workDir.toAbsolutePath() + "/";
  }

  @Test
  public void testCoref() throws Exception {
    corefSystem.runOnConll(props);
    double finalConllScore =
            CorefScorer.getFinalConllScoreFromOutputDir(conllOutputPath(), CorefProperties.getScorerPath(props));
    logger.log("---");
    logger.log(testName);
    logger.log(
            "Final conll score ((muc+bcub+ceafe)/3) = " + (
                    new DecimalFormat("#.##")).format(finalConllScore));
    assertTrue(finalConllScore >= expectedF1Score,
               "CoNLL score below threshold: " + finalConllScore + " < " + expectedF1Score);
  }
}
