package edu.stanford.nlp.ling.tokensregex.types;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import edu.stanford.nlp.ling.tokensregex.TokenSequencePattern;

/**
 * Tests of {@code Format} and {@code Print} in a TokensRegex expression.
 */
public class FormatFunctionTest {

  private static Object call(String function, Object... args) {
    List<Expression> params = new ArrayList<>();
    for (Object arg : args) {
      params.add(new Expressions.PrimitiveValue<>("ARG", arg));
    }
    Value<?> result = new Expressions.FunctionCallExpression(function, params).evaluate(TokenSequencePattern.getNewEnv());
    return (result == null) ? null : result.get();
  }

  @Test
  public void testFormat() {
    // from the SUTime rules
    assertEquals("05", call("Format", "%02d", 5));
    assertEquals("-05XX", call("Format", "-%02dXX", 5));
    assertEquals("foo  |1.50|50%", call("Format", "%2$-5s|%1$.2f|50%%", 1.5, "foo"));
    assertEquals(999, call("Format", "%999d", 1).toString().length());
    // only a width is limited, not other numbers
    assertEquals("2000000000 100%2000000000", call("Format", "2000000000 %d%%2000000000", 100));
  }

  /** These would use a lot of memory, or all of it */
  @Test
  public void testHugeWidth() {
    String[] formats = { "%2000000000d", "%02000000000d", "%-2000000000d", "%1$2000000000d", "%% %d %1$1000d", "%.2000000000s", "%5.2000000000s" };
    for (String format : formats) {
      for (String function : new String[] { "Format", "Print" }) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> call(function, format, 1), format);
        assertTrue(e.getMessage().startsWith("Width or precision over 999"), e.getMessage());
      }
    }
  }

  /** The output of a program might be piped to something else, so debugging a rule should not add to it */
  @Test
  public void testPrintDoesNotUseStdout() {
    PrintStream stdout = System.out;
    ByteArrayOutputStream captured = new ByteArrayOutputStream();
    System.setOut(new PrintStream(captured, true));
    try {
      call("Print", "foo");
      call("Print", "%s%n%s", "foo", "bar");
    } finally {
      System.setOut(stdout);
    }
    assertEquals("", captured.toString());
  }
}
