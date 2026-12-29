---
layout: page
title: Spanish FAQ
keywords: spanish, parser, lexparser, pos tagger, ner, ancora
permalink: '/tools_parser_spanish_faq.html'
nav_order: 11
toc: true
parent: Parsers
grand_parent: Additional Tools
---

This FAQ covers the Spanish models for CoreNLP, including the parsers, the part-of-speech tagger, and NER.

### How do I use the Spanish pipeline?

Download the Spanish models jar from the [download page](download.md), put it in the same directory as the CoreNLP jars, and use the Spanish properties. For example, to annotate the file `test.txt`:

```sh
java -cp "*" edu.stanford.nlp.pipeline.StanfordCoreNLP -props spanish -file test.txt
```

By default, this runs the dependency parser but not the constituency parser. To get constituency trees:

```sh
java -cp "*" edu.stanford.nlp.pipeline.StanfordCoreNLP -props spanish -annotators tokenize,mwt,pos,parse -file test.txt
```

See [Human Languages](human-languages.md) for the complete set of properties and how to use them from Java.

### What corpus was used to train the Spanish models?

The constituency parser and the NER model were trained on a combination of two corpora, after very heavy modifications (described in the next answer):

* The [AnCora Spanish 3.0 corpus](https://clic.ub.edu/corpus/en). This corpus consists of about 17,000 sentences, drawn from Spanish (Spain) newswire and from an older balanced Castilian Spanish corpus ([3LB](http://www.dlsi.ua.es/projectes/3lb/index_en.html)).
* The DEFT Spanish Treebank V2 (LDC2015E66). This corpus contains the full International Spanish Newswire Treebank and the full Latin American Spanish Discussion Forum Treebank (roughly 5,000 sentences in total). This data was added in CoreNLP 3.7.0.

The part-of-speech tagger and the dependency parser are trained on the [Universal Dependencies version of AnCora](https://github.com/UniversalDependencies/UD_Spanish-AnCora).

### How did you modify the constituency treebanks?

For those interested in as much detail as possible, here is a [5-page document we wrote about these changes](https://docs.google.com/document/d/1lI-ie4-GGx2IA6RJNc0PMb3CHDoNQMUa0gj0eQEDYQ0/edit?usp=sharing), with lots of pretty trees.

We made three significant changes to the treebanks.

**Part-of-speech tagset simplification.** The AnCora tagset has hundreds of different extremely precise tags. This may be useful for some linguistic applications, but did not bode well for even a state-of-the-art part-of-speech tagger. We reduced the tagset to [a more manageable size](#what-tag-set-did-older-versions-use) which still allowed for a useful amount of precision. Since CoreNLP 4.0, the parser uses universal tags instead.

**Multi-word expression expansion.** The AnCora corpus is full of multi-word expressions: tokens which actually contain multiple words, linked by an underscore character. Some examples:

* `no_obstante` (idiomatic expression)
* `Chris_Woodruff` (person name)
* `stock_options` (foreign phrase)
* `31_de_julio` (date)
* `2,74_por_ciento` (quantifier expression)

These have some fairly valid uses, such as for proper nouns and foreign words, where we can't be certain about the syntax of the constituent words. However, they also seem to be used as a crutch in places where the annotation rules were not sufficient, such as quantifier expressions and idiomatic expressions. We split them into separate words.

**Word splitting.** Spanish sometimes contracts meaningful free morphemes into a single word. We expand these joined forms (namely clitic pronouns and prepositional contractions) to match [our tokenization](#how-does-corenlp-tokenize-spanish-text).

This has some significant consequences for the trees. For example, in _el precio del petróleo_, the word _del_ is marked as a preposition in the original annotation, although it contains a form _-l_ which acts as an article:

```
(sn
  (spec (da0000 el))
  (grup.nom (nc0s000 precio)
    (sp
      (prep (sp000 del))
      (sn
        (grup.nom (nc0s000 petróleo))))))
```

After the expansion, _del_ has been split into _de_ and _el_. Note that _el_ moves to a different constituent, into the proper position for an article:

```
(sn
  (spec (da0000 el))
  (grup.nom (nc0s000 precio)
    (sp
      (prep (sp000 de))
      (sn
        (spec (da0000 el))
        (grup.nom (nc0s000 petróleo))))))
```

These are the trees for another example, _del partido_, before and after the expansion:

![The tree for del partido, where del is one word](assets/images/spanish-contraction-before.png) ![The tree for del partido, where del is split into de and el](assets/images/spanish-contraction-after.png){: style="margin-left: 4em" }

### How does CoreNLP tokenize Spanish text?

Much the same as for English, with a few differences:

* **Clitic pronouns are separated from their verbs.** Spanish verbs can carry clitic pronouns in some cases (specifically, when the verb is a gerund, non-negative imperative, or infinitive form). For example, _negarse_ becomes two words, `negar` and `se`.
* **Contractions are expanded into multiple words.** For example, _del_ becomes `de` and `el`, and _al_ becomes `a` and `el`. These expansions are grammatically incorrect at the surface level, but are very useful for the tasks which follow, such as tagging and parsing.
* All single quote forms (single curly quotes, single guillemets) are normalized to `'`, and all double quote forms (double curly quotes, double guillemets) are normalized to `"`.

Since CoreNLP 4.0, the first two are done by the [MWT annotator](mwt.md) rather than by the tokenizer, so the `mwt` annotator is needed to get the words which the tagger and parsers expect. Also since 4.0, parentheses and dashes are left as they are in the text.

### What character encoding do you assume?

We expect input in **UTF-8 encoding**. Behavior is otherwise undefined! (This mainly matters for the several accented letters and special punctuation characters used in Spanish.)

### What POS tag set does the parser use?

The [universal part-of-speech tags](tagsets.md#universal-dependencies-tags), as the only Spanish tagger currently available is the Universal Dependencies model.

### What phrasal category set does the parser use?

A superset of the categories used in the AnCora corpus. See [the list of tag sets](tagsets.md#spanish).

### What tag set did older versions use?

Prior to CoreNLP 4.0, we used a simplified version of the tagset used in the AnCora 3.0 corpus and the DEFT Spanish Treebank. The tags were designed to remain compatible with the [EAGLES standard](https://web.archive.org/web/20160325024315/http://nlp.lsi.upc.edu/freeling/doc/tagsets/tagset-es.html). We simply nulled out (using a label `0`) most of the fields that were not relevant for our purposes. The resulting tagset is listed here:

| Tag | Description | Examples |
| :-- | :---------- | :------- |
| **Adjectives** | | |
| ao0000 | adjective (ordinal) | primera, segundo, últimos |
| aq0000 | adjective (descriptive) | populares, elegido, emocionada, andaluz |
| **Conjunctions** | | |
| cc | conjunction (coordinating) | y, o, pero |
| cs | conjunction (subordinating) | que, como, mientras |
| **Determiners** | | |
| da0000 | article (definite) | el, la, los, las |
| dd0000 | demonstrative | este, esta, esos |
| de0000 | exclamative | qué (¡Qué pobre!) |
| di0000 | article (indefinite) | un, muchos, todos, otros |
| dn0000 | numeral | tres, doscientas |
| do0000 | numeral (ordinal) | el **65** aniversario |
| dp0000 | possessive | sus, mi |
| dt0000 | interrogative | cuántos, qué, cuál |
| **Punctuation** | | |
| f0 | other | `&`, `@` |
| faa | inverted exclamation mark | `¡` |
| fat | exclamation mark | `!` |
| fc | comma | `,` |
| fca | left bracket | `[` |
| fct | right bracket | `]` |
| fd | colon | `:` |
| fe | double quote | `"` |
| fg | hyphen | `-` |
| fh | forward slash | `/` |
| fia | inverted question mark | `¿` |
| fit | question mark | `?` |
| fp | period / full-stop | `.` |
| fpa | left parenthesis | `(` |
| fpt | right parenthesis | `)` |
| fra | left guillemet / angle quote | `«` |
| frc | right guillemet / angle quote | `»` |
| fs | ellipsis | ..., etcétera |
| ft | percent sign | `%` |
| fx | semicolon | `;` |
| fz | single quote | `'` |
| **Interjections** | | |
| i | interjection | ay, ojalá, hola |
| **Nouns** | | |
| nc00000 | unknown common noun (neologism, loanword) | minidisc, hooligans, re-flotamiento |
| nc0n000 | common noun (invariant number) | hipótesis, campus, golf |
| nc0p000 | common noun (plural) | años, elecciones |
| nc0s000 | common noun (singular) | lista, hotel, partido |
| np00000 | proper noun | Málaga, Parlamento, UFINSA |
| **Pronouns** | | |
| p0000000 | impersonal se | se |
| pd000000 | demonstrative pronoun | éste, eso, aquellas |
| pe000000 | exclamative pronoun | qué |
| pi000000 | indefinite pronoun | muchos, uno, tanto, nadie |
| pn000000 | numeral pronoun | dos, miles, ambos |
| pp000000 | personal pronoun | ellos, lo, la, nos |
| pr000000 | relative pronoun | que, quien, donde, cuales |
| pt000000 | interrogative pronoun | cómo, cuánto, qué |
| px000000 | possessive pronoun | tuyo, nuestra |
| **Adverbs** | | |
| rg | adverb (general) | siempre, más, personalmente |
| rn | adverb (negating) | no |
| **Prepositions** | | |
| sp000 | preposition | en, de, entre |
| **Verbs** | | |
| va00000 | verb (unknown) | should |
| vag0000 | verb (auxiliary, gerund) | habiendo |
| vaic000 | verb (auxiliary, indicative, conditional) | habría, habríamos |
| vaif000 | verb (auxiliary, indicative, future) | habrá, habremos |
| vaii000 | verb (auxiliary, indicative, imperfect) | había, habíamos |
| vaip000 | verb (auxiliary, indicative, present) | ha, hemos |
| vais000 | verb (auxiliary, indicative, preterite) | hubo, hubimos |
| vam0000 | verb (auxiliary, imperative) | haya |
| van0000 | verb (auxiliary, infinitive) | haber |
| vap0000 | verb (auxiliary, participle) | habido |
| vasi000 | verb (auxiliary, subjunctive, imperfect) | hubiera, hubiéramos, hubiese |
| vasp000 | verb (auxiliary, subjunctive, present) | haya, hayamos |
| vmg0000 | verb (main, gerund) | dando, trabajando |
| vmic000 | verb (main, indicative, conditional) | daría, trabajaríamos |
| vmif000 | verb (main, indicative, future) | dará, trabajaremos |
| vmii000 | verb (main, indicative, imperfect) | daba, trabajábamos |
| vmip000 | verb (main, indicative, present) | da, trabajamos |
| vmis000 | verb (main, indicative, preterite) | dio, trabajamos |
| vmm0000 | verb (main, imperative) | da, dé, trabaja, trabajes, trabajemos |
| vmn0000 | verb (main, infinitive) | dar, trabajar |
| vmp0000 | verb (main, participle) | dado, trabajado |
| vmsi000 | verb (main, subjunctive, imperfect) | diera, diese, trabajáramos, trabajésemos |
| vmsp000 | verb (main, subjunctive, present) | dé, trabajemos |
| vsg0000 | verb (semiauxiliary, gerund) | siendo |
| vsic000 | verb (semiauxiliary, indicative, conditional) | sería, serían |
| vsif000 | verb (semiauxiliary, indicative, future) | será, seremos |
| vsii000 | verb (semiauxiliary, indicative, imperfect) | era, éramos |
| vsip000 | verb (semiauxiliary, indicative, present) | es, son |
| vsis000 | verb (semiauxiliary, indicative, preterite) | fue, fuiste |
| vsm0000 | verb (semiauxiliary, imperative) | sea, sé |
| vsn0000 | verb (semiauxiliary, infinitive) | ser |
| vsp0000 | verb (semiauxiliary, participle) | sido |
| vssf000 | verb (semiauxiliary, subjunctive, future) | fuere |
| vssi000 | verb (semiauxiliary, subjunctive, imperfect) | fuera, fuese, fuéramos |
| vssp000 | verb (semiauxiliary, subjunctive, present) | sea, seamos |
| **Dates** | | |
| w | date | octubre, jueves, 2002 |
| **Numerals** | | |
| z0 | numeral | 547.000, 04, 52,52 |
| zm | numeral qualifier (currency) | dólares, euros |
| zu | numeral qualifier (other units) | km, cc |
| **Other** | | |
| word | emoticon or other symbol | `:)`, `®` |

### Is there a Spanish dependency parser?

Yes. It is part of the [default Spanish pipeline](#how-do-i-use-the-spanish-pipeline), and produces [Universal Dependencies](https://universaldependencies.org/).

### Where does the Spanish-specific source code live?

The majority of the code for dealing with Spanish in particular lives in the package [`edu.stanford.nlp.international.spanish`](https://github.com/stanfordnlp/CoreNLP/tree/main/src/edu/stanford/nlp/international/spanish). Note that this package is a mix of code which works with Spanish in general and code which works specifically with the AnCora corpus. The purpose of a particular class is stated in the source code comments.

Code for reading, transforming, and creating new Spanish parse trees is in a separate package, [`edu.stanford.nlp.trees.international.spanish`](https://github.com/stanfordnlp/CoreNLP/tree/main/src/edu/stanford/nlp/trees/international/spanish).

For general questions, see also the [Parser FAQ](tools_parser_faq.md).

Please post any questions, feedback, or bug reports [on our GitHub](https://github.com/stanfordnlp/CoreNLP).
There are also [mailing lists](contact.md#mailing-lists).
