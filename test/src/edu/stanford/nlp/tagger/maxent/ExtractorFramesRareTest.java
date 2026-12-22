package edu.stanford.nlp.tagger.maxent;

import org.junit.Assert;
import org.junit.Test;

public class ExtractorFramesRareTest {

  @Test
  public void testAllNumeric() {
    String[] exx = { "-4.73", "foo", "foo18", "--", "34-46", "3,456.78" };
    boolean[] ans = { true, false, false, false, true, true };
    Assert.assertEquals(exx.length, ans.length);
    for (int i = 0; i < exx.length; i++) {
      Assert.assertEquals("Checking " + exx[i], ans[i],
              RareExtractor.containsNumber(exx[i]) && RareExtractor.allNumeric(exx[i]));
    }
  }

  private static void checkSingleExtractor(String arch, Class<? extends Extractor> expected) {
    Extractor[] extractors = ExtractorFramesRare.getExtractorFramesRare(arch, new TTags());
    Assert.assertEquals("Checking " + arch, 1, extractors.length);
    Assert.assertEquals("Checking " + arch, expected, extractors[0].getClass());
  }

  /**
   * The nonalphanumeric and numeric keywords each add one rare extractor,
   * matching the keyword case-insensitively.
   */
  @Test
  public void testNumericKeywords() {
    checkSingleExtractor("nonalphanumeric", ExtractorNonAlphanumeric.class);
    checkSingleExtractor("numeric", ExtractorNumeric.class);
    checkSingleExtractor("Numeric", ExtractorNumeric.class);
    checkSingleExtractor("rareExtractor(edu.stanford.nlp.tagger.maxent.ExtractorNumeric)", ExtractorNumeric.class);

    Extractor[] extractors = ExtractorFramesRare.getExtractorFramesRare("left3words,nonalphanumeric,numeric", new TTags());
    Assert.assertEquals(2, extractors.length);
    Assert.assertEquals(ExtractorNonAlphanumeric.class, extractors[0].getClass());
    Assert.assertEquals(ExtractorNumeric.class, extractors[1].getClass());
  }

}
