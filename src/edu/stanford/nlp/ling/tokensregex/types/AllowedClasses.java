package edu.stanford.nlp.ling.tokensregex.types;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.MatchResult;

import edu.stanford.nlp.ie.qe.SimpleQuantifiableEntity;
import edu.stanford.nlp.ie.qe.Unit;
import edu.stanford.nlp.ie.qe.UnitPrefix;
import edu.stanford.nlp.ling.tokensregex.Env;
import edu.stanford.nlp.ling.tokensregex.MatchedExpression;
import edu.stanford.nlp.ling.tokensregex.SequenceMatchResult;
import edu.stanford.nlp.pipeline.TokensRegexAnnotator;
import edu.stanford.nlp.time.SUTime;
import edu.stanford.nlp.util.CoreMap;
import edu.stanford.nlp.util.TypesafeMap;
import edu.stanford.nlp.util.logging.Redwood;

/**
 * The Java classes, methods, and fields which TokensRegex expressions may use.
 *<br>
 * An expression can name a class, construct an object, call a method, and get or set a field,
 * all of which use reflection.  Expressions are not limited to rules files: any pattern can have
 * one, such as in {@code [ {{ word =~ /foo/ }} ]}, and a pattern might come from someone who
 * should not be able to run code here, such as a client of the CoreNLP server.  So, an
 * expression can only use what is listed in this class.  Everything else is refused, no matter
 * where the pattern came from, and even if it was bound to a variable of the {@link Env}.
 *<br>
 * The list has what the rules included with CoreNLP use (SUTime, quantifiable entities, KBP, and
 * the TokensRegex demos), along with a few simple methods of strings, lists, and regex matches.
 * Any annotation key can be named, so rules can use new annotations without listing them here.
 *<br>
 * To use other classes in your own rules, either call {@link #allow} before reading the rules, or
 * list the names of the classes, separated by commas, in the system property
 * {@code tokensregex.allowedClasses}:
 *<br>
 * {@code java '-Dtokensregex.allowedClasses=com.example.Foo,com.example.Bar$Baz' ...}
 *<br>
 * This is a system property, and not one of the properties of a pipeline, because clients of the
 * CoreNLP server can set the properties of a pipeline.
 *<br>
 * Be careful when adding to this list.  Being final, or being a basic part of Java, does not make
 * a class safe: {@code Class}, {@code System}, and {@code ProcessBuilder} are all final.  What
 * matters is what the methods do, and what can be done with the objects they return.
 */
public class AllowedClasses {

  /** A logger for this class */
  private static final Redwood.RedwoodChannels log = Redwood.channels(AllowedClasses.class);

  /** System property with the names of more classes to allow, separated by commas */
  public static final String ALLOWED_CLASSES_PROPERTY = "tokensregex.allowedClasses";

  private AllowedClasses() {} // static methods

  /**
   * Classes which can be named and constructed.
   * A subclass of one of these must be listed separately.
   */
  private static final Set<Class<?>> CLASSES = ConcurrentHashMap.newKeySet();

  /**
   * Types whose methods can be called, with the names of those methods.
   * This applies to any object which is an instance of the type.
   */
  private static final Map<Class<?>, Set<String>> METHODS = new ConcurrentHashMap<>();

  /**
   * Types whose public fields can be read and set.
   * This applies to any object which is an instance of the type.
   */
  private static final Set<Class<?>> FIELDS = ConcurrentHashMap.newKeySet();

  static {
    // SUTime, in defs.sutime.txt and spanish.sutime.txt
    CLASSES.addAll(Arrays.asList(
      SUTime.Duration.class, SUTime.DurationWithFields.class, SUTime.ExplicitTemporalSet.class,
      SUTime.InexactDuration.class, SUTime.InexactTime.class, SUTime.IsoDate.class, SUTime.IsoTime.class,
      SUTime.OrdinalTime.class, SUTime.PeriodicTemporalSet.class, SUTime.Range.class, SUTime.RefTime.class,
      SUTime.RelativeTime.class, SUTime.SimpleTime.class, SUTime.TimeWithRange.class));
    allowMethods(SUTime.Temporal.class, "setTimeZone");
    // called for expressions such as {type: SEASON_OF_YEAR, label: "SP", ...}
    allowMethods(SUTime.StandardTemporalType.class, "create");
    FIELDS.add(SUTime.Temporal.class);
    FIELDS.add(edu.stanford.nlp.time.Options.class);

    // quantifiable entities, in defs.qe.txt
    CLASSES.addAll(Arrays.asList(SimpleQuantifiableEntity.class, Unit.class, UnitPrefix.class));
    FIELDS.add(UnitPrefix.class);

    // TokensRegex itself: ENV.defaults, options.flatten, $$0.matchResults, temporal.value
    FIELDS.addAll(Arrays.asList(Env.class, TokensRegexAnnotator.Options.class,
                                SequenceMatchResult.MatchedGroupInfo.class, MatchedExpression.class));
    // a rule can be over: CoreMap, meaning the tokens themselves.  This is an interface, so it cannot be constructed
    CLASSES.add(CoreMap.class);

    // Methods which only return a value based on the object and the arguments
    allowMethods(MatchResult.class, "group", "groupCount", "start", "end");
    allowMethods(String.class,
                 "charAt", "contains", "endsWith", "equals", "equalsIgnoreCase", "indexOf", "isEmpty", "lastIndexOf",
                 "length", "replace", "startsWith", "substring", "toLowerCase", "toUpperCase", "trim", "valueOf");
    allowMethods(List.class, "contains", "get", "indexOf", "isEmpty", "size");

    String names = System.getProperty(ALLOWED_CLASSES_PROPERTY, "");
    for (String name : names.split(",")) {
      if ( ! name.trim().isEmpty()) {
        try {
          allow(load(name.trim()));
        } catch (ClassNotFoundException e) {
          log.err("Unknown class in " + ALLOWED_CLASSES_PROPERTY + ": " + name.trim());
        }
      }
    }
  }

