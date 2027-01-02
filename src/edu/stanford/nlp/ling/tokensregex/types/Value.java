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
   * For a value made of other values, such as a list, the list is copied, but not the items in it.
   *<br>
   * Rules can change a value, such as with {@code VTag}, so anything which uses a value
   * from somewhere else needs to make the change to a copy.
   *
   * @return The copy, or this same value for implementations which do not support changes
   */
  default Value<T> copy() {
    return this;
  }

}
