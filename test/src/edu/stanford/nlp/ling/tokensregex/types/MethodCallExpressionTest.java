package edu.stanford.nlp.ling.tokensregex.types;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Test;

import edu.stanford.nlp.ling.tokensregex.Env;
import edu.stanford.nlp.ling.tokensregex.TokenSequencePattern;

/**
 * Tests calling the methods of an object from a TokensRegex rule, such as {@code $0.foo("bar")}.
 */
public class MethodCallExpressionTest {

  private static final Env ENV = TokenSequencePattern.getNewEnv();

  private static Object call(Object object, String method, Object... args) {
    List<Expression> params = new ArrayList<>();
    for (Object arg : args) {
      params.add(new Expressions.PrimitiveValue<>("ARG", arg));
    }
    Expression expression = new Expressions.MethodCallExpression(method, new Expressions.PrimitiveValue<>("OBJECT", object), params);
    return expression.evaluate(ENV).get();
  }

  /** The class of the object returned by toMatchResult is private, but all of the methods of MatchResult should work */
  @Test
  public void testMatchResult() {
    Matcher matcher = Pattern.compile("(bi)?(week|month)ly( meeting)?").matcher("a biweekly call");
    assertTrue(matcher.find());
    MatchResult result = matcher.toMatchResult();
    assertEquals("biweekly", call(result, "group"));
    assertEquals("bi", call(result, "group", 1));
    assertEquals("week", call(result, "group", 2));
    assertNull(call(result, "group", 3));
    assertEquals(2, call(result, "start"));
    assertEquals(4, call(result, "start", 2));
    assertEquals(10, call(result, "end"));
    assertEquals(8, call(result, "end", 2));
    assertEquals(3, call(result, "groupCount"));
  }

  /** These collections also use classes which are not public */
  @Test
  public void testCollections() {
    for (List<String> list : Arrays.asList(Arrays.asList("a", "b"), List.of("a", "b"),
                                           Collections.unmodifiableList(new ArrayList<>(Arrays.asList("a", "b"))))) {
      assertEquals(2, call(list, "size"));
      assertEquals("b", call(list, "get", 1));
      assertEquals(true, call(list, "contains", "a"));
    }
  }

  @Test
  public void testPublicClass() {
    assertEquals("FOO", call("foo", "toUpperCase"));
    assertEquals("oo", call("foo", "substring", 1));
    // a static method
    assertEquals("5", call("foo", "valueOf", 5));
  }

  @Test
  public void testUnknownMethod() {
    try {
      call("foo", "bar");
      fail("Expected a SecurityException");
    } catch (SecurityException e) {
      assertTrue(e.getMessage(), e.getMessage().contains("the method bar of class java.lang.String"));
    }
  }

  @Test
  public void testWrongArguments() {
    try {
      call("foo", "substring", "bar");
      fail("Expected a RuntimeException");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage(), e.getMessage().contains("Cannot find method substring with matching arguments"));
    }
  }
}
