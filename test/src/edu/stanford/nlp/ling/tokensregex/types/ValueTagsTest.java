package edu.stanford.nlp.ling.tokensregex.types;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.HashMap;

import org.junit.jupiter.api.Test;

import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.ling.tokensregex.Env;
import edu.stanford.nlp.ling.tokensregex.TokenSequencePattern;

/**
 * Tests of the tags which {@code VTag} puts on values.
 */
public class ValueTagsTest {

  private static final Env ENV = TokenSequencePattern.getNewEnv();

  private static Value<?> value(Object object) {
    return new Expressions.PrimitiveValue<>("TEST", object);
  }

  private static Value<?> call(String function, Expression... args) {
    return new Expressions.FunctionCallExpression(function, Arrays.asList(args)).evaluate(ENV);
  }

  /** One pattern should not be able to leave something for another pattern to find */
  @Test
  public void testConstantsAreNotTagged() {
    for (String name : new String[] { "TRUE", "FALSE", "NIL" }) {
      String pattern = "[ {{ word != VTag(" + name + ", \"mark\", \"foo\") }} ]";
      TokenSequencePattern.compile(pattern).matcher(Arrays.asList(CoreLabel.wordFromString("foo"))).matches();
    }
    for (Value<?> constant : new Value<?>[] { Expressions.TRUE, Expressions.FALSE, Expressions.NIL }) {
      assertFalse(constant.getTags().hasTag("mark"), constant.toString());

      Value<?> tagged = call("VTag", constant, value("mark"), value("foo"));
      assertNotSame(constant, tagged);
      assertEquals(constant.get(), tagged.get());
      assertEquals(constant.getType(), tagged.getType());
      assertEquals("foo", call("GetVTag", tagged, value("mark")).get());
      assertFalse(constant.getTags().hasTag("mark"), constant.toString());
    }
  }

  /** Rules use VTag as an action, without using what it returns */
  @Test
  public void testTagChangesOtherValues() {
    Value<?> value = value("bar");
    assertSame(value, call("VTag", value, value("mark"), value("foo")));
    assertEquals("foo", call("GetVTag", value, value("mark")).get());
    assertSame(value, call("RemoveVTag", value, value("mark")));
    assertFalse(value.getTags().hasTag("mark"));
  }

  @Test
  public void testWithOwnTags() {
    Expressions.CompositeValue composite = new Expressions.CompositeValue(new HashMap<>(), true);
    composite.set("field", "bar");
    for (Value<?> value : new Value<?>[] { value("bar"), composite.evaluate(ENV) }) {
      value.getTags().setTag("before", value("foo"));
      Value<?> copy = value.withOwnTags();
      copy.getTags().setTag("after", value("foo"));
      assertEquals(value.get(), copy.get());
      assertEquals(value.getType(), copy.getType());
      assertEquals("foo", copy.getTags().getTag("before").get());
      assertFalse(value.getTags().hasTag("after"));
    }
  }
}
