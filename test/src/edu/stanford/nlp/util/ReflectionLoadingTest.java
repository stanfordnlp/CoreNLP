package edu.stanford.nlp.util;

import junit.framework.TestCase;

public class ReflectionLoadingTest extends TestCase {
  public void testOneArg() {
    String s = ReflectionLoading.loadByReflection("java.lang.String",
                                                  "foo");
    assertEquals("foo", s);
  }

  public void testNoArgs() {
    String s = ReflectionLoading.loadByReflection("java.lang.String");
    assertEquals("", s);
  }

  public void testCheckClassTypeAccepts() {
    ReflectionLoading.checkClassType("java.lang.String", CharSequence.class);
    ReflectionLoading.checkClassType("java.lang.String", String.class);
  }

  public void testCheckClassTypeRejectsWrongType() {
    try {
      ReflectionLoading.checkClassType("java.io.FileOutputStream", CharSequence.class);
      fail("Expected a ReflectionLoadingException");
    } catch (ReflectionLoading.ReflectionLoadingException e) {
      assertTrue(e.getMessage(), e.getMessage().contains("not a subtype"));
    }
  }

  public void testCheckClassTypeRejectsMissing() {
    try {
      ReflectionLoading.checkClassType("edu.stanford.nlp.util.NoSuchClassHere", Object.class);
      fail("Expected a ReflectionLoadingException");
    } catch (ReflectionLoading.ReflectionLoadingException e) {
      // expected
    }
    try {
      ReflectionLoading.checkClassType(null, Object.class);
      fail("Expected a ReflectionLoadingException");
    } catch (ReflectionLoading.ReflectionLoadingException e) {
      // expected
    }
  }
}
