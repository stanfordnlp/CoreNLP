---
layout: page
title: KBP
keywords: kbp, KBP
permalink: '/kbp.html'
nav_order: 16
parent: Pipeline
---

## Description

Extracts relation triples meeting the [TAC-KBP](https://tac.nist.gov/2017/KBP/) competition specifications.

For example when run on the input sentence:

```
Joe Smith was born in Oregon.
```

The annotator will find the following `("subject", "relation", "object")` triple:

```
("Joe Smith", "per:stateorprovince_of_birth", "Oregon")
```

| Property name | Annotator class name | Generated Annotation |
| --- | --- | --- |
| kbp | KBPAnnotator | KBPTriplesAnnotation |

## Example Usage

### Command Line

```
java edu.stanford.nlp.pipeline.StanfordCoreNLP -annotators tokenize,pos,lemma,ner,parse,coref,kbp -coref.md.type RULE -file example.txt
```

## List Of Relations

| Relation name |
| --- |
| gpe:subsidiaries |
| org:alternate_names |
| org:city_of_headquarters |
| org:country_of_headquarters |
| org:date_dissolved |
| org:date_founded |
| org:founded_by |
| org:member_of |
| org:members |
| org:number_of_employees/members |
| org:parents |
| org:political/religious_affiliation |
| org:shareholders |
| org:stateorprovince_of_headquarters |
| org:subsidiaries |
| org:top_members/employees |
| org:website |
| per:age |
| per:alternate_names |
| per:cause_of_death |
| per:charges |
| per:children |
| per:cities_of_residence |
| per:city_of_birth |
| per:city_of_death |
| per:countries_of_residence |
| per:country_of_birth |
| per:country_of_death |
| per:date_of_birth |
| per:date_of_death |
| per:employee_of |
| per:member_of |
| per:origin |
| per:other_family |
| per:parents |
| per:religion |
| per:schools_attended |
| per:siblings |
| per:spouse |
| per:stateorprovince_of_birth |
| per:stateorprovince_of_death |
| per:stateorprovinces_of_residence |
| per:title |
 

## Options

| Option name | Type | Default | Description |
| --- | --- | --- | --- |
| kbp.model | file, classpath, or URL | edu/stanford/nlp/models/kbp/english/tac-re-lr.ser.gz | Relation extraction model to be used, set to "none" to use no statistical model |
| kbp.semgrex | file, classpath, or URL | edu/stanford/nlp/models/kbp/english/semgrex | Directory containing semgrex rules (rules over dependency patterns) to be used by relation extractor, set to "none" to use no semgrex rules |
| kbp.tokensregex | file, classpath, or URL | edu/stanford/nlp/models/kbp/english/tokensregex | Directory containing tokensregex rules (rules over token patterns) to be used, set to "none" to use no tokensregex rules |

* There are currently models for `Chinese, English, Spanish`.  The properties files for those languages have the proper settings for using the `KBPAnnotator` in that language.

## More information 

There are descriptions of the sentence level statistical model, semgrex rules, and tokensregex rules in the write up for our [2016 TAC-KBP submission](https://www.cs.princeton.edu/~danqic/papers/tac2016.pdf), though this paper also includes details about our overall KBP system which is not included in Stanford CoreNLP.