  private static void allowMethods(Class<?> type, String... names) {
    METHODS.put(type, new HashSet<>(Arrays.asList(names)));
  }

  /**
   * Load a class without running any of its code, so that it is safe to look at the
   * class in order to decide whether or not it is allowed.
   */
  private static Class<?> load(String name) throws ClassNotFoundException {
    return Class.forName(name, false, AllowedClasses.class.getClassLoader());
  }

  /**
   * Let TokensRegex expressions use everything which is public in each of these classes:
   * constructors, methods, and fields.
   *<br>
   * The methods and fields of a class can be used for objects of its subclasses as well, but
   * methods and fields added by a subclass, and constructors, need the subclass to be listed.
   * Methods which come from {@code Object}, such as {@code getClass}, are not included.
   *<br>
   * This affects every pattern, including any sent by clients if this is running a server.
   *
   * @param classes The classes to add to the list
   */
  public static void allow(Class<?>... classes) {
    for (Class<?> c : classes) {
      Set<String> methods = new HashSet<>();
      for (Method method : c.getMethods()) {
        if (method.getDeclaringClass() != Object.class) {
          methods.add(method.getName());
        }
      }
      CLASSES.add(c);
      METHODS.put(c, methods);
      FIELDS.add(c);
    }
  }

  /** Undo {@link #allow}.  This is for tests, so that they do not affect each other. */
  static void disallow(Class<?>... classes) {
    for (Class<?> c : classes) {
      CLASSES.remove(c);
      METHODS.remove(c);
      FIELDS.remove(c);
    }
  }

  private static SecurityException notAllowed(String what) {
    return new SecurityException("TokensRegex expressions are not allowed to use " + what +
                                 ".  See " + AllowedClasses.class.getName() + " for how to allow this in your own rules");
  }

  /**
   * Find a class which was named in an expression or a pattern.
   *
   * @param name The full name of the class, with a $ before the name of a nested class
   * @return The class, which might not be initialized yet
   * @throws ClassNotFoundException if there is no such class
   * @throws SecurityException if it is neither an annotation key nor one of the allowed classes
   */
  public static Class<?> forName(String name) throws ClassNotFoundException {
    Class<?> c = load(name);
    if ( ! TypesafeMap.Key.class.isAssignableFrom(c) && ! CLASSES.contains(c)) {
      throw notAllowed("the class " + name);
    }
    return c;
  }

  /**
   * Check that an expression may construct an object of this class.
   *
   * @throws SecurityException if not
   */
  static void checkConstructor(Class<?> c) {
    if ( ! CLASSES.contains(c)) {
      throw notAllowed("the constructors of class " + c.getName());
    }
  }

  /**
   * Check that an expression may get or set this field of an object.
   *
   * @throws SecurityException if not
   */
  static void checkField(Object object, String field) {
    for (Class<?> type : FIELDS) {
      if (type.isInstance(object)) {
        return;
      }
    }
    throw notAllowed("the field " + field + " of class " + object.getClass().getName());
  }

  /**
   * Check that an expression may call a method with this name on an object.
   *
   * @throws SecurityException if not, which includes when there is no such method
   */
  static void checkMethod(Object object, String method) {
    if (typesWithMethod(object, method).isEmpty()) {
      throw notAllowed("the method " + method + " of class " + object.getClass().getName());
    }
  }

  /**
   * Returns the types which have a method that an expression may call on this object.
   * The method should be looked up in these types, rather than in the class of the object.
   * That way, a method the class adds with the same name is not used by accident.  Also, a class which
   * is not public, such as the one for the result of {@code List.of()}, does not get in the way.
   *
   * @return The types, or an empty list if this method is not allowed
   */
  static List<Class<?>> typesWithMethod(Object object, String method) {
    List<Class<?>> types = new ArrayList<>();
    METHODS.forEach((type, methods) -> {
      if (methods.contains(method) && type.isInstance(object)) {
        types.add(type);
      }
    });
    return types;
  }
}
