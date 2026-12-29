---
layout: page
title: TokensRegexNERAnnotator
keywords: tokensregex ner
permalink: '/regexner.html'
nav_order: 5
parent: Full List Of Annotators
grand_parent: Pipeline
---

## NERCombinerAnnotator Runs TokensRegexNERAnnotator As A Sub-Annotator

Some annotators are actually more commonly used as sub-annotators.  That is one annotator runs another as a sub-component.

In the current version of Stanford CoreNLP a `TokensRegexNERAnnotator` is run as a sub-annotator of a comprehensive named entity
recognition process by the `NERCombinerAnnotator`.  It is advised to review how the overall `ner` annotator works by reviewing
the documentation for the [NERCombinerAnnotator](ner.html).  In most cases you will probably
just want to modify settings for the `ner` annotator to integrate your own rules into a pipeline rather than build a separate
`regexner` annotator.  For instance, the `ner` annotator handles building entity mentions from named entity tags, so you would
want your custom rules to be run by the `ner` annotator.

That being said, it is possible to run this annotator in isolation by specifying `regexner` in your list of annotators.

This documentation remains as a detailed description of how a `TokensRegexNERAnnotator` works.

## Description

RegexNER implements a simple, rule-based NER system over token sequences using an extension of Java regular expressions. The original goal of this Annotator was to provide a simple framework to incorporate named entities and named entity labels that are not annotated in traditional NER corpora, and hence not recognized by our statistical NER classifiers. However, you can also use this annotator to simply do rule-based NER. There is [a simple example](#a-simple-example) of how to use RegexNER below. RegexNER is implemented using TokensRegex. For more complex applications, you might consider using [TokensRegex](tokensregex.md) directly.

For English, we distribute CoreNLP with two files containing a default list of regular expressions, many just gazette entries, which label more fine-grained LOCATION-related subcategories (COUNTRY, STATE\_OR\_PROVINCE, CITY, NATIONALITY), the commonest online identifiers (URL, EMAIL, HANDLE), and a few miscellaneous categories originating from the TAC KBP evaluations (TITLE, IDEOLOGY, RELIGION, CRIMINAL\_CHARGE, CAUSE\_OF\_DEATH). Here, TITLE refers to job titles.


| Property name | Annotator class name | Generated Annotation |
| --- | --- | --- |
| regexner | TokensRegexNERAnnotator | NamedEntityTagAnnotation |

## Options

| Option name | Type | Default | Description |
| --- | --- | --- | --- |
| `regexner.ignorecase` | boolean | `false` |  If `true`, case is ignored for all patterns in all files. |
| `regexner.mapping` | String | [the default files of the `ner` annotator](ner.html#customizing-the-fine-grained-ner) | List of mapping files to use, separated by commas. If any of the files have [their own options](ner.html#customizing-the-fine-grained-ner), the files are separated by semicolons, and commas separate the options. Each mapping file is a <b>tab</b>-delimited file. |
| `regexner.mapping.header` | String |`pattern,ner,overwrite,priority,group` | Comma separated list of header fields (or `true` if header is specified in the mapping file). |
| `regexner.mapping.field.<fieldname>` | String | null | Class name for CoreLabel key for annotation fields other than NER. |
| `regexner.commonWords` | String | null | Comma separated list of files for common words to not annotate (in case your mapping isn't very clean).  |
| `regexner.backgroundSymbol` | String | O,MISC | Comma separated list of NER labels that can always be replaced. |
| `regexner.posmatchtype` | enum | `MATCH_AT_LEAST_ONE_TOKEN` | How should `validpospattern` be used to match the POS of the tokens. <br/>`MATCH_ALL_TOKENS` - All tokens have to match. <br/> `MATCH_AT_LEAST_ONE_TOKEN` - At least one token has to match.<br/> `MATCH_ONE_TOKEN_PHRASE_ONLY` - Only has to match for one token phrases. |
| `regexner.validpospattern` | regex | null | Regular expression pattern for matching POS tags. |
| `regexner.noDefaultOverwriteLabels` | String | null | Comma-separated list of output types for which default NER labels are not overwritten. For  these types, only if the matched expression has an NER type matching the specified `overwriteableType` for the regex will the NER type be overwritten. |
| `regexner.verbose` | boolean | `false` | If `true`, turns on extra debugging messages. |

## Mapping files

The mapping file is a **tab**-delimited file.

The format of the default mapping file used by RegexNER is described in more detail in [the example](#a-simple-example) below.

The format and the output fields can be changed by specifying a different `regexner.mapping.header`.

For instance, if you wanted to mark "Stanford University" as having NER tag of "SCHOOL" and linked to "https://en.wikipedia.org/wiki/Stanford_University",
you can do so by adding `normalized` to the headers:

    regexner.mapping.header=pattern,ner,normalized,overwrite,priority,group
    # Not needed, but illustrate how to link a field to an annotation
    regexner.mapping.field.normalized=edu.stanford.nlp.ling.CoreAnnotations$NormalizedNamedEntityTagAnnotation

Then you would have entries in your mapping file such as:

    Stanford University\tSCHOOL\thttps://en.wikipedia.org/wiki/Stanford_University
      
(In the above example, `\t` is used to indicate where a tab should occur.)
 
Note that the `pattern` field can be either

* a sequence of regex over the token text, each separated by whitespace (matching "\s+").
  <br/><em>Example</em>: `University of .*\tSCHOOL`

or

* a [TokensRegex expression](tokensregex.md#tokens-rules-patterns) (marked by starting with "( " and ending with " )").
   <br/><em>Example</em>: `( /University/ /of/ [ {ner:LOCATION} ] )\tSCHOOL`
  
  Using TokensRegex patterns allows for matching on other annotated fields such as POS or NER.

## A Simple Example

Here's a little example of what you can do with RegexNER.  Let's start with [a small file](https://downloads.cs.stanford.edu/nlp/software/regexner/JuliaGillard.txt) with information about [Julia Gillard](https://en.wikipedia.org/wiki/Julia_Gillard) from Wikipedia. If it is run through Stanford CoreNLP with this command:

```bash
java -cp "*" edu.stanford.nlp.pipeline.StanfordCoreNLP -annotators tokenize,pos,lemma,ner -file JuliaGillard.txt
```

then the output was [this file](https://downloads.cs.stanford.edu/nlp/software/regexner/JuliaGillard-orig.html) in July 2013. The models have changed since then, so some of the mistakes described below may no longer occur.

The output isn't bad, but we might want to improve it.  For example, we might want to label university degrees as an entity.  We can do that in a simple rule-based manner with RegexNER.

### Text and Label

The simplest rule file has two tab-separated fields on a line. The first field has text to match and the second field has the entity category to assign. (Note that you must have a tab character between the text and the category. Other spaces will not do.) So our first RegexNER file might be the following, with a tab before each `DEGREE`:

```
Bachelor of Arts	DEGREE
Bachelor of Laws	DEGREE
```

We can use this file with this command, adding RegexNER to the list of annotators:

```bash
java -cp "*" edu.stanford.nlp.pipeline.StanfordCoreNLP -annotators tokenize,pos,lemma,ner,regexner -file JuliaGillard.txt -regexner.mapping jg-regexner.txt
```

This changes the labels on the tokens. If you also want the entity mentions to include your rules, have the `ner` annotator run them [as additional rules](ner.html#additional-tokensregexner-rules) instead:

```bash
java -cp "*" edu.stanford.nlp.pipeline.StanfordCoreNLP -annotators tokenize,pos,lemma,ner -file JuliaGillard.txt -ner.additional.regexner.mapping jg-regexner.txt
```

In a little more detail now, the first field is not just matched as a string, but as a sequence of one or more space-separated patterns. That is, CoreNLP divides text into tokens and each whitespace-separated pattern in the first field has to match against successive tokens in the text. Each pattern is a (standard Java) regular expression. If the regular expressions match a sequence of tokens, the tokens will be relabeled as the category in the second column.

Providing that you avoid certain special characters, a pattern can just be a regular String, and so you can use RegexNER as a gazetteer.  However, you can also do somewhat fancier things once you know that you can match regular expressions. For the example above, you might also want to match a variety of degrees. Rather than writing many strings, you can compress them into one regular expression like this:

```
Bachelor of (Arts|Laws|Science|Engineering|Divinity)	DEGREE
```

### Overwriting Existing Labels

If you look at the original output, you will see there are a couple of mistakes. It misrecognizes *Lalor* as a PERSON, when it is a LOCATION (an electoral seat). And it sometimes fails to tag *Labor* as an ORGANIZATION when it appears not followed by *Party*.  To fix the first error, you need one more concept: RegexNER will not overwrite an existing entity assignment, unless you give it permission in a third tab-separated column, which contains a comma-separated list of entity types that can be overwritten.  Only the non-entity label `O` and the label `MISC` can always be overwritten, and you can change which labels those are with `regexner.backgroundSymbol`.

This gives us this RegexNER file, which you can also [download](https://downloads.cs.stanford.edu/nlp/software/regexner/jg-regexner.txt):

```
Bachelor of (Arts|Laws|Science|Engineering|Divinity)	DEGREE
Lalor	LOCATION	PERSON
Labor	ORGANIZATION
```

The updated CoreNLP output is [here](https://downloads.cs.stanford.edu/nlp/software/regexner/JuliaGillard.html).

Of course, these last two rules for relabeling tokens are rather dangerous. If you ran with this RegexNER file on the Wikipedia page for [Kieran Lalor](https://en.wikipedia.org/wiki/Kieran_Lalor), then it would mess up the output badly, changing his surname to a LOCATION.  Similarly, the rule for *Labor* would be a bad idea in an article that discusses labor unions.

### Priorities

The fourth column can be used to give rules a priority. If multiple rules match, the result is undefined unless you give the rules a priority. Here is a (sort of silly) extension of the last file, where we have rules with priorities. The priorities are in the fourth column, so note very carefully that there are two tabs between the entity label and the priority. Rules with no explicitly given priority have priority 1.0.

```
Bachelor of (Arts|Laws|Science|Engineering|Divinity)	DEGREE		2.0
Lalor	LOCATION	PERSON
Labor	ORGANIZATION
Bachelor of Arts	EASY_DEGREE
Bachelor of Laws	HARD_DEGREE		3.0
```

You can [download this file](https://downloads.cs.stanford.edu/nlp/software/regexner/jg-priority-regexner.txt) as well, and the output is [here](https://downloads.cs.stanford.edu/nlp/software/regexner/JuliaGillardPriority.html). With this file, *Bachelor of Arts* is still a `DEGREE`, but *Bachelor of Laws* is a `HARD_DEGREE`.

### Without Statistical NER

You do not have to use RegexNER as a post-processor after statistical NER. For instance, we could run just the above RegexNER file like this:

```bash
java -cp "*" edu.stanford.nlp.pipeline.StanfordCoreNLP -annotators tokenize,regexner -file JuliaGillard.txt -regexner.mapping jg-regexner.txt
```

Then the only recognized entities are the ones in our pattern file. Nevertheless, in general, writing rules that cover all cases is a difficult enterprise! This is one reason why statistical classifiers have become dominant, because they are good at integrating various sources of evidence. So, often, a tool like RegexNER is most useful as an overlay that corrects or augments the output of a statistical NLP system like [Stanford NER](tools_crf_ner.html).

### In Code

You can also easily use RegexNER in code. The RegexNER rules can be in a regular file, in a resource that is on your CLASSPATH, or even specified by a URL. You then specify to load RegexNER and where the RegexNER rules file is by providing an appropriate Properties object when creating Stanford CoreNLP:

```java
Properties props = new Properties();
props.setProperty("annotators", "tokenize,pos,lemma,ner,regexner");
props.setProperty("regexner.mapping", "org/foo/resources/jg-regexner.txt");
StanfordCoreNLP pipeline = new StanfordCoreNLP(props);
```

### More Control

If you want a lot of control in checking for words in the context, or checking parts of speech, then you want to start looking in more detail at the full [TokensRegex](tokensregex.html) language. It is a more powerful (but more complex) framework for writing rules for token labeling, to which RegexNER provides a simple but often sufficient front end. Among other things, the full TokensRegex lets you have a whole library of rule files.
