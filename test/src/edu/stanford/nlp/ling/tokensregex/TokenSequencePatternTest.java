package edu.stanford.nlp.ling.tokensregex;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import edu.stanford.nlp.ling.CoreLabel;

/**
 * Tests of compiling a {@link TokenSequencePattern} which do not need any models.
 */
public class TokenSequencePatternTest {

  private static final List<CoreLabel> FOO = Arrays.asList(CoreLabel.wordFromString("foo"));

  private static boolean matches(TokenSequencePattern pattern) {
    return pattern.matcher(FOO).matches();
  }

  /** An expression can change the settings used to compile a pattern, but only for its own environment */
  @Test
  public void testPatternsDoNotShareSettings() {
    // 2 is Pattern.CASE_INSENSITIVE
    String ignoreCase = "[ {{ word != Set(ENV, \"defaultStringPatternFlags\", 2) }} ]";
    assertTrue(matches(TokenSequencePattern.compile(ignoreCase)));
    assertFalse(matches(TokenSequencePattern.compile("/FOO/")));
    assertFalse(matches(TokenSequencePattern.compile(new String[] { "/FOO/" })));

    Env env = TokenSequencePattern.getNewEnv();
    assertFalse(matches(TokenSequencePattern.compile(env, "/FOO/")));
    assertTrue(matches(TokenSequencePattern.compile(env, ignoreCase)));
    assertTrue(matches(TokenSequencePattern.compile(env, "/FOO/")));
  }
}
