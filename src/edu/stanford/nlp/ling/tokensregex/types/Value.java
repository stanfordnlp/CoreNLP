package edu.stanford.nlp.ling.tokensregex.types;

/**
* An expression that has been evaluated to a Java object of type T.
*
* @author Angel Chang
*/
public interface Value<T> extends Expression {

  /**
   * The Java object representing the value of the expression.
   *
   * @return a Java object
   */
  public T get();

  /**
   * Returns a value with the same object, the same type, and a copy of the tags.
   * The tags of a value can be changed, such as with {@code VTag} in a rule, so
   * anything which uses a value from somewhere else needs a copy to put its own tags on.
   *
   * @return The copy, or this same value for implementations which do not support tags
   */
  default Value<T> withOwnTags() {
    return this;
  }

}
