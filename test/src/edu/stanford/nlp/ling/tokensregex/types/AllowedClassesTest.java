package edu.stanford.nlp.ling.tokensregex.types;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import edu.stanford.nlp.ling.CoreAnnotation;
import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.ling.tokensregex.CoreMapExpressionExtractor;
import edu.stanford.nlp.ling.tokensregex.Env;
import edu.stanford.nlp.ling.tokensregex.TokenSequencePattern;

/**
 * Tests that the expressions in a TokensRegex pattern can only use the classes in {@link AllowedClasses}.
 */
public class AllowedClassesTest {

  private static boolean initialized = false;

  /** Notices if a pattern runs any code from a class which is not allowed */
  public static class NotAllowed {
    static {
      initialized = true;
    }

    public String field = "foo";

    public String method() {
      return "foo";
    }
  }

  /** Not allowed until testAllow allows it */
  public static class Custom {
    public String field;

    public Custom(String value) {
      field = value;
    }

    public String method() {
      return field;
    }
  }

  /** New annotations can be used in rules without allowing them */
  public static class CustomAnnotation implements CoreAnnotation<Object> {
    @Override
    public Class<Object> getType() {
      return Object.class;
    }
  }

  private static List<CoreLabel> tokens(Object custom) {
    CoreLabel token = CoreLabel.wordFromString("foo");
    token.set(CustomAnnotation.class, custom);
    return Arrays.asList(token);
  }

  /** Whether a condition in an expression is true for the word foo, if custom is bound to this object */
  private static boolean matches(String condition, Object custom) {
    Env env = TokenSequencePattern.getNewEnv();
    env.bind("custom", CustomAnnotation.class);
    // the same as NotAllowed = { type: "CLASS", ... } in a rules file, if that were allowed
    env.bind("NotAllowed", new Expressions.PrimitiveValue<>(Expressions.TYPE_CLASS, NotAllowed.class));
    env.bind("Custom", new Expressions.PrimitiveValue<>(Expressions.TYPE_CLASS, Custom.class));
    TokenSequencePattern pattern = TokenSequencePattern.compile(env, "[ {{ " + condition + " }} ]");
    return pattern.matcher(tokens(custom)).matches();
  }

  private static boolean matches(String condition) {
    return matches(condition, null);
  }

  private static void assertRefused(String condition, Object custom) {
    SecurityException e = assertThrows(SecurityException.class, () -> matches(condition, custom), condition);
    assertTrue(e.getMessage().contains("TokensRegex expressions are not allowed to use"), e.getMessage());
  }

  @Test
  public void testRefusedClasses() {
    String[] names = {
      "java.lang.Runtime", "java.lang.ProcessBuilder", "java.lang.System", "java.lang.Class", "java.lang.Thread",
      "java.lang.String", "java.io.File", "java.io.FileOutputStream", "java.net.URL",
      "edu.stanford.nlp.io.IOUtils", "edu.stanford.nlp.util.MetaClass", "edu.stanford.nlp.pipeline.StanfordCoreNLP",
    };
    for (String name : names) {
      for (String type : new String[] { "CLASS", "ANNOKEY" }) {
        assertRefused("word == {type:\"" + type + "\", value:\"" + name + "\"}", null);
      }
    }
  }

  /** Refusing a class must not run its static initializer, as that is already running its code */
  @Test
  public void testRefusedClassIsNotInitialized() {
    assertRefused("word == {type:\"CLASS\", value:\"" + NotAllowed.class.getName() + "\"}", null);
    assertRefused("word == NotAllowed()", null);
    // a rules file has other ways to construct an object
    for (String rule : new String[] { "NotAllowed()", "{type: NotAllowed}", "Call(\"NotAllowed\")" }) {
      Env env = TokenSequencePattern.getNewEnv();
      env.bind("NotAllowed", new Expressions.PrimitiveValue<>(Expressions.TYPE_CLASS, NotAllowed.class));
      assertThrows(SecurityException.class, () -> CoreMapExpressionExtractor.createExtractorFromString(env, "x = " + rule), rule);
    }
    assertFalse(initialized);
  }

