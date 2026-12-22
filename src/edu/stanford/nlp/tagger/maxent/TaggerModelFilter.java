package edu.stanford.nlp.tagger.maxent;

import java.io.ObjectInputFilter;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * The {@link ObjectInputFilter} for the serialized objects in a POS tagger model:
 * its {@link TaggerConfig} and its {@link Extractors}.
 * <br>
 * Deserializing an object runs code in whatever classes the stream names, so without a
 * filter a crafted model file could construct arbitrary classes on the classpath.  This
 * filter allows only the classes a tagger model is made of:
 * <ul>
 *   <li>every subclass of {@link Extractor}, including ones which no released model uses,
 *       so that models trained with new or experimental extractors still load</li>
 *   <li>{@link TaggerConfig}, {@link Extractors}, and {@link Distsim}, and the collections they
 *       and the extractors hold: {@link Properties}, {@link Hashtable}, {@link HashMap},
 *       {@link HashSet}, and {@link Map.Entry}</li>
 *   <li>arrays of primitives</li>
 * </ul>
 * Strings are not checked by object input filters at all.
 * <br>
 * These are the classes which {@link edu.stanford.nlp.util.SerializationAudit} finds in the
 * released tagger models, generalized from the extractors used there to all extractors.
 * An extractor with a field of some other class needs that class added here, or models
 * which use it fail to load with an {@link java.io.InvalidClassException} naming the class.
 * <br>
 * The tagger's weights are read separately, by
 * {@link edu.stanford.nlp.maxent.iis.LambdaSolve#read_lambdas(java.io.DataInputStream)},
 * which has its own filter.
 */
final class TaggerModelFilter implements ObjectInputFilter {

  /** The filter used for every object stream in a tagger model */
  static final TaggerModelFilter INSTANCE = new TaggerModelFilter();

  /** The classes allowed besides extractors and arrays of primitives */
  private static final Set<Class<?>> ALLOWED = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
    TaggerConfig.class, Extractors.class, Distsim.class,
    Properties.class, Hashtable.class, HashMap.class, HashSet.class, Map.Entry.class)));

  private TaggerModelFilter() { }

  @Override
  public Status checkInput(FilterInfo info) {
    Class<?> clazz = info.serialClass();
    if (clazz == null) {
      // a check of the stream's size or depth rather than of a class; no limits are set
      return Status.UNDECIDED;
    }
    while (clazz.isArray()) {
      clazz = clazz.getComponentType();
    }
    if (clazz.isPrimitive() || ALLOWED.contains(clazz) || Extractor.class.isAssignableFrom(clazz)) {
      return Status.ALLOWED;
    }
    return Status.REJECTED;
  }
}