  /** getClass is the first step from any object to every class */
  @Test
  public void testRefusedMethods() {
    for (String object : new String[] { "word", "ENV", "_", "TRUE", "custom", "word == Concat(word, word)" }) {
      assertRefused(object + ".getClass()", Arrays.asList("foo"));
    }
    assertRefused("ENV.getVariables()", null);
    assertRefused("ENV.clearVariables()", null);
    assertRefused("custom.method()", new Object() { public void method() { } });
    // an allowed method in a class is not all of the methods
    assertRefused("custom.clear()", new ArrayList<>());
  }

  @Test
  public void testRefusedFields() {
    assertRefused("custom.field == \"foo\"", new Custom("foo"));
    assertRefused("word == Set(custom, \"field\", \"bar\")", new Custom("foo"));
  }

  @Test
  public void testAllowedMethods() {
    assertTrue(matches("word.substring(1) == \"oo\""));
    assertTrue(matches("word.toUpperCase() == \"FOO\""));
    assertFalse(matches("word.length() > 3"));
    assertTrue(matches("custom.get(0) == \"foo\"", Arrays.asList("foo")));
    assertTrue(matches("ENV.defaultStringPatternFlags == 0"));
  }

  /** The class of the object does not matter, so subclasses do not add to what is allowed */
  @Test
  public void testAllow() {
    AllowedClasses.allow(Custom.class);
    try {
      Custom subclass = new Custom("foo") {
        @SuppressWarnings("unused")
        public String another() {
          return "foo";
        }
      };
      for (Custom custom : new Custom[] { new Custom("foo"), subclass }) {
        assertTrue(matches("custom.method() == \"foo\"", custom));
        assertTrue(matches("custom.field == \"foo\"", custom));
        assertRefused("custom.getClass()", custom);
      }
      assertRefused("custom.another()", subclass);
      assertTrue(matches("word == Custom(\"foo\").method()"));
      assertTrue(matches("NotAllowed != {type:\"CLASS\", value:\"" + Custom.class.getName() + "\"}"));
    } finally {
      AllowedClasses.disallow(Custom.class);
    }
    assertRefused("custom.method()", new Custom("foo"));
  }

  @Test
  public void testAnnotationKeys() throws ClassNotFoundException {
    for (Class<?> key : new Class<?>[] { CustomAnnotation.class, CoreAnnotations.NamedEntityTagAnnotation.class, Tags.TagsAnnotation.class }) {
      assertEquals(key, AllowedClasses.forName(key.getName()));
    }
    assertThrows(ClassNotFoundException.class, () -> AllowedClasses.forName("edu.stanford.nlp.NoSuchClass"));
  }

  /** If a rules file starts using another class, that class needs to be in the list as well */
  @Test
  public void testRulesFiles() throws IOException, ClassNotFoundException {
    Pattern classValue = Pattern.compile("type:\\s*\"(?:CLASS|ANNOKEY)\"\\s*,\\s*value:\\s*\"([^\"]+)\"");
    int found = 0;
    for (String dir : new String[] { "time/rules", "ie/qe/rules", "ling/tokensregex/demo/rules" }) {
      List<Path> paths;
      try (Stream<Path> files = Files.list(Paths.get("src/edu/stanford/nlp", dir))) {
        paths = files.filter(path -> path.toString().endsWith(".txt")).collect(Collectors.toList());
      }
      for (Path path : paths) {
        Matcher matcher = classValue.matcher(new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
        while (matcher.find()) {
          assertEquals(matcher.group(1), AllowedClasses.forName(matcher.group(1)).getName());
          found++;
        }
      }
    }
    // SUTime alone has 14
    assertTrue(found > 14, "Found " + found);
  }
}
